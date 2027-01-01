@file:OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)

package dev.dimvlachos.lab.core.presentation.components.fridgedoor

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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.fridgedoordemo.FridgeDoorContent
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A touch the system takes away. The common test input's cancel does nothing on the desktop, so
// this asks the scene, which is why it is a JVM test.
class FridgeDoorCancelTest {
    @Test
    fun aCancelledFlickShortOfHalfWayLeavesTheDoorShut() = runSkikoComposeUiTest {
        val state = FridgeDoorState()
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(411.dp, 740.dp).testTag("stage")) {
                        FridgeDoorMenu(
                            state = state,
                            household = FridgeDoorContent.household,
                            pages = FridgeDoorContent.pages,
                            notes = FridgeDoorContent.notes { 1 },
                            ticked = { _, _ -> false },
                            onTick = { _, _ -> },
                        )
                    }
                }
            }
        }
        mainClock.advanceTimeBy(100)

        onNodeWithTag("stage").performTouchInput {
            down(Offset(60f, 450f))
            moveTo(Offset(82f, 450f), delayMillis = 16)
            moveTo(Offset(92f, 450f), delayMillis = 16)
        }
        mainClock.advanceTimeBy(32)
        assertFalse(state.stuck, "the seal has given")
        runOnIdle { scene.cancelPointerInput() }
        mainClock.advanceTimeBy(3_000)

        assertTrue(state.stuck)
        assertFalse(state.open)
    }
}
