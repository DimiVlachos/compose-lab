package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Stage = "stage"
private const val PictureButton = "Share messages as an image"
private const val Wall = "June: Okay, that is going on my wall"
private const val Quote = "You: It’s beautiful. Keep one small thing"

@OptIn(ExperimentalTestApi::class)
class SunPrintChatUiTest {
    private fun ComposeUiTest.chat(
        state: SunPrintState,
        width: Dp = 400.dp,
        height: Dp = 760.dp,
        shaders: Boolean = false,
        back: DirectNavigationEventInput? = null,
    ) {
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                back?.let { owner.navigationEventDispatcher.addInput(it) }
                onDispose { back?.let { owner.navigationEventDispatcher.removeInput(it) } }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalPixelShaders provides shaders,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(width, height).testTag(Stage)) {
                        SunPrintChat(
                            state,
                            contact = "June Alder",
                            status = "Active 5 min ago",
                            initials = "JA",
                            date = "Saturday 10:24 AM",
                        )
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun newState() = SunPrintState(TestMessages)

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.activate(label: String) {
        onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.until(phase: SunPrintPhase, state: SunPrintState) {
        waitUntil(timeoutMillis = 20_000) { state.phase == phase && !state.busy }
        waitForIdle()
    }

    private fun ComposeUiTest.says(text: String) {
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .assertContentDescriptionEquals(text)
    }

    private fun ComposeUiTest.toPaper(state: SunPrintState) {
        press(PictureButton)
        activate(Quote)
        press("Share 1 as image")
        until(SunPrintPhase.Paper, state)
    }

    private fun ComposeUiTest.toPrint(state: SunPrintState) {
        toPaper(state)
        press("Move the sun across")
        waitUntil(timeoutMillis = 20_000) { state.ready && !state.busy }
        press("Rinse the paper")
        until(SunPrintPhase.Print, state)
    }

    private fun ComposeUiTest.assertBigTargets() {
        val nodes = onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        for (node in nodes) {
            val density = node.layoutInfo.density.density
            val label = node.config.getOrElse(SemanticsProperties.ContentDescription) { listOf() }
            assertTrue(node.size.width / density >= 47.9f, "$label is narrow: ${node.size}")
            assertTrue(node.size.height / density >= 47.9f, "$label is low: ${node.size}")
        }
    }

    @Test
    fun theWholeStoryByButtonsOnly() = runComposeUiTest {
        val state = newState()
        chat(state)
        onNodeWithText("June Alder").assertIsDisplayed()
        onNodeWithText("Active 5 min ago").assertIsDisplayed()
        onNodeWithContentDescription("Back to the chat").assertDoesNotExist()

        press(PictureButton)
        onNodeWithText("Select messages").assertIsDisplayed()
        says("Select messages to share")
        onNodeWithContentDescription("Share as image").assertIsNotEnabled()

        activate(Wall)
        activate(Quote)
        onNodeWithText("2 selected").assertIsDisplayed()
        onNodeWithText("Tap a message to add it").assertIsDisplayed()

        press("Share 2 as image")
        until(SunPrintPhase.Paper, state)
        onNodeWithText("Drag the sun across").assertIsDisplayed()
        says("Messages laid on the paper. Drag the sun across")

        press("Move the sun across")
        waitUntil(timeoutMillis = 20_000) { state.ready && !state.busy }
        waitForIdle()
        onNodeWithText("Swipe down to rinse").assertIsDisplayed()

        press("Rinse the paper")
        until(SunPrintPhase.Print, state)
        onNodeWithText("Your sun print").assertIsDisplayed()
        onNodeWithContentDescription("Share the print").assertIsDisplayed()
        says("Your sun print is ready")

        press("Back to the chat")
        until(SunPrintPhase.Chat, state)
        onNodeWithText("June Alder").assertIsDisplayed()
        says("Back in the chat")
    }

    @Test
    fun messagesAreTogglesAndOneOnThePaperCanBeLeftOutAndPutBack() = runComposeUiTest {
        val state = newState()
        chat(state)
        press(PictureButton)
        onNodeWithContentDescription(Wall).assertIsOff()
        activate(Wall)
        onNodeWithContentDescription(Wall).assertIsOn()
        says("1 selected")
        activate(Wall)
        onNodeWithContentDescription(Wall).assertIsOff()
        says("Selection cleared")

        activate(Wall)
        activate(Quote)
        press("Share 2 as image")
        until(SunPrintPhase.Paper, state)
        val wall = "On the paper: Okay, that is going on my wall"
        onNodeWithContentDescription(wall).assertIsOn()
        onNodeWithContentDescription(Wall).assertDoesNotExist()
        val leaveOut =
            onNodeWithContentDescription(wall)
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
                .single()
        assertEquals("Leave out", leaveOut.label)
        runOnIdle { leaveOut.action() }
        waitForIdle()
        onNodeWithContentDescription(wall).assertDoesNotExist()
        says("Left out: Okay, that is going on my wall")

        press("Put the last message back")
        onNodeWithContentDescription(wall).assertIsOn()
        says("Back on the paper: Okay, that is going on my wall")
    }

    @Test
    fun theSunIsASliderAndItsButtonBackDoesNotMoveIt() = runComposeUiTest {
        val state = newState()
        chat(state)
        toPaper(state)
        val slider = onNodeWithContentDescription("Sun across the sky")

        fun told() = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]

        assertEquals(0f, told().current)
        assertEquals(0f..100f, told().range)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        waitUntil(timeoutMillis = 20_000) { state.sun.x == .4f }
        waitForIdle()
        assertEquals(40f, told().current)

        // A button's touch is not the sky's: the frame it lands on leaves the sun where it was.
        mainClock.autoAdvance = false
        onNodeWithContentDescription("Back to the chat").performClick()
        assertEquals(.4f, state.sun.to)
        mainClock.autoAdvance = true
        until(SunPrintPhase.Chat, state)
    }

    @Test
    fun everyTargetIsAtLeast48dp() = runComposeUiTest {
        val state = newState()
        chat(state)
        assertBigTargets()
        press(PictureButton)
        activate(Quote)
        assertBigTargets()
        press("Share 1 as image")
        until(SunPrintPhase.Paper, state)
        assertBigTargets()
        press("Move the sun across")
        waitUntil(timeoutMillis = 20_000) { state.ready && !state.busy }
        press("Rinse the paper")
        until(SunPrintPhase.Print, state)
        assertBigTargets()
    }

    @Test
    fun backStepsOutOfEachPhase() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        val state = newState()
        chat(state, back = back)

        fun start(progress: Float) {
            runOnIdle {
                back.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = 0f))
                back.backProgressed(
                    NavigationEvent(NavigationEvent.EDGE_LEFT, progress = progress),
                )
            }
            waitForIdle()
        }

        fun complete() {
            runOnIdle { back.backCompleted() }
            waitForIdle()
        }

        fun cancel() {
            runOnIdle { back.backCancelled() }
            waitForIdle()
        }

        press(PictureButton)
        activate(Quote)
        start(.3f)
        complete()
        until(SunPrintPhase.Chat, state)
        onNodeWithText("June Alder").assertIsDisplayed()

        toPaper(state)
        start(.8f)
        waitUntil { state.laying.x < .8f }
        cancel()
        until(SunPrintPhase.Paper, state)
        assertEquals(1f, state.laying.x)
        start(.8f)
        complete()
        until(SunPrintPhase.Chat, state)

        toPrint(state)
        start(.8f)
        waitUntil { state.pulled.x > .2f }
        cancel()
        until(SunPrintPhase.Print, state)
        assertEquals(0f, state.pulled.x)
        start(.8f)
        complete()
        until(SunPrintPhase.Chat, state)
    }

    @Test
    fun aLongPressPicksAndADragOnTheSkyMovesTheSun() = runComposeUiTest {
        val state = newState()
        chat(state)
        val stage = onNodeWithTag(Stage)
        val wall = state.pose(state.item("wall"))
        stage.performTouchInput {
            down(Offset(wall.x.dp.toPx(), wall.y.dp.toPx()))
            advanceEventTime(700)
            up()
        }
        waitForIdle()
        onNodeWithContentDescription(Wall).assertIsOn()

        press("Share 1 as image")
        until(SunPrintPhase.Paper, state)
        val sun = state.sunPose()
        stage.performTouchInput {
            down(Offset(sun.x.dp.toPx(), sun.y.dp.toPx()))
            repeat(10) { moveBy(Offset(20.dp.toPx(), 0f), 30) }
            up()
        }
        waitForIdle()
        assertTrue(state.sun.x > .4f, "the sun is at ${state.sun.x}")
    }

    @Test fun aSmallTallStageReachesEveryControl() = reachesEveryControl(320.dp, 600.dp)

    @Test fun aLandscapeStageReachesEveryControl() = reachesEveryControl(760.dp, 270.dp)

    private fun reachesEveryControl(width: Dp, height: Dp) = runComposeUiTest {
        val state = newState()
        chat(state, width, height)
        onNodeWithContentDescription(PictureButton).assertIsDisplayed()
        val descriptions = TestMessages.map { "${it.author}: ${it.text}" }
        for (description in descriptions) {
            val node = onNodeWithContentDescription(description)
            node.performScrollTo()
            waitForIdle()
            node.assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            val density = node.fetchSemanticsNode().layoutInfo.density.density
            assertTrue(bounds.center.y / density > 52f, "$description is under the head")
        }
        press(PictureButton)
        activate(Quote)
        onNodeWithContentDescription("Cancel").assertIsDisplayed()
        onNodeWithContentDescription("Back to the chat").assertIsDisplayed()
        press("Share 1 as image")
        until(SunPrintPhase.Paper, state)
        onNodeWithContentDescription("Sun across the sky").assertIsDisplayed()
        onNodeWithContentDescription("Move the sun across").assertIsDisplayed()
        onNodeWithContentDescription("On the paper: It’s beautiful. Keep one small thing")
            .assertIsDisplayed()
        press("Move the sun across")
        waitUntil(timeoutMillis = 20_000) { state.ready && !state.busy }
        press("Rinse the paper")
        until(SunPrintPhase.Print, state)
        onNodeWithContentDescription("Share the print").assertIsDisplayed()
        onNodeWithContentDescription("Back to the chat").assertIsDisplayed()
    }

    @Test fun thePrintIsBlueWithShaders() = thePrintIsBlue(shaders = true)

    @Test fun thePrintIsBlueWithoutShaders() = thePrintIsBlue(shaders = false)

    private fun thePrintIsBlue(shaders: Boolean) = runComposeUiTest {
        val state = testState(SunPrintStage(320f, 560f))
        state.printed()
        chat(state, 320.dp, 560.dp, shaders = shaders)
        val story = state.story()
        val x = story.sheet.screenX(30f, story.stage)
        val y = story.sheet.screenY(story.stage.paperHeight / 2f, story.stage)

        fun blue(): Boolean {
            val pixels = onNodeWithTag(Stage).captureToImage().toPixelMap()
            val scale = pixels.width / 320f
            val colour = pixels[(x * scale).toInt(), (y * scale).toInt()]
            return colour.blue > colour.red + .15f
        }

        waitUntil(timeoutMillis = 20_000) { blue() }
    }
}
