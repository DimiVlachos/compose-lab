@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.underdrawingdemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class UnderDrawingDemosTest {
    private val demo = UnderDrawingDemos.all.single()

    @Test
    fun itIsATallCanvasAndGestureDemo() {
        assertEquals("underdrawing.feed", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Canvas, DemoTag.Gesture), demo.tags)
    }

    @Test
    fun theClipScrollsPullsTapsAndEndsLoadedAtTheTop() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(${UnderDrawingDemos.Scroll})",
                "tapControl(${UnderDrawingDemos.Pull})",
                "tapControl(${UnderDrawingDemos.Button})",
                "resetFeed()",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theFingersMovesAreThePrototypesSlowedByAThird() {
        val d = UnderDrawingDemos
        assertEquals(1820L, d.SeeMs)
        assertEquals(1040L, d.ToFeedMs)
        assertEquals(182L, d.GripMs)
        assertEquals(1560L, d.DragMs)
        assertEquals(260L, d.HoldMs)
        assertEquals(910L, d.AsideMs)
    }

    // The steps take turns, each waiting for the feed: the load takes 7.75 s, and a redraw at most
    // 1.15 + .85 + 2.1 + .25 + 1.2 + 2.8 = 8.35 s. All of it lands before the reset.
    @Test
    fun everyStepHasTimeForTheFeedBeforeTheReset() {
        val d = UnderDrawingDemos
        val scrolled =
            7.75 + (d.SeeMs + d.ToFeedMs + d.GripMs + d.DragMs + d.HoldMs + d.AsideMs) / 1000.0
        val pulled = scrolled + (d.ToFeedMs + d.GripMs + d.PullMs + d.HoldMs) / 1000.0
        val tapped = pulled + 8.35 + (d.SeeMs + d.ToFeedMs + d.PressMs) / 1000.0
        val loaded = tapped + 8.35
        assertTrue(loaded < d.ResetAt.inWholeMilliseconds / 1000.0, "$loaded")
    }

    @Test
    fun theClipFitsInFortySeconds() {
        assertTrue(demo.script.nominalDuration <= 40.seconds, "${demo.script.nominalDuration}")
    }
}
