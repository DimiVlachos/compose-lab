package dev.dimvlachos.lab.marblecropdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.marblecrop.Aspect
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropState
import dev.dimvlachos.lab.marblecropdemo.MarbleCropDemos
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class MarbleCropDemoUiTest {
    @Test
    fun itOpensWholeWithUndoAndResetOff() = runComposeUiTest {
        lateinit var crop: MarbleCropState
        setContent {
            crop = rememberMarbleCrop()
            Phone { MarbleCropDemo(DemoState(), crop, reducedMotion = false) }
        }
        waitForIdle()
        assertTrue(crop.crop.isFull)
        onNodeWithText("Undo").assertIsNotEnabled()
        onNodeWithText("Reset").assertIsNotEnabled()
        onNodeWithText("3024 × 3780").assertExists()
    }

    @Test
    fun theScriptPlaysToTheEndAndHandsBackAWholePhoto() = runComposeUiTest {
        val state = DemoState()
        lateinit var crop: MarbleCropState
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            crop = rememberMarbleCrop()
            Phone { MarbleCropDemo(state, crop, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        scope.launch {
            state.tapControl(MarbleCropDemos.Drive)
            state.tapControl(MarbleCropDemos.Corner)
        }
        advance(5_000)
        assertTrue(crop.crop.b < .85f, "${crop.crop}")
        onNodeWithText("Undo").assertIsEnabled()
        onNodeWithText("Reset").assertIsEnabled()
        advance(5_000)
        assertTrue(crop.crop.l > .05f && crop.crop.t > .03f, "${crop.crop}")
        scope.launch {
            state.tapControl(MarbleCropDemos.Done)
            state.tapControl(MarbleCropDemos.Square)
        }
        advance(6_000)
        assertTrue(crop.isLit(Aspect.Square), "${crop.crop}")
        scope.launch {
            state.tapControl(MarbleCropDemos.Undo)
            state.tapControl(MarbleCropDemos.Reset)
        }
        advance(9_000)
        assertTrue(crop.crop.isFull && crop.visible.isFull, "${crop.visible}")
        assertTrue(crop.held == null)
        onNodeWithText("Reset").assertIsNotEnabled()
        onNodeWithText("Undo").assertIsEnabled()
        scope.launch { state.resetFeed() }
        advance(1_000)
        onNodeWithText("Undo").assertIsNotEnabled()
    }

    @Test
    fun theButtonsCropAndComeBack() = runComposeUiTest {
        lateinit var crop: MarbleCropState
        setContent {
            crop = rememberMarbleCrop()
            Phone { MarbleCropDemo(DemoState(), crop, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithText("16:9").performSemanticsAction(SemanticsActions.OnClick)
        advance(2_000)
        assertTrue(crop.isLit(Aspect.SixteenNine))
        onNodeWithText("Undo").assertIsEnabled()
        onNodeWithText("Reset").performSemanticsAction(SemanticsActions.OnClick)
        advance(2_000)
        assertTrue(crop.visible.isFull)
        onNodeWithText("Undo").performSemanticsAction(SemanticsActions.OnClick)
        advance(2_000)
        assertTrue(crop.isLit(Aspect.SixteenNine))
        onNodeWithText("Cancel").performSemanticsAction(SemanticsActions.OnClick)
        advance(2_000)
        assertTrue(crop.visible.isFull)
    }

    private fun ComposeUiTest.advance(ms: Long) {
        var left = ms
        while (left > 0) {
            mainClock.advanceTimeBy(minOf(500L, left))
            left -= 500
        }
        mainClock.advanceTimeByFrame()
    }

    @Composable
    private fun Phone(content: @Composable () -> Unit) {
        Box(Modifier.size(360.dp, 760.dp)) { content() }
    }
}
