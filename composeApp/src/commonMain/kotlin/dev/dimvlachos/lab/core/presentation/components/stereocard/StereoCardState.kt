package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tanh

internal enum class StereoScene {
    Dock,
    Barn,
    Lighthouse,
    Saguaros,
}

internal data class StereoPhoto(val id: String, val scene: StereoScene, val sizeTenths: Int)

internal sealed interface StereoCardEvent {
    data object Grabbed : StereoCardEvent

    data object Slid : StereoCardEvent

    data class Opened(val index: Int) : StereoCardEvent

    data class Locked(val index: Int) : StereoCardEvent

    data class Kept(val index: Int) : StereoCardEvent

    data class Apart(val index: Int) : StereoCardEvent
}

internal data class StereoGeometry(
    val column: Float,
    val cw: Float,
    val pw: Float,
    val ph: Float,
    val roomy: Boolean,
) {
    val s = pw + 8
    val u = s / 2 + 24
    val ch = ph + 56
    val top = if (roomy) 70f else 58f
    val act = actions(roomy)
    val tabs = if (roomy) 78f else 0f
    val gap = if (roomy) 6f else 2f

    companion object {
        const val Row = 60f
        private const val MaxColumn = 556f
        private const val Roomy = 640f

        private fun actions(roomy: Boolean) = if (roomy) 66f else 58f

        fun of(width: Float, height: Float): StereoGeometry {
            val column = min(width, MaxColumn)
            val roomy = height > Roomy
            val byWidth = ((column - 24 - 52) / 2).roundToInt().toFloat()
            // The card and its buttons stay whole on a short stage.
            val byHeight = floor((height - 56 - actions(roomy)) / 1.16f)
            val pw = max(1f, min(byWidth, byHeight))
            val ph = (pw * 116 / 100).roundToInt().toFloat()
            return StereoGeometry(column, max(1f, min(column - 24, 2 * pw + 52)), pw, ph, roomy)
        }
    }
}

internal enum class StereoMode {
    Slide,
    Look,
}

@Stable
internal class StereoItem(val photo: StereoPhoto) {
    var open by mutableFloatStateOf(0f)
    var u by mutableFloatStateOf(0f)
    var v by mutableFloatStateOf(0f)
    var d by mutableFloatStateOf(0f)
    var kp by mutableFloatStateOf(0f)
    var target by mutableFloatStateOf(0f)
    var kept by mutableStateOf(false)
    var mode by mutableStateOf<StereoMode?>(null)

    var openV = 0f
    var uV = 0f
    var vV = 0f
    var dV = 0f
    var kpV = 0f
    var w = StartStiffness
    var wasLocked = false
    var lockSide = 0
    var v0 = 0f

    fun reset(opened: Boolean) {
        open = if (opened) 1f else 0f
        u = 0f
        v = 0f
        d = 0f
        kp = 0f
        target = 0f
        kept = false
        mode = null
        openV = 0f
        uV = 0f
        vV = 0f
        dV = 0f
        kpV = 0f
        w = StartStiffness
        wasLocked = false
        lockSide = 0
        v0 = 0f
    }
}

private const val StartStiffness = 9f
private const val OpenStiffness = 8.5f
private const val KeptStiffness = 9f
private const val LiftStiffness = 7.5f
private const val ViewStiffness = 3.6f
private const val MergeStiffness = 4.6f
private const val ApartStiffness = 5.2f
private const val LetGoStiffness = 8f
private const val LookStiffness = 6f
private const val LockKick = 1.9f
private const val Substep = 1 / 120f
private const val MaxFrame = .15f
private const val PullPast = 74f
private const val SpreadPast = 8f

@Stable
internal class StereoCardState(val photos: List<StereoPhoto>) {
    val items = photos.map { StereoItem(it) }

    var openIndex by mutableIntStateOf(0)
        private set

    var geometry by mutableStateOf<StereoGeometry?>(null)
        private set

    // The freed space as the header counts it, in tenths of a MB.
    var shownFreed by mutableFloatStateOf(0f)
        private set

