package dev.dimvlachos.lab.pinholeroomdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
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
import dev.dimvlachos.lab.core.camera.CameraAccess
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomState
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeTimeline
import dev.dimvlachos.lab.pinholeroomdemo.PinholeRoomDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val Tick = 50L

@OptIn(ExperimentalTestApi::class)
class PinholeRoomDemoUiTest {
    private class Tour(val state: DemoState, val room: PinholeRoomState, val job: Job)

    private fun ComposeUiTest.tour(): Tour {
        mainClock.autoAdvance = false
        val state = DemoState(replay = true)
        val room = PinholeRoomState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.size(360.dp, 640.dp).testTag("stage")) {
                    PinholeRoomDemo(
                        state,
                        cameraAccess = { CameraAccess.Unavailable },
                        room = room,
                        reducedMotion = false,
                    )
                }
            }
        }
        mainClock.advanceTimeBy(200)
        val job = scope.launch { PinholeRoomDemos.all.single().script.play(state) }
        return Tour(state, room, job)
    }

    private fun PinholeRoomState.standing(): String? =
        when {
            tau == 0f && thumbHeld -> "covered"
            tau == 0f && dir == 0 && !dragging -> "shut"
            tau >= PinholeTimeline.End && dir == 0 && !thumbHeld -> "open"
            else -> null
        }

    @Test
    fun theTourOpensCoversReopensAndEndsShut() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val tour = tour()
            val seen = mutableListOf<String>()
            val started = mainClock.currentTime
            while (!tour.job.isCompleted && mainClock.currentTime - started < 60_000L) {
                mainClock.advanceTimeBy(Tick)
                val now = tour.room.standing()
                if (now != null && now != seen.lastOrNull()) seen += now
            }
            val took = mainClock.currentTime - started
            assertEquals(listOf("shut", "open", "covered", "open", "shut"), seen)
            val nominal = PinholeRoomDemos.all.single().script.nominalDuration.inWholeMilliseconds
            assertTrue(took <= nominal + 500, "the tour took $took ms of $nominal")
        }

    private fun ComposeUiTest.touchWhen(moment: PinholeRoomState.() -> Boolean) {
        val tour = tour()
        var waited = 0L
        while (!tour.room.moment() && waited < 40_000L) {
            mainClock.advanceTimeBy(16)
            waited += 16
        }
        assertTrue(tour.room.moment(), "the tour never got there")
        onNodeWithTag("stage").performTouchInput {
            down(Offset(8f, 8f))
            up()
        }
        mainClock.advanceTimeBy(12_000)
        assertFalse(tour.state.replay)
        assertFalse(tour.room.dragging)
        assertFalse(tour.room.thumbHeld)
        assertTrue(
            tour.room.tau == 0f || tour.room.tau == PinholeTimeline.End,
            "left at ${tour.room.tau}",
        )
    }

    @Test
    fun aTouchWhileTheFingerSlidesTheCoverLeavesItOpenOrShut() =
        runComposeUiTest(testTimeout = SlowUiTest) { touchWhen { dragging && tau > .2f } }

    @Test
    fun aTouchWhileTheThumbCoversTheHoleLeavesItOpenOrShut() =
        runComposeUiTest(testTimeout = SlowUiTest) { touchWhen { thumbHeld && tau in 1f..4f } }
}
