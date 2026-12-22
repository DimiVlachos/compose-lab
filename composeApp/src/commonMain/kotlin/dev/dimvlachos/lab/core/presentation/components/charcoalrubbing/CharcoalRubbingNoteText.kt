package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd

internal data class CopiedLine(
    val line: Int,
    val start: Int,
    val end: Int,
    val edited: Boolean = false,
)

internal data class NoteRow(val text: String, val line: Int? = null)

internal class NoteReturn(val rows: List<NoteRow>, val wiped: List<Int>)

private class Change(val from: Int, val to: Int, val inserted: CharSequence)

@OptIn(ExperimentalFoundationApi::class)
internal class CharcoalRubbingNoteText(val field: TextFieldState = TextFieldState()) :
    InputTransformation {
    var copied: List<CopiedLine> = emptyList()
        private set

    private var seen = ""

    override fun TextFieldBuffer.transformInput() {
        reconcile(originalText.toString())
        val text = asCharSequence().toString()
        val list = changes
        follow(
            text,
            List(list.changeCount) {
                val before = list.getOriginalRange(it)
                val after = list.getRange(it)
                Change(before.min, before.max, text.substring(after.min, after.max))
            },
        )
    }

    fun rows(): List<NoteRow> {
        val text = field.text.toString()
        return if (text.isEmpty()) emptyList() else text.split('\n').map { NoteRow(it) }
    }

    fun land(rows: List<NoteRow>) {
        var at = 0
        copied = rows.mapNotNull { row ->
            val start = at
            at += row.text.length + 1
            row.line?.let { CopiedLine(it, start, start + row.text.length) }
        }
        write(rows.joinToString("\n") { it.text })
    }

    fun takeBack(): NoteReturn {
        val text = field.text.toString()
        reconcile(text)
        val blank = copied.filter { text.substring(it.start, it.end).isBlank() }
        var at = 0
        val rows =
            if (text.isEmpty()) {
                emptyList()
            } else {
                text.split('\n').mapNotNull { row ->
                    val start = at
                    val end = start + row.length
                    at = end + 1
                    val untouched = copied.find { !it.edited && it.start == start && it.end == end }
                    when {
                        untouched != null -> NoteRow(row, untouched.line)
                        row.isBlank() && blank.any { it.start in start..end } -> null
                        else -> NoteRow(row)
                    }
                }
            }
        val wiped = copied.filter { it.edited && it !in blank }.map { it.line }
        copied = emptyList()
        write(rows.filter { it.line == null }.joinToString("\n") { it.text })
        return NoteReturn(rows, wiped)
    }

    private fun write(text: String) {
        field.setTextAndPlaceCursorAtEnd(text)
        // The history would hold text that has since moved between the note and the sheet.
        field.undoState.clearHistory()
        seen = text
    }

    // Catches up with changes that never pass the transformation, the field's undo among them.
    private fun reconcile(current: String) {
        if (current == seen) return
        val shorter = minOf(current.length, seen.length)
        var head = 0
        while (head < shorter && current[head] == seen[head]) head++
        var tail = 0
        while (
            tail < shorter - head &&
                current[current.length - 1 - tail] == seen[seen.length - 1 - tail]
        ) tail++
        val inserted = current.substring(head, current.length - tail)
        follow(current, listOf(Change(head, seen.length - tail, inserted)))
    }

    private fun follow(text: String, changes: List<Change>) {
        copied = copied.mapNotNull { line ->
            var start = line.start
            var end = line.end
            // From the last change back, so the earlier ones keep their offsets.
            for (change in changes.asReversed()) {
                val moved = change.moveStart(start)
                end = maxOf(moved, change.moveEnd(end))
                start = moved
            }
            val whole =
                (start == 0 || text[start - 1] == '\n') && (end == text.length || text[end] == '\n')
            // Nothing left of it, not even its row: it was deleted.
            if (start == end && !whole) return@mapNotNull null
            val same = text.substring(start, end) == seen.substring(line.start, line.end)
            line.copy(start = start, end = end, edited = line.edited || !same || !whole)
        }
        seen = text
    }

    private fun Change.moveStart(start: Int): Int {
        val after = from + inserted.length
        return when {
            from == to && start == from && inserted.endsWith('\n') -> after
            start <= from -> start
            start < to -> after
            else -> start + after - to
        }
    }

    private fun Change.moveEnd(end: Int): Int {
        val after = from + inserted.length
        return when {
            end < from -> end
            end == from -> if (from < to || inserted.startsWith('\n')) end else after
            end <= to -> after
            else -> end + after - to
        }
    }
}
