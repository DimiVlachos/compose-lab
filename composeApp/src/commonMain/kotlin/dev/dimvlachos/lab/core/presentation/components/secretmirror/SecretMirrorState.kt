package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal sealed interface MirrorPlace {
    data object Parked : MirrorPlace

    data class OnRing(val index: Int) : MirrorPlace

    data object Free : MirrorPlace
}

internal enum class MirrorEvent {
    Hidden,
    Shown,
    PutAway,
    Grabbed,
    Near,
    SetDown,
}

// Where the mirror is drawn: the foot of the cylinder, and its size against the one it has on a
// ring.
internal class MirrorPose(val foot: Offset, val scale: Float)

private const val NoGlint = 9f
private const val Slop = 7f
private const val TapSlop = 14f
private const val Step = 1f / 120f
private const val LongestStep = .15f
private const val SpringRate = 9f
private const val GlintSeconds = 1.3f
private const val FlickUp = -700f
private const val Throw = .08f

// Everything is in dp on the stage. Nothing here is saved: a list left shown must not come back
// after the process dies.
@Stable
internal class SecretMirrorState(hidden: Boolean = true) {
    var hidden by mutableStateOf(hidden)
        private set

    // From the list, 0, to the rings, 1.
    var progress by mutableFloatStateOf(if (hidden) 1f else 0f)
        private set

    var mirror by mutableStateOf(Offset.Zero)
        private set

    var place: MirrorPlace by mutableStateOf(MirrorPlace.Parked)
        private set

    // The account the mirror stands on, the only one whose balance may be told.
    var reading: Int? by mutableStateOf(null)
        private set

    var glint by mutableFloatStateOf(NoGlint)
        private set

    var layout: MirrorLayout? by mutableStateOf(null)
        private set

    // Kept with the state, so a screen made again for a replay draws at once.
    var bake: MirrorBake? by mutableStateOf(null)

    // The ink can't move before it is baked.
    var ready by mutableStateOf(false)

    var reducedMotion = false

    // A screen just opened must not flash a kept bake of the other theme.
    fun dropBakeUnless(dark: Boolean) {
        if (bake?.key?.dark == !dark) {
            bake = null
            ready = false
        }
    }

    var onEvent: ((MirrorEvent) -> Unit)? = null

    private var direction by mutableIntStateOf(0)
    private var speed = 0f
    private var velocity = Offset.Zero
    private var target: Offset? by mutableStateOf(null)
    private var drag: Drag? by mutableStateOf(null)
    private var press: Press? = null
    private var glintTime by mutableFloatStateOf(-1f)
    private var near = -1

    val moving: Boolean
        get() = (direction != 0 && ready) || (target != null && drag == null) || glintTime >= 0f

    val dragging: Boolean
        get() = drag != null

    fun layout(new: MirrorLayout) {
        if (new == layout) return
        layout = new
        drag = null
        press = null
        near = -1
        when (val at = place) {
            MirrorPlace.Parked -> rest(new.park)
            is MirrorPlace.OnRing -> rest(new.rings[at.index])
            MirrorPlace.Free -> goHome()
        }
        updateReading()
    }

    fun reset(hidden: Boolean = true) {
        this.hidden = hidden
        progress = if (hidden) 1f else 0f
        direction = 0
        speed = 0f
        leave()
    }

    // The app is no longer in front: nothing may stay on a balance.
    fun leave() {
        drag = null
        press = null
        near = -1
        place = MirrorPlace.Parked
        rest(layout?.park ?: Offset.Zero)
        glintTime = -1f
        glint = NoGlint
        reading = null
    }

    fun pose(): MirrorPose {
        val at = layout ?: return MirrorPose(mirror, 0f)
        val out = smoothstep(.3f, .95f, progress)
        return MirrorPose(
            Offset(lerp(at.eye.x, mirror.x, out), lerp(at.eye.y, mirror.y, out)),
            at.scaleAt(mirror.y) * out,
        )
    }

    fun toggle() = turnTo(!hidden)

    fun turnTo(hide: Boolean) {
        if (hide == hidden) return
        hidden = hide
        direction = if (hide) 1 else -1
        if (!hide) {
            drag = null
            near = -1
            goHome()
        }
        onEvent?.invoke(if (hide) MirrorEvent.Hidden else MirrorEvent.Shown)
        if (reducedMotion && ready) finishTurning()
        updateReading()
    }

    fun sendTo(ring: Int) {
        if (!hidden) return
        drag = null
        goRing(ring)
    }

    fun putAway() {
        drag = null
        goHome()
        onEvent?.invoke(MirrorEvent.PutAway)
    }

