@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.vanishingglassdemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class VanishingGlassDemosTest {
    private val demo = VanishingGlassDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("vanishingglass.erase", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas), demo.tags)
    }

    @Test
    fun theScriptCirclesPoursAndBringsBack() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(circle)", "tapControl(pour)", "tapControl(bring)"),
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
