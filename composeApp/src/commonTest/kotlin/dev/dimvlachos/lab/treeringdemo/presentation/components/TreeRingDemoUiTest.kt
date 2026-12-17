package dev.dimvlachos.lab.treeringdemo.presentation.components

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingPhase
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingState
import dev.dimvlachos.lab.treeringdemo.TreeRingConversation
import dev.dimvlachos.lab.treeringdemo.TreeRingDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class TreeRingDemoUiTest {
    @Test
    fun closingTheSliceWithoutATouchStillEndsTheTour() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = DemoState(replay = true)
        val rings = TreeRingState(TreeRingConversation.months)
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            TreeRingDemo(state, rings, reducedMotion = true)
        }
        mainClock.advanceTimeBy(200)
        scope.launch { state.tapControl(TreeRingDemos.Calendar) }
        mainClock.advanceTimeBy(4_000)
        assertEquals(TreeRingPhase.Slice, rings.phase)
        onNodeWithContentDescription("Back").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(1_000)
        assertEquals(TreeRingPhase.Chat, rings.phase)
        assertFalse(state.replay)
        scope.launch { state.tapControl(TreeRingDemos.Reopen) }
        mainClock.advanceTimeBy(6_000)
        assertEquals(TreeRingPhase.Chat, rings.phase)
    }
}
