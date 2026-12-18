package dev.dimvlachos.lab.underdrawingdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState
import kotlin.math.min
import kotlinx.coroutines.delay

// [feed] and [button] are in the screen's dp.
@Stable
internal class UnderDrawingHand(
    private val state: UnderDrawingState,
    private val feed: () -> Rect?,
    private val button: () -> Offset?,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var holding = false

    suspend fun play(control: String) {
        when (control) {
            UnderDrawingDemos.Scroll -> scroll()
            UnderDrawingDemos.Pull -> pull()
            UnderDrawingDemos.Button -> tapButton()
        }
    }

    private suspend fun scroll() {
        waitFor { state.loaded }
        delay(UnderDrawingDemos.SeeMs)
        val f = feed() ?: return
        val x = f.width * .5f
        val y = f.height * .72f
        if (shown <= 0f) at = f.topLeft + Offset(f.width * .72f, f.height * .95f)
        glide(f.topLeft + Offset(x, y), UnderDrawingDemos.ToFeedMs)
        drag(f, x, y, 0f, -min(state.maxScroll, f.height * .55f), UnderDrawingDemos.DragMs)
        aside(f)
    }

    private suspend fun pull() {
        waitFor { state.loaded }
        val f = feed() ?: return
        val x = f.width * .5f
        val y = f.height * .3f
        if (shown <= 0f) at = f.topLeft + Offset(f.width * .8f, f.height * .9f)
        glide(f.topLeft + Offset(x, y), UnderDrawingDemos.ToFeedMs)
        val dy = state.scroll + 150f + UnderDrawingState.Slop
        drag(f, x, y, 3f, dy, UnderDrawingDemos.PullMs)
        aside(f)
    }

    private suspend fun tapButton() {
        waitFor { state.loaded }
        delay(UnderDrawingDemos.SeeMs)
        val b = button() ?: return
        if (shown <= 0f) at = b + Offset(-60f, 260f)
        glide(b, UnderDrawingDemos.ToFeedMs)
        down = true
        delay(UnderDrawingDemos.PressMs)
        down = false
        state.refresh()
        feed()?.let { aside(it) }
    }

    suspend fun settle() {
        waitFor { state.loaded && !state.pulling && state.pull == 0f }
    }

    private suspend fun drag(f: Rect, x: Float, y: Float, dx: Float, dy: Float, ms: Long) {
        down = true
        state.down(x, y, nowMs())
        holding = true
        delay(UnderDrawingDemos.GripMs)
        animate(ms) { p, t ->
            val e = UnderDrawingState.ease(p)
            val fx = x + dx * e
            val fy = y + dy * e
            at = f.topLeft + Offset(fx, fy)
            if (holding) state.move(fx, fy, t)
        }
        delay(UnderDrawingDemos.HoldMs)
        down = false
        if (holding) state.up(x + dx, y + dy, nowMs())
        holding = false
    }

    private suspend fun aside(f: Rect) {
        glide(f.topLeft + Offset(f.width * .8f, f.height * .9f), UnderDrawingDemos.AsideMs)
        val from = shown
        animate(UnderDrawingDemos.ShowMs) { p, _ -> shown = from * (1 - p) }
    }

    // A drag the hand still holds is cancelled, so it never refreshes.
    fun stop() {
        if (holding) state.cancel()
        holding = false
        down = false
        shown = 0f
    }

    private suspend fun glide(to: Offset, ms: Long) {
        val appear = shown <= 0f
        val from = at
        animate(ms) { p, _ ->
            if (appear) shown = (p * ms / UnderDrawingDemos.ShowMs).coerceAtMost(1f)
            val e = UnderDrawingState.ease(p)
            at = Offset(from.x + (to.x - from.x) * e, from.y + (to.y - from.y) * e)
        }
        shown = 1f
    }

    // 15 s outlasts any load or redraw.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 15_000L) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun nowMs() = withFrameNanos { it } / 1_000_000

    private suspend fun animate(ms: Long, frame: (Float, Long) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f) {
            var now = 0L
            withFrameNanos { t ->
                p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f)
                now = t / 1_000_000
            }
            frame(p, now)
        }
    }
}
