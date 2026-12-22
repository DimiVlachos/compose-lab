package dev.dimvlachos.lab.movingstripesdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.movingstripes.MovingStripesSheetTag
import dev.dimvlachos.lab.core.presentation.components.movingstripes.MovingStripesState
import dev.dimvlachos.lab.movingstripesdemo.MovingStripesDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class MovingStripesDemoUiTest {
    private val sheet = MovingStripesState()
    private lateinit var scope: CoroutineScope

    private fun ComposeUiTest.show(state: DemoState) {
        setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(360.dp, 640.dp)) {
                MovingStripesDemo(state, sheet, reducedMotion = false)
            }
        }
        waitUntil(timeoutMillis = 10_000) { sheet.weave != null }
        mainClock.autoAdvance = false
    }

    private fun ComposeUiTest.pass(ms: Long) = mainClock.advanceTimeBy(ms)

    private fun ComposeUiTest.stateIs(text: String) =
        onNodeWithTag(MovingStripesSheetTag)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text))

    private fun ComposeUiTest.seek(moment: Float) {
        onNodeWithTag(MovingStripesSheetTag).performSemanticsAction(SemanticsActions.SetProgress) {
            it(moment)
        }
        pass(2_000)
    }

    @Test
    fun aDragMovesTheSheet() = runComposeUiTest {
        show(DemoState())
        onNodeWithTag(MovingStripesSheetTag).performTouchInput {
            down(Offset(width * .85f, centerY))
            repeat(10) { moveBy(Offset(-width * .04f, 0f)) }
            up()
        }
        pass(100)
        assertTrue(sheet.travel > 3, "${sheet.travel}")
    }

    @Test
    fun previewThenSlideOffReturnsHome() = runComposeUiTest {
        show(DemoState())
        onNodeWithText("Preview").performClick()
        pass(2_000)
        assertTrue(sheet.travel > 4, "${sheet.travel}")
        onNodeWithText("Slide off").performClick()
        pass(10_000)
        assertEquals(sheet.home, sheet.x)
        assertTrue(sheet.settled)
    }

    @Test
    fun aSliderValueLandsOnThatMomentAndIsSaid() = runComposeUiTest {
        show(DemoState())
        stateIs("Sheet off, still picture")
        seek(5f)
        assertEquals(5f, sheet.travel, .01f)
        stateIs("Moment 2 of 4")
    }

    @Test
    fun aTouchDuringReplayEndsItAndLeavesNothingPressed() = runComposeUiTest {
        val state = DemoState(replay = true)
        show(state)
        scope.launch { state.tapControl(MovingStripesDemos.Pull) }
        pass(2_000)
        assertTrue(sheet.pressed)
        onNodeWithTag(MovingStripesSheetTag).performTouchInput {
            down(center)
            up()
        }
        pass(3_000)
        assertFalse(state.replay)
        assertFalse(sheet.pressed)
        assertTrue(sheet.settled)
    }

    @Test
    fun theWholeTourEndsWithTheSheetAtHome() = runComposeUiTest {
        val state = DemoState(replay = true)
        show(state)
        var done = false
        scope.launch {
            MovingStripesDemos.all.single().script.play(state)
            done = true
        }
        pass(7_000)
        assertTrue(sheet.travel > 4, "${sheet.travel}")
        pass(18_000)
        assertTrue(done)
        assertEquals(sheet.home, sheet.x)
        assertTrue(sheet.settled)
    }
}
