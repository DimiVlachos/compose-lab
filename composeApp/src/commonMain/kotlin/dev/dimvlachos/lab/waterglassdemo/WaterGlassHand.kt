package dev.dimvlachos.lab.waterglassdemo

import androidx.compose.animation.core.EaseInOut
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.components.waterglass.GlassPlan
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlinx.coroutines.delay

// Not a pointer's id, which starts at 0.
private const val HandId = -1L

@Stable
internal class WaterGlassHand(private val glass: WaterGlassState) {
    var plan by mutableStateOf<GlassPlan?>(null)

    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            WaterGlassDemos.Slide -> slide()
            WaterGlassDemos.Back -> back()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) glass.cancel()
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun slide() {
        standing() ?: return
        val from = glass.side.toFloat()
        val ahead = if (from == 0f) 1 else -1
        at = spot(from, 50f * ahead, 90f)
        move(WaterGlassDemos.ToGlassMs, showing = 1f) { spot(from, 4f * ahead, 0f) }
        press()
        delay(WaterGlassDemos.PressMs)
        // Past the other place by the slop the drag gave away.
        move(WaterGlassDemos.SlideMs, curve = { .5f - cos(it * PI.toFloat()) / 2 }) {
            spot(1 - from, 9f * ahead, -4f)
        }
        delay(WaterGlassDemos.SetDownMs)
        release()
        val away = at + Offset(-14f, 70f)
        move(WaterGlassDemos.AwayMs, showing = 0f) { away }
        delay(WaterGlassDemos.RestMs)
    }

    private suspend fun back() {
        standing() ?: return
        val side = glass.side.toFloat()
        move(WaterGlassDemos.ToTapMs, showing = 1f) { spot(side, -2f, 0f) }
        press()
        delay(WaterGlassDemos.TapMs)
        release()
        delay(WaterGlassDemos.LiftMs)
        val away = at + Offset(-8f, 70f)
        move(WaterGlassDemos.AwayMs, showing = 0f) { away }
        standing()
    }

    // Read from the plan of the moment, which a change of size replaces in the middle of a move.
    private fun spot(side: Float, aside: Float, down: Float): Offset {
        val plan = checkNotNull(plan)
        return Offset(plan.glassAt(side) + aside, plan.foot - plan.height * .2f + down)
    }

    private suspend fun standing(): GlassPlan? {
        while (!stopped && (plan == null || glass.moving || glass.held)) withFrameNanos {}
        return plan.takeUnless { stopped }
    }

    private suspend fun millis(): Long = withFrameNanos { it / 1_000_000 }

    private suspend fun press() {
        val now = millis()
        if (stopped) return
        pressing = glass.down(HandId, at.x, now)
        down = true
    }

    private suspend fun release() {
        val now = millis()
        if (pressing) glass.up(HandId, now)
        pressing = false
        down = false
    }

    private suspend fun move(
        millis: Int,
        showing: Float = shown,
        curve: (Float) -> Float = EaseInOut::transform,
        to: () -> Offset,
    ) {
        if (stopped) return
        val from = at
        val seen = shown
        val start = millis()
        var now = start
        while (now - start < millis) {
            now = millis()
            if (stopped) return
            val part = min(1f, (now - start).toFloat() / millis)
            at = lerp(from, to(), curve(part))
            shown = lerp(seen, showing, min(1f, part * 3))
            if (pressing) glass.move(HandId, at.x, now)
        }
    }
}
