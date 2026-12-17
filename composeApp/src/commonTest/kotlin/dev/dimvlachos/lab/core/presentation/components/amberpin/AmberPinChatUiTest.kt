package dev.dimvlachos.lab.core.presentation.components.amberpin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AmberPinChatUiTest {
    @Test
    fun aDragWhileTheChatScrollsToTheMessageTakesTheScrollOver() = runComposeUiTest {
        val amber = AmberPinState()
        setContent { Chat(amber, heightDp = 420) }
        waitForIdle()
        onNodeWithTag("amberpin.chat").performTouchInput { swipeDown() }
        waitForIdle()
        mainClock.autoAdvance = false
        amber.showMessage()
        assertTrue(amber.scrolling)
        onNodeWithTag("amberpin.chat").performTouchInput {
            down(Offset(width * .9f, height * .3f))
            repeat(6) { moveBy(Offset(0f, -8f)) }
        }
        advance(50)
        assertFalse(amber.scrolling)
        onNodeWithTag("amberpin.chat").performTouchInput { up() }
    }

    @Test
    fun aPressThatScrollsTheChatNeverOpensTheMenu() = runComposeUiTest {
        val amber = AmberPinState()
        setContent { TightSlop { Chat(amber, heightDp = 500) } }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("amberpin.message").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 4f)) }
        }
        advance(2_000)
        assertFalse(amber.menuOpen)
        assertEquals(AmberPhase.Idle, amber.phase)
        onNodeWithTag("amberpin.message").performTouchInput { up() }
        advance(500)
        assertFalse(amber.pinned)
    }

    @Test
    fun escapeClosesTheMenuAndGivesFocusBackToTheMessage() = runComposeUiTest {
        val amber = AmberPinState()
        setContent { Chat(amber, heightDp = 820) }
        waitForIdle()
        val message = onNodeWithTag("amberpin.message")
        message.performSemanticsAction(SemanticsActions.RequestFocus)
        message.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertTrue(amber.menuOpen)
        onNodeWithTag("amberpin.pin").assertIsFocused()
        onNodeWithTag("amberpin.pin").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertFalse(amber.menuOpen)
        message.assertIsFocused()
    }

    @Test
    fun aThemeChangeWhilePinnedRemakesTheCabochonInTheNewTheme() {
        val reference = cabochon(startDark = true, endDark = true)
        val switched = cabochon(startDark = false, endDark = true)
        val light = cabochon(startDark = false, endDark = false)
        assertTrue(differs(reference, light), "the themes look alike")
        assertFalse(differs(reference, switched), "the cabochon kept the old theme")
    }

    private fun cabochon(startDark: Boolean, endDark: Boolean): PixelMap {
        lateinit var map: PixelMap
        runComposeUiTest {
            val amber = AmberPinState()
            amber.reducedMotion = true
            var dark by mutableStateOf(startDark)
            setContent { LabTheme(darkTheme = dark) { Chat(amber, heightDp = 820) } }
            waitForIdle()
            amber.pin()
            waitForIdle()
            dark = endDark
            waitForIdle()
            map =
                onNodeWithTag("amberpin.cab", useUnmergedTree = true).captureToImage().toPixelMap()
        }
        return map
    }

    private fun differs(a: PixelMap, b: PixelMap): Boolean {
        var most = 0f
        for (y in 0 until a.height) for (x in 0 until a.width) {
            val p = a[x, y]
            val q = b[x, y]
            most = maxOf(most, abs(p.red - q.red), abs(p.green - q.green), abs(p.blue - q.blue))
        }
        return most > .04f
    }

    @Test
    fun holdingTheMessagePinsItThenATapOnTheBarGlowsItAndAHoldUnpinsIt() = runComposeUiTest {
        val amber = AmberPinState()
        setContent { Chat(amber, heightDp = 820) }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("amberpin.message").performTouchInput { down(center) }
        advance(AmberPinState.PourAtMs.toLong() + 150)
        onNodeWithTag("amberpin.message").performTouchInput { up() }
        advance(9_000)
        assertEquals(AmberPhase.Pinned, amber.phase)
        onNodeWithText("Pinned").assertExists()
        onNodeWithTag("amberpin.bar").performTouchInput {
            down(center)
            up()
        }
        advance(1_000)
        assertTrue(amber.glowing)
        advance(2_000)
        onNodeWithTag("amberpin.bar").performTouchInput { down(center) }
        advance(AmberPinState.WarmAtMs.toLong() + 150)
        assertEquals(AmberPhase.Descend, amber.phase)
        onNodeWithTag("amberpin.bar").performTouchInput { up() }
        advance(6_000)
        assertEquals(AmberPhase.Idle, amber.phase)
        assertFalse(amber.pinned)
    }

    @Test
    fun theKeyboardOpensTheMenuGoesToTheMessageAndUnpins() = runComposeUiTest {
        val amber = AmberPinState()
        amber.reducedMotion = true
        setContent { Chat(amber, heightDp = 820) }
        waitForIdle()
        onNodeWithTag("amberpin.message").performSemanticsAction(SemanticsActions.RequestFocus)
        onNodeWithTag("amberpin.message").performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertTrue(amber.menuOpen)
        onNodeWithTag("amberpin.pin").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertTrue(amber.pinned)
        val bar = onNodeWithTag("amberpin.bar")
        bar.performSemanticsAction(SemanticsActions.RequestFocus)
        mainClock.autoAdvance = false
        bar.performKeyInput { pressKey(Key.Enter) }
        advance(200)
        assertTrue(amber.glowing)
        mainClock.autoAdvance = true
        bar.performKeyInput { pressKey(Key.Delete) }
        waitForIdle()
        assertFalse(amber.pinned)
    }

    @Test
    fun talkBackPinsAndUnpinsThroughTheirActions() = runComposeUiTest {
        val amber = AmberPinState()
        amber.reducedMotion = true
        setContent { Chat(amber, heightDp = 820) }
        waitForIdle()
        val message = onNodeWithTag("amberpin.message")
        message.performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertTrue(amber.menuOpen)
        customAction("amberpin.message", "Pin")
        waitForIdle()
        assertTrue(amber.pinned)
        assertFalse(amber.menuOpen)
        customAction("amberpin.bar", "Unpin")
        waitForIdle()
        assertFalse(amber.pinned)
    }

    private fun ComposeUiTest.customAction(tag: String, label: String) {
        val actions = onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnIdle { actions.single { it.label == label }.action() }
    }

    private fun ComposeUiTest.advance(ms: Long) {
        var left = ms
        while (left > 0) {
            mainClock.advanceTimeBy(minOf(16L, left))
            left -= 16
        }
    }

    // A slop well under the press's own, so the chat follows the finger before the press can tell.
    @Composable
    private fun TightSlop(content: @Composable () -> Unit) {
        val base = LocalViewConfiguration.current
        val tight =
            object : ViewConfiguration by base {
                override val touchSlop = 2f
            }
        CompositionLocalProvider(LocalViewConfiguration provides tight, content = content)
    }

    @Composable
    private fun Chat(amber: AmberPinState, heightDp: Int) {
        Box(Modifier.size(412.dp, heightDp.dp)) {
            AmberPinChat(
                amber,
                AmberPinLayout(),
                rememberSoundPlayer(AmberPinSounds),
                Modifier.fillMaxSize(),
            )
        }
    }
}
