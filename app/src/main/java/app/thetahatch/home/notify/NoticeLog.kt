package app.thetahatch.home.notify

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * タイムラインに出す LINE の通知の記録。端末の中（アプリの領域）にだけ、7 日分残す。送信はしない。
 * 1 通の通知にまとまった複数のメッセージ（MessagingStyle）は 1 つずつ残す。同じもの（時刻・本文）は 2 度入れない。
 */
object NoticeLog {
    data class Entry(val time: Long, val room: String, val sender: String, val text: String, val shortcut: String?)

    const val KEEP_MS = 7 * 24 * 60 * 60_000L
    private const val FILE = "noticelog.json"
    const val PREF = "lineLog"

    fun enabled(context: Context) = context.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean(PREF, true)

    private fun file(context: Context) = File(context.filesDir, FILE)

    @Synchronized
    fun read(context: Context, from: Long = 0L): List<Entry> = runCatching {
        val a = JSONArray(file(context).takeIf { it.exists() }?.readText() ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Entry(it.getLong("t"), it.optString("r"), it.optString("s"), it.optString("x"), it.optString("c").ifEmpty { null })
        }.filter { it.time >= from }
    }.getOrDefault(emptyList())

    /** 新しいものを足し、7 日より古いものを捨てて保存する。 */
    @Synchronized
    fun add(context: Context, entries: List<Entry>, now: Long = System.currentTimeMillis()) {
        if (entries.isEmpty()) return
        val old = read(context)
        val seen = old.map { it.time to it.text }.toHashSet()
        val merged = (old + entries.filter { (it.time to it.text) !in seen }.distinctBy { it.time to it.text })
            .filter { it.time >= now - KEEP_MS }.sortedBy { it.time }
        val a = JSONArray()
        merged.forEach { e -> a.put(JSONObject().put("t", e.time).put("r", e.room).put("s", e.sender).put("x", e.text.take(500)).put("c", e.shortcut ?: "")) }
        file(context).writeText(a.toString())
    }

    @Synchronized
    fun clear(context: Context) { file(context).delete() }

    /** LINE の通知から記録を取り出す（MessagingStyle なら 1 通ずつ）。 */
    fun entriesOf(sbn: StatusBarNotification): List<Entry> {
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return emptyList()
        val ex = n.extras
        val room = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty()
        @Suppress("DEPRECATION")
        val msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES)?.let { runCatching { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it) }.getOrNull() }
        if (!msgs.isNullOrEmpty()) {
            return msgs.mapNotNull { m ->
                val text = m.text?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Entry(if (m.timestamp > 0) m.timestamp else sbn.postTime, room, m.senderPerson?.name?.toString().orEmpty(), text, n.shortcutId)
            }
        }
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.takeIf { it.isNotBlank() } ?: return emptyList()
        return listOf(Entry(sbn.postTime, room, "", text, n.shortcutId))
    }
}
