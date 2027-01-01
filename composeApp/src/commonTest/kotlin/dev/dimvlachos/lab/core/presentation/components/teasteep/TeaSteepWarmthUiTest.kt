package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

// Under a dp a pixel, so that the tallest stage tested fits the test window.
private const val Dense = .75f
private const val Bag = "Screen warmth"
private const val Lemon = "Clear the warmth"

@OptIn(ExperimentalTestApi::class)
class TeaSteepWarmthUiTest {
    private class Screen {
        val state = TeaSteepState()
        var touches = 0
        var taken = false
        var scroll: ScrollState? = null
        var size by mutableStateOf(DpSize.Zero)

        val place: TeaPlace
            get() = checkNotNull(state.place)
    }

    private fun ComposeUiTest.show(
        width: Int = 411,
        height: Int = 811,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        endInset: Int = 0,
    ): Screen {
        val screen = Screen()
        screen.size = DpSize(width.dp, height.dp)
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(Dense, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                LabTheme(darkTheme = false) {
                    Box(
                        Modifier.requiredSize(screen.size).testTag("stage").pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (!screen.taken) continue
                                    event.changes.forEach { if (!it.pressed) it.consume() }
                                }
                            }
                        },
                    ) {
                        TeaSteepWarmth(
                            state = screen.state,
                            pictures = null,
                            work = Dispatchers.Unconfined,
                            endInset = endInset.dp,
                            onTouch = { screen.touches++ },
                        ) {
                            val scroll = rememberScrollState()
                            screen.scroll = scroll
                            Box(Modifier.fillMaxSize()) {
                                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                                    Box(Modifier.height((height + 300).dp))
                                }
                                TeaSteepHint(
                                    screen.state,
                                    Modifier.align(Alignment.BottomStart).padding(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        mainClock.advanceTimeBy(200)
        return screen
    }

    private fun ComposeUiTest.rest(screen: Screen) {
        var left = 900
        while (!screen.state.settled && left-- > 0) mainClock.advanceTimeByFrame()
        assertTrue(screen.state.settled, "never came to rest")
        mainClock.advanceTimeBy(100)
    }

    private fun at(x: Float, y: Float) = Offset(x * Dense, y * Dense)

    private fun ComposeUiTest.stage() = onNodeWithTag("stage")

    private fun ComposeUiTest.grab(screen: Screen) =
        stage().performTouchInput {
            down(at(screen.place.anchor, screen.place.rest + 44f))
        }

    private fun ComposeUiTest.drag(screen: Screen, distance: Float) {
        val place = screen.place
        for (i in 1..10) {
            stage().performTouchInput {
                moveTo(at(place.anchor, place.rest + 44f + distance * i / 10))
            }
            mainClock.advanceTimeByFrame()
        }
    }

    private fun ComposeUiTest.lift() = stage().performTouchInput { up() }

    private fun ComposeUiTest.tapBag(screen: Screen) {
        grab(screen)
        lift()
        rest(screen)
    }

    private fun ComposeUiTest.valueOfTheBag(): String? =
        onNodeWithContentDescription(Bag)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.StateDescription)

    private fun ComposeUiTest.lemons() =
        onAllNodesWithContentDescription(Lemon).fetchSemanticsNodes().size

    @Test
    fun pullingTheBagWarmsTheScreen() = runComposeUiTest {
        val screen = show()

        grab(screen)
        drag(screen, 10f + screen.place.range / 2f)
        mainClock.advanceTimeBy(500)

        assertEquals(22, screen.state.warmth)
        onNodeWithText("4300K").assertExists()
        onNodeWithText("Let go when it looks right").assertExists()
        assertEquals(0, screen.scroll?.value, "the page went with the bag")
        assertEquals(1, screen.touches)

        lift()
        rest(screen)

        assertEquals(22, screen.state.warmth)
        assertEquals("4300K", valueOfTheBag())
        onNodeWithContentDescription("Warmth 4300K").assertExists()
        onNodeWithText("Tap the lemon to clear it").assertExists()
    }

    @Test
    fun theTeaIsDrawnWhileTheBagIsPulled() = runComposeUiTest {
        val screen = show()

        grab(screen)
        drag(screen, 10f + screen.place.range / 2f)
        mainClock.advanceTimeBy(500)

        assertTeaIsDrawn()
    }

    // The flat tint alone would leave the bare page one colour between the tag and the hint.
    private fun ComposeUiTest.assertTeaIsDrawn() {
        val shot = stage().captureToImage().toPixelMap()
        val colours =
            (shot.height / 8 until shot.height * 4 / 5 step 4).flatMapTo(mutableSetOf()) { y ->
                (0 until shot.width step 4).map { x -> shot[x, y] }
            }
        assertTrue(colours.size > 1, "only $colours")
    }

    @Test
    fun theTeaIsBrewedAgainForANewStageSize() = runComposeUiTest {
        val screen = show()

        screen.size = DpSize(360.dp, 690.dp)
        mainClock.advanceTimeBy(200)
        assertEquals(360f, screen.place.width)
        grab(screen)
        drag(screen, 10f + screen.place.range / 2f)
        mainClock.advanceTimeBy(500)

        assertTeaIsDrawn()
        lift()
        rest(screen)
    }

    @Test
    fun aTapOnTheBagAddsFiveSteps() = runComposeUiTest {
        val screen = show()
        onNodeWithText("Off").assertExists()
        onNodeWithText("Warmth").assertExists()

        tapBag(screen)

        assertEquals(5, screen.state.warmth)
        onNodeWithText("6000K").assertExists()
    }

    @Test
    fun aTouchAwayFromTheBagIsThePagesOwn() = runComposeUiTest {
        val screen = show()

        stage().performTouchInput {
            down(at(80f, 600f))
            for (i in 1..10) moveTo(at(80f, 600f - 30f * i))
            up()
        }
        mainClock.advanceTimeBy(500)

        assertTrue(checkNotNull(screen.scroll).value > 0)
        assertEquals(0, screen.state.warmth)
        assertEquals(1, screen.touches)
    }

    @Test
    fun aSecondFingerEndsThePullAndTheValueStays() = runComposeUiTest {
        val screen = show()
        grab(screen)
        drag(screen, 10f + screen.place.range / 2f)

        stage().performTouchInput { down(1, at(80f, 600f)) }
        mainClock.advanceTimeByFrame()

        assertFalse(screen.state.held)
        stage().performTouchInput {
            moveTo(0, at(screen.place.anchor, 600f))
            up(0)
            up(1)
        }
        rest(screen)
        assertEquals(22, screen.state.warmth)
        assertEquals(0, screen.scroll?.value)
    }

    @Test
    fun theLemonIsThereOnlyWhenThereIsSomethingToClear() = runComposeUiTest {
        val screen = show()
        assertEquals(0, lemons())
        tapBag(screen)
        assertEquals(1, lemons())

        val lemon = at(screen.place.lemonX, TeaRim + 25f)
        stage().performTouchInput {
            down(lemon)
            up()
        }
        rest(screen)

        assertEquals(0, screen.state.warmth)
        assertEquals("Off", valueOfTheBag())
        assertEquals(0, lemons())
        onNodeWithContentDescription("Warmth off").assertExists()
        onNodeWithText("Pull the tea down to warm the screen").assertExists()
    }

    @Test
    fun aHeldLemonClearsSlowly() = runComposeUiTest {
        val screen = show()
        onNodeWithContentDescription(Bag).performSemanticsAction(SemanticsActions.SetProgress) {
            it(43f)
        }
        rest(screen)

        stage().performTouchInput { down(at(screen.place.lemonX, TeaRim + 25f)) }
        mainClock.advanceTimeBy(2000)

        assertTrue(screen.state.warmth in 1..35, "${screen.state.warmth}")
        lift()
        rest(screen)
        assertTrue(screen.state.warmth > 0, "lifting a held lemon cleared it all")
    }

    // A cancelled touch reaches the control as its pointer up, already consumed, and the test's own
    // cancel() isn't delivered on the JVM, so a parent marks the lift-off consumed.
    @Test
    fun aTouchTheSystemTakesFromTheBagDipsNothing() = runComposeUiTest {
        val screen = show()
        screen.taken = true

        grab(screen)
        lift()
        rest(screen)

        assertEquals(0, screen.state.warmth)
        assertFalse(screen.state.held)
    }

    @Test
    fun aTouchTheSystemTakesFromTheLemonSqueezesNothing() = runComposeUiTest {
        val screen = show()
        tapBag(screen)
        screen.taken = true

        stage().performTouchInput {
            down(at(screen.place.lemonX, TeaRim + 25f))
            up()
        }
        rest(screen)

        assertEquals(5, screen.state.warmth)
    }

    private fun ComposeUiTest.focus(name: String) {
        onNodeWithContentDescription(name).requestFocus()
        mainClock.advanceTimeBy(100)
    }

    @Test
    fun aKeyHeldAsTheLemonGoesDoesNothingOnTheBag() = runComposeUiTest {
        val screen = show()
        tapBag(screen)
        focus(Lemon)
        onNodeWithContentDescription(Lemon).performKeyInput { keyDown(Key.Enter) }

        runOnUiThread { screen.state.changeWarmth(-TeaSteps) }
        rest(screen)
        onNodeWithContentDescription(Bag).assertIsFocused()
        onNodeWithContentDescription(Bag).performKeyInput { keyUp(Key.Enter) }
        rest(screen)

        assertEquals(0, screen.state.warmth)
    }

    @Test
    fun aKeyThatWentDownOnTheBagDoesNotSqueezeTheLemon() = runComposeUiTest {
        val screen = show()
        tapBag(screen)
        focus(Bag)
        onNodeWithContentDescription(Bag).performKeyInput { keyDown(Key.Enter) }

        focus(Lemon)
        onNodeWithContentDescription(Lemon).performKeyInput { keyUp(Key.Enter) }
        rest(screen)

        assertEquals(5, screen.state.warmth)
    }

    @Test
    fun aControlThatLosesTheFocusForgetsTheKey() = runComposeUiTest {
        val screen = show()
        tapBag(screen)
        focus(Bag)
        onNodeWithContentDescription(Bag).performKeyInput { keyDown(Key.Enter) }

        focus(Lemon)
        focus(Bag)
        onNodeWithContentDescription(Bag).performKeyInput { keyUp(Key.Enter) }
        rest(screen)

        assertEquals(5, screen.state.warmth)
    }

    @Test
    fun theLemonThatLosesTheFocusForgetsTheKeyToo() = runComposeUiTest {
        val screen = show()
        tapBag(screen)
        focus(Lemon)
        onNodeWithContentDescription(Lemon).performKeyInput { keyDown(Key.Enter) }

        focus(Bag)
        focus(Lemon)
        onNodeWithContentDescription(Lemon).performKeyInput { keyUp(Key.Enter) }
        rest(screen)

        assertEquals(5, screen.state.warmth)
    }

    @Test
    fun theBagIsASliderForAScreenReader() = runComposeUiTest {
        val screen = show()
        val bag = onNodeWithContentDescription(Bag)
        bag.assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..43f, 42))
        assertEquals("Off", valueOfTheBag())

        bag.performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        rest(screen)
        bag.assertRangeInfoEquals(ProgressBarRangeInfo(10f, 0f..43f, 42))
        assertEquals("5500K", valueOfTheBag())

        bag.performSemanticsAction(SemanticsActions.OnClick)
        rest(screen)
        assertEquals("5000K", valueOfTheBag())
        onNodeWithContentDescription("Warmth 5000K").assertExists()
    }

