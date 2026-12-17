package dev.dimvlachos.lab.watermarkdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.watermark.MessageStyle
import dev.dimvlachos.lab.core.presentation.components.watermark.PadX
import dev.dimvlachos.lab.core.presentation.components.watermark.PadY
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkState
import dev.dimvlachos.lab.core.presentation.components.watermark.watermarkInk
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.watermark_message
import dev.dimvlachos.lab.watermarkdemo.WatermarkDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalTestApi::class)
class WatermarkDemoUiTest {
    private val info =
        "Message info. Sent 9:41 AM. Delivered 9:41 AM. Read by Maya at 9:43 AM. End-to-end " +
            "encrypted."

    @Test
    fun theScriptLiftsTheMessageIntoTheLightAndHandsItBack() = runComposeUiTest {
        val state = DemoState()
        lateinit var message: WatermarkState
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            message = remember { WatermarkState() }
            Phone { WatermarkDemo(state, message, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        scope.launch {
            state.tapControl(WatermarkDemos.Lift)
            state.tapControl(WatermarkDemos.Lower)
            state.resetFeed()
        }
        advance(7_000)
        assertEquals(1f, message.t)
        assertEquals(1f, message.target)
        onNode(hasContentDescription(info)).assertExists()
        advance(12_000)
        assertEquals(0f, message.t)
        assertEquals(0f, message.target)
        assertEquals(false, message.pressing || message.lowering)
    }

    // Watch with the sheet up: the reset lowers it with the normal tween, not in a frame.
    @Test
    fun theResetLowersASheetLeftUp() = runComposeUiTest {
        val state = DemoState()
        lateinit var message: WatermarkState
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            message = remember { WatermarkState() }
            Phone { WatermarkDemo(state, message, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        message.show()
        advance(2_000)
        assertEquals(1f, message.t)
        scope.launch { state.resetFeed() }
        mainClock.advanceTimeBy(100)
        assertEquals(0f, message.target)
        assertTrue(message.t > 0f, "${message.t}")
        advance(2_000)
        assertEquals(0f, message.t)
    }

    // At twice the font size the message wraps at the width it has, and the paper's ink is laid out
    // with the same breaks, so the lift starts with no jump.
    @Test
    fun atTwiceTheFontSizeTheMessageWrapsAndThePaperInkMatchesIt() = runComposeUiTest {
        lateinit var message: WatermarkState
        lateinit var measurer: TextMeasurer
        lateinit var text: String
        var density = 1f
        setContent {
            density = LocalDensity.current.density
            val large = Density(density, 2f)
            CompositionLocalProvider(LocalDensity provides large) {
                measurer = TextMeasurer(LocalFontFamilyResolver.current, large, LayoutDirection.Ltr)
                text = stringResource(Res.string.watermark_message)
                message = remember { WatermarkState() }
                Phone { WatermarkDemo(DemoState(), message, reducedMotion = false) }
            }
        }
        waitForIdle()
        val g = message.geometry
        assertTrue(g.bubbleH > 4 * 40f + 2 * PadY + 1f, "the bubble is ${g.bubbleH} dp tall")
        assertTrue(g.slotX >= 0f && g.slotX + g.bubbleW <= 412f, "${g.slotX} + ${g.bubbleW}")
        val ink = watermarkInk(measurer, text, MessageStyle, g.bubbleW, PadX, density, 2f)
        assertEquals(g.bubbleH, ink.size.height / density + 2 * PadY, 1f)
        assertTrue(ink.size.width / density <= g.bubbleW - 2 * PadX + .5f, "${ink.size.width}")
    }

    @Test
    fun withReducedMotionTheResetLowersASheetLeftUp() = runComposeUiTest {
        val state = DemoState()
        lateinit var message: WatermarkState
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            message = remember { WatermarkState() }
            Phone { WatermarkDemo(state, message, reducedMotion = true) }
        }
        waitForIdle()
        message.show()
        waitForIdle()
        assertEquals(1f, message.t)
        scope.launch { state.resetFeed() }
        waitForIdle()
        assertEquals(0f, message.t)
        assertEquals(0f, message.target)
    }

    // Lifting is by holding only: a drag that starts on the message scrolls the chat and lifts
    // nothing, however long it is held after.
    @Test
    fun aDragOnTheMessageScrollsTheChatAndAHoldLiftsIt() = runComposeUiTest {
        lateinit var message: WatermarkState
        setContent {
            message = remember { WatermarkState() }
            Short { WatermarkDemo(DemoState(), message, reducedMotion = false) }
        }
        waitForIdle()
        onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, -10_000f)
        }
        waitForIdle()
        val top = message.geometry.slotY
        mainClock.autoAdvance = false
        val bubble = onNode(hasContentDescription("Yes! I booked", substring = true))
        bubble.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -8.dp.toPx())) }
        }
        advance(600)
        bubble.performTouchInput { up() }
        advance(500)
        assertEquals(0f, message.t)
        assertEquals(0f, message.target)
        val slot = message.geometry.slotY
        assertTrue(slot < top - 20f, "the slot went from $top to $slot")
        bubble.performTouchInput { down(center) }
        advance(600)
        bubble.performTouchInput { up() }
        advance(100)
        assertEquals(1f, message.target)
    }

    // Escape lowers the sheet and is spent there, so nothing behind the demo takes it as a back.
    @Test
    fun escapeLowersTheSheetAndGoesNoFurther() = runComposeUiTest {
        lateinit var message: WatermarkState
        var escapes = 0
        setContent {
            message = remember { WatermarkState() }
            Box(
                Modifier.onKeyEvent {
                    if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) escapes++
                    false
                },
            ) {
                Phone { WatermarkDemo(DemoState(), message, reducedMotion = false) }
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onRoot().performKeyInput { pressKey(Key.Enter) }
        advance(100)
        assertEquals(1f, message.target)
        onRoot().performKeyInput { pressKey(Key.Escape) }
        advance(100)
        assertEquals(0f, message.target)
        assertEquals(0, escapes)
    }

    // The reset hands the chat back as it started: scrolled to the bottom, with no hint showing,
    // so the next run's finger finds the message where it is drawn.
    @Test
    fun theResetScrollsTheChatBackDownAndClearsTheHint() = runComposeUiTest {
        val state = DemoState()
        lateinit var message: WatermarkState
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            message = remember { WatermarkState() }
            Short { WatermarkDemo(state, message, reducedMotion = false) }
        }
        waitForIdle()
        val bottom = message.geometry.slotY
        onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, -10_000f)
        }
        waitForIdle()
        assertTrue(message.geometry.slotY > bottom + 20f, "${message.geometry.slotY} after $bottom")
        mainClock.autoAdvance = false
        message.showHint()
        scope.launch { state.resetFeed() }
        advance(500)
        assertFalse(message.hint)
        assertEquals(bottom, message.geometry.slotY, .5f)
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

    // A landscape-short stage, where the chat is taller than its room and scrolls.
    @Composable
    private fun Short(content: @Composable () -> Unit) {
        Box(Modifier.size(412.dp, 360.dp)) { content() }
    }
}
