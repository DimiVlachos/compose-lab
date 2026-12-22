@file:OptIn(ExperimentalTestApi::class)

package dev.dimvlachos.lab.charcoalrubbingdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.catalog.Catalog
import dev.dimvlachos.lab.charcoalrubbingdemo.presentation.components.CharcoalRubbingDemo
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.CharcoalRubbingNoteState
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.RubbingMode
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.RubbingStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class CharcoalRubbingDemosTest {
    private val demo = CharcoalRubbingDemos.all.single()

    private class Open(val note: CharcoalRubbingNoteState, val scope: CoroutineScope) {
        val text: String
            get() = note.note.field.text.toString()
    }

    private fun ComposeUiTest.open(state: DemoState): Open {
        val note = CharcoalRubbingNoteState(CharcoalRubbingTravelNote)
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(412.dp, 820.dp)) {
                CharcoalRubbingDemo(state, note, reducedMotion = false)
            }
        }
        waitUntil(timeoutMillis = 60_000) { note.ready }
        waitForIdle()
        mainClock.autoAdvance = false
        return Open(note, scope)
    }

    private fun ComposeUiTest.advanceUntil(limit: Long, done: () -> Boolean = { false }) {
        var waited = 0L
        while (waited < limit && !done()) {
            mainClock.advanceTimeBy(100)
            waited += 100
        }
    }

    @Test
    fun itIsATallDemoTheCatalogFinds() {
        assertEquals("charcoalrubbing.copy", demo.id)
        assertTrue(demo.tall)
        assertSame(demo, Catalog.find("charcoalrubbing.copy"))
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text), demo.tags)
    }

    @Test
    fun theScriptDrapesRubsLiftsUndoesAndPutsThePaperAway() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        val d = CharcoalRubbingDemos
        assertEquals(
            listOf(d.Drape, d.Rub, d.Lift, d.Undo, d.Away).map { "tapControl($it)" },
            controller.calls.map { it.second },
        )
        // The prototype waits a second before its finger shows.
        assertEquals(1000L, controller.calls.first().first)
    }

    @Test
    fun theScriptCopiesTheFirstAndLastLinesAndEndsAsItBegan() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val open = open(state)
            val sheet = open.note.sheet
            var finished = false
            open.scope.launch {
                demo.script.play(state)
                finished = true
            }
            advanceUntil(30_000) { sheet.mode == RubbingMode.Copied }
            // The text is written in the frame after the one that lands the words.
            repeat(2) { mainClock.advanceTimeByFrame() }
            assertEquals("WREN MILL BRIDGE\nELEVEN FLOODS", open.text)
            advanceUntil(30_000) { finished }
            assertTrue(finished)
            assertEquals("", open.text)
            assertEquals(RubbingMode.Idle, sheet.mode)
            assertEquals(RubbingStatus.Photo, sheet.status)
            assertEquals(0, open.note.scroll.value)
            onAllNodes(isFocused()).assertCountEquals(0)
        }

    @Test
    fun aTouchStopsTheScript() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val open = open(state)
            val sheet = open.note.sheet
            open.scope.launch { demo.script.play(state) }
            advanceUntil(30_000) { sheet.isRead(0) }
            assertTrue(sheet.isRead(0))
            onNodeWithText("Vermont, day three").performTouchInput { click() }
            advanceUntil(30_000)
            assertFalse(sheet.isRead(3))
            assertEquals(RubbingMode.Draped, sheet.mode)
            assertEquals("", open.text)
        }
}
