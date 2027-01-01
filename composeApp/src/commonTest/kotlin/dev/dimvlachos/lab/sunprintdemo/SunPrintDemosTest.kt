@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.sunprintdemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class SunPrintDemosTest {
    private val demo = SunPrintDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("sunprint.share", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.Text),
            demo.tags,
        )
    }

    @Test
    fun theScriptRunsTheTour() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(listOf("tapControl(tour)"), controller.calls.map { it.second })
    }
}
