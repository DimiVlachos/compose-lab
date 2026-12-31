package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Monday = 1
private const val Thursday = 4
private const val Friday = 5
// One simulation step, so a jump is measured step by step.
private const val Frame = 1f / 120

private val Jan5 = CalendarCell(1, Tuesday)

private class Rig(val stage: CalendarStage = Portrait, reduced: Boolean = false) {
    val sounds = mutableListOf<CalendarSound>()
    val spoken = mutableListOf<CalendarSpeech>()
    val state = PunchedCalendarState(Jan5)
    var longestStep = 0f

    init {
        state.reducedMotion = reduced
        state.onSound = { sounds += it }
        state.onSpeech = { spoken += it }
        state.resize(stage)
    }

    val h
        get() = stage.week

    val wide
        get() = stage.width

    val middle
        get() = stage.stackTop(state.foldSet) + h / 2

    val holes
        get() = state.scene.holes.filterNotNull()

    val dots
        get() = state.scene.dots

    val cells
        get() = holes.map { it.cell.index }.sorted()

    fun column(day: Int, vararg weeks: Int = intArrayOf(0, 1, 2, 3, 4, 5)) = weeks.map {
        CalendarCell(it, day).index
    }

    fun run(millis: Int) {
        var left = millis / 1000f
        while (left > 0) {
            val before = state.f
            state.step(minOf(Frame, left))
            longestStep = max(longestStep, abs(state.f - before))
            left -= Frame
        }
    }

    fun rest() {
        var waited = 0
        while (!state.settled && waited < 10_000) {
            run(50)
            waited += 50
        }
        assertTrue(state.settled, "still moving, f ${state.f}")
    }

    fun tap(x: Float, y: Float) {
        state.down(x, y, 1)
        state.up(x, y, 1)
    }

    fun drag(x0: Float, y0: Float, x1: Float, y1: Float, hold: Boolean = false, steps: Int = 5) {
        state.down(x0, y0, 1)
        for (i in 1..steps) {
            run(45)
            state.move(lerp(x0, x1, i / steps.toFloat()), lerp(y0, y1, i / steps.toFloat()), 1)
        }
        if (!hold) {
            run(40)
            state.up(x1, y1, 1)
        }
    }

    fun foldUp() {
        drag(wide * .6f, stage.bottom - h * .4f, wide * .6f, stage.y0 + h * .6f)
        rest()
    }

    fun pullDown() {
        drag(wide * .6f, stage.y0 + h * .6f, wide * .6f, stage.bottom - h * .4f)
        rest()
    }

    fun fold(up: Boolean) {
        if (state.folded != up) state.toggleFold()
        rest()
    }

    fun press(day: Int, y: Float = middle) {
        tap(stage.colX(day), y)
        rest()
    }

    fun everyOther(on: Boolean) {
        state.chooseEveryOther(on)
        rest()
    }

    fun seen(week: Int, day: Int): Projected {
        val hole = state.scene.holes[CalendarCell(week, day).index]
        return state.scene.page.onPaper(stage.colX(day), week + (hole?.v ?: .5f), Projected())
    }

    fun pinchShut() {
        val x = wide * .5f
        val top = stage.y0 + h
        state.down(x, top, 7)
        state.down(x, stage.y0 + 5 * h, 8)
        for (i in 1..5) {
            run(40)
            state.move(x, stage.y0 + 5 * h - i * .62f * h, 8)
        }
        run(150)
        state.up(x, stage.y0 + 1.9f * h, 8)
        state.up(x, top, 7)
    }

    fun rub(from: Float, to: Float) {
        drag(from, middle, to, middle)
        rest()
    }
}

class PunchedCalendarStateTest {
    @Test
    fun itStartsAsASingleEventAtRest() {
        val rig = Rig()
        assertEquals(0f, rig.state.f)
        assertTrue(rig.state.rule.isEmpty)
        assertEquals(Jan5, rig.state.selected)
        assertEquals(CalendarHint.FoldUp, rig.state.hint)
        assertEquals(1f, rig.state.scene.ringDrawn)
        assertTrue(rig.state.settled)
    }

