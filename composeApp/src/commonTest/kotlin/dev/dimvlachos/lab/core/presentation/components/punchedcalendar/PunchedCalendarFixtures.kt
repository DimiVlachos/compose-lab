package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

internal val EnglishWords =
    CalendarWords(
        days =
            listOf(
                "Sunday",
                "Monday",
                "Tuesday",
                "Wednesday",
                "Thursday",
                "Friday",
                "Saturday",
            ),
        shortDays = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"),
        months = listOf("Dec", "Jan", "Feb"),
        date = "%1\$s %2\$s",
        single = "%1\$s, %2\$s at %3\$s",
        weekdayAt = "%1\$ss at %2\$s",
        severalAt = "At %1\$s",
        noRepeat = "Does not repeat",
        repeats = "Repeats %1\$s",
        everyDay = "every day",
        every = "every %1\$s",
        everyOther = "every other %1\$s",
        except = "%1\$s, except %2\$s",
        from = "%1\$s, from %2\$s",
        oneDate = "1 date",
        manyDates = "%1\$s dates",
        comma = "%1\$s, %2\$s",
        and = "%1\$s and %2\$s",
    )

internal val Portrait = CalendarStage(411f, 780f)

internal const val Tuesday = 2

internal fun CalendarStage.middleOfRow(row: Int): Float = y0 + week * (row + .5f)

internal fun punched(
    stage: CalendarStage,
    set: FoldSet,
    day: Int,
    y: Float = stage.middleOfRow(set.punchRow),
    into: Array<PunchedHole?> = arrayOfNulls(42),
): Array<PunchedHole?> {
    punchThrough(stage, set, y, FoldedPage()) { row ->
        val cell = CalendarCell(row.toInt(), day)
        into[cell.index] =
            PunchedHole(cell, row - row.toInt(), PaperDot(cell.index), set).also { it.open = 1f }
    }
    return into
}
