package app.thetahatch.home.ui

import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import app.thetahatch.home.data.ViewSpec
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thetahatch.home.HomeModel
import app.thetahatch.home.data.Apps
import app.thetahatch.home.data.Calendar
import app.thetahatch.home.data.ClipItem
import app.thetahatch.home.data.Contacts
import app.thetahatch.home.data.Files
import app.thetahatch.home.data.TabKind
import app.thetahatch.home.data.TabSpec
import app.thetahatch.home.data.BoardItem
import app.thetahatch.home.notify.HatchNotificationListener
import app.thetahatch.home.notify.Notice
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.thetahatch.home.data.AppEntry
import app.thetahatch.home.data.IconStyle
import app.thetahatch.home.data.Person
import app.thetahatch.home.data.PinnedShortcut
import app.thetahatch.home.data.Shortcuts
import app.thetahatch.home.data.Store
import app.thetahatch.home.data.ViewItem
import app.thetahatch.home.data.VoiceMatch
import app.thetahatch.home.notify.NoticeRule

/** ドロワーの枠：見出し、ピン留め・閉じる、中身。 */
@Composable
fun DrawerFrame(model: HomeModel, id: String, docked: Boolean) {
    val p = LocalPalette.current
    val layout = LocalLayout.current
    val t = model.tab(id) ?: return
    val group = model.groupOf(t)
    val title = t.label
    // 見出しの種類は、いちばん上に置いたもの（フォルダ・予定など）。ウィジェットだけなら BOARD
    val kicker = when (val k = model.mainKind(t)) {
        TabKind.CATEGORY, TabKind.APPS -> "LAUNCH"
        else -> k.defaultLabel
    }
    val code = "%02d".format(model.tabs.indexOf(t) + 1)
    // ふつうのタブは中身の高さだけ（縦いっぱいのものを置いたとき・ピン留めしたときは縦いっぱい）
    val board = t.kind == TabKind.BOARD
    val wrap = board && !docked && !model.boardFills(t.id)
    var editing by remember(id) { mutableStateOf(false) }
    Column(if (wrap) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
        // 見出しの上の警告の帯（ALERT は太く）
        Stripes(Modifier.fillMaxWidth().height(p.hazard), color = p.group(group))
        // 見出しは 1 行：[ 種類 ] // 番号  名前  （編集）（ピン）（閉じる）
        // 見出しの帯：TERMINAL は反転、WINDOW はタイトルバーの色
        val headBg = when (p.style) { "term" -> p.fg; "window" -> p.accent; else -> androidx.compose.ui.graphics.Color.Transparent }
        val headFg = when (p.style) { "term" -> p.bg; "window" -> p.onAccent; else -> p.fg }
        val kickColor = if (p.style == "term" || p.style == "window") headFg else p.group(group)
        Row(
            Modifier.fillMaxWidth().background(headBg).padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            model.tabIcon(t)?.let { TabIconView(model, it, kickColor, 16.dp) }
            if (p.style != "soft" && p.style != "braun" && p.style != "note" && p.style != "gazee") Text("[$kicker]·$code", color = kickColor, fontSize = 10.sp, letterSpacing = 1.sp, fontFamily = Hud.mono)
            Text(title, color = headFg, fontSize = 18.sp, fontFamily = Hud.display, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // カテゴリーのタブも、アプリの上にウィジェットなどを置ける
            if (board || t.kind == TabKind.CATEGORY) GlyphButton(Glyph.GEAR, if (editing) "編集を終える" else "高さ・並び・足す", { editing = !editing }, filled = editing)
            if (docked) {
                GlyphButton(Glyph.PIN, "ピン留めを外す", { model.unpin(id) }, filled = true)
            } else if (layout.maxDocked > 0) {
                GlyphButton(Glyph.PIN, "横に並べて出しておく", { model.pin(id, layout.maxDocked) })
            }
            if (!docked) GlyphButton(Glyph.CLOSE, "閉じる", { model.close() })
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        // カテゴリー以外のタブには、置いたアプリ・ショートカットを上に並べる
        if (t.kind != TabKind.CATEGORY && t.kind != TabKind.APPS) TabAppsStrip(model, id)
        Box(if (wrap) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth()) {
            when (t.kind) {
                TabKind.APPS -> AppsDrawer(model)
                TabKind.CATEGORY -> AppsDrawer(model, only = t.folderUri.orEmpty(), split = model.opts(t.id).split) {
                    BoardDrawer(model, t, editing, inline = true)
                }
                // 0.22.0 から、ほかのタブはすべてふつうのタブ（古い種類は読み込むときに移す）
                else -> BoardDrawer(model, t, editing)
            }
        }
    }
}

/** ふつうのタブに置いた、予定・メール・LINE・人・栞・Clip・記録・Hatch。中身は今までのドロワーと同じ。 */
@Composable
fun PanelView(model: HomeModel, type: String) {
    when (BoardItem.PANELS[type]) {
        TabKind.CALENDAR -> CalendarDrawer(model)
        TabKind.MAIL -> NoticeDrawer(model, mail = true)
        TabKind.LINE -> NoticeDrawer(model, mail = false)
        TabKind.PEOPLE -> PeopleDrawer(model)
        TabKind.BOOKMARKS -> BookmarkDrawer(model)
        TabKind.CLIP -> ClipDrawer(model)
        TabKind.CAPTURE -> CaptureDrawer(model)
        TabKind.HATCH -> HatchDrawer(model)
        TabKind.MUSIC -> Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState())) { MusicCard(model); MusicShelf(model) }
        TabKind.TIMELINE -> TimelineView(model)
        else -> Note("この版では表示できないものです")
    }
}

/** ドロワーの中身を縦に並べる共通の入れ物。 */
@Composable
fun DrawerList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        content = content,
    )
}

@Composable
fun NeedPermission(text: String, button: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(text, color = LocalPalette.current.muted, fontSize = 14.sp, lineHeight = 22.sp)
        PillButton(button, onClick, primary = true)
    }
}

/**
 * 通知へのアクセスが「制限付き設定」で許可できないとき（Android 13 以降、Play 以外から入れたアプリ）の案内。
 * アプリ情報の右上の「︙」→「制限付き設定を許可」をしてから、もう一度許可する。
 */
@Composable
fun ListenerHelp() {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    val actions = LocalActions.current
    val ctx = actions.activity
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Note(
            "「制限付き設定」と出て許可できないとき：一度その画面を OK で閉じてから、下の「アプリ情報を開く」→ 右上の「︙」→「制限付き設定を許可」" +
                "（端末のロックを確かめます）。そのあと「通知へのアクセスを許可」をもう一度押してオンにします。Play ストア以外から入れたアプリだけに要る手順で、一度だけです。",
        )
        FlowRow2 {
            PillButton("アプリ情報を開く", {
                actions.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            })
        }
    }
}

private val timeFmt = SimpleDateFormat("H:mm", Locale.JAPAN)
private val dayFmt = SimpleDateFormat("M/d", Locale.JAPAN)