    // Returns whether the touch is the mirror's, the eye's or a ring's.
    fun down(x: Float, y: Float, pointer: Long, timeMillis: Long): Boolean {
        val at = layout ?: return false
        if (drag != null || press != null) return false
        if (onMirror(at, x, y)) {
            val pose = pose()
            target = null
            velocity = Offset.Zero
            drag =
                Drag(
                    pointer,
                    Offset(x, y),
                    grip = (Offset(x, y) - pose.foot) / pose.scale,
                    was = place,
                    lastY = y,
                    time = timeMillis,
                )
            updateReading()
            return true
        }
        val eye = hypot(x - at.eye.x, y - at.eye.y) < 27f
        val ring =
            if (hidden && progress > .85f) {
                at.rings.indexOfFirst { ringDistance(Offset(x, y), it) < at.r }
            } else {
                -1
            }
        if (!eye && ring < 0) return false
        press = Press(pointer, Offset(x, y), eye, ring)
        return true
    }

    fun move(x: Float, y: Float, pointer: Long, timeMillis: Long) {
        val at = layout ?: return
        val held = drag?.takeIf { it.pointer == pointer } ?: return
        if (!held.moved) {
            if (hypot(x - held.from.x, y - held.from.y) < Slop) return
            held.moved = true
            onEvent?.invoke(MirrorEvent.Grabbed)
        }
        val last = mirror
        val to = at.under(Offset(x, y), held.grip)
        val seconds = max(8L, timeMillis - held.time) / 1000f
        val k = min(1f, seconds / .05f)
        held.velocity =
            Offset(
                lerp(held.velocity.x, (to.x - last.x) / seconds, k),
                lerp(held.velocity.y, (to.y - last.y) / seconds, k),
            )
        held.fingerSpeed = lerp(held.fingerSpeed, (y - held.lastY) / seconds, k)
        held.lastY = y
        held.time = timeMillis
        mirror = to
        if (to.y > at.homeLine) place = MirrorPlace.Free
        val on = at.ringUnder(to)
        if (on != near) {
            near = on
            if (on >= 0) onEvent?.invoke(MirrorEvent.Near)
        }
        updateReading()
    }

    fun up(x: Float, y: Float, pointer: Long, timeMillis: Long) {
        val at = layout ?: return
        val held = drag?.takeIf { it.pointer == pointer }
        if (held != null) {
            drag = null
            near = -1
            drop(at, held, fresh = timeMillis - held.time < 90L)
            updateReading()
            return
        }
        val tap = press?.takeIf { it.pointer == pointer } ?: return
        press = null
        if (hypot(x - tap.from.x, y - tap.from.y) > TapSlop) return
        if (tap.eye) toggle() else if (tap.ring >= 0) sendTo(tap.ring)
    }

    fun cancel(pointer: Long) {
        if (press?.pointer == pointer) press = null
        val at = layout ?: return
        val held = drag?.takeIf { it.pointer == pointer } ?: return
        drag = null
        near = -1
        velocity = Offset.Zero
        when {
            mirror.y >= at.homeLine -> goRing(at.ringFor(mirror))
            held.was == MirrorPlace.Parked -> goHome()
            else -> putAway()
        }
        updateReading()
    }

    fun step(seconds: Float) {
        var left = seconds.coerceIn(0f, LongestStep)
        while (left > 1e-6f) {
            val h = min(left, Step)
            turn(h)
            spring(h)
            shine(h)
            left -= h
        }
        updateReading()
    }

    private fun drop(at: MirrorLayout, held: Drag, fresh: Boolean) {
        if (!held.moved) {
            if (held.was == MirrorPlace.Parked) {
                target = at.park
                shineNow()
            } else {
                putAway()
            }
            return
        }
        velocity =
            if (fresh) {
                Offset(
                    held.velocity.x.coerceIn(-2200f, 2200f),
                    held.velocity.y.coerceIn(-2200f, 2200f),
                )
            } else {
                Offset.Zero
            }
        if (mirror.y < at.homeLine || fresh && held.fingerSpeed < FlickUp) {
            putAway()
        } else {
            goRing(at.ringFor(mirror + velocity * Throw))
        }
    }

    private fun goHome() {
        place = MirrorPlace.Parked
        layout?.let { send(it.park) }
        updateReading()
    }

    private fun goRing(ring: Int) {
        val at = layout ?: return
        place = MirrorPlace.OnRing(ring)
        send(at.rings[ring])
        updateReading()
    }

    private fun send(to: Offset) {
        target = to
        if (reducedMotion) rest(to)
    }

    private fun rest(at: Offset) {
        mirror = at
        velocity = Offset.Zero
        target = null
    }

