@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.treeringdemo

import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class TreeRingDemosTest {
    private val demo = TreeRingDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("treering.jump", demo.id)
        assertTrue(demo.tall)
    }

    @Test
    fun theScriptOpensScrubsJumpsReopensAndClosesWithBack() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(calendar)",
                "tapControl(scrub)",
                "tapControl(ring)",
                "tapControl(reopen)",
                "tapControl(back)",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theStepsTakeTurns() {
        val steps = demo.script.steps.sortedBy { it.at }
        for ((a, b) in steps.zipWithNext()) {
            assertTrue(a.at + a.lasts <= b.at, "${a.at} + ${a.lasts} runs into ${b.at}")
        }
    }

    // The back step taps ‹ once the slice is open and seen; the un-grow takes the prototype's 1.6 s
    // times 1.3, so the chat is back before the clip ends and the gesture is handed back.
    @Test
    fun itEndsBackInTheChat() {
        val d = TreeRingDemos
        val back = demo.script.steps.maxBy { it.at }
        val tapped =
            demo.script.holdStart +
                back.at +
                (d.SeeSliceMs + d.ShowMs + d.ToButtonMs + d.PressMs).milliseconds
        val chat = tapped + (TreeRingState.UngrowPerUnit * 1000).toLong().milliseconds
        assertTrue(
            chat <= demo.script.nominalDuration,
            "$chat after ${demo.script.nominalDuration}",
        )
        assertTrue(back.at + back.lasts <= demo.script.nominalDuration)
    }
}
