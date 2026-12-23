@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.snowfootprintsdemo

import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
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
    fun theScriptWatchesBenAndThenSweepsOnce() = runTest {
        val controller = FakeController { testScheduler.currentTime }

        demo.script.play(controller)

        assertEquals(listOf(3400L to "tapControl(sweep)"), controller.calls)
    }

    @Test
    fun theSweepHasTheTimeItTakesAndARestAfterIt() {
        val sweep = demo.script.steps.single()

        assertEquals(6214.milliseconds, sweep.lasts)
        assertEquals(1950.milliseconds, demo.script.holdEnd)
    }
}
