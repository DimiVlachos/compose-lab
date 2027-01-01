@file:OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)

package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals

// A touch the system takes away. The common test input's cancel does nothing on the desktop, so
// this asks the scene, which is why it is a JVM test.
class KnittedRoomCancelTest {
    private val state = KnittedRoomState()
    private val pictures = KnittedRoomPictures()

    private fun SkikoComposeUiTest.show() {
        registerComposeGraphics()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(360.dp, 690.dp).testTag("stage")) {
                        KnittedRoom(state, Modifier.fillMaxSize(), pictures, reducedMotion = false)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 60_000) { pictures.painter != null }
        waitForIdle()
        // A held finger keeps the room awake, so a clock left running would never be idle.
        mainClock.autoAdvance = false
    }

    private fun centre(target: KnitTarget): Offset {
        val rect = checkNotNull(state.layout).target(target)
        return Offset(rect.left + rect.width / 2, rect.top + rect.height / 2)
    }

    private fun SkikoComposeUiTest.cancel() {
        runOnIdle { scene.cancelPointerInput() }
        mainClock.autoAdvance = true
        waitUntil(timeoutMillis = 60_000) { state.idle }
    }

    @Test
    fun aCancelledPressDoesNothing() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            onNodeWithTag("stage").performTouchInput { down(centre(KnitTarget.Raise)) }
            cancel()
            assertEquals(68, state.reading.degrees)
        }

    @Test
    fun aCancelledSwitchGoesBackToWhereItBegan() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            val from = centre(KnitTarget.Music)
            onNodeWithTag("stage").performTouchInput {
                down(from)
                moveTo(from - Offset(60f, 0f), delayMillis = 100)
            }
            mainClock.advanceTimeByFrame()
            runOnIdle { assertEquals(false, state.reading.music, "it was dragged off") }
            cancel()
            assertEquals(true, state.reading.music)
        }
}
