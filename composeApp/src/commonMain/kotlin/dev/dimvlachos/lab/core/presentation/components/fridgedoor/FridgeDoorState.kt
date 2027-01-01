package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

internal enum class FridgeDoorEvent {
    Gave,
    Shut,
}

private const val Slop = 8f
private const val SealHold = 24f
private const val SteepEnough = 1.1f

private const val Step = 1f / 120f

private const val NearestGrab = .48f
private const val GrabClearOfEye = 8f

private const val FlickSpeed = 90f
private const val TopSpeed = 300f
private const val TopThrow = 260f
private const val StillAfterMs = 90L
private const val OpenPastFromOpen = 44f
private const val OpenPastFromShut = 24f

private const val OpenSpring = 7.2f
private const val ShutSpring = 6.8f
private const val PageSpring = 11f
private const val SealReach = 12f
private const val SealSuck = 900f

@Stable
internal class FridgeDoorState : FridgeDoorPose {
    private class Press(val pointer: Long, val x: Float, val y: Float, val time: Long)

    private class Drag(
        val pointer: Long,
        val radius: Float,
        var offset: Float,
        var start: Float,
        var openedFrom: Float,
        var time: Long,
        var last: Float,
    ) {
        var x = start
        var want = last
        var speed = 0f
    }

    var layout: FridgeDoorLayout? = null
        private set

    private var press by mutableStateOf<Press?>(null)
    private var drag by mutableStateOf<Drag?>(null)
    // Kept for the whole of a back gesture that took the door: a handler that let go of it half
    // way would leave its end to the app, which leaves the demo.
    private var backing by mutableStateOf(false)
    // Null while the seal holds the door, which its own spring brings back.
    private var backFrom: Float? = null
    // The pointer Back took the door from. Its lift must not press what is under it.
    private var dropped: Long? = null

    private var velocity = 0f
    private var to = 0f
    private var pullSpeed = 0f
    private var autoGive = false
    private var autoFor = 0f
    private var track = 1f
    private var kick = 0f
    private var slideSpeed = 0f

    var reducedMotion = false

    var onEvent: ((FridgeDoorEvent) -> Unit)? = null

    override var angle by mutableFloatStateOf(0f)
        private set

    override var pull by mutableFloatStateOf(0f)
        private set

    override var seal by mutableFloatStateOf(1f)
        private set

    override var light by mutableFloatStateOf(0f)
        private set

    override var mist by mutableFloatStateOf(0f)
        private set

    override var fall by mutableFloatStateOf(0f)
        private set

    override var mistTime by mutableFloatStateOf(0f)
        private set

    var stuck by mutableStateOf(true)
        private set

    private var heading by mutableStateOf(false)

    // Where the door is heading, not where it is.
    val open: Boolean
        get() = heading

    var page by mutableIntStateOf(0)
        private set

    var previousPage by mutableIntStateOf(0)
        private set

    var slide by mutableFloatStateOf(1f)
        private set

    // Bumped by every input, to wake a sleeping loop.
    var wake by mutableIntStateOf(0)
        private set

    val settled: Boolean
        get() {
            if (autoGive || slide != 1f) return false
            if (stuck) {
                return pull == sealTarget() &&
                    pullSpeed == 0f &&
                    seal == 1f &&
                    light == 0f &&
                    mist == 0f
            }
            return reducedMotion &&
                drag == null &&
                (backFrom != null || angle == to && velocity == 0f) &&
                pull == 0f &&
                seal == 0f &&
                light == lightAt(angle) &&
                mist == 0f
        }

    // A preview draws one frame, so the door is put there before it: [angle] open, as it looks
    // with a finger holding it, or settled when it is wide open.
    fun pose(angle: Float) {
        stuck = angle <= 0f
        this.angle = angle
        to = if (angle >= MaxAngle) MaxAngle else 0f
        heading = to == MaxAngle
        seal = if (stuck) 1f else 0f
        light = lightAt(angle)
        mist = if (stuck) 0f else (if (open) .22f else .76f) * smooth(3f, 22f, angle)
        fall = if (stuck) 0f else 1.4f
        mistTime = if (stuck) 0f else 1.5f
    }

    fun size(width: Float, height: Float) {
        val old = layout
        if (old != null && old.width == width && old.height == height) return
        cancel()
        layout = FridgeDoorLayout(width, height)
    }

    fun down(x: Float, y: Float, pointer: Long, time: Long) {
        if (press != null || drag != null || backing) return
        press = Press(pointer, x, y, time)
        wake++
    }

