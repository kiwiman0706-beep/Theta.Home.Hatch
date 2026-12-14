package app.thetahatch.home.netwatch

import android.content.Context
import java.io.File

/** 通信の状態。label は画面と通知に出す言葉。 */
enum class Verdict(val label: String, val advice: String) {
    OK("正常", ""),
    JAM("回線詰まり", "大きな送信が終わるのを待つか、送っているアプリを止めると直ります。再起動は要りません。"),
    VPN_DNS("VPN の不調", "VPN の名前解決が止まっています。VPN（Tailscale など）を一度オフにして、オンに戻してください。"),
    DNS("名前解決ができない", "Wi-Fi を切ってモバイル回線で試すか、機内モードを 10 秒オンにして戻してください。"),
    NO_INTERNET("ネットに届かない", "つながっているのに通信できません。機内モードを 10 秒オンにして戻してください。"),
    LINE("LINE だけ届かない", "ほかの通信はできています。LINE 側の不調か、途中で止められています。"),
    SLOW("とても遅い", "電波が弱いか、回線が混んでいます。"),
    NO_NETWORK("未接続", "圏外か、機内モードか、Wi-Fi もモバイル回線も切れています。"),
}

/** 通信したアプリと、その量（KB）。 */
data class AppTraffic(val name: String, val upKb: Long, val downKb: Long)

/** 1 回の計測。時間はミリ秒で、届かなかったものは -1。 */
data class Sample(
    val at: Long,
    val net: String,
    val validated: Boolean,
    val vpn: Boolean,
    val signal: Int,
    val reachMs: Long,
    val directDnsMs: Long,
    val systemDnsMs: Long,
    val lineMs: Long,
    val upKb: Long,
    val downKb: Long,
    val seconds: Long,
    val screenOn: Boolean,
    val battery: Int,
    val milliVolt: Int,
    val verdict: Verdict = Verdict.OK,
    val apps: List<AppTraffic> = emptyList(),
) {
    /** 1 秒あたりの送信量（KB）。 */
    val upRate: Long get() = if (seconds <= 0) 0 else upKb / seconds
}

/** 続けて起きた異常のまとまり。 */
data class Incident(val from: Long, val to: Long, val verdict: Verdict, val app: AppTraffic?)

object NetLog {
    /** この時間（ミリ秒）を超えたら遅いとみなす。 */
    const val SLOW_MS = 1500L
    /** 1 秒あたりこの量（KB）を超えて送っていたら、大きな送信とみなす。 */
    const val BUSY_KB_PER_SEC = 50L
    private const val MAX_BYTES = 2_000_000L
    /** 計測がこれより空いたら（眠っていた・止めていた）、別の異常として数える。 */
    private const val GAP_MS = 10 * 60_000L

    fun judge(s: Sample): Verdict {
        val direct = s.reachMs >= 0 || s.directDnsMs >= 0
        val busy = s.upRate >= BUSY_KB_PER_SEC
        val slow = maxOf(s.reachMs, s.systemDnsMs, s.lineMs) > SLOW_MS
        return when {
            s.net == "none" -> Verdict.NO_NETWORK
            !direct && s.lineMs < 0 -> if (busy) Verdict.JAM else Verdict.NO_INTERNET
            // 端末の覚えている答えで LINE につながることもあるので、LINE より先に見る
            s.systemDnsMs < 0 && s.directDnsMs >= 0 -> if (s.vpn) Verdict.VPN_DNS else Verdict.DNS
            s.lineMs < 0 -> if (busy) Verdict.JAM else Verdict.LINE
            slow -> if (busy) Verdict.JAM else Verdict.SLOW
            else -> Verdict.OK
        }
    }

    // ---- 1 行の形 ----

    private fun clean(s: String) = s.replace(Regex("[\\t\\n\\r;|]"), " ")

    fun format(s: Sample): String = listOf(
        s.at, s.verdict.name, s.net, if (s.validated) 1 else 0, if (s.vpn) 1 else 0, s.signal,
        s.reachMs, s.directDnsMs, s.systemDnsMs, s.lineMs, s.upKb, s.downKb, s.seconds,
        if (s.screenOn) 1 else 0, s.battery, s.milliVolt,
        s.apps.joinToString(";") { "${clean(it.name)}|${it.upKb}|${it.downKb}" },
    ).joinToString("\t")

    /** 読めない行（途中で切れたものなど）は null。 */
    fun parse(line: String): Sample? = runCatching {
        val c = line.split('\t')
        Sample(
            at = c[0].toLong(), verdict = Verdict.valueOf(c[1]), net = c[2], validated = c[3] == "1", vpn = c[4] == "1", signal = c[5].toInt(),
            reachMs = c[6].toLong(), directDnsMs = c[7].toLong(), systemDnsMs = c[8].toLong(), lineMs = c[9].toLong(),
            upKb = c[10].toLong(), downKb = c[11].toLong(), seconds = c[12].toLong(),
            screenOn = c[13] == "1", battery = c[14].toInt(), milliVolt = c[15].toInt(),
            apps = c[16].split(';').filter { it.isNotEmpty() }.map { a -> a.split('|').let { AppTraffic(it[0], it[1].toLong(), it[2].toLong()) } },
        )
    }.getOrNull()

    /** 異常を、続いているものごとにまとめる（新しい順）。 */
    fun incidents(samples: List<Sample>): List<Incident> {
        val out = ArrayList<Incident>()
        var run = ArrayList<Sample>()
        fun close() {
            if (run.isNotEmpty()) {
                // いちばん多かった状態を代表にする（同じ数なら先に起きたほう）
                val verdict = run.groupingBy { it.verdict }.eachCount().maxBy { it.value }.key
                val app = run.flatMap { it.apps }.groupBy { it.name }
                    .map { (n, l) -> AppTraffic(n, l.sumOf { it.upKb }, l.sumOf { it.downKb }) }.maxByOrNull { it.upKb }
                out += Incident(run.first().at, run.last().at, verdict, app)
                run = ArrayList()
            }
        }
        for (s in samples) {
            if (run.isNotEmpty() && s.at - run.last().at > GAP_MS) close()
            if (s.verdict == Verdict.OK) close() else run += s
        }
        close()
        return out.reversed()
    }

    // ---- ファイル（PC からも adb で取れる場所。入れ替えて 2 つまで残す） ----

    private fun dir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "netwatch")

    @Synchronized
    fun append(ctx: Context, s: Sample) {
        val d = dir(ctx).apply { mkdirs() }
        val f = File(d, "log.tsv")
        if (f.length() > MAX_BYTES) f.renameTo(File(d, "log.1.tsv").also { it.delete() })
        f.appendText(format(s) + "\n")
    }

    @Synchronized
    fun read(ctx: Context): List<Sample> = listOf("log.1.tsv", "log.tsv").map { File(dir(ctx), it) }.filter { it.exists() }
        .flatMap { f -> f.useLines { l -> l.mapNotNull(::parse).toList() } }

    @Synchronized
    fun clear(ctx: Context) { dir(ctx).deleteRecursively() }
}
