package app.thetahatch.home.data

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * ホームで探した言葉の記録（タイムラインに出す）。端末の中（設定の置き場所）に 7 日分・300 件まで。送信はしない。
 * 同じ言葉を 5 分以内にもう一度探したときは、2 度入れない。
 */
object SearchLog {
    data class Entry(val time: Long, val text: String)

    private const val KEY = "searchLog"
    const val KEEP_MS = 7 * 24 * 60 * 60_000L

    fun read(prefs: SharedPreferences, from: Long = 0L): List<Entry> = runCatching {
        val a = JSONArray(prefs.getString(KEY, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Entry(it.getLong("t"), it.optString("q")) }.filter { it.time >= from }
    }.getOrDefault(emptyList())

    fun add(prefs: SharedPreferences, text: String, now: Long = System.currentTimeMillis()) {
        val q = text.trim().take(100)
        if (q.length < 2) return
        val old = read(prefs).filter { it.time >= now - KEEP_MS }
        if (old.any { it.text == q && now - it.time < 5 * 60_000 }) return
        val list = (old + Entry(now, q)).takeLast(300)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("t", it.time).put("q", it.text)) }
        prefs.edit().putString(KEY, a.toString()).apply()
    }

    fun clear(prefs: SharedPreferences) { prefs.edit().remove(KEY).apply() }
}
