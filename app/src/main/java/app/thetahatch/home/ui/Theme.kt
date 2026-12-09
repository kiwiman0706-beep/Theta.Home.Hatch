package app.thetahatch.home.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawBehind
import app.thetahatch.home.R
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 計器盤（HUD）風：黒地にオレンジ 1 色、細い線、四角い角。文字は白と灰の 3 段階。
 * タブの群（フォルダ／ウィジェット／起動）はオレンジ・白・灰の線で見分ける。
 */
@Immutable
data class Palette(
    val bg: Color,
    val panel: Color,
    val raised: Color,
    val fg: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val widget: Color,
    val launch: Color,
    /** リストの縞模様。地の色に薄く重ねる。 */
    val zebra: Color,
    /** POP（カラフル）：角を少し丸め、線を太く、ボタンに影、書体はゴシック。色を 3 つ使い分ける。 */
    val pop: Boolean = false,
    /** POP の 2 色目（イエロー）・3 色目（ミント）。 */
    val accent2: Color = accent,
    val accent3: Color = accent,
    /** 背景の模様："" なし・"scan"（走査線、ALERT）・"grid"（方眼、SCI-FI）。 */
    val backdrop: String = "",
    /** ドロワーの見出しの上の縞（警告の帯）の太さ。 */
    val hazard: androidx.compose.ui.unit.Dp = 4.dp,
    /**
     * 作りの種類。"hud"（計器盤）・"pop"・"term"（緑の端末、見出しは反転した帯）・"braun"（家電、めくり時計・丸いつまみ）・
     * "soft"（やわらかい浮き出し）・"window"（昔のパソコンの窓、かわいい）・"lcd"（液晶ゲーム機、太い線）。
     */
    val style: String = "hud",
    /** 角の丸み（pop の作り）。 */
    val radius: androidx.compose.ui.unit.Dp = 8.dp,
    /** 書体："hud"（細長い見出し＋等幅）・"sans"（端末のゴシック）・"mono"（全部等幅）。 */
    val font: String = "hud",
    /** 影："none"・"hard"（右下にずらした線の影）・"soft"（ぼかした影）。 */
    val shadow: String = "none",
    /** アイコンの台の形："square"・"round"（角丸）・"circle"。 */
    val iconShape: String = "square",
    /** 区画の台の色（DUSK は地が透けるガラス）。指定が無ければ panel。 */
    val card: Color = Color.Unspecified,
) {
    /** 区画の台に塗る色。 */
    val cardBg: Color get() = if (card == Color.Unspecified) panel else card

    fun group(g: Int) = when (g) {
        0 -> accent
        1 -> widget
        else -> launch
    }
}

val DarkPalette = Palette(
    bg = Color(0xFF0A0A0B),
    panel = Color(0xFF111113),
    raised = Color(0xFF19191C),
    fg = Color(0xFFEDEDED),
    muted = Color(0xFFA3A3A3),
    faint = Color(0xFF858585),
    line = Color(0xFF333336),
    accent = Color(0xFFFF6B1A),
    onAccent = Color(0xFF0A0A0B),
    widget = Color(0xFFEDEDED),
    launch = Color(0xFF7A7A7E),
    zebra = Color(0x0FFFFFFF),
)

/** 明るい地の計器盤：紙のような地に墨色の文字、オレンジは文字にも使えるよう濃いめ。 */
val LightPalette = Palette(
    bg = Color(0xFFF4F3EE),
    panel = Color(0xFFFFFFFF),
    raised = Color(0xFFE9E8E2),
    fg = Color(0xFF121212),
    muted = Color(0xFF474747),
    faint = Color(0xFF5E5E5E),
    line = Color(0xFFBDBCB4),
    accent = Color(0xFFB8400C),
    onAccent = Color(0xFFFFFFFF),
    widget = Color(0xFF121212),
    launch = Color(0xFF6A6A6A),
    zebra = Color(0x0D000000),
)

/**
 * POP：クリームの地に墨色の太い線、コーラル・イエロー・ミントの 3 色。
 * フォルダはコーラル、ウィジェットはミント、起動はイエロー。
 */
