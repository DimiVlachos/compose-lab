package dev.dimvlachos.lab.pianorolldemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollMode
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollState
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollStage
import dev.dimvlachos.lab.core.presentation.components.pianoroll.soft
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

@Stable
internal class PianoRollHand(private val roll: PianoRollState, private val tour: DemoState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    // Its own tap put the roll to rest, which is part of the tour.
    var pausing = false
        private set

    private var pressing = false
    private var frameMillis = 0L

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    suspend fun play(control: String) {
        stopped = false
        val stage = roll.layout?.stage ?: return
        when (control) {
            PianoRollDemos.Listen -> listen(stage)
            PianoRollDemos.Rewind -> rewind(stage)
            PianoRollDemos.Pause -> pause(stage)
            PianoRollDemos.Done -> done(stage)
        }
    }

    private suspend fun listen(stage: RollStage) {
        if (over || roll.mode != PianoRollMode.Article || roll.warming) return
        at = Offset(stage.width * .8f, stage.height * .75f)
        show()
        move(Offset(stage.listenX, stage.controlsY), PianoRollDemos.ToButtonMs)
        press()
        if (over) return
        roll.listen()
        move(Offset(stage.width * .84f, stage.height - 60), PianoRollDemos.AsideMs)
        hide()
    }

    private suspend fun rewind(stage: RollStage) {
        if (!awaitWords() || over) return
        val x = (if (stage.wide) stage.cardLeft else stage.width) * .66f
        val y = max(stage.paperTop + 12, min(stage.paperBottom - 210, stage.bar + 34))
        show()
        move(Offset(x, y), PianoRollDemos.AsideMs)
        if (over) return
        val pressed = withFrameNanos { it } / 1_000_000
        if (over) return
        down = true
        pressing = true
        roll.pointerDown(x, y, pressed)
        delay(PianoRollDemos.GripMs)
        move(Offset(x, min(y + 190, stage.paperBottom - 20)), PianoRollDemos.PullMs)
        delay(PianoRollDemos.TurnMs)
        move(Offset(x, y + 20), PianoRollDemos.PushMs)
        if (over) return
        down = false
        pressing = false
        roll.pointerUp(frameMillis)
        move(Offset(stage.width * .84f, stage.height - 130), PianoRollDemos.AsideMs)
        hide()
        delay(PianoRollDemos.SeePunchMs)
    }

    private suspend fun pause(stage: RollStage) {
        if (over || roll.mode != PianoRollMode.Roll || !roll.playing) return
        val x = (if (stage.wide) stage.cardLeft else stage.width) * .66f
        at = Offset(stage.width * .84f, stage.height - 130)
        show()
        move(Offset(x, (stage.bar + stage.paperBottom) / 2), PianoRollDemos.AsideMs)
        tapPaper()
        delay(PianoRollDemos.SeePausedMs)
        tapPaper()
        hide()
        delay(PianoRollDemos.SeePlayingMs)
    }

    private suspend fun tapPaper() {
        if (over) return
        val pressed = withFrameNanos { it } / 1_000_000
        if (over) return
        down = true
        pressing = true
        roll.pointerDown(at.x, at.y, pressed)
        delay(PianoRollDemos.PressMs)
        if (over) return
        down = false
        pressing = false
        pausing = true
        roll.pointerUp(pressed + PianoRollDemos.PressMs)
        pausing = false
    }

    private suspend fun awaitWords(): Boolean {
        var waited = 0L
        while (!over) {
            val open = roll.mode == PianoRollMode.Roll
            if (open && roll.m == 1f && roll.pos >= WordsPunched) return true
            if ((!open && !roll.warming) || waited >= PianoRollDemos.RewindWaitMs) {
                tour.endReplay()
                return false
            }
            delay(PollMs)
            waited += PollMs
        }
        return false
    }

    private suspend fun done(stage: RollStage) {
        if (over || roll.mode != PianoRollMode.Roll) return
        show()
        move(Offset(stage.doneX, stage.controlsY), PianoRollDemos.ToButtonMs)
        press()
        if (over) return
        roll.done()
        move(Offset(stage.width * .8f, stage.height * .72f), PianoRollDemos.AsideMs)
        hide()
    }

    private suspend fun press() {
        if (over) return
        down = true
        delay(PianoRollDemos.PressMs)
        down = false
    }

    private suspend fun show() {
        animate(PianoRollDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(PianoRollDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) roll.pointerUp(frameMillis, cancelled = true)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = soft(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) roll.pointerMove(at.y, frameMillis)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !over) {
            withFrameNanos { now ->
                frameMillis = now / 1_000_000
                p = ((now - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!over) frame(p)
        }
    }

    private companion object {
        const val WordsPunched = 6.4f
        const val PollMs = 40L
    }
}
