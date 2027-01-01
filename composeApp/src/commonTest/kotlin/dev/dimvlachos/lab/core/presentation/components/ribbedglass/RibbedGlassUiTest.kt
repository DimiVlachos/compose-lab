package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.ribbedglassdemo.RibbedGlassContent
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Width = 411
private const val Height = 731
private const val Rosa = "Saturday market haul, photo by Rosa Delgado"
private const val Wait = 20_000L

private fun role(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

private fun tab(name: String) = hasText(name) and role(Role.Tab)

private fun button(name: String) = hasText(name) and role(Role.Button)

private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

private fun title(name: String) = hasText(name) and heading

private fun pane(name: String) = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, name)

@OptIn(ExperimentalTestApi::class)
class RibbedGlassUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private class Stage {
        val state = RibbedGlassState(RibbedGlassContent.photos.map { it.author })
        val pictures = RibbedGlassPictures()
        val back = DirectNavigationEventInput()
        lateinit var focus: FocusManager
        var left = 0
        var compiled = 0
        val owner = Owner()
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private fun ComposeUiTest.app(
        width: Int = Width,
        height: Int = Height,
        fontScale: Float = 1f,
        shaders: Boolean = false,
    ): Stage {
        val stage = Stage()
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                owner.navigationEventDispatcher.addInput(stage.back)
                onDispose { owner.navigationEventDispatcher.removeInput(stage.back) }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalDensity provides Density(1f, fontScale),
                LocalPixelShaders provides shaders,
                LocalLifecycleOwner provides stage.owner,
            ) {
                stage.focus = LocalFocusManager.current
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    onBackCompleted = { stage.left++ },
                )
                LabTheme {
                    Box(Modifier.size(width.dp, height.dp).testTag("stage")) {
                        RibbedGlassApp(
                            RibbedGlassContent.photos,
                            state = stage.state,
                            pictures = stage.pictures,
                            compile = {
                                stage.compiled++
                                null
                            },
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { stage.pictures.photos != null }
        waitForIdle()
        return stage
    }

    private fun ComposeUiTest.act(matcher: SemanticsMatcher) {
        onNode(matcher).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.described(text: String) = act(hasContentDescription(text))

    private fun ComposeUiTest.back(stage: Stage) {
        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backCompleted()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.assertDoorShut(stage: Stage) {
        assertFalse(stage.state.doorOpen)
        assertEquals(0f, stage.state.door)
        onNodeWithText("Copy link").assertDoesNotExist()
        onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    @Test
    fun tabsAndTheDoorWorkThroughSemanticsAlone() = runComposeUiTest {
        val stage = app()
        onNode(tab("Home")).assertIsSelected()
        onNode(title("Overlook")).assertExists()
        onNode(title("Explore")).assertDoesNotExist()

        act(tab("Explore"))
        assertEquals(GlassTab.Explore, stage.state.tab)
        onNode(tab("Explore")).assertIsSelected()
        onNode(title("Explore")).assertExists()
        onNode(title("Overlook")).assertDoesNotExist()
        onNodeWithContentDescription("More for photo by Rosa Delgado").assertDoesNotExist()

        described("Mass ascension, photo by Marcus Bell")
        onNode(pane("Mass ascension")).assertExists()
        onNodeWithText("Marcus Bell, Albuquerque").assertExists()
        onNodeWithText("Options for Mass ascension").assertDoesNotExist()
        described("Close")
        assertDoorShut(stage)
        onNode(pane("Mass ascension")).assertDoesNotExist()

        act(tab("Home"))
        described("More for photo by Rosa Delgado")
        onNode(pane("Saturday market haul")).assertExists()
        described("Close")

        val like = onNodeWithContentDescription("Like photo by Rosa Delgado")
        assertEquals(
            ToggleableState.Off,
            like.fetchSemanticsNode().config[SemanticsProperties.ToggleableState],
        )
        described("Like photo by Rosa Delgado")
        assertEquals(
            ToggleableState.On,
            like.fetchSemanticsNode().config[SemanticsProperties.ToggleableState],
        )

        described("Your profile")
        assertEquals(GlassTab.You, stage.state.tab)
        onNode(title("You")).assertExists()
        onNodeWithText("June Alder").assertExists()
    }

    @Test
    fun aPhotoOnHomeOpensTheDoorOnlyByItsMoreOptions() = runComposeUiTest {
        val stage = app()
        val photo = onNodeWithContentDescription(Rosa).fetchSemanticsNode().config
        assertEquals(null, photo.getOrNull(SemanticsActions.OnClick))
        val options = photo[SemanticsActions.CustomActions]
        assertEquals(listOf("More options"), options.map { it.label })

        runOnIdle { options.single().action() }
        waitForIdle()

        assertTrue(stage.state.doorOpen)
        onNode(pane("Saturday market haul")).assertExists()
    }

    @Test
    fun saveAddsToSavedAndTakesOut() = runComposeUiTest {
        app()
        described("More for photo by Rosa Delgado")
        act(button("Save photo"))
        onNode(button("Saved")).assertExists()
        onNode(button("Save photo")).assertDoesNotExist()
        described("Close")

        act(tab("Saved"))
        onNodeWithText("Saturday market haul").assertExists()

        described(Rosa)
        act(button("Saved"))
        onNode(button("Save photo")).assertExists()
        described("Close")
        onNodeWithText("Saturday market haul").assertDoesNotExist()
    }

    @Test
    fun theLastSavedPhotoGoneLeavesTheEmptyPage() = runComposeUiTest {
        app()
        act(tab("Saved"))
        for (photo in
            listOf(
                "Last light on the ridge, photo by June Alder",
                "First swim of June, photo by Priya Raman",
                "Light shaft, 11:40, photo by Sam Okafor",
                "High tide, noon, photo by Theo Lind",
            )) {
            described(photo)
            act(button("Saved"))
            described("Close")
        }

        onNodeWithText("Nothing saved yet").assertExists()
        onNodeWithText("Photos you save will show up here.").assertExists()
    }

    @Test
    fun theOtherRowsChangeTheirOwnWords() = runComposeUiTest {
        app()
        described("More for photo by Rosa Delgado")

        act(button("Copy link"))
        onNode(button("Link copied")).assertExists()
        act(button("Mute Rosa"))
        onNode(button("Unmute Rosa")).assertExists()
        act(button("Report photo"))
        onNode(button("Reported, thank you")).assertExists()
        // Once on its row and once as it is said aloud.
        onAllNodesWithText("Reported, thank you").assertCountEquals(2)
    }

    @Test
    fun theCloseButtonATapOutsideAndBackCloseTheDoor() = runComposeUiTest {
        val stage = app()

        described("More for photo by Rosa Delgado")
        described("Close")
        assertDoorShut(stage)

        described("More for photo by Rosa Delgado")
        onNodeWithTag("stage").performTouchInput { click(Offset(10f, 300f)) }
        waitForIdle()
        assertDoorShut(stage)

        described("More for photo by Rosa Delgado")
        back(stage)
        assertDoorShut(stage)
        assertEquals(0, stage.left)

        act(tab("Saved"))
        back(stage)
        assertEquals(1, stage.left)
    }

    @Test
    fun aBackSwipeSlidesTheDoorAndCancellingBringsItBack() = runComposeUiTest {
        val stage = app()
        described("More for photo by Rosa Delgado")

        mainClock.autoAdvance = false
        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backProgressed(NavigationEvent(progress = .5f))
        }
        repeat(30) { mainClock.advanceTimeByFrame() }
        assertTrue(abs(stage.state.door - .5f) < .03f, "${stage.state.door}")
        runOnIdle { stage.back.backCancelled() }
        repeat(2) { mainClock.advanceTimeByFrame() }
        assertTrue(stage.state.door in .45f..(.65f), "no jump: ${stage.state.door}")
        mainClock.autoAdvance = true
        waitForIdle()

        assertEquals(1f, stage.state.door)
        assertTrue(stage.state.doorOpen)
        assertEquals(0, stage.left)
    }

    // A node reached by a key is scrolled to; the clock is held, so no move waits for that.
    private fun ComposeUiTest.nextFocus(stage: Stage): SemanticsNode? {
        runOnIdle { stage.focus.moveFocus(FocusDirection.Next) }
        mainClock.advanceTimeByFrame()
        return onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()
    }

    @Test
    fun theShutDoorTakesNoFocus() = runComposeUiTest {
        val stage = app()
        mainClock.autoAdvance = false

        val shut = List(30) { nextFocus(stage) }.filterNotNull()
        assertTrue(shut.size > 10, "focus went to ${shut.size} places")
        val off = shut.map { it.positionInRoot.x }.filter { it >= Width }
        assertTrue(off.isEmpty(), "focus went off the stage: $off")

        onNodeWithContentDescription("More for photo by Rosa Delgado")
            .performSemanticsAction(SemanticsActions.OnClick)
        repeat(90) { mainClock.advanceTimeByFrame() }
        val close = onNodeWithContentDescription("Close").fetchSemanticsNode().id
        assertTrue(
            List(30) { nextFocus(stage)?.id }.contains(close),
            "the close button was never focused",
        )
    }

    // Android walks the nodes from the top one down, takes each one's bounds off what is left of
    // the screen, and hands TalkBack none that has nothing left.
    private fun ComposeUiTest.leftForAScreenReader(): List<String> {
        val taken = BooleanArray(Width * Height)
        val left = ArrayList<String>()
        fun walk(node: SemanticsNode) {
            val bounds = node.boundsInRoot
            val xs = max(0, bounds.left.roundToInt()) until min(Width, bounds.right.roundToInt())
            val ys = max(0, bounds.top.roundToInt()) until min(Height, bounds.bottom.roundToInt())
            if (ys.none { y -> xs.any { x -> !taken[y * Width + x] } }) return
            for (child in node.children.asReversed()) walk(child)
            val config = node.config
            if (config.none { it.key != SemanticsProperties.TestTag }) return
            left +=
                config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    ?: config.getOrNull(SemanticsProperties.Text)?.joinToString()
                    ?: config.getOrNull(SemanticsProperties.PaneTitle)?.let { "pane $it" }
                    ?: "-"
            for (y in ys) for (x in xs) taken[y * Width + x] = true
        }
        walk(onNodeWithTag("stage").fetchSemanticsNode())
        return left
    }

    @Test
    fun aScreenReaderReachesEverythingInSight() = runComposeUiTest {
        app()
        val home = leftForAScreenReader()
        val expected =
            listOf(
                Rosa,
                "Overlook",
                "Your profile",
                "Like photo by Rosa Delgado",
                "More for photo by Rosa Delgado",
                "Rosa Delgado",
                "Home",
                "You",
            )
        assertEquals(emptyList(), expected - home.toSet(), "left: $home")
        // The two live regions.
        assertEquals(2, home.count { it.isEmpty() }, "left: $home")

        described("More for photo by Rosa Delgado")
        val door = leftForAScreenReader()
        val onDoor =
            listOf("pane Saturday market haul", "Close", "Save photo", "Report photo", "Home")
        assertEquals(emptyList(), onDoor - door.toSet(), "left: $door")
    }

    @Test
    fun theTabsGroupIsAsBigAsTheirBar() = runComposeUiTest {
        val stage = app()

        val group = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))

        assertEquals(stage.state.layout!!.bar, group.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun thePagesBehindTheOpenDoorAreOutOfReach() = runComposeUiTest {
        val stage = app()
        described("More for photo by Rosa Delgado")

        onNodeWithContentDescription(Rosa).assertDoesNotExist()
        onNodeWithContentDescription("Like photo by Rosa Delgado").assertDoesNotExist()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).assertCountEquals(0)
        mainClock.autoAdvance = false
        val reached = List(30) { nextFocus(stage) }.filterNotNull().map { it.id }.toSet()
        // The avatar, the four tabs, the cross and the four rows.
        assertEquals(10, reached.size)
        mainClock.autoAdvance = true

        described("Close")
        onNodeWithContentDescription(Rosa).assertExists()
    }

    @Test
    fun aStageOfAnyHeightOpensAndClosesTheDoor() {
        for (height in listOf(60, 100, 150, 220, 300)) runComposeUiTest {
            val stage = app(height = height)
            onNodeWithContentDescription(Rosa).fetchSemanticsNode().let { photo ->
                runOnIdle { photo.config[SemanticsActions.CustomActions].single().action() }
            }
            waitForIdle()
            assertTrue(stage.state.doorOpen, "at $height")
            described("Close")
            assertDoorShut(stage)
        }
    }

    @Test
    fun anAccessibilityScrollMovesThePage() = runComposeUiTest {
        val stage = app()

        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).performSemanticsAction(
            SemanticsActions.ScrollBy,
        ) {
            it(0f, 300f)
        }
        waitForIdle()

        assertEquals(300f, stage.state.scroll(GlassTab.Home))
    }

    @Test
    fun withShadersOffNoShaderIsCompiled() = runComposeUiTest {
        val stage = app()

        assertEquals(0, stage.compiled)
    }

    @Test
    fun withShadersOnTheShaderIsAskedFor() = runComposeUiTest {
        val stage = app(shaders = true)

        assertTrue(stage.compiled > 0)
    }

    @Test
    fun theDoorsWindowShowsTheCaptionsUnderItAndNoLabels() = runComposeUiTest {
        val stage = app()
        val before = onNodeWithTag("stage").captureToImage().toPixelMap()
        described("More for photo by Rosa Delgado")
        mainClock.autoAdvance = false
        // Still, over the first caption and a row of the door.
        onNodeWithTag("stage").performTouchInput { down(Offset(140f, 476f)) }
        repeat(120) { mainClock.advanceTimeByFrame() }
        val held = onNodeWithTag("stage").captureToImage().toPixelMap()
        onNodeWithTag("stage").performTouchInput { up() }
        assertTrue(stage.state.doorOpen)

        var worst = 0f
        var written = 0
        for (y in 404 until 524) {
            for (x in 80 until 200) {
                if (hypot(x + .5f - 140f, y + .5f - 464f) > 60f) continue
                val a = before[x, y]
                val b = held[x, y]
                worst =
                    max(
                        worst,
                        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)),
                    )
                if (y > 440 && a.red < .5f && a.green < .5f && a.blue < .5f) written++
            }
        }
        assertTrue(written > 40, "no words under the window: $written dark pixels")
        assertTrue(worst * 255 <= 3f, "off by ${worst * 255}")
    }