fun shortTime(t: Long): String {
    val now = System.currentTimeMillis()
    val d = Date(t)
    return if (dayFmt.format(d) == dayFmt.format(Date(now))) timeFmt.format(d) else dayFmt.format(d)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRow2(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

// ---- メール・LINE（届いた通知から） ----

/** 左スワイプの動きの名前。 */
internal val NOTICE_LEFT = listOf("reply" to "返信", "snooze" to "1 時間後にまた", "dismiss" to "消す", "open" to "アプリで開く")

/**
 * 通知 1 件。押すと通知を押したのと同じ画面（開けなければそのアプリ）。app を渡すと頭にアプリのアイコン。
 * 右へスワイプ＝既読（「既読」のボタンがあれば押す。無ければ消す）、左へスワイプ＝設定の動き（返信・あとで・消す・開く）。
 * 長押しで、その通知のボタン（アーカイブ・返信など）も選べる。
 */
@Composable
internal fun NoticeRow(model: HomeModel, n: Notice, zebra: Int, app: AppEntry? = null) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    val ctx = actions.activity
    var menu by remember(n.key) { mutableStateOf(false) }
    var replying by remember(n.key) { mutableStateOf(false) }
    var ruleFrom by remember(n.key) { mutableStateOf(false) }
    if (ruleFrom) NoticeRuleDialog(model, NoticeRule(Store.newId(), "", apps = listOf(n.packageName))) { ruleFrom = false }
    fun open() {
        if (!HatchNotificationListener.open(ctx, n)) ctx.packageManager.getLaunchIntentForPackage(n.packageName)?.let(actions.start)
    }
    fun read() {
        actions.toast(if (HatchNotificationListener.markRead(ctx, n)) "既読にしました" else "消しました")
    }
    fun left(kind: String) {
        when (kind) {
            "reply" -> if (n.replyAction != null) replying = true else open()
            "snooze" -> { HatchNotificationListener.snooze(n, 3600_000L); actions.toast("1 時間後にもう一度出します") }
            "dismiss" -> HatchNotificationListener.dismiss(n)
            else -> open()
        }
    }
    val leftKind = model.noticeLeft
    val leftLabel = if (leftKind == "reply" && n.replyAction == null) "開く" else NOTICE_LEFT.firstOrNull { it.first == leftKind }?.second ?: "開く"
    Box {
        SwipeRow(rightLabel = if (n.readAction != null) "既読" else "消す", leftLabel = leftLabel, onRight = ::read, onLeft = { left(leftKind) }) {
            RowButton(zebra = zebra, onClick = ::open, onLongClick = { menu = true }) {
                if (app != null) AppIcon(app, 32.dp) else Initial(n.initial)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row {
                        Text(n.title, color = p.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(shortTime(n.time), color = p.muted, fontSize = 11.sp)
                    }
                    Text(n.text, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(if (n.readAction != null) "既読にする" else "消す（既読のボタンが無い通知）") }, onClick = { menu = false; read() })
            if (n.replyAction != null) DropdownMenuItem(text = { Text("返信") }, onClick = { menu = false; replying = true })
            DropdownMenuItem(text = { Text("1 時間後にまた") }, onClick = { menu = false; left("snooze") })
            DropdownMenuItem(text = { Text("消す") }, onClick = { menu = false; HatchNotificationListener.dismiss(n) })
            DropdownMenuItem(text = { Text("このアプリの通知をホームに出す…") }, onClick = { menu = false; ruleFrom = true })
            // 通知に付いているボタン（返信・既読は上にあるので除く）
            n.actions.filter { it != n.replyAction && it != n.readAction }.forEach { a ->
                DropdownMenuItem(text = { Text(a.title?.toString() ?: "ボタン") }, onClick = {
                    menu = false
                    if (!HatchNotificationListener.fire(ctx, a)) actions.toast("押せませんでした")
                })
            }
        }
    }
    if (replying) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replying = false },
            title = { Text("${n.title} に返信", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(n.text, color = p.muted, fontSize = 12.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Field(text, { text = it }, "メッセージ", singleLine = false)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    actions.toast(if (HatchNotificationListener.reply(ctx, n, text)) "送りました" else "送れませんでした")
                    replying = false
                }, enabled = text.isNotBlank()) { Text("送る") }
            },
            dismissButton = { TextButton(onClick = { replying = false }) { Text("やめる") } },
        )
    }
}

/**
 * 横にスワイプできる行。右へ 35% 以上で onRight、左へで onLeft。動かしている間は、下に何が起きるかを出す。
 */
@Composable
private fun SwipeRow(rightLabel: String, leftLabel: String, onRight: () -> Unit, onLeft: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val right by androidx.compose.runtime.rememberUpdatedState(onRight)
    val left by androidx.compose.runtime.rememberUpdatedState(onLeft)
    var width by remember { mutableStateOf(1) }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }.clipToBounds()) {
        val o = offset.value
        if (o != 0f) Row(
            Modifier.matchParentSize().background(if (o > 0) p.accent else p.raised).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (o > 0) Arrangement.Start else Arrangement.End,
        ) {
            Text(if (o > 0) "✓ $rightLabel" else "$leftLabel ‹", color = if (o > 0) p.onAccent else p.fg, fontSize = 13.sp, fontFamily = Hud.mono)
        }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(offset.value.toInt(), 0) }
                .background(if (o != 0f) p.panel else Color.Transparent)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val v = offset.value
                                when {
                                    v > width * 0.35f -> { offset.animateTo(width.toFloat()); right(); offset.snapTo(0f) }
                                    v < -width * 0.35f -> { offset.animateTo(0f); left() }
                                    else -> offset.animateTo(0f)
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, d ->
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + d) }
                    }
                },
        ) { content() }
    }
}

/** 音声認識（端末の SpeechRecognizer）。聞き取り中は partial、終わったら候補（よい順）を返す。 */
class VoiceState(val start: () -> Unit, val stop: () -> Unit, val listening: Boolean)

@Composable
internal fun rememberVoice(onPartial: (String) -> Unit, onFinal: (List<String>) -> Unit): VoiceState {
    val actions = LocalActions.current
    val ctx = actions.activity
    var listening by remember { mutableStateOf(false) }
    val partial by androidx.compose.runtime.rememberUpdatedState(onPartial)
    val final by androidx.compose.runtime.rememberUpdatedState(onFinal)
    val recognizer = remember {
        if (android.speech.SpeechRecognizer.isRecognitionAvailable(ctx)) android.speech.SpeechRecognizer.createSpeechRecognizer(ctx) else null
    }
    androidx.compose.runtime.DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            override fun onError(error: Int) {
                listening = false
                if (error == android.speech.SpeechRecognizer.ERROR_NO_MATCH || error == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT) actions.toast("聞き取れませんでした")
                else if (error == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) actions.toast("マイクの許可がありません")
            }
            override fun onResults(results: android.os.Bundle?) {
                listening = false
                val list = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (list.isNotEmpty()) final(list)
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {
                partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { partial(it) }
            }
        })
        onDispose { runCatching { recognizer?.destroy() } }
    }
    fun begin() {
        val r = recognizer ?: run { actions.toast("この端末では音声認識が使えません（Google の音声入力を入れると使えます）"); return }
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ja-JP")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        runCatching { r.startListening(intent); listening = true }.onFailure { actions.toast("音声認識を始められませんでした") }
    }
    return VoiceState(
        start = {
            if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) begin()
            else actions.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO)) {
                if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) begin()
            }
        },
        stop = { runCatching { recognizer?.stopListening() }; listening = false },
        listening = listening,
    )
}

