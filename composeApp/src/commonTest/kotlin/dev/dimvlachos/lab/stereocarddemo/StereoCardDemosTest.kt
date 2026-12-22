@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.stereocarddemo

import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class StereoCardDemosTest {
    private val demo = StereoCardDemos.all.single()

    @Test
    fun itsIdResolvesToOneTallDemo() {
        assertSame(demo, Catalog.find("stereocard.merge"))
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Motion), demo.tags)
    }

    @Test
    fun theScriptMergesKeepsAndUndoes() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(merge)", "tapControl(keep)", "tapControl(undo)"),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theMovesDontOverlap() {
        val steps = demo.script.steps.sortedBy { it.at }
        for ((a, b) in steps.zipWithNext()) {
            assertTrue(a.at + a.lasts <= b.at, "${a.at} + ${a.lasts} runs into ${b.at}")
        }
    }
}