    @Test
    fun theKeysMoveTheWarmth() = runComposeUiTest {
        val screen = show()
        val bag = onNodeWithContentDescription(Bag)
        bag.requestFocus()
        mainClock.advanceTimeBy(100)
        val steps =
            listOf(
                Key.DirectionUp to 1,
                Key.DirectionRight to 2,
                Key.PageUp to 7,
                Key.DirectionDown to 6,
                Key.DirectionLeft to 5,
                Key.PageDown to 0,
                Key.MoveEnd to 43,
                Key.MoveHome to 0,
                Key.Enter to 5,
                Key.Spacebar to 10,
                Key.DirectionCenter to 15,
            )

        for ((key, warmth) in steps) {
            bag.performKeyInput { pressKey(key) }
            mainClock.advanceTimeByFrame()
            assertEquals(warmth, screen.state.warmth, "$key")
        }
        bag.assertIsFocused()
    }

    @Test
    fun clearingFromTheLemonsKeyGivesTheFocusBackToTheBag() = runComposeUiTest {
        val screen = show()
        tapBag(screen)
        onNodeWithContentDescription(Lemon).requestFocus()
        mainClock.advanceTimeBy(100)

        onNodeWithContentDescription(Lemon).performKeyInput { pressKey(Key.Enter) }
        rest(screen)

        assertEquals(0, screen.state.warmth)
        assertEquals(0, lemons())
        onNodeWithContentDescription(Bag).assertIsFocused()
    }

