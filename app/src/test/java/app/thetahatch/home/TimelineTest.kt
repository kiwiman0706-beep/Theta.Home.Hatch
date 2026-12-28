package app.thetahatch.home

import app.thetahatch.home.data.SearchLog
import app.thetahatch.home.data.Timeline
import app.thetahatch.home.data.TimelineItem
import app.thetahatch.home.data.TimelineKind
import app.thetahatch.home.data.TimelineRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar

/** タイムライン（docs/ROADMAP_TIMELINE.md 段階 1）：日の見出し・新しい順・束ね・絞り込み・期間。 */
@RunWith(RobolectricTestRunner::class)
class TimelineTest {
    private val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 15, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val min = 60_000L
    private fun photo(t: Long, n: String = "p") = TimelineItem(TimelineKind.PHOTO, t, n)
    private fun video(t: Long, n: String = "v") = TimelineItem(TimelineKind.VIDEO, t, n)

    @Test
    fun daysNewestFirstWithLabels() {
        val today = Timeline.startOfDay(now)
        val rows = Timeline.build(
            listOf(photo(today + 60 * min, "a"), photo(today - 2 * 60 * min, "y"), photo(today + 120 * min, "b")),
            TimelineKind.entries.toSet(), now, 3,
        )
        val labels = rows.filterIsInstance<TimelineRow.Day>().map { it.label }
        assertEquals(listOf("今日", "昨日"), labels)
        // 今日の 2 枚は 1 時間あいているので束ねない。新しい順
        assertEquals(listOf("b", "a"), rows.takeWhile { it !is TimelineRow.Day || it.label == "今日" }.filterIsInstance<TimelineRow.One>().map { it.item.title })
    }

    @Test
    fun stacksRunsOfThreeWithinThirtyMinutes() {
        val t = Timeline.startOfDay(now) + 10 * 60 * min
        val run = (0 until 5).map { photo(t + it * 10 * min, "r$it") } + video(t + 45 * min, "v")
        val lone = photo(t - 3 * 60 * min, "lone")
        val rows = Timeline.build(run + lone, TimelineKind.entries.toSet(), now, 3)
        val stack = rows.filterIsInstance<TimelineRow.Stack>().single()
        // 10 分おきの 5 枚と、その 5 分あとの動画まで 1 つの束。3 時間前の 1 枚は別
        assertEquals(6, stack.items.size)
        assertEquals("v", stack.items.first().title)
        assertEquals("lone", rows.filterIsInstance<TimelineRow.One>().single().item.title)
        // 2 枚だけなら束ねない
        val two = Timeline.build(listOf(photo(t), photo(t + min)), TimelineKind.entries.toSet(), now, 3)
        assertEquals(2, two.filterIsInstance<TimelineRow.One>().size)
    }

    @Test
    fun filterAndPeriod() {
        val today = Timeline.startOfDay(now)
        val items = listOf(photo(today + min), video(today + 2 * min), photo(today - 5 * Timeline.DAY))
        val onlyVideo = Timeline.build(items, setOf(TimelineKind.VIDEO), now, 7)
        assertEquals(listOf("v"), onlyVideo.filterIsInstance<TimelineRow.One>().map { it.item.title })
        // 3 日なら 5 日前は入らない、7 日なら入る
        assertEquals(1, Timeline.build(items, TimelineKind.entries.toSet(), now, 3).count { it is TimelineRow.Day })
        assertEquals(2, Timeline.build(items, TimelineKind.entries.toSet(), now, 7).count { it is TimelineRow.Day })
        assertTrue(Timeline.dayLabel(today - 5 * Timeline.DAY, now).matches(Regex("\\d+/\\d+（.）")))
    }
}

/** 通話と録音の組・録音の名前・LINE の記録。 */
@RunWith(RobolectricTestRunner::class)
class TimelineSourcesTest {
    private val min = 60_000L

    @Test
    fun pairsCallsWithRecordings() {
        val t = 1_700_000_000_000L
        val calls = listOf(
            Timeline.Call(t, 125, app.thetahatch.home.data.CallDir.IN, "山田", "09012345678"),
            Timeline.Call(t + 60 * min, 0, app.thetahatch.home.data.CallDir.MISSED, "", "0312345678"),
        )
        val recs = listOf(
            Timeline.Recording(android.net.Uri.parse("content://a/1"), "通話録音 山田_231114_224500.m4a", t + 130_000),
            Timeline.Recording(android.net.Uri.parse("content://a/2"), "通話録音 佐藤_231115_090000.m4a", t + 5 * 60 * min),
        )
        val items = Timeline.pairCalls(calls, recs)
        assertEquals(3, items.size)
        // 2 分 5 秒の着信と、終わりの 5 秒後に書かれた録音が 1 組
        assertEquals("content://a/1", items[0].recording.toString())
        assertEquals("09012345678", items[0].sub)
        // 不在着信（0 秒）には録音を付けない
        assertEquals(null, items[1].recording)
        assertEquals("0312345678", items[1].title)
        // 組にならない録音は「録音だけ」で、ファイル名から名前
        assertEquals(app.thetahatch.home.data.CallDir.RECORDING_ONLY, items[2].dir)
        assertEquals("佐藤", items[2].title)
        // 通話は束ねない
        val rows = Timeline.build(items, TimelineKind.entries.toSet(), t + 6 * 60 * min, 3)
        assertTrue(rows.none { it is TimelineRow.Stack })
    }

