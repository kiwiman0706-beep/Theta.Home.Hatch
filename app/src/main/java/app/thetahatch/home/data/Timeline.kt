package app.thetahatch.home.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.util.Calendar

/** タイムラインに並べるものの種類（メモ・DL・予定はあとから）。 */
enum class TimelineKind(val label: String) {
    PHOTO("写真"),
    VIDEO("動画"),
    /** 通話（着信・発信・不在）と、その録音（Galaxy の自動録音）を 1 組で。 */
    CALL("通話"),
    /** 届いた LINE の通知（端末の中に 7 日分だけ残したもの）。 */
    LINE("LINE"),
    /** カレンダーの予定（全画面の広い画面では左の列に）。 */
    EVENT("予定"),
    /** ホームで探した言葉。 */
    SEARCH("検索"),
    /** 作った・直したファイル（端末の Documents・Download と Google ドライブ）。 */
    FILE("ファイル"),
}

/** 通話の向き。 */
enum class CallDir { IN, OUT, MISSED, REJECTED, RECORDING_ONLY }

/** タイムラインの 1 つ。time はミリ秒。uri を押すと開く。 */
data class TimelineItem(
    val kind: TimelineKind,
    val time: Long,
    val title: String,
    val uri: Uri? = null,
    val mime: String? = null,
    /** 補い（通話の番号・LINE の送り主と本文など）。 */
    val sub: String = "",
    /** 通話：向きと長さ（秒）、録音のファイル。 */
    val dir: CallDir? = null,
    val seconds: Long = 0,
    val recording: Uri? = null,
    /** LINE：トークのショートカット（押すとそのトークを開く）。 */
    val shortcut: String? = null,
    /** 予定：カレンダーの色・終わり・終日・予定の id。 */
    val color: Int = 0,
    val end: Long = 0,
    val allDay: Boolean = false,
    val eventId: Long = 0,
)

/** 画面の 1 行：日の見出し・1 つ・束（続けて撮った写真・動画）。 */
sealed class TimelineRow {
    data class Day(val start: Long, val label: String) : TimelineRow()
    data class One(val item: TimelineItem) : TimelineRow()
    data class Stack(val items: List<TimelineItem>) : TimelineRow()
}

/**
 * 作ったもの・起きたことを、ここ数日分だけ新しい順に並べる（docs/ROADMAP_TIMELINE.md）。
 * 取り出し口（[sources]）ごとに読み、[build] で日ごと・束ねて行にする。保存はしない。
 */
object Timeline {
    const val DAY = 24 * 60 * 60_000L
    /** この間をあけずに続いた写真・動画は束ねる。 */
    const val STACK_GAP = 30 * 60_000L
    /** これ以上続いたら束ねる（2 つまではそのまま並べる）。 */
    const val STACK_MIN = 3

    fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** 何日分の始まり（今日を含めて days 日）。 */
    fun since(now: Long, days: Int): Long = startOfDay(now) - (days - 1) * DAY

