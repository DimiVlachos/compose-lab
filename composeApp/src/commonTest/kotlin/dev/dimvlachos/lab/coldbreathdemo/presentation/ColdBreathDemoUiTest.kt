package dev.dimvlachos.lab.coldbreathdemo.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.App
import dev.dimvlachos.lab.coldbreathdemo.ColdBreathDemos
import dev.dimvlachos.lab.coldbreathdemo.presentation.components.ColdBreathDemo
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val Upright = DpSize(400.dp, 700.dp)
private val Sideways = DpSize(640.dp, 270.dp)

@OptIn(ExperimentalTestApi::class)
class ColdBreathDemoUiTest {
    private val script = ColdBreathDemos.all.single().script

    private fun ComposeUiTest.demo(
        state: DemoState,
        film: ColdBreathState,
        width: Dp = 400.dp,
        height: Dp = 700.dp,
        stage: () -> DpSize = { DpSize(width, height) },
    ): CoroutineScope {
        mainClock.autoAdvance = false
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalPixelShaders provides false) {
                LabTheme {
                    Box(Modifier.size(stage())) {
                        ColdBreathDemo(
                            state,
                            film,
                            reducedMotion = false,
                            preparing = EmptyCoroutineContext,
                        )
                    }
                }
            }
        }
        mainClock.advanceTimeBy(500)
        return scope
    }

    private fun ComposeUiTest.advanceUntil(what: String, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            check(waited < 60_000) { "$what never happened" }
            mainClock.advanceTimeBy(100)
            waited += 100
        }
    }

    @Test
    fun aNewDemoShowsPlayNotPause() = runComposeUiTest {
        val film = ColdBreathState(ColdBreathState.StartPosition)
        demo(DemoState(), film)

        onNodeWithContentDescription("Play").assertExists()
        onNodeWithContentDescription("Pause").assertDoesNotExist()
        onNodeWithContentDescription("Captions").assertIsOff()
        onNodeWithText("First Snow").assertExists()
        assertFalse(film.playing)
        assertEquals(0f, film.cold)
    }

    @Test
    fun theNodeThatSaysHowCaptionsStandIsThereBeforeItHasAnythingToSay() = runComposeUiTest {
        demo(DemoState(), ColdBreathState(ColdBreathState.StartPosition))

        onNodeWithTag("coldbreath.said").assertTextEquals("")
    }

    @Test
    fun ccAndPlayWorkByTheirSemantics() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val film = ColdBreathState(ColdBreathState.StartPosition)
            demo(DemoState(), film)

            onNodeWithContentDescription("Captions").performClick()
            advanceUntil("the cold") { film.cold == 1f }
            onNodeWithContentDescription("Captions").assertIsOn()
            onNodeWithText("Captions on").assertExists()

            onNodeWithContentDescription("Play").performClick()
            mainClock.advanceTimeBy(500)
            assertTrue(film.playing)
            onNodeWithContentDescription("Pause").assertExists()
        }

    @Test
    fun theFilmTurnsCaptionsByItsOwnActionAndSaysHowTheyStand() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val film = ColdBreathState(ColdBreathState.StartPosition)
            demo(DemoState(), film)
            fun film() = onNodeWithTag("coldbreath.film").fetchSemanticsNode().config

            assertEquals("Captions off", film()[SemanticsProperties.StateDescription])
            val action = film()[SemanticsActions.CustomActions].single()
            assertEquals("Turn captions on/off", action.label)
            runOnUiThread { action.action() }
            advanceUntil("the cold") { film.cold == 1f }

            assertEquals("Captions on", film()[SemanticsProperties.StateDescription])
            onNodeWithText("Smell that? Snow by morning.").assertExists()
        }

    @Test
    fun theScrubberSaysWhereTheFilmIsAndSeeks() = runComposeUiTest {
        val film = ColdBreathState(ColdBreathState.StartPosition)
        demo(DemoState(), film)
        fun scrubber() = onNodeWithTag("coldbreath.scrubber").fetchSemanticsNode().config

        assertEquals("3 of 40 seconds", scrubber()[SemanticsProperties.StateDescription])
        onNodeWithTag("coldbreath.scrubber").performSemanticsAction(SemanticsActions.SetProgress) {
            it(20f)
        }
        mainClock.advanceTimeBy(100)

        assertEquals(20f, film.position)
        assertEquals("20 of 40 seconds", scrubber()[SemanticsProperties.StateDescription])
    }

    @Test
    fun aWideStageKeepsTheTitleAndTheControlsInSight() = runComposeUiTest {
        demo(DemoState(), ColdBreathState(ColdBreathState.StartPosition), 640.dp, 270.dp)

        for (part in
            listOf(
                onNodeWithTag("coldbreath.title", useUnmergedTree = true),
                onNodeWithContentDescription("Captions"),
                onNodeWithContentDescription("Play"),
                onNodeWithTag("coldbreath.scrubber"),
            )) {
            val at = part.getUnclippedBoundsInRoot()
            assertTrue(at.left >= 0.dp && at.top >= 0.dp, "$at")
            assertTrue(at.right <= 640.dp && at.bottom <= 270.dp, "$at")
        }
    }

    @Test
    fun theTourEndsWarmAndPausedWhereItStarted() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val film = ColdBreathState(ColdBreathState.StartPosition)
            val scope = demo(state, film)
            val tour = scope.launch { script.play(state) }

            advanceUntil("the film playing") { film.playing }
            advanceUntil("the captions on") { film.cold > .4f }
            advanceUntil("the cold") { film.cold == 1f }
            advanceUntil("warm again") { film.cold == 0f }
            advanceUntil("the end of the tour") { tour.isCompleted }
            mainClock.advanceTimeBy(1_000)

            assertEquals(0f, film.cold)
            assertFalse(film.captionsOn)
            assertFalse(film.playing)
            assertTrue(
                abs(film.position - ColdBreathState.StartPosition) < .01f,
                "${film.position}",
            )
            assertTrue(film.settled)
            assertTrue(state.replay)
        }

    @Test
    fun aStageTurnedWhileTheFilmPlaysLeavesItPlaying() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            var stage by mutableStateOf(Upright)
            val film = ColdBreathState(ColdBreathState.StartPosition)
            demo(DemoState(), film, stage = { stage })
            onNodeWithContentDescription("Play").performClick()
            mainClock.advanceTimeBy(1_000)

            for (turned in listOf(Sideways, Upright)) {
                val before = film.position
                stage = turned
                mainClock.advanceTimeBy(500)

                assertTrue(film.playing, "paused at $turned")
                assertEquals(before + .5f, film.position, .05f)
            }
        }

    @Test
    fun aStageTurnedUnderTheToursFingerLeavesTheTourToItsEnd() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            var stage by mutableStateOf(Upright)
            val state = DemoState(replay = true)
            val film = ColdBreathState(ColdBreathState.StartPosition)
            val scope = demo(state, film, stage = { stage })
            val tour = scope.launch { script.play(state) }
            advanceUntil("the hand pulling") { film.cold > .2f }

            val before = film.position
            stage = Sideways
            mainClock.advanceTimeBy(500)

            assertTrue(film.playing)
            assertEquals(before + .5f, film.position, .05f)
            advanceUntil("the cold") { film.cold == 1f }
            advanceUntil("the hand pushing") { film.cold < .8f }
            stage = Upright
            advanceUntil("warm again") { film.cold == 0f }
            advanceUntil("the end of the tour") { tour.isCompleted }
            assertTrue(state.replay)
            assertFalse(film.playing)
            assertEquals(ColdBreathState.StartPosition, film.position, .01f)
        }

    @Test
    fun aTourThatGivesUpWaitingPutsTheFilmBackAsItStarted() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val film = ColdBreathState(ColdBreathState.StartPosition)
            val scope = demo(state, film)
            scope.launch { script.play(state) }
            advanceUntil("the cold") { film.cold == 1f }

            // Paused from outside, the line the tour waits for never settles.
            film.togglePlay()
            advanceUntil("the tour giving up") { !state.replay }
            mainClock.advanceTimeBy(1_000)

            assertEquals(0f, film.cold)
            assertFalse(film.captionsOn)
            assertFalse(film.playing)
            assertEquals(ColdBreathState.StartPosition, film.position, .01f)
        }

    @Test
    fun aTapOnTheFilmTakesOverFromTheTourWithoutPausing() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val film = ColdBreathState(ColdBreathState.StartPosition)
            val scope = demo(state, film)
            val tour = scope.launch { script.play(state) }
            advanceUntil("the hand pulling") { film.cold > .2f }

            onNodeWithTag("coldbreath.film").performTouchInput {
                down(Offset(width / 2f, height / 2f))
                up()
            }
            mainClock.advanceTimeBy(500)

            assertFalse(state.replay)
            assertTrue(film.playing)
            advanceUntil("the end of the script") { tour.isCompleted }
            assertTrue(film.playing)
        }

    @Test
    fun backWithCaptionsOnLeavesTheDemo() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            mainClock.autoAdvance = false
            val input = DirectNavigationEventInput()
            setContent {
                val owner = rememberNavigationEventDispatcherOwner(parent = null)
                DisposableEffect(owner) {
                    owner.navigationEventDispatcher.addInput(input)
                    onDispose { owner.navigationEventDispatcher.removeInput(input) }
                }
                CompositionLocalProvider(
                    LocalNavigationEventDispatcherOwner provides owner,
                    LocalPixelShaders provides false,
                ) {
                    App(initialDemoId = "coldbreath.captions", record = false, label = false)
                }
            }
            mainClock.advanceTimeBy(500)
            onNodeWithContentDescription("Captions").performClick()
            mainClock.advanceTimeBy(500)
            onNodeWithContentDescription("Captions").assertIsOn()

            runOnUiThread { input.backCompleted() }
            mainClock.advanceTimeBy(1_000)

            onNodeWithText("compose-lab").assertExists()
            onNodeWithTag("coldbreath.film").assertDoesNotExist()
        }
}
