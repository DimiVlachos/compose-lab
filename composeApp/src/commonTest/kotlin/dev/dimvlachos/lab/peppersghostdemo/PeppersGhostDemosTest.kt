@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.peppersghostdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.peppersghost.ChairPlace
import dev.dimvlachos.lab.core.presentation.components.peppersghost.GhostStage
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostSpots
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostState
import dev.dimvlachos.lab.core.presentation.components.peppersghost.Velvet
import dev.dimvlachos.lab.core.presentation.components.peppersghost.tallGhostLayout
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.peppersghostdemo.presentation.components.PeppersGhostDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class PeppersGhostDemosTest {
    private val demo = PeppersGhostDemos.all.single()
    private val room = PeppersGhostState()
    private val state = DemoState(replay = true)
    private val back = DirectNavigationEventInput()
    private lateinit var scope: CoroutineScope

    @Test
    fun itIsOneTallDemoTheCatalogFinds() {
        assertEquals("peppersghost.room", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.ThreeD),
            demo.tags,
        )
        assertSame(demo, Catalog.find("peppersghost.room"))
    }

    @Test
    fun theScriptLiftsMovesRecoloursAndLowers() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(lift)",
                "tapControl(move)",
                "tapControl(velvets)",
                "tapControl(lower)",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theStepsTakeTurns() {
        val steps = demo.script.steps.sortedBy { it.at }
        for ((a, b) in steps.zipWithNext()) {
            assertTrue(a.at + a.lasts <= b.at, "${a.at} + ${a.lasts} runs into ${b.at}")
        }
    }

    private fun ComposeUiTest.playTheTour(): Job {
        registerComposeGraphics()
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f, 1f),
                LocalPixelShaders provides false,
            ) {
                val owner = rememberNavigationEventDispatcherOwner(parent = null)
                DisposableEffect(owner) {
                    owner.navigationEventDispatcher.addInput(back)
                    onDispose { owner.navigationEventDispatcher.removeInput(back) }
                }
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    Box(Modifier.requiredSize(360.dp, 700.dp).testTag("stage")) {
                        PeppersGhostDemo(state, room = room, reducedMotion = false)
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()
        waitUntil(timeoutMillis = 60_000) {
            mainClock.advanceTimeByFrame()
            room.pictured
        }
        return scope.launch { demo.script.play(state) }
    }

    private fun ComposeUiTest.runUntil(done: () -> Boolean, watch: () -> Unit = {}) {
        var waited = 0
        while (!done()) {
            assertTrue(waited < 60_000, "still waiting after a minute of the tour")
            mainClock.advanceTimeBy(64)
            waited += 64
            watch()
        }
    }

    private fun assertAPhotoInMossAtHome() {
        assertEquals(0f, room.p)
        assertEquals(GhostStage.Photo, room.stage)
        assertEquals(Velvet.Moss, room.velvet)
        assertEquals(ChairPlace.Home, room.place)
    }

    @Test
    fun theTourShowsEveryFeatureAndEndsWhereItBegan() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stages = mutableListOf<GhostStage>()
            val velvets = mutableSetOf<Velvet>()
            var farthest = 0f
            val job = playTheTour()
            assertAPhotoInMossAtHome()
            runUntil({ job.isCompleted }) {
                if (stages.lastOrNull() != room.stage) stages += room.stage
                velvets += room.velvet
                farthest = maxOf(farthest, kotlin.math.abs(room.place.x - ChairPlace.Home.x))
            }
            assertTrue(GhostStage.Ghost in stages, "$stages")
            assertTrue(GhostStage.Lit in stages, "$stages")
            assertEquals(setOf(Velvet.Moss, Velvet.Rust), velvets)
            assertTrue(farthest > .1f, "the chair moved $farthest m")
            mainClock.advanceTimeBy(1_000)
            assertAPhotoInMossAtHome()
        }

    @Test
    fun aTouchStopsItAndTheFingerHasTheHero() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val job = playTheTour()
            runUntil({ room.p > .2f })
            val stage = onNodeWithTag("stage")
            stage.performTouchInput { down(Offset(120f, 400f)) }
            mainClock.advanceTimeByFrame()
            assertFalse(state.replay)
            repeat(8) { i ->
                stage.performTouchInput { moveTo(Offset(120f, 400f - 40 * (i + 1)), 120) }
                mainClock.advanceTimeBy(120)
            }
            mainClock.advanceTimeBy(1_000)
            assertTrue(room.p > .9f, "the finger lifted it to ${room.p}")
            stage.performTouchInput {
                advanceEventTime(200)
                up()
            }
            val velvets = mutableSetOf<Velvet>()
            runUntil({ job.isCompleted }) { velvets += room.velvet }
            assertEquals(setOf(Velvet.Moss), velvets)
            assertEquals(1f, room.p, "the script did not lower it")
        }

    private fun ComposeUiTest.assertBackEndsTheTour(until: () -> Boolean) {
        val job = playTheTour()
        runUntil(until)
        runOnUiThread { back.backCompleted() }
        mainClock.advanceTimeByFrame()
        assertFalse(state.replay)
        var farthest = 0f
        val velvets = mutableSetOf(Velvet.Moss)
        runUntil({ job.isCompleted }) {
            velvets += room.velvet
            if (room.stage == GhostStage.Photo) {
                farthest = maxOf(farthest, kotlin.math.abs(room.place.x - ChairPlace.Home.x))
            }
        }
        mainClock.advanceTimeBy(5_000)
        assertEquals(setOf(Velvet.Moss), velvets)
        assertEquals(0f, farthest, "a chair that is not there was dragged")
        assertAPhotoInMossAtHome()
    }

    @Test
    fun backWhileThePhotoIsLiftedEndsTheTour() =
        runComposeUiTest(testTimeout = SlowUiTest) { assertBackEndsTheTour { room.p > .2f } }

    @Test
    fun backWhileTheChairIsCarriedEndsTheTour() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            assertBackEndsTheTour { room.place != ChairPlace.Home }
        }

    @Test
    fun aBackSwipeEndsTheTourAsItStarts() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            playTheTour()
            runUntil({ room.p > .2f })
            runOnUiThread {
                back.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = 0f))
                back.backProgressed(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = .3f))
            }
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            assertFalse(state.replay)
        }

    @Test
    fun whereverTheHandHasLetGoAFingerCanTakeTheLift() = runTest {
        val frames = BroadcastFrameClock()
        val spots = PeppersGhostSpots().apply { layout = tallGhostLayout(360f, 500f) }
        val hand = PeppersGhostHand(room, spots, SilentSoundPlayer)
        val job = launch(frames) { hand.play(PeppersGhostDemos.Lift) }
        var pressed = false
        var frame = 0L
        while (!job.isCompleted && !(pressed && !hand.down)) {
            pressed = hand.down
            frames.sendFrame(++frame * 16_000_000)
            advanceTimeBy(16)
            runCurrent()
        }
        assertTrue(pressed && !hand.down, "the hand let go")
        hand.stop()
        assertTrue(room.holdLift(), "the finger is left out")
        job.cancel()
    }
}