    fun dayLabel(start: Long, now: Long): String {
        val today = startOfDay(now)
        return when (start) {
            today -> "今日"
            today - DAY -> "昨日"
            else -> Calendar.getInstance().apply { timeInMillis = start }.let { c ->
                "%d/%d（%s）".format(c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), "日月火水木金土"[c.get(Calendar.DAY_OF_WEEK) - 1])
            }
        }
    }

    private fun stackable(k: TimelineKind) = k == TimelineKind.PHOTO || k == TimelineKind.VIDEO

    /** 選んだ種類・期間のものを、日の見出し・束にまとめて新しい順に。 */
    fun build(items: List<TimelineItem>, kinds: Set<TimelineKind>, now: Long, days: Int): List<TimelineRow> {
        val from = since(now, days)
        val list = items.filter { it.kind in kinds && it.time >= from && it.time <= now + DAY }.sortedByDescending { it.time }
        val out = ArrayList<TimelineRow>()
        var day = Long.MIN_VALUE
        var run = ArrayList<TimelineItem>()
        fun flush() {
            if (run.size >= STACK_MIN) out += TimelineRow.Stack(run.toList()) else run.forEach { out += TimelineRow.One(it) }
            run = ArrayList()
        }
        for (it in list) {
            val d = startOfDay(it.time)
            if (d != day) {
                flush()
                day = d
                out += TimelineRow.Day(d, dayLabel(d, now))
            }
            val last = run.lastOrNull()
            if (stackable(it.kind) && (last == null || last.time - it.time <= STACK_GAP)) run += it
            else {
                flush()
                if (stackable(it.kind)) run += it else out += TimelineRow.One(it)
            }
        }
        flush()
        return out
    }

    /** 取り出し口：端末の写真・動画（撮った時刻。無ければ更新した時刻）。 */
    fun media(context: Context, from: Long): List<TimelineItem> {
        val out = ArrayList<TimelineItem>()
        listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to TimelineKind.PHOTO,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to TimelineKind.VIDEO,
        ).forEach { (base, kind) ->
            val cols = arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED,
            )
            // 撮った時刻か、更新した時刻が期間の中
            val sel = "(${MediaStore.MediaColumns.DATE_TAKEN} >= ? OR ${MediaStore.MediaColumns.DATE_MODIFIED} >= ?)"
            runCatching {
                context.contentResolver.query(base, cols, sel, arrayOf(from.toString(), (from / 1000).toString()), "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
                    while (c.moveToNext() && out.size < 2000) {
                        val taken = c.getLong(3)
                        val t = if (taken > 0) taken else c.getLong(4) * 1000
                        out += TimelineItem(kind, t, c.getString(1) ?: "", ContentUris.withAppendedId(base, c.getLong(0)), c.getString(2))
                    }
                }
            }
        }
        return out
    }

    /** 通話の録音（Galaxy の自動録音は Recordings/Call に入る）。名前・時刻・URI。 */
    data class Recording(val uri: Uri, val name: String, val time: Long)

    fun recordings(context: Context, from: Long): List<Recording> {
        val out = ArrayList<Recording>()
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val cols = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.RELATIVE_PATH)
        val sel = "${MediaStore.MediaColumns.DATE_MODIFIED} >= ? AND (${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?)"
        runCatching {
            context.contentResolver.query(base, cols, sel, arrayOf((from / 1000).toString(), "%Recordings/Call%", "%Call%"), null)?.use { c ->
                while (c.moveToNext()) out += Recording(ContentUris.withAppendedId(base, c.getLong(0)), c.getString(1) ?: "", c.getLong(2) * 1000)
            }
        }
        return out
    }

    /** 通話の記録（通話履歴の許可があるときだけ）。 */
    data class Call(val time: Long, val seconds: Long, val dir: CallDir, val name: String, val number: String)

    fun callLog(context: Context, from: Long): List<Call> {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) != android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = ArrayList<Call>()
        val cols = arrayOf(android.provider.CallLog.Calls.DATE, android.provider.CallLog.Calls.DURATION, android.provider.CallLog.Calls.TYPE,
            android.provider.CallLog.Calls.CACHED_NAME, android.provider.CallLog.Calls.NUMBER)
        runCatching {
            context.contentResolver.query(android.provider.CallLog.Calls.CONTENT_URI, cols, "${android.provider.CallLog.Calls.DATE} >= ?", arrayOf(from.toString()), "${android.provider.CallLog.Calls.DATE} DESC")?.use { c ->
                while (c.moveToNext()) {
                    val dir = when (c.getInt(2)) {
                        android.provider.CallLog.Calls.INCOMING_TYPE -> CallDir.IN
                        android.provider.CallLog.Calls.OUTGOING_TYPE -> CallDir.OUT
                        android.provider.CallLog.Calls.REJECTED_TYPE, android.provider.CallLog.Calls.BLOCKED_TYPE -> CallDir.REJECTED
                        else -> CallDir.MISSED
                    }
                    out += Call(c.getLong(0), c.getLong(1), dir, c.getString(3).orEmpty(), c.getString(4).orEmpty())
                }
            }
        }
        return out
    }

    /**
     * 通話と録音を 1 組にする。録音のファイルは通話が終わったころに書かれるので、
     * 「通話の始まり − 1 分」〜「終わり ＋ 3 分」に書かれた、いちばん近い録音を選ぶ（1 つの録音は 1 回だけ使う）。
     * 組にならなかった録音は、録音だけの通話として出す。
     */
    fun pairCalls(calls: List<Call>, recs: List<Recording>): List<TimelineItem> {
        val left = recs.toMutableList()
        val items = calls.map { c ->
            val end = c.time + c.seconds * 1000
            val rec = if (c.seconds > 0) left.filter { it.time in (c.time - 60_000)..(end + 180_000) }.minByOrNull { kotlin.math.abs(it.time - end) } else null
            rec?.let { left.remove(it) }
            TimelineItem(
                TimelineKind.CALL, c.time, c.name.ifEmpty { c.number.ifEmpty { "非通知" } },
                sub = if (c.name.isNotEmpty()) c.number else "", dir = c.dir, seconds = c.seconds, recording = rec?.uri,
            )
        }
        return items + left.map { r ->
            TimelineItem(TimelineKind.CALL, r.time, recordingName(r.name), dir = CallDir.RECORDING_ONLY, recording = r.uri, mime = "audio/*")
        }
    }

    /** 録音のファイル名から相手の名前を取り出す（「通話録音 山田_241215_103000.m4a」など）。取れなければファイル名。 */
    fun recordingName(file: String): String {
        val base = file.substringBeforeLast('.').replace(Regex("^(通話録音|Call recording|Call)[ _-]*", RegexOption.IGNORE_CASE), "")
        return base.replace(Regex("[_ -]+\\d{6}[_ -]\\d{4,6}$"), "").ifBlank { file }
    }

    /** LINE の通知の記録（端末の中に残したもの）。 */
    fun line(context: Context, from: Long): List<TimelineItem> =
        app.thetahatch.home.notify.NoticeLog.read(context, from).map { e ->
            TimelineItem(TimelineKind.LINE, e.time, e.room.ifEmpty { "LINE" }, sub = listOf(e.sender, e.text).filter { it.isNotEmpty() && it != e.room }.joinToString("：").ifEmpty { e.text }, shortcut = e.shortcut)
        }

    /** すべての取り出し口から読む（通信しない。メインスレッドでは呼ばない）。 */
    /** カレンダーの予定（予定の読み取りの許可があるときだけ）。期間の始まり〜明日の終わりまで。 */
    fun events(context: Context, from: Long, now: Long): List<TimelineItem> {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
        return runCatching { app.thetahatch.home.data.Calendar.range(context, from, startOfDay(now) + 2 * DAY) }.getOrDefault(emptyList()).map { e ->
            TimelineItem(
                TimelineKind.EVENT, e.localBegin, e.title.ifBlank { "（題なし）" }, sub = e.location.orEmpty(),
                color = e.color, end = e.localEnd, allDay = e.allDay, eventId = e.eventId,
            )
        }
    }

    /** 文書として扱うファイルか（写真・動画・音は別の種類で出す）。 */
    fun isDocument(name: String, mime: String?): Boolean {
        val m = mime.orEmpty()
        if (m.startsWith("image/") || m.startsWith("video/") || m.startsWith("audio/")) return false
        val ext = name.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)
        return ext in DOC_EXT || m == "application/pdf" || m.startsWith("text/") || m.contains("officedocument") || m.contains("msword") || m.contains("ms-excel") || m.contains("ms-powerpoint")
    }

    private val DOC_EXT = setOf(
        "pdf", "doc", "docx", "odt", "rtf", "txt", "md", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp",
        "hwp", "pages", "numbers", "key", "epub",
    )

    /** 1 つのファイルから「作成」「更新」の項目を作る（作ってすぐ直したものは作成だけ）。 */
    fun fileItems(name: String, created: Long, modified: Long, from: Long, uri: Uri?, mime: String?, where: String): List<TimelineItem> {
        val out = ArrayList<TimelineItem>(2)
        if (created >= from && created > 0) out += TimelineItem(TimelineKind.FILE, created, name, uri, mime, sub = "作成" + where)
        if (modified >= from && modified - created > 5 * 60_000) out += TimelineItem(TimelineKind.FILE, modified, name, uri, mime, sub = "更新" + where)
        return out
    }

    /** 端末の Documents・Download で、作った・直した文書（すべてのファイルの許可があるとき）。 */
    fun files(context: Context, from: Long): List<TimelineItem> {
        val out = ArrayList<TimelineItem>()
        val base = MediaStore.Files.getContentUri("external")
        val cols = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.RELATIVE_PATH,
        )
        val sel = "(${MediaStore.MediaColumns.DATE_ADDED} >= ? OR ${MediaStore.MediaColumns.DATE_MODIFIED} >= ?) AND " +
            "(${MediaStore.MediaColumns.RELATIVE_PATH} LIKE 'Documents/%' OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE 'Download/%')"
        val s = (from / 1000).toString()
        runCatching {
            context.contentResolver.query(base, cols, sel, arrayOf(s, s), "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
                while (c.moveToNext() && out.size < 500) {
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (!isDocument(name, mime)) continue
                    val dir = (c.getString(5) ?: "").trimEnd('/').substringBefore('/')
                    out += fileItems(name, c.getLong(3) * 1000, c.getLong(4) * 1000, from, ContentUris.withAppendedId(base, c.getLong(0)), mime, " · " + dir)
                }
            }
        }
        return out
    }

    /** Google ドライブの分（読み込みのたびに聞かない。5 分は前の結果を使う。つながらないときは前の結果）。 */
    @Volatile private var driveCache: Triple<Long, Long, List<TimelineItem>>? = null

    fun driveFiles(from: Long, now: Long, fetch: () -> List<TimelineItem>): List<TimelineItem> {
        driveCache?.let { (f, at, list) -> if (f == from && now - at < 5 * 60_000) return list }
        return runCatching(fetch).getOrNull()?.also { driveCache = Triple(from, now, it) } ?: driveCache?.third.orEmpty().filter { it.time >= from }
    }

    /** ホームで探した言葉。 */
    fun searches(context: Context, from: Long): List<TimelineItem> =
        SearchLog.read(context.getSharedPreferences("home", Context.MODE_PRIVATE), from).map { TimelineItem(TimelineKind.SEARCH, it.time, it.text) }

    /** 試験用：読み込む代わりに出すもの。 */
    @androidx.annotation.VisibleForTesting
    var fake: List<TimelineItem>? = null

    fun load(context: Context, now: Long, days: Int): List<TimelineItem> {
        fake?.let { return it }
        val from = since(now, days)
        return media(context, from) + pairCalls(callLog(context, from), recordings(context, from)) + line(context, from) +
            events(context, from, now) + searches(context, from) + files(context, from)
    }
}
