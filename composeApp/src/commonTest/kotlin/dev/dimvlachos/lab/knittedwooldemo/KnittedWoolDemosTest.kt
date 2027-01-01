@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.knittedwooldemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitScene
import dev.dimvlachos.lab.core.presentation.components.knittedwool.RoomReading
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.knittedwooldemo.presentation.components.KnittedWoolDemo
import dev.dimvlachos.lab.knittedwooldemo.presentation.components.KnittedWoolRoom
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val Wait = 60_000L
private val Opening = RoomReading(68, 35, music = true, fireplace = false)

class KnittedWoolDemosTest {
    private val demo = KnittedWoolDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("knittedwool.controls", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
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
    fun theClipIsNoLongerThan20Seconds() {
        assertTrue(demo.script.nominalDuration <= 20.seconds, "${demo.script.nominalDuration}")
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Stage {
        val demo = DemoState(replay = true)
        val room = KnittedWoolRoom()
        lateinit var scope: CoroutineScope

        // The script's own call; true once the hand is done with it.
        fun tour(): () -> Boolean {
            val job = scope.launch { demo.tapControl(KnittedWoolDemos.Tour) }
            return { job.isCompleted }
        }
    }

    private fun ComposeUiTest.stage(): Stage {
        registerComposeGraphics()
        val stage = Stage()
        val owner = Owner()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalLifecycleOwner provides owner,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(360.dp, 690.dp).testTag("stage")) {
                        KnittedWoolDemo(stage.demo, stage.room, SilentSoundPlayer)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { stage.room.pictures.painter != null }
        waitForIdle()
        return stage
    }

    @Test
    fun watchWorksTheRoomAndEndsAsItBeganTwiceOver() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val room = stage.room.state
            repeat(2) { time ->
                var warmest = 0
                var brightest = 0
                var night = false
                val done = runOnIdle { stage.tour() }
                waitUntil(timeoutMillis = Wait) {
                    warmest = max(warmest, room.reading.degrees)
                    brightest = max(brightest, room.reading.percent)
                    night = night || room.scene == KnitScene.Night
                    done()
                }
                waitForIdle()

                assertEquals(69, warmest, "run $time")
                assertEquals(85, brightest, "run $time")
                assertTrue(night, "run $time never saw Night")
                assertEquals(KnitScene.Day, room.scene)
                assertEquals(Opening, room.reading)
                assertTrue(stage.demo.replay, "the hand gave up")
            }
        }

    @Test
    fun watchKnitsTheRoomBackToHowItOpensFirst() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val room = stage.room.state
            runOnIdle {
                room.choose(KnitScene.Night)
                room.raise()
            }
            waitForIdle()
            val done = runOnIdle { stage.tour() }
            waitUntil(timeoutMillis = Wait) { done() }
            waitForIdle()

            assertEquals(KnitScene.Day, room.scene)
            assertEquals(Opening, room.reading)
            runOnIdle { room.choose(KnitScene.Night) }
            assertEquals(64, room.reading.degrees, "Night's own heating is back too")
        }

    @Test
    fun aTouchStopsItWithNoPressLeft() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val room = stage.room.state
            // A clock left running would see the whole sweep out before the touch went in.
            mainClock.autoAdvance = false
            val done = runOnIdle { stage.tour() }
            mainClock.advanceTimeUntil(Wait) { room.reading.percent > 50 }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(8f, 8f))
                up()
            }
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) { done() }
            waitForIdle()

            assertFalse(stage.demo.replay)
            assertEquals(69, room.reading.degrees, "what the tour did stays")
            runOnIdle { assertTrue(room.press(1f, 1f, 9), "a press was left") }
        }
}
