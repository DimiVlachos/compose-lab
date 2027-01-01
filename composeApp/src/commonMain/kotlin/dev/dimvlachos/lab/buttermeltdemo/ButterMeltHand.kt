package dev.dimvlachos.lab.buttermeltdemo

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterLayout
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltKept
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltState
import dev.dimvlachos.lab.core.presentation.components.buttermelt.UndoHeight
import dev.dimvlachos.lab.core.presentation.components.buttermelt.UndoWidth
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

private const val PollMs = 40L
private const val PatienceMs = 6000L
private const val SeeMelted = .56f
private val InOut = CubicBezierEasing(.645f, .045f, .355f, 1f)

@Stable
internal class ButterMeltHand(
    private val list: ButterMeltState,
    private val kept: ButterMeltKept,
    private val tour: DemoState,
) {
    // In dp of the stage.
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var stopped = false
    private var clock = 0L

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    // Read afresh at every move, as the stage changes when the screen turns.
    private val layout: ButterLayout
        get() = checkNotNull(list.layout)

    suspend fun play() {
        stopped = false
        await { list.layout != null && kept.art != null }
        if (over) return
        list.reset()

        val row = list.rows[1]
        val y = list.rowTop(row) + layout.rowHeight / 2 + 4
        at = Offset(layout.listWidth - 70, y + 30)
        move(ButterMeltDemos.ReachMs) { Offset(layout.listWidth - 84, y) }
        press()
        rest(ButterMeltDemos.GripMs)
        move(ButterMeltDemos.SwipeMs) { Offset(layout.listWidth - 252, y + 3) }
        lift()
        rest(ButterMeltDemos.SeeDropMs)
        hide()

        await { list.bodies.any { it.row === row && it.m > SeeMelted } }
        if (over) return
        at = Offset(layout.width - 40, layout.height - layout.bottomInset - 30)
        move(ButterMeltDemos.ToUndoMs) {
            Offset(list.undoLeft + UndoWidth / 2, list.undoTop + UndoHeight / 2)
        }
        press()
        rest(ButterMeltDemos.TapMs)
        lift()
        rest(ButterMeltDemos.SeeBackMs)
        hide()
        await { list.bodies.isEmpty() && list.pan == 0f }
    }

    fun stop() {
        stopped = true
        down = false
        shown = 0f
        list.cancelScripted()
    }

    private fun press() {
        if (over) return
        down = true
        list.down(at.x, at.y, clock, scripted = true)
    }

    private fun lift() {
        if (over) return
        down = false
        list.up(at.x, at.y, clock, scripted = true)
    }

    private suspend fun rest(ms: Long) {
        if (!over) delay(ms)
    }

    private suspend fun await(done: () -> Boolean) {
        var waited = 0L
        while (!over && !done()) {
            // The melt takes as long as the phone's setting for messages says.
            if (waited >= PatienceMs + (list.lifeSeconds * 1000).toLong()) {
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
        val before = shown
        animate(ms) { elapsed ->
            shown = max(before, min(1f, elapsed / ButterMeltDemos.ShowMs))
            at = lerp(from, to(), InOut.transform(min(1f, elapsed / ms)))
            if (down) list.move(at.x, at.y, clock, scripted = true)
        }
    }

    private suspend fun hide() {
        val from = shown
        animate(ButterMeltDemos.ShowMs) { shown = from * (1 - it / ButterMeltDemos.ShowMs) }
    }

    // [frame] takes the milliseconds gone, no more than [ms].
    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var elapsed = 0f
        while (elapsed < ms && !over) {
            withFrameNanos {
                clock = it / 1_000_000
                elapsed = min((it - start) / 1e6f, ms.toFloat())
            }
            if (!over) frame(elapsed)
        }
    }
}