    @Test
    fun theDoorsWordsStayAwayWhileAnOldWindowCloses() = runComposeUiTest {
        app()
        described("More for photo by Rosa Delgado")
        mainClock.autoAdvance = false
        val stage = onNodeWithTag("stage")
        stage.performTouchInput { down(Offset(140f, 476f)) }
        repeat(120) { mainClock.advanceTimeByFrame() }
        val held = stage.captureToImage().toPixelMap()
        stage.performTouchInput { up() }
        stage.performTouchInput { down(Offset(300f, 200f)) }
        repeat(2) { mainClock.advanceTimeByFrame() }
        val again = stage.captureToImage().toPixelMap()
        stage.performTouchInput { up() }

        var worst = 0f
        for (y in 424 until 504) {
            for (x in 100 until 180) {
                if (hypot(x + .5f - 140f, y + .5f - 464f) > 40f) continue
                val a = held[x, y]
                val b = again[x, y]
                worst =
                    max(
                        worst,
                        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)),
                    )
            }
        }
        assertTrue(worst * 255 <= 3f, "off by ${worst * 255}")
    }

    private fun ComposeUiTest.assertNothingClipped(width: Int, height: Int, where: String) {
        val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))
        val found = nodes.fetchSemanticsNodes()
        assertTrue(found.size >= 5, "$where: only ${found.size} texts")
        for (node in found) {
            val results = ArrayList<TextLayoutResult>()
            runOnIdle { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) }
            val text = node.config[SemanticsProperties.Text].joinToString()
            val result = results.single()
            assertFalse(result.hasVisualOverflow, "$where: \"$text\" is cut")
            val left = node.positionInRoot.x
            assertTrue(
                left >= -.5f && left + node.size.width <= width + .5f,
                "$where: \"$text\" is off the side of a $width x $height stage",
            )
        }
    }

    private fun nothingIsClipped(width: Int, height: Int, fontScale: Float) = runComposeUiTest {
        app(width, height, fontScale)
        val where = "${width}x$height at $fontScale"
        assertNothingClipped(width, height, "$where, Home")
        described("More for photo by Rosa Delgado")
        assertNothingClipped(width, height, "$where, the door")
        described("Close")
        for (name in listOf("Explore", "Saved", "You")) {
            act(tab(name))
            assertNothingClipped(width, height, "$where, $name")
        }
    }

    @Test fun nothingIsClippedAtTwiceTheTextSize() = nothingIsClipped(Width, Height, 2f)

    @Test fun nothingIsClippedOnAWideStage() = nothingIsClipped(640, 270, 1f)

    @Test fun nothingIsClippedOnAWideStageAtTwiceTheTextSize() = nothingIsClipped(640, 270, 2f)
}
