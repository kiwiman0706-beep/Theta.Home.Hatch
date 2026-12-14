package app.thetahatch.home.netwatch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 通信みまもり：通信が止まった理由（回線詰まり・VPN の名前解決・LINE だけ など）を記録して知らせる。
 * 後で丸ごと外せるよう、この netwatch パッケージだけで完結させ、設定もほかと分けて持つ（外し方は docs/NETWATCH.md）。
 */
object NetWatch {
    /** アプリの一覧に出すアイコン（activity-alias）。初めは隠れている。 */
    const val ICON = "app.thetahatch.home.NetWatch"

    /** いちばん新しい計測。画面に出す。 */
    val latest = MutableStateFlow<Sample?>(null)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("netwatch", Context.MODE_PRIVATE)

    fun isOn(ctx: Context) = prefs(ctx).getBoolean("on", false)

    /** 記録を始める・止める。始めたときは、アプリの一覧にアイコンも出す。 */
    fun set(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("on", on).apply()
        if (on) { showIcon(ctx, true); sync(ctx) } else stop(ctx)
    }

    /** オンなら動かす（ホームの起動・端末の再起動・更新のあと）。 */
    fun sync(ctx: Context) {
        if (isOn(ctx)) runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, NetWatchService::class.java)) }
    }

    private fun stop(ctx: Context) {
        ctx.stopService(Intent(ctx, NetWatchService::class.java))
        latest.value = null
    }

    /** この機能を使う前の状態に戻す：止めて、記録・設定・アイコンを消す。 */
    fun remove(ctx: Context) {
        stop(ctx)
        prefs(ctx).edit().clear().apply()
        NetLog.clear(ctx)
        showIcon(ctx, false)
    }

    private fun showIcon(ctx: Context, show: Boolean) {
        ctx.packageManager.setComponentEnabledSetting(
            ComponentName(ctx.packageName, ICON),
            if (show) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )
    }
}
