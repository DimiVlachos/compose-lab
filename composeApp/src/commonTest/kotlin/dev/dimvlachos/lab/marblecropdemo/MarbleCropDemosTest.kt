@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.marblecropdemo

import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropState
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class MarbleCropDemosTest {
    private val demo = MarbleCropDemos.all.single()

    @Test
    fun itIsATallDemo() {
        assertEquals("marblecrop.crop", demo.id)
        assertTrue(demo.tall)
    }

    @Test
    fun theClipCarvesPolishesAndComesBackWhole() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(drive)",
                "tapControl(corner)",
                "tapControl(done)",
                "tapControl(square)",
                "tapControl(undo)",
                "tapControl(reset)",
                "resetFeed()",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun eachMoveFitsItsSlotAtThePrototypesPaceSoftened() {
        val d = MarbleCropDemos
        // The prototype's 750 ms to the chisel, 1.7 s drive, 350 hold and 500 rest, each 1.3 times.
        assertEquals(975L, d.ToChiselMs)
        assertEquals(2210L, d.DriveMs)
        assertEquals(1820L, d.CornerMs)
        assertEquals(2990L, d.SeePolishMs)
        // The stone's own walks, as long as the stone takes.
        assertEquals((MarbleCropState.AspectSeconds * 1000).roundToLong(), d.SquareWalkMs)
        assertEquals((MarbleCropState.UndoSeconds * 1000).roundToLong(), d.UndoWalkMs)
        assertEquals((MarbleCropState.ResetSeconds * 1000).roundToLong(), d.ResetWalkMs)
        val slots = demo.script.steps.zipWithNext { a, b -> b.at - a.at }
        val takes =
            listOf(
                d.DriveTakes,
                d.CornerTakes,
                d.DoneTakes,
                d.SquareTakes,
                d.UndoTakes,
                d.ResetTakes,
            )
        for ((i, take) in takes.withIndex()) {
            assertTrue(take <= slots[i], "move $i takes $take in a slot of ${slots[i]}")
            assertTrue(take <= demo.script.steps[i].lasts, "move $i outlasts its step")
        }
    }

    @Test
    fun theClipFitsInThirtySeconds() {
        assertTrue(demo.script.nominalDuration <= 30.seconds, "${demo.script.nominalDuration}")
    }
}
