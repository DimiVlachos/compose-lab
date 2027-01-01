@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.punchedcalendardemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class PunchedCalendarDemosTest {
    private val demo = PunchedCalendarDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("punchedcalendar.repeat", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.ThreeD, DemoTag.Motion),
            demo.tags,
        )
    }

    @Test
    fun theScriptPlaysTheTour() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(listOf("tapControl(tour)"), controller.calls.map { it.second })
    }

    @Test
    fun theClipIsNoLongerThan36Seconds() {
        assertTrue(demo.script.nominalDuration <= 36.seconds, "${demo.script.nominalDuration}")
    }
}
