package app.thetahatch.home.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * アプリのアイコンを世界観に合わせた 3 色（地・基本・アクセント）にする。
 * まず「型（マスク）」を作り、表示のときに設定の 3 色で塗る。型は色に依らないので、テーマや配色を変えても作り直さない。
 * 型の作り：地＝黒 (0,0,0)、基本＝赤 (255,0,0)、アクセント＝緑 (0,255,0)。塗るときは赤と緑の量で 3 色を混ぜる（[threeTone]）。
 * - local：端末内で色の違いから 3 段に分ける（無料・すぐ）
 * - gemini：Gemini に 3 色で描き直してもらう（形を整理してくれる。1 アプリ 1 回の呼び出し）
 * 0.15 までの 2 色の型（白地に黒）も読める（基本だけの型として使う）。
 */
object IconStyle {
    const val ORIGINAL = "original"
    const val MONO = "mono"
    const val LOCAL = "local"
    const val GEMINI = "gemini"
    /** テーマの画風・配色のまま Gemini に描いてもらう（フルカラー。塗り替えない）。 */
    const val THEME = "theme"

    const val DEFAULT_MODEL = "gemini-3.1-flash-image"
    private val FALLBACK_MODELS = listOf("gemini-3.1-flash-image", "gemini-2.5-flash-image")

    /**
     * 画像を描かせるときに試すモデル。設定のモデルが画像を返せない名前（gemini-2.5-flash など、シリーズで共通の文字用のもの）なら、
     * 画像用のモデルだけを使う。
     */
    fun imageModels(model: String): List<String> =
        ((if (model.contains("image", ignoreCase = true)) listOf(model) else emptyList()) + FALLBACK_MODELS).distinct()

    /** 画像に使うモデル（設定の画面に出す）。 */
    fun imageModel(model: String): String = imageModels(model).first()
    private const val SIZE = 192

    /** 型の作り（テーマの作りごと）。hud は前からのもので、保存場所も前のまま。 */
    const val FAMILY_HUD = "hud"
    const val FAMILY_PIXEL = "pixel"
    const val FAMILY_ROUND = "round"
    const val FAMILY_LINE = "line"

    /** テーマの名前から、アイコンの型の作りを決める。 */
    fun family(theme: String): String = when (theme) {
        "term", "lcd" -> FAMILY_PIXEL
        "pop", "soft", "dusk", "note", "gazee", "window" -> FAMILY_ROUND
        "braun", "studio" -> FAMILY_LINE
        else -> FAMILY_HUD
    }

    private const val COLORS =
        "Output a square 1:1 image using ONLY three flat colors: pure white (#FFFFFF) for the background, " +
            "pure black (#000000) for the main symbol, and pure red (#FF0000) for one small accent part " +
            "(for example a dot, an inner detail or a highlight that was a different color in the original). " +
            "Keep the recognizable silhouette or logo shape of the original so people can still tell which app it is. " +
            "Remove gradients, shadows, textures and small text. Centered with some margin. " +
            "No border, no frame, no extra elements, no other colors."

    private val PROMPTS = mapOf(
        FAMILY_HUD to "Redraw this app icon as a minimal three-tone stencil for a dark sci-fi HUD launcher. " +
            "Use bold, clean, flat geometric shapes with straight edges and sharp corners, like a cockpit instrument label. " + COLORS,
        FAMILY_PIXEL to "Redraw this app icon as 1-bit style pixel art for a retro green-screen terminal and a handheld LCD game console. " +
            "Use a coarse grid of about 20 x 20 big square pixels, hard stair-stepped edges, no anti-aliasing, no curves smoother than the pixel grid. " +
            "Think of an 8-bit computer or an old pocket game. " + COLORS,
        FAMILY_ROUND to "Redraw this app icon as a cute, friendly sticker-style symbol for a pastel, soft and playful launcher. " +
            "Use chunky rounded shapes with soft round corners and a thick, even outline, simple and bubbly like a kawaii icon set. " + COLORS,
        FAMILY_LINE to "Redraw this app icon as a calm, minimal functionalist symbol in the spirit of 1960s German product design (Dieter Rams). " +
            "Use simple circles, rounded rectangles and thin even strokes with generous negative space, precise and quiet, no decoration. " + COLORS,
    )

    private fun promptFor(family: String) = PROMPTS[family] ?: PROMPTS.getValue(FAMILY_HUD)

