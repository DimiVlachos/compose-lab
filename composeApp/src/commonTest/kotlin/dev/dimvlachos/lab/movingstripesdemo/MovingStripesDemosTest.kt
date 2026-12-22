@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.movingstripesdemo

import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class MovingStripesDemosTest {
    private val demo = MovingStripesDemos.all.single()

    @Test
    fun itIsOneTallDemoInTheCatalog() {
        assertEquals("movingstripes.preview", demo.id)
        assertTrue(demo.tall)
        assertEquals(demo, Catalog.find("movingstripes.preview"))
    }

    @Test
    fun theScriptPullsFlicksAndSlidesTheSheetOff() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(pull)", "tapControl(flick)", "tapControl(off)"),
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
