package dev.dimvlachos.lab.snowfootprintsdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFootprintsState
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowScene
import dev.dimvlachos.lab.snowfootprintsdemo.SnowFootprintsDemos
import dev.dimvlachos.lab.snowfootprintsdemo.SnowFootprintsWalk
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class SnowFootprintsDemoUiTest {
    private val scene = SnowScene(SnowFootprintsState(SnowFootprintsWalk.names, random = Random(7)))
    private val snow = scene.state
    private lateinit var scope: CoroutineScope

    private fun ComposeUiTest.show(state: DemoState) {
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.requiredSize(427.dp, 844.dp)) {
                SnowFootprintsDemo(state, scene, bakeOn = EmptyCoroutineContext)
            }
        }
        mainClock.advanceTimeBy(1_000)
    }

    private fun ComposeUiTest.tapOpenSnow() {
        onNodeWithContentDescription("Map under snow.", substring = true).performTouchInput {
            click(Offset(120.dp.toPx(), 600.dp.toPx()))
        }
    }

    @Test
    fun stopSaysSharingEndedAndOffersToShareAgain() = runComposeUiTest {
        show(DemoState())

        onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(500)

        onNodeWithText("Sharing ended").assertExists()
        onNodeWithText("Share again").assertExists()
    }

    @Test
    fun theAddTimeActionRaisesTheMinutes() = runComposeUiTest {
        show(DemoState())

        onNodeWithContentDescription("Brush the snow off Ben’s trail to add time")
            .performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(6_000)

        assertTrue(snow.minutesLeft > 57f, "${snow.minutesLeft}")
    }

    @Test
    fun aRealTouchEndsTheReplay() = runComposeUiTest {
        val state = DemoState(replay = true)
        show(state)

        tapOpenSnow()

        assertFalse(state.replay)
    }

    @Test
    fun theScriptedSweepBuysTimeAndLeavesSharingOn() = runComposeUiTest {
        val state = DemoState(replay = true)
        show(state)

        scope.launch { state.tapControl(SnowFootprintsDemos.Sweep) }
        mainClock.advanceTimeBy(9_000)

        assertTrue(snow.sharing)
        assertFalse(snow.held)
        assertTrue(snow.minutesLeft > 34f && snow.minutesLeft < 60f, "${snow.minutesLeft}")
    }

    @Test
    fun aRealFingerStopsTheSweepingHandForGood() = runComposeUiTest {
        val state = DemoState(replay = true)
        show(state)
        scope.launch { state.tapControl(SnowFootprintsDemos.Sweep) }
        mainClock.advanceTimeBy(3_500)
        assertTrue(snow.held)

        tapOpenSnow()
        mainClock.advanceTimeBy(100)
        assertFalse(snow.held)
        val minutes = snow.minutesLeft
        mainClock.advanceTimeBy(6_000)

        assertFalse(snow.held)
        assertTrue(snow.minutesLeft < minutes + 1f, "$minutes then ${snow.minutesLeft}")
    }

    @Test
    fun theTourFillsTheHourBuriesTheTrailAndSharesItAgain() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            show(state)
            val run = scope.launch { SnowFootprintsDemos.all.single().script.play(state) }
            fun advanceUntil(what: String, done: () -> Boolean) {
                var waited = 0
                while (!done()) {
                    check(waited < 40_000) { "$what never happened" }
                    mainClock.advanceTimeBy(100)
                    waited += 100
                }
            }

            advanceUntil("the full hour") { snow.minutesLeft > 57f }
            assertTrue(snow.sharing)
            advanceUntil("Stop") { !snow.sharing }
            advanceUntil("the buried trail") { snow.cover == 1f }
            advanceUntil("Share again") { snow.sharing }
            advanceUntil("the end of the tour") { run.isCompleted }

            assertEquals(0f, snow.cover)
            assertTrue(snow.prints.isNotEmpty())
            assertTrue(state.replay)
        }

    @Test
    fun theScriptedFingerFindsStop() = runComposeUiTest {
        show(DemoState())

        // The test's window is shorter than the stage, which then starts above its top.
        val stage =
            onNodeWithContentDescription("Map under snow.", substring = true)
                .getUnclippedBoundsInRoot()
        val stop = onNodeWithText("Stop").getUnclippedBoundsInRoot()
        val at = checkNotNull(scene.toggleAt)

        assertTrue(stage.left + at.x.dp in stop.left..stop.right, "$at in $stop from $stage")
        assertTrue(stage.top + at.y.dp in stop.top..stop.bottom, "$at in $stop from $stage")
    }

    @Test
    fun onlyTheFirstRecordedRunPutsTheTrailBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(recording = true)
            show(state)
            val script = SnowFootprintsDemos.all.single().script

            val first = scope.launch { script.play(state) }
            mainClock.advanceTimeBy(45_000)
            assertTrue(first.isCompleted)
            assertTrue(snow.minutesLeft < 34f, "${snow.minutesLeft}")
            assertTrue(snow.prints.none { it.swept })
            assertEquals(1f, scene.arrival.value)

            val second = scope.launch { script.play(state) }
            mainClock.advanceTimeBy(45_000)
            assertTrue(second.isCompleted)
            assertTrue(snow.minutesLeft > 45f, "${snow.minutesLeft}")
        }

    @Test
    fun watchAgainKeepsTheSceneAndClosingTheDemoDropsIt() = runComposeUiTest {
        var run by mutableIntStateOf(0)
        var open by mutableStateOf(true)
        var seen: SnowScene? = null
        setContent { if (open) key(run) { seen = rememberSnowScene() } }
        waitForIdle()
        val first = seen

        run++
        waitForIdle()
        assertSame(first, seen)

        open = false
        waitForIdle()
        open = true
        waitForIdle()
        assertNotSame(first, seen)
    }
}
