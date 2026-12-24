package app.thetahatch.home.timeline

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thetahatch.home.HomeApp
import app.thetahatch.home.HomeModel
import app.thetahatch.home.data.Files
import app.thetahatch.home.data.Timeline
import app.thetahatch.home.notify.Notice
import app.thetahatch.home.ui.Glyph
import app.thetahatch.home.ui.GlyphButton
import app.thetahatch.home.ui.Hud
import app.thetahatch.home.ui.HomeTheme
import app.thetahatch.home.ui.LocalPalette
import app.thetahatch.home.ui.TimelineFilters
import app.thetahatch.home.ui.TimelineList
import app.thetahatch.home.ui.TimelineOpen
import app.thetahatch.home.ui.Toggle2
import app.thetahatch.home.ui.backdrop
import app.thetahatch.home.ui.timelineRows
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** タイムラインの全画面。ホームと同じ HomeModel・テーマで、大きなカードと時間の軸で見せる。 */
class TimelineActivity : ComponentActivity() {
    private val model: HomeModel get() = (application as HomeApp).model
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.timelineTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { HomeTheme(model.themeMode) { TimelineFull(model, ::finish) } }
    }

    override fun onResume() {
        super.onResume()
        model.timelineTick++
    }

    @Composable
    private fun TimelineFull(model: HomeModel, close: () -> Unit) {
        val p = LocalPalette.current
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // 広い画面（開いた Fold・タブレット）では、予定は左の列に分け、右の時間の軸からは外す
            val wide = maxWidth >= 720.dp && app.thetahatch.home.data.TimelineKind.EVENT in model.timelineKinds
            FullBody(model, close, wide)
        }
    }

    @Composable
    private fun FullBody(model: HomeModel, close: () -> Unit, wide: Boolean) {
        val p = LocalPalette.current
        val (items, rows) = timelineRows(model, if (wide) setOf(app.thetahatch.home.data.TimelineKind.EVENT) else emptySet())
        val open = TimelineOpen(
            media = { it, _ -> it.uri?.let { u -> runCatching { startActivity(Files.openIntent(u, it.mime)) } } },
            start = { i -> runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
            line = { sc -> model.openTalk(Notice.LINE, sc.orEmpty()) { i -> runCatching { startActivity(i) } } },
            // もう一度探す：ホームに戻って、検索の箱に入れる
            search = { q -> model.query = q; runCatching { startActivity(Intent(this, app.thetahatch.home.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }; finish() },
        )
        val from = Timeline.since(System.currentTimeMillis(), model.timelineDays)
        val f = SimpleDateFormat("M/d", Locale.US)
        Box(Modifier.fillMaxSize().background(p.bg).backdrop(p).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = if (wide) 1400.dp else 900.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("TIMELINE", color = p.accent, fontSize = 30.sp, fontFamily = Hud.display, letterSpacing = 3.sp)
                        Text(
                            "${f.format(Date(from))} → ${f.format(Date())}　·　${items?.size ?: 0} 件",
                            color = p.muted, fontSize = 13.sp, fontFamily = Hud.mono,
                        )
                    }
                    GlyphButton(Glyph.CLOSE, "閉じる", close)
                }
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimelineFilters(
                        model, items,
                        askCallLog = { if (!model.has(android.Manifest.permission.READ_CALL_LOG)) askPermission.launch(android.Manifest.permission.READ_CALL_LOG) },
                        askCalendar = { if (!model.has(android.Manifest.permission.READ_CALENDAR)) askPermission.launch(android.Manifest.permission.READ_CALENDAR) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) { Toggle2("LINE の通知を残す（7 日）", model.lineLog) { model.changeLineLog(it) } }
                        Box(Modifier.weight(1f)) { Toggle2("探した言葉を残す（7 日）", model.searchLog) { model.changeSearchLog(it) } }
                    }
                }
                if (wide) Row(Modifier.weight(1f)) {
                    app.thetahatch.home.ui.AgendaColumn(items, open, Modifier.width(360.dp).fillMaxHeight())
                    Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 12.dp).background(p.line))
                    TimelineList(model, items, rows, open, compact = false, modifier = Modifier.weight(1f))
                } else TimelineList(model, items, rows, open, compact = false, modifier = Modifier.weight(1f))
            }
        }
    }
}
