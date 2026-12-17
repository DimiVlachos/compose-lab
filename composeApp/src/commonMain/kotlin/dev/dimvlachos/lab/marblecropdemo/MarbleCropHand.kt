package dev.dimvlachos.lab.marblecropdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.marblecrop.Aspect
import dev.dimvlachos.lab.core.presentation.components.marblecrop.Chisel
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropPlaces
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropState
import kotlinx.coroutines.delay

@Stable
internal class MarbleCropHand(
    private val crop: MarbleCropState,
    private val places: MarbleCropPlaces,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    // Set when a real finger or the script's end takes over: the steps still running do nothing
    // more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            MarbleCropDemos.Drive -> drive()
            MarbleCropDemos.Corner -> corner()
            MarbleCropDemos.Done -> tapThen(places.done) { crop.done() }
            MarbleCropDemos.Square ->
                places.aspects[Aspect.Square]?.let { tapThen(it) { crop.aspect(Aspect.Square) } }
            MarbleCropDemos.Undo -> tapThen(places.undo) { crop.undo() }
            MarbleCropDemos.Reset -> reset()
        }
    }

    private suspend fun drive() {
        waitStill()
        if (shown < 1f) {
            at = Offset(places.width * .7f, places.height * .94f)
            animate(MarbleCropDemos.ShowMs) { shown = it }
        }
        if (stopped) return
        carve(
            Chisel.B,
            0f,
            -crop.photo.h * .22f,
            MarbleCropDemos.ToChiselMs,
            MarbleCropDemos.DriveMs,
        )
        if (stopped) return
        delay(MarbleCropDemos.HoldMs)
        release()
        delay(MarbleCropDemos.RestMs)
    }

    private suspend fun corner() {
        waitStill()
        carve(
            Chisel.TL,
            crop.photo.w * .1f,
            crop.photo.h * .06f,
            MarbleCropDemos.ToCornerMs,
            MarbleCropDemos.CornerMs,
        )
        if (stopped) return
        delay(MarbleCropDemos.CornerHoldMs)
        release()
        delay(MarbleCropDemos.SeeMs)
    }

    private suspend fun carve(chisel: Chisel, dx: Float, dy: Float, toMs: Long, carveMs: Long) {
        val h = crop.handle(chisel)
        move(Offset(h.x, h.y), toMs)
        if (stopped) return
        down = true
        crop.pressStart(h.x, h.y, scripted = true)
        move(Offset(h.x + dx, h.y + dy), carveMs)
    }

    private suspend fun tapThen(to: Offset, act: () -> Unit) {
        waitStill()
        move(to, MarbleCropDemos.ToButtonMs)
        if (stopped) return
        down = true
        delay(MarbleCropDemos.PressMs)
        down = false
        if (stopped) return
        act()
        if (crop.anim == null) {
            delay(MarbleCropDemos.SeePolishMs)
        } else {
            waitStill()
            delay(MarbleCropDemos.SeeMs)
        }
    }

    private suspend fun reset() {
        waitStill()
        move(places.reset, MarbleCropDemos.ToResetMs)
        if (stopped) return
        down = true
        delay(MarbleCropDemos.PressMs)
        down = false
        if (stopped) return
        crop.reset()
        move(Offset(places.width * .78f, places.height * .9f), MarbleCropDemos.AsideMs)
        hide()
        waitStill()
    }

    // Lets go of a chisel the script holds; one a real finger has taken is left to it.
    private fun release() {
        down = false
        if (crop.heldByScript) crop.pressEnd()
    }

    // Capped at twice the longest walk, so a stone that never settles can't stall the script.
    private suspend fun waitStill() {
        var waited = 0L
        while ((crop.anim != null || !crop.crop.same(crop.visible)) && waited < StillCapMs) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun hide() {
        val from = shown
        animate(MarbleCropDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        release()
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = MarbleCropState.ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (down && crop.heldByScript) crop.pressMove(at.x, at.y)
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
        val StillCapMs =
            2 *
                maxOf(
                    MarbleCropDemos.SquareWalkMs,
                    MarbleCropDemos.UndoWalkMs,
                    MarbleCropDemos.ResetWalkMs,
                )
    }
}
