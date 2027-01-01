package dev.dimvlachos.lab.geodedemo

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
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePhase
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeState
import dev.dimvlachos.lab.core.presentation.components.geode.rememberGeodeState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.geodedemo.presentation.components.GeodeDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val Wait = 30_000L

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
class GeodeDemosTest {
    private val demo = GeodeDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("geode.album", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.ThreeD, DemoTag.Motion), demo.tags)
    }

    @Test
    fun theScriptOpensLightsLiftsAndShuts() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("open", "light", "photo", "shut").map { "tapControl($it)" },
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

    private class Stage {
        val demo = DemoState(replay = true)
        lateinit var geode: GeodeState
        lateinit var scope: CoroutineScope

        // The script's own call; true once the hand is done with it.
        fun tap(control: String): () -> Boolean {
            val job = scope.launch { demo.tapControl(control) }
            return { job.isCompleted }
        }
    }

    private fun ComposeUiTest.stage(): Stage {
        val stage = Stage()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPixelShaders provides false,
            ) {
                LabTheme {
                    Box(Modifier.size(360.dp, 700.dp).testTag("stage")) {
                        stage.geode = rememberGeodeState(GeodeContent.photos) { true }
                        GeodeDemo(stage.demo, stage.geode, SilentSoundPlayer)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { stage.geode.ready && stage.geode.layout != null }
        return stage
    }

    @Test
    fun watchOpensItLiftsAPhotoAndEndsClosed() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            var opened = false
            var lifted = -1
            for (control in listOf("open", "light", "photo", "shut")) {
                val done = runOnIdle { stage.tap(control) }
                waitUntil(timeoutMillis = Wait) {
                    if (stage.geode.opened) opened = true
                    if (stage.geode.selected >= 0) lifted = stage.geode.selected
                    done()
                }
            }
            waitForIdle()

            assertTrue(opened)
            assertEquals(GeodeContent.Canoe, lifted)
            assertEquals(GeodePhase.Closed, stage.geode.phase)
            assertEquals(0f, stage.geode.open)
        }

    @Test
    fun aTouchTakesOver() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            // A clock left running would see the whole trace out before the touch went in.
            mainClock.autoAdvance = false
            val done = runOnIdle { stage.tap("open") }
            mainClock.advanceTimeUntil(Wait) { stage.geode.phase == GeodePhase.Tracing }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(30f, 30f))
                up()
            }
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) { done() }
            waitForIdle()

            assertFalse(stage.demo.replay)
            assertEquals(GeodePhase.Closed, stage.geode.phase)
            assertEquals(0f, stage.geode.open)
        }
}
