package app.thetahatch.home.netwatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import app.thetahatch.home.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 記録を続けるための常駐。端末が眠っている間は測らない（起こさないので、電池をほとんど使わない）。 */
class NetWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private var started = false
    /** 知らせたかどうか。続く同じ異常では 1 回だけにする。 */
    private var alerted: Verdict? = null
    private var badRun = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) NetWatch.set(this, false)
        if (!NetWatch.isOn(this) || !runCatching { goForeground() }.isSuccess) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            scope.launch { loop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        nm.cancel(ALERT_ID)
        super.onDestroy()
    }

    private suspend fun loop() {
        val probe = NetProbe(this)
        val power = getSystemService(PowerManager::class.java)
        try {
            while (scope.isActive) {
                // Doze の間は通信が止められるのが普通なので、測ると間違いになる
                if (power.isDeviceIdleMode) { delay(60_000); continue }
                val s = runCatching { probe.measure() }.getOrNull()
                if (!scope.isActive) break
                if (s != null) {
                    runCatching { NetLog.append(this, s) }
                    NetWatch.latest.value = s
                    runCatching { announce(s) }
                }
                delay(if (s != null && s.verdict != Verdict.OK) 15_000 else if (s?.screenOn == true) 30_000 else 60_000)
            }
        } finally {
            probe.close()
        }
    }

    // ---- 通知 ----

    private fun goForeground() {
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "通信みまもり（常駐）", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALERT, "通信みまもり（止まったとき）", NotificationManager.IMPORTANCE_DEFAULT))
        val note = ongoing(NetWatch.latest.value)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTE_ID, note)
    }

    private fun open() = PendingIntent.getActivity(this, 0, Intent(this, NetWatchActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun ongoing(s: Sample?): Notification {
        val stop = PendingIntent.getService(this, 1, Intent(this, NetWatchService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_netwatch_note)
            .setContentTitle("通信みまもり：${s?.verdict?.label ?: "記録中"}")
            .setContentIntent(open())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "止める", stop).build())
            .build()
    }

    private fun announce(s: Sample) {
        nm.notify(NOTE_ID, ongoing(s))
        if (s.verdict == Verdict.OK || s.verdict == Verdict.NO_NETWORK) {
            badRun = 0
            alerted = null
            nm.cancel(ALERT_ID)
            return
        }
        // 1 回だけの乱れでは知らせない
        if (++badRun < 2 || alerted == s.verdict) return
        alerted = s.verdict
        val text = describe(s)
        nm.notify(
            ALERT_ID,
            Notification.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_netwatch_note)
                .setContentTitle("通信：${s.verdict.label}")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open())
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        private const val CHANNEL = "netwatch"
        private const val CHANNEL_ALERT = "netwatch_alert"
        private const val NOTE_ID = 43
        private const val ALERT_ID = 44
        private const val ACTION_STOP = "app.thetahatch.home.netwatch.STOP"

        /** 通知と画面に出す説明：詰まっているときは、送っているアプリの名前から。 */
        fun describe(s: Sample): String {
            val app = s.apps.firstOrNull()?.takeIf { s.verdict == Verdict.JAM && it.upKb >= 1024 }
            return (if (app != null) "「${app.name}」が ${amount(app.upKb)} 送信中です。" else "") + s.verdict.advice
        }

        fun amount(kb: Long): String = if (kb >= 1024) "%.0fMB".format(kb / 1024.0) else "${kb}KB"
    }
}

/** 端末の再起動・ホームの更新のあと、オンなら記録を続ける。 */
class NetWatchBoot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) NetWatch.sync(context)
    }
}
