@file:OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)

package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.PeppersGhostColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Width = 427
private const val Height = 740

// A touch the system takes away. The common test input's cancel does nothing on the desktop, so
// this asks the scene, which is why it is a JVM test.
class PeppersGhostCancelTest {
    private val state = PeppersGhostState()
    private val pictures = GhostPictures()
    private val spots = PeppersGhostSpots()
    private val heard = mutableListOf<Sound>()

    private val sounds =
        object : SoundPlayer {
            override fun play(sound: Sound, volume: Float, rate: Float) {
                heard += sound
            }

            override fun loop(sound: Sound, volume: Float) = SilentSoundPlayer.loop(sound, volume)
        }

    private fun SkikoComposeUiTest.show() {
        registerComposeGraphics()
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, 1f),
                LocalPixelShaders provides false,
            ) {
                Box(Modifier.requiredSize(Width.dp, Height.dp).testTag("stage")) {
                    PeppersGhostProduct(
                        state = state,
                        pictures = pictures,
                        text = peppersGhostText(),
                        colors = PeppersGhostColors.Light,
                        sounds = sounds,
                        reducedMotion = false,
                        spots = spots,
                    )
                }
            }
        }
        waitUntil(timeoutMillis = 60_000) {
            mainClock.advanceTimeByFrame()
            state.pictured && pictures.ready(shaded = false)
        }
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeByFrame()
        waitUntil(timeoutMillis = 60_000) {
            mainClock.advanceTimeByFrame()
            state.idle
        }
        mainClock.advanceTimeByFrame()
    }

    private fun SkikoComposeUiTest.cancel() {
        runOnIdle { scene.cancelPointerInput() }
        settle()
    }

    private fun SkikoComposeUiTest.light() {
        runOnIdle { state.goTo(1f) }
        settle()
        heard.clear()
    }

    @Test
    fun aCancelledTouchOnTheRestingPillIsNoTap() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            val layout = checkNotNull(spots.layout)
            val stage = onNodeWithTag("stage")
            stage.performTouchInput { down(Offset(layout.gripX, layout.gripFrom)) }
            mainClock.advanceTimeBy(300)
            cancel()
            assertEquals(0f, state.p)
        }

    @Test
    fun aCancelledSwipeIsNoFlick() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            light()
            val layout = checkNotNull(spots.layout)
            // Fast enough to be a flick, and not so far that the lamp would stay where it is.
            val drift = .085f * (layout.gripFrom - layout.gripTo)
            val stage = onNodeWithTag("stage")
            stage.performTouchInput {
                down(Offset(12f, 200f))
                moveTo(Offset(12f, 200f + drift), delayMillis = 32)
            }
            mainClock.advanceTimeBy(32)
            cancel()
            assertEquals(1f, state.p)
        }

    @Test
    fun aCancelledChairDragIsNotPlaced() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            light()
            val from = checkNotNull(spots.layout).chairBox(state.place).center
            val stage = onNodeWithTag("stage")
            stage.performTouchInput {
                down(from)
                moveTo(from + Offset(40f, -20f), delayMillis = 100)
            }
            mainClock.advanceTimeBy(100)
            cancel()
            assertTrue(state.place.x > 0f, "it was dragged: ${state.place}")
            assertTrue(Sound.GhostThud !in heard, "$heard")
        }
}
