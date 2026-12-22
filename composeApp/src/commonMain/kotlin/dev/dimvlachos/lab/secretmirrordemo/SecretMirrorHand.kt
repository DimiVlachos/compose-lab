package dev.dimvlachos.lab.secretmirrordemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The finger that plays the demo, in dp on the stage, through the same calls a real one makes.
@Stable
internal class SecretMirrorHand(private val mirror: SecretMirrorState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var screenW = 0f
    var screenH = 0f

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private var clock = 0L

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            SecretMirrorDemos.Hide -> hide()
            SecretMirrorDemos.Read -> read()
            SecretMirrorDemos.Show -> show()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) mirror.cancel(Finger)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun hide() {
        val standing = mirror.progress > 0f
        waitFor {
            mirror.ready && mirror.layout != null && !mirror.hidden && mirror.progress <= 0f
        }
        // A list that had to stand up first is seen for as long as one that was already there.
        if (standing) delay(SecretMirrorDemos.StartMs)
        val layout = mirror.layout ?: return
        if (stopped || mirror.hidden) return
        at = Offset(screenW * .6f, screenH * .7f)
        appearAndMove(layout.eye, SecretMirrorDemos.ToEyeMs)
        tap()
        if (stopped) return
        move(Offset(screenW * .8f, screenH * .5f), SecretMirrorDemos.AwayMs)
        vanish()
        waitFor { mirror.progress >= 1f }
    }

    private suspend fun read() {
        waitFor { mirror.ready && mirror.hidden && mirror.progress >= 1f }
        delay(SecretMirrorDemos.SettleMs)
        val layout = mirror.layout ?: return
        if (stopped || !mirror.hidden) return
        // Where it takes the mirror, in the mirror's own size on a ring.
        val grip = Offset(0f, -.55f * layout.r)
        val pose = mirror.pose()
        at = Offset(screenW * .8f, screenH * .5f)
        appearAndMove(pose.foot + grip * pose.scale, SecretMirrorDemos.ToMirrorMs)
        if (stopped) return
        press()
        delay(SecretMirrorDemos.GrabMs)
        move(layout.rings[0] + grip, SecretMirrorDemos.FirstLegMs)
        delay(SecretMirrorDemos.HoldMs)
        move(layout.rings[1] + grip, SecretMirrorDemos.SecondLegMs)
        delay(SecretMirrorDemos.HoldMs)
        move(layout.park + grip * pose.scale, SecretMirrorDemos.PutAwayMs)
        release()
    }

    private suspend fun show() {
        delay(SecretMirrorDemos.RestMs)
        val layout = mirror.layout ?: return
        if (stopped || !mirror.hidden) return
        appearAndMove(layout.eye, SecretMirrorDemos.BackToEyeMs)
        tap()
        if (stopped) return
        move(Offset(screenW * .7f, screenH * .6f), SecretMirrorDemos.AwayMs)
        vanish()
        waitFor { mirror.progress <= 0f }
    }

    private suspend fun tap() {
        if (stopped) return
        press()
        delay(SecretMirrorDemos.PressMs)
        release()
    }

    private suspend fun press() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped) return
        down = true
        pressing = true
        mirror.down(at.x, at.y, Finger, clock)
    }

    private fun release() {
        if (stopped || !pressing) return
        down = false
        pressing = false
        mirror.up(at.x, at.y, Finger, clock)
    }

    // Polls [ready] for up to 12 s, longer than any of the mirror's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        val from = shown
        launch { animate(SecretMirrorDemos.ShowMs) { shown = from + (1f - from) * it } }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(SecretMirrorDemos.ShowMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = easeInOut(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) mirror.move(at.x, at.y, Finger, clock)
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

private fun easeInOut(t: Float): Float {
    val back = 2f - 2f * t
    return if (t < .5f) 4f * t * t * t else 1f - back * back * back / 2f
}
