package dev.dimvlachos.lab.bedsheetdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetState
import dev.dimvlachos.lab.core.presentation.components.bedsheet.SheetEnd
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
internal class BedsheetHand(private val sheet: BedsheetState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    private var stopped = false

    private var clock = 0L

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            BedsheetDemos.Throw -> throwUp()
            BedsheetDemos.PullDown -> pullDown()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) sheet.cancel(clock)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun throwUp() {
        if (!waitFor { sheet.isPlaced }) return
        if (sheet.end == SheetEnd.Open) sheet.step(SheetEnd.Shut)
        val place = sheet.place
        val x = place.width * .56f
        at = Offset(x + 14f, place.shut + 52f)
        appearAndMove(Offset(x, place.shut + 32f), BedsheetDemos.ToHemMs)
        press()
        delay(BedsheetDemos.PressMs)
        move(
            Offset(x + 6f, place.shut - 190f),
            BedsheetDemos.ThrowMs,
            ease = { it * it * (1.6f - .6f * it) },
        )
        release()
        move(Offset(x + 20f, place.shut - 230f), BedsheetDemos.FollowMs)
        vanish()
        if (!waitFor { !sheet.moving }) return
        delay(BedsheetDemos.ShownMs)
    }

    private suspend fun pullDown() {
        if (!waitFor { sheet.isPlaced && !sheet.moving }) return
        if (sheet.end != SheetEnd.Open) return
        val place = sheet.place
        val x = place.width * .56f
        at = Offset(x, place.open + 60f)
        appearAndMove(Offset(x, place.open + 34f), BedsheetDemos.ToOpenHemMs)
        press()
        delay(BedsheetDemos.HoldMs)
        move(Offset(x, place.open + 34f + (place.shut - place.open) * .62f), BedsheetDemos.PullMs)
        release()
        vanish()
        waitFor { !sheet.moving }
    }

    private suspend fun press() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped) return
        shown = 1f
        down = true
        pressing = true
        sheet.down(at.x, at.y, clock)
    }

    private fun release() {
        if (stopped || !pressing) return
        down = false
        pressing = false
        sheet.up(clock)
    }

    // Gives up after 12 s, longer than any throw takes to lie still.
    private suspend fun waitFor(ready: () -> Boolean): Boolean {
        var waited = 0L
        while (!stopped && waited < 12_000L && !ready()) {
            delay(40)
            waited += 40
        }
        return !stopped && ready()
    }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        launch { animate(BedsheetDemos.FadeMs) { shown = it } }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(BedsheetDemos.FadeMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long, ease: (Float) -> Float = ::easeInOut) {
        val from = at
        animate(ms) {
            val p = ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) sheet.move(at.x, at.y, clock)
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
}

private fun easeInOut(t: Float): Float {
    val back = 2f - 2f * t
    return if (t < .5f) 4f * t * t * t else 1f - back * back * back / 2f
}
