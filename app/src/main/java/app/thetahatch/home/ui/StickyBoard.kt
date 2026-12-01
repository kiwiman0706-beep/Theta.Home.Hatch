package app.thetahatch.home.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thetahatch.home.HomeModel
import app.thetahatch.home.data.Stickies
import app.thetahatch.home.data.Sticky
import app.thetahatch.home.hub.HatchShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** ホーム画面の付箋（MemoHatch の「メモして貼る」）。押すとそのメモを開く、長押しで並び・大きさ・はがす。無ければ何も出さない。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickyBoard(model: HomeModel) {
    val list = model.stickies
    if (list.isEmpty()) return
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEachIndexed { i, s -> StickyNote(model, s, i, list.size) }
    }
}

/** 付箋の紙の色（メモの色。無ければ淡い黄色）。文字はどのテーマでも濃い色。 */
private fun paper(s: Sticky): Color =
    runCatching { Color(android.graphics.Color.parseColor(s.color)) }.getOrNull() ?: Color(0xFFFFF1A8)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickyNote(model: HomeModel, s: Sticky, index: Int, count: Int) {
    val actions = LocalActions.current
    val ctx = LocalContext.current
    var menu by remember(s.id) { mutableStateOf(false) }
    val w = when (s.size) { "s" -> 132.dp; "l" -> 280.dp; else -> 180.dp }
    val lines = when (s.size) { "s" -> 4; "l" -> 12; else -> 7 }
    val shape = RoundedCornerShape(3.dp)
    val ink = Color(0xFF26221A)
    val img by produceState<Bitmap?>(null, s.image) {
        value = s.image.takeIf { it.isNotEmpty() }?.let { u ->
            withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(Uri.parse(u))?.use { BitmapFactory.decodeStream(it) } }.getOrNull() }
        }
    }
    Box {
        Column(
            Modifier.width(w).alpha(if (s.missing) 0.45f else 1f).clip(shape).background(paper(s)).border(1.dp, Color(0x33000000), shape)
                .combinedClickable(
                    onClickLabel = if (s.missing) "はがす" else "メモを開く",
                    onClick = {
                        when {
                            s.missing -> model.unstick(s.id)
                            else -> model.memoPkg()?.let { pkg -> HatchShelf.intent(pkg, HatchShelf.Item("", "", s.id, s.title, "", s.text, s.image, s.action, s.color)) }
                                ?.let(actions.start) ?: actions.toast("MemoHatch で開けません")
                        }
                    },
                    onLongClickLabel = "動かす・大きさ・はがす", onLongClick = { menu = true },
                )
                .semantics { contentDescription = "付箋：" + s.title.ifEmpty { s.text.take(20) } }
                .padding(10.dp),
        ) {
            // 上の帯（付箋の糊のところ）
            Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x22000000)))
            if (s.title.isNotEmpty()) Text(s.title, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            img?.let { Image(it.asImageBitmap(), null, Modifier.padding(top = 6.dp).fillMaxWidth().height(w * 0.5f), contentScale = ContentScale.Crop) }
            if (s.text.isNotEmpty()) Text(s.text, color = ink, fontSize = 12.sp, lineHeight = 17.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            if (s.missing) Text("メモが見つかりません（押すとはがす）", color = Color(0xFF8A1C1C), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (index > 0) DropdownMenuItem(text = { Text("前へ") }, onClick = { menu = false; model.moveSticky(s.id, -1) })
            if (index < count - 1) DropdownMenuItem(text = { Text("後ろへ") }, onClick = { menu = false; model.moveSticky(s.id, 1) })
            Stickies.SIZES.forEach { (k, label) ->
                if (k != s.size) DropdownMenuItem(text = { Text("大きさ：$label") }, onClick = { menu = false; model.resizeSticky(s.id, k) })
            }
            DropdownMenuItem(text = { Text("はがす（メモは消えません）") }, onClick = { menu = false; model.unstick(s.id) })
        }
    }
}
