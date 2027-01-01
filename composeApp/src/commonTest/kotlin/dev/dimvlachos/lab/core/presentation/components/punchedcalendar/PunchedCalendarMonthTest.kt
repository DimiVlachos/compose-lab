package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PunchedCalendarMonthTest {
    private fun rule(
        weekly: List<Int> = emptyList(),
        everyOther: List<Int> = emptyList(),
        skipped: List<CalendarCell> = emptyList(),
        firstWeek: Int = 0,
    ) = RepeatRule(weekly, everyOther, skipped, firstWeek)

    private fun sentence(rule: RepeatRule, room: Int = 1000) =
        ruleSentence(rule, EnglishWords) { it.length <= room }

    private fun whenLine(rule: RepeatRule, event: CalendarCell = CalendarCell(1, Tuesday)) =
        whenLine(rule, event, "6 PM", EnglishWords)

    @Test
    fun january2027StartsOnAFridayAndEveryColumnKeepsItsWeekday() {
        assertEquals(1, January2027.dayOfMonth(CalendarCell(0, 5)))
        assertTrue(January2027.inMonth(CalendarCell(0, 5)))
        val dates = (0 until 42).map { January2027.dayOfMonth(CalendarCell.of(it)) }
        assertEquals((27..31) + (1..31) + (1..6), dates)
        assertEquals((1..31).toList(), dates.filterIndexed { i, _ -> i in 5 until 36 })
        for (i in 0 until 42) assertEquals(i % 7, CalendarCell.of(i).day)
        assertEquals("Jan 19", dateOf(CalendarCell(3, Tuesday), EnglishWords))
        assertEquals("Dec 29", dateOf(CalendarCell(0, Tuesday), EnglishWords))
        assertEquals("Feb 2", dateOf(CalendarCell(5, Tuesday), EnglishWords))
    }

    @Test
    fun aSingleEventNamesItsDate() {
        assertEquals("Tuesday, Jan 5 at 6 PM", whenLine(rule()))
        assertEquals("Thursday, Jan 14 at 6 PM", whenLine(rule(), CalendarCell(2, 4)))
        assertEquals("Does not repeat", sentence(rule()))
    }

    @Test
    fun weeklyRules() {
        assertEquals("Repeats every Tuesday", sentence(rule(weekly = listOf(2))))
        assertEquals("Tuesdays at 6 PM", whenLine(rule(weekly = listOf(2))))
        assertEquals("Repeats every Tuesday and Thursday", sentence(rule(weekly = listOf(2, 4))))
        assertEquals("At 6 PM", whenLine(rule(weekly = listOf(2, 4))))
        assertEquals(
            "Repeats every Monday, Tuesday and Thursday",
            sentence(rule(weekly = listOf(1, 2, 4))),
        )
        assertEquals("Repeats every day", sentence(rule(weekly = (0..6).toList())))
    }

    @Test
    fun everyOtherWeekNamesWhereItStarts() {
        assertEquals(
            "Repeats every other Tuesday, from Jan 5",
            sentence(rule(everyOther = listOf(2), firstWeek = 1)),
        )
        assertEquals(
            "Repeats every other Tuesday and Friday, from Dec 29",
            sentence(rule(everyOther = listOf(2, 5))),
        )
        assertEquals(
            "Repeats every Monday, every other Tuesday",
            sentence(rule(weekly = listOf(1), everyOther = listOf(2))),
        )
    }

    @Test
    fun skippedDatesAreNamedUpToTwo() {
        val days = listOf(CalendarCell(2, 2), CalendarCell(3, 2), CalendarCell(4, 2))
        val weekly = listOf(2)
        assertEquals(
            "Repeats every Tuesday, except Jan 12",
            sentence(rule(weekly, skipped = days.take(1))),
        )
        assertEquals(
            "Repeats every Tuesday, except Jan 12 and Jan 19",
            sentence(rule(weekly, skipped = days.take(2))),
        )
        assertEquals(
            "Repeats every Tuesday, except 3 dates",
            sentence(rule(weekly, skipped = days)),
        )
    }

    @Test
    fun aLineTooLongUsesShortNamesAndThenCountsTheDates() {
        val two = rule(listOf(2, 4), skipped = listOf(CalendarCell(2, 2), CalendarCell(3, 4)))
        assertEquals("Repeats every Tuesday and Thursday, except Jan 12 and Jan 21", sentence(two))
        assertEquals("Repeats every Tue and Thu, except Jan 12 and Jan 21", sentence(two, 55))
        assertEquals("Repeats every Tue and Thu, except 2 dates", sentence(two, 45))
        assertEquals("Repeats every Tue and Thu, except 2 dates", sentence(two, 5))
        val one = rule(listOf(2), skipped = listOf(CalendarCell(2, 2)))
        assertEquals("Repeats every Tue, except 1 date", sentence(one, 5))
        assertEquals(
            "Repeats every other Tue",
            sentence(rule(everyOther = listOf(2), firstWeek = 1), 30),
        )
    }

    @Test
    fun theRuleIsReadBackFromTheHoles() {
        val holes = punched(Portrait, FoldSet.Weekly, Tuesday)
        assertEquals(rule(weekly = listOf(2)), repeatRule(holes))

        holes[CalendarCell(3, 2).index]!!.skipped = true
        assertEquals(
            rule(weekly = listOf(2), skipped = listOf(CalendarCell(3, 2))),
            repeatRule(holes),
        )

        for (hole in holes) hole?.skipped = true
        assertEquals(rule(), repeatRule(holes))

        for (hole in holes) {
            hole?.skipped = false
            hole?.healing = true
        }
        assertEquals(rule(), repeatRule(holes))

        assertEquals(
            rule(everyOther = listOf(4), firstWeek = 1),
            repeatRule(punched(Portrait, FoldSet.TwoWeeksSecond, 4)),
        )
    }
}
