@file:OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)

package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.InternalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onRoot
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A touch the system takes away. The common test input's cancel does nothing on the desktop, so
// this asks the scene, which is why it is a JVM test.
class SoapDropCancelTest {
    private val state = SoapDropState()

    private fun SkikoComposeUiTest.show() {
        registerComposeGraphics()
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(360.dp, 602.dp)) {
                        SoapDropOverlay(
                            state,
                            WindowInsets(0),
                            Modifier.fillMaxSize(),
                            reducedMotion = false,
                        )
                    }
                }
            }
        }
        pass(500)
    }

    private fun SkikoComposeUiTest.pass(millis: Long) {
        mainClock.advanceTimeBy(millis)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.downThenCancel(at: Offset) {
        onRoot().performTouchInput { down(at) }
        pass(100)
        runOnIdle { scene.cancelPointerInput() }
        pass(100)
    }

    @Test
    fun aCancelledTouchUndoesItselfAtItsOwnPoint() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()

            downThenCancel(Offset(120f, 300f))

            assertFalse(state.hidden)
            assertTrue(state.holes.all { !it.opening && it.x == 120f && it.y == 300f })
            pass(3000)
            assertTrue(state.holes.isEmpty())
            assertTrue(state.pieces.filter { it.present }.all { !it.parked && it.atHome })
        }

    @Test
    fun aCancelledButtonPressOnlyLifts() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            show()
            val like = state.pieces[SoapPieces.Like]

            downThenCancel(Offset(like.x, like.y))

            assertNull(state.pressed)
            assertFalse(state.liked)
            assertFalse(state.hidden)
            assertTrue(state.holes.isEmpty())
            assertEquals(1, state.pieces.count { it.index == SoapPieces.Like && it.present })
        }
}
