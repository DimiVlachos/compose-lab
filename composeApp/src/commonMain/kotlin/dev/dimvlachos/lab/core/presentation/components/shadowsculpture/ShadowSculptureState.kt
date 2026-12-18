package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.LZ
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.End
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.Hold
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.LampTo
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.LightFrom
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.RateFast
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.RateIn
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.RateOut
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.Start
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.SwingTo
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.TumbleFrom
import dev.dimvlachos.lab.core.presentation.ui.Motion
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal enum class LaunchPhase {
    Home,
    Opening,
    LogoLocked,
    Holding,
    Tumbling,
    Ready,
    Gathering,
}

internal sealed interface ShadowEvent {
    data object On : ShadowEvent

    data object Lock : ShadowEvent

    data object Grab : ShadowEvent

    data class Land(val order: Int) : ShadowEvent

    data object Gather : ShadowEvent

    data object Home : ShadowEvent

    data object Ready : ShadowEvent
}

internal enum class Press {
    Icon,
    Lamp,
    Band,
    Tap,
}

@Stable
internal class ShadowSculptureState {
    var tau by mutableFloatStateOf(Start)
        private set

    var lampOffset by mutableStateOf(Offset.Zero)
        private set

    var velocity = 0f
        private set

    var direction = 0
        private set

    var fast = false
        private set

    var onEvent: ((ShadowEvent) -> Unit)? = null

    var version by mutableIntStateOf(0)
        private set

    var reducedMotion = false

    var crossfade by mutableFloatStateOf(0f)
        private set

    var crossfadeTo = End
        private set

    var heldFade by mutableFloatStateOf(0f)
        private set

    var heldFadeTo = End
        private set

    val settled: Boolean
        get() =
            direction == 0 &&
                drag == null &&
                ret == null &&
                back == null &&
                quiet == null &&
                scrub?.live != true

    var scene: ShadowSculptureScene? = null
        set(value) {
            if (field === value) return
            // A drag's origin, in the old size's dp, means nothing at the new one.
            if (field != null) endDrag()
            field = value
        }

    val dragging: Boolean
        get() = drag != null

    val lampReturn: Offset?
        get() = ret

    val scrubbing: Boolean
        get() = scrub?.live == true

    val phase: LaunchPhase
        get() =
            when {
                tau <= Start && direction == 0 -> LaunchPhase.Home
                direction < 0 || scrub?.live == true || back != null -> LaunchPhase.Gathering
                tau >= End -> LaunchPhase.Ready
                drag != null || ret != null -> LaunchPhase.Holding
                tau >= TumbleFrom -> LaunchPhase.Tumbling
                tau >= LampTo -> LaunchPhase.LogoLocked
                else -> LaunchPhase.Opening
            }

    private var now = 0f
    private var holdUntil = 0f
    private var drag: Drag? = null
    private var ret: Offset? = null
    private var press: Pressing? = null
    private var scrub: Scrub? = null
    private var back: Back? = null
    private var quiet: Quiet? = null
    private var stillLeft = 0f

    private enum class Quiet {
        Still,
        In,
        Out,
    }

    private class Drag(
        val x: Float,
        val y: Float,
        val from: Offset,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var at: Float,
    )

    private class Pressing(val kind: Press, val x: Float, val y: Float, var travel: Float = 0f)

    private class Scrub(var y: Float, var from: Float, var home: Float, var resume: Int) {
        var live = false
    }

    private class Back(val to: Float, val resume: Int) {
        var age = 0f
    }

    fun launch() {
        if (direction > 0 || tau >= End) return
        version++
        direction = 1
        fast = false
        if (reducedMotion) {
            tau = Hold
            velocity = 0f
            quiet = Quiet.Still
            stillLeft = StillFor
        }
    }

