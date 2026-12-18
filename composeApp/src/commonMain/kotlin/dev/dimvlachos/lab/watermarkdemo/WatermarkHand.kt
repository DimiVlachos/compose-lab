package dev.dimvlachos.lab.watermarkdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.watermark.SheetPose
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkGeometry
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkState
import kotlinx.coroutines.delay

@Stable
internal class WatermarkHand(private val message: WatermarkState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false
    private var lowering = false

    suspend fun play(control: String) {
        when (control) {
            WatermarkDemos.Lift -> lift()
            WatermarkDemos.Lower -> lower()
        }
    }

    private suspend fun lift() {
        if (!waitFor { message.t == 0f && !message.tweening }) return
        val g = message.geometry
        val sx = g.slotX + g.bubbleW * .55f
        val sy = g.slotY + g.bubbleH * .55f
        at = Offset(g.width * .5f, g.height * .93f)
        animate(200) { shown = it }
        move(Offset(sx, sy), WatermarkDemos.ToBubbleMs - 200)
        down = true
        pressing = true
        message.pressStart(sx, sy, scripted = true)
        delay(WatermarkDemos.HoldMs)
        move(Offset(sx - 10, sy - WatermarkDemos.LiftDp), WatermarkDemos.LiftUpMs)
        delay(WatermarkDemos.LetGoMs)
        down = false
        release()
        move(aside(), WatermarkDemos.AsideMs)
        hide()
    }

    private suspend fun lower() {
        if (!waitFor { message.t >= 1f }) return
        delay(WatermarkDemos.InLightMs)
        if (message.t < 1f) return
        val p = SheetPose()
        message.geometry.pose(message.t, message.rot, message.bob, p)
        val grip = Offset(p.cx + 20, p.cy + 40)
        at = aside()
        animate(200) { shown = it }
        move(grip, WatermarkDemos.ToSheetMs - 200)
        down = true
        lowering = true
        message.lowerStart(grip.x, grip.y, scripted = true)
        delay(WatermarkDemos.GripMs)
        move(Offset(grip.x + 6, grip.y + WatermarkDemos.LowerDp), WatermarkDemos.DragDownMs)
        down = false
        release()
        move(aside(), WatermarkDemos.AwayMs)
        hide()
        waitFor { message.t == 0f }
        delay(WatermarkDemos.RestMs)
    }

    suspend fun handBack() {
        stop()
        if (message.lowerFirst()) waitFor { message.t == 0f }
        message.reset()
    }

    fun stop() {
        down = false
        if (pressing && message.pressScriptedNow) message.pressCancel()
        if (lowering && message.lowerScriptedNow) message.lowerCancel()
        pressing = false
        lowering = false
        shown = 0f
    }

    private fun aside() = Offset(message.geometry.width * .84f, message.geometry.height * .9f)

    private fun release() {
        if (pressing) message.pressEnd(scripted = true)
        if (lowering) message.lowerEnd(scripted = true)
        pressing = false
        lowering = false
    }

    private suspend fun hide() {
        val from = shown
        animate(200) { shown = from * (1 - it) }
    }

    // As the prototype waits: every 0.1 s, for at most 4 s.
    private suspend fun waitFor(done: () -> Boolean): Boolean {
        var waited = 0
        while (!done() && waited < 40) {
            delay(100)
            waited++
        }
        return done()
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val e = WatermarkGeometry.ease(it)
            at = Offset(from.x + (to.x - from.x) * e, from.y + (to.y - from.y) * e)
            if (pressing) message.pressMove(at.x, at.y, scripted = true)
            if (lowering) message.lowerMove(at.y, scripted = true)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f) {
            withFrameNanos { t -> p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f) }
            frame(p)
        }
    }
}
