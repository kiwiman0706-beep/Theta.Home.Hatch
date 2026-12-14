package app.thetahatch.home.netwatch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thetahatch.home.data.AppUsage
import app.thetahatch.home.data.Store
import app.thetahatch.home.ui.Gap
import app.thetahatch.home.ui.HomeTheme
import app.thetahatch.home.ui.LocalPalette
import app.thetahatch.home.ui.Note
import app.thetahatch.home.ui.PillButton
import app.thetahatch.home.ui.Readout
import app.thetahatch.home.ui.RowButton
import app.thetahatch.home.ui.SectionTitle
import app.thetahatch.home.ui.TwoLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 通信みまもりの画面：オン・オフ、今の状態、止まった記録。 */
class NetWatchActivity : ComponentActivity() {
    private var on by mutableStateOf(false)
    private var usage by mutableStateOf(true)
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val theme = Store(this).themeMode
        setContent {
            HomeTheme(theme) {
                val now by NetWatch.latest.collectAsState()
                var incidents by remember { mutableStateOf<List<Incident>>(emptyList()) }
                LaunchedEffect(now, on) { incidents = withContext(Dispatchers.IO) { runCatching { NetLog.incidents(NetLog.read(this@NetWatchActivity)) }.getOrDefault(emptyList()) } }
                NetWatchScreen(
                    on = on, usage = usage, now = now, incidents = incidents,
                    onToggle = ::toggle,
                    onUsage = { runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } },
                    onRemove = { NetWatch.remove(this); finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        on = NetWatch.isOn(this)
        usage = AppUsage.hasAccess(this)
        NetWatch.sync(this)
    }

    private fun toggle(v: Boolean) {
        on = v
        NetWatch.set(this, v)
        if (v && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NetWatchScreen(
    on: Boolean, usage: Boolean, now: Sample?, incidents: List<Incident>,
    onToggle: (Boolean) -> Unit, onUsage: () -> Unit, onRemove: () -> Unit,
) {
    val p = LocalPalette.current
    var removing by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().background(p.bg).safeDrawingPadding(), contentPadding = PaddingValues(12.dp)) {
        item {
            Text("通信みまもり", color = p.fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp))
            RowButton(onClick = { onToggle(!on) }) {
                Text("記録する（再起動しても続けます）", color = p.fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = onToggle)
            }
            if (!usage) {
                Note("「使用状況へのアクセス」を許可すると、どのアプリが回線を使っているかもわかります。")
                Row(Modifier.padding(horizontal = 10.dp)) { PillButton("使用状況へのアクセスを許可", onUsage, primary = true) }
            }
            Gap(18.dp)
            SectionTitle("NOW / 今の状態", Modifier.padding(horizontal = 10.dp))
            if (now == null) Note(if (on) "測っています…" else "止まっています。")
            else Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(now.verdict.label, color = if (now.verdict == Verdict.OK) p.fg else p.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Readout("NET", netName(now))
                    Readout("応答", ms(now.reachMs), accent = now.reachMs < 0)
                    Readout("名前解決", ms(now.systemDnsMs), accent = now.systemDnsMs < 0)
                    Readout("LINE", ms(now.lineMs), accent = now.lineMs < 0)
                    Readout("送信", "${now.upRate}KB/秒", accent = now.upRate >= NetLog.BUSY_KB_PER_SEC)
                }
            }
            if (now != null && now.verdict != Verdict.OK) Note(NetWatchService.describe(now))
            Gap(18.dp)
            SectionTitle("LOG / 止まった記録", Modifier.padding(horizontal = 10.dp))
            if (incidents.isEmpty()) Note("まだありません。")
        }
        itemsIndexed(incidents.take(100)) { i, it ->
            RowButton(zebra = i, onClick = {}) { TwoLines("${time(it.from)}　${it.verdict.label}", detail(it), Modifier.weight(1f)) }
        }
        item {
            Gap(24.dp)
            Note("画面を使っている間は 30 秒、ふだんは 1 分ごとに、Google の DNS と LINE のサーバーへ短く接続して確かめます。記録するのは通信の状態と量・アプリの名前・電池だけで、この端末の中にだけ残します。端末が眠っている間は測りません。")
            Row(Modifier.padding(horizontal = 10.dp)) { PillButton("この機能を片づける", { removing = true }) }
        }
    }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text("この機能を片づける") },
        text = { Text("記録を止めて、これまでの記録・設定・アイコンを消します。記録は元に戻せません。また使うときは、ホームの設定の「つながり」から始められます。") },
        confirmButton = { TextButton(onClick = { removing = false; onRemove() }) { Text("片づける") } },
        dismissButton = { TextButton(onClick = { removing = false }) { Text("やめる") } },
    )
}

private fun ms(v: Long) = if (v < 0) "届かない" else "${v}ms"

private fun netName(s: Sample) = when (s.net) { "wifi" -> "Wi-Fi"; "mobile" -> "モバイル"; "none" -> "未接続"; else -> "その他" } + if (s.vpn) "＋VPN" else ""

private fun time(at: Long) = SimpleDateFormat("M/d HH:mm", Locale.JAPAN).format(Date(at))

private fun detail(i: Incident): String {
    val minutes = (i.to - i.from) / 60_000
    val app = i.app?.takeIf { it.upKb >= 1024 }?.let { "・「${it.name}」が ${NetWatchService.amount(it.upKb)} 送信" }.orEmpty()
    return (if (minutes < 1) "1 分未満" else "約 $minutes 分") + app
}

/** ホームの設定の「つながり」に出す入口。 */
@Composable
fun NetWatchSettings() {
    val ctx: Context = LocalContext.current
    SectionTitle("NETWATCH / 通信みまもり", Modifier.padding(horizontal = 10.dp))
    Note("LINE などが止まったときに、原因（大きな送信での回線詰まり・VPN の名前解決・圏外など）を記録して知らせます。初めはオフです。")
    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
        PillButton("通信みまもりを開く", { ctx.startActivity(Intent(ctx, NetWatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
    }
    Gap(18.dp)
}
