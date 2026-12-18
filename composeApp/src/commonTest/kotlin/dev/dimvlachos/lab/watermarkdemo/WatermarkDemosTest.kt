@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.watermarkdemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class WatermarkDemosTest {
    private val demo = WatermarkDemos.all.single()

    @Test
    fun itIsATallDemo() {
        assertEquals("watermark.info", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Physics), demo.tags)
    }

    @Test
    fun theClipLiftsTheMessageThenHandsItBack() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(lift)", "tapControl(lower)", "resetFeed()"),
            controller.calls.map { it.second },
        )
    }

    // The prototype's runDemo, 1.3 times slower: to the bubble in 900 ms, held 650, lifted 175 px
    // in 1600, let go after 250, aside in 800; 3200 in the light; to the sheet in 800, gripped
    // 140, dragged down 120 px in 900, aside in 700, and 500 once it is down.
    @Test
    fun theMovesAreThePrototypesSoftened() {
        val d = WatermarkDemos
        assertEquals(
            listOf(1300L, 1170L, 845L, 2080L, 325L, 1040L),
            listOf(d.StartMs, d.ToBubbleMs, d.HoldMs, d.LiftUpMs, d.LetGoMs, d.AsideMs),
        )
        assertEquals(
            listOf(4160L, 1040L, 182L, 1170L, 910L, 650L),
            listOf(d.InLightMs, d.ToSheetMs, d.GripMs, d.DragDownMs, d.AwayMs, d.RestMs),
        )
        assertEquals(175f, d.LiftDp)
        assertEquals(120f, d.LowerDp)
    }

    @Test
    fun theSheetIsDownAgainBeforeTheReset() {
        // The lift lets go with the sheet near the top and settles in well under a second; the
        // drag down leaves it under the .7 mark, and it settles home in about 1.2 s.
        val d = WatermarkDemos
        val up =
            d.StartMs / 1000.0 + (d.ToBubbleMs + d.HoldMs + d.LiftUpMs + d.LetGoMs) / 1000.0 + 1
        val down = up + (d.InLightMs + d.ToSheetMs + d.GripMs + d.DragDownMs) / 1000.0 + 1.3
        val handedBack = down + d.RestMs / 1000.0
        assertTrue(
            handedBack < d.StartMs / 1000.0 + d.ResetAt.inWholeMilliseconds / 1000.0,
            "$handedBack",
        )
    }

    @Test
    fun theClipFitsInFortySeconds() {
        assertTrue(demo.script.nominalDuration <= 40.seconds, "${demo.script.nominalDuration}")
    }
}