val PopPalette = Palette(
    bg = Color(0xFFFAF6EC),
    panel = Color(0xFFFFFFFF),
    raised = Color(0xFFF2EDE0),
    fg = Color(0xFF2B2B2B),
    muted = Color(0xFF4F4F4F),
    faint = Color(0xFF6B6B6B),
    line = Color(0xFF2B2B2B),
    accent = Color(0xFFEF6F51),
    onAccent = Color(0xFFFFFFFF),
    widget = Color(0xFF7FCFB5),
    launch = Color(0xFFF2BE2E),
    zebra = Color(0x26F5C842),
    pop = true,
    accent2 = Color(0xFFF5C842),
    accent3 = Color(0xFFA8E2CF),
    style = "pop",
    font = "sans",
    shadow = "hard",
    iconShape = "round",
)

/**
 * ALERT：特務機関の警報画面ふう。黒地に橙の文字、警告の赤と、正常の緑。見出しの上に太い警告の帯、背景に走査線。
 * フォルダは橙、ウィジェット・予定などは赤、起動は緑。
 */
val AlertPalette = Palette(
    bg = Color(0xFF050404),
    panel = Color(0xFF0D0908),
    raised = Color(0xFF1A110C),
    fg = Color(0xFFFFD9B0),
    muted = Color(0xFFD6955C),
    faint = Color(0xFF9C6A42),
    line = Color(0xFF5C3418),
    accent = Color(0xFFFF7A00),
    onAccent = Color(0xFF050404),
    widget = Color(0xFFFF2A2A),
    launch = Color(0xFF39E07A),
    zebra = Color(0x14FF7A00),
    accent2 = Color(0xFFFF2A2A),
    accent3 = Color(0xFF39E07A),
    backdrop = "scan",
    hazard = 10.dp,
)

/**
 * SCI-FI：宇宙船の操作卓ふう。黒に近い青緑の地に方眼、黄・水色・緑の 3 色。
 * フォルダは黄、ウィジェット・予定などは水色、起動は緑。
 */
val SciFiPalette = Palette(
    bg = Color(0xFF060C0E),
    panel = Color(0xFF0B1519),
    raised = Color(0xFF112128),
    fg = Color(0xFFDDF6FF),
    muted = Color(0xFF8FB8C4),
    faint = Color(0xFF5F8794),
    line = Color(0xFF1F3C46),
    accent = Color(0xFFF2E21B),
    onAccent = Color(0xFF060C0E),
    widget = Color(0xFF3FD0E8),
    launch = Color(0xFF7BE38B),
    zebra = Color(0x123FD0E8),
    accent2 = Color(0xFF3FD0E8),
    accent3 = Color(0xFF7BE38B),
    backdrop = "grid",
    hazard = 6.dp,
)

/** TERMINAL：緑の端末。黒地に蛍光の緑、見出しは反転した帯、文字は全部等幅、背景に流れる文字の列。 */
val TermPalette = Palette(
    bg = Color(0xFF030805),
    panel = Color(0xFF06100A),
    raised = Color(0xFF0B1E12),
    fg = Color(0xFF8CFFB0),
    muted = Color(0xFF4FC97A),
    faint = Color(0xFF358A55),
    line = Color(0xFF1D5531),
    accent = Color(0xFF3DFF7F),
    onAccent = Color(0xFF031006),
    widget = Color(0xFFC9FFD9),
    launch = Color(0xFF2E9E58),
    zebra = Color(0x143DFF7F),
    accent2 = Color(0xFFC9FFD9),
    accent3 = Color(0xFF2E9E58),
    backdrop = "rain",
    hazard = 0.dp,
    style = "term",
    font = "mono",
)