    fun goHome() {
        if (tau <= Start || direction < 0) return
        version++
        endDrag()
        scrub = null
        back = null
        direction = -1
        fast = false
        if (reducedMotion) {
            velocity = 0f
            // Mid fade-in, the part-faded app stays under the fade home, so nothing cuts.
            if (quiet == Quiet.In) {
                heldFade = crossfade
                heldFadeTo = crossfadeTo
            }
            quiet = Quiet.Out
            crossfadeTo = Start
            crossfade = 0f
        }
    }

    fun hurry() {
        if (direction > 0) fast = true
    }

    fun lampOnScreen(): Offset {
        val s = scene ?: return Offset.Unspecified
        val l = ShadowSculptureTimeline.lamp(tau, lampOffset)
        val q = s.project(l.x, l.y, LZ)
        return Offset(q.x, q.y)
    }

    fun down(x: Float, y: Float): Press {
        version++
        val s = scene
        val kind =
            when {
                s == null -> Press.Tap
                tau <= -.9f && s.onIcon(x, y) -> Press.Icon
                canGrab() && (lampOnScreen() - Offset(x, y)).getDistance() < GripRadius -> {
                    ret = null
                    drag = Drag(x, y, lampOffset, at = now)
                    onEvent?.invoke(ShadowEvent.Grab)
                    Press.Lamp
                }
                s.onBand(y) && tau > Start && direction >= 0 -> {
                    scrub = Scrub(y, tau, tau, direction)
                    Press.Band
                }
                else -> Press.Tap
            }
        press = Pressing(kind, x, y)
        return kind
    }

    fun move(x: Float, y: Float) {
        val p = press
        if (p != null) p.travel = max(p.travel, hypot(x - p.x, y - p.y))
        val d = drag
        val s = scene
        if (d != null && s != null) {
            val k = s.lampScale
            val before = lampOffset
            val base = lampOnScreen().x - before.x * k
            val minX = max(-1.3f, (GripEdge - base) / k)
            val maxX = min(1.3f, (s.width - GripEdge - base) / k)
            val ox = (d.from.x + (x - d.x) / k).coerceIn(minX, max(minX, maxX))
            val oy = (d.from.y - (y - d.y) / k).coerceIn(-.35f, .9f)
            lampOffset = Offset(ox, oy)
            val dt = max(.008f, now - d.at)
            val blend = min(1f, dt / .06f)
            d.vx += ((ox - before.x) / dt - d.vx) * blend
            d.vy += ((oy - before.y) / dt - d.vy) * blend
            d.at = now
            return
        }
        val sc = scrub ?: return
        if (reducedMotion) return
        // The finger takes τ over once it moves, so a tap on the indicator turns the launch round
        // at its own speed. Past a slop, so a shaky tap still hurries the launch; the scrub counts
        // from there, so taking over moves nothing.
        if (!sc.live) {
            if ((p?.travel ?: 0f) < slop) return
            sc.live = true
            sc.y = y
            sc.from = tau
            // Caught mid spring-back, it still springs back to where it was going.
            val b = back
            sc.home = b?.to ?: tau
            sc.resume = b?.resume ?: direction
            back = null
            direction = 0
            velocity = 0f
        }
        val travel = (sc.y - y).coerceIn(0f, this.travel)
        tau = scrubbed(sc.from, travel)
    }

    fun up(x: Float, y: Float, upSpeed: Float) {
        version++
        val p = press ?: return
        press = null
        when (p.kind) {
            Press.Lamp -> endDrag()
            Press.Icon -> if (scene?.onIcon(x, y) == true) launch()
            Press.Band -> {
                val sc = scrub ?: return
                val s = scene
                val tapped = p.travel < tapSlop
                val resume = if (sc.live) sc.resume else direction
                if (tapped && sc.live) {
                    scrub = null
                    back = Back(sc.home, sc.resume)
                    velocity = 0f
                }
                if (tapped && s != null && s.onPill(p.x, p.y) && s.onPill(x, y)) {
                    scrub = null
                    goHome()
                } else if (tapped) {
                    scrub = null
                    if (resume > 0 && tau > 0f) fast = true
                } else if (!sc.live) {
                    scrub = null
                    if (commits((sc.y - y).coerceIn(0f, travel), upSpeed)) goHome()
                } else {
                    release(sc, (sc.y - y).coerceIn(0f, travel), upSpeed)
                }
            }
            Press.Tap -> if (direction > 0 && tau > 0f) fast = true
        }
    }