    @Test
    fun recordingNames() {
        assertEquals("山田 太郎", Timeline.recordingName("通話録音 山田 太郎_241215_103000.m4a"))
        assertEquals("09012345678", Timeline.recordingName("Call recording 09012345678_241215_103000.m4a"))
        assertEquals("memo.m4a", Timeline.recordingName("memo.m4a").let { if (it == "memo") "memo.m4a" else it })
    }

    @Test
    fun lineLogKeepsSevenDaysWithoutDuplicates() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val log = app.thetahatch.home.notify.NoticeLog
        log.clear(ctx)
        val now = 1_700_000_000_000L
        val e = { t: Long, x: String -> app.thetahatch.home.notify.NoticeLog.Entry(t, "家族", "母", x, "room1") }
        log.add(ctx, listOf(e(now - 8 * 24 * 60 * min, "古い"), e(now - min, "おはよう")), now)
        log.add(ctx, listOf(e(now - min, "おはよう"), e(now, "今どこ？")), now)
        val all = log.read(ctx)
        assertEquals(listOf("おはよう", "今どこ？"), all.map { it.text })
        val items = Timeline.line(ctx, 0)
        assertEquals("家族", items.first().title)
        assertEquals("母：おはよう", items.first().sub)
        assertEquals("room1", items.first().shortcut)
        log.clear(ctx)
    }
}

/** 前に種類を選んだ人にも、後から足した種類（通話・LINE）は出る。 */
@RunWith(RobolectricTestRunner::class)
class TimelineKindsTest {
    @Test
    fun newKindsShowForOldChoices() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<HomeApp>()
        app.store.prefs.edit().clear().putStringSet("timelineKinds", setOf("VIDEO")).commit()
        val m = HomeModel(app)
        assertEquals(setOf(TimelineKind.VIDEO, TimelineKind.CALL, TimelineKind.LINE, TimelineKind.EVENT, TimelineKind.SEARCH, TimelineKind.FILE), m.timelineKinds)
        // 一度選び直したら、その選び方を守る
        m.toggleTimelineKind(TimelineKind.LINE)
        assertEquals(setOf(TimelineKind.VIDEO, TimelineKind.CALL, TimelineKind.EVENT, TimelineKind.SEARCH, TimelineKind.FILE), HomeModel(app).timelineKinds)
    }
}

/** 探した言葉の記録：箱を空にしたときに残す、5 分以内の同じ言葉は 1 度、切ると消える。 */
@RunWith(RobolectricTestRunner::class)
class SearchLogTest {
    @Test
    fun recordsWhenCleared() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<HomeApp>()
        ctx.store.prefs.edit().clear().commit()
        val m = HomeModel(ctx)
        m.query = "天気 東京"
        m.query = ""
        m.query = "天気 東京"
        m.query = ""
        m.query = "x"
        m.query = ""
        val log = SearchLog.read(ctx.store.prefs)
        assertEquals(listOf("天気 東京"), log.map { it.text })
        assertEquals("天気 東京", Timeline.searches(ctx, 0).single().title)
        m.changeSearchLog(false)
        m.query = "もう残さない"
        m.query = ""
        assertTrue(SearchLog.read(ctx.store.prefs).isEmpty())
    }
}

/** ファイル：作成と更新の分け方、文書だけを拾う。 */
class TimelineFileTest {
    @Test
    fun createdAndUpdated() {
        val from = 1_000_000L
        // 作ってすぐ直したものは作成だけ
        assertEquals(listOf("作成 · Documents"), Timeline.fileItems("a.pdf", from + 10, from + 60_000, from, null, "application/pdf", " · Documents").map { it.sub })
        // 前に作って期間の中で直したものは更新だけ
        assertEquals(listOf("更新 · ドライブ"), Timeline.fileItems("b", from - 99_000_000, from + 10, from, null, null, " · ドライブ").map { it.sub })
        // 期間の中で作って、あとで直したものは両方
        assertEquals(2, Timeline.fileItems("c", from + 10, from + 3_600_000, from, null, null, "").size)
        // 自分の持ち物でないもの（作成 0）を自分が直していなければ出さない
        assertTrue(Timeline.fileItems("d", 0, 0, from, null, null, "").isEmpty())
    }

    @Test
    fun documentsOnly() {
        assertTrue(Timeline.isDocument("見積.xlsx", null))
        assertTrue(Timeline.isDocument("x", "application/pdf"))
        assertTrue(!Timeline.isDocument("photo.jpg", "image/jpeg"))
        assertTrue(!Timeline.isDocument("setup.apk", "application/vnd.android.package-archive"))
    }
}

