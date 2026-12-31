package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

private val Upright = DpSize(400.dp, 760.dp)
private const val Hint = "Slide down the leaf, or tap a vein"

@OptIn(ExperimentalTestApi::class)
class LeafVeinsArticleUiTest {
    private class Held : CoroutineDispatcher() {
        private val waiting = mutableListOf<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }

        fun run() {
            while (waiting.isNotEmpty()) waiting.removeAt(0).run()
        }
    }

    private class Shown {
        val state = LeafVeinsState()
        var size by mutableStateOf(Upright)
        var outerBacks = 0
        var touches = 0
        val events = mutableListOf<LeafVeinsEvent>()
    }

    private fun ComposeUiTest.article(
        size: DpSize = Upright,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        painting: CoroutineContext = EmptyCoroutineContext,
        back: DirectNavigationEventInput? = null,
    ): Shown {
        val shown = Shown()
        shown.size = size
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                back?.let { owner.navigationEventDispatcher.addInput(it) }
                onDispose { back?.let { owner.navigationEventDispatcher.removeInput(it) } }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalPixelShaders provides false,
                LocalDensity provides Density(1f, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    onBackCompleted = { shown.outerBacks++ },
                )
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(shown.size)) {
                        LeafVeinsArticle(
                            SeedArticle,
                            shown.state,
                            painting = painting,
                            onTouch = { shown.touches++ },
                            onEvent = { shown.events += it },
                        )
                    }
                }
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        advance(1_000)
        return shown
    }

    private fun ComposeUiTest.advance(ms: Long) {
        mainClock.advanceTimeBy(ms)
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performClick()
        advance(4_000)
    }

    private fun ComposeUiTest.pinch(from: Float, to: Float) {
        val middle = Offset(200f, 380f)
        fun at(apart: Float, side: Int) = middle + Offset(0f, side * apart / 2f)
        val stage = onNodeWithTag(LeafStageTag)
        stage.performTouchInput {
            down(1, at(from, -1))
            down(2, at(from, 1))
        }
        for (step in 1..20) {
            val apart = from + (to - from) * step / 20f
            stage.performTouchInput {
                updatePointerTo(1, at(apart, -1))
                updatePointerTo(2, at(apart, 1))
                move()
            }
            advance(32)
        }
        stage.performTouchInput {
            up(1)
            up(2)
        }
        advance(4_000)
    }

    private fun ComposeUiTest.said(): String =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ContentDescription)
            ?.firstOrNull()
            .orEmpty()

    private fun veinLabels(state: LeafVeinsState) =
        SeedArticle.sections.mapIndexed { i, section ->
            val read = (state.read[i] * 100).toInt()
            "${section.heading}, section ${i + 1} of 6, $read% read"
        }

    @Test
    fun theArticleIsReadableText() = runComposeUiTest {
        article()
        onNodeWithText("Fernhill Almanac").assertExists()
        for (section in SeedArticle.sections) {
            onNodeWithText(section.heading).assertExists()
            for (paragraph in section.paragraphs) onNodeWithText(paragraph).assertExists()
        }
        onNodeWithText("34% read").assertExists()
        onNodeWithText("7 min left").assertExists()
        onNodeWithContentDescription("Outline").assertExists()
    }

    @Test
    fun aPinchOpensTheLeafAndASpreadClosesIt() = runComposeUiTest {
        val shown = article()
        pinch(from = 340f, to = 60f)
        assertEquals(1f, shown.state.p)
        pinch(from = 60f, to = 340f)
        assertEquals(0f, shown.state.p)
    }

    @Test
    fun oneFingerScrollsAndFlings() = runComposeUiTest {
        val shown = article()
        onNodeWithTag(LeafStageTag).performTouchInput {
            swipeUp(startY = 600f, endY = 400f, durationMillis = 80)
        }
        advance(3_000)
        assertTrue(shown.state.scroll > 220f, "scrolled ${shown.state.scroll}")
        assertEquals(0f, shown.state.p)
    }

    @Test
    fun aSecondFingerLeavesTheScrollWhereItWas() = runComposeUiTest {
        val shown = article()
        val stage = onNodeWithTag(LeafStageTag)
        stage.performTouchInput { down(1, Offset(150f, 600f)) }
        for (step in 1..6) {
            stage.performTouchInput { moveTo(1, Offset(150f, 600f - 30f * step), 16) }
            advance(16)
        }
        val scrolled = shown.state.scroll
        assertTrue(scrolled > 100f, "scrolled $scrolled")
        stage.performTouchInput { down(2, Offset(250f, 600f)) }
        for (step in 1..6) {
            stage.performTouchInput {
                updatePointerTo(1, Offset(150f, 420f - 30f * step))
                updatePointerTo(2, Offset(250f, 600f - 30f * step))
                move(16)
            }
            advance(16)
        }
        stage.performTouchInput {
            up(1)
            up(2)
        }
        advance(2_000)
        assertEquals(scrolled, shown.state.scroll)
        assertEquals(0f, shown.state.p)
    }

    @Test
    fun theButtonOpensAndClosesByTap() = runComposeUiTest {
        val shown = article()
        press("Outline")
        assertEquals(1f, shown.state.p)
        onNodeWithText(Hint).assertExists()
        assertEquals("Outline. Six sections", said())
        press("Back to the article")
        assertEquals(0f, shown.state.p)
        assertEquals("Article", said())
    }

    @Test
    fun theButtonOpensByDrag() = runComposeUiTest {
        val shown = article()
        val button = onNodeWithContentDescription("Outline")
        button.performTouchInput { down(center) }
        for (step in 1..15) {
            button.performTouchInput { moveBy(Offset(0f, -20f)) }
            advance(32)
        }
        button.performTouchInput { up() }
        advance(3_000)
        assertEquals(1f, shown.state.p)
    }

    @Test
    fun aScreenReaderExpandsAndCollapsesTheOutline() = runComposeUiTest {
        val shown = article()
        onNodeWithContentDescription("Outline").performSemanticsAction(SemanticsActions.Expand)
        advance(4_000)
        assertEquals(1f, shown.state.p)
        onNodeWithContentDescription("Back to the article")
            .performSemanticsAction(SemanticsActions.Collapse)
        advance(4_000)
        assertEquals(0f, shown.state.p)
        onNodeWithContentDescription("Outline").performSemanticsAction(SemanticsActions.OnClick)
        advance(4_000)
        assertEquals(1f, shown.state.p)
    }

    @Test
    fun theOpenLeafHasSixSectionButtons() = runComposeUiTest {
        val shown = article()
        for (label in veinLabels(shown.state)) onNodeWithContentDescription(label)
            .assertDoesNotExist()
        press("Outline")
        val order =
            veinLabels(shown.state).map {
                onNodeWithContentDescription(it)
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.TraversalIndex]
            }
        assertEquals(order.sorted(), order)
    }

    @Test
    fun aSectionButtonOpensTheArticleThere() = runComposeUiTest {
        val shown = article()
        press("Outline")
        press(veinLabels(shown.state)[3])
        assertEquals(0f, shown.state.p)
        val top = shown.state.page!!.sectionTops[3]
        assertTrue(abs(shown.state.scroll - (top - 64f)) <= 1f, "scrolled ${shown.state.scroll}")
        assertEquals("Article, at Dry them slowly", said())
        assertTrue(LeafVeinsEvent.Opened(3) in shown.events)
        assertTrue(LeafVeinsEvent.Landed in shown.events)
    }

    @Test
    fun aSlideDownTheMidribShowsEachSection() = runComposeUiTest {
        val shown = article()
        press("Outline")
        val stage = onNodeWithTag(LeafStageTag)
        stage.performTouchInput { down(Offset(200f, 250f)) }
        advance(100)
        stage.performTouchInput { moveTo(Offset(200f, 420f), 16) }
        advance(100)
        val pointed = shown.state.pointed
        assertTrue(pointed >= 0)
        val section = SeedArticle.sections[pointed]
        onNodeWithText(section.paragraphs.first()).assertExists()
        assertEquals(section.heading, said())
        stage.performTouchInput { up() }
    }

    @Test
    fun theArticleLeavesTheSemanticsTreeWhileTheLeafIsOpen() = runComposeUiTest {
        article()
        val paragraph = SeedArticle.sections[0].paragraphs[1]
        press("Outline")
        onNodeWithText(paragraph).assertDoesNotExist()
        press("Back to the article")
        onNodeWithText(paragraph).assertExists()
    }

    @Test
    fun thePercentFollowsTheReading() = runComposeUiTest {
        val shown = article()
        repeat(3) {
            onNodeWithTag(LeafStageTag).performTouchInput {
                swipeUp(startY = 600f, endY = 150f, durationMillis = 300)
            }
            advance(4_000)
        }
        assertTrue(shown.state.percent > 34, "read ${shown.state.percent}")
        onNodeWithText("${shown.state.percent}% read").assertExists()
    }

    @Test
    fun backIsTakenOnlyWhileTheLeafIsOpen() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        val shown = article(back = back)
        runOnUiThread { back.backCompleted() }
        advance(100)
        assertEquals(1, shown.outerBacks)
        press("Outline")
        runOnUiThread { back.backCompleted() }
        advance(4_000)
        assertEquals(0f, shown.state.p)
        assertEquals(1, shown.outerBacks)
    }

    @Test
    fun theButtonIsBigEnoughToTouch() = runComposeUiTest {
        article()
        onNodeWithContentDescription("Outline")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun theGlowBehindAWideLeafRunsPastItsColumnWithoutAnEdge() = runComposeUiTest {
        var dark by mutableStateOf(false)
        var p by mutableStateOf(1f)
        setContent {
            CompositionLocalProvider(
                LocalPixelShaders provides false,
                LocalDensity provides Density(1f),
            ) {
                LabTheme(darkTheme = dark) {
                    Box(Modifier.size(780.dp, 270.dp).testTag("wide")) {
                        LeafVeinsArticle(
                            SeedArticle,
                            remember { LeafVeinsState() },
                            insets = WindowInsets(left = 40.dp, right = 40.dp),
                            painting = EmptyCoroutineContext,
                            posed = LeafPose(p),
                        )
                    }
                }
            }
        }
        // The stage is 700 dp between the insets and the leaf's column .59 of that.
        val left = 40
        val right = 40 + 413
        for (theme in listOf(false, true)) {
            for ((at, edges) in listOf(1f to listOf(left, right), .35f to listOf(left))) {
                dark = theme
                p = at
                waitForIdle()
                val pixels = onNodeWithTag("wide").captureToImage().toPixelMap()
                for (x in edges) {
                    for (y in listOf(1, 60, 135, 200, 268)) {
                        fun mean(from: Int, channel: (Color) -> Float) =
                            (from until from + 3).sumOf { channel(pixels[it, y]).toDouble() } / 3
                        val step =
                            listOf<(Color) -> Float>({ it.red }, { it.green }, { it.blue }).maxOf {
                                abs(mean(x - 3, it) - mean(x, it)) * 255
                            }
                        assertTrue(step <= 1.5, "a step of $step at $x, $y, p $at, dark $theme")
                    }
                }
            }
        }
    }

    private fun ComposeUiTest.holdEnter(label: String) {
        val node = onNodeWithContentDescription(label)
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.performKeyInput {
            keyDown(Key.Enter)
            advanceEventTime(1_000)
            keyUp(Key.Enter)
        }
        advance(4_000)
    }

    @Test
    fun aHeldKeyPressesTheButtonOnce() = runComposeUiTest {
        val shown = article()
        holdEnter("Outline")
        assertEquals(1, shown.touches)
        assertEquals(1f, shown.state.p)
    }

    @Test
    fun aHeldKeyOnASectionOpensItAndGoesNoFurther() = runComposeUiTest {
        val shown = article()
        press("Outline")
        shown.touches = 0
        holdEnter(veinLabels(shown.state)[3])
        assertEquals(1, shown.touches)
        assertEquals(1, shown.events.count { it is LeafVeinsEvent.Opened })
        assertEquals(0f, shown.state.p)
    }

    @Test
    fun aSmallWideStageWithBigRightToLeftTextStillWorks() = runComposeUiTest {
        val shown =
            article(
                size = DpSize(320.dp, 270.dp),
                fontScale = 2f,
                direction = LayoutDirection.Rtl,
            )
        val button = onNodeWithContentDescription("Outline")
        val bounds = button.fetchSemanticsNode().boundsInRoot
        val stage = onNodeWithTag(LeafStageTag).fetchSemanticsNode().boundsInRoot
        assertTrue(
            bounds.left >= stage.left &&
                bounds.right <= stage.right &&
                bounds.bottom <= stage.bottom,
            "$bounds in $stage",
        )
        button.performTouchInput { click() }
        advance(4_000)
        assertEquals(1f, shown.state.p)
        for (label in veinLabels(shown.state)) onNodeWithContentDescription(label).assertExists()
    }

    @Test
    fun aStageWithNoRoomForALeafDoesNotCrash() = runComposeUiTest {
        val shown = article(size = DpSize(0.dp, 0.dp))
        for (size in listOf(DpSize(20.dp, 20.dp), DpSize(200.dp, 200.dp))) {
            shown.size = size
            advance(2_000)
        }
        shown.size = Upright
        advance(2_000)
        press("Outline")
        assertEquals(1f, shown.state.p)
    }

    @Test
    fun anOpenLeafStaysOpenOnANewSize() = runComposeUiTest {
        val shown = article()
        press("Outline")
        shown.size = DpSize(360.dp, 700.dp)
        advance(2_000)
        assertEquals(1f, shown.state.p)
        for (label in veinLabels(shown.state)) onNodeWithContentDescription(label).assertExists()
    }

    @Test
    fun aTapBeforeTheBakeIsDoneOpensAfterwards() = runComposeUiTest {
        val painting = Held()
        val shown = article(painting = painting)
        press("Outline")
        assertEquals(0f, shown.state.p)
        onNodeWithText(SeedArticle.sections[0].heading).assertExists()
        repeat(4) {
            runOnUiThread { painting.run() }
            advance(500)
        }
        advance(4_000)
        assertEquals(1f, shown.state.p)
    }

    @Test
    fun nothingIsDrawnAgainAtRest() = runComposeUiTest {
        val shown = article()
        advance(3_000)
        val closed = shown.state.frame
        advance(2_000)
        assertEquals(closed, shown.state.frame)
        press("Outline")
        advance(3_000)
        val open = shown.state.frame
        advance(2_000)
        assertEquals(open, shown.state.frame)
    }
}
