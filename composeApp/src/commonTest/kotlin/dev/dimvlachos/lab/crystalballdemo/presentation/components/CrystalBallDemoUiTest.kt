package dev.dimvlachos.lab.crystalballdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState
import dev.dimvlachos.lab.core.presentation.components.crystalball.SlotPhase
import dev.dimvlachos.lab.core.presentation.components.crystalball.Suggestion
import dev.dimvlachos.lab.crystalballdemo.CrystalBallDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class CrystalBallDemoUiTest {
    private fun ComposeUiTest.open(state: DemoState = DemoState()): CrystalBallState {
        // The mist swirls on every frame, so the clock is moved by hand.
        mainClock.autoAdvance = false
        lateinit var ball: CrystalBallState
        setContent {
            ball = rememberCrystalBall()
            Phone { CrystalBallDemo(state, ball, reducedMotion = false) }
        }
        advance(200)
        return ball
    }

    private fun CrystalBallState.shown() =
        slots
            .filter { it.phase == SlotPhase.Shown }
            .mapNotNull { (it.item as? Suggestion.Event)?.item?.title }

    @Test
    fun typingHauntRaisesThreeRowsAfterTheRead() = runComposeUiTest {
        val ball = open()
        onNodeWithTag("search").performTextInput("haunt")
        advance(400)
        assertTrue(ball.slots.all { it.phase == SlotPhase.Empty })
        advance(4_000)
        assertEquals(
            listOf("Haunted hayride", "Haunted house on Route 9", "Haunted history walk"),
            ball.shown(),
        )
    }

    @Test
    fun aSwipeOnTheBallClears() = runComposeUiTest {
        val ball = open()
        onNodeWithTag("search").performTextInput("haunt")
        advance(4_000)
        val d = density.density
        val b = ball.ball
        onRoot().performTouchInput {
            down(Offset(b.x * d, b.y * d))
            for (k in 1..5) moveTo(
                Offset((b.x + k * 13f) * d, (b.y + if (k % 2 == 1) -3f else 3f) * d),
            )
            up()
        }
        advance(300)
        assertEquals("", ball.field.text.toString())
        advance(4_000)
        assertTrue(ball.slots.all { it.phase == SlotPhase.Empty })
        assertTrue(!ball.clearing)
    }

    @Test
    fun tappingARowPicksIt() = runComposeUiTest {
        val ball = open()
        onNodeWithTag("search").performTextInput("hou")
        advance(4_000)
        assertEquals(listOf("Haunted house on Route 9", "Spooky story hour"), ball.shown())
        onNodeWithTag("row0").performClick()
        advance(2_000)
        assertEquals("Haunted house on Route 9", ball.field.text.toString())
        assertTrue(ball.slots[0].picked)
        assertTrue(ball.slots.drop(1).all { it.phase == SlotPhase.Empty })
    }

    @Test
    fun nothingMatchingOffersHintsAndCiderFillsTheQuery() = runComposeUiTest {
        val ball = open()
        onNodeWithTag("search").performTextInput("zz")
        advance(4_000)
        assertEquals(Suggestion.Hints, ball.slots[0].item)
        onNodeWithTag("hint-pumpkin").assertExists()
        onNodeWithTag("hint-ghost").assertExists()
        onNodeWithTag("hint-cider").performClick()
        advance(100)
        assertEquals("cider", ball.field.text.toString())
        advance(4_000)
        assertEquals(listOf("Hot cider tasting", "Cider donuts"), ball.shown())
    }

    // The panel sits over the evenings below it: a tap between its rows or on its foot is the
    // panel's, and the keyboard stays up.
    @Test
    fun aTapOnThePanelsFootKeepsTheFieldFocused() = runComposeUiTest {
        open()
        onNodeWithTag("search").performClick()
        onNodeWithTag("search").assertIsFocused()
        onNodeWithTag("search").performTextInput("haunt")
        advance(4_000)
        val row = onNodeWithTag("row2").fetchSemanticsNode().boundsInRoot
        onRoot().performTouchInput { click(Offset(row.center.x, row.bottom + 20 * density)) }
        advance(300)
        onNodeWithTag("search").assertIsFocused()
    }

    // The card is as tall as the rows showing plus its foot, with the foot at its bottom, both
    // with room for four rows and after the keyboard takes room away and gives it back.
    @Test
    fun thePanelFitsTheRowsShowing() = runComposeUiTest {
        var tall by mutableStateOf(820.dp)
        lateinit var ball: CrystalBallState
        mainClock.autoAdvance = false
        setContent {
            ball = rememberCrystalBall()
            Box(Modifier.size(412.dp, tall)) {
                CrystalBallDemo(DemoState(), ball, reducedMotion = false)
            }
        }
        advance(200)
        onNodeWithTag("search").performTextInput("hou")
        advance(4_000)
        assertEquals(listOf("Haunted house on Route 9", "Spooky story hour"), ball.shown())
        val fit =
            CrystalBallState.PanelPadTop + 2 * CrystalBallState.RowH + CrystalBallState.FooterH

        fun fits(rows: Int) {
            assertEquals(rows, ball.maxRows)
            val d = density.density
            val card = onNodeWithTag("panel").fetchSemanticsNode().boundsInRoot
            val foot = onNodeWithTag("panel-foot").fetchSemanticsNode().boundsInRoot
            assertEquals(fit, card.height / d, .5f, "card at $rows rows")
            assertEquals(card.bottom / d, foot.bottom / d, .5f, "foot at $rows rows")
        }

        fits(4)
        tall = 300.dp
        advance(4_000)
        fits(2)
        tall = 820.dp
        advance(4_000)
        fits(4)
    }

    @Test
    fun theCrossClears() = runComposeUiTest {
        val ball = open()
        onNodeWithTag("search").performTextInput("pie")
        advance(4_000)
        assertEquals(listOf("Pie contest"), ball.shown())
        onNodeWithTag("clear").performClick()
        advance(300)
        assertEquals("", ball.field.text.toString())
        assertTrue(ball.clearing)
        advance(4_000)
        assertTrue(ball.slots.all { it.phase == SlotPhase.Empty })
    }

    @Test
    fun theCrossKeepsTheFieldFocusedSoTypingGoesOn() = runComposeUiTest {
        open()
        onNodeWithTag("search").performClick()
        onNodeWithTag("search").performTextInput("pie")
        advance(4_000)
        onNodeWithTag("clear").performClick()
        advance(600)
        onNodeWithTag("search").assertIsFocused()
    }

    @Test
    fun theKeyboardsSearchActionClearsAndPutsTheKeyboardAway() = runComposeUiTest {
        val ball = open()
        onNodeWithTag("search").performClick()
        onNodeWithTag("search").performTextInput("haunt")
        advance(4_000)
        onNodeWithTag("search").performImeAction()
        advance(300)
        assertEquals("", ball.field.text.toString())
        assertTrue(ball.clearing)
        onNodeWithTag("search").assertIsNotFocused()
    }

    // The script types without focusing the field, so no keyboard comes up over the clip, and it
    // ends as it began: an empty field, unfocused.
    @Test
    fun theScriptTypesWithoutFocusAndEndsEmpty() = runComposeUiTest {
        val state = DemoState()
        lateinit var ball: CrystalBallState
        lateinit var scope: CoroutineScope
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            ball = rememberCrystalBall()
            Phone { CrystalBallDemo(state, ball, reducedMotion = false) }
        }
        advance(200)
        scope.launch {
            for (move in
                listOf(
                    CrystalBallDemos.Field,
                    CrystalBallDemos.Type,
                    CrystalBallDemos.Read,
                    CrystalBallDemos.Sweep,
                    CrystalBallDemos.Settle,
                )) state.tapControl(move)
        }
        var typed = false
        var rose = false
        var cleared = false
        repeat(40) {
            advance(500)
            onNodeWithTag("search").assertIsNotFocused()
            if (ball.field.text.toString() == CrystalBallDemos.Typed) typed = true
            if (ball.shown().size == 3) rose = true
            if (rose && ball.clearing) cleared = true
        }
        assertTrue(typed && rose && cleared, "typed $typed, rose $rose, cleared $cleared")
        assertEquals("", ball.field.text.toString())
        assertTrue(ball.slots.all { it.phase == SlotPhase.Empty })
        assertTrue(!ball.clearing)
    }

    // A real touch takes the demo over: a move the script still had queued does nothing.
    @Test
    fun aRealTouchStopsTheHandForTheRestOfTheRun() = runComposeUiTest {
        val state = DemoState()
        lateinit var ball: CrystalBallState
        lateinit var scope: CoroutineScope
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            ball = rememberCrystalBall()
            Phone { CrystalBallDemo(state, ball, reducedMotion = false) }
        }
        advance(200)
        onRoot().performTouchInput { click(Offset(width / 2f, height * .8f)) }
        advance(100)
        scope.launch { state.tapControl(CrystalBallDemos.Type) }
        advance(4_000)
        assertEquals("", ball.field.text.toString())
    }

    private fun ComposeUiTest.advance(ms: Long) {
        var left = ms
        while (left > 0) {
            mainClock.advanceTimeBy(minOf(100L, left))
            left -= 100
        }
        mainClock.advanceTimeByFrame()
    }

    @Composable
    private fun Phone(content: @Composable () -> Unit) {
        Box(Modifier.size(412.dp, 820.dp)) { content() }
    }
}