    fun cancel() {
        version++
        val p = press ?: return
        press = null
        when (p.kind) {
            Press.Lamp -> endDrag()
            Press.Band ->
                scrub?.let { if (it.live) release(it, 0f, 0f, cancelled = true) else scrub = null }
            else -> Unit
        }
    }

    fun reset() {
        version++
        tau = Start
        velocity = 0f
        direction = 0
        fast = false
        drag = null
        ret = null
        press = null
        scrub = null
        back = null
        quiet = null
        crossfade = 0f
        heldFade = 0f
        lampOffset = Offset.Zero
        holdUntil = 0f
    }

    fun step(dt: Float) {
        var left = dt
        while (left > 1e-6f) {
            val h = min(left, MaxStep)
            now += h
            stepOnce(h)
            left -= h
        }
    }

    fun canGrab(): Boolean =
        quiet == null &&
            tau > LightFrom + .4f &&
            tau < Hold + .05f &&
            direction > 0 &&
            ShadowSculptureTimeline.light(tau) > .5f

    // In a scaled scene the scrub's travel, slops and fling speed stay a real finger's size.
    private val travel: Float
        get() = max(ScrubTravel, MinScrubTravel / (scene?.scale ?: 1f))

    private val slop: Float
        get() = ScrubSlop / (scene?.scale ?: 1f)

    private val tapSlop: Float
        get() = TapSlop / (scene?.scale ?: 1f)

    private val flingSpeed: Float
        get() = FlingSpeed / (scene?.scale ?: 1f)

    private fun scrubbed(from: Float, travel: Float): Float =
        from - (travel / this.travel) * max(0f, from - TauSplit)

    // Only an upward or still release commits: one moving back down springs back, wherever it is.
    private fun commits(travel: Float, upSpeed: Float): Boolean =
        upSpeed >= 0f && (travel >= this.travel * ScrubCommit || upSpeed >= flingSpeed)

    private fun release(sc: Scrub, travel: Float, upSpeed: Float, cancelled: Boolean = false) {
        scrub = null
        val perDp = max(0f, sc.from - TauSplit) / this.travel
        val finger = if (travel >= this.travel || travel <= 0f) 0f else -upSpeed * perDp
        if (!cancelled && commits(travel, upSpeed)) {
            // A fling hands on no more than the playback speed, so the logo still holds its beat.
            velocity = max(finger, -RateOut)
            direction = -1
            fast = false
            // Scrubbed past the swing already, the gather would never be crossed on the way home.
            if (tau <= SwingTo) onEvent?.invoke(ShadowEvent.Gather)
        } else {
            velocity = finger
            back = Back(sc.home, sc.resume)
        }
    }

    private fun endDrag() {
        val d = drag ?: return
        drag = null
        val moving = now - d.at < .09f
        ret = if (moving) Offset(d.vx, d.vy) else Offset.Zero
    }

