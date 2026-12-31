package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.LocalSoundOn
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Page = "page"

@OptIn(ExperimentalTestApi::class)
class PunchedCalendarRepeatUiTest {
    private fun newState() = PunchedCalendarState(CalendarCell(1, Tuesday))

    private class Outer {
        var backs = 0
        var touches = 0
    }

    private fun ComposeUiTest.page(
        state: PunchedCalendarState,
        width: Int = 411,
        height: Int = 700,
        shaders: () -> Boolean = { false },
        dark: () -> Boolean = { true },
        fontScale: Float = 1f,
        back: DirectNavigationEventInput? = null,
        keyboard: Boolean = false,
    ): Outer {
        val outer = Outer()
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                back?.let { owner.navigationEventDispatcher.addInput(it) }
                onDispose { back?.let { owner.navigationEventDispatcher.removeInput(it) } }
            }
            val input = LocalInputModeManager.current
            CompositionLocalProvider(
                LocalInputModeManager provides if (keyboard) Keyboard else input,
                LocalNavigationEventDispatcherOwner provides owner,
                LocalPixelShaders provides shaders(),
                LocalSoundOn provides false,
                LocalDensity provides Density(1f, fontScale),
            ) {
                // What gets back when the page has no use for it.
                NavigationBackHandler(
                    rememberNavigationEventState(NavigationEventInfo.None),
                    onBackCompleted = { outer.backs++ },
                )
                LabTheme(darkTheme = dark()) {
                    Box(Modifier.requiredSize(width.dp, height.dp).testTag(Page)) {
                        PunchedCalendarRepeat(
                            state,
                            "Pottery class",
                            "6 PM",
                            onTouch = { outer.touches++ },
                        )
                    }
                }
            }
        }
        waitForIdle()
        return outer
    }

    // Not the live region, which holds the same words.
    private fun ComposeUiTest.text(text: String) =
        onNode(hasText(text) and SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))

    private fun ComposeUiTest.named(label: String) = onNodeWithContentDescription(label)

    private fun ComposeUiTest.press(label: String) {
        named(label).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.tapText(label: String) {
        text(label).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.action(node: String, label: String) {
        val actions = named(node).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label == label }.action() }
        waitForIdle()
    }

    private fun ComposeUiTest.assertSaid(sentence: String) {
        val live =
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        fun said() =
            onNode(live).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString {
                it.text
            }
        waitUntil("said \"$sentence\"") { said() == sentence }
    }

    @Test
    fun theWholeFlowWorksByButtonsAndSemanticsActions() = runComposeUiTest {
        val state = newState()
        page(state)
        text("Tuesday, Jan 5 at 6 PM").assertExists()
        text("Does not repeat").assertExists()
        text("Fold the page up to repeat").assertExists()

        tapText("Fold")
        assertEquals(1f, state.f)
        text("Unfold").assertExists()
        assertSaid("Folded to one week. Press a day to punch it")

        press("Punch Tuesday")
        text("Repeats every Tuesday").assertExists()
        text("Tuesdays at 6 PM").assertExists()
        assertSaid("Repeats every Tuesday")
        press("Punch Tuesday")
        assertSaid("Tuesday is already punched")

        tapText("Unfold")
        assertEquals(0f, state.f, .001f)
        press("Skip Tuesday, Jan 19")
        text("Repeats every Tuesday, except Jan 19").assertExists()
        assertSaid("Tuesday, Jan 19 skipped")
        press("Skip Tuesday, Jan 19")
        assertSaid("Tuesday, Jan 19 is back")

        tapText("Every 2 weeks")
        text("Every 2 weeks").assertIsSelected()
        text("Next punch: every 2 weeks").assertExists()
        assertSaid("Tall folds: every second week")
        tapText("Every week")
        text("Tap a hole to skip that date").assertExists()
        assertSaid("One-week folds: every week")

        action("January 2027", "Clear the rule")
        text("Does not repeat").assertExists()
        assertSaid("Does not repeat")
    }

    @Test
    fun aPunchedDayCanBeClearedAgain() = runComposeUiTest {
        val state = newState()
        page(state)
        tapText("Fold")
        press("Punch Friday")
        text("Repeats every Friday").assertExists()
        action("Punch Friday", "Clear Friday")
        text("Does not repeat").assertExists()
    }

    @Test
    fun aDateMovesTheEventAndSaveSaysSo() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Move to Thursday, Jan 14")
        text("Thursday, Jan 14 at 6 PM").assertExists()
        assertSaid("Thursday, Jan 14 at 6 PM")

        tapText("Save")
        text("Saved").assertExists()
        assertSaid("Saved. Does not repeat")
        tapText("Fold")
        press("Punch Monday")
        text("Save").assertExists()
    }

    private object Keyboard : InputModeManager {
        override val inputMode = InputMode.Keyboard

        override fun requestInputMode(inputMode: InputMode) = false
    }

    // Save, the two fold sizes and Fold are always there; every other button is a day in reach.
    private fun ComposeUiTest.assertDaysInReach(days: Int) {
        onAllNodes(hasClickAction()).assertCountEquals(4 + days)
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused))
            .assertCountEquals(4 + days)
    }

    private fun ComposeUiTest.assertNoneNamed(vararg starts: String) {
        for (start in starts) {
            onAllNodes(hasContentDescription(start, substring = true)).assertCountEquals(0)
        }
    }

    @Test
    fun onlyTheDaysInReachAreHeardOrFocused() = runComposeUiTest {
        page(newState())
        assertNoneNamed("Punch ")
        assertDaysInReach(January2027.Cells)

        tapText("Fold")
        assertNoneNamed("Skip ", "Move to ")
        assertDaysInReach(January2027.Days)
        press("Punch Tuesday")
        assertNoneNamed("Skip ", "Move to ")
        assertDaysInReach(January2027.Days)

        tapText("Unfold")
        assertNoneNamed("Punch ", "Move to ")
        assertDaysInReach(January2027.Weeks)
    }

    @Test
    fun theDaysMoveWithTheStackWhenItsFoldsChangeAtOnce() = runComposeUiTest {
        val state = newState()
        page(state)
        tapText("Fold")
        fun top() = named("Punch Tuesday").fetchSemanticsNode().boundsInRoot.top
        val weekly = top()
        runOnUiThread {
            state.reducedMotion = true
            state.chooseEveryOther(true)
        }
        waitForIdle()
        assertTrue(state.stage.stackTop(state.foldSet) != weekly, "the stack did not move")
        assertEquals(state.stage.stackTop(state.foldSet), top(), .6f)
    }

    @Test
    fun aFocusedDayLosesFocusAndItsRingWhenThePageFolds() = runComposeUiTest {
        val state = newState()
        page(state, dark = { false }, keyboard = true)
        waitUntil("painted", timeoutMillis = 30_000) { printIsOn(state) }
        val day = "Move to Thursday, Jan 14"
        val stage = state.stage
        val edge = stage.pageLeft + PagePad + 4 * stage.cellWidth
        val middle = stage.y0 + 2.5f * stage.week
        fun ringed(): Boolean {
            val image = onNodeWithTag(Page).captureToImage()
            val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
            return (-1..1).any {
                red(pixels[middle.toInt() * image.width + edge.toInt() + it]) < 128
            }
        }
        assertTrue(!ringed())
        named(day).requestFocus()
        waitForIdle()
        named(day).assertIsFocused()
        assertTrue(ringed(), "no ring to lose")

        runOnUiThread { state.toggleFold() }
        waitForIdle()
        onAllNodes(isFocused()).assertCountEquals(0)

        runOnUiThread { state.toggleFold() }
        waitForIdle()
        named(day).assertIsNotFocused()
        assertTrue(!ringed(), "the ring came back")
    }

    @Test
    fun aFingerFoldsThePageAndPunchesIt() = runComposeUiTest {
        val state = newState()
        val outer = page(state)
        val stage = state.stage
        val x = stage.width * .6f
        onNodeWithTag(Page).performTouchInput {
            swipe(
                Offset(x, stage.bottom - stage.week * .4f),
                Offset(x, stage.y0 + stage.week * .6f),
                durationMillis = 500,
            )
        }
        waitForIdle()
        assertEquals(1f, state.f)

        onNodeWithTag(Page).performTouchInput {
            click(Offset(stage.colX(Tuesday), stage.y0 + stage.week / 2))
        }
        waitForIdle()
        text("Repeats every Tuesday").assertExists()
        assertTrue(outer.touches >= 2)
    }

    @Test
    fun backOpensAFoldedPageAndIsLeftAloneOnAnOpenOne() = runComposeUiTest {
        val state = newState()
        val back = DirectNavigationEventInput()
        val outer = page(state, back = back)
        runOnUiThread { back.backCompleted() }
        waitForIdle()
        assertEquals(1, outer.backs)

        tapText("Fold")
        runOnUiThread {
            back.backStarted(NavigationEvent())
            back.backProgressed(NavigationEvent(progress = 1f))
        }
        waitForIdle()
        assertEquals(.55f, state.f, .01f)
        runOnUiThread { back.backCancelled() }
        waitForIdle()
        assertEquals(1f, state.f)

        runOnUiThread { back.backCompleted() }
        waitForIdle()
        assertEquals(0f, state.f, .001f)
        assertEquals(1, outer.backs)
        runOnUiThread { back.backCompleted() }
        waitForIdle()
        assertEquals(2, outer.backs)
    }

    @Test
    fun theControlsAreBigEnoughToPress() = runComposeUiTest {
        page(newState(), width = 360, height = 640)
        for (label in listOf("Save", "Every week", "Every 2 weeks", "Fold")) {
            val bounds = text(label).getUnclippedBoundsInRoot()
            assertTrue(bounds.width >= 48.dp, "$label is ${bounds.width} wide")
            assertTrue(bounds.height >= 48.dp, "$label is ${bounds.height} high")
        }
    }

    private fun ComposeUiTest.assertAllOnStage(width: Int, height: Int) {
        val words =
            listOf(
                "New event",
                "Save",
                "Pottery class",
                "Tuesday, Jan 5 at 6 PM",
                "Does not repeat",
                "Fold the page up to repeat",
                "Every week",
                "Every 2 weeks",
                "Fold",
            )
        for (word in words) {
            val bounds = text(word).getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= width.dp, "$word: $bounds")
            assertTrue(bounds.top >= 0.dp && bounds.bottom <= height.dp, "$word: $bounds")
        }
    }

    @Test
    fun aShortWideStageKeepsEverythingOnItWithLargeText() = runComposeUiTest {
        val state = newState()
        page(state, width = 850, height = 270, fontScale = 1.3f)
        assertAllOnStage(850, 270)
        val stage = state.stage
        assertTrue(stage.ledge <= 270, "the page ends at ${stage.ledge}")
        // The page stands beside the words, not under them.
        assertTrue(text("Fold").getUnclippedBoundsInRoot().right <= stage.lampLeft.dp)
    }

    @Test
    fun aSmallPhoneKeepsEverythingOnItWithLargeText() = runComposeUiTest {
        val state = newState()
        page(state, width = 360, height = 640, fontScale = 1.3f)
        assertAllOnStage(360, 640)
        assertTrue(text("Does not repeat").getUnclippedBoundsInRoot().bottom <= state.stage.top.dp)
    }

    private fun ComposeUiTest.picture(): IntArray {
        val image = onNodeWithTag(Page).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    // In the light theme only the baked print is dark on the page's title.
    private fun ComposeUiTest.printIsOn(state: PunchedCalendarState): Boolean {
        val stage = state.stage
        val image = onNodeWithTag(Page).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        return (stage.top.toInt()..stage.y0.toInt()).any { y ->
            (stage.pageLeft.toInt() + 10..stage.pageLeft.toInt() + 90).any { x ->
                red(pixels[y * image.width + x]) < 100
            }
        }
    }

    @Test
    fun theBackgroundChangesThemeWithThePageAndItsWords() = runComposeUiTest {
        var dark by mutableStateOf(false)
        val state = newState()
        page(state, dark = { dark })
        waitUntil("painted", timeoutMillis = 30_000) { printIsOn(state) }
        val light = PunchedCalendarColors.Light.background.toArgb()
        assertEquals(light, picture()[0])

        mainClock.autoAdvance = false
        dark = true
        mainClock.advanceTimeByFrame()
        // The pictures of the new theme aren't painted yet.
        assertEquals(light, picture()[0])
        mainClock.autoAdvance = true
        waitUntil("repainted", timeoutMillis = 30_000) {
            picture()[0] == PunchedCalendarColors.Dark.background.toArgb()
        }
    }

    @Test
    fun aRubFromTheEdgeOfTheStackIsNotTheSystemsSwipeBack() {
        for (stage in listOf(CalendarStage(411f, 780f), CalendarStage(850f, 270f))) {
            for (set in FoldSet.entries) {
                val kept = stage.keptFromSwipes(set)
                val y = kept.center.y
                assertTrue(stage.onSheet(kept.left + .5f, y), "$set left ${kept.left}")
                assertTrue(!stage.onSheet(kept.left - .5f, y), "$set short of the left")
                assertTrue(stage.onSheet(kept.right - .5f, y), "$set right ${kept.right}")
                assertTrue(!stage.onSheet(kept.right + .5f, y), "$set short of the right")
            }
        }
    }

    @Test
    fun theShaderPageFoldsWithItsHoles() = runComposeUiTest {
        val state = newState()
        var shaded by mutableStateOf(true)
        page(state, width = 260, height = 560, shaders = { shaded }, dark = { false })
        press("Move to Thursday, Jan 14")
        tapText("Fold")
        press("Punch Tuesday")
        mainClock.autoAdvance = false
        text("Unfold").performClick()
        repeat(6) { mainClock.advanceTimeByFrame() }
        assertTrue(state.f > 0 && state.f < 1, "${state.f}")

        mainClock.autoAdvance = true
        waitForIdle()
        waitUntil("painted", timeoutMillis = 30_000) { printIsOn(state) }
        val withShaders = picture()
        shaded = false
        waitForIdle()
        waitUntil("painted plain", timeoutMillis = 30_000) { printIsOn(state) }
        val plain = picture()
        // A shader that doesn't compile leaves the plain page both times.
        val differing = withShaders.indices.count { abs(red(withShaders[it]) - red(plain[it])) > 4 }
        assertTrue(differing > withShaders.size / 100, "only $differing pixels differ")
    }
}