    @Test
    fun thePaperStaysUnderTheFingerAndAClearPullStacksThePage() {
        val rig = Rig()
        val x = rig.wide * .6f
        val from = rig.stage.bottom - rig.h * .4f
        val half = rig.stage.y0 + 3 * rig.h
        rig.drag(x, from, x, half, hold = true)
        rig.run(260)
        assertTrue(rig.state.f > .2f && rig.state.f < .9f, "half way: ${rig.state.f}")
        // The paper is taken where the pull began, which is the first move less the slop.
        val row = FoldSet.Weekly.tailRow
        val taken = from + (half - from) / 5 + 9
        val offset = FoldedPage().fold(rig.stage, 0f, FoldSet.Weekly).screenY(row) - taken
        val seen = FoldedPage().fold(rig.stage, rig.state.f, FoldSet.Weekly).screenY(row)
        assertEquals(half + offset, seen, 2f)

        rig.state.move(x, rig.stage.y0 + 5 * rig.h, 1)
        rig.run(260)
        assertTrue(rig.state.f < .45f, "dragging back opens it: ${rig.state.f}")
        rig.state.move(x, rig.stage.y0 + rig.h * .6f, 1)
        rig.run(200)
        rig.state.up(x, rig.stage.y0 + rig.h * .6f, 1)
        rig.rest()

        assertEquals(1f, rig.state.f)
        assertTrue(rig.state.stacked)
        assertTrue(rig.longestStep < .12f, "a jump of ${rig.longestStep}")
        assertEquals(CalendarSound.Stack, rig.sounds.last())
        assertEquals(CalendarHint.PressDay, rig.state.hint)
    }

    @Test
    fun onePressCutsEveryWeekOfThatDayAlike() {
        val rig = Rig()
        rig.foldUp()
        rig.tap(rig.stage.colX(Tuesday), rig.middle - rig.h * .05f)

        assertEquals(rig.column(Tuesday), rig.cells)
        assertEquals(6, rig.dots.size)
        assertEquals(listOf(Tuesday), rig.state.rule.weekly)
        assertEquals(CalendarSpeech.Rule, rig.spoken.last())
        assertTrue(CalendarSound.Cut in rig.sounds)
        // Weeks folded over carry the hole mirrored, so the stack's holes line up.
        val first = rig.holes[0].v
        rig.holes.forEachIndexed { i, hole ->
            assertEquals(if (i % 2 == 1) 1 - first else first, hole.v, 1e-4f)
        }
        rig.rest()
        for (dot in rig.dots) {
            assertEquals(DotPlace.Tray, dot.place)
            assertTrue(dot.y > rig.stage.bottom && dot.y < rig.stage.ledge, "y ${dot.y}")
            assertTrue(
                dot.x > rig.stage.pageLeft && dot.x < rig.stage.pageLeft + rig.stage.pageWidth,
            )
        }
        assertEquals(1, rig.state.scene.lights.count)
        assertTrue(rig.state.scene.lights[0].strength > .5f)
        assertEquals(CalendarHint.PullDown, rig.state.hint)
        assertEquals(0f, rig.state.scene.ringDrawn)
    }

