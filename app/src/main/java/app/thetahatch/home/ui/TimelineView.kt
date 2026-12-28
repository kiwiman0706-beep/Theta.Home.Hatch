package app.thetahatch.home.ui

import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thetahatch.home.HomeModel
import app.thetahatch.home.data.CallDir
import app.thetahatch.home.data.Thumbs
import app.thetahatch.home.data.Timeline
import app.thetahatch.home.data.TimelineItem
import app.thetahatch.home.data.TimelineKind
import app.thetahatch.home.data.TimelineRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** タイムラインで押したときの開き方（タブとフル画面で、開く仕組みが違うので渡す）。 */
class TimelineOpen(val media: (TimelineItem, List<TimelineItem>) -> Unit, val start: (Intent) -> Unit, val line: (String?) -> Unit, val search: (String) -> Unit = {})

/** 種類ごとの色。LINE は緑。 */
@Composable
internal fun kindColor(k: TimelineKind): Color {
    val p = LocalPalette.current
    return when (k) {
        TimelineKind.PHOTO -> p.accent
        TimelineKind.VIDEO -> p.accent2
        TimelineKind.CALL -> p.widget
        TimelineKind.LINE -> Color(0xFF06C755)
        TimelineKind.EVENT -> p.accent3
        TimelineKind.SEARCH -> p.muted
        TimelineKind.FILE -> Color(0xFF8E7CF0)
    }
}

/** ファイルを開く：ドライブはリンク（Google ドキュメントなどのアプリで）、端末のものは種類に合うアプリで。 */
internal fun fileIntent(it: TimelineItem): Intent {
    val u = it.uri ?: Uri.EMPTY
    val i = if (u.scheme == "http" || u.scheme == "https") Intent(Intent.ACTION_VIEW, u)
    else Intent(Intent.ACTION_VIEW).setDataAndType(u, it.mime ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** 予定を開く（カレンダーのアプリで）。 */
internal fun eventIntent(id: Long): Intent =
    Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** 読み込み（期間・ホームに戻るたびに読み直す）と、行への組み立て。 */
@Composable
internal fun timelineRows(model: HomeModel, exclude: Set<TimelineKind> = emptySet()): Pair<List<TimelineItem>?, List<TimelineRow>?> {
    val ctx = LocalContext.current
    val days = model.timelineDays
    val items by produceState<List<TimelineItem>?>(null, days, model.resumeTick, model.timelineTick) {
        val now = System.currentTimeMillis()
        val local = withContext(Dispatchers.IO) { Timeline.load(ctx, now, days) }
        value = local
        // Google ドライブで作った・直したファイル（つないでいるときだけ。許可の画面は出さない）
        if (Timeline.fake == null && model.drive.enabled && TimelineKind.FILE in model.timelineKinds) {
            val t = runCatching { model.drive.token() }.getOrNull() ?: return@produceState
            val from = Timeline.since(now, days)
            value = local + withContext(Dispatchers.IO) { Timeline.driveFiles(from, now) { model.drive.recent(t, from) } }
        }
    }
    val rows = remember(items, model.timelineKinds, days, exclude) { items?.let { Timeline.build(it, model.timelineKinds - exclude, System.currentTimeMillis(), days) } }
    return items to rows
}

/** 種類の札（件数つき）と期間。通話を選ぶと、通話履歴の許可を求める。 */
@Composable
internal fun TimelineFilters(model: HomeModel, items: List<TimelineItem>?, askCallLog: () -> Unit, askCalendar: () -> Unit = {}) {
    val p = LocalPalette.current
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TimelineKind.entries.forEach { k ->
            val on = k in model.timelineKinds
            val n = items?.count { it.kind == k } ?: 0
            val shape = RoundedCornerShape(50)
            Row(
                Modifier.clip(shape).background(if (on) kindColor(k).copy(alpha = 0.18f) else Color.Transparent)
                    .border(1.dp, if (on) kindColor(k) else p.line, shape)
                    .clickable(onClickLabel = k.label) {
                        model.toggleTimelineKind(k)
                        if (k == TimelineKind.CALL && !on) askCallLog()
                        if (k == TimelineKind.EVENT && !on) askCalendar()
                    }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(kindColor(k)))
                Text(k.label, color = if (on) p.fg else p.muted, fontSize = 13.sp)
                if (n > 0) Text("$n", color = p.faint, fontSize = 12.sp, fontFamily = Hud.mono)
            }
        }
        Spacer(Modifier.width(6.dp))
        listOf(3, 7).forEach { d -> PillButton("$d 日", { model.changeTimelineDays(d) }, primary = model.timelineDays == d) }
    }
}

