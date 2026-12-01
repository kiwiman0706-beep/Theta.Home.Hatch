package app.thetahatch.home.data

import android.content.Intent
import android.content.SharedPreferences
import app.thetahatch.home.hub.HatchShelf
import org.json.JSONArray
import org.json.JSONObject

/**
 * ホーム画面に貼った付箋（MemoHatch の「メモして貼る」から。約束は app.thetahatch.action.STICK）。
 * 中身は MemoHatch の棚（ピン留め）から最新にする。missing は棚から消えたとき（ピン留めを外した・消した）。
 */
data class Sticky(
    val id: String,
    val title: String,
    val text: String,
    val color: String = "",
    val image: String = "",
    val action: String = "",
    /** 大きさ：s・m・l。 */
    val size: String = "m",
    val missing: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("text", text).put("color", color)
        .put("image", image).put("action", action).put("size", size).put("missing", missing)

    companion object {
        fun fromJson(o: JSONObject) = Sticky(
            o.getString("id"), o.optString("title"), o.optString("text"), o.optString("color"), o.optString("image"),
            o.optString("action"), o.optString("size", "m"), o.optBoolean("missing"),
        )
    }
}

object Stickies {
    const val ACTION = "app.thetahatch.action.STICK"
    private const val KEY = "stickies"
    val SIZES = listOf("s" to "小", "m" to "中", "l" to "大")

    /** STICK の Intent から付箋を作る。id が無い・開き方が intent: でないものは受けない。 */
    fun fromIntent(i: Intent): Sticky? {
        if (i.action != ACTION) return null
        val id = i.getStringExtra("id")?.takeIf { it.isNotBlank() } ?: return null
        val action = i.getStringExtra("action").orEmpty().takeIf { it.startsWith("intent:") }.orEmpty()
        val color = i.getStringExtra("color").orEmpty().takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) }.orEmpty()
        val image = i.getStringExtra("image").orEmpty().takeIf { it.startsWith("content://") }.orEmpty()
        return Sticky(id, i.getStringExtra("title").orEmpty().take(120), i.getStringExtra("text").orEmpty().take(200), color, image, action)
    }

    fun load(prefs: SharedPreferences): List<Sticky> = runCatching {
        val a = JSONArray(prefs.getString(KEY, "[]"))
        (0 until a.length()).map { Sticky.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun save(prefs: SharedPreferences, list: List<Sticky>) {
        prefs.edit().putString(KEY, JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()).apply()
    }

    /** 貼る：同じメモがもう貼ってあれば中身だけ新しく（大きさ・場所はそのまま）、無ければ先頭に。 */
    fun upsert(list: List<Sticky>, s: Sticky): List<Sticky> {
        val i = list.indexOfFirst { it.id == s.id }
        return if (i < 0) listOf(s) + list else list.toMutableList().also { it[i] = s.copy(size = list[i].size) }
    }

    /** 棚（ピン留めのメモ）で中身を新しくする。棚に無いものは missing。shelf が読めない（null）ときは変えない。 */
    fun merge(list: List<Sticky>, shelf: List<HatchShelf.Item>?): List<Sticky> {
        if (shelf == null) return list
        return list.map { s ->
            val it = shelf.firstOrNull { item -> item.id == s.id } ?: return@map s.copy(missing = true)
            s.copy(
                title = it.title, text = it.text.take(200), image = it.image,
                color = it.color.takeIf { c -> c.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: s.color,
                action = it.action.ifEmpty { s.action }, missing = false,
            )
        }
    }
}