    // Bumped by anything that can set things moving, to wake the frame loop.
    var frame by mutableIntStateOf(0)
        private set

    var reducedMotion = false

    var tilt = 0f
        private set

    var onEvent: ((StereoCardEvent) -> Unit)? = null

    val total = photos.sumOf { it.sizeTenths }

    val freed: Int
        get() = items.sumOf { if (it.kept) it.photo.sizeTenths else 0 }

    private val openItem: StereoItem?
        get() = items.getOrNull(openIndex)

    private class Finger(val id: Long, var x: Float, var time: Long, var side: Int) {
        var x0 = x
        var vel = 0f
    }

    // All on the open card.
    private val fingers = mutableListOf<Finger>()

    init {
        items.forEachIndexed { i, item -> item.reset(i == 0) }
    }

    private fun locked(item: StereoItem): Boolean {
        val g = geometry ?: return false
        return item.u >= g.u - .6f
    }

    val openLocked: Boolean
        get() = openItem?.let(::locked) == true

    val merged: Boolean
        get() {
            val g = geometry ?: return false
            val item = openItem ?: return false
            return item.target >= g.u && item.mode == null || locked(item)
        }

    val settled: Boolean
        get() =
            shownFreed == freed.toFloat() &&
                items.indices.all { i ->
                    val it = items[i]
                    it.open == openTarget(i) &&
                        it.openV == 0f &&
                        it.kp == keptTarget(it) &&
                        it.kpV == 0f &&
                        (it.mode != null || it.u == it.target && it.uV == 0f) &&
                        it.d == liftTarget(it) &&
                        it.dV == 0f &&
                        (it.mode == StereoMode.Look || it.v == viewTarget(i) && it.vV == 0f)
                }

    private fun openTarget(i: Int) = if (i == openIndex) 1f else 0f

    private fun keptTarget(item: StereoItem) = if (item.kept) 1f else 0f

    private fun liftTarget(item: StereoItem): Float {
        val g = geometry ?: return 0f
        return smooth(g.u - 30, g.u - .5f, item.u)
    }

    private fun viewTarget(i: Int): Float =
        if (i == openIndex && locked(items[i]) && !reducedMotion) tilt else 0f

    private fun wake() {
        frame++
    }

    fun tiltTo(value: Float) {
        if (value == tilt) return
        tilt = value
        wake()
    }

    // A new size ends any drag and keeps every pair's share of the slide, so nothing cuts to an
    // end.
    fun layout(width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        val g = StereoGeometry.of(width, height)
        val old = geometry
        if (g == old) return
        geometry = g
        wake()
        if (old == null) return
        val share = g.u / old.u
        for (item in items) {
            val wasLocked = item.u >= old.u - .6f
            if (item.kept) {
                item.u = g.u
                item.uV = 0f
                item.target = g.u
                item.d = 1f
                item.dV = 0f
                item.wasLocked = true
            } else {
                item.u = if (wasLocked) g.u else item.u * share
                item.uV *= share
                item.target = if (item.target > 0f) g.u else 0f
            }
        }
        if (fingers.isNotEmpty()) {
            fingers.clear()
            openItem?.let { release(it, 0f) }
        }
    }

    // A touch claims the card only past the slop, by when [x] can be over the other print than the
    // one [pressedAt].
    fun down(id: Long, x: Float, time: Long, pressedAt: Float = x) {
        if (geometry == null) return
        val item = openItem ?: return
        if (fingers.size >= 2 || fingers.any { it.id == id }) return
        fingers += Finger(id, x, time, side = if (pressedAt < 0f) 1 else -1)
        item.mode =
            if (locked(item) || item.mode == StereoMode.Look) StereoMode.Look else StereoMode.Slide
        if (fingers.size == 2) {
            val (a, b) = fingers
            a.side = if (a.x < b.x) 1 else -1
            b.side = -a.side
        }
        item.uV = 0f
        item.vV = 0f
        rebase(item)
        emit(StereoCardEvent.Grabbed)
        wake()
    }

    private fun rebase(item: StereoItem) {
        for (finger in fingers) finger.x0 = finger.x
        item.v0 = item.v
    }