/** BRAUN：白い家電。生成りの地、灰色の文字、オレンジ 1 色。めくり時計、丸いつまみ、浮き出た角丸の台。 */
val BraunPalette = Palette(
    bg = Color(0xFFE9E7E1),
    panel = Color(0xFFF6F5F1),
    raised = Color(0xFFDDDAD2),
    fg = Color(0xFF2A2A2A),
    muted = Color(0xFF575757),
    faint = Color(0xFF6E6B64),
    line = Color(0xFFBFBBB1),
    accent = Color(0xFFE8711A),
    onAccent = Color(0xFFFFFFFF),
    widget = Color(0xFF5E7A68),
    launch = Color(0xFF3A3A3A),
    zebra = Color(0x0A000000),
    pop = true,
    accent2 = Color(0xFF5E7A68),
    accent3 = Color(0xFFC9C5BA),
    style = "braun",
    radius = 14.dp,
    font = "sans",
    shadow = "soft",
    iconShape = "circle",
)

/** SOFT：やわらかい浮き出し。薄い灰色の地から台が浮き出る、線は使わない。色はオレンジ・青・緑・赤の淡い色。 */
val SoftPalette = Palette(
    bg = Color(0xFFECEDF0),
    panel = Color(0xFFF3F4F7),
    raised = Color(0xFFE3E5EA),
    fg = Color(0xFF262A33),
    muted = Color(0xFF545B68),
    faint = Color(0xFF6B7280),
    line = Color(0xFFD9DCE2),
    accent = Color(0xFFF0A23A),
    onAccent = Color(0xFF262A33),
    widget = Color(0xFF5FA8DC),
    launch = Color(0xFF7FC08E),
    zebra = Color(0x08000000),
    pop = true,
    accent2 = Color(0xFFE8606F),
    accent3 = Color(0xFF7FC08E),
    style = "soft",
    radius = 14.dp,
    font = "sans",
    shadow = "soft",
    iconShape = "round",
)

/** WINDOW：昔のパソコンの窓（かわいい）。水色の地に白い方眼、クリームの窓にオレンジのタイトルバー、こげ茶の太い線。 */
val WindowPalette = Palette(
    bg = Color(0xFF52C3D6),
    panel = Color(0xFFFFF8EA),
    raised = Color(0xFFFBEBCF),
    fg = Color(0xFF3B2C27),
    muted = Color(0xFF5E4C44),
    faint = Color(0xFF7D6A60),
    line = Color(0xFF3B2C27),
    accent = Color(0xFFF5A33A),
    onAccent = Color(0xFF3B2C27),
    widget = Color(0xFF7C8DF2),
    launch = Color(0xFFF28DB2),
    zebra = Color(0x14F5A33A),
    pop = true,
    accent2 = Color(0xFF7C8DF2),
    accent3 = Color(0xFFF28DB2),
    backdrop = "lines",
    style = "window",
    radius = 6.dp,
    font = "sans",
    shadow = "hard",
    iconShape = "round",
)

/** LCD：液晶のゲーム機。くすんだ黄緑の地に濃い緑の太い線と文字、全部等幅。 */
val LcdPalette = Palette(
    bg = Color(0xFF8E9B69),
    panel = Color(0xFF99A673),
    raised = Color(0xFFA6B27F),
    fg = Color(0xFF1C2610),
    muted = Color(0xFF2F3D1C),
    faint = Color(0xFF45542C),
    line = Color(0xFF1C2610),
    accent = Color(0xFF1C2610),
    onAccent = Color(0xFFA6B27F),
    widget = Color(0xFF3C5568),
    launch = Color(0xFF6B4A33),
    zebra = Color(0x101C2610),
    accent2 = Color(0xFF3C5568),
    accent3 = Color(0xFF6B4A33),
    backdrop = "pixel",
    hazard = 0.dp,
    style = "lcd",
    font = "mono",
)

/**
 * DUSK：夕暮れのガラス。珊瑚色から青緑へのグラデーションの地に薄い方眼、暗い青緑の台、珊瑚色にぼんやり光る縁。
 * 作りは SOFT と同じ（角丸の台・ゴシック）で、影の代わりに光（shadow = "glow"）。
 */
