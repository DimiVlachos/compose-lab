package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.tanh

private const val Slop = 5f
private const val RubberBand = .05f
private const val FollowRate = 45f
private const val Spring = 7.2f
private const val SpeedLimit = 2.1f
private const val SloshSpring = 15f
private const val SloshDamping = .1f
private const val SteepestTilt = .15f
private const val SoftFrom = .1f
private const val StaleMillis = 90L

internal enum class WaterGlassSound {
    Touch,
    Set,
}

internal sealed interface WaterGlassEvent {
    data class Sound(val sound: WaterGlassSound) : WaterGlassEvent

    data class Sent(val side: Int) : WaterGlassEvent
}

private class Drag(val id: Long, var from: Float, var q0: Float, var time: Long, val was: Int) {
    var at = q0
    var last = Float.NaN
    var speed = 0f
    var moved = false
}

// Positions are in dp. The glass's place [q] is 0 on the left of the route and 1 on the right,
// where the route is swapped.
internal class WaterGlassState(var emit: (WaterGlassEvent) -> Unit = {}) {
    var travel = 1f
    var reducedMotion = false

    var q by mutableFloatStateOf(0f)
        private set

    var side by mutableIntStateOf(0)
        private set

    var tilt by mutableFloatStateOf(0f)
        private set

    var ripple by mutableFloatStateOf(0f)
        private set

    var phase by mutableFloatStateOf(0f)
        private set

    var moving by mutableStateOf(false)
        private set

    var speed = 0f
        private set

    val held: Boolean
        get() = drag != null

    private var drag: Drag? = null
    private var smoothed = 0f
    private var slosh = 0f
    private var sloshSpeed = 0f

    fun down(id: Long, x: Float, time: Long): Boolean {
        if (drag != null) return false
        drag = Drag(id, x, q, time, side)
        emit(WaterGlassEvent.Sound(WaterGlassSound.Touch))
        return true
    }

    fun move(id: Long, x: Float, time: Long) {
        val d = drag?.takeIf { it.id == id } ?: return
        if (!d.moved) {
            if (abs(x - d.from) < Slop) return
            d.moved = true
            d.from += sign(x - d.from) * Slop
        }
        var at = d.q0 + (x - d.from) / travel
        if (at < 0f) at = -RubberBand * (1 - exp(at * 8))
        if (at > 1f) at = 1 + RubberBand * (1 - exp((1 - at) * 8))
        val seconds = max(8L, time - d.time) / 1000f
        d.speed = lerp(d.speed, (at - d.at) / seconds, min(1f, seconds / .04f))
        d.at = at
        if (seconds > .009f || at != d.last) d.time = time
        d.last = at
        moving = true
    }

    fun up(id: Long, time: Long) {
        val d = drag?.takeIf { it.id == id } ?: return
        drag = null
        if (!d.moved) return go(1 - d.was)
        val v = if (time - d.time < StaleMillis) d.speed else 0f
        val to = if (v > .9f) 1 else if (v < -.9f) 0 else if (d.at > .5f) 1 else 0
        speed = v.coerceIn(-5f, 5f)
        // Already standing there, it leaves the spring no way to make and so nothing to ring.
        val standing = q == to.toFloat() && speed == 0f
        go(to)
        if (standing) emit(WaterGlassEvent.Sound(WaterGlassSound.Set))
    }

    fun cancel() {
        val d = drag ?: return
        drag = null
        go(if (d.moved) if (d.at > .5f) 1 else 0 else d.was)
    }

    fun tap() {
        if (drag == null) go(1 - side)
    }

    fun send(to: Int) {
        if (drag == null) go(to)
    }

    private fun go(to: Int) {
        val turned = to != side
        side = to
        if (reducedMotion) {
            q = to.toFloat()
            speed = 0f
        }
        wake()
        if (turned) emit(WaterGlassEvent.Sent(to))
    }

    fun step(seconds: Float) {
        val before = q
        val d = drag
        if (d != null) {
            if (d.moved) {
                var next =
                    if (reducedMotion) d.at else q + (d.at - q) * (1 - exp(-FollowRate * seconds))
                if (abs(d.at - next) < .0002f) next = d.at
                q = next
                speed = (next - before) / seconds
            } else {
                speed *= exp(-30 * seconds)
                if (abs(speed) < .002f) speed = 0f
                q += speed * seconds
                d.q0 = q
                d.at = q
            }
        } else if (q != side.toFloat() || speed != 0f) {
            var v = speed + (Spring * Spring * (side - q) - 2 * Spring * speed) * seconds
            v += (v.coerceIn(-SpeedLimit, SpeedLimit) - v) * (1 - exp(-14 * seconds))
            var next = q + v * seconds
            if (abs(side - next) < .0006f && abs(v) < .01f) {
                next = side.toFloat()
                v = 0f
                emit(WaterGlassEvent.Sound(WaterGlassSound.Set))
            }
            q = next
            speed = v
        }
        stir(seconds)
        wake()
    }

    private fun stir(seconds: Float) {
        val last = smoothed
        smoothed += (speed - smoothed) * (1 - exp(-18 * seconds))
        if (reducedMotion) {
            still()
            return
        }
        val push = ((smoothed - last) / seconds).coerceIn(-26f, 26f)
        sloshSpeed +=
            (-SloshSpring * SloshSpring * slosh - 2 * SloshDamping * SloshSpring * sloshSpeed +
                push * 1.5f) * seconds
        slosh += sloshSpeed * seconds
        val target = min(.045f, abs(speed) * .03f)
        val rate = if (abs(speed) > .1f) 7f else 2.2f
        ripple += (target - ripple) * (1 - exp(-rate * seconds))
        phase += 17 * seconds
        if (abs(speed) < .002f && abs(slosh) < .0008f && abs(sloshSpeed) < .012f) {
            slosh = 0f
            sloshSpeed = 0f
            smoothed = speed
            if (ripple < .0006f) {
                ripple = 0f
                phase = 0f
            }
        }
        tilt = eased(slosh)
    }

    // Eases into the steepest tilt, where a hard limit would leave the water standing flat.
    private fun eased(angle: Float): Float {
        val over = abs(angle) - SoftFrom
        if (over <= 0f) return angle
        val room = SteepestTilt - SoftFrom
        return sign(angle) * (SoftFrom + room * tanh(over / room))
    }

    private fun still() {
        slosh = 0f
        sloshSpeed = 0f
        tilt = 0f
        ripple = 0f
        phase = 0f
    }

    fun rest() {
        cancel()
        q = side.toFloat()
        speed = 0f
        smoothed = 0f
        still()
        wake()
    }

    private fun wake() {
        val d = drag
        val travelling = if (d == null) q != side.toFloat() else d.moved && q != d.at
        moving = travelling || speed != 0f || slosh != 0f || sloshSpeed != 0f || ripple != 0f
    }
}
