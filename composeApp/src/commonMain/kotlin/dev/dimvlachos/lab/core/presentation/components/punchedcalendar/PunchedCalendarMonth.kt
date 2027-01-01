package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset

internal data class CalendarCell(val week: Int, val day: Int) {
    val index: Int
        get() = week * January2027.Days + day

    companion object {
        fun of(index: Int) = CalendarCell(index / January2027.Days, index % January2027.Days)
    }
}

internal object January2027 {
    const val Weeks = 6
    const val Days = 7
    const val Cells = Weeks * Days

    // The column of January 1, a Friday, with weeks starting on Sunday.
    const val Lead = 5
    private const val Before = 31
    private const val Length = 31

    private fun offset(cell: CalendarCell): Int = cell.index - Lead + 1

    fun dayOfMonth(cell: CalendarCell): Int {
        val at = offset(cell)
        return when {
            at < 1 -> Before + at
            at > Length -> at - Length
            else -> at
        }
    }

    fun month(cell: CalendarCell): Int {
        val at = offset(cell)
        return when {
            at < 1 -> 0
            at > Length -> 2
            else -> 1
        }
    }

    fun inMonth(cell: CalendarCell): Boolean = month(cell) == 1
}

internal enum class DotPlace {
    Falling,
    Tray,
    Held,
    Home,
    In,
}

internal class PaperDot(val id: Int) {
    var place = DotPlace.Falling
    var x = 0f
    var y = 0f
    var turn = 0f
    var flip = 0f
    var front = false
    var size = 1f
    var slot = Offset.Zero

    var hole: PunchedHole? = null

    // Where the move under way began, and how far into it the dot is, in seconds.
    var fromX = 0f
    var fromY = 0f
    var fromTurn = 0f
    var fromFlip = 0f
    var elapsed = 0f
    var duration = 0f
}

internal class PunchedHole(
    val cell: CalendarCell,
    var v: Float,
    var dot: PaperDot,
    var cutWith: FoldSet,
) {
    var open = 0f
    var fill = 0f
    var seam = 1f
    var skipped = false
    var healing = false

    val openness: Float
        get() = open * (1 - fill)
}

@Immutable
internal data class RepeatRule(
    val weekly: List<Int>,
    val everyOther: List<Int>,
    val skipped: List<CalendarCell>,
    val firstWeek: Int,
) {
    val isEmpty: Boolean
        get() = weekly.isEmpty() && everyOther.isEmpty()
}

// Read back from the holes, so it can't disagree with the page.
internal fun repeatRule(holes: Array<PunchedHole?>): RepeatRule {
    val weekly = mutableListOf<Int>()
    val everyOther = mutableListOf<Int>()
    val skipped = mutableListOf<CalendarCell>()
    var firstWeek = 0
    for (day in 0 until January2027.Days) {
        val column =
            (0 until January2027.Weeks).mapNotNull { week ->
                holes[CalendarCell(week, day).index]?.takeUnless { it.healing }
            }
        if (column.all { it.skipped }) continue
        if (column.first().cutWith.everyOther) {
            if (everyOther.isEmpty()) firstWeek = column.first().cell.week
            everyOther += day
        } else {
            weekly += day
        }
        column.filter { it.skipped }.forEach { skipped += it.cell }
    }
    skipped.sortBy { it.index }
    return RepeatRule(weekly, everyOther, skipped, firstWeek)
}

@Immutable
internal data class CalendarWords(
    val days: List<String>,
    val shortDays: List<String>,
    val months: List<String>,
    val date: String,
    val single: String,
    val weekdayAt: String,
    val severalAt: String,
    val noRepeat: String,
    val repeats: String,
    val everyDay: String,
    val every: String,
    val everyOther: String,
    val except: String,
    val from: String,
    val oneDate: String,
    val manyDates: String,
    val comma: String,
    val and: String,
)

internal fun String.fill(first: String, second: String = "", third: String = ""): String =
    replace("%1\$s", first).replace("%2\$s", second).replace("%3\$s", third)

internal fun dateOf(cell: CalendarCell, words: CalendarWords): String =
    words.date.fill(
        words.months[January2027.month(cell)],
        January2027.dayOfMonth(cell).toString(),
    )

private fun CalendarWords.list(items: List<String>): String =
    if (items.size < 2) items.joinToString("")
    else and.fill(items.dropLast(1).reduce { a, b -> comma.fill(a, b) }, items.last())

internal fun whenLine(
    rule: RepeatRule,
    event: CalendarCell,
    time: String,
    words: CalendarWords,
): String {
    val days = rule.weekly + rule.everyOther
    return when (days.size) {
        0 -> words.single.fill(words.days[event.day], dateOf(event, words), time)
        1 -> words.weekdayAt.fill(words.days[days[0]], time)
        else -> words.severalAt.fill(time)
    }
}

internal fun ruleSentence(
    rule: RepeatRule,
    words: CalendarWords,
    fits: (String) -> Boolean,
): String {
    if (rule.isEmpty) return words.noRepeat
    fun line(short: Boolean, brief: Boolean): String {
        val names = if (short) words.shortDays else words.days
        val parts = buildList {
            if (rule.weekly.size == January2027.Days) {
                add(words.everyDay)
            } else if (rule.weekly.isNotEmpty()) {
                add(words.every.fill(words.list(rule.weekly.map { names[it] })))
            }
            if (rule.everyOther.isNotEmpty()) {
                add(words.everyOther.fill(words.list(rule.everyOther.map { names[it] })))
            }
        }
        val sentence = words.repeats.fill(parts.reduce { a, b -> words.comma.fill(a, b) })
        val skipped = rule.skipped
        return when {
            skipped.isNotEmpty() ->
                words.except.fill(
                    sentence,
                    when {
                        skipped.size < 3 && !brief -> words.list(skipped.map { dateOf(it, words) })
                        skipped.size == 1 -> words.oneDate
                        else -> words.manyDates.fill(skipped.size.toString())
                    },
                )
            rule.everyOther.isNotEmpty() && rule.weekly.isEmpty() && !brief ->
                words.from.fill(
                    sentence,
                    dateOf(CalendarCell(rule.firstWeek, rule.everyOther[0]), words),
                )
            else -> sentence
        }
    }
    val long = line(short = false, brief = false)
    if (fits(long)) return long
    val short = line(short = true, brief = false)
    if (fits(short)) return short
    return line(short = true, brief = true)
}