    fun move(x: Float, y: Float, pointer: Long, time: Long): Boolean {
        if (pointer == dropped) return true
        val layout = layout ?: return false
        val pressed = press
        if (pressed != null && pressed.pointer == pointer) {
            val across = x - pressed.x
            val down = y - pressed.y
            if (abs(across) < Slop || abs(across) < abs(down) * SteepEnough) return false
            if (stuck && across < 0f) return false
            val radius =
                layout
                    .radiusAt(pressed.x, angle)
                    .coerceIn(
                        layout.doorWidth * NearestGrab,
                        layout.width - layout.eyeAcross - GrabClearOfEye,
                    )
            press = null
            autoGive = false
            drag =
                Drag(
                    pointer = pointer,
                    radius = radius,
                    offset = layout.screenX(radius, angle) - pressed.x,
                    start = pressed.x,
                    openedFrom = to,
                    time = pressed.time,
                    last = angle,
                )
        }
        val held = drag
        if (held == null || held.pointer != pointer) return false
        held.x = x
        wake++
        if (stuck) {
            if (x < held.start) held.start = x
            if (x - held.start <= SealHold) return true
            give()
        }
        val raw = layout.angleFor(held.radius, x + held.offset)
        val want = if (raw > MaxAngle) MaxAngle + 5f * (1f - exp(-(raw - MaxAngle) / 9f)) else raw
        val seconds = max(8L, time - held.time) / 1000f
        held.speed = lerp(held.speed, (want - held.last) / seconds, min(1f, seconds / .04f))
        held.last = want
        held.want = want
        held.time = time
        return true
    }

    fun release(pointer: Long, time: Long, lost: Boolean = false) {
        if (pointer == dropped) dropped = null
        if (press?.pointer == pointer) {
            press = null
            wake++
        }
        val held = drag
        if (held == null || held.pointer != pointer) return
        drag = null
        wake++
        if (stuck) {
            go(false)
            return
        }
        val speed = if (lost || time - held.time > StillAfterMs) 0f else held.speed
        val past = if (held.openedFrom == MaxAngle) OpenPastFromOpen else OpenPastFromShut
        velocity = velocity.coerceIn(-TopThrow, TopThrow)
        go(speed > FlickSpeed || speed >= -FlickSpeed && held.want > past)
    }

    fun cancel() {
        press = null
        drag?.let { release(it.pointer, it.time, lost = true) }
        backCancelled()
    }

    fun setOpen(open: Boolean) {
        go(open)
        wake++
    }

    fun choose(page: Int) {
        if (page != this.page) {
            slide = if (page == previousPage && slide < 1f) 1f - slide else 0f
            slideSpeed = if (page == previousPage) -slideSpeed else 0f
            previousPage = this.page
            this.page = page
            if (reducedMotion) {
                slide = 1f
                slideSpeed = 0f
            }
        }
        setOpen(false)
    }

    // A press on a door off its seal holds it too: it brakes it.
    val takesBack: Boolean
        get() = backing || open || drag != null || press != null && !stuck

    private fun drop() {
        dropped = drag?.pointer ?: press?.pointer ?: return
        press = null
        drag = null
    }

    fun backProgressed(progress: Float) {
        if (!backing) {
            if (!takesBack) return
            drop()
            backing = true
            backFrom = angle.takeUnless { stuck }
        }
        val from = backFrom ?: return
        angle = from * (1f - progress.coerceIn(0f, 1f))
        velocity = 0f
        wake++
    }

    fun backCancelled() {
        backing = false
        if (backFrom == null) return
        backFrom = null
        if (reducedMotion) angle = to
        wake++
    }

    fun backCompleted() {
        drop()
        backing = false
        backFrom = null
        velocity = velocity.coerceIn(-TopThrow, TopThrow)
        setOpen(false)
    }

    fun step(seconds: Float) {
        var left = seconds
        while (left > 1e-6f) {
            val h = min(left, Step)
            advance(h)
            left -= h
        }
    }

    private fun go(opening: Boolean) {
        to = if (opening) MaxAngle else 0f
        heading = opening
        autoGive = opening && stuck
        if (!reducedMotion) return
        autoGive = false
        if (opening && stuck) {
            stuck = false
            onEvent?.invoke(FridgeDoorEvent.Gave)
        }
        angle = to
        velocity = 0f
        pull = 0f
        seal = if (opening) 0f else 1f
        if (!opening) shut(0f)
    }

    private fun give() {
        stuck = false
        track = 0f
        kick = 1f
        fall = min(fall, .1f)
        onEvent?.invoke(FridgeDoorEvent.Gave)
    }

    private fun shut(speed: Float) {
        if (!stuck) onEvent?.invoke(FridgeDoorEvent.Shut)
        angle = 0f
        velocity = 0f
        stuck = true
        pullSpeed = (speed * .05f).coerceIn(-9f, 0f)
        kick = 0f
        // Shut by a spring with no finger on it, it is not on its way open any more.
        if (drag == null) {
            to = 0f
            heading = false
        }
    }

