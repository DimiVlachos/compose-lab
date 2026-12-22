package dev.dimvlachos.lab.movingstripesdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.dimvlachos.lab.core.presentation.components.movingstripes.MovingStripesState
import dev.dimvlachos.lab.core.presentation.components.movingstripes.StripeTapeDp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Stable
internal class MovingStripesHand(private val sheet: MovingStripesState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableStateOf(false)
        private set

    var down by mutableStateOf(false)
        private set

    var stageHeight = 0f
    var picture = Rect.Zero
    var slideOffButton = Offset.Zero

    private var pressing = false
    private var time = 0L

    // A takeover doesn't cancel the step that is running, so each one checks this and stops.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        waitFor(ReadyMs) { sheet.weave != null && sheet.settled }
        if (stopped || sheet.weave == null) return
        when (control) {
            MovingStripesDemos.Pull -> pull()
            MovingStripesDemos.Flick -> flick()
            MovingStripesDemos.Off -> slideOff()
        }
    }

    private suspend fun pull() {
        val width = picture.width
        val y = picture.top + picture.height * .52f
        appear(Offset(picture.left + width * .84f, stageHeight * .8f))
        val grab = sheet.x + StripeTapeDp / 2
        // A whole moment from where the tape was taken, so letting go doesn't nudge the sheet.
        fun clean(x: Float) =
            picture.left + grab - ((grab - x) / sheet.momentDp).roundToInt() * sheet.momentDp
        move(Offset(picture.left + grab, y), MovingStripesDemos.ToTapeMs)
        press()
        delay(MovingStripesDemos.GripBeforePullMs)
        move(Offset(clean(width * .13f), y + 6), MovingStripesDemos.AcrossMs)
        delay(MovingStripesDemos.AcrossRestMs)
        move(Offset(clean(width * .42f), y), MovingStripesDemos.BackMs)
        delay(MovingStripesDemos.BackRestMs)
        release()
    }

    private suspend fun flick() {
        val width = picture.width
        val y = picture.top + picture.height * .52f
        if (stopped) return
        shown = true
        move(Offset(picture.left + width * .84f, y + 8), MovingStripesDemos.AsideMs)
        press()
        delay(MovingStripesDemos.GripBeforeFlickMs)
        move(Offset(picture.left + width * .3f, y - 4), MovingStripesDemos.FlickMs) { it * it }
        release()
        if (stopped) return
        shown = false
        waitFor(GlideMs) { sheet.settled }
        delay(MovingStripesDemos.SeenMs)
    }

    private suspend fun slideOff() {
        val width = picture.width
        appear(Offset(picture.left + width * .8f, stageHeight * .75f))
        move(slideOffButton, MovingStripesDemos.ToButtonMs)
        if (stopped) return
        down = true
        delay(MovingStripesDemos.PressMs)
        if (stopped) return
        down = false
        sheet.slideOff()
        delay(MovingStripesDemos.LeaveMs)
        if (stopped) return
        shown = false
        waitFor(SlideHomeMs) { sheet.settled }
    }

    fun stop() {
        stopped = true
        if (pressing) sheet.pointerUp(time, cancel = true)
        pressing = false
        down = false
        shown = false
    }

    private fun appear(where: Offset) {
        if (stopped) return
        at = where
        shown = true
    }

    private suspend fun press() {
        tick()
        if (stopped) return
        down = true
        pressing = true
        sheet.pointerDown(at.x - picture.left, time)
    }

    private suspend fun release() {
        tick()
        if (!pressing) return
        sheet.pointerUp(time)
        pressing = false
        down = false
    }

    private suspend fun move(to: Offset, ms: Long, curve: (Float) -> Float = ::easeInOut) {
        if (stopped) return
        val from = at
        val start = tick()
        var p = 0f
        while (p < 1f) {
            p = ((tick() - start).toFloat() / ms).coerceIn(0f, 1f)
            if (stopped) return
            at = from + (to - from) * curve(p)
            if (pressing) sheet.pointerMove(at.x - picture.left, time)
        }
    }

    private suspend fun tick(): Long = withFrameNanos { it / 1_000_000 }.also { time = it }

    private suspend fun waitFor(limitMs: Long, ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < limitMs && !stopped) {
            delay(PollMs)
            waited += PollMs
        }
    }

    private fun easeInOut(t: Float): Float =
        if (t < .5f) 2 * t * t else 1 - (-2 * t + 2) * (-2 * t + 2) / 2

    private companion object {
        const val PollMs = 40L
        const val ReadyMs = 9_000L
        const val GlideMs = 9_000L
        const val SlideHomeMs = 12_000L
    }
}
