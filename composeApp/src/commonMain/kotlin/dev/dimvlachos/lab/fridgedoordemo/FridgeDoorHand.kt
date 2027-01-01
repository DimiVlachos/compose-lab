package dev.dimvlachos.lab.fridgedoordemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorState
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.MaxAngle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
internal class FridgeDoorHand(
    private val door: FridgeDoorState,
    private val clearTicks: () -> Unit,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private var clock = 0L

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            FridgeDoorDemos.Open -> open()
            FridgeDoorDemos.Shut -> shut()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) door.release(Finger, clock, lost = true)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun open() {
        if (!waitFor { door.layout != null }) return
        if (door.open) door.setOpen(false)
        if (!waitFor { door.stuck }) return
        door.choose(0)
        clearTicks()
        if (!waitFor { door.slide == 1f }) return
        val stage = door.layout ?: return
        val x = stage.width / 360f
        val y = stage.height
        at = Offset(64f * x, y * .62f)
        appearAndMove(Offset(58f * x, y * .56f), FridgeDoorDemos.ToPageMs)
        press()
        delay(FridgeDoorDemos.PressMs)
        move(Offset(80f * x, y * .56f), FridgeDoorDemos.SealMs, ::smooth)
        delay(FridgeDoorDemos.FeelMs)
        val far = stage.screenX(stage.width - 58f * x, MaxAngle)
        move(Offset(far, y * .54f), FridgeDoorDemos.OpenMs, ::smooth)
        delay(FridgeDoorDemos.HoldMs)
        release()
        move(at + Offset(8f, 26f), FridgeDoorDemos.AwayMs)
        vanish()
        waitFor { door.angle > MaxAngle - .3f }
    }

    private suspend fun shut() {
        if (!waitFor { door.open && door.angle > MaxAngle - .3f }) return
        delay(FridgeDoorDemos.LightMs)
        val stage = door.layout ?: return
        val grabbed = stage.doorWidth * .86f
        at = Offset(stage.screenX(grabbed, MaxAngle), stage.height * .6f)
        appear()
        delay(FridgeDoorDemos.GrabMs)
        press()
        delay(FridgeDoorDemos.TakeMs)
        move(
            Offset(stage.screenX(grabbed, 11f), stage.height * .58f),
            FridgeDoorDemos.PushMs,
            ::smooth,
        )
        release()
        if (!stopped && door.open) door.setOpen(false)
        vanish()
        if (!waitFor { door.stuck }) return
        delay(FridgeDoorDemos.AfterShutMs)
    }

    private suspend fun press() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped) return
        shown = 1f
        down = true
        pressing = true
        door.down(at.x, at.y, Finger, clock)
    }

    private fun drag() {
        if (pressing) door.move(at.x, at.y, Finger, clock)
    }

    private fun release() {
        if (stopped || !pressing) return
        down = false
        pressing = false
        door.release(Finger, clock)
    }

    // Polls [ready] for up to 12 s, longer than any of the door's moves.
    private suspend fun waitFor(ready: () -> Boolean): Boolean {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
        return !stopped && ready()
    }

    private suspend fun appear() = animate(FridgeDoorDemos.FadeMs) { shown = it }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        launch { appear() }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(FridgeDoorDemos.FadeMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long, ease: (Float) -> Float = ::easeInOut) {
        val from = at
        animate(ms) {
            val p = ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            drag()
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (stopped) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { now ->
                clock = now / 1_000_000
                p = ((now - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!stopped) frame(p)
        }
    }

    private companion object {
        // No real pointer has a negative id.
        const val Finger = -1L
    }
}

private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

private fun easeInOut(t: Float): Float {
    val back = 2f - 2f * t
    return if (t < .5f) 4f * t * t * t else 1f - back * back * back / 2f
}
