package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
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
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

private const val Pebble = "Creek bed, 1 photo"
private const val FirstPhoto = "South Rim, Arizona, October 4"
private const val Wait = 20_000L

@OptIn(ExperimentalTestApi::class)
class GeodeAlbumsUiTest {
    private val albums =
        listOf("Saturday hikes", "Biscuit", "Nana's garden", "Road trips", "Sunday kitchen")
            .mapIndexed { i, name -> GeodeAlbum(name, 100 + i, "files/geode/album_$i.webp") }

    private val photos =
        List(10) {
            GeodePhoto(
                if (it == 0) "South Rim, Arizona" else "Photo number $it",
                "October 4",
                "files/geode/photo_$it.webp",
            )
        }

    private class Stage {
        lateinit var state: GeodeState
        val pictures = GeodePictures()
        val back = DirectNavigationEventInput()
        var left = 0
        var size by mutableStateOf(IntSize.Zero)
        val owner = Owner()
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private fun ComposeUiTest.albums(
        width: Int = 360,
        height: Int = 744,
        fontScale: Float = 1f,
        shaders: Boolean = false,
        unlock: suspend () -> Boolean = { true },
    ): Stage {
        val stage = Stage()
        stage.size = IntSize(width, height)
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
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    onBackCompleted = { stage.left++ },
                )
                LabTheme {
                    Box(Modifier.size(stage.size.width.dp, stage.size.height.dp).testTag("stage")) {
                        stage.state = rememberGeodeState(photos, unlock)
                        GeodeAlbums(
                            stage.state,
                            albums,
                            "Creek bed",
                            photos,
                            pictures = stage.pictures,
                            sounds = SilentSoundPlayer,
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) {
            (if (shaders) stage.pictures.maps != null else stage.pictures.simple != null) &&
                stage.pictures.covers.isNotEmpty()
        }
        waitForIdle()
        return stage
    }

    private fun ComposeUiTest.openByAction(stage: Stage) {
        val actions =
            onNodeWithContentDescription(Pebble)
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Open private album"), actions.map { it.label })
        runOnIdle { actions.single().action() }
        waitUntil(timeoutMillis = Wait) { stage.state.opened && stage.state.photosReady }
        waitForIdle()
    }

    private fun ComposeUiTest.back(stage: Stage) {
        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backCompleted()
        }
        waitForIdle()
    }

    @Test
    fun theBackSwipeIsKeptOffThePebbleAndUnderAPush() {
        val layout = geodeAlbumsLayout(411f, 860f, 2f)
        assertEquals(layout.cells[GeodePebbleCell], layout.keepOff(closed = true, pushAt = null))
        assertNull(layout.keepOff(closed = false, pushAt = null))

        val band = assertNotNull(layout.keepOff(closed = false, pushAt = layout.area.center.y))
        assertEquals(200f, band.height)
        assertEquals(layout.area.center.y, band.center.y)
        assertEquals(layout.area.left to layout.area.right, band.left to band.right)

        val low = assertNotNull(layout.keepOff(closed = false, pushAt = layout.area.bottom))
        assertEquals(layout.area.bottom - 200f to layout.area.bottom, low.top to low.bottom)

        val short = geodeAlbumsLayout(600f, 180f, 2f)
        assertEquals(short.area, short.keepOff(closed = false, pushAt = 0f))
    }

    @Test
    fun thePebbleSaysItsLabelAndOpensByItsAction() = runComposeUiTest {
        val stage = albums()
        onNodeWithContentDescription(Pebble).assertExists()
        assertEquals(0, onAllNodesWithText("Creek bed").fetchSemanticsNodes().size)
        onNodeWithContentDescription("Saturday hikes, 100 photos").assertExists()
        onNodeWithContentDescription("New album").assertIsNotEnabled()
        onNodeWithContentDescription(FirstPhoto).assertDoesNotExist()

        openByAction(stage)

        assertEquals(GeodePhase.Open, stage.state.phase)
        onNodeWithText("Private album open. 10 photos").assertExists()
        onNodeWithContentDescription("Close").assertIsFocused()
        onNodeWithContentDescription(FirstPhoto).assertExists()
        onNodeWithContentDescription("Private, 10 photos").assertExists()
        onNodeWithContentDescription(Pebble).assertDoesNotExist()
        onNodeWithContentDescription("Saturday hikes, 100 photos").assertDoesNotExist()
    }