    @Test
    fun aDayAlreadyPunchedSaysSoAndCutsNothing() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        rig.sounds.clear()
        rig.press(Tuesday)
        assertEquals(6, rig.holes.size)
        assertEquals(6, rig.dots.size)
        assertEquals(CalendarSpeech.AlreadyPunched(Tuesday), rig.spoken.last())
        assertEquals(listOf(CalendarSound.Pick), rig.sounds)
    }

    @Test
    fun aFingerStopsThePageMidWayWithoutAJumpAndPullsItOpen() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        val x = rig.wide * .6f
        rig.drag(x, rig.stage.y0 + rig.h * .6f, x, rig.stage.y0 + 3.4f * rig.h, hold = true)
        rig.run(150)
        rig.state.up(x, rig.stage.y0 + 3.4f * rig.h, 1)
        rig.run(60)
        val caught = rig.state.f
        rig.state.down(rig.wide * .5f, rig.stage.y0 + 2 * rig.h, 1)
        assertTrue(caught > 0 && caught < 1, "caught at $caught")
        rig.run(200)
        assertTrue(abs(rig.state.f - caught) < .06f, "from $caught to ${rig.state.f}")
        rig.state.move(rig.wide * .5f, rig.stage.y0 + 3 * rig.h, 1)
        rig.run(60)
        rig.state.move(rig.wide * .5f, rig.stage.bottom, 1)
        rig.run(150)
        rig.state.up(rig.wide * .5f, rig.stage.bottom, 1)
        rig.rest()

        assertEquals(0f, rig.state.f, .001f)
        assertTrue(rig.state.open)
        assertEquals(6, rig.state.scene.lights.count)
        for (i in 0 until 6) assertTrue(rig.state.scene.lights[i].strength > .95f)
        assertEquals(CalendarHint.TapHole, rig.state.hint)
    }

    private fun punchedAndOpen(): Rig {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        rig.pullDown()
        return rig
    }

    @Test
    fun aTapOnAHoleSkipsItsDateAndAnotherBringsItBack() {
        val rig = punchedAndOpen()
        val y = rig.stage.y0 + 3.5f * rig.h
        val jan19 = CalendarCell(3, Tuesday)
        rig.press(Tuesday, y)
        assertEquals(listOf(jan19), rig.state.rule.skipped)
        assertEquals(1, rig.dots.count { it.place == DotPlace.In })
        assertTrue(CalendarSpeech.Skip(jan19, true) in rig.spoken)
        assertEquals(
            5,
            (0 until rig.state.scene.lights.count).count {
                rig.state.scene.lights[it].strength > .5f
            },
        )

        rig.press(Tuesday, y)
        assertTrue(rig.state.rule.skipped.isEmpty())
        assertTrue(rig.dots.all { it.place == DotPlace.Tray })
        assertEquals(CalendarSpeech.Skip(jan19, false), rig.spoken.last())
    }

    @Test
    fun aPaperDotDraggedIntoAHoleSkipsThatDate() {
        val rig = punchedAndOpen()
        val dot = rig.dots.first()
        rig.drag(dot.x, dot.y, rig.stage.colX(Tuesday), rig.stage.y0 + 2.5f * rig.h + 26)
        rig.rest()

        val jan12 = CalendarCell(2, Tuesday)
        assertEquals(listOf(jan12), rig.state.rule.skipped)
        assertEquals(DotPlace.In, rig.state.scene.holes[jan12.index]!!.dot.place)
        assertEquals(6, rig.holes.map { it.dot }.toSet().size)
        assertTrue(rig.holes.all { it.dot.hole === it })
    }

    @Test
    fun aDotDroppedOutsideAHoleFallsBack() {
        val rig = punchedAndOpen()
        val dot = rig.dots.first()
        rig.drag(dot.x, dot.y, rig.stage.colX(6), rig.stage.y0 + rig.h)
        rig.rest()
        assertTrue(rig.state.rule.skipped.isEmpty())
        assertTrue(rig.dots.all { it.place == DotPlace.Tray })
    }

    @Test
    fun rubbingAcrossClearsTheRuleAndHealsThePaper() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        rig.rub(rig.wide - 46, 46f)

        assertTrue(rig.state.rule.isEmpty)
        assertTrue(rig.holes.isEmpty() && rig.dots.isEmpty())
        assertEquals(1f, rig.state.scene.ringDrawn)
        assertEquals(CalendarHint.PressDay, rig.state.hint)
    }

    @Test
    fun aShortRubClearsOnlyTheDaysItCrosses() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        rig.press(Thursday)
        assertEquals(listOf(Tuesday, Thursday), rig.state.rule.weekly)
        assertEquals(12, rig.holes.size)

        rig.rub(rig.wide - 46, rig.stage.colX(Thursday) - 6)
        assertEquals(rig.column(Tuesday), rig.cells)
        assertEquals(listOf(Tuesday), rig.state.rule.weekly)
    }

    @Test
    fun everyWeekdayWorks() {
        val rig = Rig()
        rig.foldUp()
        for (day in 0 until January2027.Days) {
            rig.press(day)
            assertEquals(rig.column(day), rig.cells, "day $day")
            assertEquals(listOf(day), rig.state.rule.weekly)
            assertEquals(1, rig.state.scene.lights.count, "day $day")
            rig.state.clearRule()
            rig.rest()
            assertTrue(rig.holes.isEmpty(), "day $day")
        }
    }

    @Test
    fun aSlowPullThatStartsOnTheStackOpensAndDoesNotPunch() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        val x = rig.stage.colX(Friday)
        val y = rig.middle
        rig.state.down(x, y, 1)
        for (i in 1..7) {
            rig.run(75)
            rig.state.move(x, y + i * i, 1)
        }
        assertEquals(6, rig.holes.size)
        rig.state.move(x, rig.stage.bottom, 1)
        rig.run(150)
        rig.state.up(x, rig.stage.bottom, 1)
        rig.rest()
        assertEquals(0f, rig.state.f, .001f)
        assertEquals(6, rig.holes.size)
    }

    @Test
    fun aShortPullIsEnoughToOpenItAndAShorterOneIsNot() {
        val rig = Rig()
        rig.foldUp()
        val x = rig.wide * .6f
        rig.drag(x, rig.middle, x, rig.middle + 20, steps = 8)
        rig.rest()
        assertEquals(1f, rig.state.f)
        rig.drag(x, rig.middle, x, rig.middle + 85)
        rig.rest()
        assertEquals(0f, rig.state.f, .001f)
    }

    @Test
    fun twoWeekFoldsCountFromTheEventsOwnWeek() {
        val rig = Rig()
        rig.everyOther(true)
        assertEquals(FoldSet.TwoWeeksSecond, rig.state.foldSet)
        rig.fold(true)
        rig.press(Tuesday)
        assertEquals(rig.column(Tuesday, 1, 3, 5), rig.cells)
        assertEquals(listOf(Tuesday), rig.state.rule.everyOther)
        assertEquals(1, rig.state.rule.firstWeek)

        rig.state.clearRule()
        rig.rest()
        rig.fold(false)
        rig.tap(rig.stage.colX(Thursday), rig.stage.y0 + 2.5f * rig.h)
        rig.rest()
        assertEquals(CalendarCell(2, Thursday), rig.state.selected)
        assertEquals(FoldSet.TwoWeeksFirst, rig.state.foldSet)
        rig.fold(true)
        rig.press(Thursday)
        assertEquals(rig.column(Thursday, 0, 2, 4), rig.cells)
    }

    @Test
    fun aDragStartedWhileTheCreasesStillMoveKeepsTheEventsOwnWeek() {
        val rig = Rig()
        rig.everyOther(true)
        rig.tap(rig.stage.colX(Thursday), rig.stage.y0 + 2.5f * rig.h)
        rig.run(50)
        rig.foldUp()
        assertEquals(FoldSet.TwoWeeksFirst, rig.state.foldSet)
        assertTrue(rig.state.everyOther)
    }

    @Test
    fun aPullLateInTheCreaseMoveStillComesToRest() {
        for (millis in listOf(300, 400, 500)) {
            val rig = Rig()
            rig.state.chooseEveryOther(true)
            rig.run(millis)
            rig.foldUp()
            assertEquals(1f, rig.state.f, "after $millis ms")
            assertTrue(rig.state.everyOther)
            assertEquals(FoldSet.TwoWeeksSecond, rig.state.foldSet)
        }
    }

    @Test
    fun aPinchLateInTheCreaseMoveStillComesToRest() {
        for (millis in listOf(300, 400, 500)) {
            val rig = Rig()
            rig.state.chooseEveryOther(true)
            rig.run(millis)
            rig.pinchShut()
            rig.rest()
            assertEquals(1f, rig.state.f, "after $millis ms")
            assertTrue(rig.state.everyOther)
            assertEquals(FoldSet.TwoWeeksSecond, rig.state.foldSet)
        }
    }

    @Test
    fun aPinchWhileTheCreasesMoveToTheEventsNewWeekStillComesToRest() {
        for (millis in listOf(100, 300, 500)) {
            val rig = Rig()
            rig.everyOther(true)
            rig.tap(rig.stage.colX(Thursday), rig.stage.y0 + 2.5f * rig.h)
            rig.run(millis)
            rig.pinchShut()
            rig.rest()
            assertEquals(1f, rig.state.f, "after $millis ms")
            assertEquals(FoldSet.TwoWeeksFirst, rig.state.foldSet)
        }
    }

    @Test
    fun aNewSizeUnderAPullLateInTheCreaseMoveStillComesToRest() {
        val rig = Rig()
        rig.state.chooseEveryOther(true)
        rig.run(300)
        val x = rig.wide * .6f
        rig.drag(x, rig.stage.bottom - rig.h * .4f, x, rig.stage.y0 + rig.h * .6f, true, 2)
        rig.run(400)
        assertTrue(rig.state.f > .5f, "at ${rig.state.f}")
        rig.state.resize(CalendarStage(850f, 360f))
        rig.rest()
        assertEquals(FoldSet.of(rig.state.everyOther, Jan5.week), rig.state.foldSet)
    }

    @Test
    fun changingTheFoldSizeWhileFoldedOpensMovesTheCreasesAndFoldsAgain() {
        val rig = Rig()
        rig.foldUp()
        rig.state.chooseEveryOther(true)
        assertTrue(rig.state.folded)
        var opened = false
        var waited = 0
        while (!rig.state.settled && waited < 9000) {
            rig.run(50)
            waited += 50
            if (rig.state.f < .05f) opened = true
        }
        assertTrue(opened)
        assertEquals(1f, rig.state.f)
        assertEquals(FoldSet.TwoWeeksSecond, rig.state.foldSet)
    }

    @Test
    fun changingTheSizeTwiceWhileFoldedStillFoldsAgain() {
        val rig = Rig()
        rig.foldUp()
        rig.state.chooseEveryOther(true)
        rig.state.chooseEveryOther(false)
        rig.rest()
        assertEquals(1f, rig.state.f)
        assertEquals(FoldSet.Weekly, rig.state.foldSet)
    }

    @Test
    fun switchingSizesKeepsEveryHoleAndSaysWhatTheNextPunchWillDo() {
        val rig = punchedAndOpen()
        val before = rig.cells
        rig.everyOther(true)
        assertEquals(before, rig.cells)
        assertEquals(CalendarHint.NextEveryOther, rig.state.hint)
        assertEquals(CalendarSpeech.Folds(true), rig.spoken.last())
        rig.everyOther(false)
        assertEquals(before, rig.cells)
        assertEquals(CalendarHint.TapHole, rig.state.hint)

        rig.state.clearRule()
        rig.rest()
        rig.everyOther(true)
        rig.fold(true)
        rig.press(Tuesday)
        rig.fold(false)
        val alternate = rig.cells
        rig.everyOther(false)
        assertEquals(alternate, rig.cells)
        assertEquals(CalendarHint.NextEveryWeek, rig.state.hint)
    }

    @Test
    fun switchingThereAndBackChangesNothing() {
        val rig = punchedAndOpen()
        val y = rig.stage.y0 + 3.5f * rig.h
        rig.press(Tuesday, y)
        val rule = rig.state.rule
        rig.everyOther(true)
        rig.everyOther(false)
        assertEquals(rule, rig.state.rule)
        assertEquals(6, rig.holes.size)
        assertEquals(CalendarHint.TapHole, rig.state.hint)
    }

    @Test
    fun theNextPunchReplacesTheOldHoles() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        rig.press(Thursday)
        rig.pullDown()
        rig.press(Tuesday, rig.stage.y0 + 3.5f * rig.h)
        assertEquals(listOf(CalendarCell(3, Tuesday)), rig.state.rule.skipped)

        rig.everyOther(true)
        rig.fold(true)
        rig.press(Tuesday)

        assertEquals(rig.column(Tuesday, 1, 3, 5), rig.cells)
        assertEquals(listOf(Tuesday), rig.state.rule.everyOther)
        assertTrue(rig.state.rule.weekly.isEmpty())
        assertTrue(rig.state.rule.skipped.isEmpty())
        assertEquals(3, rig.dots.size)
        assertTrue(rig.dots.all { it.place == DotPlace.Tray })
        assertEquals(CalendarHint.PullDown, rig.state.hint)
    }

    @Test
    fun holesOfTheSameSizeStaySoWeekdaysAddUp() {
        val rig = Rig()
        rig.everyOther(true)
        rig.fold(true)
        rig.press(Tuesday)
        rig.press(Thursday)
        assertEquals(listOf(Tuesday, Thursday), rig.state.rule.everyOther)
        assertEquals(6, rig.holes.size)
    }

    @Test
    fun aPressOnTheFlatFirstWeekCutsNothingAndAPullFromItOpensThePage() {
        val rig = Rig()
        rig.everyOther(true)
        rig.fold(true)
        val flat = rig.stage.y0 + rig.h * .4f
        rig.press(Friday, flat)
        assertTrue(rig.holes.isEmpty())
        assertEquals(0f, rig.state.scene.toolShown)

        rig.drag(rig.wide * .6f, flat, rig.wide * .6f, rig.stage.bottom)
        rig.rest()
        assertEquals(0f, rig.state.f, .001f)
    }

    @Test
    fun aPinchFoldsIt() {
        val rig = Rig()
        rig.pinchShut()
        rig.rest()
        assertEquals(1f, rig.state.f)
        assertTrue(rig.holes.isEmpty())
    }

    @Test
    fun aHeldPressPunchesAndTheSameFingerPullsThePageOpen() {
        val rig = Rig()
        rig.foldUp()
        val x = rig.stage.colX(Friday)
        val y = rig.middle
        rig.state.down(x, y, 1)
        rig.run(600)
        assertEquals(rig.column(Friday), rig.cells)
        for (i in 1..5) {
            rig.run(45)
            rig.state.move(x, y + i * rig.h * .9f, 1)
        }
        rig.run(120)
        rig.state.up(x, y + 4.5f * rig.h, 1)
        rig.rest()
        assertEquals(0f, rig.state.f, .001f)
        assertEquals(6, rig.holes.size)
    }

    @Test
    fun theButtonsAndTapsDoWhatTheGesturesDo() {
        val rig = Rig()
        rig.tap(rig.stage.colX(Thursday), rig.stage.y0 + 2.5f * rig.h)
        assertEquals(CalendarCell(2, Thursday), rig.state.selected)
        assertEquals(CalendarSpeech.When, rig.spoken.last())
        rig.rest()

        rig.fold(true)
        assertEquals(CalendarSpeech.Folded, rig.spoken.last())
        rig.state.punchDay(Monday)
        rig.rest()
        assertEquals(rig.column(Monday), rig.cells)
        rig.fold(false)
        rig.state.toggleSkip(CalendarCell(3, Monday))
        rig.rest()
        assertEquals(listOf(CalendarCell(3, Monday)), rig.state.rule.skipped)
        assertEquals(HoleState(CalendarCell(3, Monday), true), rig.state.holes[3])
        rig.state.clearDay(Monday)
        rig.rest()
        assertTrue(rig.state.holes.isEmpty())
    }

    @Test
    fun aDateDoesNotMoveARepeatingEvent() {
        val rig = punchedAndOpen()
        rig.tap(rig.stage.colX(Friday), rig.stage.y0 + 2.5f * rig.h)
        assertEquals(Jan5, rig.state.selected)
    }

    @Test
    fun savedHoldsUntilTheNextChange() {
        val rig = Rig()
        rig.state.save()
        assertTrue(rig.state.saved)
        assertEquals(CalendarSpeech.Saved, rig.spoken.last())
        rig.fold(true)
        assertTrue(rig.state.saved)
        rig.press(Tuesday)
        assertFalse(rig.state.saved)
    }

    @Test
    fun movingTheEventTakesBackSaved() {
        val rig = Rig()
        rig.state.save()
        rig.tap(rig.stage.colX(Thursday), rig.stage.y0 + 2.5f * rig.h)
        assertFalse(rig.state.saved)
    }

    @Test
    fun aCancelledDragSettlesToTheNearerSide() {
        for ((row, side) in listOf(1f to 1f, 4.6f to 0f)) {
            val rig = Rig()
            val x = rig.wide * .6f
            rig.drag(x, rig.stage.bottom - rig.h * .4f, x, rig.stage.y0 + row * rig.h, true, 3)
            rig.run(400)
            val held = rig.state.f
            assertTrue(held > .05f && held < .95f && (held > .5f) == (side == 1f), "held at $held")
            rig.state.cancel(1)
            rig.rest()
            assertEquals(side, rig.state.f, .001f)
        }
    }

    @Test
    fun aDragCancelledAtSpeedStillSettlesToTheNearerSide() {
        val rig = Rig()
        val x = rig.wide * .6f
        val from = rig.stage.bottom - rig.h * .4f
        rig.drag(x, from, x, rig.stage.y0 + 4.6f * rig.h, true, 3)
        val before = rig.state.f
        rig.run(10)
        val speed = (rig.state.f - before) / .01f
        assertTrue(rig.state.f < .5f && speed > 1.2f, "at ${rig.state.f}, moving $speed")
        rig.state.cancel(1)
        rig.rest()
        assertEquals(0f, rig.state.f, .001f)
    }

    @Test
    fun backPeeksUnderTheFoldAndOpensOrFoldsAgain() {
        val rig = Rig()
        rig.foldUp()
        rig.press(Tuesday)
        rig.state.backTo(0f)
        rig.state.backTo(1f)
        rig.run(600)
        assertEquals(.55f, rig.state.f, .01f)
        assertTrue(rig.state.folded)
        rig.run(3000)
        assertTrue(rig.state.settled, "a swipe held still needs no frames")
        rig.state.backCancelled()
        rig.rest()
        assertEquals(1f, rig.state.f)

        rig.state.backTo(.5f)
        rig.run(200)
        rig.state.backDone()
        rig.rest()
        assertEquals(0f, rig.state.f, .001f)
        assertFalse(rig.state.folded)
        assertEquals(6, rig.holes.size)
    }

    @Test
    fun withReducedMotionFoldsPunchesAndDotsLandAtOnce() {
        val rig = Rig(reduced = true)
        rig.state.toggleFold()
        assertEquals(1f, rig.state.f)
        rig.state.punchDay(Tuesday)
        assertTrue(rig.dots.all { it.place == DotPlace.Tray })
        rig.state.toggleFold()
        assertEquals(0f, rig.state.f)
        rig.state.toggleSkip(CalendarCell(3, Tuesday))
        assertEquals(1, rig.dots.count { it.place == DotPlace.In })
        rig.state.clearRule()
        assertTrue(rig.holes.isEmpty() && rig.dots.isEmpty())
        rig.state.chooseEveryOther(true)
        assertEquals(FoldSet.TwoWeeksSecond, rig.state.foldSet)
    }

    @Test
    fun aNewSizeKeepsThePageAndLandsTheDots() {
        val rig = Rig()
        rig.foldUp()
        rig.state.punchDay(Tuesday)
        rig.run(100)
        val wide = CalendarStage(850f, 360f)
        rig.state.resize(wide)
        assertEquals(1f, rig.state.f)
        assertEquals(6, rig.holes.size)
        for (dot in rig.dots) {
            assertEquals(DotPlace.Tray, dot.place)
            assertTrue(dot.y > wide.bottom && dot.y < wide.ledge)
        }
        rig.rest()
    }

    @Test
    fun atRestNothingIsSaidOrHeardAndItStaysSettled() {
        val rig = punchedAndOpen()
        rig.sounds.clear()
        rig.spoken.clear()
        rig.run(2000)
        assertTrue(rig.state.settled)
        assertTrue(rig.sounds.isEmpty() && rig.spoken.isEmpty())
        assertNull(rig.holes.firstOrNull { it.healing })
    }
}
