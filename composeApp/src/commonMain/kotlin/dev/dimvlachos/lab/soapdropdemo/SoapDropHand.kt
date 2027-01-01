package dev.dimvlachos.lab.soapdropdemo

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapDropState
import kotlinx.coroutines.delay

private const val PollMs = 40L
private const val PatienceMs = 4000L

@Stable
internal class SoapDropHand(private val drop: SoapDropState, private val tour: DemoState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    // Places are read afresh at every move, as the stage changes when the screen turns.
    private fun place(across: Float, down: Float) = Offset(drop.width * across, drop.height * down)

    private val low
        get() = Offset(drop.width * .28f, drop.height - 178f)

    suspend fun play() {
        stopped = false
        await { drop.width > 0f }
        at = place(.72f, .6f)
        show()
        move(SoapDropDemos.ReachMs) { place(.5f, .44f) }
        tap()
        rest(SoapDropDemos.BeatMs)
        hide()
        rest(SoapDropDemos.GoneMs)
        await { drop.still }
        show()
        rest(SoapDropDemos.BeatMs)
        tap()
        rest(SoapDropDemos.SeeMs)
        await { drop.still }
        move(SoapDropDemos.LowerMs) { low }
        tap()
        rest(SoapDropDemos.BeatMs)
        hide()
        rest(SoapDropDemos.SeeMs)
        await { drop.still }
        at = place(.6f, .5f)
        show()
        rest(SoapDropDemos.BeatMs)
        tap()
        rest(SoapDropDemos.LiftMs)
        hide()
        await { drop.still }
    }

    private suspend fun tap() {
        if (over) return
        down = true
        drop.toggle(at.x, at.y)
        rest(SoapDropDemos.PressMs)
        down = false
    }

    private suspend fun show() {
        animate(SoapDropDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(SoapDropDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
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
            if (!over) at = from + (to() - from) * p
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
