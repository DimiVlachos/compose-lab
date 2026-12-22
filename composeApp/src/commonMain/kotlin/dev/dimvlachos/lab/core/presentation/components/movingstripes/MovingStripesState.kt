package dev.dimvlachos.lab.core.presentation.components.movingstripes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

internal enum class SheetMode {
    Rest,
    Drag,
    Spring,
    Auto,
    Coast,
}

internal enum class MovingStripesEvent {
    Paw,
    Playing,
    SlidingOff,
    Paused,
    Off,
    PreviewStill,
}

@Stable
internal class MovingStripesState {
    var reducedMotion = false

    var onEvent: ((MovingStripesEvent) -> Unit)? = null

    // Kept here so a run again starts with the bitmaps, not with an empty band.
    var weave by mutableStateOf<StripeWeave?>(null)
        private set

    var grid by mutableStateOf<StripeGrid?>(null)
        private set

    var x by mutableFloatStateOf(0f)
        private set

    var v = 0f
        private set

    var mode by mutableStateOf(SheetMode.Rest)
        private set

    var target = 0f
        private set

    // Not v, which is 0 under a finger: the slide sound follows a finger's pull too.
    var speed = 0f
        private set

    val settled: Boolean
        get() = mode == SheetMode.Rest

    val pressed: Boolean
        get() = drag != null

    val home: Float
        get() = grid?.let { it.home / it.density } ?: 0f

    val end: Float
        get() = grid?.let { it.end / it.density } ?: 0f

    val momentDp: Float
        get() = grid?.let { it.momentPx / it.density } ?: 1f

    val moments: Int
        get() = grid?.moments ?: StripeMoments

    val stops: Int
        get() = grid?.let { (it.home - it.end) / it.momentPx } ?: 0

    val travel: Float
        get() = if (grid == null) 0f else (home - x) / momentDp

    val moment: Int
        get() = travel.roundToInt().coerceIn(0, stops)

    val cover: Float
        get() {
            val g = grid ?: return 0f
            val width = g.widthPx / g.density
            val peek = StripePeekDp / width
            return (((width - x) / width).coerceIn(0f, 1f) - peek).div(1 - peek).coerceIn(0f, 1f)
        }

    private class Drag(
        val downX: Float,
        val downAt: Long,
        val wasMoving: Boolean,
        var anchorFinger: Float,
        var anchorSheet: Float,
    ) {
        var fingerX = downX
        var movedAt = downAt
        var far = 0f
        var v = 0f
    }

    private var drag: Drag? = null
    private var omega = KeyOmega
    private var direction = 0
    private var lastX = 0f

    // Positions over time, to tell a still finger from a slow one.
    private val times = FloatArray(Samples)
    private val fingers = FloatArray(Samples)
    private var sampled = 0
    private var clock = 0f
    private var stillV = 0f

    fun show(next: StripeWeave) {
        layout(next.grid)
        weave = next
    }

    fun layout(next: StripeGrid) {
        val old = grid
        if (old == next) return
        val progress = if (old == null) 0f else (home - x) / (home - end)
        grid = next
        if (drag != null) {
            drag = null
            mode = SheetMode.Coast
            v = 0f
            direction = 0
        }
        x = onMoment(home - progress * (home - end))
        if (mode == SheetMode.Spring) {
            mode = SheetMode.Rest
            v = 0f
        }
        lastX = x
    }

    fun reset() {
        drag = null
        jumpTo(home)
        speed = 0f
    }

    fun pointerDown(fingerX: Float, uptimeMillis: Long) {
        if (grid == null || drag != null) return
        drag = Drag(fingerX, uptimeMillis, mode != SheetMode.Rest, fingerX, x)
        mode = SheetMode.Drag
        v = 0f
        direction = 0
        sampled = 0
        clock = 0f
        stillV = 0f
        sample(fingerX)
    }

    fun pointerMove(fingerX: Float, uptimeMillis: Long) {
        val d = drag ?: return
        d.far = max(d.far, abs(fingerX - d.downX))
        var next = d.anchorSheet + fingerX - d.anchorFinger
        if (next > home) next = home + (next - home) * RubberBand
        if (next < end) next = end + (next - end) * RubberBand
        val dt = max(4L, uptimeMillis - d.movedAt) / 1000f
        d.v += ((fingerX - d.fingerX) / dt - d.v) * min(1f, dt / .03f)
        d.movedAt = uptimeMillis
        d.fingerX = fingerX
        x = next
    }

    fun pointerUp(uptimeMillis: Long, cancel: Boolean = false) {
        val d = drag ?: return
        drag = null
        if (!cancel && d.far < TapSlop && uptimeMillis - d.downAt < TapMillis) {
            x = x.coerceIn(end, home)
            if (d.wasMoving) {
                v = 0f
                rest()
            } else {
                toggle()
            }
            return
        }
        v =
            if (!cancel && uptimeMillis - d.movedAt < StaleMillis) {
                d.v.coerceIn(-MaxFlick, MaxFlick)
            } else {
                0f
            }
        when {
            x > home || x < end -> ease(x, KeyOmega)
            reducedMotion || abs(v) < RestSpeed -> rest()
            else -> mode = SheetMode.Coast
        }
    }

    fun toggle() {
        if (x - end > momentDp * 3) go(1) else go(-1)
    }

    fun slideOff() {
        if (x < home - .5f) go(-1)
    }

    fun toStart() = go(-1)

    fun toEnd() = go(1)

    fun stepMoment(by: Int) {
        // From where a spring is headed, so quick key presses add up.
        val base = if (mode == SheetMode.Spring) target else x
        toMoment(((home - base) / momentDp).roundToInt() + by)
    }

