package dev.dimvlachos.lab.shadowsculpturedemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.LaunchPhase
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureState
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline
import dev.dimvlachos.lab.shadowsculpturedemo.ShadowSculptureDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class ShadowSculptureDemoUiTest {
    @Test
    fun theScriptPlaysThroughAndEndsOnTheHomeScreen() = runComposeUiTest {
        val state = DemoState()
        val launch = ShadowSculptureState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Phone { ShadowSculptureDemo(state, launch, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        assertEquals(LaunchPhase.Home, launch.phase)
        scope.launch {
            state.tapControl(ShadowSculptureDemos.Open)
            state.tapControl(ShadowSculptureDemos.Lamp)
            state.tapControl(ShadowSculptureDemos.Land)
            state.tapControl(ShadowSculptureDemos.Home)
        }
        var said = ""
        var announced = 0
        var gripped = false
        var peeked = false
        var lowest = Float.MAX_VALUE
        var t = 0L
        while (t < 34_000L) {
            mainClock.advanceTimeBy(50L)
            t += 50L
            if (launch.dragging) gripped = true
            if (launch.tau >= ShadowSculptureTimeline.End - .01f && t > 15_000L) peeked = true
            if (peeked && launch.scrubbing) lowest = minOf(lowest, launch.tau)
            val now = liveRegion()
            if (now != said && now == "Porchlight is ready") announced++
            said = now
        }
        mainClock.advanceTimeByFrame()
        assertTrue(gripped, "the script pulls the lamp")
        assertTrue(lowest < ShadowSculptureTimeline.End, "the script scrubs toward home")
        assertEquals(LaunchPhase.Home, launch.phase)
        assertEquals(1, announced)
        onNodeWithTag("openPorchlight").assertExists()
    }

    @Test
    fun theIconOpensTheAppAndTheIndicatorSendsItHome() = runComposeUiTest {
        val launch = ShadowSculptureState()
        setContent { Phone { ShadowSculptureDemo(DemoState(), launch, reducedMotion = false) } }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("openPorchlight").performClickAction()
        advance(14_000L)
        assertEquals(LaunchPhase.Ready, launch.phase)
        onNodeWithTag("goHome").performClickAction()
        advance(8_000L)
        assertEquals(LaunchPhase.Home, launch.phase)
    }

    @Test
    fun withReducedMotionFocusGoesToTheHomeBarAndBackToTheIcon() = runComposeUiTest {
        val launch = ShadowSculptureState()
        setContent { Phone { ShadowSculptureDemo(DemoState(), launch, reducedMotion = true) } }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("openPorchlight").requestFocus()
        onNodeWithTag("openPorchlight").performKeyInput { pressKey(Key.Enter) }
        advance(3_000L)
        assertEquals(LaunchPhase.Ready, launch.phase)
        onNodeWithTag("goHome").assertIsFocused()
        onNodeWithTag("goHome").performKeyInput { pressKey(Key.Enter) }
        advance(2_000L)
        assertEquals(LaunchPhase.Home, launch.phase)
        onNodeWithTag("openPorchlight").assertIsFocused()
    }

    private fun ComposeUiTest.liveRegion(): String =
        onAllNodesLive()
            .mapNotNull {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            }
            .firstOrNull() ?: ""

    private fun ComposeUiTest.onAllNodesLive() =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNodes()

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClickAction() =
        performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    private fun ComposeUiTest.advance(ms: Long) {
        var left = ms
        while (left > 0) {
            mainClock.advanceTimeBy(minOf(500L, left))
            left -= 500
        }
        mainClock.advanceTimeByFrame()
    }

    @Test
    fun onALandscapeStageTheLogoLocksInAPhoneSizedSceneScaledToFit() = runComposeUiTest {
        val launch = ShadowSculptureState()
        setContent {
            Box(Modifier.size(844.dp, 390.dp)) { ShadowSculptureDemo(DemoState(), launch) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("openPorchlight").performClickAction()
        advance(4_500L)
        assertEquals(LaunchPhase.LogoLocked, launch.phase)
        val scene = assertNotNull(launch.scene)
        assertEquals(360f, scene.width)
        assertEquals(744f, scene.height)
        for (p in scene.pieces) assertTrue(p.slot.left >= -.5f && p.slot.right <= 360.5f, p.id)
        val bar = onNodeWithTag("goHome").fetchSemanticsNode().size.width
        assertEquals(180f * 390f / 744f * density.density, bar.toFloat(), 1f)
    }

    @Composable
    private fun Phone(content: @Composable () -> Unit) {
        Box(Modifier.size(360.dp, 744.dp)) { content() }
    }
}
