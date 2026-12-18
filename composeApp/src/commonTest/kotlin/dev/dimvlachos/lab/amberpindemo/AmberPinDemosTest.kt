@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.amberpindemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class AmberPinDemosTest {
    private val demo = AmberPinDemos.all.single()

    @Test
    fun itIsATallGestureDemo() {
        assertEquals("amberpin.pin", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas), demo.tags)
    }

    @Test
    fun theClipPinsGoesToTheMessageThenUnpinsAndEndsAsItBegan() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(pin)",
                "tapControl(tap)",
                "tapControl(unpin)",
                "resetFeed()",
            ),
            controller.calls.map { it.second },
        )
        assertEquals(listOf(900L, 10_400L, 13_400L, 22_900L), controller.calls.map { it.first })
    }

    @Test
    fun theFingerIsThePrototypesSoftenedByAThird() {
        val d = AmberPinDemos
        assertEquals(200L, d.ShowMs)
        assertEquals(910L, d.ToMessageMs)
        assertEquals(2860L, d.PourWaitMs)
        assertEquals(845L, d.AsideMs)
        assertEquals(1430L, d.SeePinnedMs)
        assertEquals(910L, d.ToBarMs)
        assertEquals(169L, d.TapMs)
        assertEquals(2470L, d.SeeGlowMs)
        assertEquals(1950L, d.HoldWaitMs)
        assertEquals(780L, d.BarAsideMs)
    }

    @Test
    fun theMessageIsUnpinnedBeforeTheReset() {
        // The pour from the bead, the set, the pause and the lift; then the glow's scroll; then
        // the warming, the descent and the melt.
        val d = AmberPinDemos
        val s = AmberPinState
        val poured = .9 + (d.ShowMs + d.ToMessageMs + s.PourAtMs) / 1000.0
        val pinned =
            poured + (s.FlowMs * (1 - s.BeadSize * .6f) + s.SetMs + s.PauseMs + s.LiftMs) / 1000.0
        val tapped = pinned + (d.SeePinnedMs + d.ToBarMs + d.TapMs) / 1000.0
        val held = tapped + d.SeeGlowMs / 1000.0 + s.WarmAtMs / 1000.0
        val free = held + (s.DescendMs + s.MeltMs) / 1000.0
        assertTrue(free < .9 + d.ResetAt.inWholeMilliseconds / 1000.0, "$free")
    }

    @Test
    fun theClipFitsInThirtySeconds() {
        assertTrue(demo.script.nominalDuration <= 30.seconds, "${demo.script.nominalDuration}")
    }
}
