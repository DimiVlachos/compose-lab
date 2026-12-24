@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.pianorolldemo

import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class PianoRollDemosTest {
    private val demo = PianoRollDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("pianoroll.listen", demo.id)
        assertTrue(demo.tall)
    }

    @Test
    fun theScriptResetsListensRewindsPausesAndIsDone() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "resetFeed()",
                "tapControl(listen)",
                "tapControl(rewind)",
                "tapControl(pause)",
                "tapControl(done)",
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
}