/** アイコンの右上に付ける通知の件数。 */
@Composable
internal fun CountBadge(n: Int, modifier: Modifier) {
    if (n <= 0) return
    val p = LocalPalette.current
    Text(if (n > 99) "99+" else n.toString(), color = p.onAccent, fontSize = 10.sp, fontFamily = Hud.mono,
        modifier = modifier.background(p.accent).padding(horizontal = 4.dp))
}

@Composable
private fun NoticeDrawer(model: HomeModel, mail: Boolean) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    val ctx = actions.activity
    val all by HatchNotificationListener.notices.collectAsState()
    val list = all.filter { if (mail) it.packageName in Notice.MAIL else it.isLine }
    val enabled = HatchNotificationListener.isEnabled(ctx)
    if (mail && model.mailSource == "gmail") { GmailList(model); return }
    DrawerList {
        if (mail) item { MailSourceRow(model) }
        if (!enabled) {
            item {
                NeedPermission(
                    if (mail) "届いたメールの通知をここに並べます。通知の内容は端末の中だけで使い、保存も送信もしません。"
                    else "LINE には公開 API がないため、届いた通知をここに並べ、押すと LINE の該当トークを開きます。通知の内容は端末の中だけで使います。",
                    "通知へのアクセスを許可",
                ) {
                    actions.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            }
            item { ListenerHelp() }
        } else if (list.isEmpty()) {
            item { Note(if (mail) "新しいメールの通知はありません" else "新しいトークの通知はありません") }
        }
        itemsIndexed(list, key = { _, it -> it.key }) { zi, n -> NoticeRow(model, n, zi) }
        item {
            FlowRow2 {
                if (mail) {
                    PillButton("メールを開く", { actions.start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
                    PillButton("作成", { actions.start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))) })
                } else {
                    PillButton("LINE を開く", {
                        val i = ctx.packageManager.getLaunchIntentForPackage(Contacts.LINE_PACKAGE)
                        if (i != null) actions.start(i) else actions.toast("LINE が入っていません")
                    })
                }
            }
        }
    }
}

/** メールのタブの上：届いた通知か、Gmail の検索（重要など）か。 */
@Composable
private fun MailSourceRow(model: HomeModel) {
    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniButton("通知", "届いた通知を出す", primary = model.mailSource != "gmail") { model.changeMailSource("notice") }
        MiniButton("Gmail", "Gmail の検索に合うメールを出す（重要など）", primary = model.mailSource == "gmail") { model.changeMailSource("gmail") }
    }
}

