package dev.dimvlachos.lab.pinholeroomdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeLayout
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomState
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeSizes
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeTimeline
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.pinholeEase
import kotlinx.coroutines.delay

// Positions are in the room's own dp.
@Stable
internal class PinholeRoomHand(private val room: PinholeRoomState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        waitFor { room.layout != null }
        val layout = room.layout ?: return
        if (stopped) return
        when (control) {
            PinholeRoomDemos.SlideOpen -> slideOpen(layout)
            PinholeRoomDemos.CoverUp -> coverUp(layout)
            PinholeRoomDemos.TurnOff -> turnOff(layout)
        }
    }

    fun stop() {
        stopped = true
        if (down) room.tourStopped()
        down = false
        shown = 0f
    }

    private suspend fun slideOpen(layout: PinholeLayout) {
        at = Offset(layout.width * .8f, layout.height - 50)
        show()
        move(layout.hole, PinholeRoomDemos.ToHoleMs)
        if (stopped) return
        down = room.dragStart(at.x, now())
        if (!down) return hide()
        delay(PinholeRoomDemos.DownMs)
        if (stopped) return
        val aside = layout.hole + Offset(PinholeSizes.Slide + 2, 1f)
        move(aside, PinholeRoomDemos.SlideMs) { time -> room.dragTo(at.x, time) }
        delay(PinholeRoomDemos.HeldMs)
        if (stopped) return
        down = false
        room.dragEnd(now())
        move(away(layout), PinholeRoomDemos.AwayMs)
        hide()
        waitFor { room.tau >= PinholeTimeline.End }
    }

    private suspend fun coverUp(layout: PinholeLayout) {
        waitFor { room.tau >= PinholeTimeline.End }
        delay(PinholeRoomDemos.SeeOpenMs)
        if (stopped) return
        show()
        move(layout.hole, PinholeRoomDemos.ToHoleMs)
        if (stopped) return
        down = room.thumbDown(now())
        if (!down) return hide()
        waitFor { room.tau <= 0f }
        delay(PinholeRoomDemos.CoveredMs)
        if (stopped) return
        down = false
        room.thumbUp(now())
        move(layout.hole + Offset(60f, 60f), PinholeRoomDemos.AsideMs)
    }

    private suspend fun turnOff(layout: PinholeLayout) {
        waitFor { room.tau >= PinholeTimeline.End }
        delay(PinholeRoomDemos.SeeAgainMs)
        if (stopped) return
        show()
        move(layout.hole, PinholeRoomDemos.ToTapMs)
        if (stopped) return
        val pressed = now()
        down = room.thumbDown(pressed)
        if (!down) return hide()
        delay(PinholeRoomDemos.TapMs)
        if (stopped) return
        down = false
        // Timed from the press, not the clock: a stalled frame mustn't turn the tap into a hold.
        room.thumbUp(pressed + PinholeRoomDemos.TapMs)
        move(away(layout), PinholeRoomDemos.AwayMs)
        hide()
        waitFor { room.tau <= 0f }
    }

    private fun away(layout: PinholeLayout) = Offset(layout.width * .86f, layout.height - 60)

    private suspend fun now(): Long = withFrameNanos { it / 1_000_000 }

    // Polls [ready] for up to 12 s, longer than any of the room's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun show() {
        if (shown >= 1f) return
        val from = shown
        animate(PinholeRoomDemos.ShowMs) { p, _ -> shown = from + (1 - from) * p }
    }

    private suspend fun hide() {
        val from = shown
        animate(PinholeRoomDemos.ShowMs) { p, _ -> shown = from * (1 - p) }
    }

    private suspend fun move(to: Offset, ms: Long, moved: (Long) -> Unit = {}) {
        val from = at
        animate(ms) { p, time ->
            at = lerp(from, to, pinholeEase(p))
            moved(time)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float, Long) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        var time = start
        while (p < 1f && !stopped) {
            withFrameNanos { time = it }
            p = ((time - start) / 1e6f / ms).coerceIn(0f, 1f)
            if (!stopped) frame(p, time / 1_000_000)
        }
    }
}
