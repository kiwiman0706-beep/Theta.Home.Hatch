package app.thetahatch.home

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.thetahatch.home.edge.EdgeService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** エッジを一時的に隠す（許可の画面が「オーバーレイを閉じて」と止まるとき）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EdgePauseTest {
    @Test
    fun pauseAndResume() {
        val ctx = ApplicationProvider.getApplicationContext<HomeApp>()
        val c = Robolectric.buildService(EdgeService::class.java).create()
        EdgeService.pausedUntil = 0L
        c.get().onStartCommand(Intent(ctx, EdgeService::class.java).setAction(EdgeService.ACTION_PAUSE), 0, 1)
        assertTrue(EdgeService.isPaused())
        val left = EdgeService.pausedUntil - System.currentTimeMillis()
        assertTrue(left in (EdgeService.PAUSE_MS - 5_000)..EdgeService.PAUSE_MS)
        // 通知は「すぐ戻す」に変わる
        val note = shadowOf(c.get()).lastForegroundNotification
        assertEquals("すぐ戻す", note.actions.first().title.toString())
        c.get().onStartCommand(Intent(ctx, EdgeService::class.java).setAction(EdgeService.ACTION_RESUME), 0, 2)
        assertFalse(EdgeService.isPaused())
        assertEquals("10 分隠す", shadowOf(c.get()).lastForegroundNotification.actions.first().title.toString())
        c.destroy()
    }
}
