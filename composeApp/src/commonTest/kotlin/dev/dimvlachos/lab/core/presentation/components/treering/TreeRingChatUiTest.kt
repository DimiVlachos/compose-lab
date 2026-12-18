package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.ui.TreeRingScreenColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TreeRingChatUiTest {
    private val months = List(3) { MonthRing(2025, it + 1, 6 + it * 4, 0, Color.Gray) }
    private val messages =
        List(18) {
            ChatMessage(it, 2025, it / 6 + 1, fromMe = it % 2 == 1, "Message number $it, all set")
        }
    private val names = months.map { "Month ${it.month}" }
    private val text = text(listOf("a", "b", "c"), listOf("d", "e", "f", "g"))

    private fun text(hint: List<String>, hintWide: List<String>) =
        TreeRingText(
            contact = "Riley Brooks",
            initial = "R",
            active = "Active now",
            back = "Back",
            calendar = "Jump to date",
            message = "Message",
            hint = hint,
            hintWide = hintWide,
            monthName = names,
            monthStats = names,
            monthStatsHere = names,
            ringButton = names,
            previewWho = names,
            opened = names,
            jumped = names,
        )

    private val colors = TreeRingScreenColors.Light

    private fun ComposeUiTest.chat(
        state: TreeRingState,
        w: Int = 360,
        h: Int = 744,
        text: TreeRingText = this@TreeRingChatUiTest.text,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.size(w.dp, h.dp).testTag("stage")) {
                    TreeRingChat(state, messages, text, colors, SilentSoundPlayer)
                }
            }
        }
        repeat(4) { mainClock.advanceTimeByFrame() }
    }

    private fun ComposeUiTest.colorAt(x: Float, y: Float): Color =
        onNodeWithTag("stage").captureToImage().toPixelMap()[x.toInt(), y.toInt()]

    private fun near(a: Color, b: Color) =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < .06f

    @Test
    fun theBubblesStayOnScreenOnTheFrameTheCurlTakesThemOver() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state)
        val mine = state.bubbles().last { messages[it.id].fromMe }
        val x = mine.x + 3f
        val y = mine.y + mine.h / 2
        assertTrue(near(colors.me, colorAt(x, y)), "drawn by the chat")
        runOnIdle { state.calendar() }
        mainClock.advanceTimeByFrame()
        assertEquals(0f, state.p)
        assertTrue(state.flock.any { it.id == mine.id })
        assertTrue(near(colors.me, colorAt(x, y)), "drawn by the curl: ${colorAt(x, y)}")
    }

    private fun ComposeUiTest.open(state: TreeRingState) {
        runOnIdle { state.calendar() }
        repeat(240) { mainClock.advanceTimeByFrame() }
        assertEquals(TreeRingPhase.Slice, state.phase)
    }

    private fun ComposeUiTest.assertSliceOverTheBars(w: Int, h: Int) {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, w, h)
        open(state)
        waitUntil {
            mainClock.advanceTimeByFrame()
            state.wood != null
        }
        mainClock.advanceTimeByFrame()
        val s = state.slice!!
        val area = w - state.chatW
        assertEquals(.42f * min(area, h.toFloat()), s.r, 1e-3f)
        assertTrue(s.cx - s.r >= state.chatW && s.cx + s.r <= w, "x ${s.cx - s.r}..${s.cx + s.r}")
        assertTrue(s.cy - s.r >= 0f && s.cy + s.r <= h, "y ${s.cy - s.r}..${s.cy + s.r}")
        val top = state.chatTop
        val bottom = state.chatTop + state.chatH
        assertTrue(s.cy - s.r < top && s.cy + s.r > bottom, "over both bars")
        val onTopBar = colorAt(s.cx, (s.cy - s.r + top) / 2)
        assertTrue(!near(colors.background, onTopBar), "drawn over the top bar: $onTopBar")
        val onComposer = colorAt(s.cx, (s.cy + s.r + bottom) / 2)
        assertTrue(!near(colors.background, onComposer), "drawn over the composer: $onComposer")
    }

    @Test
    fun onAWideStageTheSliceIsDrawnOverTheBars() = runComposeUiTest {
        assertSliceOverTheBars(800, 400)
    }

    @Test
    fun onAShortLandscapePhoneTheSliceIsDrawnOverTheBars() = runComposeUiTest {
        assertSliceOverTheBars(640, 270)
    }

    @Test
    fun onAWideStageARingOverTheTopBarTakesATap() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, 640, 270)
        open(state)
        val s = state.slice!!
        val y = s.cy - s.r + 4f
        assertTrue(y < state.chatTop)
        val m = s.hitMonth(s.cx, y)
        assertTrue(m >= 0, "ring $m")
        onNodeWithTag("stage").performTouchInput { click(Offset(s.cx, y)) }
        mainClock.advanceTimeByFrame()
        assertEquals(TreeRingPhase.Ungrowing, state.phase)
        assertEquals(m, state.dest)
    }

    @Test
    fun onAWideStageATapOnTheTopBarOutsideTheSliceClosesIt() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, 640, 270)
        open(state)
        val s = state.slice!!
        val x = s.cx - s.r - 20f
        val y = state.chatTop / 2
        assertEquals(-1, s.hitMonth(x, y))
        onNodeWithTag("stage").performTouchInput { click(Offset(x, y)) }
        mainClock.advanceTimeByFrame()
        assertEquals(TreeRingPhase.Ungrowing, state.phase)
        assertEquals(state.entry, state.dest)
    }

    @Test
    fun onAWideStageTheExitScrollGlidesAndItsBubblesStayOutOfTheChat() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, 800, 400)
        open(state)
        assertEquals(2, state.entry)
        val frames = mutableListOf(runOnIdle { state.bubbles().associate { it.id to it.y } })
        runOnIdle { state.jumpTo(0) }
        val away = mutableListOf<Set<Int>>()
        var target = emptySet<Int>()
        while (state.phase != TreeRingPhase.Chat && frames.size < 400) {
            mainClock.advanceTimeByFrame()
            runOnIdle {
                if (state.phase != TreeRingPhase.Chat) {
                    frames += state.bubbles().associate { it.id to it.y }
                    away += messages.map { it.id }.filterNot { state.inChat(it) }.toSet()
                    target = state.flock.map { it.id }.toSet()
                }
            }
        }
        assertEquals(TreeRingPhase.Chat, state.phase)
        assertTrue(frames.first().keys.intersect(frames.last().keys).isEmpty(), "a long way")
        assertTrue(target.isNotEmpty() && target.all { messages[it].month == 1 }, "$target")
        frames.zipWithNext().forEachIndexed { i, (a, b) ->
            val shared = a.keys.intersect(b.keys)
            assertTrue(shared.isNotEmpty(), "frame $i cuts")
            for (id in shared) assertTrue(abs(a.getValue(id) - b.getValue(id)) <= 60f, "frame $i")
        }
        away.forEachIndexed { i, out -> assertTrue(out.containsAll(target), "frame $i: $out") }
    }

    private val hint =
        listOf(
            "Drag across the rings · tap one to jump",
            "Tap outside or ‹ to go back",
            "Two years with Riley, one ring per month",
        )

    private val hintWide =
        listOf("Drag the rings", "Tap one to jump", "Tap outside to exit", "One ring per month")

    private fun ComposeUiTest.boxOf(text: String): Rect {
        val b = onNodeWithText(text).getBoundsInRoot()
        return Rect(b.left.value, b.top.value, b.right.value, b.bottom.value)
    }

    private fun ComposeUiTest.assertBesideTheSlice(w: Int, h: Int) {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, w, h, text(hint, hintWide))
        open(state)
        val s = state.slice!!
        for (line in hint) onNodeWithText(line).assertDoesNotExist()
        val boxes = (hintWide + messages[12].text).map { boxOf(it) }
        for (box in boxes) {
            assertTrue(box.width > 0f && box.height > 0f, "shown: $box")
            assertTrue(
                box.left >= state.chatW && box.right <= w && box.top >= 0f && box.bottom <= h,
                "on the stage right of the chat: $box",
            )
            assertTrue(box.right <= s.cx - s.r || box.left >= s.cx + s.r, "beside the slice: $box")
        }
        val block =
            boxes.dropLast(1).reduce { a, b ->
                Rect(
                    min(a.left, b.left),
                    min(a.top, b.top),
                    max(a.right, b.right),
                    max(a.bottom, b.bottom),
                )
            }
        assertTrue(
            block.left >= state.chatW && block.right <= w && block.top >= 0f && block.bottom <= h,
            "the hint block on the stage: $block",
        )
    }

    @Test
    fun inPortraitTheHintKeepsItsLongText() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, text = text(hint, hintWide))
        open(state)
        for (line in hint) assertTrue(boxOf(line).height > 0f, "shown: $line")
        for (line in hintWide) onNodeWithText(line).assertDoesNotExist()
    }

    @Test
    fun onAWideStageThePreviewAndHintSitBesideTheSlice() = runComposeUiTest {
        assertBesideTheSlice(914, 317)
    }

    @Test
    fun onAShortLandscapePhoneThePreviewAndHintStayOnScreen() = runComposeUiTest {
        assertBesideTheSlice(891, 270)
    }

    private fun Color.luminance() = red + green + blue

    @Test
    fun onAWideStageTheBarsDimUnderTheSliceAndItsButtonsStillTakeTaps() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state, 914, 317)
        val x = state.chatW + 10f
        val bar = colorAt(x, 5f)
        val composer = colorAt(x, 312f)
        open(state)
        assertTrue(colorAt(x, 5f).luminance() < bar.luminance() - .1f, "top bar dimmed")
        assertTrue(colorAt(x, 312f).luminance() < composer.luminance() - .1f, "composer dimmed")
        onNodeWithContentDescription(text.calendar).performClick()
        mainClock.advanceTimeByFrame()
        assertEquals(TreeRingPhase.Ungrowing, state.phase)
        repeat(240) { mainClock.advanceTimeByFrame() }
        assertEquals(TreeRingPhase.Chat, state.phase)
        assertTrue(near(bar, colorAt(x, 5f)), "undimmed again")
    }

    @Test
    fun inPortraitTheBarsAreNotDimmed() = runComposeUiTest {
        mainClock.autoAdvance = false
        val state = TreeRingState(months)
        chat(state)
        val bar = colorAt(5f, 5f)
        open(state)
        assertTrue(near(bar, colorAt(5f, 5f)), "${colorAt(5f, 5f)}")
    }
}