    // The speed eases in and out, so a change of mind mid-way turns round without a jump.
    private fun turn(h: Float) {
        if (direction == 0 || !ready) return
        if (reducedMotion) return finishTurning()
        val left = if (direction > 0) 1f - progress else progress
        val wanted = direction * min(.62f, .07f + left * 1.7f)
        speed += (wanted - speed) * (1f - exp(-h * 5f))
        progress = (progress + speed * h).coerceIn(0f, 1f)
        if (direction > 0 && progress >= 1f || direction < 0 && progress <= 0f) finishTurning()
    }

    private fun finishTurning() {
        val hid = direction > 0
        progress = if (hid) 1f else 0f
        speed = 0f
        direction = 0
        if (hid) shineNow()
    }

    private fun spring(h: Float) {
        val to = target ?: return
        if (drag != null) return
        velocity += ((to - mirror) * (SpringRate * SpringRate) - velocity * (2f * SpringRate)) * h
        mirror += velocity * h
        if ((to - mirror).getDistance() < .15f && velocity.getDistance() < 4f) {
            rest(to)
            if (place is MirrorPlace.OnRing) onEvent?.invoke(MirrorEvent.SetDown)
        }
    }

    private fun shineNow() {
        if (!reducedMotion) glintTime = 0f
    }

    private fun shine(h: Float) {
        if (glintTime < 0f) return
        glintTime += h
        val p = glintTime / GlintSeconds
        if (p >= 1f) {
            glintTime = -1f
            glint = NoGlint
        } else {
            glint = lerp(-1.3f, 1.3f, easeInOut(p))
        }
    }

    // A mirror on its way somewhere is read only when it gets there, not on the rings it passes.
    private fun updateReading() {
        val at = layout
        val on = place
        reading =
            when {
                !hidden || at == null || progress < .85f -> null
                drag != null -> at.ringUnder(mirror).takeIf { it >= 0 }
                on is MirrorPlace.OnRing ->
                    on.index.takeIf { ringDistance(mirror, at.rings[it]) < .16f * at.r }
                else -> null
            }
    }

    private fun onMirror(at: MirrorLayout, x: Float, y: Float): Boolean {
        if (!hidden || progress < .85f) return false
        val pose = pose()
        val r = at.r * pose.scale
        val pad = if (pose.scale < .7f) 10f else 2f
        return x > pose.foot.x - r - pad &&
            x < pose.foot.x + r + pad &&
            y > pose.foot.y - (MirrorOptics.Height + MirrorOptics.Squash) * r - pad &&
            y < pose.foot.y + MirrorOptics.Squash * r + pad
    }

    private class Drag(
        val pointer: Long,
        val from: Offset,
        val grip: Offset,
        val was: MirrorPlace,
        var lastY: Float,
        var time: Long,
    ) {
        var moved = false
        var velocity = Offset.Zero
        var fingerSpeed = 0f
    }

    private class Press(val pointer: Long, val from: Offset, val eye: Boolean, val ring: Int)
}

private fun easeInOut(t: Float): Float {
    val back = 2f - 2f * t
    return if (t < .5f) 4f * t * t * t else 1f - back * back * back / 2f
}

// A large wide stage parks the mirror further down, and a drop there must still go home.
private val MirrorLayout.homeLine: Float
    get() = if (wide) park.y + 14f else card.top + 6f

// Its size is .4 parked beside the eye and 1 from just above the first ring down.
private fun MirrorLayout.scaleAt(y: Float): Float =
    lerp(.4f, 1f, smoothstep(park.y, rings[0].y - 12f, y))

private fun MirrorLayout.ringUnder(foot: Offset): Int = rings.indexOfFirst {
    ringDistance(foot, it) < .16f * r
}

// Where the foot goes for a finger, holding the point of the mirror it took. The size depends on
// the place, so the two are solved together; near a ring the foot leans into it.
private fun MirrorLayout.under(finger: Offset, grip: Offset): Offset {
    var y = finger.y - grip.y
    repeat(6) { y = finger.y - grip.y * scaleAt(y) }
    val scale = scaleAt(y)
    val side = r * scale * .8f
    var foot =
        Offset(
            (finger.x - grip.x * scale).coerceIn(card.left + side, card.right - side),
            y.coerceIn(park.y - 26f, card.bottom - r * MirrorOptics.Squash * .7f),
        )
    for (ring in rings) {
        val off = foot - ring
        val pull = smoothstep(0f, .5f * r, off.getDistance())
        if (pull < 1f) foot = ring + off * pull
    }
    return foot
}

// A drop counts for a ring when the foot is on it or the body covers its ink, or anywhere in
// between.
private fun MirrorLayout.ringFor(foot: Offset): Int =
    rings.indices.minBy {
        val dy = foot.y - rings[it].y
        hypot(foot.x - rings[it].x, dy - dy.coerceIn(0f, r * .95f))
    }
