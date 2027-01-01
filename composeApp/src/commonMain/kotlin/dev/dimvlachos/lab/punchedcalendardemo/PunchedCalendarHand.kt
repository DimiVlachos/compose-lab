package dev.dimvlachos.lab.punchedcalendardemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarCell
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarHint
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarStage
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedCalendarState
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.ease
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.foldButton
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.sizeButton
import kotlinx.coroutines.delay

private const val Finger = -1L
private const val PollMs = 40L
private const val PatienceMs = 4000L
private const val Tuesday = 2
private val Jan19 = CalendarCell(3, Tuesday)

@Stable
internal class PunchedCalendarHand(
    private val page: PunchedCalendarState,
    private val tour: DemoState,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over, or the page does not answer: nothing more is done.
    private var stopped = false

    // Read afresh at every move, as the stage changes when the screen turns.
    private val stage: CalendarStage
        get() = page.stage

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    suspend fun play() {
        stopped = false
        at = Offset(stage.across(.66f), stage.bottom + 30)
        show()
        fold(PunchedCalendarDemos.ReachMs, PunchedCalendarDemos.FoldMs)
        rest(PunchedCalendarDemos.SeeMs)
        punch { page.holes.isNotEmpty() }
        rest(PunchedCalendarDemos.SeeRuleMs)
        open()
        rest(PunchedCalendarDemos.SeeMs)
        skip()
        rest(PunchedCalendarDemos.SeeSkipMs)

        button({ stage.sizeButton(everyOther = true) }) { page.chooseEveryOther(true) }
        rest(PunchedCalendarDemos.SeeMs)
        fold(PunchedCalendarDemos.MoveMs, PunchedCalendarDemos.RefoldMs)
        rest(PunchedCalendarDemos.GoMs)
        punch { page.hint != CalendarHint.NextEveryOther }
        rest(PunchedCalendarDemos.SeeRuleMs)
        open()
        rest(PunchedCalendarDemos.GoMs)
        fillWithADot()
        rest(PunchedCalendarDemos.SeeRuleMs)

        fold(PunchedCalendarDemos.MoveMs, PunchedCalendarDemos.RefoldMs)
        rest(PunchedCalendarDemos.GoMs)
        rub()
        rest(PunchedCalendarDemos.SeeRuleMs)
        button({ stage.foldButton() }) { page.toggleFold() }
        await { page.open }
        button({ stage.sizeButton(everyOther = false) }) { page.chooseEveryOther(false) }
        hide()
        await { page.settled }
        if (!over) page.iron()
        await { page.settled }
    }

    private fun CalendarStage.across(part: Float): Float = pageLeft + pageWidth * part

    private fun CalendarStage.low(): Float = bottom - week * .45f

    private suspend fun fold(reach: Long, pull: Long) {
        drag(
            { Offset(stage.across(.6f), stage.low()) },
            { Offset(stage.across(.6f), stage.y0 + stage.week * .6f) },
            reach,
            pull,
        )
        await { page.stacked }
    }

    private suspend fun open() {
        drag(
            {
                Offset(stage.across(.6f), stage.stackBottom(page.foldSet) + stage.week * .7f)
            },
            { Offset(stage.across(.6f), stage.low()) },
            PunchedCalendarDemos.MoveMs,
            PunchedCalendarDemos.OpenMs,
        )
        await { page.open }
    }

    private suspend fun punch(punched: () -> Boolean) {
        move(PunchedCalendarDemos.ReachMs) {
            Offset(stage.colX(Tuesday) + 6, stage.stackTop(page.foldSet) + stage.week * .56f)
        }
        rest(PunchedCalendarDemos.AimMs)
        press()
        await(punched)
        lift()
    }

    private suspend fun skip() {
        move(PunchedCalendarDemos.ReachMs) {
            Offset(stage.colX(Tuesday) + 4, stage.middle(Jan19))
        }
        press()
        rest(PunchedCalendarDemos.TapMs)
        lift()
    }

    private fun CalendarStage.middle(cell: CalendarCell): Float = y0 + week * (cell.week + .55f)

    private suspend fun fillWithADot() {
        // The hole's own dot, lying on the ledge since the punch.
        val dot = page.scene.holes[Jan19.index]?.dot ?: return
        move(PunchedCalendarDemos.ReachMs) { Offset(dot.x, dot.y) }
        press()
        rest(PunchedCalendarDemos.AimMs)
        move(PunchedCalendarDemos.DropMs) {
            Offset(stage.colX(Jan19.day), stage.middle(Jan19))
        }
        lift()
    }

    private suspend fun rub() {
        fun row() = stage.stackTop(page.foldSet) + stage.week * .55f
        move(PunchedCalendarDemos.MoveMs) { Offset(stage.colX(6) + 6, row()) }
        press()
        // Across at once: a finger that lingers on the stack punches it instead.
        slide(Offset(at.x - 12, at.y))
        move(PunchedCalendarDemos.RubMs) { Offset(stage.colX(0) - 6, row()) }
        await { page.holes.isEmpty() }
        lift()
    }

    private suspend fun drag(from: () -> Offset, to: () -> Offset, reach: Long, pull: Long) {
        move(reach, from)
        press()
        rest(PunchedCalendarDemos.PressMs)
        move(pull, to)
        rest(PunchedCalendarDemos.PressMs)
        lift()
    }

    private suspend fun button(to: () -> Offset, act: () -> Unit) {
        move(PunchedCalendarDemos.MoveMs, to)
        if (over) return
        down = true
        delay(PunchedCalendarDemos.PressMs)
        down = false
        if (!over) act()
    }

    private fun press() {
        if (over) return
        down = true
        pressing = true
        page.down(at.x, at.y, Finger)
    }

    private fun slide(to: Offset) {
        if (over) return
        at = to
        if (pressing) page.move(to.x, to.y, Finger)
    }

    private fun lift() {
        if (over || !pressing) return
        down = false
        pressing = false
        page.up(at.x, at.y, Finger)
    }

    private suspend fun show() {
        animate(PunchedCalendarDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(PunchedCalendarDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        // A dragged fold or dot settles by the page's own rule.
        if (pressing) page.cancel(Finger)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun rest(ms: Long) {
        if (!over) delay(ms)
    }

    private suspend fun await(done: () -> Boolean) {
        var waited = 0L
        while (!over && !done()) {
            if (waited >= PatienceMs) {
                stop()
                tour.endReplay()
                return
            }
            delay(PollMs)
            waited += PollMs
        }
    }

    private suspend fun move(ms: Long, to: () -> Offset) {
        val from = at
        animate(ms) {
            val p = ease(it)
            val end = to()
            slide(Offset(from.x + (end.x - from.x) * p, from.y + (end.y - from.y) * p))
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !over) {
            withFrameNanos { p = ((it - start) / 1e6f / ms).coerceIn(0f, 1f) }
            if (!over) frame(p)
        }
    }
}
