package dev.dimvlachos.lab.snowfootprintsdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFootprintsState
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowMapMargin
import kotlin.math.min
import kotlinx.coroutines.delay

private const val MaxFrameMs = 150f

@Stable
internal class SnowFootprintsHand(
    private val snow: SnowFootprintsState,
    private val toggleAt: () -> Offset? = { null },
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var millis = 0L

    // Set when a real finger takes over: the sweep still running does nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        when (control) {
            SnowFootprintsDemos.Sweep -> {
                sweep()
                delay(SnowFootprintsDemos.SeeSweptMs)
            }
            SnowFootprintsDemos.Brush -> tapBrush()
            SnowFootprintsDemos.Stop -> stopSharing()
            SnowFootprintsDemos.Share -> shareAgain()
        }
    }

    suspend fun sweep() {
        val town = snow.town ?: return
        if (!snow.sharing) return
        stopped = false
        at = Offset(town.areaWidth * .9f, town.height * .8f)
        animate(SnowFootprintsDemos.ShowMs) { shown = it }
        move(snow.brush + Offset(0f, 4f), SnowFootprintsDemos.ToBrushMs)
        if (stopped) return
        down = true
        snow.down(at.x, at.y, millis)
        delay(SnowFootprintsDemos.PressMs)
        if (stopped) return
        // Up to the newer stretch and back along part of it, so the oldest stays snowed in.
        val from = snow.walked * .84f
        val to = snow.walked * .47f
        move(onScreen(from), SnowFootprintsDemos.ToTrailMs)
        animate(SnowFootprintsDemos.BackMs) { moveTo(onScreen(lerp(from, to, ease(it)))) }
        delay(SnowFootprintsDemos.HoldMs)
        if (stopped) return
        down = false
        snow.cancel(millis)
        animate(SnowFootprintsDemos.ShowMs) { shown = 1f - it }
    }

    private suspend fun tapBrush() {
        val town = snow.town ?: return
        if (!snow.sharing) return
        stopped = false
        at = Offset(town.areaWidth * .9f, town.height * .7f)
        animate(SnowFootprintsDemos.ShowMs) { shown = it }
        move(snow.brush + Offset(0f, 4f), SnowFootprintsDemos.ToBrushMs)
        if (stopped) return
        down = true
        snow.down(at.x, at.y, millis)
        delay(SnowFootprintsDemos.PressMs)
        if (stopped) return
        down = false
        snow.up(at.x, at.y, millis)
        move(at + Offset(-town.areaWidth * .3f, 30f), SnowFootprintsDemos.AsideMs)
        delay(SnowFootprintsDemos.SeeBrushedMs)
    }

    private suspend fun stopSharing() {
        if (stopped || !snow.sharing) return
        tapToggle { snow.stop() }
        delay(SnowFootprintsDemos.SeeBuriedMs)
    }

    private suspend fun shareAgain() {
        if (stopped || snow.sharing) return
        tapToggle { snow.shareAgain() }
        animate(SnowFootprintsDemos.ShowMs) { shown = 1f - it }
        delay(SnowFootprintsDemos.SeeSharedMs)
    }

    private suspend fun tapToggle(act: () -> Unit) {
        val toggle = toggleAt() ?: return
        move(toggle, SnowFootprintsDemos.ToBrushMs)
        if (stopped) return
        down = true
        delay(SnowFootprintsDemos.PressMs)
        if (stopped) return
        down = false
        act()
        move(toggle + Offset(-60f, 50f), SnowFootprintsDemos.AsideMs)
    }

    fun stop() {
        stopped = true
        if (down) snow.cancel(millis)
        down = false
        shown = 0f
    }

    private fun onScreen(s: Float): Offset {
        val trail = snow.town?.trail ?: return at
        val spot = trail.at(s)
        return Offset(spot.x - SnowMapMargin, spot.y - SnowMapMargin) + snow.pan
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) { moveTo(lerp(from, to, ease(it))) }
    }

    private fun moveTo(to: Offset) {
        at = to
        if (down) snow.move(to.x, to.y, millis)
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        var last = withFrameNanos { it }
        var passed = 0f
        var p = 0f
        while (p < 1f && !stopped) {
            val now = withFrameNanos { it }
            if (stopped) return
            millis = now / 1_000_000
            // Capped as the map's own loop is, so time spent away doesn't carry the finger along.
            passed += min((now - last) / 1e6f, MaxFrameMs)
            last = now
            p = (passed / ms).coerceIn(0f, 1f)
            frame(p)
        }
    }

    private fun ease(t: Float) =
        if (t < .5f) 2f * t * t else 1f - (2f - 2f * t) * (2f - 2f * t) / 2f
}
