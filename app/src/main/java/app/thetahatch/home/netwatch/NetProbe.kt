package app.thetahatch.home.netwatch

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.telephony.TelephonyManager
import app.thetahatch.home.data.AppUsage
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** 端末の通信の状態を 1 回測る。別のスレッドから呼ぶ（長くて 20 秒ほどかかる）。 */
class NetProbe(private val ctx: Context) {
    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "netwatch").apply { isDaemon = true } }
    private val running = HashMap<String, Future<Long>>()
    private var lastAt = SystemClock.elapsedRealtime()
    private var lastTx = TrafficStats.getTotalTxBytes()
    private var lastRx = TrafficStats.getTotalRxBytes()
    private val statsFrom = System.currentTimeMillis() - 24 * 3600_000L
    private var appBase: Map<Int, LongArray> = emptyMap()
    private var appBaseAt = 0L

    fun close() { pool.shutdownNow() }

    fun measure(): Sample {
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val dns = cm.activeNetwork?.let { cm.getLinkProperties(it) }?.dnsServers.orEmpty()
        val net = when {
            caps == null -> "none"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
        var reach = -1L; var direct = -1L; var system = -1L; var line = -1L
        if (caps != null) {
            // 同時に測る（詰まっているときに、順番待ちで長くならないように）
            val a = start("reach") { tcp("8.8.8.8", 443) }
            val b = start("direct") { dns(InetAddress.getByName("8.8.8.8")) }
            val c = start("system") { dns.take(2).firstNotNullOfOrNull { s -> dns(s).takeIf { it >= 0 } } ?: -1 }
            val d = start("line") { tls(LINE_HOST) }
            reach = await(a); direct = await(b); system = await(c); line = await(d)
        }

        val now = SystemClock.elapsedRealtime()
        val tx = TrafficStats.getTotalTxBytes()
        val rx = TrafficStats.getTotalRxBytes()
        val battery = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val raw = Sample(
            at = System.currentTimeMillis(),
            net = net,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            signal = runCatching { ctx.getSystemService(TelephonyManager::class.java).signalStrength?.level }.getOrNull() ?: -1,
            reachMs = reach, directDnsMs = direct, systemDnsMs = system, lineMs = line,
            upKb = ((tx - lastTx) / 1024).coerceAtLeast(0),
            downKb = ((rx - lastRx) / 1024).coerceAtLeast(0),
            seconds = ((now - lastAt) / 1000).coerceAtLeast(1),
            screenOn = ctx.getSystemService(PowerManager::class.java).isInteractive,
            battery = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1,
            milliVolt = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1,
        )
        lastAt = now; lastTx = tx; lastRx = rx
        val verdict = NetLog.judge(raw)
        return raw.copy(verdict = verdict, apps = apps(now, verdict != Verdict.OK || raw.upRate >= NetLog.BUSY_KB_PER_SEC))
    }

    // ---- それぞれの計測（ミリ秒。失敗は -1） ----

    /** 前の分がまだ返らないときは重ねて始めない（名前解決は途中で止められず、スレッドがたまるため）。 */
    private fun start(key: String, work: () -> Long): Future<Long>? {
        if (running[key]?.isDone == false) return null
        return pool.submit(Callable { runCatching(work).getOrDefault(-1L) }).also { running[key] = it }
    }

    private fun await(f: Future<Long>?): Long = if (f == null) -1 else runCatching { f.get(TIMEOUT_MS * 2L, TimeUnit.MILLISECONDS) }.getOrDefault(-1L)

    private inline fun timed(work: () -> Unit): Long {
        val t = SystemClock.elapsedRealtime()
        work()
        return SystemClock.elapsedRealtime() - t
    }

    private fun tcp(ip: String, port: Int): Long = timed { Socket().use { it.connect(InetSocketAddress(ip, port), TIMEOUT_MS) } }

    private fun tls(host: String): Long = timed {
        Socket().use { raw ->
            raw.connect(InetSocketAddress(InetAddress.getByName(host), 443), TIMEOUT_MS)
            raw.soTimeout = TIMEOUT_MS
            (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, 443, true).use { (it as SSLSocket).startHandshake() }
        }
    }

    /** 決まったサーバーへ直接たずねる（端末が覚えている答えを使わない）。 */
    private fun dns(server: InetAddress): Long {
        val query = dnsQuery(LINE_HOST)
        return timed {
            DatagramSocket().use { s ->
                s.soTimeout = DNS_TIMEOUT_MS
                // 1 つ落ちただけで失敗にしないよう、2 回まで
                for (i in 0..1) {
                    s.send(DatagramPacket(query, query.size, server, 53))
                    val r = DatagramPacket(ByteArray(1500), 1500)
                    val ok = runCatching { s.receive(r) }.isSuccess
                    if (ok && r.length > query.size) return@use
                }
                error("no answer")
            }
        }
    }

    // ---- アプリごとの通信量（「使用状況へのアクセス」があるときだけ） ----

    /** want のとき、前に控えたとき（長くて 5 分前）から多く送ったアプリを 3 つ。 */
    private fun apps(now: Long, want: Boolean): List<AppTraffic> {
        if (!AppUsage.hasAccess(ctx)) return emptyList()
        if (!want && now - appBaseAt < BASE_EVERY_MS && appBase.isNotEmpty()) return emptyList()
        val before = appBase
        val after = appBytes()
        if (after.isEmpty()) return emptyList()
        appBase = after; appBaseAt = now
        if (!want || before.isEmpty()) return emptyList()
        return after.mapNotNull { (uid, v) ->
            val b = before[uid] ?: LongArray(2)
            val up = (v[0] - b[0]) / 1024; val down = (v[1] - b[1]) / 1024
            if (up + down < 100) null else Triple(uid, up, down)
        }.sortedByDescending { it.second }.take(3).map { (uid, up, down) -> AppTraffic(appName(uid), up, down) }
    }

    private fun appBytes(): Map<Int, LongArray> {
        val nsm = ctx.getSystemService(NetworkStatsManager::class.java) ?: return emptyMap()
        val out = HashMap<Int, LongArray>()
        val b = NetworkStats.Bucket()
        @Suppress("DEPRECATION")
        for (type in listOf(ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_WIFI)) runCatching {
            nsm.querySummary(type, null, statsFrom, System.currentTimeMillis() + 3600_000L)?.use { s ->
                while (s.hasNextBucket()) {
                    s.getNextBucket(b)
                    val v = out.getOrPut(b.uid) { LongArray(2) }
                    v[0] += b.txBytes; v[1] += b.rxBytes
                }
            }
        }
        return out
    }

    private fun appName(uid: Int): String {
        val pm = ctx.packageManager
        val pkg = if (uid >= 10_000) pm.getPackagesForUid(uid)?.firstOrNull() else null
        return pkg?.let { runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString() }.getOrDefault(it) } ?: "システム"
    }

    companion object {
        private const val LINE_HOST = "legy.line-apps.com"
        private const val TIMEOUT_MS = 6_000
        private const val DNS_TIMEOUT_MS = 2_500
        private const val BASE_EVERY_MS = 5 * 60_000L

        /** 名前（A レコード）をたずねる 1 通。 */
        fun dnsQuery(host: String): ByteArray = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
            host.split('.').forEach { write(it.length); write(it.toByteArray(Charsets.US_ASCII)) }
            write(byteArrayOf(0, 0, 1, 0, 1))
        }.toByteArray()
    }
}

private inline fun <R> NetworkStats.use(block: (NetworkStats) -> R): R = try { block(this) } finally { close() }