    private fun stepOnce(h: Float) {
        ret?.let { r ->
            // Critically damped, carrying on from the finger's speed: no stop at the release, and
            // no overshoot from rest.
            val w = LampSpring
            val o = lampOffset
            val vx = r.x + (-w * w * o.x - 2f * w * r.x) * h
            val vy = r.y + (-w * w * o.y - 2f * w * r.y) * h
            val next = Offset(o.x + vx * h, o.y + vy * h)
            if (next.getDistance() < .0015f && hypot(vx, vy) < .02f) {
                ret = null
                lampOffset = Offset.Zero
                holdUntil = now + .9f
                onEvent?.invoke(ShadowEvent.Lock)
            } else {
                ret = Offset(vx, vy)
                lampOffset = next
            }
        }
        if (scrub?.live == true) return
        quiet?.let {
            stepQuiet(it, h)
            return
        }
        back?.let { b ->
            b.age += h
            // The pull ramps in, so letting go never jolts the speed.
            val ramp = min(1f, b.age / SpringRamp)
            val x = tau - b.to
            val next = tau + velocity * h
            velocity += (-ScrubSpring * ScrubSpring * x - 2f * ScrubSpring * velocity) * h * ramp
            if (abs(next - b.to) < .0015f && abs(velocity) < .02f) {
                tau = b.to
                velocity = 0f
                back = null
                direction = if (b.to >= End) 0 else b.resume
            } else {
                tau = next
            }
            return
        }
        val target =
            when {
                direction > 0 -> if (fast) RateFast else RateIn
                direction < 0 -> -RateOut
                else -> 0f
            }
        velocity += (target - velocity) * (1f - exp(-h * 9f))
        if (direction == 0) return
        val prev = tau
        var next = tau + h * velocity
        val blocked = direction > 0 && (drag != null || ret != null || now < holdUntil)
        if (blocked && next > Hold) {
            next = max(prev, min(next, Hold))
            velocity = min(velocity, 0f)
        }
        if (next >= End || next <= Start) velocity = 0f
        tau = next.coerceIn(Start, End)
        if (direction > 0) {
            if (prev < LightFrom && tau >= LightFrom) onEvent?.invoke(ShadowEvent.On)
            if (prev < LampTo - .1f && tau >= LampTo - .1f) onEvent?.invoke(ShadowEvent.Lock)
            scene?.pieces?.forEach {
                if (
                    ShadowSculptureTimeline.tumble(it.order, prev) < 1f &&
                        ShadowSculptureTimeline.tumble(it.order, tau) >= 1f
                )
                    onEvent?.invoke(ShadowEvent.Land(it.order))
            }
            if (tau >= End) {
                direction = 0
                velocity = 0f
                fast = false
                onEvent?.invoke(ShadowEvent.Ready)
            }
        } else {
            if (prev > SwingTo && tau <= SwingTo) onEvent?.invoke(ShadowEvent.Gather)
            if (tau <= Start) {
                direction = 0
                velocity = 0f
                onEvent?.invoke(ShadowEvent.Home)
            }
        }
    }

    private fun stepQuiet(q: Quiet, h: Float) {
        when (q) {
            Quiet.Still -> {
                stillLeft -= h
                if (stillLeft <= 0f) {
                    quiet = Quiet.In
                    crossfadeTo = End
                    crossfade = min(1f, h / FadeFor)
                }
            }
            Quiet.In,
            Quiet.Out -> {
                val next = crossfade + h / FadeFor
                if (next < 1f) {
                    crossfade = next
                    return
                }
                crossfade = 0f
                heldFade = 0f
                quiet = null
                direction = 0
                velocity = 0f
                tau = crossfadeTo
                onEvent?.invoke(if (q == Quiet.In) ShadowEvent.Ready else ShadowEvent.Home)
            }
        }
    }

    companion object {
        const val MaxStep = 1f / 120f
        const val StillFor = 1.2f
        val FadeFor = Motion().slowMs / 1000f
        const val LampSpring = 7.5f
        const val GripRadius = 40f
        const val GripEdge = 40f
        const val TapSlop = 24f
        const val ScrubSlop = 8f

        const val ScrubTravel = 160f
        const val MinScrubTravel = 120f
        const val ScrubCommit = .35f

        // 0.6 dp/ms.
        const val FlingSpeed = 600f
        const val ScrubSpring = 9f
        const val SpringRamp = .06f

        // The scrub lifts the pieces out of their slots into the heap: it ends where the first
        // piece's tumble begins, with every piece back in the heap.
        const val TauSplit = TumbleFrom
    }
}
