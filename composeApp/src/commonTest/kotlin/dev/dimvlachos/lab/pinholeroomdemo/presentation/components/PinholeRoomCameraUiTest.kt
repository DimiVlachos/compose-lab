package dev.dimvlachos.lab.pinholeroomdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.camera.CameraAccess
import dev.dimvlachos.lab.core.camera.FakeMirrorCamera
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomState
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeSizes
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeSource
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeTimeline
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeWords
import dev.dimvlachos.lab.demo.presentation.screen.takeOverOnTouch
import dev.dimvlachos.lab.pinholeroomdemo.PinholeRoomDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val Tick = 50L
private const val Live = "Your camera is on. Treeline would name the tree here"

@OptIn(ExperimentalTestApi::class)
class PinholeRoomCameraUiTest {
    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private val owner = Owner()
    private val room = PinholeRoomState()
    private var access by mutableStateOf<CameraAccess>(CameraAccess.Unavailable)
    private var asks = 0
    private var settingsOpened = 0
    private lateinit var scope: CoroutineScope
    private var onStage by mutableStateOf(true)

    private fun askable() = CameraAccess.Askable { asks++ }

    private fun blocked() = CameraAccess.Blocked { settingsOpened++ }

    private fun ComposeUiTest.show(
        state: DemoState = DemoState(),
        reducedMotion: Boolean = false,
    ) {
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalLifecycleOwner provides owner,
            ) {
                // As the demo's screen holds it: a touch ends the tour before the room sees it.
                Box(
                    Modifier.size(360.dp, 640.dp).testTag("stage").takeOverOnTouch(state.replay) {
                        state.endReplay()
                    },
                ) {
                    if (onStage) {
                        PinholeRoomDemo(
                            state,
                            cameraAccess = { if (it) access else CameraAccess.Unavailable },
                            room = room,
                            reducedMotion = reducedMotion,
                        )
                    }
                }
            }
        }
        pass(200)
    }

    private fun ComposeUiTest.pass(millis: Long) = mainClock.advanceTimeBy(millis)

    private fun ComposeUiTest.until(what: String, done: () -> Boolean) {
        var waited = 0L
        while (!done() && waited < 20_000L) {
            pass(Tick)
            waited += Tick
        }
        assertTrue(done(), "$what: tau ${room.tau} dir ${room.dir} picture ${room.picture}")
    }

    private fun ComposeUiTest.answer(with: CameraAccess) {
        runOnIdle { access = with }
        pass(100)
    }

    private fun ComposeUiTest.slide() {
        val hole = room.layout!!.hole
        onNodeWithTag("stage").performTouchInput {
            down(hole)
            repeat(6) { moveBy(Offset(PinholeSizes.Slide / 6, 0f), delayMillis = 60) }
            up()
        }
        pass(100)
    }

    private fun ComposeUiTest.press(description: String) {
        onNodeWithContentDescription(description).performClick()
        pass(100)
    }

    // As a screen reader does it, with no touch for the screen to see.
    private fun ComposeUiTest.act(description: String) {
        onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnClick)
        pass(100)
    }

    private fun ComposeUiTest.announced() =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString { it.text }

    private fun ComposeUiTest.leaveAndComeBack() {
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        pass(200)
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        pass(200)
    }

    // The tour is playing, its finger still on the way to the shut cover.
    private fun ComposeUiTest.watch(with: CameraAccess): DemoState {
        access = with
        val state = DemoState(replay = true)
        show(state)
        scope.launch { PinholeRoomDemos.all.single().script.play(state) }
        pass(500)
        assertEquals(0f, room.tau)
        return state
    }

    private fun ComposeUiTest.seeOpen() {
        until("open") { room.tau == PinholeTimeline.End && room.picture == 1f }
        pass(100)
    }

    private fun ComposeUiTest.seeShut() {
        until("shut") { room.tau == 0f && room.dir == 0 }
        pass(100)
    }

    private fun ComposeUiTest.pixel(x: Int, y: Int): Color =
        onNodeWithTag("stage").captureToImage().toPixelMap()[x, y]

    private fun Color.isMagenta() = red > .8f && green < .2f && blue > .8f

    // The middle of the viewfinder, clear of the scrims and the words.
    private fun ComposeUiTest.viewfinder() = pixel(180, 300)

    private fun ComposeUiTest.live(): FakeMirrorCamera {
        val camera = FakeMirrorCamera()
        access = CameraAccess.Granted(camera)
        show()
        slide()
        seeOpen()
        until("magenta") { viewfinder().isMagenta() }
        return camera
    }

    @Test
    fun aGrantedCameraFillsTheWallAndThenTheViewfinder() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = FakeMirrorCamera()
            access = CameraAccess.Granted(camera)
            show()
            assertEquals(0, camera.starts)
            slide()
            until("the wall") { room.tau > 1.9f }
            val wall = room.layout!!.room(room.tau).wall.center
            val seen = pixel(wall.x.toInt(), wall.y.toInt())
            assertTrue(seen.red > .4f && seen.blue > .4f && seen.green < .3f, "the wall: $seen")
            seeOpen()
            assertTrue(viewfinder().isMagenta(), "${viewfinder()}")
            assertEquals(1, camera.starts)
            assertEquals(1, camera.running)
            onNodeWithContentDescription(Live).assertExists()
            onNodeWithContentDescription("Sugar maple", substring = true).assertDoesNotExist()
            // A new wrapper around the same camera must not restart it.
            answer(CameraAccess.Granted(camera))
            assertEquals(1, camera.starts)
        }

    @Test
    fun aThumbOnTheHoleReleasesTheCameraAndForgetsItsFrame() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            onNodeWithTag("stage").performTouchInput { down(room.layout!!.hole) }
            until("dark") { room.tau == 0f }
            pass(800)
            assertEquals(0, camera.running)
            assertFalse(camera.showing)
            onNodeWithTag("stage").performTouchInput { up() }
            seeOpen()
            assertEquals(2, camera.starts)
            assertEquals(1, camera.running)
        }

    @Test
    fun turningTheRoomOffStopsTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            press("Camera")
            seeShut()
            pass(800)
            assertEquals(0, camera.running)
            assertFalse(camera.showing)
        }

    @Test
    fun leavingTheScreenStopsTheCameraAndComingBackStartsIt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
            pass(200)
            assertEquals(0, camera.running)
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            pass(200)
            assertEquals(1, camera.running)
            assertEquals(2, camera.starts)
        }

    @Test
    fun aSlideAsksOnceAndWaitsAjarWithNothingOnTheWall() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access = askable()
            show()
            slide()
            assertEquals(1, asks)
            pass(2_000)
            assertEquals(.3f, room.tau, .01f)
            assertEquals(0f, room.picture)
            slide()
            press("Camera")
            assertEquals(1, asks)
            answer(askable())
            seeShut()
            assertEquals(PinholeWords.Refused, room.words)
            assertEquals(1, asks)
        }

    @Test
    fun allowAsksOnceEvenTappedTwiceAndAGrantOpensTheRoom() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access = askable()
            show()
            press("Allow camera")
            press("Allow camera")
            assertEquals(1, asks)
            val camera = FakeMirrorCamera()
            answer(CameraAccess.Granted(camera))
            seeOpen()
            assertEquals(1, camera.starts)
            assertEquals(1, asks)
        }

    @Test
    fun notNowNeverAsks() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access = askable()
            show()
            press("Not now")
            pass(2_000)
            assertEquals(0, asks)
            assertEquals(0f, room.tau)
        }

    @Test
    fun refusedForGoodOnlyTheButtonGoesToSettings() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access = blocked()
            show()
            assertEquals(PinholeWords.Settings, room.words)
            slide()
            seeShut()
            assertEquals(0, asks)
            assertEquals(0, settingsOpened)
            press("Open settings")
            assertEquals(1, settingsOpened)
            val camera = FakeMirrorCamera()
            answer(CameraAccess.Granted(camera))
            pass(2_000)
            assertEquals(PinholeWords.Ask, room.words)
            assertEquals(0f, room.tau)
            assertEquals(0, camera.starts)
            onNodeWithContentDescription("Allow camera").assertExists()
        }

    @Test
    fun aRefusalForGoodShutsTheRoomWithTheSettingsWords() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access = askable()
            show()
            slide()
            answer(blocked())
            seeShut()
            assertEquals(PinholeWords.Settings, room.words)
            assertEquals(0, settingsOpened)
        }

    private fun ComposeUiTest.playTheTourOf(state: DemoState) {
        val camera = FakeMirrorCamera()
        access = CameraAccess.Granted(camera)
        show(state)
        val job = scope.launch { PinholeRoomDemos.all.single().script.play(state) }
        var opened = false
        var waited = 0L
        while (!job.isCompleted && waited < 60_000L) {
            pass(Tick)
            waited += Tick
            if (room.tau == PinholeTimeline.End) opened = true
        }
        assertTrue(job.isCompleted && opened, "the tour never played out")
        assertEquals(0, camera.starts)
    }

    @Test
    fun aRecordedTourNeverStartsTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) { playTheTourOf(DemoState(recording = true)) }

    @Test
    fun aWatchedTourNeverStartsTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) { playTheTourOf(DemoState(replay = true)) }

    @Test
    fun theCameraStaysOffUntilATourCutShortHasBeenDarkAndOpenedAgain() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = FakeMirrorCamera()
            access = CameraAccess.Granted(camera)
            val state = DemoState(replay = true)
            show(state)
            scope.launch { PinholeRoomDemos.all.single().script.play(state) }
            until("the tour opens") { room.tau == PinholeTimeline.End }
            onNodeWithTag("stage").performTouchInput {
                down(Offset(8f, 8f))
                up()
            }
            pass(3_000)
            assertFalse(state.replay)
            assertEquals(PinholeTimeline.End, room.tau)
            assertEquals(0, camera.starts)
            press("Camera")
            seeShut()
            press("Camera")
            seeOpen()
            assertEquals(1, camera.starts)
        }

    @Test
    fun aSlideThatEndsTheTourAsksForTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = watch(askable())
            slide()
            assertFalse(state.replay)
            assertEquals(1, asks)
            assertEquals(PinholeSource.Live, room.source)
        }

    @Test
    fun aSlideThatEndsTheTourShowsAnAllowedCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = FakeMirrorCamera()
            watch(CameraAccess.Granted(camera))
            val hole = room.layout!!.hole
            onNodeWithTag("stage").performTouchInput { down(hole) }
            // Held still long enough for the screen to take the camera up.
            pass(200)
            onNodeWithTag("stage").performTouchInput {
                repeat(6) { moveBy(Offset(PinholeSizes.Slide / 6, 0f), delayMillis = 60) }
            }
            pass(100)
            assertEquals(1, camera.starts, "not started under the finger")
            onNodeWithTag("stage").performTouchInput { up() }
            seeOpen()
            assertEquals(PinholeSource.Live, room.source)
            assertEquals(1, camera.starts)
        }

    @Test
    fun theCameraSwitchThatEndsTheTourAsksForTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = watch(askable())
            act("Camera")
            assertFalse(state.replay)
            assertEquals(1, asks)
            assertEquals(PinholeSource.Live, room.source)
        }

    @Test
    fun theAllowButtonThatEndsTheTourAsksForTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = watch(askable())
            act("Allow camera")
            assertFalse(state.replay)
            assertEquals(1, asks)
            assertEquals(PinholeSource.Live, room.source)
        }

    @Test
    fun withReducedMotionAHeldThumbReleasesTheCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = FakeMirrorCamera()
            access = CameraAccess.Granted(camera)
            show(reducedMotion = true)
            act("Camera")
            seeOpen()
            onNodeWithTag("stage").performTouchInput { down(room.layout!!.hole) }
            pass(800)
            assertEquals(0f, room.tau)
            assertEquals(0, camera.running)
            assertFalse(camera.showing)
            onNodeWithTag("stage").performTouchInput { up() }
            seeOpen()
            assertEquals(2, camera.starts)
            assertEquals(1, camera.running)
        }

    @Test
    fun aCameraTurnedOffStaysOffWhenTheScreenComesBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            press("Camera")
            pass(400)
            assertTrue(room.tau > 0f, "shut before the screen was left")
            leaveAndComeBack()
            assertEquals(1, camera.starts)
            assertEquals(0, camera.running)
            seeShut()
            pass(800)
            assertFalse(camera.showing)
        }

    @Test
    fun aThumbTheSystemTakesAwayInTheDarkLeavesTheCameraOff() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            onNodeWithTag("stage").performTouchInput { down(room.layout!!.hole) }
            until("dark") { room.tau == 0f }
            onNodeWithTag("stage").performTouchInput { cancel() }
            pass(3_000)
            assertEquals(0f, room.tau)
            assertEquals(1, camera.starts)
            assertEquals(0, camera.running)
        }

    @Test
    fun aStreetStandingInForTheCameraIsNotAnnouncedAsTheCameraOn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access =
                CameraAccess.Granted(
                    FakeMirrorCamera(failure = IllegalStateException("in use")),
                )
            show()
            slide()
            until("the street") { room.tau == PinholeTimeline.End && room.dir == 0 }
            pass(200)
            assertEquals("Camera off. Drawn street: sugar maple, 96 percent match", announced())
        }

    @Test
    fun aDropoutBeforeTheRoomIsOpenIsNotAnnouncedAsOn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = FakeMirrorCamera()
            access = CameraAccess.Granted(camera)
            show()
            slide()
            until("the wall") { room.tau > 2f }
            runOnIdle { camera.dropOut() }
            until("open") { room.tau == PinholeTimeline.End && room.dir == 0 }
            pass(200)
            assertFalse("Your camera is on" in announced(), announced())
            runOnIdle { camera.recover() }
            pass(200)
            assertEquals(Live, announced())
        }

    @Test
    fun aSecondTryAfterARefusalForGoodIsAnnouncedAgain() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            access = blocked()
            show()
            var before = announced()
            repeat(2) {
                act("Camera")
                seeShut()
                val now = announced()
                assertTrue("phone’s settings" in now, now)
                assertTrue(now != before, "nothing new to read on try ${it + 1}")
                before = now
            }
        }

    @Test
    fun theLivePictureStaysOutOfRecentsUntilItIsForgotten() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            assertTrue(camera.outOfRecents)
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
            pass(200)
            assertTrue(camera.outOfRecents, "the last frame is still on the screen")
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            pass(200)
            press("Camera")
            seeShut()
            pass(800)
            assertFalse(camera.outOfRecents)
        }

    @Test
    fun leavingTheDemoLetsRecentsHaveTheScreenAgain() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            assertTrue(camera.outOfRecents)
            runOnIdle { onStage = false }
            pass(200)
            assertFalse(camera.outOfRecents)
        }

    private fun ComposeUiTest.endsOnTheStreetForGood(camera: FakeMirrorCamera) {
        access = CameraAccess.Granted(camera)
        show()
        slide()
        until("the street") { room.tau == PinholeTimeline.End && room.picture == 1f }
        assertEquals(PinholeSource.Street, room.source)
        assertEquals(0, camera.running)
        assertFalse(camera.showing)
        press("Camera")
        seeShut()
        press("Camera")
        seeOpen()
        assertEquals(1, camera.starts)
    }

    @Test
    fun aCameraThatThrowsAtOnceLeavesTheStreet() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            endsOnTheStreetForGood(FakeMirrorCamera(failure = IllegalStateException("in use")))
        }

    @Test
    fun aCameraWithNoFrameInFourSecondsLeavesTheStreet() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            endsOnTheStreetForGood(FakeMirrorCamera(starting = true))
        }

    @Test
    fun aCameraThatBreaksFadesOutAndShutsTheRoom() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            runOnIdle { camera.breakDown() }
            pass(150)
            assertTrue(camera.showing, "forgotten before it faded")
            assertTrue(room.picture > 0f && room.picture < 1f, "${room.picture}")
            seeShut()
            pass(200)
            assertEquals(PinholeWords.Stopped, room.words)
            assertEquals(0, camera.running)
            assertFalse(camera.showing)
            press("Camera")
            seeOpen()
            assertEquals(PinholeSource.Street, room.source)
            assertEquals(1, camera.starts)
        }

    @Test
    fun aCameraThatDropsOutGoesToTheBareWallAndBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            runOnIdle { camera.dropOut() }
            until("bare") { room.picture == 0f }
            pass(5_000)
            assertFalse(viewfinder().isMagenta())
            onNodeWithContentDescription(Live).assertDoesNotExist()
            assertTrue(camera.showing)
            assertEquals(1, camera.running)
            assertEquals(PinholeTimeline.End, room.tau)
            runOnIdle { camera.recover() }
            seeOpen()
            until("magenta again") { viewfinder().isMagenta() }
            onNodeWithContentDescription(Live).assertExists()
        }

    @Test
    fun aDropoutLeftOverFromBeforeTheHoleWasCoveredDoesNotHideTheNextPicture() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            runOnIdle { camera.dropOut() }
            until("bare") { room.picture == 0f }
            press("Camera")
            seeShut()
            pass(800)
            press("Camera")
            seeOpen()
            until("magenta") { viewfinder().isMagenta() }
        }

    @Test
    fun aGrantTakenAwayShutsTheRoomAndForgetsTheFrame() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val camera = live()
            answer(askable())
            assertFalse(camera.showing)
            seeShut()
            assertEquals(0, camera.running)
            assertEquals(0, asks)
        }
}
