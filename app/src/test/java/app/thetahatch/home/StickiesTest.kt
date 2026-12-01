package app.thetahatch.home

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.thetahatch.home.data.HomeSection
import app.thetahatch.home.data.Stickies
import app.thetahatch.home.data.Sticky
import app.thetahatch.home.hub.HatchShelf
import app.thetahatch.home.memo.StickReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 付箋（MemoHatch の「メモして貼る」→ app.thetahatch.action.STICK）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StickiesTest {
    private fun stick(id: String? = "m1", action: String = "intent:#Intent;component=app.thetahatch.memo/.MainActivity;end", color: String = "#FFCC00") =
        Intent(Stickies.ACTION).setPackage("app.thetahatch.home").putExtra("source", "memo").putExtra("id", id)
            .putExtra("title", "買い物").putExtra("text", "牛乳".repeat(150)).putExtra("color", color)
            .putExtra("image", "content://app.thetahatch.memo.theta/image/a.png").putExtra("action", action)

    @Test
    fun parsesAndChecks() {
        val s = Stickies.fromIntent(stick())!!
        assertEquals("m1", s.id)
        assertEquals(200, s.text.length)
        assertEquals("#FFCC00", s.color)
        assertNull(Stickies.fromIntent(stick(id = null)))
        // 開き方は intent: だけ、色は #RRGGBB だけ
        assertEquals("", Stickies.fromIntent(stick(action = "https://evil.example"))!!.action)
        assertEquals("", Stickies.fromIntent(stick(color = "red"))!!.color)
    }

    @Test
    fun upsertKeepsSizeAndMergeMarksMissing() {
        val a = Sticky("a", "A", "a")
        val b = Sticky("b", "B", "b", size = "l")
        val list = Stickies.upsert(listOf(a, b), Sticky("b", "B2", "b2"))
        assertEquals(listOf("a", "b"), list.map { it.id })
        assertEquals("l", list[1].size)
        assertEquals("B2", list[1].title)
        assertEquals("c", Stickies.upsert(list, Sticky("c", "", "")).first().id)
        val shelf = listOf(HatchShelf.Item("pinned", "ピン留め", "a", "A 新", "", "本文", "", "intent:#Intent;end", "#AABBCC"))
        val merged = Stickies.merge(list, shelf)
        assertEquals("A 新", merged[0].title)
        assertEquals("#AABBCC", merged[0].color)
        assertTrue(merged[1].missing)
        // 棚が読めないときは変えない
        assertEquals(list, Stickies.merge(list, null))
    }

    @Test
    fun receiverSticksOnHome() {
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        app.store.prefs.edit().clear().commit()
        StickReceiver().onReceive(app, stick())
        assertEquals(listOf("m1"), app.model.stickies.map { it.id })
        app.model.resizeSticky("m1", "s")
        StickReceiver().onReceive(app, stick())
        assertEquals("s", app.model.stickies.single().size)
        // 受け口はシリーズの鍵の権限つき
        val r = app.packageManager.queryBroadcastReceivers(Intent(Stickies.ACTION).setPackage(app.packageName), 0).single()
        assertEquals("app.thetahatch.permission.SHARE", r.activityInfo.permission)
        app.model.unstick("m1")
        assertTrue(app.model.stickies.isEmpty())
        assertTrue(HomeSection.DEFAULTS.any { it.id == "stickies" })
    }
}
