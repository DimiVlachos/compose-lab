@file:OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.InternalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

// A touch the system takes away, and a screen at rest. The common test input's cancel does nothing
// on the desktop and only the scene says whether it has anything to draw, so these are JVM tests.
class PufferPlayerCancelTest {
    private val state = PufferPlayerState()
    private val jacket =
        PufferJacket(Dispatchers.Unconfined) { maps, scope ->
            PufferTouched(maps, scope, nanos = { 0L })
        }
    private val pattern = pufferPattern(411f, 891f)
    private val sounds = mutableListOf<PufferSound>()
    private var draws = 0

    private fun SkikoComposeUiTest.show() {
        registerComposeGraphics()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                LabTheme(darkTheme = false) {
                    Box(
                        Modifier.requiredSize(411.dp, 891.dp).testTag("stage").drawWithContent {
                            draws++
                            drawContent()
                        },
                    ) {
                        PufferPlayer(
                            state,
                            Modifier.fillMaxSize(),
                            jacket,
                            reducedMotion = false,
                            onSound = { sounds += it },
                        )
                    }
                }
            }
        }
        waitForIdle()
        // A held finger keeps it awake, so a clock left running would never be idle.
        mainClock.autoAdvance = false
    }

    private fun SkikoComposeUiTest.down(control: PufferControl) {
        onNodeWithTag("stage").performTouchInput { down(pattern.bounds(control).center) }
        mainClock.advanceTimeBy(200)
    }

    private fun SkikoComposeUiTest.cancel() {
        runOnIdle { scene.cancelPointerInput() }
        mainClock.advanceTimeBy(200)
        waitForIdle()
    }

    @Test
    fun aCancelledPressDoesNothingButLetTheAirBack() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            down(PufferControl.Next)
            cancel()
            assertFalse(state.held)
            assertEquals(0, state.song)
            assertEquals(listOf(PufferSound.Press, PufferSound.Refill), sounds)
        }

    @Test
    fun aCancelledPlayDoesNotPlay() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            down(PufferControl.Play)
            cancel()
            assertFalse(state.playing)
        }

    @Test
    fun atRestAndPausedNothingIsDrawnAgain() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            fun assertStill() {
                mainClock.autoAdvance = true
                waitForIdle()
                mainClock.autoAdvance = false
                val before = draws
                mainClock.advanceTimeBy(1_000)
                assertEquals(before, draws)
            }
            assertStill()
            down(PufferControl.Play)
            onNodeWithTag("stage").performTouchInput { up() }
            val playing = draws
            mainClock.advanceTimeBy(1_000)
            assertTrue(draws > playing + 30, "a playing song redraws")
            down(PufferControl.Play)
            onNodeWithTag("stage").performTouchInput { up() }
            assertStill()
        }
}
