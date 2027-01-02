package app.thetahatch.home

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.foundation.background
import androidx.compose.ui.test.performScrollTo
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.thetahatch.home.data.Alert
import app.thetahatch.home.data.AlertState
import app.thetahatch.home.data.Apps
import app.thetahatch.home.data.BoardItem
import app.thetahatch.home.data.Calendar
import app.thetahatch.home.data.Event
import app.thetahatch.home.data.Files
import app.thetahatch.home.data.HomeSection
import app.thetahatch.home.data.PinnedFile
import app.thetahatch.home.data.PinnedShortcut
import app.thetahatch.home.data.RecentFile
import app.thetahatch.home.data.SavedQuery
import app.thetahatch.home.data.Store
import app.thetahatch.home.data.TabKind
import app.thetahatch.home.data.ViewItem
import app.thetahatch.home.data.WeatherPlace
import app.thetahatch.home.edge.EdgeActivity
import app.thetahatch.home.edge.EdgeLauncher
import app.thetahatch.home.notify.HatchNotificationListener
import app.thetahatch.home.notify.MediaWatch
import app.thetahatch.home.notify.Notice
import app.thetahatch.home.notify.NoticeRule
import app.thetahatch.home.notify.NowPlaying
import app.thetahatch.home.rescue.Rescue
import app.thetahatch.home.ui.DayView
import app.thetahatch.home.ui.HomeTheme
import app.thetahatch.home.ui.LocalPalette
import app.thetahatch.home.ui.MonthView
import app.thetahatch.home.ui.QueryDialog