/** タブの中のタイムライン：札・「全画面」・時間の軸の一覧。 */
@Composable
fun TimelineView(model: HomeModel) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    val ctx = LocalContext.current
    val (items, rows) = timelineRows(model)
    val open = TimelineOpen(
        media = { it, sib -> it.uri?.let { u -> openFile(model, actions, app.thetahatch.home.data.ViewItem(u, it.title, it.mime), sib.mapNotNull { s -> s.uri?.let { su -> app.thetahatch.home.data.ViewItem(su, s.title, s.mime) } }) } },
        start = actions.start,
        line = { sc -> model.openTalk(app.thetahatch.home.notify.Notice.LINE, sc.orEmpty(), actions.start) },
        search = { q -> model.close(); model.query = q },
    )
    fun askCalendar() {
        if (!model.has(android.Manifest.permission.READ_CALENDAR)) actions.requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR)) { model.timelineTick++ }
    }
    fun askCallLog() {
        if (!model.has(android.Manifest.permission.READ_CALL_LOG)) actions.requestPermissions(arrayOf(android.Manifest.permission.READ_CALL_LOG)) { model.timelineTick++ }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { TimelineFilters(model, items, ::askCallLog, ::askCalendar) }
            PillButton("⤢ 全画面", { actions.start(Intent(ctx, app.thetahatch.home.timeline.TimelineActivity::class.java)) })
        }
        TimelineList(model, items, rows, open, compact = true)
    }
}

/** 時間の軸の一覧（日の見出しは上に貼りつく）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TimelineList(model: HomeModel, items: List<TimelineItem>?, rows: List<TimelineRow>?, open: TimelineOpen, compact: Boolean, modifier: Modifier = Modifier, header: (LazyListScope.() -> Unit)? = null) {
    val p = LocalPalette.current
    var expanded by remember { mutableStateOf(setOf<Long>()) }
    val media = remember(items) { items.orEmpty().filter { it.kind == TimelineKind.PHOTO || it.kind == TimelineKind.VIDEO }.sortedByDescending { it.time } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (compact) 12.dp else 20.dp, vertical = 10.dp)) {
        header?.invoke(this)
        when {
            rows == null -> item { Note("読んでいます…") }
            rows.isEmpty() -> item {
                Note("この期間に出すものはありません。写真・動画はファイルへのアクセス、通話は通話履歴の許可、LINE は通知へのアクセスが要ります。")
            }
            else -> rows.forEach { r ->
                when (r) {
                    is TimelineRow.Day -> stickyHeader(key = "d${r.start}") { DayHeader(r, rows, compact) }
                    is TimelineRow.One -> item(key = "o${r.item.kind}${r.item.time}${r.item.uri}${r.item.title}") {
                        Spine(r.item.time, kindColor(r.item.kind), compact, if (r.item.allDay) "終日" else null) { ItemCard(r.item, media, open, compact) }
                    }
                    is TimelineRow.Stack -> item(key = "s${r.items.first().time}${r.items.first().uri}") {
                        val k = r.items.first().time
                        Spine(r.items.first().time, kindColor(TimelineKind.PHOTO), compact) {
                            StackCard(r.items, media, open, compact, expanded = k in expanded) { expanded = if (k in expanded) expanded - k else expanded + k }
                        }
                    }
                }
            }
        }
    }
}

private fun hm(t: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))

@Composable
private fun DayHeader(d: TimelineRow.Day, rows: List<TimelineRow>, compact: Boolean) {
    val p = LocalPalette.current
    // その日のものの数
    val i = rows.indexOf(d)
    val n = rows.drop(i + 1).takeWhile { it !is TimelineRow.Day }.sumOf { if (it is TimelineRow.Stack) it.items.size else 1 }
    val date = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(d.start))
    Row(
        Modifier.fillMaxWidth().background(p.bg.copy(alpha = 0.92f)).padding(top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(d.label, color = p.fg, fontSize = if (compact) 18.sp else 26.sp, fontFamily = Hud.display, fontWeight = FontWeight.Medium)
        Text(date, color = p.faint, fontSize = 12.sp, fontFamily = Hud.mono, modifier = Modifier.padding(bottom = 3.dp))
        Box(Modifier.weight(1f).padding(bottom = 7.dp).height(1.dp).background(p.line))
        Text("$n 件", color = p.muted, fontSize = 12.sp, fontFamily = Hud.mono, modifier = Modifier.padding(bottom = 3.dp))
    }
}

/** 左に時刻、その右に縦の線と種類の色の点、右にカード。 */
@Composable
private fun Spine(time: Long, color: Color, compact: Boolean, label: String? = null, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Text(label ?: hm(time), color = p.muted, fontSize = 12.sp, fontFamily = Hud.mono, modifier = Modifier.width(if (compact) 42.dp else 52.dp).padding(top = 12.dp))
        Box(Modifier.width(20.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
            Box(Modifier.padding(top = 14.dp).size(10.dp).clip(CircleShape).background(color).border(2.dp, p.bg, CircleShape))
        }
        Box(Modifier.weight(1f).padding(start = 6.dp, top = 4.dp, bottom = 8.dp)) { content() }
    }
}

