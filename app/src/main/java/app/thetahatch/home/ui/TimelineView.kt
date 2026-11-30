package app.thetahatch.home.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thetahatch.home.HomeModel
import app.thetahatch.home.data.Thumbs
import app.thetahatch.home.data.Timeline
import app.thetahatch.home.data.TimelineItem
import app.thetahatch.home.data.TimelineKind
import app.thetahatch.home.data.TimelineRow
import app.thetahatch.home.data.ViewItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** タイムライン：ここ数日に作ったもの・起きたことを新しい順に。上に種類と期間の札。 */
@Composable
fun TimelineView(model: HomeModel) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val days = model.timelineDays
    val items by produceState<List<TimelineItem>?>(null, days, model.resumeTick) {
        value = withContext(Dispatchers.IO) { Timeline.load(ctx, System.currentTimeMillis(), days) }
    }
    val rows = remember(items, model.timelineKinds, days) {
        items?.let { Timeline.build(it, model.timelineKinds, System.currentTimeMillis(), days) }
    }
    var open by remember { mutableStateOf(setOf<Long>()) }
    DrawerList {
        item {
            FlowRow2 {
                TimelineKind.entries.forEach { k -> PillButton(k.label, { model.toggleTimelineKind(k) }, primary = k in model.timelineKinds) }
                listOf(3, 7).forEach { d -> PillButton("$d 日", { model.changeTimelineDays(d) }, primary = days == d) }
            }
        }
        when {
            rows == null -> item { Note("読んでいます…") }
            rows.isEmpty() -> item { Note("この期間に出すものはありません（写真と動画は「写真と動画」の許可が要ります）") }
            else -> items(rows, key = { r ->
                when (r) {
                    is TimelineRow.Day -> "d${r.start}"
                    is TimelineRow.One -> "o${r.item.uri}${r.item.time}"
                    is TimelineRow.Stack -> "s${r.items.first().uri}${r.items.first().time}"
                }
            }) { r ->
                when (r) {
                    is TimelineRow.Day -> SectionTitle(r.label, Modifier.padding(top = 12.dp, bottom = 4.dp))
                    is TimelineRow.One -> TimelineLine(model, r.item)
                    is TimelineRow.Stack -> {
                        val key = r.items.first().time
                        if (key in open) {
                            Column {
                                StackHead(r.items, expanded = true) { open = open - key }
                                r.items.forEach { TimelineLine(model, it) }
                            }
                        } else StackHead(r.items, expanded = false) { open = open + key }
                    }
                }
            }
        }
    }
}

private fun hm(t: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))

/** 1 つ分：サムネイル・時刻・名前。押すと開く。 */
@Composable
private fun TimelineLine(model: HomeModel, it: TimelineItem) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "開く") {
            it.uri?.let { u -> openFile(model, actions, ViewItem(u, it.title, it.mime)) }
        }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TimelineThumb(it, 52.dp)
        Column(Modifier.weight(1f)) {
            Text(it.title, color = p.fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${hm(it.time)} · ${it.kind.label}", color = p.faint, fontSize = 12.sp)
        }
    }
}

/** 束：重ねたサムネイルと、枚数・時刻の幅。押すと広げる／たたむ。 */
@Composable
private fun StackHead(items: List<TimelineItem>, expanded: Boolean, toggle: () -> Unit) {
    val p = LocalPalette.current
    val photos = items.count { it.kind == TimelineKind.PHOTO }
    val videos = items.size - photos
    val what = listOfNotNull(photos.takeIf { it > 0 }?.let { "写真 $it" }, videos.takeIf { it > 0 }?.let { "動画 $it" }).joinToString("・")
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "たたむ" else "広げる", onClick = toggle).padding(vertical = 6.dp)
            .semantics { contentDescription = "$what（${items.size}）" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(52.dp + 12.dp)) {
            items.take(3).reversed().forEachIndexed { i, it ->
                val n = minOf(items.size, 3) - 1 - i
                Box(Modifier.offset(x = (n * 6).dp, y = (n * -3).dp)) { TimelineThumb(it, 52.dp) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(what, color = p.fg, fontSize = 14.sp)
            Text("${hm(items.last().time)}〜${hm(items.first().time)}", color = p.faint, fontSize = 12.sp)
        }
        Text(if (expanded) "▾" else "▸", color = p.muted, fontSize = 14.sp)
    }
}

@Composable
private fun TimelineThumb(it: TimelineItem, size: Dp) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val px = (size.value * ctx.resources.displayMetrics.density).toInt()
    val bmp by produceState<Bitmap?>(null, it.uri) {
        value = it.uri?.let { u -> withContext(Dispatchers.IO) { Thumbs.local(ctx, u, it.title, it.mime, px) } }
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(if (p.pop) 6.dp else 0.dp)
    Box(Modifier.size(size).clip(shape).background(p.raised).border(1.dp, p.line, shape), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Crop) }
            ?: Text(if (it.kind == TimelineKind.VIDEO) "▶" else "", color = p.muted, fontSize = 16.sp)
        if (it.kind == TimelineKind.VIDEO && bmp != null) Text("▶", color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp)
    }
}