    @Test
    fun everyGestureHasAClickOrAnAction() = runComposeUiTest {
        val stage = albums()

        onNodeWithContentDescription(Pebble).performClick()
        waitForIdle()
        onNodeWithText(Pebble).assertExists()
        assertEquals(GeodePhase.Closed, stage.state.phase)

        openByAction(stage)
        onNodeWithContentDescription(FirstPhoto).performClick()
        waitForIdle()
        assertEquals(GeodePhase.Lifted, stage.state.phase)
        onNodeWithText(FirstPhoto).assertExists()
        val node = onNodeWithContentDescription(FirstPhoto).fetchSemanticsNode()
        assertEquals("Put the photo back", node.config[SemanticsActions.OnClick].label)

        onNodeWithContentDescription(FirstPhoto).performClick()
        waitForIdle()
        assertEquals(GeodePhase.Open, stage.state.phase)
        onNodeWithText("Photo back in its crystal").assertExists()

        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        assertEquals(GeodePhase.Closed, stage.state.phase)
        onNodeWithText("Closed. Creek bed, 1 photo").assertExists()
        onNodeWithContentDescription(Pebble).assertIsFocused()
        onNodeWithContentDescription(FirstPhoto).assertDoesNotExist()
    }

    private fun ComposeUiTest.assertOnStage(width: Int, height: Int) {
        val described = SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)
        val nodes = onAllNodes(described)
        val count = nodes.fetchSemanticsNodes().size
        assertTrue(count > 3, "$count nodes")
        for (i in 0 until count) {
            val bounds = nodes[i].getUnclippedBoundsInRoot()
            val name = nodes[i].fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
            assertTrue(
                bounds.left.value >= -.5f &&
                    bounds.top.value >= -.5f &&
                    bounds.right.value <= width + .5f &&
                    bounds.bottom.value <= height + .5f,
                "$name is off a $width x $height stage: $bounds",
            )
        }
    }

    private fun largeTypeStaysOnStage(width: Int, height: Int) = runComposeUiTest {
        val stage = albums(width, height, fontScale = 2f)
        assertOnStage(width, height)
        openByAction(stage)
        assertOnStage(width, height)
    }

    @Test fun largeTypeStaysOnASmallWideStage() = largeTypeStaysOnStage(320, 270)

    @Test fun largeTypeStaysOnAPhone() = largeTypeStaysOnStage(360, 744)

    @Test
    fun backLeavesWhileClosedOrChecking() = runComposeUiTest {
        val answer = CompletableDeferred<Boolean>()
        val stage = albums(unlock = { answer.await() })

        back(stage)
        assertEquals(1, stage.left)
        runOnIdle { stage.state.openByClick() }
        waitForIdle()
        assertEquals(GeodePhase.Checking, stage.state.phase)
        back(stage)
        assertEquals(2, stage.left)
    }

    @Test
    fun backPutsThePhotoBackThenShutsTheStoneUnderTheFinger() = runComposeUiTest {
        val stage = albums()
        openByAction(stage)
        onNodeWithContentDescription(FirstPhoto).performClick()
        waitForIdle()

        back(stage)
        assertEquals(GeodePhase.Open, stage.state.phase)

        mainClock.autoAdvance = false
        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backProgressed(NavigationEvent(progress = .5f))
        }
        repeat(60) { mainClock.advanceTimeByFrame() }
        assertTrue(abs(stage.state.open - .5f) < .03f, "${stage.state.open}")
        runOnIdle { stage.back.backCancelled() }
        repeat(2) { mainClock.advanceTimeByFrame() }
        assertTrue(stage.state.open in .45f..(.65f), "no jump: ${stage.state.open}")
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(1f, stage.state.open)

