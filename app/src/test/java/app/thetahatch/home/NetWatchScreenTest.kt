package app.thetahatch.home

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.thetahatch.home.netwatch.AppTraffic
import app.thetahatch.home.netwatch.Incident
import app.thetahatch.home.netwatch.NetLog
import app.thetahatch.home.netwatch.NetWatch
import app.thetahatch.home.netwatch.NetWatchScreen
import app.thetahatch.home.netwatch.Sample
import app.thetahatch.home.netwatch.Verdict
import app.thetahatch.home.ui.HomeTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h860dp-xxhdpi")
class NetWatchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val jam = Sample(
        at = 1_797_000_000_000, net = "mobile", validated = true, vpn = true, signal = 3, reachMs = 2400, directDnsMs = 1800, systemDnsMs = 1900, lineMs = -1,
        upKb = 40_960, downKb = 10, seconds = 60, screenOn = true, battery = 80, milliVolt = 4100, verdict = Verdict.JAM, apps = listOf(AppTraffic("みてね", 40_960, 0)),
    )

    @Test fun 画面の見本と片づける確認() {
        var removed = false
        compose.setContent {
            HomeTheme("dark") {
                NetWatchScreen(
                    on = true, usage = false, now = jam,
                    incidents = listOf(Incident(jam.at, jam.at + 300_000, Verdict.JAM, jam.apps[0]), Incident(jam.at - 9_000_000, jam.at - 9_000_000, Verdict.VPN_DNS, null)),
                    onToggle = {}, onUsage = {}, onRemove = { removed = true },
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/netwatch.png")
        compose.onNodeWithText("この機能を片づける").performClick()
        assertFalse(removed)
        compose.onNodeWithText("片づける").performClick()
        assertTrue(removed)
    }

    @Test fun 片づけると使う前に戻る() {
        val icon = ComponentName(ctx.packageName, NetWatch.ICON)
        NetWatch.set(ctx, true)
        NetLog.append(ctx, jam)
        assertTrue(NetWatch.isOn(ctx))
        assertEquals(listOf(jam), NetLog.read(ctx))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, ctx.packageManager.getComponentEnabledSetting(icon))
        NetWatch.remove(ctx)
        assertFalse(NetWatch.isOn(ctx))
        assertTrue(NetLog.read(ctx).isEmpty())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, ctx.packageManager.getComponentEnabledSetting(icon))
    }
}
