package dev.dimvlachos.lab.teasteepdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaPlace
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaRim
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
internal class TeaSteepHand(private val tea: TeaSteepState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            TeaSteepDemos.Pull -> pull()
            TeaSteepDemos.Lemon -> lemon()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) tea.release(Finger, cancelled = true)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun pull() {
        val place = placed() ?: return
        val anchor = place.anchor
        val grip = place.rest + TeaSteepDemos.Grip
        val deep = grip + place.range * TeaSteepDemos.Depth
        at = Offset(anchor - 30f, place.height * .55f)
        appearAndMove(Offset(anchor + 4f, grip), TeaSteepDemos.ReachMs)
        press()
        delay(TeaSteepDemos.PressMs)
        move(Offset(anchor - 8f, deep), TeaSteepDemos.PullMs)
        delay(TeaSteepDemos.LookMs)
        release()
        move(Offset(anchor - 50f, deep + 38f), TeaSteepDemos.AwayMs)
        vanish()
        still()
    }

    private suspend fun lemon() {
        val place = placed() ?: return
        val lemon = place.lemonX
        at = Offset(lemon - 30f, TeaRim + 180f)
        appearAndMove(Offset(lemon + 2f, TeaRim + 30f), TeaSteepDemos.ToLemonMs)
        press()
        delay(TeaSteepDemos.SqueezeMs)
        release()
        delay(TeaSteepDemos.AfterSqueezeMs)
        move(Offset(lemon - 50f, TeaRim + 190f), TeaSteepDemos.OffLemonMs)
        vanish()
        still()
    }

    private suspend fun placed(): TeaPlace? = if (waitFor { tea.place != null }) tea.place else null

    private suspend fun still() {
        waitFor { tea.settled }
    }

    private fun press() {
        if (stopped) return
        down = true
        pressing = tea.down(at.x, at.y, Finger)
    }

    private fun release() {
        if (stopped) return
        down = false
        if (pressing) tea.release(Finger)
        pressing = false
    }

    // Polls [ready] for up to 12 s, longer than the tea takes to come to rest.
    private suspend fun waitFor(ready: () -> Boolean): Boolean {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
        return !stopped && ready()
    }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        launch { animate(TeaSteepDemos.FadeMs) { shown = it } }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(TeaSteepDemos.FadeMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = easeInOut(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) tea.move(at.x, at.y, Finger)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (stopped) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { now -> p = ((now - start) / 1e6f / ms).coerceIn(0f, 1f) }
            if (!stopped) frame(p)
        }
    }

    private companion object {
        // No real pointer has a negative id.
        const val Finger = -1L
    }
}

private fun easeInOut(t: Float): Float {
    val back = 2f - 2f * t
    return if (t < .5f) 4f * t * t * t else 1f - back * back * back / 2f
}
