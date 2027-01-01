@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.buttermeltdemo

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
import dev.dimvlachos.lab.buttermeltdemo.presentation.components.ButterMeltDemo
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltKept
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltState
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterRow
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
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

class ButterMeltDemosTest {
    private val demo = ButterMeltDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("buttermelt.undo", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas), demo.tags)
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

    private class Heard : SoundPlayer {
        val played = mutableListOf<Sound>()
        var sizzling = 0
        var loudest = 0f

        override fun play(sound: Sound, volume: Float, rate: Float) {
            played += sound
        }

        override fun loop(sound: Sound, volume: Float): SoundLoop {
            assertEquals(Sound.ButterMeltSizzle, sound)
            sizzling++
            return object : SoundLoop {
                private var on = true

                override fun setVolume(volume: Float) {
                    loudest = max(loudest, volume)
                }

                override fun stop() {
                    if (on) sizzling--
                    on = false
                }
            }
        }
    }

    private class Stage {
        val demo = DemoState(replay = true)
        val list = ButterMeltState(ButterMeltRecipes)
        val kept = ButterMeltKept()
        val sounds = Heard()
        val owner = Owner()
        lateinit var scope: CoroutineScope

        // The script's own call; true once the hand is done with it.
        fun tour(): () -> Boolean {
            val job = scope.launch { demo.tapControl(ButterMeltDemos.Tour) }
            return { job.isCompleted }
        }
    }

    private fun ButterMeltState.melted(row: ButterRow) =
        bodies.firstOrNull { it.row === row }?.m ?: 0f

    private fun ComposeUiTest.stage(): Stage {
        registerComposeGraphics()
        val stage = Stage()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalLifecycleOwner provides stage.owner,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(360.dp, 690.dp).testTag("stage")) {
                        ButterMeltDemo(stage.demo, stage.list, stage.kept, stage.sounds)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { stage.kept.art != null }
        waitForIdle()
        return stage
    }

    @Test
    fun watchDeletesARecipeAndBringsItBackTwiceOver() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val list = stage.list
            val cornbread = list.rows[1]
            repeat(2) { time ->
                var melted = 0f
                var deleted = false
                stage.sounds.played.clear()
                stage.sounds.loudest = 0f
                val done = runOnIdle { stage.tour() }
                waitUntil(timeoutMillis = Wait) {
                    deleted = deleted || cornbread.gone
                    melted = max(melted, list.melted(cornbread))
                    done()
                }
                waitForIdle()

                assertTrue(deleted, "run $time deleted nothing")
                assertTrue(melted > .56f, "run $time melted $melted")
                assertTrue(list.rows.none { it.gone }, "run $time")
                assertTrue(list.bodies.isEmpty() && list.pan == 0f, "run $time")
                assertEquals(
                    listOf(Sound.ButterMeltDrop, Sound.ButterMeltLand, Sound.ButterMeltBack),
                    stage.sounds.played,
                )
                assertTrue(stage.sounds.loudest > .5f, "run $time heard no sizzle")
                assertEquals(0, stage.sounds.sizzling, "run $time")
                assertTrue(stage.demo.replay, "the hand gave up")
            }
        }

    @Test
    fun aTouchStopsItAndTheButterCarriesOn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val cornbread = stage.list.rows[1]
            mainClock.autoAdvance = false
            val done = runOnIdle { stage.tour() }
            mainClock.advanceTimeUntil(Wait) { (stage.list.melted(cornbread)) > .1f }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(8f, 8f))
                up()
            }
            mainClock.advanceTimeUntil(Wait) { done() }

            assertFalse(stage.demo.replay)
            assertTrue(cornbread.gone)
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(stage.list.bodies.isEmpty(), "the melt stopped with the hand")
            assertTrue(cornbread.gone)
            assertEquals(0, stage.sounds.sizzling)
        }

    @Test
    fun aTouchMidSwipeSendsTheRowHome() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val cornbread = stage.list.rows[1]
            mainClock.autoAdvance = false
            val done = runOnIdle { stage.tour() }
            mainClock.advanceTimeUntil(Wait) { (stage.list.bodyOf(cornbread)?.dx ?: 0f) < -40f }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(8f, 8f))
                up()
            }
            mainClock.advanceTimeUntil(Wait) { done() }
            mainClock.autoAdvance = true
            waitForIdle()

            assertFalse(cornbread.gone)
            assertTrue(stage.list.bodies.isEmpty())
        }

    @Test
    fun theSizzleStopsWhileTheAppIsAway() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            mainClock.autoAdvance = false
            runOnIdle { stage.list.delete(stage.list.rows[1]) }
            mainClock.advanceTimeUntil(Wait) { stage.sounds.sizzling == 1 }

            runOnIdle { stage.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            mainClock.advanceTimeBy(100)
            assertEquals(0, stage.sounds.sizzling)

            runOnIdle { stage.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
            mainClock.advanceTimeBy(200)
            assertEquals(1, stage.sounds.sizzling)
        }
}
