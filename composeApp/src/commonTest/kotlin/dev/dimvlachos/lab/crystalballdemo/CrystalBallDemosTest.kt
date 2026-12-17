@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.crystalballdemo

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.MonotonicFrameClock
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class CrystalBallDemosTest {
    private val demo = CrystalBallDemos.all.single()

    @Test
    fun itIsATallDemoTheCatalogFinds() {
        assertEquals("crystalball.search", demo.id)
        assertTrue(demo.tall)
        assertSame(demo, Catalog.find("crystalball.search"))
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text), demo.tags)
    }

    @Test
    fun theScriptTapsTheFieldTypesWaitsForTheReadSweepsAndSettles() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        val d = CrystalBallDemos
        assertEquals(
            listOf(
                "tapControl(${d.Field})",
                "tapControl(${d.Type})",
                "tapControl(${d.Read})",
                "tapControl(${d.Sweep})",
                "tapControl(${d.Settle})",
            ),
            controller.calls.map { it.second },
        )
        val hold = demo.script.holdStart.inWholeMilliseconds
        val typed = hold + d.FieldTakes.inWholeMilliseconds + d.BeforeTypingMs
        val read = typed + d.TypeTakes.inWholeMilliseconds
        val swept = read + d.ReadTakes.inWholeMilliseconds
        val settled = swept + d.SweepTakes.inWholeMilliseconds
        assertEquals(listOf(hold, typed, read, swept, settled), controller.calls.map { it.first })
        // The prototype's finger, 1.3 times slower: 600 ms before it shows, 700 to the field.
        assertEquals(780L, hold)
        assertEquals(910L, d.ToFieldMs)
        assertEquals("haunt", d.Typed)
    }

    @Test
    fun theSweepStartsOnTheBallFortyDpOrMoreFromTheEdgeAndGoesRight() {
        assertEquals(44f, CrystalBallDemos.sweepFrom(44f))
        assertEquals(40f, CrystalBallDemos.sweepFrom(24f))
        assertEquals(64f, CrystalBallDemos.SweepDp)
    }

    @Test
    fun theClipFitsInTwentySeconds() {
        assertTrue(demo.script.nominalDuration <= 20.seconds, "${demo.script.nominalDuration}")
    }

    // A step whose moment never comes gives up after 12 s, and says so in the recorder's log.
    @Test
    fun aStepThatWaitsTwelveSecondsSaysSoUnderLabRecorder() = runTest {
        val heard = mutableListOf<Triple<Severity, String, String>>()
        val before = Logger.config.logWriterList
        Logger.setLogWriters(
            object : LogWriter() {
                override fun log(
                    severity: Severity,
                    message: String,
                    tag: String,
                    throwable: Throwable?,
                ) {
                    heard += Triple(severity, tag, message)
                }
            },
        )
        try {
            val clock =
                object : MonotonicFrameClock {
                    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                        delay(16)
                        return onFrame(testScheduler.currentTime * 1_000_000L)
                    }
                }
            val scope = CoroutineScope(backgroundScope.coroutineContext + clock)
            val hand = CrystalBallHand(CrystalBallState(emptyList(), TextFieldState(), scope))
            withContext(clock) { hand.play(CrystalBallDemos.Read) }
        } finally {
            Logger.setLogWriters(before)
        }
        assertEquals(
            listOf(
                Triple(
                    Severity.Warn,
                    "LabRecorder",
                    "LAB_WARN crystalball.search: read waited 12 s",
                ),
            ),
            heard,
        )
    }
}
