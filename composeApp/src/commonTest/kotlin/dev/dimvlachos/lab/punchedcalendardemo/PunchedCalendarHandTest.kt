package dev.dimvlachos.lab.punchedcalendardemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.LocalSoundOn
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarCell
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.HoleState
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedCalendarState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.punchedcalendardemo.presentation.components.PunchedCalendarDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

private const val Stage = "stage"
private const val Tuesday = 2

private data class Page(val everyOther: Boolean, val holes: List<HoleState>)

private fun tuesdays(vararg weeks: Int, skipped: Int? = null): List<HoleState> = weeks.map {
    HoleState(CalendarCell(it, Tuesday), it == skipped)
}

@OptIn(ExperimentalTestApi::class)
class PunchedCalendarHandTest {
    private val page = PunchedCalendarState(PunchedCalendarEvent.Date)
    private val seen = mutableListOf<Page>()
    private val lengths = mutableListOf<Long>()
    private var played by mutableIntStateOf(0)

    private var width by mutableStateOf(411.dp)
    private var height by mutableStateOf(731.dp)

    private fun ComposeUiTest.demo(tour: DemoState, times: Int) {
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalPixelShaders provides false,
                LocalSoundOn provides false,
                LocalDensity provides Density(1f),
            ) {
                LabTheme {
                    Box(Modifier.requiredSize(width, height).testTag(Stage)) {
                        PunchedCalendarDemo(tour, page)
                    }
                }
            }
            LaunchedEffect(Unit) {
                snapshotFlow { Page(page.everyOther, page.holes.sortedBy { it.cell.index }) }
                    .collect { seen += it }
            }
            LaunchedEffect(Unit) {
                repeat(times) {
                    val start = withFrameNanos { it }
                    PunchedCalendarDemos.all.single().script.play(tour)
                    lengths += (withFrameNanos { it } - start) / 1_000_000
                    played++
                }
            }
        }
    }

    private fun assertInOrder(vararg milestones: Page) {
        var from = 0
        for (milestone in milestones) {
            val at = seen.subList(from, seen.size).indexOf(milestone)
            assertTrue(at >= 0, "never $milestone after step $from of ${seen.joinToString("\n")}")
            from += at + 1
        }
    }

    private fun assertAsAtTheStart() {
        assertEquals(0f, page.f)
        assertTrue(page.open)
        assertTrue(page.settled)
        assertTrue(page.rule.isEmpty)
        assertFalse(page.everyOther)
        assertFalse(page.saved)
        assertEquals(PunchedCalendarEvent.Date, page.selected)
        assertTrue(page.scene.dots.isEmpty())
        assertEquals(0f, page.scene.ironed)
    }

    @Test
    fun theTourShowsEveryMoveAndEndsAsItBeganTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            demo(DemoState(recording = true), times = 2)
            for (round in 1..2) {
                seen.clear()
                if (round == 1) seen += Page(false, emptyList())
                waitUntil("tour $round ended", timeoutMillis = 120_000) { played >= round }
                assertInOrder(
                    Page(false, tuesdays(0, 1, 2, 3, 4, 5)),
                    Page(false, tuesdays(0, 1, 2, 3, 4, 5, skipped = 3)),
                    Page(true, tuesdays(0, 1, 2, 3, 4, 5, skipped = 3)),
                    Page(true, tuesdays(1, 3, 5)),
                    Page(true, tuesdays(1, 3, 5, skipped = 3)),
                    Page(true, emptyList()),
                    Page(false, emptyList()),
                )
            }
            assertAsAtTheStart()
            val nominal =
                PunchedCalendarDemos.all.single().script.nominalDuration.inWholeMilliseconds
            for (length in lengths) assertTrue(length <= nominal, "a tour took $lengths ms")
        }

    @Test
    fun theTourCarriesOnAfterTheStageTurns() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            mainClock.autoAdvance = false
            demo(DemoState(recording = true), times = 1)
            stepUntil("punched") { page.holes.size == 6 }
            width = 731.dp
            height = 411.dp
            stepUntil("tour ended") { played == 1 }
            assertTrue(page.stage.wide)
            assertInOrder(
                Page(false, tuesdays(0, 1, 2, 3, 4, 5)),
                Page(false, tuesdays(0, 1, 2, 3, 4, 5, skipped = 3)),
                Page(true, tuesdays(1, 3, 5)),
                Page(true, tuesdays(1, 3, 5, skipped = 3)),
                Page(true, emptyList()),
                Page(false, emptyList()),
            )
            assertAsAtTheStart()
        }

    // Frame by frame: left to itself the clock runs the tour on before the finger lands.
    private fun ComposeUiTest.stepUntil(what: String, condition: () -> Boolean) {
        repeat(60 * 60) {
            if (condition()) return
            mainClock.advanceTimeByFrame()
        }
        fail("never $what")
    }

    private fun ComposeUiTest.touch() {
        onNodeWithTag(Stage).performTouchInput { click(Offset(4f, 4f)) }
        mainClock.advanceTimeByFrame()
    }

    @Test
    fun aTouchStopsTheTourAndKeepsThePage() = runComposeUiTest {
        mainClock.autoAdvance = false
        val tour = DemoState(replay = true)
        demo(tour, times = 1)
        stepUntil("punched") { page.holes.size == 6 }
        touch()
        assertFalse(tour.replay)
        mainClock.advanceTimeBy(20_000)
        assertEquals(tuesdays(0, 1, 2, 3, 4, 5), page.holes.sortedBy { it.cell.index })
        assertEquals(1f, page.f)
        assertTrue(page.settled)
    }

    @Test
    fun aDragStoppedHalfWaySettlesByItsOwnRule() = runComposeUiTest {
        mainClock.autoAdvance = false
        val tour = DemoState(replay = true)
        demo(tour, times = 1)
        stepUntil("past half way") { page.folded && page.f in .6f..0.9f }
        touch()
        assertFalse(tour.replay)
        mainClock.advanceTimeBy(5_000)
        assertEquals(1f, page.f)
        assertTrue(page.settled)
    }
}
