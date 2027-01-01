@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.fridgedoordemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorImages
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorState
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.MaxAngle
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.fridgedoordemo.presentation.components.FridgeDoorDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

private class Heard : SoundPlayer {
    val played = mutableListOf<Sound>()
    var loops = 0
    var looping = 0

    override fun play(sound: Sound, volume: Float, rate: Float) {
        played += sound
    }

    override fun loop(sound: Sound, volume: Float): SoundLoop {
        loops++
        looping++
        return object : SoundLoop {
            override fun setVolume(volume: Float) = Unit

            override fun stop() {
                looping--
            }
        }
    }
}

class FridgeDoorDemosTest {
    private val demo = FridgeDoorDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("fridgedoor.menu", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.ThreeD, DemoTag.Navigation), demo.tags)
    }

    @Test
    fun theScriptOpensAndShuts() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(open)", "tapControl(shut)"),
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

    private fun ComposeUiTest.advanceUntil(what: String, most: Long = 20_000, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            assertTrue(waited < most, "waited $most ms for $what")
            mainClock.advanceTimeByFrame()
            waited += 16
        }
    }

    @Test
    fun theScriptEndsAsItBeganTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            mainClock.autoAdvance = false
            val door = FridgeDoorState()
            val state = DemoState(replay = true)
            val heard = Heard()
            var runs = 0
            setContent {
                LabTheme {
                    Box(Modifier.size(411.dp, 740.dp)) {
                        FridgeDoorDemo(state, door, FridgeDoorImages(), heard)
                    }
                    LaunchedEffect(Unit) {
                        repeat(2) {
                            demo.script.play(state)
                            runs++
                        }
                    }
                }
            }

            for (run in 0..1) {
                advanceUntil("run $run: the door to open") { door.angle > MaxAngle - 1f }
                advanceUntil("run $run: the script to end") { runs > run }
                assertTrue(door.stuck, "run $run")
                assertFalse(door.open, "run $run")
                assertEquals(0, door.page, "run $run")
            }

            val once = listOf(Sound.FridgeDoorGive, Sound.FridgeDoorShut)
            assertEquals(once + once, heard.played)
            assertTrue(heard.loops > 0, "the light never hummed")
            assertEquals(0, heard.looping)
        }

    @Test
    fun aTouchStopsTheScript() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            mainClock.autoAdvance = false
            val door = FridgeDoorState()
            val state = DemoState(replay = true)
            val heard = Heard()
            setContent {
                LabTheme {
                    Box(Modifier.size(411.dp, 740.dp)) {
                        FridgeDoorDemo(state, door, FridgeDoorImages(), heard)
                    }
                    LaunchedEffect(Unit) { demo.script.play(state) }
                }
            }
            advanceUntil("the seal to give") { !door.stuck }

            onNodeWithTag("fridge").performTouchInput { click() }
            assertFalse(state.replay)
            mainClock.advanceTimeBy(5_000)
            val open = door.open
            val played = heard.played.size
            mainClock.advanceTimeBy(12_000)

            assertEquals(open, door.open)
            assertEquals(played, heard.played.size)
        }
}