    fun move(id: Long, x: Float, time: Long) {
        val g = geometry ?: return
        val item = openItem ?: return
        val finger = fingers.firstOrNull { it.id == id } ?: return
        val dx = x - finger.x
        val dt = max(8L, time - finger.time) / 1000f
        finger.x = x
        finger.time = time
        finger.vel += (dx / dt - finger.vel) * min(1f, dt / .05f)
        if (item.mode == StereoMode.Slide) {
            item.u = (item.u + finger.side * dx / fingers.size).coerceIn(0f, g.u)
            if (item.u >= g.u) {
                item.mode = StereoMode.Look
                item.lockSide = finger.side
                rebase(item)
            }
        } else {
            val mean = fingers.map { it.x - it.x0 }.sum() / fingers.size
            // The side that locked the pair can't pull it apart again in the same gesture.
            var pull = if (item.lockSide * mean > 0) -PullPast else abs(mean) - PullPast
            if (fingers.size == 2) {
                var spread = 0f
                for (other in fingers) spread -= other.side * (other.x - other.x0)
                pull = max(pull, spread / 2 - SpreadPast)
            }
            val out = 1.5f * softMax0(pull)
            item.u = (g.u - if (pull > -SoftHalf) out else 0f).coerceIn(0f, g.u)
            item.v =
                1.3f *
                    tanh(atanh(item.v0 / 1.3f) + mean / 62) *
                    (1 - smooth(8f, g.u * .7f, g.u - item.u))
        }
        wake()
    }

    private fun atanh(value: Float): Float {
        val c = value.coerceIn(-.98f, .98f)
        return .5f * ln((1 + c) / (1 - c))
    }

    fun up(id: Long, time: Long) {
        val finger = fingers.firstOrNull { it.id == id } ?: return
        fingers.remove(finger)
        val item = openItem ?: return
        if (fingers.isNotEmpty()) {
            rebase(item)
        } else {
            val moving = time - finger.time < 90
            release(item, if (moving) finger.vel else 0f, finger.side)
        }
        wake()
    }

    fun cancel(id: Long) {
        val finger = fingers.firstOrNull { it.id == id } ?: return
        finger.vel = 0f
        up(id, finger.time)
    }

    private fun release(item: StereoItem, vel: Float, side: Int = 1) {
        val g = geometry ?: return
        val look = item.mode == StereoMode.Look
        item.mode = null
        item.lockSide = 0
        if (look) {
            val apart = item.u < g.u - 20
            item.target = if (apart) 0f else g.u
            item.w = LookStiffness
            item.vV = if (apart || reducedMotion) 0f else (vel / 58).coerceIn(-3f, 3f)
            item.uV = 0f
            if (apart) {
                item.kept = false
                emit(StereoCardEvent.Apart(items.indexOf(item)))
            }
        } else {
            val uv = side * vel
            item.uV = uv.coerceIn(-900f, 900f)
            item.target = if (item.u + uv * .12f > g.s / 2 * .62f) g.u else 0f
            item.w = LetGoStiffness
        }
    }

    // An action takes the card from any finger still on it.
    private fun dropDrag() {
        fingers.clear()
        for (item in items) {
            item.mode = null
            item.lockSide = 0
        }
    }

    fun open(i: Int) {
        if (openIndex == i || items[i].kept) return
        dropDrag()
        openItem?.let {
            if (!it.kept) {
                it.target = 0f
                it.w = LetGoStiffness
            }
        }
        openIndex = i
        emit(StereoCardEvent.Opened(i))
        acted()
    }

    fun merge() {
        val g = geometry ?: return
        val item = openItem ?: return
        dropDrag()
        item.target = g.u
        item.w = MergeStiffness
        emit(StereoCardEvent.Slid)
        acted()
    }

    fun keepOne() {
        val g = geometry ?: return
        val item = openItem ?: return
        if (!merged) return
        val i = openIndex
        dropDrag()
        item.kept = true
        openIndex = -1
        item.target = g.u
        emit(StereoCardEvent.Kept(i))
        acted()
    }

