package dev.dimvlachos.lab.sinkplugdemo

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.sinkplug.PlugPlace
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugState
import kotlinx.coroutines.delay

private const val Finger = -1L
private const val PollMs = 40L
private const val PatienceMs = 4000L

// The scripted finger over the field, in the field's own dp: it drags the plug out, then taps it
// home.
@Stable
internal class SinkPlugHand(private val plug: SinkPlugState, private val tour: DemoState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over, or the plug does not answer: nothing more is done.
    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    // Places are read afresh at every move, as the field changes when the screen turns.
    private val drain
        get() = Offset(plug.geometry.drainX, plug.geometry.drainY)

    private val park
        get() = Offset(plug.geometry.parkX, plug.geometry.parkY)

    suspend fun play() {
        stopped = false
        at = drain + Offset(-30f, 90f)
        show()
        move(SinkPlugDemos.ReachMs) { drain + Offset(2f, 5f) }
        rest(SinkPlugDemos.AimMs)
        press()
        rest(SinkPlugDemos.TapMs)
        move(SinkPlugDemos.PullMs) { park + Offset(1f, 5f) }
        lift()
        rest(SinkPlugDemos.LiftMs)
        move(SinkPlugDemos.AwayMs) { drain + Offset(-8f, 74f) }
        rest(SinkPlugDemos.SeeMs)
        move(SinkPlugDemos.BackMs) { park + Offset(1f, 5f) }
        press()
        rest(SinkPlugDemos.TapMs)
        lift()
        rest(SinkPlugDemos.LiftMs)
        move(SinkPlugDemos.LeaveMs) { drain + Offset(-26f, 90f) }
        hide()
        await { plug.place == PlugPlace.Seated && plug.level == 0f && plug.batches.isEmpty() }
    }

    private fun press() {
        if (over) return
        down = true
        pressing = plug.down(at.x, at.y, Finger)
    }

    private fun slide(to: Offset) {
        if (over) return
        at = to
        if (pressing) plug.move(to.x, to.y, Finger)
    }

    private fun lift() {
        if (over) return
        down = false
        if (pressing) plug.up(at.x, at.y, Finger)
        pressing = false
    }

    private suspend fun show() {
        animate(SinkPlugDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(SinkPlugDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        // A dragged plug settles by where it is.
        if (pressing) plug.cancel()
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
            val p = FastOutSlowInEasing.transform(it)
            slide(from + (to() - from) * p)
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
