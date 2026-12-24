@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.snowfootprintsdemo

import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class SnowFootprintsDemosTest {
    private val demo = SnowFootprintsDemos.all.single()

    @Test
    fun itIsOneTallDemoInTheCatalog() {
        assertEquals("snowfootprints.share", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas), demo.tags)
        assertSame(demo, Catalog.find("snowfootprints.share"))
    }

    @Test
    fun theScriptWatchesBenThenBrushesStopsAndSharesAgain() = runTest {
        val controller = FakeController { testScheduler.currentTime }

        demo.script.play(controller)

        assertEquals(1300L, controller.calls.first().first)
        assertEquals(
            listOf("walk", "sweep", "brush", "stop", "share").map { "tapControl($it)" },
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