/** Gmail の検索に合うメール（既定は「重要」）。押すと Gmail で開く。 */
@Composable
private fun GmailList(model: HomeModel) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (model.gmailList.isEmpty()) model.refreshGmail() }
    DrawerList {
        item { MailSourceRow(model) }
        item {
            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val preset = app.thetahatch.home.drive.Gmail.PRESETS.firstOrNull { it.second == model.gmailQuery }?.first
                Text(preset ?: model.gmailQuery, color = p.fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                MiniButton("⚙", "絞り込みを変える") { editing = true }
                MiniButton("↻", "読み直す") { model.refreshGmail() }
            }
        }
        if (model.gmailLoading) item { Note("読み込んでいます…") }
        model.gmailError?.let { e -> item { Text(e, color = p.accent, fontSize = 13.sp) } }
        if (!model.gmailLoading && model.gmailError == null && model.gmailList.isEmpty()) item { Note("合うメールはありません") }
        itemsIndexed(model.gmailList, key = { _, m -> m.id }) { zi, m ->
            RowButton(zebra = zi, onClick = {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/mail/u/0/#all/${m.threadId}"))
                if (actions.activity.packageManager.getLaunchIntentForPackage(app.thetahatch.home.drive.Gmail.GMAIL_PACKAGE) != null) i.setPackage(app.thetahatch.home.drive.Gmail.GMAIL_PACKAGE)
                runCatching { actions.start(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { actions.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/mail/u/0/#all/${m.threadId}"))) }
            }) {
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(m.from, color = p.fg, fontSize = 13.sp, fontWeight = if (m.unread) androidx.compose.ui.text.font.FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(java.text.SimpleDateFormat("M/d H:mm", java.util.Locale.JAPAN).format(java.util.Date(m.date)), color = p.faint, fontSize = 11.sp)
                    }
                    Text(m.subject, color = p.fg, fontSize = 14.sp, fontWeight = if (m.unread) androidx.compose.ui.text.font.FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(m.snippet, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item {
            FlowRow2 {
                PillButton("Gmail を開く", { actions.activity.packageManager.getLaunchIntentForPackage(app.thetahatch.home.drive.Gmail.GMAIL_PACKAGE)?.let(actions.start) ?: actions.toast("Gmail が入っていません") })
                PillButton("作成", { actions.start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))) })
            }
        }
    }
    if (editing) {
        var q by remember { mutableStateOf(model.gmailQuery) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Gmail の絞り込み") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow2 { app.thetahatch.home.drive.Gmail.PRESETS.forEach { (label, query) -> PillButton(label, { q = query }, primary = q == query) } }
                    Field(q, { q = it }, "Gmail の検索の書き方（例 is:important label:仕事）")
                    Note("Gmail の検索窓と同じ書き方です。is:important（重要）・is:unread（未読）・is:starred（スター）・from:・label:・newer_than:7d など。")
                }
            },
            confirmButton = { TextButton(onClick = { model.changeGmailQuery(q); editing = false }) { Text("決める") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("やめる") } },
        )
    }
}

// ---- 人 ----

@Composable
private fun PeopleDrawer(model: HomeModel) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    if (!model.has(Manifest.permission.READ_CONTACTS)) {
        NeedPermission("端末の連絡先を表示します。スター（お気に入り）を付けた人が先頭に並び、ホームにも出ます。", "連絡先の読み取りを許可") {
            actions.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS)) { model.refreshPeople() }
        }
        return
    }
    var q by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Long?>(null) }
    val list = model.people.filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
    val favorites = list.filter { it.starred }
    var registering by remember { mutableStateOf(false) }
    if (registering) RegisterDialog(model, "contact") { registering = false }
    var linking by remember { mutableStateOf<Person?>(null) }
    linking?.let { pe -> LineRoomDialog(model, pe) { linking = null } }
    val meishi = remember { model.scanIntent("meishi") }
    DrawerList {
        item {
            // 絞り込みの横に、貼り付けて登録（Gemini）・名刺を撮る（Meishi）を絵文字で
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Field(q, { q = it }, "名前で絞り込み", Modifier.weight(1f))
                MiniButton("📃⊕", "貼り付けて連絡先に登録", primary = true) { registering = true }
                if (meishi != null) MiniButton("📷⊕", "名刺を撮って登録（Meishi）", onLongClick = { model.hatchLaunch("meishi")?.let(actions.start) }, longDescription = "Meishi を開く") { actions.start(meishi) }
            }
        }
        item(key = "favpeople") { Column(Modifier.padding(bottom = 10.dp)) { SectionTitle("よく連絡する人"); FavPeopleRow(model) } }
        // スター付きの人は、顔写真を大きめに横へ並べる
        if (favorites.isNotEmpty()) item(key = "fav") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                favorites.forEach { f ->
                    Column(
                        Modifier.width(72.dp).clickable(onClickLabel = "電話・メールなど") { expanded = if (expanded == f.id) null else f.id },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Face(f, 64.dp, highlight = expanded == f.id)
                        Text(f.name, color = p.fg, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        // 上の顔から選んだ人の連絡（下の一覧まで探しに行かなくていいように、すぐ下に出す）
        favorites.firstOrNull { it.id == expanded }?.let { person ->
            item(key = "favActions") {
                Column(Modifier.padding(bottom = 10.dp)) {
                    Text(person.name, color = p.fg, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                    PersonActions(model, person) { linking = person }
                }
            }
        }
        itemsIndexed(list, key = { _, it -> it.id }) { zi, person ->
            Column {
                RowButton(zebra = zi, onClick = { expanded = if (expanded == person.id) null else person.id }) {
                    Face(person, 44.dp)
                    TwoLines(person.name, listOfNotNull(person.phone, person.email).joinToString(" · ").ifEmpty { null }, Modifier.weight(1f))
                    if (person.starred) Text("★", color = p.accent, fontSize = 13.sp)
                }
                if (expanded == person.id) {
                    PersonActions(model, person) { linking = person }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (list.isEmpty()) item { Note("連絡先がありません") }
    }
}

/** 人を選んだときの連絡：電話・メール・LINE（結んだトーク、無ければ「LINE と結ぶ」）・詳細・よく連絡する人。 */
@Composable
private fun PersonActions(model: HomeModel, person: Person, link: () -> Unit) {
    val actions = LocalActions.current
    FlowRow2 {
        person.phone?.let { PillButton("電話", { actions.start(Contacts.dialIntent(it)) }) }
        person.email?.let { PillButton("メール", { actions.start(Contacts.mailIntent(it)) }) }
        // LINE：結んだトークがあれば直接開く。無ければ結ぶ
        val l = model.lineLinks[person.lookupKey]
        if (l != null) {
            PillButton("LINE（${l.label}）", { model.openLine(l.shortcutId, actions.start) }, primary = true)
            PillButton("LINE を外す", { model.unlinkLine(person) })
        } else PillButton("LINE と結ぶ", link, primary = true)
        PillButton("詳細", { actions.start(Contacts.viewIntent(person)) })
        val fk = "c:" + person.lookupKey
        PillButton(if (model.isFav(fk)) "★ よく連絡する人" else "☆ よく連絡する人に", { model.toggleFav(app.thetahatch.home.data.FavPerson(fk, person.name)) })
    }
}

/** 連絡先の顔写真。無ければ頭文字。 */
@Composable
internal fun Face(person: Person, size: androidx.compose.ui.unit.Dp, highlight: Boolean = false) {
    val p = LocalPalette.current
    val ctx = LocalActions.current.activity
    val photo by produceState<android.graphics.Bitmap?>(null, person.photo) {
        value = person.photo?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull()
            }
        }
    }
    val b = photo
    if (b == null) {
        Initial(person.initial, size)
        return
    }
    Image(
        b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).border(if (highlight) 2.dp else 1.dp, if (highlight) p.accent else p.line).corners(p.accent, 6.dp),
    )
}

// ---- アプリ ----

/** アプリの一覧。カテゴリーごとに並べ、上の札で絞り込む。未分類があれば仕分けガイドへ。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppMenu(model: HomeModel, app: AppEntry, expanded: Boolean, close: () -> Unit, shortcuts: () -> Unit, move: () -> Unit) {
    val actions = LocalActions.current
    var naming by remember { mutableStateOf(false) }
    if (naming) NicknameDialog(model, app) { naming = false }
    DropdownMenu(expanded = expanded, onDismissRequest = close) {
        DropdownMenuItem(text = { Text("ショートカット（タブに置く）") }, onClick = { close(); shortcuts() })
        DropdownMenuItem(text = { Text(model.nicknamesOf(app).let { if (it.isEmpty()) "呼び名をつける（声で開く・検索）" else "呼び名：" + it.joinToString("、") }) }, onClick = { close(); naming = true })
        DropdownMenuItem(text = { Text(if (model.isStartPinned(app)) "スタートから外す" else "スタートにピン留め") }, onClick = { close(); model.toggleStartPin(app.key) })
        DropdownMenuItem(text = { Text(if (model.isTaskbarPinned(app.key)) "タスクバーから外す" else "タスクバーにピン留め") }, onClick = { close(); model.toggleTaskbarPin(app.key) })
        DropdownMenuItem(text = { Text(if (model.isPinned(app)) "端の下のピン留めを外す" else "端の下にピン留め") }, onClick = { close(); model.toggleDockApp(app) })
        DropdownMenuItem(text = { Text("カテゴリーを変える") }, onClick = { close(); move() })
        DropdownMenuItem(text = { Text("アプリ情報") }, onClick = { actions.start(Apps.infoIntent(app.packageName)); close() })
        if (!Apps.isSystem(actions.activity, app.packageName)) {
            DropdownMenuItem(text = { Text("アンインストール") }, onClick = { actions.start(Apps.uninstallIntent(app.packageName)); close() })
        }
        if ((model.iconMode == IconStyle.GEMINI || model.iconMode == IconStyle.THEME) && model.hasGeminiKey) {
            DropdownMenuItem(text = { Text("アイコンを Gemini で作り直す") }, onClick = { close(); model.clearGeminiIcons(app); model.startGeminiIcons(app) })
        }
    }
}

/** アプリの呼び名：声で開くときや検索で、アプリの名前の代わりに使える。いくつでも（「、」で区切る）。 */
@Composable
private fun NicknameDialog(model: HomeModel, app: AppEntry, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(model.nicknamesOf(app).joinToString("、")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("「${app.label}」の呼び名") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Note("声で開くとき・検索で、この名前でも見つかります。ひらがなで入れておくと聞き取りと合いやすいです。いくつか付けるときは「、」で区切ります。")
                model.autoNicknamesOf(app).takeIf { it.isNotEmpty() }?.let { auto -> Note("Gemini が付けた読み：" + auto.joinToString("、") + "（こちらも使います）") }
                Field(text, { text = it }, "例：かけいぼ、おかね")
            }
        },
        confirmButton = { TextButton(onClick = { model.setNicknames(app, text); onDismiss() }) { Text("決める") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる") } },
    )
}

@Composable
private fun ShortcutMenu(model: HomeModel, sc: PinnedShortcut, expanded: Boolean, close: () -> Unit, rename: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = close) {
        DropdownMenuItem(text = { Text(if ("sc:" + sc.id in model.startPins) "スタートから外す" else "スタートにピン留め") }, onClick = { close(); model.toggleStartPin("sc:" + sc.id) })
        DropdownMenuItem(text = { Text(if (model.isTaskbarPinned("sc:" + sc.id)) "タスクバーから外す" else "タスクバーにピン留め") }, onClick = { close(); model.toggleTaskbarPin("sc:" + sc.id) })
        DropdownMenuItem(text = { Text(if ("sc:" + sc.id in model.favoriteApps) "端の下のピン留めを外す" else "端の下にピン留め") }, onClick = { close(); model.toggleDock("sc:" + sc.id) })
        DropdownMenuItem(text = { Text("名前を変える") }, onClick = { close(); rename() })
        DropdownMenuItem(text = { Text("このショートカットを外す") }, onClick = { close(); model.removeShortcut(sc.id) })
    }
}

/** アプリの持っているショートカット。押すと開き、「置く」でこのカテゴリーのタブに置く。既定のホームのときだけ読める。 */
@Composable
internal fun AppShortcutsDialog(model: HomeModel, app: AppEntry, catId: String, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalActions.current.activity
    val ok = remember { Shortcuts.available(ctx) }
    val list = remember(app.packageName) { if (ok) Shortcuts.forApp(ctx, app.packageName) else emptyList() }
    val target = catId.ifEmpty { model.appCategories[app.key].orEmpty() }
    // "tab:<id>" はカテゴリー以外のタブ
    val targetName = model.categories.firstOrNull { it.id == target }?.name
        ?: target.takeIf { it.startsWith("tab:") }?.removePrefix("tab:")?.let { id -> model.tab(id)?.label }
        ?: if (target == HomeModel.DOCK) "端の下" else "未分類"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    !ok -> Text("ショートカットは、このアプリを既定のホームにすると使えます。", color = p.muted, fontSize = 13.sp)
                    list.isEmpty() -> Text("このアプリにはショートカットがありません。LINE のトークルームなどは、そのアプリの「ホーム画面に追加」からも置けます。", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
                    else -> Text("「置く」で「$targetName」のタブに。LINE のトークルームなどは、そのアプリの「ホーム画面に追加」でも置けます。", color = p.muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
                list.forEachIndexed { zi, s ->
                    RowButton(zebra = zi, onClick = { Shortcuts.start(ctx, s); onDismiss() }) {
                        Text(Shortcuts.label(s), color = p.fg, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        PillButton("置く", { model.addShortcut(s, target); onDismiss() })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

/** アプリの一覧の大きさ（S・M・L・XL）ごとのアイコンの辺と、グリッドの 1 マスの幅。 */
private val listIcon = listOf(24.dp, 32.dp, 40.dp, 52.dp)
private val appIcon = listOf(36.dp, 44.dp, 56.dp, 72.dp)
private val appCell = listOf(64.dp, 76.dp, 92.dp, 112.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppsDrawer(model: HomeModel, only: String? = null, split: Boolean = false, header: (@Composable () -> Unit)? = null) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    var q by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<String?>(only) } // null=すべて、"" = 未分類、それ以外はカテゴリー id
    if (only != null && filter != only) filter = only
    var menuFor by remember { mutableStateOf<String?>(null) }
    var moving by remember { mutableStateOf<AppEntry?>(null) }
    var sorting by remember { mutableStateOf(false) }
    val unsorted = model.apps.count { model.categoryOf(it) == null }
    val notices by HatchNotificationListener.notices.collectAsState()
    val reorder = rememberReorderState()
    val counts = notices.groupingBy { it.packageName }.eachCount()
    // 見せ方（一覧・グリッド・大きさ）は、全体とカテゴリーのタブごとに覚える。カテゴリーのタブは初めからグリッド
    val viewKey = if (only != null) "apps:$only" else "apps"
    val spec = model.viewFor(listOf(viewKey), mostlyMedia = only != null)
    val visible = model.apps.filter { model.appMatches(it, q) }
    // カテゴリーの並び順で見出しを付ける。未分類は最後
    val groups = (model.categories.map { c -> c.id to c.name } + ("" to "未分類"))
        .filter { (id, _) -> filter == null || filter == id }
        .map { (id, name) -> Triple(id, name, model.ordered(id, visible.filter { (model.appCategories[it.key] ?: "") == id || id == "" && model.categoryOf(it) == null }.distinct())) }
        .filter { g -> g.third.isNotEmpty() || model.shortcuts.any { it.catId == g.first } }
    // START（すべてのアプリ）で「ショートカットを隠す」なら出さない（カテゴリーのタブはそのまま）
    val hideSc = only == null && model.appsHideShortcuts
    val shortcutsOf = { catId: String -> if (hideSc) emptyList() else model.shortcuts.filter { it.catId == catId && (q.isBlank() || it.label.contains(q, ignoreCase = true)) } }
    var scMenu by remember { mutableStateOf<String?>(null) }
    var scRenaming by remember { mutableStateOf<PinnedShortcut?>(null) }
    var shortcutsFor by remember { mutableStateOf<Pair<AppEntry, String>?>(null) }

    // 音声でアプリを開く：聞き取った言葉を絞り込みに入れ、1 つに決まればそのまま開く
    val voice = rememberVoice(
        onPartial = { q = it },
        onFinal = { heard ->
            val hit = VoiceMatch.pickAny(model.apps, { model.namesOf(it) }, heard)
            if (hit != null) {
                actions.toast("「${hit.label}」を開きます")
                model.close()
                actions.start(Apps.launchIntent(hit))
            } else {
                q = heard.firstOrNull()?.let { VoiceMatch.core(it) }.orEmpty()
            }
        },
    )
    LaunchedEffect(model.voicePending) {
        if (model.voicePending && only == null) {
            model.voicePending = false
            voice.start()
        }
    }

    // グリッドのショートカット 1 つ（アプリと同じマス）
    @Composable
    fun ShortcutCell(sc: PinnedShortcut, id: String) {
        Box(Modifier.zIndex(if (reorder.dragging == "sc:" + sc.id) 10f else 0f)) {
            Column(
                Modifier.width(appCell[spec.size])
                    .reorderable(reorder, "sc:" + sc.id, "sc:$id", p.accent, onMenu = { scMenu = sc.id }) { from, to -> model.moveShortcutTo(from.removePrefix("sc:"), to.removePrefix("sc:")) }
                    .combinedClickable(onClick = { model.launchShortcut(sc) }, onLongClick = {}, onClickLabel = "開く")
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box {
                    ShortcutIcon(sc, appIcon[spec.size])
                    Box(Modifier.align(Alignment.BottomEnd).size(10.dp).background(p.accent))
                }
                Text(sc.label, color = p.fg, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp))
            }
            ShortcutMenu(model, sc, scMenu == sc.id, { scMenu = null }) { scRenaming = sc }
        }
    }

    @Composable
    fun ShortcutHeading(n: Int) {
        Row(Modifier.padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SHORTCUTS", color = p.muted, fontSize = 11.sp, fontFamily = Hud.mono, letterSpacing = 1.5.sp)
            Text("%02d".format(n), color = p.faint, fontSize = 11.sp)
            Ticks(Modifier.weight(1f).height(5.dp))
        }
    }

    DrawerList {
        // カテゴリーのタブに置いたウィジェットなど（アプリの上、一緒にスクロール）
        if (header != null) item(key = "board") { Box(Modifier.padding(bottom = 8.dp)) { header() } }
        if (voice.listening) item {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).border(1.dp, p.accent).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlyphIcon(Glyph.MIC, p.accent)
                Text("LISTENING… アプリの名前を言ってください", color = p.fg, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("やめる", color = p.accent, fontSize = 13.sp, modifier = Modifier.clickable { voice.stop() }.padding(4.dp))
            }
        }
        item {
            // 1 段目：絞り込みとマイク。2 段目：仕分け・一覧／グリッド・大きさ（狭い画面でも欄がつぶれないよう 2 段に）
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // START（すべてのアプリ）を開いたら、すぐ打てるよう絞り込みに合わせる（声で開いたとき・カテゴリーのタブは除く）
                    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                    LaunchedEffect(Unit) {
                        if (only == null && !model.voicePending && !voice.listening) {
                            kotlinx.coroutines.delay(150)
                            runCatching { focus.requestFocus(); keyboard?.show() }
                        }
                    }
                    Field(q, { q = it }, "名前で絞り込み", Modifier.weight(1f).focusRequester(focus))
                    GlyphButton(Glyph.MIC, "声でアプリを開く", { if (voice.listening) voice.stop() else voice.start() }, filled = voice.listening)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (only == null) PillButton(if (unsorted > 0) "仕分け %d".format(unsorted) else "仕分け", { sorting = true }, primary = unsorted > 0)
                    Spacer(Modifier.weight(1f))
                    GlyphButton(if (spec.grid) Glyph.LIST else Glyph.GRID, if (spec.grid) "一覧で見る" else "グリッドで見る", { model.setView(viewKey, spec.copy(grid = !spec.grid)) })
                    Box(Modifier.size(44.dp).clickable(onClickLabel = "大きさを変える") { model.setView(viewKey, spec.copy(size = (spec.size + 1) % ViewSpec.SIZES)) }, contentAlignment = Alignment.Center) {
                        Text(ViewSpec.NAMES[spec.size], color = p.muted, fontSize = 12.sp, fontFamily = Hud.mono, modifier = Modifier.border(1.dp, p.line).padding(horizontal = 5.dp, vertical = 2.dp))
                    }
                }
            }
        }
        // START のピン留め：いちばん上に大きく。長押しで並べ替え・外す
        if (only == null && q.isBlank()) {
            val starts = model.startItems()
            if (starts.isNotEmpty()) item(key = "start") {
                Column(Modifier.padding(bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).background(p.accent))
                        Text("START", color = p.accent, fontSize = 12.sp, fontFamily = Hud.mono, letterSpacing = 1.5.sp)
                        Ticks(Modifier.weight(1f).height(5.dp))
                    }
                    FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        starts.forEachIndexed { i, (key, item) ->
                            var menu by remember(key) { mutableStateOf(false) }
                            Box {
                                Column(
                                    Modifier.width(76.dp)
                                        // 長押しのままドラッグで並べ替え、動かさずに離すとメニュー
                                        .reorderable(reorder, "start:$key", "start", p.accent, onMenu = { menu = true }) { from, to -> model.moveStartPinTo(from.removePrefix("start:"), to.removePrefix("start:")) }
                                        .combinedClickable(onClickLabel = "開く", onLongClick = {}) { dockLaunch(model, actions, item) }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    DockIcon(model, item, 52.dp)
                                    Text(dockLabel(item), color = p.fg, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp))
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("スタートから外す") }, onClick = { menu = false; model.toggleStartPin(key) })
                                }
                            }
                        }
                    }
                }
            }
        }
        // すべてのアプリ：端の下に置いたもの（ピン留め）を上に 1 列で。長押しで外す（START のピン留めがあるときは、そちらだけ）
        if (only == null && q.isBlank() && model.startPins.isEmpty()) {
            val pinned = model.dockItems()
            if (pinned.isNotEmpty()) item(key = "pinned") {
                Column(Modifier.padding(bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlyphIcon(Glyph.PIN, p.accent, 12.dp)
                        Text("PINNED", color = p.muted, fontSize = 11.sp, fontFamily = Hud.mono, letterSpacing = 1.5.sp)
                        Ticks(Modifier.weight(1f).height(5.dp))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp)) {
                        pinned.forEach { (key, item) ->
                            var unpin by remember(key) { mutableStateOf(false) }
                            Box {
                                Column(
                                    Modifier.width(60.dp)
                                        .combinedClickable(
                                            onClick = { dockLaunch(model, actions, item) },
                                            onLongClick = { unpin = true },
                                        )
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    DockIcon(model, item, 36.dp)
                                    Text(
                                        dockLabel(item),
                                        color = p.fg, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                DropdownMenu(expanded = unpin, onDismissRequest = { unpin = false }) {
                                    DropdownMenuItem(text = { Text("ピン留めを外す") }, onClick = { unpin = false; model.toggleDock(key) })
                                }
                            }
                        }
                    }
                }
            }
        }
        if (only != null && model.categories.none { it.id == only }) item {
            Note("このタブのカテゴリーは消されました。タブを長押しして外してください。")
        }
        if (only == null) item {
            // カテゴリーの札：文字を 90 度倒した細い札を横に並べ、入りきらなければ横にスクロール（場所を取らないように）
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.Top) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top) {
                    @Composable
                    fun chip(label: String, id: String?) {
                        val on = filter == id
                        Box(
                            Modifier.background(if (on) p.accent else Color.Transparent).border(1.dp, if (on) p.accent else p.line)
                                .clickable(onClickLabel = "${label}で絞り込む") { filter = if (on && id != null) null else id }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        ) { VerticalLabel(label, if (on) p.onAccent else p.fg, 12) }
                    }
                    chip("ALL %d".format(model.apps.size), null)
                    model.categories.forEach { c -> chip("${c.name} ${model.appCategories.count { it.value == c.id }}", c.id) }
                    if (unsorted > 0) chip("未分類 $unsorted", "")
                }
                // 札の右に、ショートカットを隠すチェック（縦に詰めて）
                Column(
                    Modifier.padding(start = 6.dp).clickable(onClickLabel = "ショートカットを隠す・出す") { model.changeAppsHideShortcuts(!model.appsHideShortcuts) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    androidx.compose.material3.Checkbox(checked = model.appsHideShortcuts, onCheckedChange = { model.changeAppsHideShortcuts(it) })
                    Text("SC を\n隠す", color = p.muted, fontSize = 10.sp, lineHeight = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        if (only == null && model.categories.isEmpty()) {
            item {
                DashedBox("アプリが多いときは「仕分け」で、カテゴリーを用意してから 1 つずつ振り分けられます。", Modifier.padding(bottom = 8.dp))
            }
        }
        groups.forEach { (id, name, list) ->
            val scs = shortcutsOf(id)
            item(key = "h:$id") {
                Row(Modifier.padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(name)
                    Text("%02d".format(list.size + scs.size), color = p.faint, fontSize = 11.sp)
                    Ticks(Modifier.weight(1f).height(5.dp))
                }
            }
            if (spec.grid) item(key = "g:$id") {
                FlowRow(Modifier.zIndex(if (list.any { it.key == reorder.dragging }) 10f else 0f).fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    list.forEach { app ->
                        Box(Modifier.zIndex(if (reorder.dragging == app.key) 10f else 0f)) {
                            Column(
                                Modifier.width(appCell[spec.size])
                                    // 長押し→ドラッグで同じカテゴリーの中を並べ替え。動かさずに離すとメニュー
                                    .reorderable(reorder, app.key, "app:$id", p.accent, onMenu = { menuFor = app.key }) { from, to -> model.moveAppTo(id, list, from, to) }
                                    .combinedClickable(onClick = { actions.start(Apps.launchIntent(app)) }, onLongClick = {}, onClickLabel = "開く")
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box {
                                    AppIcon(app, appIcon[spec.size])
                                    CountBadge(counts[app.packageName] ?: 0, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
                                }
                                Text(app.label, color = p.fg, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp))
                            }
                            AppMenu(model, app, menuFor == app.key, { menuFor = null }, { shortcutsFor = app to id }) { moving = app }
                        }
                    }
                    // 置いたショートカット（LINE のトークルームなど）。アプリと同じマスに、角に小さな印。「別の段」なら下の段に
                    if (!split) scs.forEach { sc -> ShortcutCell(sc, id) }
                }
            }
            if (spec.grid && split && scs.isNotEmpty()) item(key = "gs:$id") {
                Column {
                    ShortcutHeading(scs.size)
                    FlowRow(Modifier.zIndex(if (scs.any { "sc:" + it.id == reorder.dragging }) 10f else 0f).fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        scs.forEach { sc -> ShortcutCell(sc, id) }
                    }
                }
            }
            if (!spec.grid && !split) {
                scs.forEachIndexed { zi, sc ->
                    item(key = "sc:$id:${sc.id}") {
                        Box(Modifier.zIndex(if (reorder.dragging == "sc:" + sc.id) 10f else 0f)) {
                            RowButton(
                                zebra = list.size + zi,
                                onClick = { model.launchShortcut(sc) },
                                onLongClick = {},
                                label = "開く",
                                modifier = Modifier.reorderable(reorder, "sc:" + sc.id, "sc:$id", p.accent, onMenu = { scMenu = sc.id }) { from, to -> model.moveShortcutTo(from.removePrefix("sc:"), to.removePrefix("sc:")) },
                            ) {
                                ShortcutIcon(sc, listIcon[spec.size])
                                Text(sc.label, color = p.fg, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("SHORTCUT", color = p.faint, fontSize = 9.sp, fontFamily = Hud.mono)
                            }
                            ShortcutMenu(model, sc, scMenu == sc.id, { scMenu = null }) { scRenaming = sc }
                        }
                    }
                }
            }
            if (!spec.grid) list.forEachIndexed { zi, app ->
                item(key = "$id:${app.key}") {
                    Box(Modifier.zIndex(if (reorder.dragging == app.key) 10f else 0f)) {
                        RowButton(
                            zebra = zi,
                            onClick = { actions.start(Apps.launchIntent(app)) },
                            onLongClick = {},
                            label = "開く",
                            modifier = Modifier.reorderable(reorder, app.key, "app:$id", p.accent, onMenu = { menuFor = app.key }) { from, to -> model.moveAppTo(id, list, from, to) },
                        ) {
                            AppIcon(app, listIcon[spec.size])
                            Text(app.label, color = p.fg, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            CountBadge(counts[app.packageName] ?: 0, Modifier)
                        }
                        AppMenu(model, app, menuFor == app.key, { menuFor = null }, { shortcutsFor = app to id }) { moving = app }
                    }
                }
            }
            if (!spec.grid && split && scs.isNotEmpty()) {
                item(key = "sh:$id") { ShortcutHeading(scs.size) }
                scs.forEachIndexed { zi, sc ->
                    item(key = "sc2:$id:${sc.id}") {
                        Box(Modifier.zIndex(if (reorder.dragging == "sc:" + sc.id) 10f else 0f)) {
                            RowButton(
                                zebra = zi,
                                onClick = { model.launchShortcut(sc) },
                                onLongClick = {},
                                label = "開く",
                                modifier = Modifier.reorderable(reorder, "sc:" + sc.id, "sc:$id", p.accent, onMenu = { scMenu = sc.id }) { from, to -> model.moveShortcutTo(from.removePrefix("sc:"), to.removePrefix("sc:")) },
                            ) {
                                ShortcutIcon(sc, listIcon[spec.size])
                                Text(sc.label, color = p.fg, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("SHORTCUT", color = p.faint, fontSize = 9.sp, fontFamily = Hud.mono)
                            }
                            ShortcutMenu(model, sc, scMenu == sc.id, { scMenu = null }) { scRenaming = sc }
                        }
                    }
                }
            }
        }
        // カテゴリーのタブ：そのカテゴリーのアプリに届いている通知を、アプリの下に並べる
        if (only != null) {
            val pkgs = groups.flatMap { it.third }.associateBy { it.packageName }
            val mine = notices.filter { it.packageName in pkgs }
            item(key = "n:head") {
                Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("NOTICE / 通知")
                    Text("%02d".format(mine.size), color = if (mine.isEmpty()) p.faint else p.accent, fontSize = 11.sp)
                    Ticks(Modifier.weight(1f).height(5.dp))
                    // 並び：時系列・アプリ別
                    listOf("time" to "時系列", "app" to "アプリ別").forEach { (k, label) ->
                        val on = model.noticeOrder == k
                        Text(label, color = if (on) p.onAccent else p.muted, fontSize = 11.sp,
                            modifier = Modifier.background(if (on) p.accent else Color.Transparent).border(1.dp, if (on) p.accent else p.line)
                                .clickable { model.changeNoticeOrder(k) }.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
            if (!HatchNotificationListener.isEnabled(actions.activity)) item(key = "n:perm") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Note("通知へのアクセスを許可すると、このカテゴリーのアプリの通知がここに並びます（端末の中だけで使い、保存も送信もしません）。")
                    PillButton("通知へのアクセスを許可", { actions.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
                    ListenerHelp()
                }
            } else if (mine.isEmpty()) item(key = "n:none") { Note("新しい通知はありません") }
            if (model.noticeOrder == "app") {
                // アプリ別：新しい通知が来たアプリから順に、アプリの見出しの下にまとめる
                mine.groupBy { it.packageName }.forEach { (pkg, list) ->
                    val app = pkgs[pkg]
                    item(key = "ng:$pkg") {
                        Row(Modifier.padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            app?.let { AppIcon(it, 20.dp) }
                            Text(app?.label ?: pkg, color = p.fg, fontSize = 13.sp, fontFamily = Hud.mono)
                            Text("%02d".format(list.size), color = p.accent, fontSize = 11.sp, fontFamily = Hud.mono)
                        }
                    }
                    itemsIndexed(list, key = { _, it -> "n:" + it.key }) { zi, n -> NoticeRow(model, n, zi) }
                }
            } else {
                itemsIndexed(mine, key = { _, it -> "n:" + it.key }) { zi, n -> NoticeRow(model, n, zi, pkgs[n.packageName]) }
            }
        }
        item { Note("長押しして動かすと並べ替え、動かさずに離すと「カテゴリーを変える」「アンインストール」など。") }
    }

    shortcutsFor?.let { (app, catId) -> AppShortcutsDialog(model, app, catId) { shortcutsFor = null } }
    scRenaming?.let { sc ->
        var name by remember(sc.id) { mutableStateOf(sc.label) }
        AlertDialog(
            onDismissRequest = { scRenaming = null },
            title = { Text("ショートカットの名前") },
            text = { Field(name, { name = it.take(20) }, "名前") },
            confirmButton = { TextButton(onClick = { model.renameShortcut(sc.id, name); scRenaming = null }, enabled = name.isNotBlank()) { Text("保存") } },
            dismissButton = { TextButton(onClick = { scRenaming = null }) { Text("やめる") } },
        )
    }
    moving?.let { app ->
        var creating by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { moving = null },
            title = { Text(app.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        model.categories.forEach { c ->
                            ChoiceButton(c.name, selected = model.categoryOf(app) == c, suggested = model.suggestedCategory(app) == c) { model.assign(app, c); moving = null }
                        }
                        ChoiceButton("未分類に戻す", selected = model.categoryOf(app) == null) { model.assign(app, null); moving = null }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(creating, { creating = it.take(12) }, "新しいカテゴリー", Modifier.weight(1f))
                        PillButton("作る", { if (creating.isNotBlank()) { model.assign(app, model.addCategory(creating)); moving = null } }, enabled = creating.isNotBlank())
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moving = null }) { Text("閉じる") } },
        )
    }
    if (sorting) SortGuide(model) { sorting = false }
}

// ---- 栞 ----

@Composable
private fun BookmarkDrawer(model: HomeModel) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    var adding by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    DrawerList {
        if (model.bookmarks.isEmpty()) item { Note("まだありません。下の「＋ 追加」か、ブラウザーの共有メニュー →「Clip に保存」→ Clip から「栞へ」で登録できます。") }
        itemsIndexed(model.bookmarks, key = { _, it -> it.id }) { zi, b ->
            Box {
                RowButton(zebra = zi, onClick = { actions.start(Intent(Intent.ACTION_VIEW, Uri.parse(b.url))) }, onLongClick = { menuFor = b.id }) {
                    Initial(b.name.take(1))
                    TwoLines(b.name, Uri.parse(b.url).host ?: b.url, Modifier.weight(1f))
                }
                DropdownMenu(expanded = menuFor == b.id, onDismissRequest = { menuFor = null }) {
                    DropdownMenuItem(text = { Text("削除") }, onClick = { model.removeBookmark(b); menuFor = null })
                }
            }
        }
        item { FlowRow2 { PillButton("＋ 追加", { adding = true }) } }
    }
    if (adding) BookmarkDialog(onDismiss = { adding = false }) { name, url -> model.addBookmark(name, url); adding = false }
}

@Composable
fun BookmarkDialog(initialUrl: String = "", onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(initialUrl) }
    val valid = url.startsWith("https://") || url.startsWith("http://")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("栞を追加") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(name, { name = it }, "名前（空ならドメイン名）")
                Field(url, { url = it.trim() }, "https://")
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, url) }, enabled = valid) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる") } },
    )
}

