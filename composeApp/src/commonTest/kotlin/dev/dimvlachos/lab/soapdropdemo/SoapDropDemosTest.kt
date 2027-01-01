@file:OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.soapdropdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapDropState
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapPictures
import dev.dimvlachos.lab.core.presentation.components.soapdrop.rememberSoapPictures
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.soapdropdemo.presentation.components.SoapDropDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val Wait = 30_000L

class SoapDropDemosTest {
    private val demo = SoapDropDemos.all.single()

    private class Stage {
        val demo = DemoState(replay = true)
        val drop = SoapDropState()
        lateinit var scope: CoroutineScope

        // The script's own call; true once the hand is done with it.
        fun tour(): () -> Boolean {
            val job = scope.launch { demo.tapControl(SoapDropDemos.Tour) }
            return { job.isCompleted }
        }
    }

    private fun ComposeUiTest.stage(): Stage {
        val stage = Stage()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LabTheme {
                    Box(Modifier.size(360.dp, 700.dp).testTag("stage")) {
                        SoapDropDemo(stage.demo, stage.drop, SilentSoundPlayer)
                    }
                }
            }
        }
        waitForIdle()
        return stage
    }

    @Test
    fun itIsOneTallDemo() {
        assertEquals("soapdrop.controls", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas, DemoTag.Text),
            demo.tags,
        )
    }

    @Test
    fun theScriptIsOneTour() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(listOf("tapControl(tour)"), controller.calls.map { it.second })
    }

    @Test
    fun theScriptEndsWithTheControlsShownTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()

            repeat(2) {
                val seen = mutableListOf(false)
                val done = runOnIdle { stage.tour() }
                waitUntil(timeoutMillis = Wait) {
                    if (seen.last() != stage.drop.hidden) seen += stage.drop.hidden
                    done()
                }
                waitForIdle()

                assertEquals(listOf(false, true, false, true, false), seen)
                assertTrue(stage.drop.still, "something was still on its way")
                assertFalse(stage.drop.liked)
                assertFalse(stage.drop.saved)
                assertTrue(stage.demo.replay)
            }
        }

    @Test
    fun aTouchTakesOver() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            // A clock left running would see the whole tour out before the touch went in.
            mainClock.autoAdvance = false
            val done = runOnIdle { stage.tour() }
            mainClock.advanceTimeUntil(Wait) { stage.drop.hidden }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(180f, 300f))
                up()
            }
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) { done() }
            waitForIdle()

            assertFalse(stage.demo.replay)
            assertFalse(stage.drop.hidden, "the finger's own touch did not bring them back")
            assertEquals(2, stage.drop.toggles)
        }

    @Test
    fun watchLoadsNoPictureAgain() = runComposeUiTest {
        var run by mutableStateOf(0)
        var shown by mutableStateOf(true)
        var pictures: SoapPictures? = null
        setContent { if (shown) key(run) { pictures = rememberSoapPictures() } }
        val first = runOnIdle { pictures }

        runOnIdle { run++ }
        assertSame(first, runOnIdle { pictures })

        // Left for good, the next visit starts with none.
        runOnIdle { shown = false }
        waitForIdle()
        runOnIdle { shown = true }
        assertNotSame(first, runOnIdle { pictures })
    }
}
