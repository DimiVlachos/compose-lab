package dev.dimvlachos.lab.amberpindemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.amberpindemo.AmberPinDemos
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPhase
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.demo.presentation.screen.DemoScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class AmberPinDemoUiTest {
    @Test
    fun theScriptPinsInAmberThenUnpins() = runComposeUiTest {
        val state = DemoState()
        val amber = AmberPinState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Phone { AmberPinDemo(state, amber, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onAllNodesWithText("Pinned").assertCountEquals(0)
        scope.launch { state.tapControl(AmberPinDemos.Pin) }
        advance(12_000)
        assertEquals(AmberPhase.Pinned, amber.phase)
        assertTrue(amber.pinned)
        onAllNodesWithText("Pinned").assertCountEquals(1)
        val cab =
            onNodeWithTag("amberpin.cab", useUnmergedTree = true).captureToImage().toPixelMap()
        val middle = cab[cab.width / 2, cab.height / 2]
        assertTrue(middle.alpha > .8f && middle.red > middle.blue + .15f, "$middle")
        scope.launch {
            state.tapControl(AmberPinDemos.Tap)
            state.tapControl(AmberPinDemos.Unpin)
        }
        advance(16_000)
        assertEquals(AmberPhase.Idle, amber.phase)
        assertFalse(amber.pinned)
        onAllNodesWithText("Pinned").assertCountEquals(0)
    }

    @Test
    fun aTouchMidPourStopsTheScriptAndDrawsThePourBack() = runComposeUiTest {
        val state = DemoState(replay = true)
        val amber = AmberPinState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Phone { AmberPinDemo(state, amber, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        scope.launch { state.tapControl(AmberPinDemos.Pin) }
        var waited = 0
        while (!(amber.phase == AmberPhase.Flow && amber.cover > .3f) && waited < 8_000) {
            advance(100)
            waited += 100
        }
        assertEquals(AmberPhase.Flow, amber.phase)
        // An empty spot under the day's heading, away from Carol's message.
        onRoot().performTouchInput {
            down(Offset(width * .85f, height * .2f))
            up()
        }
        advance(100)
        assertFalse(state.replay)
        advance(4_000)
        assertEquals(AmberPhase.Idle, amber.phase)
        assertEquals(0f, amber.cover)
        assertFalse(amber.pinned)
        onAllNodesWithText("Pinned").assertCountEquals(0)
    }

    @Test
    fun watchingAgainClosesAMenuTheLastRunLeftOpen() = runComposeUiTest {
        var shown by mutableStateOf(true)
        val taken = mutableListOf<AmberPinState>()
        setContent { if (shown) taken += rememberAmberPin() }
        waitForIdle()
        taken.last().openMenu()
        shown = false
        waitForIdle()
        shown = true
        waitForIdle()
        assertSame(taken.first(), taken.last())
        assertFalse(taken.last().menuOpen)
    }

    @Test
    fun aQuickTapOnTheMessageMidPourDrawsThePourBack() = runComposeUiTest {
        val amber = pourWithTheScript()
        onNodeWithTag("amberpin.message").performTouchInput {
            down(center)
            up()
        }
        advance(4_000)
        assertEquals(AmberPhase.Idle, amber.phase)
        assertEquals(0f, amber.cover)
        assertFalse(amber.pinned)
    }

    @Test
    fun aHoldOnTheMessageMidPourCarriesThePourOn() = runComposeUiTest {
        val amber = pourWithTheScript()
        onNodeWithTag("amberpin.message").performTouchInput { down(center) }
        advance(AmberPinState.TapMs.toLong() + 200)
        onNodeWithTag("amberpin.message").performTouchInput { up() }
        advance(8_000)
        assertEquals(AmberPhase.Pinned, amber.phase)
        assertTrue(amber.pinned)
    }

    private fun ComposeUiTest.pourWithTheScript(): AmberPinState {
        val state = DemoState(replay = true)
        val amber = AmberPinState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Phone { AmberPinDemo(state, amber, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        scope.launch { state.tapControl(AmberPinDemos.Pin) }
        var waited = 0
        while (!(amber.phase == AmberPhase.Flow && amber.cover > .3f) && waited < 8_000) {
            advance(100)
            waited += 100
        }
        assertEquals(AmberPhase.Flow, amber.phase)
        return amber
    }

    @Test fun aTouchEarlyInTheWatchedPourDrawsItBack() = touchTheWatchedPourAt(.3f)

    @Test fun aTouchLateInTheWatchedPourDrawsItBack() = touchTheWatchedPourAt(.8f)

    @Test
    fun aHoldOnTheMessageInTheWatchedPourCarriesItOn() = runComposeUiTest {
        val amber = watchUntilThePour(.4f)
        onNodeWithTag("amberpin.message").performTouchInput { down(center) }
        advance(AmberPinState.TapMs.toLong() + 400)
        onNodeWithTag("amberpin.message").performTouchInput { up() }
        advance(8_000)
        assertEquals(AmberPhase.Pinned, amber.phase)
        assertTrue(amber.pinned)
    }

    private fun touchTheWatchedPourAt(cover: Float) = runComposeUiTest {
        watchUntilThePour(cover).let { amber ->
            onNodeWithText("Lake weekend").performTouchInput {
                down(center)
                up()
            }
            advance(100)
            onNodeWithText("Watch").assertExists()
            advance(4_000)
            assertEquals(AmberPhase.Idle, amber.phase)
            assertEquals(0f, amber.cover)
            assertFalse(amber.pinned)
            onAllNodesWithText("Pinned").assertCountEquals(0)
        }
    }

    private fun ComposeUiTest.watchUntilThePour(cover: Float): AmberPinState {
        val amber = AmberPinState()
        val real = AmberPinDemos.all.single()
        val demo =
            Demo(
                real.id,
                real.title,
                real.script,
                real.description,
                real.icon,
                real.tags,
                tall = true,
            ) {
                AmberPinDemo(it, amber, reducedMotion = false)
            }
        setContent {
            LabTheme { Phone { DemoScreen(demo, record = false, label = null, onBack = {}) } }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithText("Watch").performClick()
        var waited = 0
        while (!(amber.phase == AmberPhase.Flow && amber.cover > cover) && waited < 10_000) {
            advance(50)
            waited += 50
        }
        assertEquals(AmberPhase.Flow, amber.phase)
        return amber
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