val DuskPalette = Palette(
    bg = Color(0xFF243A3C),
    panel = Color(0xFF2C4346),
    raised = Color(0xFF36504F),
    fg = Color(0xFFF5ECE6),
    muted = Color(0xFFCDBFB7),
    faint = Color(0xFFA3ADA9),
    line = Color(0xFF5A7471),
    accent = Color(0xFFFF8E7E),
    onAccent = Color(0xFF3A2422),
    widget = Color(0xFF86D9C4),
    launch = Color(0xFFD69BE8),
    zebra = Color(0x0FFFFFFF),
    pop = true,
    accent2 = Color(0xFFF2C46B),
    accent3 = Color(0xFF86D9C4),
    backdrop = "dusk",
    card = Color(0xC72C4346),
    style = "soft",
    radius = 10.dp,
    font = "sans",
    shadow = "glow",
    iconShape = "round",
)

/**
 * NOTE：手帳（プランナー）。薄いラベンダーの地に点の方眼、紺の太い線の白いカード、
 * 見出しはフォルダの耳のような色の札（青・緑・桃）、端のタブはパステルの丸い札。
 */
val NotePalette = Palette(
    bg = Color(0xFFF1EEFA),
    panel = Color(0xFFFFFFFF),
    raised = Color(0xFFEEF0FB),
    fg = Color(0xFF1F2340),
    muted = Color(0xFF454A68),
    faint = Color(0xFF62678A),
    line = Color(0xFF1F2340),
    accent = Color(0xFFA9B8F0),
    onAccent = Color(0xFF1F2340),
    widget = Color(0xFFA8E6C1),
    launch = Color(0xFFF6B8C8),
    zebra = Color(0x0D1F2340),
    pop = true,
    accent2 = Color(0xFFF7DC8A),
    accent3 = Color(0xFFF6B8C8),
    backdrop = "dots",
    hazard = 0.dp,
    style = "note",
    radius = 14.dp,
    font = "sans",
    iconShape = "round",
)

/**
 * GAZEE：90 年代のデスクトップ OS ふう。青い机の地に、灰色の立体的な窓（左上が明るく右下が暗い縁）、
 * 窓の見出しは左上の黄色い札。アイコンは立体（テーマの絵）。
 */
val GazeePalette = Palette(
    bg = Color(0xFF8FB0D6),
    panel = Color(0xFFE9E9E9),
    raised = Color(0xFFD9D9D9),
    fg = Color(0xFF1A1A1A),
    muted = Color(0xFF444444),
    faint = Color(0xFF555555),
    line = Color(0xFF555555),
    accent = Color(0xFFFFCB00),
    onAccent = Color(0xFF1A1A1A),
    widget = Color(0xFF3F7FD0),
    launch = Color(0xFFE0584F),
    zebra = Color(0x0F000000),
    pop = true,
    accent2 = Color(0xFF3F7FD0),
    accent3 = Color(0xFF4FA55A),
    hazard = 0.dp,
    style = "gazee",
    radius = 3.dp,
    font = "sans",
    iconShape = "square",
)

/**
 * AURUM：紺と金の操作卓（Theta OS の SECURED に合わせる：theta-os-by-nix の themes/secured.json）。
 * 紺のベルベットの地（中ほどが青く明るい）、角を切った紺の台に金のグラデーションの二重の縁と青い光の影、金の英字の見出し。
 */
val AurumPalette = Palette(
    bg = Color(0xFF071330),
    panel = Color(0xFF0B1A3D),
    raised = Color(0xFF12264F),
    fg = Color(0xFFEEE6CF),
    muted = Color(0xFFAEB7CC),
    faint = Color(0xFF7884A3),
    line = Color(0xFF6E5A2E),
    accent = Color(0xFFD9B45A),
    onAccent = Color(0xFF071330),
    widget = Color(0xFF4FA8E8),
    launch = Color(0xFFE06A4F),
    zebra = Color(0x0DD9B45A),
    pop = true,
    accent2 = Color(0xFF4FA8E8),
    accent3 = Color(0xFFB8923A),
    backdrop = "velvet",
    hazard = 0.dp,
    style = "soft",
    radius = 3.dp,
    font = "hud",
    shadow = "agency",
    iconShape = "round",
    card = Color(0xEB0B1A3D),
)

/**
 * STUDIO：明るい灰色の製図台。上から下へ淡い灰色、床の境目（地平線）と遠近の床の方眼。
 * 区画は薄い白の台を細い線で囲み、見出しは上に小さな灰色の文字。選んでいるものは黒い帯に白い文字。
 */
