@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.shipinbottledemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class ShipBottleDemosTest {
    private val demo = ShipBottleDemos.all.single()

    @Test
    fun itIsATallGestureCanvasAndPhysicsDemo() {
        assertEquals("shipinbottle.offline", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Physics), demo.tags)
    }

    @Test
    fun theClipGoesEveryWayInAndOutThenEndsAsItBegan() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(save)",
                "tapControl(pull)",
                "tapControl(remove)",
                "tapControl(resave)",
                "tapControl(turn)",
                "resetFeed()",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theArticleIsBackBeforeTheReset() {
        // The save reaches the hold about 4.45 s after the tap, the pull's release settles about
        // 1.5 s later and a removal takes 4.33 s. The turn's finger sets off once the resave's has
        // moved aside, so it taps about 2 s into the save, and the cancel takes about 1.6 s. 0.3 s
        // each for slower phones.
        val d = ShipBottleDemos
        val tap = (d.ShowMs + d.ToPillMs + d.PressMs) / 1000.0
        val saved = d.HoldStartMs / 1000.0 + tap + 4.45 + .3
        val released = saved + (d.SeeHoldMs + d.ShowMs + d.ToTagMs + d.GripMs + d.PullMs) / 1000.0
        val full = released + 1.5 + .3
        val removing = full + (d.SeeSavedMs + d.ShowMs + d.ToPillBackMs + d.PressMs) / 1000.0
        val article = removing + 4.33 + .3
        val resaved = article + d.SeeArticleMs / 1000.0 + tap
        val aside = (d.AsideMs + d.ShowMs) / 1000.0
        val turned = resaved + aside + tap + .3
        val back = turned + 1.6 + .3
        val reset = d.HoldStartMs / 1000.0 + d.ResetAt.inWholeMilliseconds / 1000.0
        assertTrue(back < reset, "$back")
    }

    @Test
    fun theClipFitsInFortySeconds() {
        assertTrue(demo.script.nominalDuration <= 40.seconds, "${demo.script.nominalDuration}")
    }
}
