package dev.dimvlachos.lab.core.presentation.components.underdrawing

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class UnderDrawingStateTest {
    private val events = mutableListOf<UnderDrawingEvent>()

    // A 600 dp feed under an 80 dp header, with 1100 dp of posts: 508 dp of scroll.
    private fun feed(
        reduced: Boolean = false,
        start: Boolean = true,
        s: UnderDrawingState = UnderDrawingState(random = Random(7)),
    ): UnderDrawingState {
        s.reducedMotion = reduced
        s.onEvent = { events += it }
        s.layout(
            height = 600f,
            top = 80f,
            contentHeight = 1100f,
            inkSpans = floatArrayOf(2.07f, 1.55f, 1.55f, 1.55f, 1.55f, 1.55f),
            hatchCounts = intArrayOf(14, 14, 14, 14, 14, 14),
        )
        if (start) s.start()
        return s
    }

    private fun UnderDrawingState.run(seconds: Float) {
        var t = 0f
        while (t < seconds - 1e-4f) {
            step(1f / 60f)
            t += 1f / 60f
        }
    }

    private fun UnderDrawingState.runUntil(limit: Float = 20f, done: () -> Boolean): Boolean {
        var t = 0f
        while (!done() && t < limit) {
            step(1f / 60f)
            t += 1f / 60f
        }
        return done()
    }

    private fun UnderDrawingState.drag(
        y0: Float,
        dy: Float,
        n: Int,
        t0: Long = 0L,
        release: Boolean = true,
    ) {
        down(200f, y0, t0)
        for (k in 1..n) move(200f + k, y0 + dy * k / n, t0 + 16L * k)
        if (release) up(200f + n, y0 + dy, t0 + 16L * n)
    }

    @Test
    fun theClockStartsOnceAndNeverGoesBack() {
        val s = feed(start = false)
        s.run(1f)
        assertEquals(0f, s.clock)
        s.start()
        s.run(1f)
        val l = s.clock
        assertTrue(abs(l - 1f) < .02f, "$l")
        s.start()
        s.layout(
            500f,
            80f,
            1000f,
            floatArrayOf(2f, 1.5f, 1.5f, 1.5f, 1.5f, 1.5f),
            intArrayOf(12, 12, 12, 12, 12, 12),
        )
        assertTrue(s.clock >= l, "${s.clock}")
        s.run(.5f)
        assertTrue(s.clock > l + .45f, "${s.clock}")
    }

    @Test
    fun thePostsArriveOnTheFirstLoadsSchedule() {
        val s = feed()
        assertEquals(listOf(2.0f, 2.55f, 2.95f, 3.4f, 3.85f, 4.3f), s.textArrives.toList())
        assertEquals(listOf(2.6f, 3.5f, 3.7f, 4.55f, 4.7f, 4.95f), s.photoArrives.toList())
        s.run(5f)
        assertEquals(
            List(6) { UnderDrawingEvent.Pencil } +
                listOf(
                    UnderDrawingEvent.Nib,
                    UnderDrawingEvent.Nib,
                    UnderDrawingEvent.Wash,
                    UnderDrawingEvent.Nib,
                    UnderDrawingEvent.Nib,
                    UnderDrawingEvent.Wash,
                    UnderDrawingEvent.Wash,
                    UnderDrawingEvent.Nib,
                    UnderDrawingEvent.Nib,
                    UnderDrawingEvent.Wash,
                    UnderDrawingEvent.Wash,
                    UnderDrawingEvent.Wash,
                ),
            events,
        )
        assertEquals(PostPhase.Flooding, s.phase(3))
        assertTrue(s.runUntil { s.loaded })
        // The last photo lands at 4.95, floods for 2 s and goes crisp over .8.
        assertTrue(s.clock in 7.7f..7.85f, "${s.clock}")
        for (i in 0 until 6) assertEquals(PostPhase.Crisp, s.phase(i))
    }

    @Test
    fun theFeedIsBusyUntilEveryPostHasLanded() {
        val s = feed()
        s.step(1f / 60f)
        assertTrue(s.busy)
        assertEquals(UnderDrawingSaid.Loading, s.said)
        assertTrue(s.runUntil { s.loaded })
        assertFalse(s.busy)
        assertEquals(UnderDrawingSaid.Loaded, s.said)
    }

    @Test
    fun theWaitingShadeStartsOverAfterARefresh() {
        val s = feed()
        s.run(3f)
        assertTrue(s.hatch[3] > 1f, "${s.hatch[3]}")
        s.refresh()
        assertEquals(UnderDrawingSaid.Refreshing, s.said)
        assertTrue(s.runUntil { !s.backing })
        for (h in s.hatch) assertTrue(h < .1f, "$h")
        s.run(1f)
        assertTrue(s.hatch[3] > 1f, "${s.hatch[3]}")
        assertTrue(s.runUntil { s.loaded })
    }

    @Test
    fun aRefreshDuringTheFirstSketchKeepsDrawingIt() {
        val s = feed()
        s.run(.5f)
        s.refresh()
        var prev = s.sketch(3)
        var jump = 0f
        while (s.backing) {
            s.step(1f / 60f)
            val v = s.sketch(3)
            assertTrue(v >= prev, "$v < $prev")
            jump = maxOf(jump, v - prev)
            prev = v
        }
        assertTrue(s.sketch(3) > .3f, "${s.sketch(3)}")
        assertTrue(jump < .05f, "$jump")
        // The new posts are counted from the end of the sketch, so nothing pops.
        assertTrue(s.textArrives[0] >= UnderDrawingState.SketchEnd + .85f, "${s.textArrives[0]}")
        assertTrue(s.runUntil { s.loaded })
    }

    @Test
    fun eachRunRefreshesOnItsOwnSchedule() {
        val schedules =
            List(2) {
                val s = feed(s = UnderDrawingState())
                s.runUntil { s.loaded }
                s.refresh()
                s.runUntil { !s.backing }
                s.textArrives.toList() + s.photoArrives.toList()
            }
        assertNotEquals(schedules[0], schedules[1])
    }

    @Test
    fun aPullWhileRefreshingIsIgnored() {
        val s = feed()
        s.runUntil { s.loaded }
        s.refresh()
        events.clear()
        s.drag(300f, 160f, 5, release = false)
        assertTrue(s.pull < 1f, "${s.pull}")
        assertFalse(s.pulling)
        s.up(205f, 460f, 80L)
        assertFalse(UnderDrawingEvent.Tick in events)
        assertFalse(UnderDrawingEvent.Erase in events)
    }

    @Test
    fun aDragBegunDuringARefreshNeverPullsEvenAfterItEnds() {
        val s = feed()
        s.runUntil { s.loaded }
        s.refresh()
        events.clear()
        s.drag(300f, 60f, 3, release = false)
        assertTrue(s.runUntil { !s.backing })
        for (k in 1..5) s.move(203f, 360f + 40f * k, 48L + 16L * k)
        assertEquals(0f, s.pull)
        assertFalse(s.pulling)
        s.up(203f, 560f, 128L)
        assertFalse(s.backing)
        assertFalse(UnderDrawingEvent.Tick in events)
        assertFalse(UnderDrawingEvent.Erase in events)
    }

    @Test
    fun aFullPullRefreshesAndAShortOneSpringsBack() {
        val s = feed()
        s.runUntil { s.loaded }
        events.clear()
        s.drag(300f, 40f, 2)
        assertTrue(s.pull > 0f)
        assertFalse(s.backing)
        s.run(2f)
        assertEquals(0f, s.pull)
        assertFalse(s.backing)
        s.drag(300f, 160f, 5, t0 = 5_000L, release = false)
        assertTrue(s.pulling)
        assertTrue(s.pull >= UnderDrawingState.PullThreshold, "${s.pull}")
        assertEquals(listOf(UnderDrawingEvent.Tick), events)
        s.up(205f, 460f, 5_080L)
        assertTrue(s.backing)
        assertEquals(UnderDrawingEvent.Erase, events.last())
    }

    @Test
    fun aGrabTakesOverASpringingPullWhereItIs() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(300f, 50f, 2)
        s.run(.05f)
        val springing = s.pull
        assertTrue(springing in 10f..UnderDrawingState.PullThreshold, "$springing")
        s.down(200f, 400f, 1_000L)
        s.move(200f, 408f, 1_016L)
        assertTrue(abs(s.pull - springing) < 3f, "${s.pull} vs $springing")
        assertTrue(s.pull > springing, "${s.pull} vs $springing")
    }

    @Test
    fun aGrabTakesOverTheBottomStretchWhereItIs() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(560f, -800f, 20)
        s.run(.05f)
        val over = s.scroll - s.maxScroll
        assertTrue(over > 5f, "$over")
        s.down(200f, 400f, 1_000L)
        s.move(200f, 392f, 1_016L)
        val now = s.scroll - s.maxScroll
        assertTrue(abs(now - over) < 2f, "$now vs $over")
        assertTrue(now > over, "$now vs $over")
    }

    @Test
    fun aLostPointerNeverRefreshes() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(300f, 200f, 5, release = false)
        assertTrue(s.pull >= UnderDrawingState.PullThreshold)
        s.cancel()
        assertFalse(s.backing)
        s.run(2f)
        assertEquals(0f, s.pull)
    }

    @Test
    fun theFeedScrollsWithTheFingerAndCarriesOn() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(480f, -40f, 4, release = false)
        val held = s.scroll
        s.move(205f, 420f, 80L)
        assertEquals(held + 20f, s.scroll, .01f)
        assertEquals(0f, s.pull)
        s.up(205f, 420f, 80L)
        val released = s.scroll
        assertTrue(s.velocity > 0f, "${s.velocity}")
        assertTrue(s.runUntil { s.velocity == 0f })
        assertTrue(s.scroll > released + 20f, "${s.scroll}")
        assertTrue(s.scroll <= s.maxScroll, "${s.scroll}")
    }

    @Test
    fun aFingerThatStopsBeforeLiftingDoesNotFling() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(480f, -60f, 3, release = false)
        s.up(203f, 420f, 48L + 300L)
        assertEquals(0f, s.velocity)
    }

    @Test
    fun pastTheEndItStretchesAndEasesBack() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(560f, -800f, 20, release = false)
        assertTrue(s.scroll > s.maxScroll, "${s.scroll}")
        assertTrue(s.scroll < s.maxScroll + 80f, "${s.scroll}")
        s.up(220f, -240f, 20 * 16L)
        assertTrue(s.runUntil(3f) { s.scroll == s.maxScroll })
    }

    @Test
    fun aDragDownMidListScrollsThenTurnsIntoAPull() {
        val s = feed()
        s.runUntil { s.loaded }
        assertTrue(s.scrollBy(120f))
        events.clear()
        s.down(200f, 200f, 0L)
        s.move(200f, 240f, 16L)
        s.move(200f, 280f, 32L)
        assertTrue(s.scroll in 40f..50f, "${s.scroll}")
        assertEquals(0f, s.pull)
        for (k in 3..7) s.move(200f, 200f + 40f * k, 16L * k)
        assertEquals(0f, s.scroll)
        assertTrue(s.pulling)
        assertTrue(s.pull >= UnderDrawingState.PullThreshold, "${s.pull}")
        assertEquals(listOf(UnderDrawingEvent.Tick), events)
        s.up(200f, 480f, 7 * 16L)
        assertTrue(s.backing)
    }

    @Test
    fun aTouchStopsAFling() {
        val s = feed()
        s.runUntil { s.loaded }
        s.drag(480f, -60f, 3)
        s.run(.1f)
        assertTrue(s.velocity > 0f)
        s.down(200f, 300f, 1_000L)
        assertEquals(0f, s.velocity)
        val at = s.scroll
        s.run(.5f)
        assertEquals(at, s.scroll)
    }

    @Test
    fun aScreenReaderScrollsItWithinItsBounds() {
        val s = feed()
        assertTrue(s.scrollBy(100f))
        assertEquals(100f, s.scroll)
        assertTrue(s.scrollBy(10_000f))
        assertEquals(s.maxScroll, s.scroll)
        assertFalse(s.scrollBy(10f))
    }

    @Test
    fun onceLoadedAndStillItAsksForNoFrames() {
        val s = feed()
        assertTrue(s.awake)
        assertTrue(s.runUntil { s.loaded })
        s.step(1f / 60f)
        assertFalse(s.awake)
        s.down(200f, 300f, 0L)
        assertTrue(s.awake)
    }

    @Test
    fun withReducedMotionThePostsLandAtOnce() {
        val s = feed(reduced = true)
        s.step(1f / 60f)
        for (i in 0 until 6) assertEquals(1f, s.crisp(i))
        assertTrue(s.loaded)
        assertEquals(UnderDrawingSaid.Loaded, s.said)
        s.refresh()
        assertTrue(s.runUntil(.2f) { s.loaded })
        for (i in 0 until 6) assertEquals(1f, s.crisp(i))
    }
}
