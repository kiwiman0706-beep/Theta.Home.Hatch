package app.thetahatch.home.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.util.Calendar

/** タイムラインに並べるものの種類（段階 1 は写真・動画。メモ・通話・DL・予定・通知はあとから）。 */
enum class TimelineKind(val label: String) {
    PHOTO("写真"),
    VIDEO("動画"),
}

/** タイムラインの 1 つ。time はミリ秒。uri を押すと開く。 */
data class TimelineItem(
    val kind: TimelineKind,
    val time: Long,
    val title: String,
    val uri: Uri? = null,
    val mime: String? = null,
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

    /** すべての取り出し口から読む（通信しない。メインスレッドでは呼ばない）。 */
    fun load(context: Context, now: Long, days: Int): List<TimelineItem> = media(context, since(now, days))
}