@Composable
private fun Card(onClick: (() -> Unit)?, label: String, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.pop) p.radius.coerceAtLeast(6.dp) else 4.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(cardFill).border(1.dp, p.line.copy(alpha = 0.6f), shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = label, onClick = onClick) else Modifier).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

@Composable
private fun ItemCard(it: TimelineItem, media: List<TimelineItem>, open: TimelineOpen, compact: Boolean) {
    val p = LocalPalette.current
    when (it.kind) {
        TimelineKind.PHOTO, TimelineKind.VIDEO -> Card({ open.media(it, media) }, "開く") {
            if (!compact) Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Thumb(it, null, aspect = 16f / 9f)
                Text("${it.kind.label} · ${it.title}", color = p.faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Thumb(it, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(it.title, color = p.fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(it.kind.label, color = p.faint, fontSize = 11.sp)
                }
            }
        }
        TimelineKind.CALL -> CallCard(it, open, compact)
        TimelineKind.EVENT -> Card({ open.start(eventIntent(it.eventId)) }, "予定を開く") { EventLine(it) }
        TimelineKind.FILE -> Card({ open.start(fileIntent(it)) }, "ファイルを開く") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(kindColor(TimelineKind.FILE).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.FILE, kindColor(TimelineKind.FILE), 18.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(it.title, color = p.fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(it.sub, color = p.faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        TimelineKind.SEARCH -> Row(
            Modifier.clip(RoundedCornerShape(50)).border(1.dp, p.line, RoundedCornerShape(50)).clickable(onClickLabel = "もう一度探す") { open.search(it.title) }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GlyphIcon(Glyph.SEARCH, p.muted, 14.dp)
            Text("「${it.title}」を探した", color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TimelineKind.LINE -> Card({ open.line(it.shortcut) }, "トークを開く") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF06C755)), contentAlignment = Alignment.Center) {
                    Text("L", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text(it.title, color = p.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            if (it.sub.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF06C755).copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(it.sub, color = p.fg, fontSize = 13.sp, lineHeight = 18.sp, maxLines = if (compact) 3 else 6, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CallCard(it: TimelineItem, open: TimelineOpen, compact: Boolean) {
    val p = LocalPalette.current
    val (mark, word, tint) = when (it.dir) {
        CallDir.IN -> Triple("↙", "着信", p.widget)
        CallDir.OUT -> Triple("↗", "発信", p.widget)
        CallDir.MISSED -> Triple("✕", "不在着信", p.launch)
        CallDir.REJECTED -> Triple("⊘", "拒否", p.faint)
        else -> Triple("●", "録音", p.widget)
    }
    val dial = it.sub.ifEmpty { it.title }.takeIf { s -> s.any { c -> c.isDigit() } }
    Card(dial?.let { d -> { open.start(Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", d, null))) } }, "電話をかける") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)).border(1.dp, tint, CircleShape), contentAlignment = Alignment.Center) {
                Text(mark, color = tint, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(it.title, color = p.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val len = if (it.seconds > 0) " · %d分%02d秒".format(it.seconds / 60, it.seconds % 60) else ""
                Text(word + len + (if (it.sub.isNotEmpty()) " · ${it.sub}" else ""), color = p.faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            it.recording?.let { r ->
                val shape = RoundedCornerShape(50)
                Row(
                    Modifier.clip(shape).background(p.accent).clickable(onClickLabel = "録音を聞く") {
                        open.media(TimelineItem(TimelineKind.CALL, it.time, it.title + " の録音", r, "audio/*"), emptyList())
                    }.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(if (compact) "▶" else "▶ 録音", color = p.onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** 束：たたんでいるときはタイルを並べ（入りきらない分は「＋N」）、押すと 1 つずつに広げる。 */
@Composable
private fun StackCard(items: List<TimelineItem>, media: List<TimelineItem>, open: TimelineOpen, compact: Boolean, expanded: Boolean, toggle: () -> Unit) {
    val p = LocalPalette.current
    val photos = items.count { it.kind == TimelineKind.PHOTO }
    val videos = items.size - photos
    val what = listOfNotNull(photos.takeIf { it > 0 }?.let { "写真 $it" }, videos.takeIf { it > 0 }?.let { "動画 $it" }).joinToString("・")
    Card(toggle, if (expanded) "たたむ" else "広げる") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(what, color = p.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).semantics { contentDescription = what })
            Text("${hm(items.last().time)}〜${hm(items.first().time)}  ${if (expanded) "▾" else "▸"}", color = p.faint, fontSize = 12.sp, fontFamily = Hud.mono)
        }
        val cols = if (compact) 4 else 6
        val shown = if (expanded) items else items.take(cols)
        shown.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { i, it ->
                    Box(Modifier.weight(1f).clickable(onClickLabel = "開く") { open.media(it, media) }) {
                        Thumb(it, null)
                        val rest = items.size - shown.size
                        if (!expanded && rest > 0 && it == shown.last()) Box(Modifier.matchParentSizeCompat().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            Text("+$rest", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun Modifier.matchParentSizeCompat() = this.fillMaxSize()

/** サムネイル。size が null なら幅いっぱいの正方形（または aspect）。 */
@Composable
private fun Thumb(it: TimelineItem, size: Dp?, aspect: Float = 1f) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val px = ((size?.value ?: 240f) * ctx.resources.displayMetrics.density).toInt()
    val bmp by produceState<Bitmap?>(null, it.uri) {
        value = it.uri?.let { u -> withContext(Dispatchers.IO) { Thumbs.local(ctx, u, it.title, it.mime, px) } }
    }
    val shape = RoundedCornerShape(if (p.pop) 6.dp else 2.dp)
    Box(
        (if (size != null) Modifier.size(size) else Modifier.fillMaxWidth().aspectRatio(aspect)).clip(shape).background(p.raised),
        contentAlignment = Alignment.Center,
    ) {
        bmp?.let { b -> Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (it.kind == TimelineKind.VIDEO) Box(Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
            Text("▶", color = Color.White, fontSize = 12.sp)
        }
    }
}

/** 切り替え（設定の画面のものと同じ見た目。ほかの画面からも使う）。 */
@Composable
fun Toggle2(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    RowButton(onClick = { onChange(!value) }) {
        Text(label, color = p.fg, fontSize = 14.sp, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = value, onCheckedChange = onChange)
    }
}

/** 予定の 1 行：カレンダーの色の帯・時刻（終日）・題・場所。 */
@Composable
internal fun EventLine(it: TimelineItem, now: Long = System.currentTimeMillis()) {
    val p = LocalPalette.current
    val past = !it.allDay && it.end in 1 until now
    val current = !it.allDay && now in it.time until it.end
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(if (it.color != 0) Color(it.color) else p.accent3))
        Column(Modifier.weight(1f)) {
            Text(it.title, color = if (past) p.faint else p.fg, fontSize = 14.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val time = if (it.allDay) "終日" else "${hm(it.time)}–${hm(it.end)}"
            Text(time + (if (it.sub.isNotEmpty()) " · ${it.sub}" else "") + (if (current) " · 今" else ""), color = if (current) p.accent else p.faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 全画面の広い画面で、左に出す予定の列（日ごと。終日が先）。 */
@Composable
internal fun AgendaColumn(items: List<TimelineItem>?, open: TimelineOpen, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val now = System.currentTimeMillis()
    val events = items.orEmpty().filter { it.kind == TimelineKind.EVENT }
    val byDay = events.groupBy { Timeline.startOfDay(it.time) }.toSortedMap(compareByDescending { it })
    LazyColumn(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) {
                GlyphIcon(Glyph.CALENDAR, kindColor(TimelineKind.EVENT), 18.dp)
                Text("SCHEDULE", color = p.fg, fontSize = 18.sp, fontFamily = Hud.display, letterSpacing = 2.sp)
                Text("予定", color = p.muted, fontSize = 12.sp)
            }
        }
        if (events.isEmpty()) item { Note("この期間の予定はありません（予定の読み取りの許可が要ります）") }
        byDay.forEach { (day, list) ->
            item(key = "ad$day") {
                Text(Timeline.dayLabel(day, now) + "  " + SimpleDateFormat("M/d", Locale.US).format(Date(day)), color = if (day == Timeline.startOfDay(now)) p.accent else p.muted, fontSize = 13.sp, fontFamily = Hud.mono, modifier = Modifier.padding(top = 10.dp))
            }
            list.sortedWith(compareBy({ !it.allDay }, { it.time })).forEach { e ->
                item(key = "ae${e.eventId}${e.time}") {
                    Card({ open.start(eventIntent(e.eventId)) }, "予定を開く") { EventLine(e, now) }
                }
            }
        }
    }
}

