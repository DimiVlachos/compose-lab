@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.pinholeroomdemo

import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class PinholeRoomDemosTest {
    private val demo = PinholeRoomDemos.all.single()

    @Test
    fun itIsOneTallDemoTheCatalogFinds() {
        assertEquals("pinholeroom.camera", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Camera, DemoTag.Motion),
            demo.tags,
        )
        assertSame(demo, Catalog.find("pinholeroom.camera"))
    }

    @Test
    fun theScriptSlidesItOpenCoversItAndTurnsItOff() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(slide)", "tapControl(cover)", "tapControl(off)"),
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