val StudioPalette = Palette(
    bg = Color(0xFFD3D7DA),
    panel = Color(0xFFE6E8EA),
    raised = Color(0xFFDCDFE2),
    fg = Color(0xFF141618),
    muted = Color(0xFF4A4F55),
    faint = Color(0xFF5F656B),
    line = Color(0xFF8C9298),
    accent = Color(0xFF111315),
    onAccent = Color(0xFFF2F3F4),
    widget = Color(0xFF3A3F45),
    launch = Color(0xFF6B7178),
    zebra = Color(0x0A000000),
    accent2 = Color(0xFF3A3F45),
    accent3 = Color(0xFF6B7178),
    backdrop = "studio",
    hazard = 0.dp,
    style = "studio",
    font = "sans",
    iconShape = "square",
    card = Color(0x80F4F5F6),
)

/** テーマの名前から配色を決める。"system" は端末のダーク・ライトに合わせる。 */
fun paletteFor(mode: String, systemDark: Boolean): Palette = when (mode) {
    "term" -> TermPalette
    "braun" -> BraunPalette
    "soft" -> SoftPalette
    "dusk" -> DuskPalette
    "note" -> NotePalette
    "gazee" -> GazeePalette
    "aurum" -> AurumPalette
    "studio" -> StudioPalette
    "window" -> WindowPalette
    "lcd" -> LcdPalette
    "pop" -> PopPalette
    "alert" -> AlertPalette
    "scifi" -> SciFiPalette
    "light" -> LightPalette
    "dark" -> DarkPalette
    else -> if (systemDark) DarkPalette else LightPalette
}