    fun seek(k: Int) = toMoment(k)

    private fun toMoment(k: Int) {
        if (grid == null || drag != null) return
        springTo(home - k * momentDp, KeyOmega)
        if (reducedMotion) jumpTo(target)
    }

    private fun go(dir: Int) {
        if (grid == null || drag != null) return
        if (reducedMotion) {
            jumpTo(if (dir > 0) home - (home / momentDp).roundToInt() * momentDp else home)
            emit(if (dir > 0) MovingStripesEvent.PreviewStill else MovingStripesEvent.Off)
            return
        }
        mode = SheetMode.Auto
        direction = -dir
        emit(if (dir > 0) MovingStripesEvent.Playing else MovingStripesEvent.SlidingOff)
    }

    private fun springTo(to: Float, w: Float) {
        target = to.coerceIn(end, home)
        omega = w
        mode = SheetMode.Spring
    }

    private fun jumpTo(to: Float) {
        x = to
        lastX = to
        v = 0f
        direction = 0
        mode = SheetMode.Rest
    }

    private fun ease(to: Float, w: Float) {
        springTo(to, w)
        if (reducedMotion) {
            jumpTo(target)
            announceRest()
        }
    }

    private fun rest() {
        if (reducedMotion) v = 0f
        // Aimed ahead by the speed still left, so the spring carries on rather than turns back.
        val nearest = onMoment(x + v / RestOmega)
        ease(if (home - nearest < HomeSnap) home else nearest, RestOmega)
    }

    private fun onMoment(at: Float): Float =
        home - ((home - at.coerceIn(end, home)) / momentDp).roundToInt() * momentDp

    fun step(dt: Float) {
        if (grid == null || dt <= 0f) return
        val total = min(dt, MaxStep)
        val from = lastX
        var left = total
        do {
            val h = min(left, Tick)
            tick(h)
            left -= h
        } while (left > 1e-6f)
        speed = abs(x - from) / total
    }

    private fun tick(h: Float) {
        when (mode) {
            SheetMode.Rest -> {}
            SheetMode.Drag -> hold(h)
            SheetMode.Spring -> spring(h)
            SheetMode.Auto,
            SheetMode.Coast -> glide(h)
        }
        val halfStride = momentDp * moments / 2
        val before = floor((home - lastX) / halfStride)
        val after = floor((home - x) / halfStride)
        lastX = x
        if (before != after && cover > PawCover) emit(MovingStripesEvent.Paw)
    }

    private fun spring(h: Float) {
        v += (-omega * omega * (x - target) - 2 * omega * v) * h
        x += v * h
        if (abs(x - target) < .05f && abs(v) < 1f) {
            x = target
            settle()
        }
    }

    private fun glide(h: Float) {
        val run = momentDp * moments * 2.1f
        if (mode == SheetMode.Auto) {
            v += (direction * run - v) * (1 - exp(-h * 5))
        } else if (abs(v) > run) {
            v += (sign(v) * run * .98f - v) * (1 - exp(-h * 5))
        } else {
            v -= sign(v) * min(abs(v), (abs(v) * .38f + 16f) * h)
        }
        val stop = if (v < 0f) end else home
        val brake = sqrt(2 * 260f * abs(stop - x))
        if (abs(v) > brake) v = sign(v) * brake
        x += v * h
        if (x <= end + .3f && v <= 0f && direction <= 0) {
            x = end
            settle()
        } else if (x >= home - .3f && v >= 0f && (mode == SheetMode.Coast || direction > 0)) {
            x = home
            settle()
        } else if (mode == SheetMode.Coast && abs(v) < RestSpeed) {
            rest()
        }
    }

    // Held between two moments the picture ghosts, so a still finger lets the sheet settle on one.
    private fun hold(h: Float) {
        val d = drag ?: return
        clock += h
        sample(d.fingerX)
        if (x !in end..home || !still(d.fingerX)) {
            stillV = 0f
            return
        }
        val nearest = onMoment(x)
        if (reducedMotion) {
            x = nearest
            lastX = nearest
        } else {
            stillV += (-RestOmega * RestOmega * (x - nearest) - 2 * RestOmega * stillV) * h
            x += stillV * h
        }
        // The grab is taken afresh, so the next move carries on without a jump.
        d.anchorSheet = x
        d.anchorFinger = d.fingerX
    }

    private fun sample(fingerX: Float) {
        times[sampled % Samples] = clock
        fingers[sampled % Samples] = fingerX
        sampled++
    }

    private fun still(fingerX: Float): Boolean {
        for (back in 1..min(sampled, Samples)) {
            val i = (sampled - back) % Samples
            if (clock - times[i] >= Dwell - 1e-4f) return abs(fingerX - fingers[i]) < StillDp
        }
        return false
    }

    private fun settle() {
        mode = SheetMode.Rest
        v = 0f
        direction = 0
        announceRest()
    }

    private fun announceRest() =
        emit(if (x >= home - .5f) MovingStripesEvent.Off else MovingStripesEvent.Paused)

    private fun emit(event: MovingStripesEvent) {
        onEvent?.invoke(event)
    }

    private companion object {
        const val Tick = 1f / 120f
        const val MaxStep = .15f
        const val RubberBand = .22f
        const val MaxFlick = 2600f
        const val StaleMillis = 90L
        const val TapSlop = 7f
        const val TapMillis = 400L
        const val RestSpeed = 40f
        const val RestOmega = 7f
        const val KeyOmega = 13f
        const val HomeSnap = 42f
        const val PawCover = .3f
        const val Dwell = .16f
        const val StillDp = 1.6f
        const val Samples = 64
    }
}
