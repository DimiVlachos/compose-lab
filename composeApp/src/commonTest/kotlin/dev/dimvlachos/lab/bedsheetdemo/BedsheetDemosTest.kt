@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.bedsheetdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.BedsheetDemo
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.BedsheetRoom
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.Booking
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.BookingState
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.PageLines
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.ReserveForm
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.RoomFonts
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.rememberBedsheetRoom
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetLoom
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetPrint
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetSheet
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetState
import dev.dimvlachos.lab.core.presentation.components.bedsheet.SheetEnd
import dev.dimvlachos.lab.core.presentation.components.bedsheet.rememberBedsheetPrint
import dev.dimvlachos.lab.core.presentation.components.bedsheet.testFonts
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

private const val Wait = 60_000L

private val Rows =
    listOf(
        "Weekend" to "Fri, May 14 to Sun, May 16",
        "Long weekend" to "Fri, May 14 to Mon, May 17",
        "Whole week" to "Fri, May 14 to Fri, May 21",
    )

private val Controls =
    listOf("One guest fewer", "One guest more") +
        Rows.map { (name, days) -> "$name, $days" } +
        "Reserve for"

class BedsheetDemosTest {
    private val demo = BedsheetDemos.all.single()

    @BeforeTest fun graphics() = registerComposeGraphics()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("bedsheet.reserve", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
            demo.tags,
        )
    }

    @Test
    fun theScriptThrowsAndThenPullsDown() = runTest {
        val controller = FakeController { testScheduler.currentTime }

        demo.script.play(controller)

        assertEquals(
            listOf("tapControl(throw)", "tapControl(pull-down)"),
            controller.calls.map { it.second },
        )
        val steps = demo.script.steps.sortedBy { it.at }
        for ((a, b) in steps.zipWithNext()) assertTrue(a.at + a.lasts <= b.at)
    }

    private fun ComposeUiTest.demo(
        state: DemoState,
        room: BedsheetRoom = BedsheetRoom(),
        scripts: Int = 0,
        ends: MutableList<SheetEnd> = mutableListOf(),
        played: () -> Unit = {},
    ): BedsheetRoom {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LabTheme {
                    Box(Modifier.size(411.dp, 811.dp).testTag("stage")) {
                        BedsheetDemo(state, room, SilentSoundPlayer)
                    }
                }
            }
            LaunchedEffect(Unit) { snapshotFlow { room.sheet.end }.collect { ends += it } }
            LaunchedEffect(Unit) {
                repeat(scripts) { demo.script.play(state) }
                played()
            }
        }
        return room
    }

    @Test
    fun theScriptEndsShutTwiceInARow() = runComposeUiTest {
        val ends = mutableListOf<SheetEnd>()
        var done = false
        val room = demo(DemoState(replay = true), scripts = 2, ends = ends) { done = true }

        waitUntil(timeoutMillis = Wait) { done && !room.sheet.awake }

        assertEquals(
            listOf(SheetEnd.Shut, SheetEnd.Open, SheetEnd.Shut, SheetEnd.Open, SheetEnd.Shut),
            ends,
        )
    }

    @Test
    fun aTouchStopsTheScript() = runComposeUiTest {
        val state = DemoState(replay = true)
        val ends = mutableListOf<SheetEnd>()
        var done = false
        // Frame by frame: letting the clock run to idle would play the whole throw first.
        mainClock.autoAdvance = false
        val room = demo(state, scripts = 1, ends = ends) { done = true }
        var frames = 0
        while (!room.sheet.dragging && frames++ < 600) mainClock.advanceTimeByFrame()
        assertTrue(room.sheet.dragging)

        onNodeWithTag("stage").performTouchInput {
            down(Offset(200f, 300f))
            up()
        }
        mainClock.autoAdvance = true
        waitUntil(timeoutMillis = Wait) { done && !room.sheet.awake }

        assertFalse(state.replay)
        assertEquals(listOf(SheetEnd.Shut), ends)
    }

    @Test
    fun watchingAgainMakesNoNewTextures() = runComposeUiTest {
        var run by mutableIntStateOf(0)
        val rooms = mutableListOf<BedsheetRoom>()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LabTheme {
                    Box(Modifier.size(411.dp, 811.dp)) {
                        key(run) {
                            val room = rememberBedsheetRoom()
                            rooms += room
                            BedsheetDemo(DemoState(), room, SilentSoundPlayer)
                        }
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { rooms.first().loom.linen != null }
        waitForIdle()
        val linen = rooms.first().loom.linen
        val photo = rooms.first().day

        run = 1
        waitForIdle()

        assertSame(rooms.first(), rooms.last())
        assertSame(linen, rooms.last().loom.linen)
        assertSame(photo, rooms.last().day)
    }

    // The stitches are woven into the linen 47 dp below the hem and along a chosen row's edges,
    // where no text may grow into them.
    @Test
    fun largeTextStaysClearOfTheStitches() = runComposeUiTest {
        val room = BedsheetRoom()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 2f)) {
                LabTheme {
                    Box(Modifier.size(360.dp, 690.dp)) {
                        BedsheetDemo(DemoState(), room, SilentSoundPlayer)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { room.sheet.isPlaced }
        waitForIdle()
        runOnIdle { room.sheet.step(SheetEnd.Open) }
        waitForIdle()

        val title = onNodeWithText("Reserve your stay").getUnclippedBoundsInRoot()
        assertTrue(title.bottom.value - room.sheet.hemSeen <= 47f, "$title")

        for ((name, days) in Rows) {
            val row =
                onNodeWithContentDescription(name, substring = true).getUnclippedBoundsInRoot()
            for (text in listOf(name, days)) {
                val line = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue(line.top - row.top >= 6.dp, "$text $line in $row")
                assertTrue(row.bottom - line.bottom >= 6.dp, "$text $line in $row")
            }
        }
    }

    @Test
    fun reservingLeavesTheSheetAsItLies() {
        for ((width, height, scale) in listOf(Triple(360, 690, 2f), Triple(640, 270, 1.5f))) {
            runComposeUiTest {
                val room = BedsheetRoom()
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                        LabTheme {
                            Box(Modifier.size(width.dp, height.dp)) {
                                BedsheetDemo(DemoState(), room, SilentSoundPlayer)
                            }
                        }
                    }
                }
                waitUntil(timeoutMillis = Wait) { room.loom.linen != null }
                waitForIdle()
                runOnIdle { room.sheet.step(SheetEnd.Open) }
                waitForIdle()
                val place = room.sheet.place
                val linen = room.loom.linen

                for (stay in 0..2) {
                    runOnIdle { room.booking.now = Booking(stay, 3, reserved = true) }
                    waitForIdle()
                }

                assertEquals(place.open, room.sheet.place.open, "at $width by $height")
                assertSame(place, room.sheet.place)
                assertSame(linen, room.loom.linen)
            }
        }
    }

    private fun ComposeUiTest.openForm(
        width: Int,
        height: Int,
        fontScale: Float,
        direction: LayoutDirection,
        foot: Int,
        booking: BookingState = BookingState(),
        fromAnEffect: () -> Booking? = { null },
        onPrint: (BedsheetPrint) -> Unit = {},
        onChange: () -> Unit = {},
    ): BedsheetState {
        val sheet = BedsheetState()
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                val fonts = testFonts()
                val print = rememberBedsheetPrint()
                onPrint(print)
                val late = fromAnEffect()
                LaunchedEffect(late) { if (late != null) booking.now = late }
                Box(Modifier.size(width.dp, height.dp).testTag("stage")) {
                    BedsheetSheet(
                        state = sheet,
                        colors = BedsheetColors.Light,
                        loom = remember { BedsheetLoom() },
                        look = { booking.now },
                        foot = foot.dp,
                        print = print,
                        page = {},
                    ) {
                        ReserveForm(
                            booking,
                            { onChange() },
                            RoomFonts(fonts.sans, fonts.serif),
                            wide = width > height,
                            spread = 0f,
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { sheet.isPlaced }
        runOnIdle { sheet.step(SheetEnd.Open) }
        waitForIdle()
        return sheet
    }

    private fun ComposeUiTest.drag(from: Offset, by: Float) {
        onNodeWithTag("stage").performTouchInput {
            down(from)
            repeat(10) { moveBy(Offset(0f, by / 10), 16) }
            advanceEventTime(200)
            up()
        }
        waitForIdle()
    }

    @Test fun aPrintMadeInTheAirShowsWhatWasPicked() = assertPrintedInTheAir(fromAnEffect = false)

    // An effect runs when its frame has composed but not yet drawn.
    @Test
    fun aPrintMadeInTheAirShowsWhatAnEffectChanged() = assertPrintedInTheAir(fromAnEffect = true)

    private fun assertPrintedInTheAir(fromAnEffect: Boolean) = runComposeUiTest {
        val picked = Booking(stay = 0, guests = 3, reserved = true)
        val booking = BookingState()
        var late: Booking? by mutableStateOf(null)
        lateinit var print: BedsheetPrint
        val sheet =
            openForm(
                411,
                811,
                1f,
                LayoutDirection.Ltr,
                foot = 0,
                booking = booking,
                fromAnEffect = { late },
                onPrint = { print = it },
            )
        fun still(): PixelMap {
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) { !sheet.awake }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            return checkNotNull(print.image).toPixelMap()
        }
        val before = still()
        runOnIdle { sheet.close() }
        still()
        mainClock.autoAdvance = false
        sheet.tapHem()
        repeat(24) { mainClock.advanceTimeByFrame() }

        if (fromAnEffect) late = picked else booking.now = picked
        repeat(4) { mainClock.advanceTimeByFrame() }
        assertTrue(sheet.moving)
        val inTheAir = checkNotNull(print.image).toPixelMap()

        still()
        runOnIdle { booking.now = Booking() }
        assertEquals(0, apart(before, still()))
        runOnIdle { booking.now = picked }
        val atRest = still()
        assertTrue(apart(before, atRest) > 0)
        assertEquals(0, apart(inTheAir, atRest))
    }

    private fun apart(a: PixelMap, b: PixelMap): Int =
        (0 until a.height).sumOf { y -> (0 until a.width).count { x -> a[x, y] != b[x, y] } }

    @Test
    fun theStepsFollowTheGuests() = runComposeUiTest {
        val booking = BookingState()
        openForm(411, 811, 1f, LayoutDirection.Ltr, foot = 0, booking = booking)
        val fewer = onNodeWithContentDescription("One guest fewer")
        val more = onNodeWithContentDescription("One guest more")
        fewer.assertIsEnabled()
        more.assertIsEnabled().requestFocus()
        more.assertIsFocused()

        runOnIdle { booking.now = Booking(guests = 3) }
        waitForIdle()
        more.assertIsNotEnabled()
        onNode(isFocused()).assertDoesNotExist()

        runOnIdle { booking.now = Booking(guests = 2) }
        waitForIdle()
        more.assertIsEnabled().requestFocus()
        more.assertIsFocused()

        runOnIdle { booking.now = Booking(guests = 1) }
        waitForIdle()
        fewer.assertIsNotEnabled()
        more.assertIsEnabled()
    }

    @Test
    fun theChosenStayFollowsTheBooking() = runComposeUiTest {
        val booking = BookingState()
        openForm(411, 811, 1f, LayoutDirection.Ltr, foot = 0, booking = booking)
        for (stay in listOf(1, 0, 2)) {
            runOnIdle { booking.now = Booking(stay) }
            waitForIdle()
            Rows.forEachIndexed { i, (name, days) ->
                val row = onNodeWithContentDescription("$name, $days", substring = true)
                if (i == stay) row.assertIsSelected() else row.assertIsNotSelected()
            }
        }
    }

    @Test
    fun aFormTallerThanTheStageScrollsUnderTheHem() = runComposeUiTest {
        var changes = 0
        val sheet = openForm(640, 270, 1.5f, LayoutDirection.Ltr, foot = 24) { changes++ }
        fun button() =
            onNodeWithContentDescription("Reserve for", substring = true)
                .getUnclippedBoundsInRoot()
                .top
                .value
        val before = button()
        val rows = Offset(200f, 200f)

        drag(rows, -120f)
        val scrolled = button()
        assertTrue(scrolled < before - 20f, "$scrolled, $before before")
        assertEquals(sheet.place.open, sheet.hemY)
        drag(rows, 200f)
        assertEquals(before, button(), 1f)
        assertEquals(sheet.place.open, sheet.hemY)
        assertEquals(SheetEnd.Open, sheet.end)
        assertEquals(0, changes)

        drag(Offset(200f, 120f), 140f)
        assertEquals(SheetEnd.Shut, sheet.end)
    }

    @Test
    fun allOfTheFormIsInReach() {
        val stages =
            listOf(
                Stage(360, 690, 2f),
                Stage(360, 690, 2f, foot = 24),
                Stage(360, 690, 2f, LayoutDirection.Rtl),
                Stage(411, 760, 1f, LayoutDirection.Rtl),
                Stage(640, 270, 1f, foot = 24),
                Stage(640, 270, 1.5f, foot = 24, scrolls = true),
                Stage(640, 270, 1.5f, LayoutDirection.Rtl, foot = 24, scrolls = true),
            )
        for (stage in stages) {
            runComposeUiTest {
                openForm(stage.width, stage.height, stage.scale, stage.direction, stage.foot)
                for (control in Controls) {
                    val node = onNodeWithContentDescription(control, substring = true)
                    if (stage.scrolls) node.performScrollTo()
                    val at = node.getUnclippedBoundsInRoot()
                    assertTrue(at.left.value >= 0f && at.right.value <= stage.width, "$at $stage")
                    assertTrue(
                        at.top.value >= 0f && at.bottom.value <= stage.height - stage.foot,
                        "$control $at $stage",
                    )
                }
            }
        }
    }

    private data class Stage(
        val width: Int,
        val height: Int,
        val scale: Float,
        val direction: LayoutDirection = LayoutDirection.Ltr,
        val foot: Int = 0,
        val scrolls: Boolean = false,
    )

    @Test
    fun theOpenHemStopsBetweenTwoLinesOfThePage() {
        val page = PageLines()
        page.put("about", listOf(400f to 422f, 422f to 444f, 444f to 466f))
        page.put("title", listOf(340f to 374f))

        assertEquals(422f, page.stop(430f))
        assertEquals(400f, page.stop(400f))
        assertEquals(390f, page.stop(390f))
        // Too far above to climb.
        assertEquals(370f, page.stop(370f))
    }

    @Test
    fun aChangeToTheBookingTakesBackTheReservation() {
        val booked = Booking().reserve()

        assertTrue(booked.reserved)
        assertFalse(booked.reserve().reserved)
        assertEquals(Booking(stay = 2), booked.stay(2))
        assertEquals(Booking(guests = 3), booked.guests(1))
        assertEquals(Booking(guests = 1), Booking(guests = 1).guests(-1))
        assertEquals(booked, booked.stay(1).reserve())
    }
}