// ---- Clip ----

@Composable
private fun ClipDrawer(model: HomeModel) {
    val p = LocalPalette.current
    val actions = LocalActions.current
    val ctx = actions.activity
    var expanded by remember { mutableStateOf<String?>(null) }
    var toBookmark by remember { mutableStateOf<ClipItem?>(null) }
    DrawerList {
        item {
            DashedBox("ほかのアプリの共有メニューで「Clip に保存」を選ぶと、テキスト・URL・ファイルがここに一時保存されます（DeskHatch の Clip と同じ考え方）。", Modifier.padding(bottom = 10.dp))
        }
        itemsIndexed(model.clips, key = { _, it -> it.id }) { zi, c ->
            Column {
                RowButton(zebra = zi, onClick = { expanded = if (expanded == c.id) null else c.id }) {
                    Badge(
                        when {
                            c.isFile -> c.fileName!!.substringAfterLast('.', "FILE").uppercase(Locale.ROOT).take(4)
                            c.isUrl -> "URL"
                            else -> "TXT"
                        },
                    )
                    TwoLines(c.text ?: c.fileName!!.substringAfter('_'), shortTime(c.time), Modifier.weight(1f))
                }
                if (expanded == c.id) {
                    FlowRow2 {
                        when {
                            c.isFile -> {
                                val f = File(HomeModel.clipDir(ctx), c.fileName!!)
                                val uri = Files.localUri(ctx, f)
                                PillButton("開く", { openFile(model, actions, ViewItem(uri, c.fileName ?: "", c.mime)) })
                                PillButton("共有", { actions.start(Files.shareIntent(uri, c.mime, f.name)) })
                                PillButton("書き出す", { actions.export(uri, c.fileName.substringAfter('_'), c.mime) })
                            }
                            c.isUrl -> {
                                PillButton("開く", { actions.start(Intent(Intent.ACTION_VIEW, Uri.parse(c.text))) })
                                PillButton("栞へ", { toBookmark = c })
                                PillButton("コピー", { copy(ctx, c.text!!); actions.toast("コピーしました") })
                            }
                            else -> {
                                PillButton("コピー", { copy(ctx, c.text!!); actions.toast("コピーしました") })
                                PillButton("共有", {
                                    actions.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, c.text), "共有"))
                                })
                            }
                        }
                        PillButton("削除", { model.removeClip(c) })
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (model.clips.isEmpty()) item { Note("まだありません") }
    }
    toBookmark?.let { c ->
        BookmarkDialog(initialUrl = c.text ?: "", onDismiss = { toBookmark = null }) { name, url ->
            model.addBookmark(name, url); toBookmark = null; actions.toast("栞に追加しました")
        }
    }
}

private fun copy(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Clip", text))
}

/** 枠付きの小さな面（ウィジェットの台など）。 */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(0.dp)).border(1.dp, p.line, RoundedCornerShape(0.dp))) { content() }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.line))
}

@Composable
fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(RoundedCornerShape(0.dp)).background(color))
}

@Composable
fun VBar(color: Color) {
    Box(Modifier.width(3.dp).fillMaxHeight().background(color))
}