/** 背景の模様（ALERT の走査線・SCI-FI の方眼）。ほかのテーマでは何もしない。 */
fun androidx.compose.ui.Modifier.backdrop(p: Palette): androidx.compose.ui.Modifier = when (p.backdrop) {
    "scan" -> drawBehind {
        val step = 4.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(p.accent.copy(alpha = 0.05f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
            y += step
        }
    }
    "grid" -> drawBehind {
        val step = 28.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(p.widget.copy(alpha = 0.07f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(p.widget.copy(alpha = 0.07f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
            y += step
        }
    }
    // TERMINAL：縦に流れる文字の列（止まった絵。薄く）
    "rain" -> drawBehind {
        val step = 18.dp.toPx()
        val dot = 3.dp.toPx()
        var x = step / 2
        var col = 0
        while (x < size.width) {
            // 列ごとに長さと位置をずらした、点の並び
            val seed = (col * 7919) % 97
            val start = (seed / 97f) * size.height
            val len = size.height * (0.15f + (seed % 13) / 40f)
            var y = start
            var k = 0
            while (y < start + len && y < size.height) {
                val a = 0.10f * (1f - (y - start) / len)
                drawRect(p.accent.copy(alpha = a), androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(dot, dot * (1 + (k + seed) % 3)))
                y += dot * 4
                k++
            }
            x += step
            col++
        }
    }
    // WINDOW：白い細い方眼
    "lines" -> drawBehind {
        val step = 36.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(Color.White.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1.5f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(Color.White.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.5f)
            y += step
        }
    }
    // DUSK：左上の珊瑚色から右下の青緑へ。設計図のような薄い方眼
    "dusk" -> drawBehind {
        drawRect(
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(Color(0xFFD8957F), Color(0xFF9C8078), Color(0xFF4E6766), Color(0xFF263D3F)),
                start = androidx.compose.ui.geometry.Offset.Zero,
                end = androidx.compose.ui.geometry.Offset(size.width, size.height),
            ),
        )
        val step = 40.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(Color.White.copy(alpha = 0.04f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(Color.White.copy(alpha = 0.04f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
            y += step
        }
    }
    // AURUM：紺のベルベット。中ほどが青く明るい放射グラデーション（SECURED の grade の色）に、細かい毛並みの粒
    "velvet" -> drawBehind {
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0xFF1F4C96), Color(0xFF0E2860), Color(0xFF071330), Color(0xFF020814)),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.38f),
                radius = maxOf(size.width, size.height) * 0.72f,
            ),
        )
        // 毛並みの粒：決まった並びの細かい明暗（毎回同じ）
        val step = 2.dp.toPx()
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = 0f
            var col = 0
            while (x < size.width) {
                val n = (col * 73856093) xor (row * 19349663) xor (col * row * 83492791)
                when ((n ushr 4) and 15) {
                    0 -> drawRect(Color.White.copy(alpha = 0.022f), androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(step, step))
                    1, 2 -> drawRect(Color.Black.copy(alpha = 0.06f), androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(step, step))
                }
                x += step; col++
            }
            y += step; row++
        }
        // 四隅を暗く（ビネット）
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color.Transparent, Color(0x99020814)),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.45f),
                radius = maxOf(size.width, size.height) * 0.8f,
            ),
        )
    }
    // STUDIO：淡い灰色の空と床、地平線のやわらかい線、床の遠近の方眼（消える点は画面の中ほど）
    "studio" -> drawBehind {
        val horizon = size.height * 0.58f
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color(0xFFB9BEC2), 0.58f to Color(0xFFE2E5E7), 0.6f to Color(0xFFD9DCDF), 1f to Color(0xFFC6CACE),
            ),
        )
        drawLine(Color(0x22000000), androidx.compose.ui.geometry.Offset(0f, horizon), androidx.compose.ui.geometry.Offset(size.width, horizon), 1f)
        val vx = size.width / 2
        val c = Color(0x12000000)
        var i = -12
        while (i <= 12) {
            drawLine(c, androidx.compose.ui.geometry.Offset(vx, horizon), androidx.compose.ui.geometry.Offset(vx + i * size.width * 0.12f, size.height), 1f)
            i++
        }
        var t = 0.02f
        while (t < 1f) {
            val y = horizon + (size.height - horizon) * t
            drawLine(c, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
            t = t * 1.55f + 0.02f
        }
    }
    // NOTE：手帳の点の方眼
    "dots" -> drawBehind {
        val step = 18.dp.toPx()
        val r = 1.3.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) {
                drawCircle(p.fg.copy(alpha = 0.13f), r, androidx.compose.ui.geometry.Offset(x, y))
                x += step
            }
            y += step
        }
    }
    // LCD：液晶の画素の格子
    "pixel" -> drawBehind {
        val step = 3.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(p.fg.copy(alpha = 0.035f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
            y += step
        }
    }
    else -> this
}

val LocalPalette = staticCompositionLocalOf { DarkPalette }

/** 透ける設定の濃さ（1 は透けない）。ホームの区画の台を黒の半透明にするのに使う。 */
val LocalGlass = staticCompositionLocalOf { 1f }

/** 区画の台の色：透けるときは黒の半透明（ドロワーより少し薄め）、ふだんはテーマの台。 */
val cardFill: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() {
        val g = LocalGlass.current
        val p = LocalPalette.current
        // 暗いテーマは黒、明るいテーマ（STUDIO など）は白の半透明
        return when {
            g >= 1f -> p.cardBg
            p.isDark -> Color.Black.copy(alpha = g - 0.18f)
            else -> Color(0xFFF7F8F9).copy(alpha = g - 0.1f)
        }
    }

/** ボタン・入力欄の形：HUD は左上を落とした角、POP は少し丸めた角。 */
val hudShape: androidx.compose.ui.graphics.Shape
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() =
        LocalPalette.current.let { p ->
            when {
                p.pop -> RoundedCornerShape(p.radius)
                p.style == "term" || p.style == "lcd" || p.style == "studio" -> androidx.compose.ui.graphics.RectangleShape
                else -> Chamfer
            }
        }

/** 線の太さ：POP は太め。 */
val lineWidth: androidx.compose.ui.unit.Dp
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPalette.current.let { p ->
        when {
            p.style == "lcd" || p.style == "window" || p.style == "note" -> 2.dp
            p.pop -> 1.5.dp
            else -> 1.dp
        }
    }

