@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.singingglassesdemo

import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class SingingGlassesDemosTest {
    private val demo = SingingGlassesDemos.all.single()

    @Test
    fun itIsOneTallDemoTheCatalogFinds() {
        assertEquals("singingglasses.equalizer", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas), demo.tags)
        assertEquals(demo.id, Catalog.find(demo.id)?.id)
    }

    @Test
    fun theScriptPlaysTheGlassesThenEveryPresetAndEndsOnWarm() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("play", "lift", "tap", "rims", "flat", "vocal", "custom", "catch", "warm").map {
                "tapControl($it)"
            },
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

    @Test
    fun eachStepHasTimeForItsMoves() {
        val d = SingingGlassesDemos
        val moves =
            listOf(
                d.ShowMs + d.ToPlayMs + d.PressMs + d.AfterPlayMs,
                d.ShowMs + d.ToGlassMs + d.GrabMs + d.LiftMs + d.RestMs + d.AfterLiftMs,
                d.ToTapMs + d.TapMs + d.SeeTappedMs,
                d.ToRimMs + d.SlideMs + d.AfterSlideMs,
                d.ToPresetMs + d.PressMs + d.AsideMs + d.SeePouredMs,
                d.ToPresetMs + d.PressMs + d.AsideMs + d.SeePouredMs,
                d.ToPresetMs + d.PressMs + d.AsideMs + d.SeePouredMs,
                d.ToPresetMs + d.PressMs + d.ToCatchMs + d.CatchMs + d.SeeCaughtMs,
                d.ToPresetMs + d.PressMs + d.LeaveMs + d.ShowMs,
            )
        for ((step, ms) in demo.script.steps.sortedBy { it.at }.zip(moves)) {
            assertTrue(ms.milliseconds <= step.lasts, "$ms ms in a step of ${step.lasts}")
        }
    }
}