    private val BG = Color.BLACK
    private val BASE = Color.RED
    private val ACCENT = Color.GREEN

    private fun hash(appKey: String) = MessageDigest.getInstance("SHA-1").digest(appKey.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Gemini で作った 3 色の型の保存場所。アプリごと・作りごとに 1 枚（hud は前からの場所）。 */
    fun cacheFile(context: Context, appKey: String, family: String = FAMILY_HUD): File =
        File(File(context.filesDir, dirOf(family)).apply { mkdirs() }, hash(appKey) + ".png")

    fun dirOf(family: String) = if (family == FAMILY_HUD) "icons3" else "icons3-$family"

    val FAMILIES = listOf(FAMILY_HUD, FAMILY_PIXEL, FAMILY_ROUND, FAMILY_LINE)

    /** テーマの絵（フルカラー）の保存場所の名前。テーマごとに作る。 */
    fun fullFamily(theme: String) = "full-$theme"
    fun isFull(family: String) = family.startsWith("full-")

    /** テーマの絵（フルカラー）。そのテーマのものだけ（ほかの型には代えない）。 */
    fun cachedFull(context: Context, appKey: String, family: String): Bitmap? =
        cacheFile(context, appKey, family).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** テーマの絵の保存場所すべて（消すとき）。 */
    fun fullDirs(context: Context): List<File> = context.filesDir.listFiles()?.filter { it.isDirectory && it.name.startsWith("icons3-full-") }.orEmpty()

    /**
     * テーマの絵の頼み方。テーマごとの画風を言葉で伝える（実在の製品の名前は使わない）。
     * 知らないテーマは、配色（地・主な色・2 色目・3 色目）から組み立てる。
     */
    private val FULL_PROMPTS = mapOf(
        "gazee" to "Redraw this app icon as a playful 1990s desktop operating system icon: a chunky isometric 3D object (seen from slightly above, about 30 degrees) " +
            "that stands for the app, with a thick black outline, saturated colors with soft gradients, a bright highlight on the top faces " +
            "and a small soft drop shadow to the lower right, on a plain light grey (#E9E9E9) background. Glossy, slightly exaggerated, toy-like proportions.",
        "dusk" to "Redraw this app icon as a glowing glass symbol: simple shapes drawn with coral (#FF8E7E) and mint (#86D9C4) neon lines with a soft outer glow, " +
            "a faint lilac (#D69BE8) accent, on a dark teal glass background (#2C4346) with a subtle lighter highlight at the top.",
        "note" to "Redraw this app icon as a cute planner sticker: a simple friendly symbol with a thick dark navy (#1F2340) outline, flat pastel fills " +
            "(periwinkle #A9B8F0, mint #A8E6C1, pink #F6B8C8, butter yellow #F7DC8A) and a small white highlight, on a plain white (#FFFFFF) background. Kawaii but tidy.",
        // Theta OS の SECURED（themes/secured.json の icons.prompt）と同じ頼み方
        "aurum" to "Redraw this app icon as a premium embossed emblem for a formal, high-security government agency desktop: " +
            "the app's main motif as a polished gold metal symbol with a subtle bevel, fine engraved edges and soft warm highlights, " +
            "centered on a deep navy blue velvet background with a faint cool blue glow behind the symbol. Serious and elegant, sci-fi but restrained.",
        "studio" to "Redraw this app icon as a minimal technical line icon: thin charcoal (#141618) strokes of even weight, simple geometric construction " +
            "like a clean CAD wireframe with a subtle soft shadow beneath, on a plain light gray (#E6E8EA) background. Precise, calm, minimal.",
        "window" to "Redraw this app icon as a cute retro computer icon: chunky shapes with a thick dark brown (#3B2C27) outline, flat fills in orange (#F5A33A), " +
            "periwinkle (#7C8DF2) and pink (#F28DB2), on a cream (#FFF8EA) background.",
    )
    private const val FULL_RULES = " Keep the main motif of the original icon so it stays recognizable. Fill the whole square edge to edge with the background; " +
        "no rounded mask, no frame, no text, no letters, no logos. Output a single square 1:1 image."

    fun fullPrompt(theme: String, colors: List<String>): String =
        (FULL_PROMPTS[theme] ?: ("Redraw this app icon as a clean modern icon in the colors of this launcher theme: background ${colors[0]}, " +
            "main color ${colors[1]}, second color ${colors[2]}, third color ${colors[3]}, text color ${colors[4]}. Simple shapes, consistent line weight.")) + FULL_RULES

    /** Gemini にテーマの絵（フルカラー）を描いてもらい、192px にする。通信するのでメインスレッドでは呼ばない。 */
    fun geminiFull(apiKey: String, model: String, icon: Bitmap?, prompt: String): Bitmap {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        // 元の絵が無いとき（ボタンの絵柄）は、言葉だけで頼む
        if (icon != null) {
            val png = ByteArrayOutputStream().also { onWhite(icon, SIZE).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/png").put("data", Base64.encodeToString(png, Base64.NO_WRAP))))
        }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
            .toString()
        var last: Exception? = null
        for (m in imageModels(model)) {
            try {
                val img = call(apiKey, m, body)
                return Bitmap.createScaledBitmap(img, SIZE, SIZE, true)
            } catch (e: ModelNotFound) {
                last = e
            }
        }
        throw last ?: IOException("Gemini を呼べませんでした")
    }

    /**
     * ボタンの絵柄（Glyph の名前）が表すもの。テーマの絵のとき、これを Gemini に言葉で伝えて描いてもらう。
     */
    val GLYPH_MEANING = mapOf(
        "SEARCH" to "search (a magnifying glass)", "PIN" to "pin (a push pin)", "CLOSE" to "close (an X mark)",
        "BACK" to "back (a left-pointing arrow)", "PLUS" to "add (a plus sign)", "GEAR" to "settings (a gear)",
        "LIST" to "a checklist", "GRID" to "all apps (a 2x2 grid of squares)", "FOLDER" to "a folder", "MIC" to "a microphone",
        "CALENDAR" to "a calendar", "MAIL" to "mail (an envelope)", "CHAT" to "chat (a speech bubble)", "PERSON" to "a person",
        "LINK" to "a link (chain links)", "CLIP" to "a clipboard", "CAMERA" to "a camera", "HATCH" to "a hatching egg",
        "GLOBE" to "the web (a globe)", "FILE" to "a document (a sheet of paper)", "STAR" to "a star", "HOME" to "a house",
        "MUSIC" to "music (a musical note)", "IMAGE" to "a photo (a picture frame with mountains)", "WORK" to "a briefcase",
        "HEART" to "a heart", "CLOCK" to "a clock", "CART" to "a shopping cart", "GAME" to "a game controller",
        "BOOK" to "a book", "CAR" to "a car", "PENCIL" to "handwriting (a pencil)",
        "SUN" to "the weather (a sun)", "PHONE" to "a smartphone", "BELL" to "notifications (a bell)",
    )

    /** ボタンの絵柄の保存場所（テーマの絵と同じ場所に、名前を分けて）。 */
    fun glyphFile(context: Context, family: String, name: String): File =
        File(File(context.filesDir, dirOf(family)).also { it.mkdirs() }, "glyph-$name.png")

    private val glyphCache = android.util.LruCache<String, Bitmap>(64)
    private val glyphMissing = java.util.Collections.synchronizedSet(HashSet<String>())

    /** ボタンの絵柄（作ってあれば）。作り直したら version を上げて読み直す。 */
    fun glyphArt(context: Context, family: String, name: String, version: Int): Bitmap? {
        val k = "$family/$name/$version"
        glyphCache.get(k)?.let { return it }
        if (k in glyphMissing) return null
        val b = glyphFile(context, family, name).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.let(::trim)
        if (b == null) glyphMissing += k else glyphCache.put(k, b)
        return b
    }

    /** ボタンの絵柄の頼み方：テーマの画風で、白い地の上に記号を 1 つ（地は後で抜く）。 */
    fun glyphPrompt(theme: String, colors: List<String>, meaning: String): String {
        val style = fullPrompt(theme, colors).substringBefore(FULL_RULES).removePrefix("Redraw this app icon as ")
            .substringBefore(", on a plain").substringBefore(", on a dark").substringBefore(", on a cream").substringBefore(", on a deep").substringBefore(", centered on").substringBefore(" Fill the whole")
        return "Draw a single small user-interface icon that means: $meaning. Style: $style. " +
            "Put it alone in the center on a pure white (#FFFFFF) background with generous empty margin, no shadow on the background, " +
            "no frame, no tile, no text, no letters. Bold and readable even when shown very small. Output a square 1:1 image."
    }

    /**
     * 周りの透明な余白を切り詰める（絵が小さく描かれても、枠いっぱいに出るように）。正方形にそろえ、少しだけ余白を残す。
     * 透明なところが無い（地を抜けなかった）絵はそのまま。
     */
    fun trim(img: Bitmap): Bitmap {
        val w = img.width
        val h = img.height
        val px = IntArray(w * h).also { img.getPixels(it, 0, w, 0, 0, w, h) }
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) for (x in 0 until w) if (Color.alpha(px[y * w + x]) > 24) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        if (r < 0 || (l == 0 && t == 0 && r == w - 1 && b == h - 1)) return img
        val side = maxOf(r - l + 1, b - t + 1)
        val pad = (side * 0.04f).toInt()
        val out = Bitmap.createBitmap(side + pad * 2, side + pad * 2, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            img, android.graphics.Rect(l, t, r + 1, b + 1),
            android.graphics.Rect(pad + (side - (r - l + 1)) / 2, pad + (side - (b - t + 1)) / 2, pad + (side - (r - l + 1)) / 2 + (r - l + 1), pad + (side - (b - t + 1)) / 2 + (b - t + 1)),
            null,
        )
        return out
    }

    /** 白い地を透明にする（端からつながった白に近い色だけ。絵の中の白は残す）。 */
    fun cutout(img: Bitmap): Bitmap {
        val w = img.width
        val h = img.height
        val px = IntArray(w * h).also { img.getPixels(it, 0, w, 0, 0, w, h) }
        fun white(c: Int) = Color.red(c) > 228 && Color.green(c) > 228 && Color.blue(c) > 228
        val seen = BooleanArray(w * h)
        val stack = ArrayDeque<Int>()
        for (x in 0 until w) { stack.add(x); stack.add((h - 1) * w + x) }
        for (y in 0 until h) { stack.add(y * w); stack.add(y * w + w - 1) }
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            if (seen[i] || !white(px[i])) continue
            seen[i] = true
            px[i] = 0
            val x = i % w
            val y = i / w
            if (x > 0) stack.add(i - 1)
            if (x < w - 1) stack.add(i + 1)
            if (y > 0) stack.add(i - w)
            if (y < h - 1) stack.add(i + w)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
    }

    /** 0.15 までの 2 色の型（白地に黒）。 */
    fun legacyFile(context: Context, appKey: String): File = File(File(context.filesDir, "icons"), hash(appKey) + ".png")

    /** Gemini の型。その作りのものが無ければ hud の型、それも無ければ前の 2 色の型を基本だけの型にして使う。 */
    fun cached(context: Context, appKey: String, family: String = FAMILY_HUD): Bitmap? {
        if (family != FAMILY_HUD) cacheFile(context, appKey, family).takeIf { it.exists() }?.let { f -> BitmapFactory.decodeFile(f.path)?.let { return it } }
        cacheFile(context, appKey).takeIf { it.exists() }?.let { f -> BitmapFactory.decodeFile(f.path)?.let { return it } }
        val old = legacyFile(context, appKey).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } ?: return null
        return fromLegacy(old)
    }

