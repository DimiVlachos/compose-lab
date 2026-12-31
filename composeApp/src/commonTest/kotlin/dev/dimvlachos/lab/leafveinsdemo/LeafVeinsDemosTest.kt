@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.leafveinsdemo

import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class LeafVeinsDemosTest {
    private val demo = LeafVeinsDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("leafveins.outline", demo.id)
        assertTrue(demo.tall)
    }

    @Test
    fun theScriptPinchesSlidesDragsTheButtonAndGoesBackToTheTop() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "resetFeed()",
                "tapControl(pinch)",
                "tapControl(slide)",
                "tapControl(button)",
                "tapControl(top)",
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
