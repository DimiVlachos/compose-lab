package dev.dimvlachos.lab.shipinbottledemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TW
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipPhase
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipSay
import dev.dimvlachos.lab.shipinbottledemo.ShipBottleDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class ShipBottleDemoUiTest {
    // Save offline, a pull of the tag in five sparse moves that the ship follows between them,
    // and Offline to remove it again.
    @Test
    fun saveFromThePillPullTheThreadAndRemoveIt() = runComposeUiTest {
        val ship = ShipBottleState()
        setContent { Phone { ShipBottleDemo(DemoState(), ship, reducedMotion = false) } }
        waitForIdle()
        mainClock.autoAdvance = false
        onAllNodesWithTag("tag").assertCountEquals(0)
        onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        advance(6_000)
        assertEquals(TW, ship.t)
        assertEquals(ShipPhase.InBottle, ship.phase)
        onNodeWithTag("tag").assertExists()
        onNodeWithText("1 saved").assertExists()
        val d = density.density
        val tag = onNodeWithTag("tag")
        var from = Offset.Zero
        tag.performTouchInput {
            from = center
            down(from)
        }
        var last = ship.t
        for (k in 1..5) {
            tag.performTouchInput { moveTo(from + Offset(-14f * k * d, 4f * k * d)) }
            mainClock.advanceTimeBy(32)
            val target = assertNotNull(ship.dragTo)
            assertTrue(
                ship.t > last && ship.t < target,
                "sample $k: ${ship.t} after $last to $target",
            )
            last = ship.t
        }
        tag.performTouchInput { up() }
        advance(4_000)
        assertEquals(TE, ship.t)
        assertTrue(ship.saved)
        onNodeWithText("2 saved").assertExists()
        onNodeWithText("Offline").assertExists()
        onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        advance(6_000)
        assertEquals(ShipPhase.Article, ship.phase)
        onNodeWithText("1 saved").assertExists()
        onNodeWithText("Save offline").assertExists()
    }

    @Test
    fun onALandscapeStageTheBottleStandsInAColumnRightOfTheReader() = runComposeUiTest {
        val ship = ShipBottleState()
        setContent {
            Box(Modifier.size(640.dp, 270.dp)) {
                ShipBottleDemo(DemoState(), ship, reducedMotion = false)
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        val bottle = onNodeWithTag("bottle").getUnclippedBoundsInRoot()
        assertTrue(bottle.left >= 160.dp && bottle.right <= 640.dp, "$bottle")
        assertTrue(bottle.top >= 48.dp && bottle.bottom <= 270.dp, "$bottle")
        val shelf = onNodeWithText("OFFLINE SHELF").getUnclippedBoundsInRoot()
        assertTrue(shelf.left >= 160.dp && shelf.top < bottle.top, "$shelf")
        onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        advance(6_000)
        assertEquals(ShipPhase.InBottle, ship.phase)
        onNodeWithTag("tag").performSemanticsAction(SemanticsActions.OnClick)
        advance(4_000)
        assertTrue(ship.saved)
        onNodeWithText("2 saved").assertExists()
    }

    @Test
    fun aNewRunTakesTheKeptShipBackToAFreshStart() = runComposeUiTest {
        var run by mutableIntStateOf(0)
        var ship: ShipBottleState? = null
        setContent { key(run) { ship = rememberShipBottle() } }
        waitForIdle()
        val kept = assertNotNull(ship)
        kept.tapPill()
        repeat(120) { kept.step(1f / 120f) }
        kept.tapPill()
        repeat(600) { kept.step(1f / 120f) }
        assertEquals(ShipPhase.Article, kept.phase)
        assertEquals(ShipSay.Cancelled, kept.said)
        run++
        waitForIdle()
        assertSame(kept, ship)
        assertEquals(ShipSay.Idle, kept.said)
    }

    @Test
    fun theHintIsReadOnlyWhileItShows() = runComposeUiTest {
        val ship = ShipBottleState()
        setContent { Phone { ShipBottleDemo(DemoState(), ship, reducedMotion = false) } }
        waitForIdle()
        mainClock.autoAdvance = false
        onAllNodesWithText(HintBody, substring = true).assertCountEquals(0)
        onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        advance(6_000)
        assertEquals(ShipPhase.InBottle, ship.phase)
        onNodeWithText(HintBody, substring = true).assertExists()
        onNodeWithTag("tag").performSemanticsAction(SemanticsActions.OnClick)
        advance(4_000)
        assertTrue(ship.saved)
        onAllNodesWithText(HintBody, substring = true).assertCountEquals(0)
    }

    @Test
    fun theScriptSavesPullsRemovesAndTurnsASaveAround() = runComposeUiTest {
        val state = DemoState()
        val ship = ShipBottleState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Phone { ShipBottleDemo(state, ship, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        scope.launch {
            state.tapControl(ShipBottleDemos.Save)
            state.tapControl(ShipBottleDemos.Pull)
        }
        advance(12_000)
        assertTrue(ship.saved, "${ship.t} ${ship.goal}")
        scope.launch {
            state.tapControl(ShipBottleDemos.Remove)
            state.tapControl(ShipBottleDemos.Resave)
            state.tapControl(ShipBottleDemos.Turn)
        }
        var turnedAt = -1f
        var goal = ship.goal
        repeat(18_000 / 16) {
            mainClock.advanceTimeByFrame()
            if (goal == TW && ship.goal == 0f) turnedAt = ship.t
            goal = ship.goal
        }
        assertTrue(turnedAt in 1.8f..2.3f, "$turnedAt")
        assertEquals(ShipPhase.Article, ship.phase)
        assertEquals(ShipSay.Cancelled, ship.said)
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
        Box(Modifier.size(412.dp, 820.dp)) { content() }
    }

    private companion object {
        const val HintBody = "Pull the little tag"
    }
}