/**
 * 台の影。"hard"（POP・WINDOW）は右下にずらした線の色の影、"soft"（SOFT・BRAUN）は右下に暗く・左上に明るくぼかした浮き出し。
 * 影の無い作りでは何もしない。
 */
fun androidx.compose.ui.Modifier.popShadow(p: Palette, shape: androidx.compose.ui.graphics.Shape): androidx.compose.ui.Modifier = when (p.shadow) {
    "hard" -> this.drawBehind {
        val o = 3.dp.toPx()
        translate(o, o) {
            drawOutline(shape.createOutline(size, layoutDirection, this), p.fg)
        }
    }
    "soft" -> this.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        // 重ねるほど薄く、遠くへ：ぼかした影の代わり
        // 3 重・近くに：影が場所を取りすぎないように（1.x までは 5 重・1.6dp ずつ）
        for (i in 1..3) {
            val o = i * 1.3.dp.toPx()
            translate(o, o) { drawOutline(outline, Color.Black.copy(alpha = 0.035f)) }
            translate(-o * 0.6f, -o * 0.6f) { drawOutline(outline, Color.White.copy(alpha = 0.12f)) }
        }
    }
    // DUSK：縁が珊瑚色にぼんやり光る（外へ広がる薄い線を重ねる）＋細い縁
    "glow" -> this.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        // 外へ広がる光（重ねるほど濃く）と、ガラスの縁
        for (i in 5 downTo 1) {
            drawOutline(outline, p.accent.copy(alpha = 0.07f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = i * 3.dp.toPx()))
        }
        drawOutline(outline, p.accent.copy(alpha = 0.9f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()))
    }
    // AURUM：窓の外へ広がる青い光（SECURED の frame.glow）
    "agency" -> this.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        for (i in 6 downTo 1) {
            drawOutline(outline, Color(0xFF1E64B4).copy(alpha = 0.06f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = i * 4.dp.toPx()))
        }
    }
    else -> this
}

/** AURUM の台の形：角を切る（SECURED の Chamfer）。ほかは角丸。 */
fun cardShape(p: Palette): androidx.compose.ui.graphics.Shape =
    if (p.shadow == "agency") androidx.compose.foundation.shape.CutCornerShape(9.dp) else RoundedCornerShape(p.radius)

/**
 * AURUM の縁：金のグラデーション（明るい金→金→暗い金、上から下）の線と、内側の細い金の線。地を塗った後に重ねる。
 * ほかの作りでは何もしない。
 */
fun androidx.compose.ui.Modifier.agencyFrame(p: Palette, shape: androidx.compose.ui.graphics.Shape): androidx.compose.ui.Modifier =
    if (p.shadow != "agency") this else this.drawBehind {
        val gold = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFF6E3A1), Color(0xFFD9B45A), Color(0xFF8A6A2A)))
        val w = 2.dp.toPx()
        drawOutline(shape.createOutline(size, layoutDirection, this), gold, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 2))
        val inset = 4.5.dp.toPx()
        translate(inset, inset) {
            val inner = shape.createOutline(androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2), layoutDirection, this)
            drawOutline(inner, Color(0xFFD9B45A).copy(alpha = 0.35f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
        }
    }

/** GAZEE の立体的な縁：外に濃い線、内側の左上に白、右下に灰の線。地を塗った後に重ねる。 */
fun androidx.compose.ui.Modifier.bevel(p: Palette): androidx.compose.ui.Modifier = this.drawBehind {
    val w = 1.5.dp.toPx()
    val o = 1.dp.toPx()
    val hi = Color.White
    val lo = Color(0xFF9A9A9A)
    drawLine(hi, androidx.compose.ui.geometry.Offset(o, o + w / 2), androidx.compose.ui.geometry.Offset(size.width - o, o + w / 2), w)
    drawLine(hi, androidx.compose.ui.geometry.Offset(o + w / 2, o), androidx.compose.ui.geometry.Offset(o + w / 2, size.height - o), w)
    drawLine(lo, androidx.compose.ui.geometry.Offset(o, size.height - o - w / 2), androidx.compose.ui.geometry.Offset(size.width - o, size.height - o - w / 2), w)
    drawLine(lo, androidx.compose.ui.geometry.Offset(size.width - o - w / 2, o), androidx.compose.ui.geometry.Offset(size.width - o - w / 2, size.height - o), w)
    drawRect(p.line, style = androidx.compose.ui.graphics.drawscope.Stroke(o))
}

