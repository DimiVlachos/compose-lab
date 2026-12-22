package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextRange
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WREN = "WREN MILL BRIDGE"
private const val LAID = "LAID BY HAND, 1887"
private const val FLOODS = "ELEVEN FLOODS"

private fun copied(vararg rows: NoteRow): CharcoalRubbingNoteText =
    CharcoalRubbingNoteText().also { it.land(rows.toList()) }

private fun two() = copied(NoteRow(WREN, 0), NoteRow(FLOODS, 3))

private fun CharcoalRubbingNoteText.user(edit: TextFieldBuffer.() -> Unit) {
    val tracker = this
    field.edit {
        edit()
        with(tracker) { transformInput() }
    }
}

private fun CharcoalRubbingNoteText.text() = field.text.toString()

private fun CharcoalRubbingNoteText.typeAt(at: Int, text: String) = user { replace(at, at, text) }

private fun CharcoalRubbingNoteText.delete(from: Int, to: Int) = user { replace(from, to, "") }

private fun NoteReturn.untouched() = rows.mapNotNull { it.line }

private fun NoteReturn.plain() = rows.filter { it.line == null }.map { it.text }

@OptIn(ExperimentalTestApi::class)
class CharcoalRubbingNoteTextTest {
    @Test
    fun typingOnANewRowBeforeOrAfterALineLeavesItUntouched() {
        val before = two()
        before.typeAt(0, "Seen today\n")
        before.typeAt(before.text().length, "\nand more")
        val back = before.takeBack()

        assertEquals(listOf(0, 3), back.untouched())
        assertEquals(listOf("Seen today", "and more"), back.plain())
        assertEquals(emptyList(), back.wiped)
        assertEquals("Seen today\nand more", before.text())
    }

    @Test
    fun aNewRowBetweenTwoLinesLeavesBothUntouched() {
        val note = two()
        note.typeAt(WREN.length, "\nbetween")
        val back = note.takeBack()

        assertEquals(listOf(0, 3), back.untouched())
        assertEquals(listOf("between"), back.plain())
    }

    @Test
    fun typingAtALinesOuterEdgeOrInsideItEditsThatLineOnly() {
        for (at in listOf(0, 4, WREN.length)) {
            val note = two()
            note.typeAt(at, "x")
            val back = note.takeBack()

            assertEquals(listOf(3), back.untouched(), "typed at $at")
            assertEquals(listOf(0), back.wiped, "typed at $at")
            assertEquals(1, back.plain().size)
            assertEquals(WREN.length + 1, back.plain().single().length)
        }
    }

    @Test
    fun changingAcrossTwoLinesEditsBoth() {
        val note = two()
        note.user { replace(WREN.length - 3, WREN.length + 4, "-") }
        val back = note.takeBack()

        assertEquals(emptyList(), back.untouched())
        assertEquals(listOf(0, 3), back.wiped)
        assertEquals(listOf("WREN MILL BRI-VEN FLOODS"), back.plain())
    }

    @Test
    fun replacingEverythingKeepsWhatWasTypedAndOnlyOneLineCountsAsEdited() {
        val note = two()
        note.user { replace(0, length, "gone") }
        val back = note.takeBack()

        assertEquals(listOf("gone"), back.plain())
        assertEquals(listOf(0), back.wiped)
        assertEquals("gone", note.text())
    }

    @Test
    fun aDeletedOrBlankedLineLosesItsRowAndIsNotWiped() {
        val deleted = two()
        deleted.delete(0, WREN.length + 1)
        deleted.typeAt(0, "x\n")
        val first = deleted.takeBack()
        assertEquals(listOf(3), first.untouched())
        assertEquals(listOf("x"), first.plain())
        assertEquals(emptyList(), first.wiped)

        val blanked = two()
        blanked.delete(0, WREN.length)
        val second = blanked.takeBack()
        assertEquals(listOf(3), second.untouched())
        assertEquals(emptyList(), second.plain())
        assertEquals(emptyList(), second.wiped)

        val spaces = two()
        spaces.user { replace(0, WREN.length, "   ") }
        assertEquals(1, spaces.takeBack().rows.size)
    }

    @Test
    fun aLineClearedAndRetypedIsEdited() {
        val note = two()
        note.delete(0, WREN.length)
        note.typeAt(0, WREN)
        val back = note.takeBack()

        assertEquals(listOf(3), back.untouched())
        assertEquals(listOf(WREN), back.plain())
        assertEquals(listOf(0), back.wiped)
    }