/**
 * 実際の画面を JVM 上で描いて PNG に残す（build/screenshots/）。権限やデータは無く、アプリは架空のものを数個入れた状態。
 * 実機の代わりにはならないが、レイアウト崩れの確認に使う。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun launch(theme: String = "dark", iconMode: String = "mono", setup: (HomeApp) -> Unit = {}) {
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        // 前のテストの設定（テーマ・カテゴリー）を持ち越さない
        app.store.prefs.edit().clear().commit()
        // 初めの案内はそれだけの試験で見る
        app.store.welcomed = true
        Rescue.reset(app)
        app.store.themeMode = theme
        app.store.iconMode = iconMode
        app.store.autoUpdate = false
        setup(app)
        val pm = shadowOf(app.packageManager)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        listOf(
            Triple("com.example.chat", "Chat", ApplicationInfo.CATEGORY_SOCIAL),
            Triple("com.example.maps", "Maps", ApplicationInfo.CATEGORY_MAPS),
            Triple("com.example.music", "Music", ApplicationInfo.CATEGORY_AUDIO),
            Triple("com.example.notes", "Notes", ApplicationInfo.CATEGORY_PRODUCTIVITY),
            Triple("com.example.puzzle", "Puzzle", ApplicationInfo.CATEGORY_GAME),
        ).forEach { (pkg, label, category) ->
            val info = ApplicationInfo().apply { packageName = pkg; this.category = category; nonLocalizedLabel = label }
            pm.addResolveInfoForIntent(launcher, ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main"; applicationInfo = info; nonLocalizedLabel = label }
                nonLocalizedLabel = label
            })
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    /** カテゴリーの用意（1 段目）が出ていれば、候補のまま始める。 */
    private fun startSorting() {
        compose.waitForIdle()
        if (compose.onAllNodesWithText("個で仕分けを始める", substring = true).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("個で仕分けを始める", substring = true).performClick()
        }
    }

    @After
    fun close() {
        scenario?.close()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun foldMain() {
        launch()
        shot("fold5-main-filer")
        compose.onNodeWithContentDescription("HATCH（Alt+H）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("fold5-main-hatch")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun foldMainLight() {
        launch("light")
        shot("fold5-main-light")
        compose.onNodeWithContentDescription("APPS（Alt+A）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("fold5-main-light-apps")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun foldCover() {
        launch()
        shot("fold5-cover-filer")
        compose.onNodeWithContentDescription("CAPTURE（Alt+R）").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("fold5-cover-capture")
    }

    /** 最近のファイルに写真を並べ、グリッドとサムネイルを確かめる。 */
    private fun photos(app: HomeApp, view: String) {
        val dir = java.io.File(app.filesDir, "Capture").apply { mkdirs() }
        val colors = listOf(0xFFB0452A, 0xFF2A6FB0, 0xFF3C8C4A, 0xFFC9A227, 0xFF6B3FA0, 0xFF444444)
        val list = colors.mapIndexed { i, c ->
            val f = java.io.File(dir, "photo-${i + 1}.png")
            val bmp = android.graphics.Bitmap.createBitmap(240, 180, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(c.toInt())
            canvas.drawCircle(120f, 90f, 50f, android.graphics.Paint().apply { color = android.graphics.Color.WHITE })
            f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            RecentFile(android.net.Uri.fromFile(f).toString(), f.name, "image/png", "PHOTO", 1_761_200_000_000L - i * 3_600_000L)
        } + RecentFile("content://x/doc.pdf", "report.pdf", "application/pdf", "WORK", 1_761_100_000_000L)
        app.store.saveRecents(list)
        app.store.location = "recent"
        app.store.saveFolderViews(mapOf("recent" to view))
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun filerGrid() {
        launch { photos(it, "grid:1") }
        compose.mainClock.advanceTimeBy(1000)
        shot("filer-grid")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun filerList() {
        launch("light") { photos(it, "list:2") }
        compose.mainClock.advanceTimeBy(1000)
        shot("filer-list-thumbs")
    }

    /** POP（カラフル）：開いた画面・アプリのドロワー、閉じた画面のダッシュボード。 */
    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun popMain() {
        launch("pop")
        shot("pop-main-filer")
        compose.onNodeWithContentDescription("HATCH（Alt+H）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("pop-main-hatch")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun popCover() {
        launch("pop")
        shot("pop-cover-dashboard")
        compose.onNodeWithContentDescription("START すべてのアプリ（Alt+A）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("pop-cover-apps")
    }

    /** 端のタブを全部外しても、下の固定の START から全アプリを開ける。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun startButton() {
        launch()
        compose.waitForIdle()
        scenario!!.onActivity { a ->
            val m = (a.application as HomeApp).model
            m.tabs.toList().forEach { m.removeTab(it.id) }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("START すべてのアプリ（Alt+A）").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("名前で絞り込み").assertExists()
        shot("start-button")
    }

    /** 長押し→ドラッグで並べ替え：アプリ（カテゴリーのタブ）と端のタブ。動かさずに離すとメニュー。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun dragToReorder() {
        launch()
        compose.waitForIdle()
        var model: HomeModel? = null
        scenario!!.onActivity { a ->
            val m = (a.application as HomeApp).model
            val c = m.addCategory("DRAG")
            m.apps.forEach { m.assign(it, c) }
            m.addCategoryTab(c)
            model = m
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("DRAG").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(600)
        fun drag(from: String, to: String) {
            val a = compose.onNodeWithText(from).fetchSemanticsNode().boundsInRoot
            val b = compose.onNodeWithText(to).fetchSemanticsNode().boundsInRoot
            val node = compose.onNodeWithText(from)
            node.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(1000)
            val step = (b.center - a.center) / 10f
            repeat(10) { node.performTouchInput { moveBy(step) }; compose.mainClock.advanceTimeBy(16) }
            node.performTouchInput { up() }
            compose.waitForIdle()
        }
        val m = model!!
        val cat = m.categories.first { it.name == "DRAG" }.id
        val before = m.ordered(cat, m.apps.filter { m.appCategories[it.key] == cat }).map { it.label }
        drag(before[0], before[2])
        val expected = before.toMutableList().also { it.add(2, it.removeAt(0)) }
        org.junit.Assert.assertEquals(expected, m.ordered(cat, m.apps.filter { m.appCategories[it.key] == cat }).map { it.label })
        shot("drag-reorder-apps")

        // 動かさずに離すとメニュー
        compose.onNodeWithText(expected[0]).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(expected[0]).performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithText("カテゴリーを変える").assertExists()
    }

    /** よく連絡する人：長押しして離すとメニューだけが出る（トークや電話は開かない）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun favPersonLongPressShowsMenu() {
        launch()
        compose.waitForIdle()
        // 入っていないトークのアプリ：押すと「アプリが入っていません」と出る（開こうとしたしるし）
        scenario!!.onActivity { a -> (a.application as HomeApp).model.toggleFav(app.thetahatch.home.data.FavPerson("talk:com.example.none|room1", "家族")) }
        compose.waitForIdle()
        val node = compose.onNodeWithContentDescription("家族").performScrollTo()
        // ふつうに押すと開く（この試験が「開いたか」を見分けられることの確かめ）
        node.performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals("アプリが入っていません", org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
        org.robolectric.shadows.ShadowToast.reset()
        node.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        node.performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithText("よく連絡する人から外す").assertExists()
        org.junit.Assert.assertNull("長押しで開こうとした", org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun dragTabs() {
        launch()
        compose.waitForIdle()
        var model: HomeModel? = null
        scenario!!.onActivity { a -> model = (a.application as HomeApp).model }
        val from = compose.onNodeWithContentDescription("WORK（Alt+1）")
        val a = from.fetchSemanticsNode().boundsInRoot
        val b = compose.onNodeWithContentDescription("PHOTO（Alt+3）").fetchSemanticsNode().boundsInRoot
        from.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        val step = (b.center - a.center) / 10f
        repeat(10) { from.performTouchInput { moveBy(step) }; compose.mainClock.advanceTimeBy(16) }
        from.performTouchInput { up() }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(listOf("PRIVATE", "PHOTO", "WORK"), model!!.tabs.take(3).map { it.label })
    }

    /** 狭い画面のダッシュボード：今日の予定・天気（見本の予報）・状態・ファイル・端末。 */
    @Test
    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    fun dashboard() {
        launch { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("dashboard-narrow")
    }

    private fun sampleEvents(): List<Event> {
        val today = Calendar.startOfDay()
        fun at(day: Int, h: Int, m: Int = 0) = Calendar.addDays(today, day) + (h * 60 + m) * 60_000L
        val utc = java.util.TimeZone.getDefault().getOffset(today)
        var id = 1L
        fun ev(title: String, day: Int, h: Int, len: Int, color: Long) = Event(id++, title, at(day, h), at(day, h) + len * 60_000L, false, null, color.toInt())
        fun all(title: String, day: Int, days: Int, color: Long) = Event(id++, title, at(day, 0) + utc, at(day + days, 0) + utc, true, null, color.toInt())
        return listOf(
            all("出張（大阪）", 1, 2, 0xFF3F7FBF), ev("朝会", 0, 9, 30, 0xFFE0662B), ev("設計レビュー", 0, 10, 90, 0xFF4CAF50),
            ev("昼食 with 田中", 0, 12, 60, 0xFF9C27B0), ev("歯医者", 0, 16, 45, 0xFFE0662B), ev("1on1", 0, 10, 30, 0xFF3F7FBF),
            ev("定例", 2, 14, 60, 0xFF4CAF50), ev("ジム", 3, 19, 60, 0xFF9C27B0), ev("請求書の締め", 5, 10, 30, 0xFFE0662B),
            ev("家族で夕食", 6, 18, 120, 0xFF3F7FBF), ev("勉強会", -2, 15, 90, 0xFF4CAF50), ev("美容院", -5, 11, 60, 0xFF9C27B0),
            ev("打ち合わせ A", 8, 9, 60, 0xFFE0662B), ev("打ち合わせ B", 8, 11, 60, 0xFF3F7FBF), ev("打ち合わせ C", 8, 13, 60, 0xFF4CAF50),
            ev("打ち合わせ D", 8, 15, 60, 0xFF9C27B0), ev("飲み会", 8, 19, 120, 0xFFE0662B), all("連休", 12, 3, 0xFF4CAF50),
        )
    }

    private fun calendarShot(name: String, content: @androidx.compose.runtime.Composable (List<Event>, Long) -> Unit) {
        launch()
        val events = sampleEvents()
        val today = Calendar.startOfDay()
        scenario!!.onActivity { a ->
            a.setContent {
                HomeTheme(dark = true) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(LocalPalette.current.panel)) { content(events, today) }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test
    @Config(qualifiers = "w340dp-h900dp-xxhdpi")
    fun calendarMonth() = calendarShot("calendar-month") { ev, today ->
        val first = java.util.Calendar.getInstance().apply { timeInMillis = today; set(java.util.Calendar.DAY_OF_MONTH, 1) }.timeInMillis
        val dow = java.util.Calendar.getInstance().apply { timeInMillis = first }.get(java.util.Calendar.DAY_OF_WEEK) - 1
        val from = Calendar.addDays(first, -dow)
        MonthView(ev, from, Calendar.addDays(from, 42), today, today) {}
    }

    @Test
    @Config(qualifiers = "w340dp-h900dp-xxhdpi")
    fun calendarDay() = calendarShot("calendar-day") { ev, today ->
        DayView(ev, today, today) {}
    }

    /** 端のタブの「＋」でウィジェットの追加の画面が出る。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun addWidgetOpens() {
        launch()
        compose.onNodeWithContentDescription("タブを追加").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("＋ ウィジェット").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ウィジェットのタブを追加", substring = true).assertExists()
    }

    /** アプリのカテゴリーをタブにして開く（グリッド）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun categoryTab() {
        launch()
        compose.waitForIdle()
        scenario!!.onActivity { a ->
            val model = (a.application as HomeApp).model
            val c = model.addCategory("ツール")
            model.apps.forEach { model.assign(it, c) }
            model.addCategoryTab(c)
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("ツール").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("category-tab")
    }

    /** 検索フォルダ（仮想フォルダ）を作る画面。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun queryDialog() {
        launch()
        scenario!!.onActivity { a ->
            val model = (a.application as HomeApp).model
            val q = SavedQuery(
                "q-test", "請求書", "drive", kinds = setOf("pdf", "sheet"), nameContains = "請求", days = 30,
                folderId = "1abc", folderName = "経理",
            )
            a.setContent {
                HomeTheme(dark = true) { QueryDialog(model, q, inline = true) {} }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/query-dialog.png")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun sorter() {
        launch()
        compose.onNodeWithContentDescription("APPS（Alt+A）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("sort-apps-drawer")
        compose.onAllNodesWithText("仕分け", substring = true).onFirst().performClick()
        shot("sort-step1-categories")
        startSorting()
        shot("sort-step2-assign")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun sorterLight() {
        launch("light")
        compose.onNodeWithContentDescription("APPS（Alt+A）").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodesWithText("仕分け", substring = true).onFirst().performClick()
        startSorting()
        shot("sort-step2-assign-light")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun twoToneIcons() {
        launch(iconMode = "local")
        compose.onNodeWithContentDescription("APPS（Alt+A）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("apps-two-tone")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tablet() {
        launch()
        shot("tablet-home")
    }

    @Test
    @Config(qualifiers = "w480dp-h480dp-xhdpi")
    fun titan() {
        launch()
        shot("titan-home")
    }

    /** エッジ：ほかのアプリの上に重ねる画面。タブと中身はホームと同じ（ここではフォルダと画像のタブを開いたところ）。 */
    private fun edgeShot(name: String, side: String, theme: String) {
        launch(theme = theme) { it.store.edgeSide = side }
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val f = java.io.File(app.filesDir, "edge.png")
        val bmp = android.graphics.Bitmap.createBitmap(600, 400, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).apply {
            drawColor(0xFF3C8C4A.toInt())
            drawCircle(300f, 200f, 120f, android.graphics.Paint().apply { color = android.graphics.Color.WHITE })
        }
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        scenario!!.onActivity {
            val m = model()
            val (t, item) = m.addBoardTab(BoardItem.FILE, fill = false)
            m.setTabFile(item.id, android.net.Uri.fromFile(f))
            m.renameTab(t.id, "DESK")
            m.addBoardItem(t.id, BoardItem("e2", "calendar", h = mapOf("narrow" to 300)))
            m.setTabApps(t.id, m.apps.map { it.key }.take(4))
            m.toggle(t.id)
        }
        scenario?.close()
        scenario = null
        val edge = ActivityScenario.launch(EdgeActivity::class.java)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1200)
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
        edge.close()
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun edgeLeft() = edgeShot("edge-left", side = "left", theme = "dark")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun edgeRightPop() = edgeShot("edge-right-pop", side = "right", theme = "pop")

    private fun model(): HomeModel {
        var m: HomeModel? = null
        scenario!!.onActivity { a -> m = (a.application as HomeApp).model }
        return m!!
    }

    /** フォルダのタブはドロワーで開く。上には、そのタブに置いたアプリ。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun folderDrawer() {
        launch()
        compose.waitForIdle()
        scenario!!.onActivity {
            val m = model()
            m.setTabApps("work", m.apps.map { it.key }.take(4))
        }
        compose.onNodeWithContentDescription("WORK（Alt+1）").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("folder-drawer")
    }

    /** カテゴリーのタブで、ショートカットをアプリと別の段に。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun categorySplit() {
        launch { app ->
            app.store.saveShortcuts(listOf(
                PinnedShortcut("s1", "com.example.chat", "x1", "家族のトーク", "split"),
                PinnedShortcut("s2", "com.example.chat", "x2", "仕事のトーク", "split"),
            ))
        }
        compose.waitForIdle()
        scenario!!.onActivity {
            val m = model()
            val c = m.addCategory("COM")
            m.apps.forEach { m.assign(it, c) }
            m.addCategoryTab(c)
            m.reloadShortcuts()
            val store = (it.application as HomeApp).store
            store.saveShortcuts(store.shortcuts().map { sc -> sc.copy(catId = c.id) })
            m.reloadShortcuts()
            m.setTabSplit(m.tabs.last().id, true)
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("COM").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("category-split")
    }

    /** FILE のタブ：決めた画像をタブの中に。 */
    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun fileTab() {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val f = java.io.File(app.filesDir, "map.png")
        val bmp = android.graphics.Bitmap.createBitmap(800, 600, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF2A4A6A.toInt())
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; strokeWidth = 6f }
        for (k in 0..8) canvas.drawLine(0f, k * 75f, 800f, k * 75f, paint)
        for (k in 0..10) canvas.drawLine(k * 80f, 0f, k * 80f, 600f, paint)
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        scenario!!.onActivity {
            val m = model()
            val (t, item) = m.addBoardTab(BoardItem.FILE)
            m.setTabFile(item.id, android.net.Uri.fromFile(f))
            m.renameTab(t.id, "MAP")
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("MAP").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1200)
        shot("file-tab")
    }

    /** ふつうのタブ：画像 2 つを半分ずつ横に、その下にフォルダ。編集にすると高さ・半分・並び・外す。 */
    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun boardTab() {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        fun image(name: String, color: Int): android.net.Uri {
            val f = java.io.File(app.filesDir, name)
            val bmp = android.graphics.Bitmap.createBitmap(600, 400, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            c.drawColor(color)
            c.drawCircle(300f, 200f, 120f, android.graphics.Paint().apply { this.color = android.graphics.Color.WHITE })
            f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            return android.net.Uri.fromFile(f)
        }
        val a = image("a.png", 0xFFB0452A.toInt())
        val b = image("b.png", 0xFF2A6FB0.toInt())
        scenario!!.onActivity {
            val m = model()
            val t = m.addTab(TabKind.BOARD)
            m.renameTab(t.id, "DESK")
            m.addBoardItem(t.id, BoardItem("i1", BoardItem.FILE, a.toString(), half = true, h = mapOf("wide" to 220)))
            m.addBoardItem(t.id, BoardItem("i2", BoardItem.FILE, b.toString(), half = true, h = mapOf("wide" to 220)))
            m.addBoardItem(t.id, BoardItem("i3", BoardItem.FOLDER, h = mapOf("wide" to 260)))
            m.setTabApps(t.id, m.apps.map { it.key }.take(3))
            m.setTabWidth(t.id, 560)
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("DESK", substring = true).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1200)
        shot("board-tab")
        compose.onNodeWithContentDescription("高さ・並び・足す").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("board-tab-edit")
    }

    /** 今までの専用のタブ（予定）は、中身が予定 1 つのふつうのタブ。予定の下に Web ページを足したところ。 */
    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun panelBoard() {
        launch()
        compose.waitForIdle()
        scenario!!.onActivity {
            val m = model()
            val cal = m.tabWith("calendar")!!
            m.updateBoardItem(m.boardItems(cal.id).single().copy(fill = false, h = mapOf("wide" to 520)))
            m.addBoardItem(cal.id, BoardItem("n1", "mail", h = mapOf("wide" to 220)))
        }
        compose.onNodeWithContentDescription("CALENDAR", substring = true).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(800)
        shot("panel-board")
    }

    /** テーマ ALERT（警報画面）・SCI-FI（操作卓）：開いた画面で予定のタブを開いたところと、閉じた画面のダッシュボード。 */
    private fun themeShots(theme: String) {
        launch(theme)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("CALENDAR", substring = true).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(800)
        shot("$theme-main")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun alertMain() = themeShots("alert")

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun scifiMain() = themeShots("scifi")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun alertCover() {
        launch("alert")
        shot("alert-cover")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun scifiCover() {
        launch("scifi")
        shot("scifi-cover")
    }

    /** 天気の欄の警報・注意報（気象庁）。 */
    private fun alertShot(theme: String) {
        launch(theme) { it.store.weatherPlace = WeatherPlace("新宿区", 35.69, 139.70) }
        compose.waitForIdle()
        scenario!!.onActivity {
            model().alerts = AlertState(
                "新宿区",
                listOf(
                    Alert("大雨警報", 2), Alert("洪水警報", 2),
                    Alert("雷注意報", 1), Alert("強風注意報", 1),
                ),
                0L,
            )
        }
        compose.mainClock.advanceTimeBy(600)
        shot("weather-alerts-$theme")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun weatherAlerts() = alertShot("dark")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun weatherAlertsAlert() = alertShot("alert")

    /** 中で開く：画像（左右にめくれる）・CSV。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun viewer() {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val img = java.io.File(app.filesDir, "sunset.png")
        val bmp = android.graphics.Bitmap.createBitmap(800, 600, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).apply {
            drawColor(0xFF2A4A6A.toInt())
            drawCircle(400f, 300f, 160f, android.graphics.Paint().apply { color = 0xFFFF8A3A.toInt() })
        }
        img.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val csv = java.io.File(app.filesDir, "家計簿.csv").apply { writeText("日付,項目,金額\n10/1,食費,1200\n10/2,\"交通, バス\",230\n10/3,本,1800\n") }
        val items = listOf(
            ViewItem(android.net.Uri.fromFile(img), img.name, "image/png"),
            ViewItem(android.net.Uri.fromFile(csv), csv.name, "text/csv"),
        )
        scenario!!.onActivity { model().openViewer(items, 0) }
        // 画像は別のスレッドで読むので、読み終わるまで待つ
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { compose.onAllNodesWithText("読み込み中…").fetchSemanticsNodes().isEmpty() }
        shot("viewer-image")
        scenario!!.onActivity { model().openViewer(items, 1) }
        compose.mainClock.advanceTimeBy(1500)
        shot("viewer-csv")
    }

    /** 中で開く：Word・Excel・PowerPoint のかんたんなプレビュー。 */
    private fun officeShot(file: String, mime: String, name: String) {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val f = java.io.File(app.filesDir, file)
        javaClass.classLoader!!.getResourceAsStream("office/$file")!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        scenario!!.onActivity { model().openViewer(listOf(ViewItem(android.net.Uri.fromFile(f), file, mime)), 0) }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { compose.onAllNodesWithText("読み込み中…").fetchSemanticsNodes().isEmpty() }
        Thread.sleep(500)
        compose.waitForIdle()
        shot(name)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun viewerDocx() = officeShot("sample.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "viewer-docx")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun viewerXlsx() = officeShot("sample.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "viewer-xlsx")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun viewerPptx() = officeShot("sample.pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "viewer-pptx")

    /** カテゴリーのタブにも、アプリの上にウィジェットなどを置ける（ここでは画像と予定）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun categoryBoard() {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val f = java.io.File(app.filesDir, "family.png")
        val bmp = android.graphics.Bitmap.createBitmap(600, 300, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).apply { drawColor(0xFF3C8C4A.toInt()); drawCircle(300f, 150f, 90f, android.graphics.Paint().apply { color = android.graphics.Color.WHITE }) }
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        scenario!!.onActivity {
            val m = model()
            val c = m.addCategory("COM")
            m.apps.forEach { a -> m.assign(a, c) }
            m.addCategoryTab(c)
            val t = m.tabs.last()
            m.addBoardItem(t.id, BoardItem("cb1", BoardItem.FILE, android.net.Uri.fromFile(f).toString(), h = mapOf("narrow" to 160)))
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("COM", substring = true).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1200)
        shot("category-board")
        compose.onNodeWithContentDescription("高さ・並び・足す").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("category-board-edit")
    }

    /** 端の下（START の上）に固定のよく使うアプリ。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun railDock() {
        launch()
        compose.waitForIdle()
        scenario!!.onActivity { val m = model(); m.apps.take(3).forEach { a -> m.toggleDock(a.key) } }
        compose.waitForIdle()
        shot("rail-dock")
        // すべてのアプリの上にも同じものを
        compose.onNodeWithContentDescription("START", substring = true).performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("apps-pinned")
    }

    /** ピン留めの初め：入力・LINE・Google の音声検索・MemoHatch の音声メモ（入っているので出る）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun defaultPins() {
        launch { app ->
            val pm = shadowOf(app.packageManager)
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            listOf("jp.naver.line.android" to "LINE", "com.google.android.googlequicksearchbox" to "Google", "jp.yaegaki.theta.memo" to "Memo Hatch").forEach { (pkg, label) ->
                val info = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label }
                pm.addResolveInfoForIntent(launcher, ResolveInfo().apply {
                    activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main"; applicationInfo = info; nonLocalizedLabel = label }
                    nonLocalizedLabel = label
                })
            }
        }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(listOf("入力", "LINE", "音声検索", "音声メモ"), model().dockItems().map { app.thetahatch.home.ui.dockLabel(it.second) })
        compose.onNodeWithContentDescription("START", substring = true).performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("default-pins")
    }

    /** ピン留めの「入力」：書いて、送り先を選ぶ。MemoHatch が無ければ Clip に残る。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun quickInput() {
        launch()
        compose.waitForIdle()
        scenario!!.onActivity { model().quickOpen = "text" }
        compose.waitForIdle()
        compose.onNodeWithText("ここに書く・マイクで話す").performTextInput("牛乳を買う")
        compose.waitForIdle()
        shot("quick-input")
        compose.onNodeWithText("送り先…").performClick()
        compose.waitForIdle()
        shot("quick-targets")
        compose.onNodeWithText("やめる").performClick()
        compose.onNodeWithText("メモだけ").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertNull(model().quickOpen)
        org.junit.Assert.assertEquals("牛乳を買う", model().clips.firstOrNull()?.text)
    }

    /** 前から決めていたピンにも「入力」が一度だけ足される。外したら戻らない。 */
    @Test
    fun quickPinMigrates() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = Store(ctx)
        // 0.29 までに決めたピン（印なし）
        store.prefs.edit().putString("favApps", "[\"pkg:a\"]").apply()
        org.junit.Assert.assertEquals(listOf("act:quick", "pkg:a"), store.favoriteApps)
        store.favoriteApps = listOf("pkg:a")
        org.junit.Assert.assertEquals(listOf("pkg:a"), store.favoriteApps)
    }

    /** ほかのアプリ（Dimple など）から「文字で入力」：透けた画面で入力だけ開き、送ったら閉じる。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun quickFromShortcut() {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        scenario?.close()
        scenario = null
        val intent = Intent(EdgeActivity.QUICK)
            .setClassName(app, "app.thetahatch.home.edge.EdgeActivity")
            .putExtra(EdgeActivity.EXTRA_MODE, "text")
        val edge = ActivityScenario.launch<EdgeActivity>(intent)
        compose.waitForIdle()
        org.junit.Assert.assertEquals("text", app.model.quickOpen)
        compose.onNodeWithText("ここに書く・マイクで話す").performTextInput("あとで送るアイデア")
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/quick-edge.png")
        compose.onNodeWithText("メモだけ").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertNull(app.model.quickOpen)
        compose.mainClock.advanceTimeBy(500)
        // 閉じている（下のアプリへ戻る）
        var finishing = false
        runCatching { edge.onActivity { finishing = it.isFinishing } }.onFailure { finishing = true }
        org.junit.Assert.assertTrue(finishing)
    }

    /** 呼び名でもアプリが見つかる。 */
    @Test
    fun nicknameSearch() {
        launch()
        compose.waitForIdle()
        val m = model()
        val a = m.apps.first()
        org.junit.Assert.assertFalse(m.appMatches(a, "ふしぎなよびな"))
        m.setNicknames(a, "ふしぎなよびな、べつめい")
        org.junit.Assert.assertTrue(m.appMatches(a, "フシギナ"))
        org.junit.Assert.assertEquals(listOf("ふしぎなよびな", "べつめい"), m.nicknamesOf(a))
        m.setNicknames(a, "")
        org.junit.Assert.assertTrue(m.nicknamesOf(a).isEmpty())
    }

    /** ホームの予定は 3 日分（日ごとの見出し）。見出しを押すと区画をたたむ（予定は次の 1 件だけ）。 */
    @Test
    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    fun dashboardDays() {
        launch { app ->
            shadowOf(app).grantPermissions(android.Manifest.permission.READ_CALENDAR)
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        compose.waitForIdle()
        val m = model()
        org.junit.Assert.assertEquals(3, m.homeDays)
        scenario!!.onActivity { m.setEventsForTest(sampleEvents()) }
        compose.waitForIdle()
        compose.onNodeWithText("明日", substring = true).assertExists()
        shot("dashboard-days")
        compose.onNodeWithText("[ WEATHER ]").performClick()
        compose.onNodeWithText("[ TODAY ]").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertTrue(m.isCollapsed("TODAY") && m.isCollapsed("WEATHER"))
        shot("dashboard-folded")
    }

    /** 条件に合う通知だけを、ダッシュボードの「通知」に出す。条件が無ければ区画も無い。 */
    @Test
    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    fun noticeFilter() {
        launch { app ->
            shadowOf(app).grantPermissions(android.Manifest.permission.READ_CALENDAR)
            val cn = android.content.ComponentName(app, HatchNotificationListener::class.java)
            android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", cn.flattenToString())
        }
        compose.waitForIdle()
        val m = model()
        val now = System.currentTimeMillis()
        HatchNotificationListener.setForTest(listOf(
            Notice("1", "com.google.android.gm", "【至急】見積もりの件", "本日中にお返事ください", now - 60_000, null),
            Notice("2", "jp.naver.line.android", "母", "今夜ごはんいる？", now - 300_000, null),
            Notice("3", "com.example.shop", "セール開催中", "広告", now - 600_000, null),
            Notice("4", "com.example.delivery", "配達予定のお知らせ", "本日 14〜16 時", now - 900_000, null),
        ))
        compose.waitForIdle()
        // 初めは LINE の通知だけ
        org.junit.Assert.assertEquals(listOf("line"), m.noticeRules.map { it.id })
        compose.onNodeWithText("[ NOTICE ]").assertExists()
        compose.onNodeWithText("母").assertExists()
        compose.onNodeWithText("【至急】見積もりの件").assertDoesNotExist()
        // 全部外すと区画も無くなり、外したまま覚えておく
        scenario!!.onActivity { m.removeNoticeRule("line") }
        compose.waitForIdle()
        compose.onNodeWithText("[ TODAY ]").assertExists()
        compose.onNodeWithText("[ NOTICE ]").assertDoesNotExist()
        org.junit.Assert.assertTrue(Store(m.getApplication()).noticeRules.isEmpty())
        scenario!!.onActivity {
            m.saveNoticeRule(NoticeRule("a", "至急", include = listOf("至急"), alert = true))
            m.saveNoticeRule(NoticeRule("b", "家族", apps = listOf("jp.naver.line.android")))
            m.saveNoticeRule(NoticeRule("c", "配達", include = listOf("配達")))
        }
        compose.waitForIdle()
        compose.onNodeWithText("[ NOTICE ]").assertExists()
        compose.onNodeWithText("[ TODAY ]").assertExists()
        compose.onNodeWithText("セール開催中").assertDoesNotExist()
        shot("notice-filter")
        compose.onNodeWithText("FILTER ⚙").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("[ TODAY ]").assertExists()
        compose.onNodeWithText("閉じる").performClick()
        compose.waitForIdle()
        HatchNotificationListener.setForTest(emptyList())
    }


    /** マンガ（CBZ）は中で 1 ページずつ（右開き）。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun viewerComic() {
        launch()
        compose.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val cbz = java.io.File(app.filesDir, "サンプル 1巻.cbz")
        java.util.zip.ZipOutputStream(cbz.outputStream()).use { z ->
            listOf(0xFF2A4A6A, 0xFF6A2A4A, 0xFF4A6A2A).forEachIndexed { i, c ->
                val bmp = android.graphics.Bitmap.createBitmap(600, 900, android.graphics.Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(bmp).apply {
                    drawColor(c.toInt())
                    drawText("PAGE ${i + 1}", 120f, 450f, android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 90f })
                }
                z.putNextEntry(java.util.zip.ZipEntry("p${i + 1}.png"))
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, z)
                z.closeEntry()
            }
        }
        scenario!!.onActivity { model().openViewer(listOf(ViewItem(android.net.Uri.fromFile(cbz), cbz.name, null)), 0) }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { compose.onAllNodesWithText("読み込み中…").fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("ページ 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1 / 3").assertExists()
        compose.onNodeWithText("右開き").assertExists()
        shot("viewer-comic")
    }

    /** ホームの並び：順番・出す画面・列を変える。並びの画面も。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun homeLayout() {
        launch()
        compose.waitForIdle()
        val m = model()
        org.junit.Assert.assertEquals(HomeSection.DEFAULTS.map { it.id }, m.homeSections.map { it.id })
        scenario!!.onActivity {
            m.moveSection("weather", -m.homeSections.indexOfFirst { it.id == "weather" })
            m.updateSection(m.homeSections.first { it.id == "device" }.copy(narrow = false))
        }
        compose.waitForIdle()
        org.junit.Assert.assertEquals("weather", m.homeSections[0].id)
        compose.onNodeWithText("[ DEVICE ]").assertDoesNotExist()
        compose.onNodeWithText("[ WEATHER ]").assertExists()
        // 保存したものを読み直しても同じ
        org.junit.Assert.assertEquals(m.homeSections, Store(m.getApplication()).homeSections)
        scenario!!.onActivity { m.settingsOpen = true }
        compose.waitForIdle()
        // 設定はまとまりの一覧から：「ホームの画面」を開く
        shot("settings-menu")
        compose.onNodeWithText("ホームの画面").performScrollTo().performClick()
        compose.waitForIdle()
        shot("settings-screen")
        compose.onNodeWithText("ホームの並びを変える").performScrollTo().performClick()
        compose.waitForIdle()
        shot("home-layout")
    }

    /** 開いた画面では両側にタブ：並びの順に START の側（右）へ詰め、入りきらない分を左へ。長押しで反対側へ。閉じた画面では片側。 */
    @Test
    @Config(qualifiers = "w904dp-h1100dp-xhdpi")
    fun railsBoth() {
        launch()
        compose.waitForIdle()
        val m = model()
        scenario!!.onActivity {
            val c = m.addCategory("ツール")
            m.apps.forEach { a -> m.assign(a, c) }
            m.addCategoryTab(c)
        }
        compose.waitForIdle()
        val tools = m.tabs.first { it.label == "ツール" }.id
        val work = m.tabs.first { it.kind == TabKind.BOARD }.id
        org.junit.Assert.assertTrue(m.railsBoth())
        // 右に入りきらない後ろの方（ここでは最後に足したツール）は左へ。いちばん上のタブはいつも右上
        org.junit.Assert.assertTrue(m.tabOnLeft(tools))
        org.junit.Assert.assertFalse(m.tabOnLeft(work))
        scenario!!.onActivity {
            // 右に 1 つしか入らないとき：先頭は右のまま、後ろは左へ
            val shown = m.tabs.filter { m.shownHere(it.id) }
            val cap = m.railCapacity
            m.railCapacity = (m.railHeights[shown.first().id] ?: 110) + 5
            org.junit.Assert.assertFalse(m.tabOnLeft(shown.first().id))
            org.junit.Assert.assertTrue(shown.drop(1).all { m.tabOnLeft(it.id) })
            m.railCapacity = cap
        }
        compose.onNodeWithContentDescription("ツール").performClick()
        compose.mainClock.advanceTimeBy(600)
        shot("rails-both")
        scenario!!.onActivity { m.close(); m.flipTabSide(work) }
        org.junit.Assert.assertTrue(m.tabOnLeft(work))
        scenario!!.onActivity { m.changeRailMode("one") }
        org.junit.Assert.assertFalse(m.tabOnLeft(tools))
    }

    /** 初めて入れたとき：設定を引き継ぐか → 引き継がないならアプリを仕分けするか。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun welcome() {
        launch { app -> app.store.welcomed = false }
        compose.waitForIdle()
        val m = model()
        if (!m.welcome) return // この環境で「新しく入れた」と分からないときは見ない
        compose.onNodeWithText("Theta Home Hatch へようこそ").assertExists()
        shot("welcome")
        compose.onNodeWithText("新しく始める").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("アプリを仕分けしますか？").assertExists()
        compose.onNodeWithText("あとで").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertFalse(m.welcome)
        org.junit.Assert.assertTrue(Store(m.getApplication()).welcomed)
    }

    /** 端から出したときはタブだけ（前に開いていたドロワーは閉じる）。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun edgeTabsOnly() {
        launch()
        compose.waitForIdle()
        val m = model()
        scenario!!.onActivity { m.toggle(m.tabs.first().id) }
        org.junit.Assert.assertNotNull(m.open)
        scenario?.close()
        scenario = null
        val edge = ActivityScenario.launch(EdgeActivity::class.java)
        compose.waitForIdle()
        org.junit.Assert.assertNull(m.open)
        edge.close()
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun termMain() = themeShots("term")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun termCover() {
        launch("term") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("term-cover")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun braunMain() = themeShots("braun")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun braunCover() {
        launch("braun") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("braun-cover")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun softMain() = themeShots("soft")

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun duskMain() = themeShots("dusk")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun duskCover() {
        launch("dusk") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("dusk-cover")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun noteMain() = themeShots("note")

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun gazeeMain() = themeShots("gazee")

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun aurumMain() = themeShots("aurum")

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun studioMain() = themeShots("studio")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun studioCover() {
        launch("studio") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("studio-cover")
    }

    /** 付箋：MemoHatch から貼ったメモ（色・題・本文、棚から消えたものは薄く）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun stickies() {
        launch { a ->
            app.thetahatch.home.data.Stickies.save(a.store.prefs, listOf(
                app.thetahatch.home.data.Sticky("1", "買い物", "牛乳・卵・パン\nトイレットペーパー", "#FFE58F"),
                app.thetahatch.home.data.Sticky("2", "", "12/3 10:00 歯医者。保険証を忘れずに", "#B5E3FF", size = "s"),
                app.thetahatch.home.data.Sticky("3", "消したメモ", "…", "", missing = true),
            ))
        }
        compose.waitForIdle()
        shot("stickies")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun aurumCover() {
        launch("aurum") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("aurum-cover")
    }

    private fun timelineSample(): List<app.thetahatch.home.data.TimelineItem> {
        val now = System.currentTimeMillis()
        val m = 60_000L
        val img = android.net.Uri.parse("content://media/external/images/media/1")
        return (0 until 7).map { app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.PHOTO, now - 50 * m - it * 3 * m, "IMG_$it.jpg", img, "image/jpeg") } + listOf(
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.CALL, now - 20 * m, "山田 太郎", sub = "090-1234-5678", dir = app.thetahatch.home.data.CallDir.IN, seconds = 192, recording = android.net.Uri.parse("content://media/a/1")),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.LINE, now - 10 * m, "家族", sub = "母：今日は何時に帰る？"),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.CALL, now - 5 * m, "0312345678", dir = app.thetahatch.home.data.CallDir.MISSED),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.VIDEO, now - 26 * 60 * m, "VID_1.mp4", img, "video/mp4"),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.LINE, now - 27 * 60 * m, "仕事", sub = "佐藤：資料ありがとうございます"),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.SEARCH, now - 15 * m, "保健所 立ち入り 準備"),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.FILE, now - 8 * m, "立ち入り準備チェックリスト", mime = "application/vnd.google-apps.document", sub = "更新 · Google ドキュメント"),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.FILE, now - 70 * m, "見積書_2026.pdf", mime = "application/pdf", sub = "作成 · Download"),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.EVENT, app.thetahatch.home.data.Timeline.startOfDay(now) + 9 * 60 * m, "朝礼", sub = "本館 2F", color = 0xFF4F8EF7.toInt(), end = app.thetahatch.home.data.Timeline.startOfDay(now) + 9 * 60 * m + 30 * m, eventId = 1),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.EVENT, app.thetahatch.home.data.Timeline.startOfDay(now), "保健所立ち入り", color = 0xFFE06A4F.toInt(), end = app.thetahatch.home.data.Timeline.startOfDay(now) + 24 * 60 * m, allDay = true, eventId = 2),
            app.thetahatch.home.data.TimelineItem(app.thetahatch.home.data.TimelineKind.EVENT, app.thetahatch.home.data.Timeline.startOfDay(now) - 24 * 60 * m + 15 * 60 * m, "勤：やえがきクリニック", color = 0xFF7FBF8E.toInt(), end = app.thetahatch.home.data.Timeline.startOfDay(now) - 24 * 60 * m + 18 * 60 * m, eventId = 3),
        )
    }

    /** タイムラインの全画面：時間の軸・大きなカード・通話と録音・LINE。 */
    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun timelineFull() {
        app.thetahatch.home.data.Timeline.fake = timelineSample()
        try {
            launch("aurum")
            compose.waitForIdle()
            val s = androidx.test.core.app.ActivityScenario.launch(app.thetahatch.home.timeline.TimelineActivity::class.java)
            compose.mainClock.advanceTimeBy(800)
            s.onActivity { a -> a.window.decorView.rootView.captureRoboImage("build/screenshots/timeline-full.png") }
            s.close()
        } finally {
            app.thetahatch.home.data.Timeline.fake = null
        }
    }

    /** タイムラインのタブ：種類と期間の札（写真が無いときは案内）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun timelineTab() {
        launch()
        compose.waitForIdle()
        app.thetahatch.home.data.Timeline.fake = timelineSample()
        var id = ""
        scenario!!.onActivity { a -> val m = (a.application as HomeApp).model; id = m.addBoardTab("timeline").first.id; m.toggle(id) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("7 日").assertExists()
        compose.onNodeWithText("写真").assertExists()
        shot("timeline-tab")
        app.thetahatch.home.data.Timeline.fake = null
    }

    /** テーマの絵：作ったボタンの絵柄（ここでは見本の赤い丸）が、線の記号の代わりに出る。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun gazeeGlyphArt() {
        val theme = app.thetahatch.home.data.IconStyle.THEME
        launch("gazee", iconMode = theme) { a ->
            val dot = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(dot).drawCircle(32f, 32f, 26f, android.graphics.Paint().apply { color = android.graphics.Color.RED })
            listOf("MIC", "FILE", "SEARCH").forEach { n ->
                app.thetahatch.home.data.IconStyle.glyphFile(a, app.thetahatch.home.data.IconStyle.fullFamily("gazee"), n)
                    .outputStream().use { dot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        shot("gazee-glyph-art")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun gazeeCover() {
        launch("gazee") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("gazee-cover")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun noteCover() {
        launch("note") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("note-cover")
    }

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun softCover() {
        launch("soft") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("soft-cover")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun windowMain() = themeShots("window")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun windowCover() {
        launch("window") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("window-cover")
    }

    @Test
    @Config(qualifiers = "w904dp-h1104dp-xhdpi")
    fun lcdMain() = themeShots("lcd")

    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun lcdCover() {
        launch("lcd") { app ->
            app.store.weatherPlace = WeatherPlace("東京都 / 東京", 35.68, 139.76)
            app.store.weatherCache = weatherSample(System.currentTimeMillis())
        }
        shot("lcd-cover")
    }

    /** ホームの検索：1 文字打っても箱が作り直されず（キーボードが閉じず）続けて打てる。Google・声のボタン。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun searchKeepsFocus() {
        launch()
        compose.waitForIdle()
        val m = model()
        val box = compose.onNodeWithText("検索")
        box.performClick()
        box.performTextInput("C")
        compose.waitForIdle()
        org.junit.Assert.assertEquals("C", m.query)
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.isFocused()).assertExists()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("ha")
        compose.waitForIdle()
        org.junit.Assert.assertEquals("Cha", m.query)
        compose.onNodeWithText("Chat").assertExists()
        compose.onNodeWithText("Google で「Cha」を検索", substring = true).assertExists()
        compose.onNodeWithContentDescription("Google で検索").assertExists()
        compose.onNodeWithContentDescription("声で探す", substring = true).assertExists()
        shot("search")
    }

    /** 閉じた画面の下のタスクバー：このホームから開いた記録で、最近（印つき）とよく使うもの。タブを出しても見える。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun taskbar() {
        launch { app ->
            app.store.launchRecent = listOf("com.example.music", "com.example.chat")
            app.store.launchCounts = mapOf("com.example.notes" to 9, "com.example.maps" to 4, "com.example.chat" to 3)
            // ピン留めしたものが先、最近使ったものはその後ろ
            app.store.taskbarPins = listOf("pkg:com.example.notes")
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Music（最近）").assertExists()
        compose.onNodeWithContentDescription("Chat（最近）").assertExists()
        compose.onNodeWithContentDescription("Notes").assertExists()
        val m = model()
        scenario!!.onActivity { m.noteLaunch(Apps.launchIntent(m.apps.first { it.packageName == "com.example.puzzle" })) }
        compose.waitForIdle()
        org.junit.Assert.assertEquals("com.example.puzzle", m.usageRecent.first())
        compose.onNodeWithContentDescription("CALENDAR", substring = true).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Puzzle（最近）").assertExists()
        shot("taskbar")
        scenario!!.onActivity { m.changeTaskbarNarrow(false) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Puzzle（最近）").assertDoesNotExist()
    }

    /** ファイルのピン留め：長押し →「ピン留め」でホームの区画とファイラーの「ピン留め」に並ぶ。 */
    @Test
    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    fun pinnedFiles() {
        launch()
        compose.waitForIdle()
        val m = model()
        compose.onNodeWithText("[ PINNED ]").assertDoesNotExist()
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        val f = java.io.File(app.filesDir, "見積書.pdf").apply { writeText("x") }
        scenario!!.onActivity {
            m.togglePinFile(PinnedFile("a", f.name, "local", android.net.Uri.fromFile(f).toString(), "application/pdf", where = "WORK"))
            m.togglePinFile(PinnedFile("drive:1", "週報", "drive", "1", "application/vnd.google-apps.document", "https://docs.google.com/document/d/1", "DRIVE"))
            m.togglePinFile(PinnedFile("nas:/home/a.xlsx", "a.xlsx", "nas", "/home/a.xlsx", null, where = "NAS"))
        }
        compose.waitForIdle()
        compose.onNodeWithText("[ PINNED ]").assertExists()
        compose.onNodeWithText("週報").assertExists()
        shot("pinned-files")
        // 保存して読み直しても同じ・二重に留めない
        org.junit.Assert.assertEquals(m.pinnedFiles, Store(m.getApplication()).pinnedFiles)
        scenario!!.onActivity { m.movePinnedFile("nas:/home/a.xlsx", -2); m.togglePinFile(m.pinnedFiles.first { it.id == "a" }) }
        org.junit.Assert.assertEquals(listOf("nas:/home/a.xlsx", "drive:1"), m.pinnedFiles.map { it.id })
        // ファイラーの「ピン留め」
        scenario!!.onActivity { m.showPinned() }
        compose.waitForIdle()
        org.junit.Assert.assertEquals("pinned", m.location)
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("PINNED").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("a.xlsx").assertExists()
    }

    /** エッジ（ほかのアプリの上に出したタブ）でも、下にタスクバー。 */
    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun edgeTaskbar() {
        launch { app -> app.store.launchRecent = listOf("com.example.music", "com.example.chat") }
        compose.waitForIdle()
        scenario?.close()
        scenario = null
        val edge = ActivityScenario.launch(EdgeActivity::class.java)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/edge-taskbar.png")
        compose.onNodeWithContentDescription("Music（最近）").assertExists()
        edge.close()
    }

    /** ショートカットの中継：エッジがオフなら自分でタブ（エッジ）を開き、何も描かずにすぐ消える。入口の名前から開くものを決める。 */
    @Test
    fun edgeLauncherForwards() {
        val app = ApplicationProvider.getApplicationContext<HomeApp>()
        app.store.edgeOn = false
        listOf(
            Intent(EdgeLauncher.SHOW_TABS).setClassName(app, "app.thetahatch.home.edge.EdgeLauncher") to "app.thetahatch.home.SHOW_TABS",
            Intent(Intent.ACTION_MAIN).setClassName(app, "app.thetahatch.home.QuickInput") to EdgeActivity.QUICK,
        ).forEach { (intent, expected) ->
            val c = org.robolectric.Robolectric.buildActivity(EdgeLauncher::class.java, intent).create()
            val started = shadowOf(c.get()).nextStartedActivity
            org.junit.Assert.assertEquals("app.thetahatch.home.edge.EdgeActivity", started.component?.className)
            org.junit.Assert.assertEquals(expected, started.action)
            org.junit.Assert.assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
            org.junit.Assert.assertTrue(c.get().isFinishing)
        }
    }

    /** Download のタブ：許可が無ければ「すべてのファイルへのアクセス」の案内、あれば中身（フォルダが先、ファイルは新しい順）。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun downloadsTab() {
        val dl = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
        java.io.File(dl, "old.pdf").apply { writeText("a"); setLastModified(1_000_000L) }
        java.io.File(dl, "new.txt").apply { writeText("b"); setLastModified(2_000_000L) }
        java.io.File(dl, "Sub").mkdirs()
        Files.allFilesForTest = false
        launch()
        compose.waitForIdle()
        val m = model()
        lateinit var tabId: String
        lateinit var itemId: String
        scenario!!.onActivity {
            val (t, item) = m.addBoardTab(BoardItem.FOLDER, Files.downloadsUri().toString())
            m.renameTab(t.id, "DOWNLOAD")
            tabId = t.id; itemId = item.id
            m.toggle(t.id)
        }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("すべてのファイルへのアクセスを許可").assertExists()
        shot("downloads-permission")
        Files.allFilesForTest = true
        scenario!!.onActivity { m.close(); m.folders.remove(itemId); m.toggle(tabId) }
        // 読み込みは別のスレッドなので、終わるまで少しずつ待つ
        repeat(100) {
            if (m.folders[itemId]?.entries?.isNotEmpty() == true) return@repeat
            Thread.sleep(50)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(50)
        }
        org.junit.Assert.assertEquals(listOf("Sub", "new.txt", "old.pdf"), m.folders[itemId]!!.entries.map { it.name })
        compose.waitForIdle()
        compose.onNodeWithText("new.txt").assertExists()
        shot("downloads-tab")
        Files.allFilesForTest = null
    }

    /** 再生中の音楽：ホームの区画とタブに、ジャケット・曲名・アーティスト・アルバムと操作。 */
    @Test
    @Config(qualifiers = "w360dp-h1400dp-xxhdpi")
    fun music() {
        launch()
        compose.waitForIdle()
        compose.onNodeWithText("[ MUSIC ]").assertDoesNotExist()
        val art = android.graphics.Bitmap.createBitmap(200, 200, android.graphics.Bitmap.Config.ARGB_8888).apply {
            android.graphics.Canvas(this).apply { drawColor(0xFF7A3B8F.toInt()); drawCircle(100f, 100f, 60f, android.graphics.Paint().apply { color = 0xFFF2C14E.toInt() }) }
        }
        MediaWatch.setForTest(NowPlaying(
            "com.example.music", "Sweet Dreams", "Eurythmics", "Sweet Dreams (Are Made of This)", art, null,
            playing = true, duration = 216_000, position = 64_000, speed = 1f, updatedAt = android.os.SystemClock.elapsedRealtime(),
        ))
        compose.waitForIdle()
        compose.onNodeWithText("[ MUSIC ]").assertExists()
        compose.onNodeWithText("Sweet Dreams").assertExists()
        compose.onNodeWithContentDescription("一時停止").assertExists()
        shot("music")
        // タブにも置ける
        val m = model()
        scenario!!.onActivity { val (t, _) = m.addBoardTab("music"); m.toggle(t.id) }
        compose.mainClock.advanceTimeBy(600)
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("Eurythmics").fetchSemanticsNodes().size >= 2)
        MediaWatch.setForTest(null)
    }

    /** START：開くと絞り込みに合っていてすぐ打てる。アプリの長押し「スタートにピン留め」で上に大きく並ぶ。 */
    @Test
    @Config(qualifiers = "w360dp-h860dp-xxhdpi")
    fun startPins() {
        launch()
        compose.waitForIdle()
        val m = model()
        scenario!!.onActivity {
            m.toggleStartPin(m.apps.first { it.label == "Notes" }.key)
            m.toggleStartPin(m.apps.first { it.label == "Maps" }.key)
        }
        compose.onNodeWithContentDescription("START", substring = true).performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.isFocused()).assertExists()
        compose.onNodeWithText("START").assertExists()
        shot("start-pins")
        // 打つとすぐ絞り込み（START のピン留めは隠れる）
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.isFocused()).performTextInput("Ch")
        compose.waitForIdle()
        compose.onNodeWithText("START").assertDoesNotExist()
        compose.onNodeWithText("Chat").assertExists()
        scenario!!.onActivity { m.moveStartPin(m.startPins.last(), -1) }
        org.junit.Assert.assertEquals(listOf("Maps", "Notes"), m.startItems().map { app.thetahatch.home.ui.dockLabel(it.second) })
    }
}
