@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.secretmirrordemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class SecretMirrorDemosTest {
    private val demo = SecretMirrorDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("secretmirror.reveal", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text), demo.tags)
    }

    @Test
    fun theScriptHidesReadsAndShows() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(hide)", "tapControl(read)", "tapControl(show)"),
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
