package app.thetahatch.home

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