    fun pullApart(i: Int) {
        val item = items[i]
        if (i != openIndex) {
            if (!item.kept) return
            openItem?.let { if (!it.kept) it.target = 0f }
        }
        dropDrag()
        openIndex = i
        item.kept = false
        item.target = 0f
        item.w = ApartStiffness
        emit(StereoCardEvent.Apart(i))
        acted()
    }

    fun reset() {
        fingers.clear()
        items.forEachIndexed { i, item -> item.reset(i == 0) }
        openIndex = 0
        shownFreed = 0f
        tilt = 0f
        wake()
    }

    private fun acted() {
        if (reducedMotion) finish()
        wake()
    }

    private fun finish() {
        items.forEachIndexed { i, item ->
            item.open = openTarget(i)
            item.u = item.target
            item.openV = 0f
            item.uV = 0f
            item.vV = 0f
            item.dV = 0f
            item.kpV = 0f
            item.v = 0f
            val lock = locked(item)
            item.d = if (lock) 1f else 0f
            item.kp = keptTarget(item)
            val newly = lock && !item.wasLocked
            item.wasLocked = lock
            if (newly) emit(StereoCardEvent.Locked(i))
        }
        shownFreed = freed.toFloat()
    }

    fun step(dt: Float) {
        var left = min(MaxFrame, dt)
        while (left > 1e-6f) {
            val h = min(left, Substep)
            substep(h)
            left -= h
        }
    }

    private fun substep(h: Float) {
        val g = geometry ?: return
        items.forEachIndexed { i, item ->
            spring(item.open, item.openV, openTarget(i), OpenStiffness, h) { x, v ->
                item.open = x
                item.openV = v
            }
            spring(item.kp, item.kpV, keptTarget(item), KeptStiffness, h) { x, v ->
                item.kp = x
                item.kpV = v
            }
            if (item.mode == null) slideStep(g, i, item, h)
            val lock = locked(item)
            if (lock && !item.wasLocked) {
                item.wasLocked = true
                if (!reducedMotion && item.mode == null) item.vV += LockKick
                emit(StereoCardEvent.Locked(i))
            }
            if (item.u < g.u - 8) item.wasLocked = false
            spring(item.d, item.dV, liftTarget(item), LiftStiffness, h) { x, v ->
                item.d = x
                item.dV = v
            }
            if (item.mode != StereoMode.Look) {
                val damping = if (lock && !reducedMotion) .3f else 1f
                spring(item.v, item.vV, viewTarget(i), ViewStiffness, h, damping) { x, v ->
                    item.v = x
                    item.vV = v
                }
            }
        }
        val sum = freed.toFloat()
        shownFreed += (sum - shownFreed) * (1 - exp(-h * 7))
        if (abs(sum - shownFreed) < .04f) shownFreed = sum
    }

    private fun slideStep(g: StereoGeometry, i: Int, item: StereoItem, h: Float) {
        // A pair coming apart waits for its card to be most of the way open.
        val gate =
            if (item.target > 0f || i != openIndex) 1f
            else .02f + .98f * smooth(.35f, .8f, item.open)
        spring(item.u, item.uV, item.target, item.w * gate, h) { x, v ->
            item.u = x
            item.uV = v
        }
        if (item.u > g.u) {
            item.u = g.u
            item.uV = 0f
        }
        if (item.target > 0f && g.u - item.u < .5f && abs(item.uV) < 6f) {
            item.u = g.u
            item.uV = 0f
        }
        if (item.u < 0f) {
            item.u = 0f
            item.uV = max(0f, item.uV)
        }
    }

    private inline fun spring(
        x: Float,
        v: Float,
        to: Float,
        w: Float,
        h: Float,
        damping: Float = 1f,
        set: (Float, Float) -> Unit,
    ) {
        var speed = v + (-w * w * (x - to) - 2 * damping * w * v) * h
        var at = x + speed * h
        if (abs(at - to) < 2e-4f && abs(speed) < 4e-3f) {
            at = to
            speed = 0f
        }
        set(at, speed)
    }

    private fun emit(event: StereoCardEvent) {
        onEvent?.invoke(event)
    }
}
