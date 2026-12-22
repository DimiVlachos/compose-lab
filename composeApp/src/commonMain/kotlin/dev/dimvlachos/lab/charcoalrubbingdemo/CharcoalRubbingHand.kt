package dev.dimvlachos.lab.charcoalrubbingdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import dev.dimvlachos.lab.core.demo.RecordingLog
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.CharcoalRubbingNoteState
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.RubbingMode
import kotlinx.coroutines.delay

@Stable
internal class CharcoalRubbingHand(
    private val note: CharcoalRubbingNoteState,
    private val clearFocus: () -> Unit = {},
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    // The last frame's time, which the sheet reads a drag's speed from.
    private var now = 0L

    // Set when a real finger or the script's end takes over: the steps still running, and any
    // still queued, do nothing more. A new run has a new hand.
    private var stopped = false

    suspend fun play(control: String) {
        if (stopped) return
        when (control) {
            CharcoalRubbingDemos.Drape -> drape()
            CharcoalRubbingDemos.Rub -> rub()
            CharcoalRubbingDemos.Lift -> lift()
            CharcoalRubbingDemos.Undo -> undo()
            CharcoalRubbingDemos.Away -> away()
        }
    }

    fun stop() {
        stopped = true
        note.sheet.endScripted()
        down = false
        shown = 0f
    }

    private suspend fun drape() {
        clearFocus()
        waitFor(CharcoalRubbingDemos.Drape) { note.ready }
        val stage = note.stage ?: return
        val sheet = note.sheet
        at = Offset(stage.width * .7f, stage.height * .86f)
        press(Offset(sheet.width * .5f, 8f))
        drag(Offset(sheet.width * .52f, sheet.height * .92f), CharcoalRubbingDemos.DrapeMs)
        release()
        waitFor(CharcoalRubbingDemos.Drape) {
            sheet.mode == RubbingMode.Draped && sheet.curl >= 1f
        }
    }

    private suspend fun rub() {
        val lines = note.art?.relief?.lines ?: return
        for (line in listOf(lines.first(), lines.last())) {
            val box = line.box
            val y = box.center.y
            press(Offset(box.left, y + 3f))
            drag(Offset(box.right, y - 5f), CharcoalRubbingDemos.FirstLegMs)
            drag(Offset(box.left, y + 4f), CharcoalRubbingDemos.SecondLegMs)
            drag(Offset(box.right, y), CharcoalRubbingDemos.LastLegMs)
            release()
            pause(CharcoalRubbingDemos.RestMs)
        }
        pause(CharcoalRubbingDemos.BeforeLiftMs)
    }

    private suspend fun lift() {
        val sheet = note.sheet
        press(Offset(sheet.width - 51f, sheet.height - 24f))
        drag(Offset(sheet.width * .5f, sheet.height * .42f), CharcoalRubbingDemos.LiftMs)
        release()
        leave(CharcoalRubbingDemos.AsideAfterLiftMs)
        waitFor(CharcoalRubbingDemos.Lift) { sheet.mode == RubbingMode.Copied }
        pause(CharcoalRubbingDemos.SeeCopiedMs)
    }

    private suspend fun undo() {
        val sheet = note.sheet
        press(Offset(sheet.width * .5f, 10f))
        drag(Offset(sheet.width * .52f, sheet.height * .8f), CharcoalRubbingDemos.UndoMs)
        release()
        leave(CharcoalRubbingDemos.AsideAfterUndoMs)
        waitFor(CharcoalRubbingDemos.Undo) { sheet.mode == RubbingMode.Draped }
        pause(CharcoalRubbingDemos.SeeBackMs)
    }

    private suspend fun away() {
        note.sheet.putAway()
        waitFor(CharcoalRubbingDemos.Away) { note.sheet.mode == RubbingMode.Idle }
    }

    private suspend fun press(point: Offset) {
        move(CharcoalRubbingDemos.ToPressMs, { onStage(point) }, appear = true)
        if (stopped) return
        down = true
        delay(CharcoalRubbingDemos.PressMs)
        now = withFrameNanos { it } / 1_000_000L
        if (stopped) return
        note.sheet.press(point.x, point.y, Id, now, scripted = true)
    }

    private suspend fun drag(to: Offset, ms: Long) {
        move(ms, { onStage(to) }) {
            val point = onSheet(at)
            note.sheet.drag(point.x, point.y, Id, now)
        }
    }

    private fun release() {
        down = false
        if (!stopped) note.sheet.release(Id, now)
    }

    private suspend fun leave(ms: Long) {
        val stage = note.stage ?: return
        move(ms, { Offset(stage.width * .8f, stage.height * .8f) })
        val from = shown
        animate(CharcoalRubbingDemos.ShowMs) { shown = from * (1f - it) }
    }

    // The stage is read on every frame: the page slides as a keyboard leaves it.
    private fun onStage(point: Offset): Offset {
        val stage = note.stage ?: return point
        return Offset(
            stage.sheetLeft + point.x * stage.zoom,
            stage.sheetTop - stage.slide + point.y * stage.zoom,
        )
    }

    private fun onSheet(point: Offset): Offset {
        val stage = note.stage ?: return point
        return Offset(
            (point.x - stage.sheetLeft) / stage.zoom,
            (point.y + stage.slide - stage.sheetTop) / stage.zoom,
        )
    }

    private suspend fun move(
        ms: Long,
        to: () -> Offset,
        appear: Boolean = false,
        each: () -> Unit = {},
    ) {
        val from = at
        val shownFrom = shown
        animate(ms) {
            at = lerp(from, to(), ease(it))
            if (appear) shown = maxOf(shownFrom, (it * ms / CharcoalRubbingDemos.ShowMs))
            if (shown > 1f) shown = 1f
            each()
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { t ->
                now = t / 1_000_000L
                p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!stopped) frame(p)
        }
    }

    private suspend fun pause(ms: Long) {
        if (!stopped) delay(ms)
    }

    private suspend fun waitFor(step: String, ready: () -> Boolean) {
        var waited = 0L
        while (!stopped && !ready() && waited < WaitMs) {
            delay(40)
            waited += 40
        }
        if (!stopped && !ready()) RecordingLog.waited(CharcoalRubbingDemos.Id, step, WaitMs / 1000)
    }

    private fun ease(t: Float) = if (t < .5f) 2 * t * t else 1 - (2 - 2 * t) * (2 - 2 * t) / 2

    private companion object {
        const val Id = -1
        const val WaitMs = 12_000L
    }
}