        back(stage)
        assertEquals(GeodePhase.Closed, stage.state.phase)
        assertEquals(0, stage.left)
    }

    @Test
    fun withShadersItDrawsAClosedAndAnOpenStone() = runComposeUiTest {
        val stage = albums(width = 120, height = 260, shaders = true)
        fun middle() =
            onNodeWithTag("stage").captureToImage().toPixelMap().let { map ->
                val area = geodeAlbumsLayout(120f, 260f, 1f).area
                map[area.center.x.toInt(), area.center.y.toInt()]
            }
        val closed = middle()

        // Every frame runs the shader in software, so only the opening's are drawn and none of
        // the light's long wander after it.
        mainClock.autoAdvance = false
        runOnIdle { stage.state.openByClick() }
        waitUntil(timeoutMillis = Wait) {
            mainClock.advanceTimeByFrame()
            stage.state.open >= 1f && stage.state.photosReady
        }

        assertTrue(middle() != closed)
    }

    @Test
    fun theSimpleVersionOpensWithNoAtlas() = runComposeUiTest {
        val stage = albums()

        openByAction(stage)

        assertNull(stage.state.photos)
    }

    @Test
    fun turningTheStageShutsItAtOnce() = runComposeUiTest {
        val stage = albums()
        openByAction(stage)
        mainClock.autoAdvance = false

        runOnIdle { stage.size = IntSize(744, 360) }
        repeat(2) { mainClock.advanceTimeByFrame() }

        assertEquals(GeodePhase.Closed, stage.state.phase)
        assertEquals(0f, stage.state.open)
        mainClock.autoAdvance = true
        openByAction(stage)
        runOnIdle { stage.size = IntSize(700, 340) }
        waitForIdle()
        assertEquals(GeodePhase.Open, stage.state.phase)
    }

    @Test
    fun aLineSaidAgainIsHeardAgainAndForgottenWithTheApp() = runComposeUiTest {
        val stage = albums()
        // Each announcement has to change a region that was empty.
        fun region() = onNodeWithText(Pebble).fetchSemanticsNode().id

        onNodeWithContentDescription(Pebble).performClick()
        waitForIdle()
        val first = region()
        onNodeWithContentDescription(Pebble).performClick()
        waitForIdle()
        assertNotEquals(first, region())

        runOnIdle { stage.owner.lifecycle.currentState = Lifecycle.State.STARTED }
        waitForIdle()

        onNodeWithText(Pebble).assertDoesNotExist()
    }

    @Test
    fun theKeysOpenTheStoneLiftAPhotoAndPutItBack() = runComposeUiTest {
        val stage = albums()
        fun press(on: String, key: Key) {
            onNodeWithContentDescription(on).performKeyInput { pressKey(key) }
            waitForIdle()
        }

        onNodeWithContentDescription(Pebble).requestFocus()
        press(Pebble, Key.Enter)
        waitUntil(timeoutMillis = Wait) { stage.state.opened && stage.state.photosReady }
        waitForIdle()

        onNodeWithContentDescription(FirstPhoto).requestFocus()
        press(FirstPhoto, Key.Spacebar)
        assertEquals(GeodePhase.Lifted, stage.state.phase)
        onNodeWithContentDescription(FirstPhoto).assertIsFocused()

        press(FirstPhoto, Key.Enter)
        assertEquals(GeodePhase.Open, stage.state.phase)
        onNodeWithContentDescription(FirstPhoto).assertIsFocused()
    }

    @Test
    fun theSwitcherGetsNoPictureUntilAShutStoneHasBeenDrawn() = runComposeUiTest {
        val owner = Owner()
        lateinit var state: GeodeState
        var kept = false
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                state = rememberGeodeState(photos) { true }
                val now = keptOutOfRecents(state)
                SideEffect { kept = now }
            }
        }
        waitForIdle()
        assertFalse(kept)

        runOnIdle { state.openByClick() }
        waitForIdle()
        assertTrue(kept)

        // Leaving the front shuts the stone before any frame of it shut is drawn.
        runOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            state.pause()
        }
        waitForIdle()
        assertTrue(kept)

        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        waitForIdle()
        assertFalse(kept)
    }
}