    @Test
    fun joiningOrSplittingALineEditsIt() {
        val joined = two()
        joined.delete(WREN.length, WREN.length + 1)
        assertEquals(listOf(0, 3), joined.takeBack().wiped)

        val split = two()
        split.typeAt(4, "\n")
        val back = split.takeBack()
        assertEquals(listOf(0), back.wiped)
        assertEquals(listOf("WREN", " MILL BRIDGE"), back.plain())
        assertEquals(listOf(3), back.untouched())
    }

    @Test
    fun theSameTextTypedByHandIsNotTaken() {
        val note = copied(NoteRow(WREN, 0))
        note.typeAt(WREN.length, "\n$WREN")
        val back = note.takeBack()

        assertEquals(listOf(0), back.untouched())
        assertEquals(listOf(WREN), back.plain())
        assertEquals(WREN, note.text())
    }

    @Test
    fun copyThenUndoGivesBackTheExactOriginal() {
        for (original in listOf("", "kept", "a\n\nb", "kept\n")) {
            val note = CharcoalRubbingNoteText()
            if (original.isNotEmpty()) note.field.edit { append(original) }
            note.land(note.rows() + NoteRow(WREN, 0) + NoteRow(LAID, 1))
            note.takeBack()

            assertEquals(original, note.text())
        }
    }

    @Test
    fun anEditedLineAloneIsKeptAndASecondLiftAppendsAfterIt() {
        val note = two()
        note.typeAt(note.text().length, " (1927?)")
        val back = note.takeBack()
        assertEquals(listOf(0), back.untouched())
        assertEquals(listOf("$FLOODS (1927?)"), back.plain())

        note.land(note.rows() + NoteRow(WREN, 0))
        assertEquals("$FLOODS (1927?)\n$WREN", note.text())
        val again = note.takeBack()
        assertEquals(listOf(0), again.untouched())
        assertEquals("$FLOODS (1927?)", note.text())
    }

    @Test
    fun landingTheReturnedRowsAgainTracksTheSameLines() {
        val note = two()
        note.typeAt(0, "x\n")
        note.land(note.takeBack().rows)

        assertEquals("x\n$WREN\n$FLOODS", note.text())
        assertEquals(listOf(0, 3), note.takeBack().untouched())
    }

    @Test
    fun aFieldUndoAfterAnEditIsReadCorrectly() = runComposeUiTest {
        val note = two()
        setContent {
            BasicTextField(
                state = note.field,
                modifier = Modifier.testTag("block"),
                inputTransformation = note,
            )
        }
        onNodeWithTag("block").performTextInputSelection(TextRange(0))
        onNodeWithTag("block").performTextInput("top\n")
        onNodeWithTag("block").performTextInputSelection(TextRange(note.text().length))
        onNodeWithTag("block").performTextInput("!")
        waitForIdle()
        runOnIdle { note.field.undoState.undo() }
        waitForIdle()
        runOnIdle {
            assertEquals("top\n$WREN\n$FLOODS", note.text())
            val back = note.takeBack()
            assertEquals(listOf(0), back.untouched())
            assertEquals(listOf(3), back.wiped)
            assertEquals("top\n$FLOODS", note.text())
        }
    }

    @Test
    fun randomEditsNeverChangeTextOutsideTheCopiedLines() {
        val random = Random(1887)
        val lines = listOf(WREN, LAID, "IT HAS OUTLASTED", FLOODS)
        val pieces = listOf("a", " ", "\n", "xy\n", "\nzw", "MILL", "", "")
        val note = CharcoalRubbingNoteText()
        var edits = 0
        var taken = 0
        while (edits < 500) {
            val before = note.text()
            val added = lines.indices.filter { random.nextBoolean() }.map { NoteRow(lines[it], it) }
            note.land(note.rows() + added)
            assertTrue(note.text().startsWith(before), "copying changed what was there")

            repeat(random.nextInt(4)) {
                val old = note.text()
                note.user {
                    val from = random.nextInt(length + 1)
                    val to = (from + random.nextInt(6).let { if (it > 3) 0 else it })
                    replace(from, to.coerceAtMost(length), pieces.random(random))
                }
                edits++
                if (random.nextInt(8) == 0) note.field.edit { replace(0, length, old) }
            }

            val rowsBefore = note.text().split('\n')
            val back = note.takeBack()
            var at = 0
            val removed = mutableListOf<String>()
            for (row in back.rows) {
                while (rowsBefore[at] != row.text) removed += rowsBefore[at++]
                at++
            }
            removed += rowsBefore.drop(at)
            assertTrue(removed.all { it.isBlank() }, "undo took $removed")
            for (row in back.rows) row.line?.let { assertEquals(lines[it], row.text) }
            assertEquals(back.plain().joinToString("\n"), note.text())
            assertTrue(back.untouched().none { it in back.wiped })
            taken += back.untouched().size
        }
        assertTrue(taken > 50, "only $taken lines came back untouched")
    }
}