    @Test
    fun clearingFromAScreenReaderGivesTheFocusBackToTheBag() = runComposeUiTest {
        val screen = show()
        tapBag(screen)

        onNodeWithContentDescription(Lemon).performSemanticsAction(SemanticsActions.OnClick)
        rest(screen)

        assertEquals(0, screen.state.warmth)
        onNodeWithContentDescription(Bag).assertIsFocused()
    }

    @Test
    fun anEndInsetMovesTheBagClearOfIt() = runComposeUiTest {
        val screen = show(width = 640, height = 270, endInset = 48)

        assertEquals(640f - 48f - 74f, screen.place.anchor)
    }

    @Test
    fun theStageKeepsItsSidesWhenTheLanguageRunsRightToLeft() = runComposeUiTest {
        val screen = show(direction = LayoutDirection.Rtl)
        val stage = stage().fetchSemanticsNode().boundsInRoot
        val bag = onNodeWithContentDescription(Bag).fetchSemanticsNode().boundsInRoot

        assertTrue(bag.center.x > stage.center.x)

        grab(screen)
        lift()
        mainClock.advanceTimeByFrame()
        assertEquals(5, screen.state.warmth)
    }

    private fun ComposeUiTest.assertFits(screen: Screen) {
        val stage = stage().fetchSemanticsNode().boundsInRoot
        val texts = listOf("Warmth", "6000K", "Tap the lemon to clear it")
        val nodes =
            texts.map { onNodeWithText(it).fetchSemanticsNode() } +
                onNodeWithContentDescription(Bag).fetchSemanticsNode() +
                onNodeWithContentDescription(Lemon).fetchSemanticsNode()
        for (node in nodes) {
            val bounds = node.boundsInRoot
            assertTrue(
                bounds.left >= stage.left - .5f &&
                    bounds.right <= stage.right + .5f &&
                    bounds.top >= stage.top - .5f &&
                    bounds.bottom <= stage.bottom + .5f,
                "${node.config} at $bounds leaves $stage",
            )
            assertTrue(bounds.width > 0f && bounds.height > 0f, "${node.config} has no size")
        }
        for (text in texts) {
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                it(layouts)
            }
            // The lines themselves: a one-line text reports overflow even when it has room to
            // spare.
            val layout = layouts.single()
            val widest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
            assertTrue(
                widest <= layout.size.width + 1f && !layout.didOverflowHeight,
                "$text is cut: $widest in ${layout.size}",
            )
            assertFalse(layout.multiParagraph.didExceedMaxLines, "$text lost a line")
        }
    }

    @Test
    fun nothingIsCutOnSmallWideAndLargeLetteredStages() {
        for ((width, height) in listOf(360 to 690, 411 to 811, 640 to 270)) {
            for (fontScale in listOf(1f, 2f)) {
                runComposeUiTest {
                    val screen = show(width, height, fontScale)
                    tapBag(screen)

                    assertFits(screen)
                }
            }
        }
    }

    @Test
    fun atRestNoFrameIsAskedFor() = runComposeUiTest {
        val screen = show()
        grab(screen)
        drag(screen, 120f)
        lift()
        rest(screen)

        // Returns only once nothing is waiting for a frame.
        mainClock.autoAdvance = true
        waitForIdle()

        assertTrue(screen.state.settled)
    }
}
