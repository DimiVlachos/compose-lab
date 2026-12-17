package dev.dimvlachos.lab.crystalballdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.RecordingLog
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState
import dev.dimvlachos.lab.core.presentation.components.crystalball.SlotPhase
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

@Stable
internal class CrystalBallHand(
    private val ball: CrystalBallState,
    private val sounds: SoundPlayer = SilentSoundPlayer,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var screenW = 0f
    var screenH = 0f

    // Set when a real finger or the script's end takes over: the steps still running, and any
    // still queued, do nothing more. A new run has a new hand.
    private var stopped = false

    suspend fun play(control: String) {
        when (control) {
            CrystalBallDemos.Field -> field()
            CrystalBallDemos.Type -> type()
            CrystalBallDemos.Read -> read()
            CrystalBallDemos.Sweep -> sweep()
            CrystalBallDemos.Settle -> settle()
        }
    }

    // A tap on the field, as the prototype's: it doesn't take focus, so no keyboard comes up
    // over the clip.
    private suspend fun field() {
        at = Offset(screenW * .62f, screenH * .7f)
        show()
        move(Offset(ball.ball.x + 110f, ball.ball.y + 2f), CrystalBallDemos.ToFieldMs)
        down = true
        delay(CrystalBallDemos.PressMs)
        down = false
    }

    // Each key is due at its time from the start, read off the frame clock, so slow frames type
    // several keys at once rather than falling behind the script's next step.
    private suspend fun type() {
        val text = CrystalBallDemos.Typed
        val start = withFrameNanos { it }
        var due = 0L
        var i = 0
        while (i < text.length) {
            val ms = withFrameNanos { (it - start) / 1_000_000L }
            while (i < text.length && ms >= due) {
                if (stopped) return
                val ch = text[i]
                ball.field.edit { append(ch) }
                // The hand's own key: real typing has the keyboard's click.
                sounds.play(Sound.CrystalKey)
                due += CrystalBallDemos.KeyMs
                i++
            }
        }
    }

    private suspend fun read() {
        move(Offset(screenW * .74f, screenH * .66f), CrystalBallDemos.AsideMs)
        waitFor(CrystalBallDemos.Read) { risen() }
    }

    // From the ball itself, never left of it: a drag that starts near the side edge is Android's
    // back gesture.
    private suspend fun sweep() {
        waitFor(CrystalBallDemos.Sweep) { risen() }
        if (stopped) return
        val b = ball.ball
        val sx = CrystalBallDemos.sweepFrom(b.x)
        val y0 = b.y + 8f
        move(Offset(sx, y0), CrystalBallDemos.ToBallMs)
        if (stopped) return
        down = true
        ball.sweepDown(sx, y0, scripted = true)
        animate(CrystalBallDemos.SweepMs) {
            val e = CrystalBallState.ease(it)
            at = Offset(sx + CrystalBallDemos.SweepDp * e, y0 - 10f * sin(it * PI.toFloat()))
            ball.sweepMove(at.x, at.y, scripted = true)
        }
        down = false
        ball.sweepUp(scripted = true)
    }

    private suspend fun settle() {
        val b = ball.ball
        move(Offset(b.x + 90f, b.y + 150f), CrystalBallDemos.SweepAsideMs)
        waitFor(CrystalBallDemos.Settle) {
            !ball.clearing && ball.slots.all { it.phase == SlotPhase.Empty }
        }
        hide()
    }

    private fun risen() =
        ball.reading == null &&
            ball.expanded &&
            ball.slots.none { it.phase == SlotPhase.Pending || it.phase == SlotPhase.Entering }

    private suspend fun waitFor(step: String, ready: () -> Boolean) {
        var waited = 0L
        while (!stopped && !ready() && waited < WaitMs) {
            delay(40)
            waited += 40
        }
        if (waited >= WaitMs && !stopped && !ready())
            RecordingLog.waited(CrystalBallDemos.Id, step, WaitMs / 1000)
    }

    private suspend fun show() {
        animate(CrystalBallDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(CrystalBallDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        ball.sweepCancel(scripted = true)
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = CrystalBallState.ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { t -> p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f) }
            frame(p)
        }
    }

    private companion object {
        const val WaitMs = 12_000L
    }
}