    /** 白地に黒の型 → 地＝黒・基本＝赤。 */
    fun fromLegacy(m: Bitmap): Bitmap {
        val w = m.width
        val h = m.height
        val px = IntArray(w * h)
        m.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) px[i] = if (lum(px[i]) < 128) BASE else BG
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    /** 端末内で作った型は、作り直さないようメモリに置いておく。 */
    private val localCache = android.util.LruCache<String, Bitmap>(400)

    fun localMaskCached(appKey: String, icon: Bitmap): Bitmap =
        localCache.get(appKey) ?: localMask(icon).also { localCache.put(appKey, it) }

    /**
     * 3 色の型を作る。透明な部分は必ず地。不透明な部分では一番多い色を「アイコンの地」とみなし、それと色が大きく違う部分を形にする。
     * 形の中でもう一度一番多い色を「基本」とし、それと大きく違う部分を「アクセント」にする（少なすぎる・多すぎるときはアクセント無し）。
     * 形が多すぎる（写真のようなアイコン）ときは、明るさで 2 段に分けて基本だけにする。
     */
    fun localMask(icon: Bitmap): Bitmap {
        val src = Bitmap.createScaledBitmap(icon, SIZE, SIZE, true)
        val n = SIZE * SIZE
        val px = IntArray(n)
        src.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val opaque = BooleanArray(n) { Color.alpha(px[it]) >= 128 }
        val opaqueCount = opaque.count { it }
        val out = IntArray(n) { BG }
        if (opaqueCount == 0) return Bitmap.createBitmap(out, SIZE, SIZE, Bitmap.Config.ARGB_8888)

        val bg = dominant(px) { opaque[it] }
        val shape = BooleanArray(n) { opaque[it] && far(px[it], bg) }
        val shapeCount = shape.count { it }
        if (shapeCount <= opaqueCount * 0.6) {
            // 形の中の一番多い色が基本、それと違う色がアクセント
            val base = dominant(px) { shape[it] }
            // 地と基本の境目のにじみ（2 色を混ぜた色）はアクセントにしない
            val accent = BooleanArray(n) { shape[it] && far(px[it], base) && !between(px[it], bg, base) }
            val ac = accent.count { it }
            val useAccent = ac >= shapeCount * 0.04 && ac <= shapeCount * 0.6
            for (i in 0 until n) if (shape[i]) out[i] = if (useAccent && accent[i]) ACCENT else BASE
            return Bitmap.createBitmap(out, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        }

        // 地の色がはっきりしないアイコン：不透明な部分を明るさで 2 段に分け、少ない方を基本にする
        val l = IntArray(n) { lum(px[it]) }
        val t = otsu(l.filterIndexed { i, _ -> opaque[i] }.toIntArray())
        val darkCount = (0 until n).count { opaque[it] && l[it] < t }
        val darkIsShape = darkCount <= opaqueCount / 2
        for (i in 0 until n) if (opaque[i] && (l[i] < t) == darkIsShape) out[i] = BASE
        return Bitmap.createBitmap(out, SIZE, SIZE, Bitmap.Config.ARGB_8888)
    }

    /** いちばん多い色（各色 16 段に丸めて数える）。 */
    private fun dominant(px: IntArray, take: (Int) -> Boolean): Int {
        val counts = HashMap<Int, Int>()
        for (i in px.indices) if (take(i)) {
            val c = px[i]
            val q = (Color.red(c) shr 4 shl 8) or (Color.green(c) shr 4 shl 4) or (Color.blue(c) shr 4)
            counts[q] = (counts[q] ?: 0) + 1
        }
        val mode = counts.maxByOrNull { it.value }?.key ?: return Color.WHITE
        return Color.rgb(((mode shr 8) and 15) * 16 + 8, ((mode shr 4) and 15) * 16 + 8, (mode and 15) * 16 + 8)
    }

    /** c が a と b を混ぜた色に近いか（線分 a–b までの距離が近い）。 */
    private fun between(c: Int, a: Int, b: Int): Boolean {
        val ax = Color.red(a).toFloat(); val ay = Color.green(a).toFloat(); val az = Color.blue(a).toFloat()
        val dx = Color.red(b) - ax; val dy = Color.green(b) - ay; val dz = Color.blue(b) - az
        val px = Color.red(c) - ax; val py = Color.green(c) - ay; val pz = Color.blue(c) - az
        val len = dx * dx + dy * dy + dz * dz
        if (len == 0f) return false
        val t = ((px * dx + py * dy + pz * dz) / len).coerceIn(0f, 1f)
        val ex = px - t * dx; val ey = py - t * dy; val ez = pz - t * dz
        return ex * ex + ey * ey + ez * ez < 40f * 40f
    }

    private fun far(c: Int, ref: Int): Boolean {
        val r = Color.red(c) - Color.red(ref)
        val g = Color.green(c) - Color.green(ref)
        val b = Color.blue(c) - Color.blue(ref)
        return r * r + g * g + b * b > 70 * 70
    }

    /** Gemini に型を描き直してもらう。通信するのでメインスレッドでは呼ばない。 */
    fun geminiMask(apiKey: String, model: String, icon: Bitmap, family: String = FAMILY_HUD): Bitmap {
        val png = ByteArrayOutputStream().also { onWhite(icon, SIZE).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray()
                .put(JSONObject().put("text", promptFor(family)))
                .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/png").put("data", Base64.encodeToString(png, Base64.NO_WRAP)))))))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
            .toString()
        val models = imageModels(model)
        var last: Exception? = null
        for (m in models) {
            try {
                return binarize(call(apiKey, m, body))
            } catch (e: ModelNotFound) {
                last = e
            }
        }
        throw last ?: IOException("Gemini を呼べませんでした")
    }

    private class ModelNotFound(m: String) : IOException("モデル $m が見つかりません")

    private fun call(apiKey: String, model: String, body: String): Bitmap {
        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 90_000
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("x-goog-api-key", apiKey)
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        if (code == 404) throw ModelNotFound(model)
        if (code !in 200..299) {
            val err = c.errorStream?.bufferedReader()?.readText().orEmpty()
            val msg = runCatching { JSONObject(err).getJSONObject("error").getString("message") }.getOrDefault(err.take(200))
            // 画像を返せないモデル：次のモデルを試す
            if (code == 400 && (msg.contains("only supports text", true) || msg.contains("modalit", true))) throw ModelNotFound(model)
            throw IOException("Gemini HTTP $code：$msg")
        }
        val json = JSONObject(c.inputStream.bufferedReader().readText())
        val parts = json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("Gemini から画像が返りませんでした")
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            val data = (p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data"))?.optString("data")
            if (!data.isNullOrEmpty()) {
                val bytes = Base64.decode(data, Base64.DEFAULT)
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("画像を読めませんでした")
            }
        }
        throw IOException("Gemini から画像が返りませんでした")
    }

    /** Gemini の画像（白地・黒・赤）を 192px に縮め、いちばん近い色で 3 段の型にする。 */
    private fun binarize(img: Bitmap): Bitmap {
        val src = Bitmap.createScaledBitmap(img, SIZE, SIZE, true)
        val px = IntArray(SIZE * SIZE)
        src.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        fun d(c: Int, r: Int, g: Int, b: Int) = (Color.red(c) - r).let { it * it } + (Color.green(c) - g).let { it * it } + (Color.blue(c) - b).let { it * it }
        for (i in px.indices) {
            val c = px[i]
            val white = d(c, 255, 255, 255)
            val black = d(c, 0, 0, 0)
            val red = d(c, 230, 30, 30)
            px[i] = when (minOf(white, black, red)) {
                white -> BG
                black -> BASE
                else -> ACCENT
            }
        }
        return Bitmap.createBitmap(px, SIZE, SIZE, Bitmap.Config.ARGB_8888)
    }

    private fun onWhite(icon: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(Bitmap.createScaledBitmap(icon, size, size, true), 0f, 0f, null)
        return out
    }

    private fun otsu(lum: IntArray): Int {
        val hist = IntArray(256)
        lum.forEach { hist[it.coerceIn(0, 255)]++ }
        val total = lum.size
        var sum = 0.0
        for (i in 0 until 256) sum += i * hist[i].toDouble()
        var sumB = 0.0
        var wB = 0
        var best = 0.0
        var threshold = 128
        for (i in 0 until 256) {
            wB += hist[i]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += i * hist[i].toDouble()
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) {
                best = between; threshold = i + 1
            }
        }
        return threshold
    }

    /** 型を 3 色で塗る色フィルター：地（黒）を plate、基本（赤）を base、アクセント（緑）を accent に。間の色は混ぜる。 */
    fun threeTone(
        plate: androidx.compose.ui.graphics.Color,
        base: androidx.compose.ui.graphics.Color,
        accent: androidx.compose.ui.graphics.Color,
    ): ColorFilter {
        fun row(p: Float, b: Float, a: Float) = floatArrayOf(b - p, a - p, 0f, 0f, p * 255f)
        val m = row(plate.red, base.red, accent.red) + row(plate.green, base.green, accent.green) + row(plate.blue, base.blue, accent.blue) +
            floatArrayOf(0f, 0f, 0f, 1f, 0f)
        return ColorFilter.colorMatrix(ColorMatrix(m))
    }

    /** 配色の決まった組み合わせ。値は Palette の名前（plate・base・accent の順）。 */
    val PRESETS = listOf(
        "hud" to "HUD（白＋オレンジ）",
        "orange" to "オレンジ（オレンジ＋白）",
        "solid" to "塗り（オレンジ地）",
        "mono" to "モノクロ（白＋灰）",
        "custom" to "自分で選ぶ",
    )

    /** 自分で選ぶときの色の候補。 */
    val SWATCHES = listOf(
        0xFF0A0A0B, 0xFF19191C, 0xFF333336, 0xFF7A7A7E, 0xFFA3A3A3, 0xFFEDEDED, 0xFFFFFFFF,
        0xFFFF6B1A, 0xFFB8400C, 0xFFFFC93C, 0xFF4CAF50, 0xFF29B6F6, 0xFF3F51B5, 0xFFE91E63, 0xFF9C27B0, 0xFFF44336,
    )
}