    private fun sealTarget(): Float {
        val held = drag ?: return if (autoGive) smooth(0f, .15f, autoFor) else 0f
        val reach = ((held.x - held.start) / SealHold).coerceIn(0f, 1f)
        return 1f - (1f - reach) * (1f - reach)
    }

    private fun advance(h: Float) {
        if (backFrom == null) {
            if (stuck) holdSeal(h) else swing(h)
        }
        settleSeal(h)
        settleLight(h)
        settleMist(h)
        settlePage(h)
    }

    private fun holdSeal(h: Float) {
        if (drag == null && autoGive) autoFor += h
        val target = sealTarget()
        if (drag == null && autoGive && autoFor > .17f) {
            autoGive = false
            give()
        }
        if (!autoGive) autoFor = 0f
        val quick = drag != null || autoGive
        val stiffness = if (quick) 42f else 34f
        val damping = if (quick) 1f else .62f
        pullSpeed +=
            (stiffness * stiffness * (target - pull) - 2f * damping * stiffness * pullSpeed) * h
        pull += pullSpeed * h
        if (abs(target - pull) < .001f && abs(pullSpeed) < .01f) {
            pull = target
            pullSpeed = 0f
        }
        angle = max(0f, pull) * 2.4f
        velocity = 0f
    }

    private fun swing(h: Float) {
        val before = angle
        pull *= exp(-h * 16f)
        if (abs(pull) < .001f) pull = 0f
        pullSpeed = 0f
        track = min(1f, track + h / .26f)
        val hold = lerp(9f, 46f, smooth(0f, 1f, track))
        val held = drag
        if (held != null) {
            val closing = held.speed <= 0f || held.want < held.openedFrom
            val suck = if (closing) smooth(2.5f, 10f, held.want) else 1f
            angle += (held.want * suck - angle) * (1f - exp(-h * hold))
            velocity = (angle - before) / max(h, 1e-4f)
            if (suck < .05f && angle < .6f) {
                shut(velocity)
                held.start = held.x
                held.offset = checkNotNull(layout).screenX(held.radius, 0f) - held.x
                held.openedFrom = 0f
            }
        } else if (press != null && !autoGive) {
            velocity *= exp(-h * 16f)
            angle += velocity * h
        } else {
            val opening = to == MaxAngle
            val stiffness = if (opening) OpenSpring else ShutSpring
            velocity += (stiffness * stiffness * (to - angle) - 2f * stiffness * velocity) * h
            if (!opening && angle < SealReach) {
                velocity -= SealSuck * (1f - angle / SealReach) * h
            }
            velocity = velocity.coerceIn(-TopSpeed, TopSpeed)
            angle += velocity * h
            if (opening && abs(to - angle) < .01f && abs(velocity) < .05f) {
                angle = to
                velocity = 0f
            }
        }
        if (!stuck && angle <= 0f) {
            if (drag != null) angle = 0f else shut(velocity)
        }
    }

    private fun settleSeal(h: Float) {
        val goal = if (stuck) 1f else 0f
        seal += (goal - seal) * (1f - exp(-h * (if (stuck) 26f else 15f)))
        if (abs(goal - seal) < .001f) seal = goal
    }

    private fun lightAt(angle: Float): Float =
        smooth(-3f, 40f, angle).pow(.85f) * smooth(0f, 5f, angle)

    private fun settleLight(h: Float) {
        val goal = lightAt(angle)
        val rate = if (reducedMotion) 7f else if (goal > light) 11f else 20f
        light += (goal - light) * (1f - exp(-h * rate))
        if (abs(goal - light) < .0005f) light = goal
    }

    private fun settleMist(h: Float) {
        val goal = if (reducedMotion || stuck) 0f else (.2f + .8f * kick) * smooth(3f, 22f, angle)
        kick *= exp(-h * (if (angle > 30f) .55f else .25f))
        val rate = if (goal > mist) 5f else if (stuck) 2.6f else 1.2f
        mist += (goal - mist) * (1f - exp(-h * rate))
        if (mist < .003f && goal == 0f) mist = 0f
        if (mist > 0f) {
            mistTime += h
            fall = min(1.4f, fall + h * 1.25f)
        } else {
            fall = 0f
        }
    }

    private fun settlePage(h: Float) {
        if (slide == 1f && slideSpeed == 0f) return
        slideSpeed += (PageSpring * PageSpring * (1f - slide) - 2f * PageSpring * slideSpeed) * h
        slide += slideSpeed * h
        if (abs(1f - slide) < .0005f && abs(slideSpeed) < .005f) {
            slide = 1f
            slideSpeed = 0f
        }
    }
}

private fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