/** 見出し・時計は細長い Oswald、ラベル・数字・ファイル名は等幅の Share Tech Mono。日本語は端末の書体になる。 */
object Hud {
    private val oswald = FontFamily(
        Font(R.font.oswald_light, FontWeight.Light),
        Font(R.font.oswald_regular, FontWeight.Normal),
        Font(R.font.oswald_semibold, FontWeight.SemiBold),
        Font(R.font.oswald_semibold, FontWeight.Bold),
    )
    private val tech = FontFamily(Font(R.font.share_tech_mono, FontWeight.Normal))

    /** POP などでは見出しも小さなラベルも端末のゴシック、TERMINAL・LCD では見出しも等幅。 */
    val display: FontFamily
        @Composable @androidx.compose.runtime.ReadOnlyComposable get() = when (LocalPalette.current.font) {
            "sans" -> FontFamily.SansSerif
            "mono" -> tech
            else -> oswald
        }
    val mono: FontFamily
        @Composable @androidx.compose.runtime.ReadOnlyComposable get() = if (LocalPalette.current.font == "sans") FontFamily.SansSerif else tech
}

@Composable
fun HomeTheme(dark: Boolean, pop: Boolean = false, content: @Composable () -> Unit) {
    val p = when {
        pop -> PopPalette
        dark -> DarkPalette
        else -> LightPalette
    }
    CompositionLocalProvider(LocalPalette provides p) { HomeThemeInner(p, dark && !pop, content) }
}

/** 設定のテーマ名（dark・light・pop・alert・scifi・term・braun・soft・dusk・note・gazee・aurum・studio・window・lcd・system）で包む。 */
@Composable
fun HomeTheme(mode: String, content: @Composable () -> Unit) {
    val p = paletteFor(mode, androidx.compose.foundation.isSystemInDarkTheme())
    CompositionLocalProvider(LocalPalette provides p) { HomeThemeInner(p, p.isDark, content) }
}

/** 地が暗い配色か（ステータスバーの文字色・Material の配色に使う）。 */
val Palette.isDark: Boolean get() = bg.luminance() < 0.5f

@Composable
private fun HomeThemeInner(p: Palette, dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (!dark) {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.panel,
            onSurface = p.fg, onBackground = p.fg, surfaceVariant = p.raised, onSurfaceVariant = p.muted,
            outline = p.line, surfaceContainerHigh = p.panel, surfaceContainer = p.panel,
        )
    } else {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.panel,
            onSurface = p.fg, onBackground = p.fg, surfaceVariant = p.raised, onSurfaceVariant = p.muted,
            outline = p.line, surfaceContainerHigh = p.panel, surfaceContainer = p.panel,
        )
    }
    val base = Typography()
    val type = Typography(
        bodyLarge = base.bodyLarge.copy(fontFamily = Hud.mono),
        bodyMedium = base.bodyMedium.copy(fontFamily = Hud.mono),
        bodySmall = base.bodySmall.copy(fontFamily = Hud.mono),
        labelLarge = base.labelLarge.copy(fontFamily = Hud.mono),
        labelMedium = base.labelMedium.copy(fontFamily = Hud.mono),
        labelSmall = base.labelSmall.copy(fontFamily = Hud.mono),
        titleLarge = base.titleLarge.copy(fontFamily = Hud.display),
        titleMedium = base.titleMedium.copy(fontFamily = Hud.display),
        headlineSmall = base.headlineSmall.copy(fontFamily = Hud.display),
    )
    val corner = if (p.pop) p.radius else 0.dp
    MaterialTheme(colorScheme = scheme, typography = type, shapes = Shapes(
        extraSmall = RoundedCornerShape(corner), small = RoundedCornerShape(corner), medium = RoundedCornerShape(corner),
        large = RoundedCornerShape(corner), extraLarge = RoundedCornerShape(corner),
    ), content = content)
}
