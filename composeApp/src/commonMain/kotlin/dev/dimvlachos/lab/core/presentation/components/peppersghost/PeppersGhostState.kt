package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign

internal enum class GhostStage {
    Photo,
    Turning,
    Ghost,
    Lit,
}

internal enum class GhostEvent {
    Stood,
    Unstood,
    Lit,
    Flat,
}

internal enum class ChairSpot {
    Back,
    Close,
    Room,
}

private const val StillGhost = TiltShare + .012f

private val LightStops = floatArrayOf(0f, StillGhost, .72f, .86f, 1f)

private const val Step = 1f / 120

private const val LongestFrame = .15f

private fun stageOf(p: Float): GhostStage =
    when {
        p < .02f -> GhostStage.Photo
        p >= .97f -> GhostStage.Lit
        p >= TiltShare -> GhostStage.Ghost
        else -> GhostStage.Turning
    }

// A finger on the lift: where it wants the photo, how fast it is going, and the move it stopped.
private data class Lift(
    val target: Float,
    val speed: Float,
    val millis: Long,
    val stopped: Float?,
)

// A back gesture: how far the photo was lifted when it began, and where it was going.
private data class Back(val from: Float, val heading: Float)

// p is the hero's one number: up to TiltShare it tilts the glass, after that it raises the light.
@Stable
internal class PeppersGhostState(initialVelvet: Velvet = Velvet.Moss) {
    var p by mutableFloatStateOf(0f)
        private set

    var glass by mutableFloatStateOf(0f)
        private set

    var place by mutableStateOf(ChairPlace.Home)
        private set

    var wipe by mutableFloatStateOf(1f)
        private set

    var stage by mutableStateOf(GhostStage.Photo)
        private set

    var reducedMotion = false

    var pictured by mutableStateOf(true)

    // A wipe waits until its velvet can be drawn.
    var readyVelvets by mutableStateOf(Velvet.entries.toSet())

    // Metres a second.
    var slideSpeed = 0f
        private set

    private var from by mutableStateOf(initialVelvet)
    private var to by mutableStateOf(initialVelvet)
    private var next by mutableStateOf<Velvet?>(null)
    private var goal by mutableStateOf<Float?>(null)
    private var target by mutableStateOf(ChairPlace.Home)
    private var lift by mutableStateOf<Lift?>(null)
    private var holdingChair by mutableStateOf(false)
    private var back by mutableStateOf<Back?>(null)
    private var speed = 0f

    val velvet: Velvet
        get() = next ?: to

    val lifted: Boolean
        get() = p > 0f || (goal ?: 0f) > 0f || back != null

    val raised: Boolean
        get() = (goal ?: p) > .5f

    val idle: Boolean
        get() {
            val still =
                !pictured ||
                    goal == null &&
                        lift.let { it == null || it.target == p } &&
                        glass == phiOf(p) / 2 &&
                        stage == stageOf(p)
            return still && place == target && (wipe >= 1f || to !in readyVelvets)
        }

    // A brush that has not moved, or is done, shows one velvet. Said so, a pick leaves the scene as
    // it was, and the hero is not drawn again for the same pixels.
    private val shown =
        derivedStateOf(structuralEqualityPolicy()) {
            val one =
                when {
                    wipe <= 0f -> from
                    wipe >= 1f -> to
                    else -> null
                }
            if (one != null) ghostScene(p, glass, place, one, one, 1f)
            else ghostScene(p, glass, place, from, to, wipe)
        }

    fun scene(): GhostScene = shown.value

    fun toggle() = goTo(if (raised) 0f else 1f)

    fun stepLight(up: Boolean) {
        val at = goal ?: p
        val stop =
            if (up) LightStops.firstOrNull { it > at + 1e-3f }
            else LightStops.lastOrNull { it < at - 1e-3f }
        if (stop != null) goTo(stop)
    }

    fun goTo(to: Float) {
        goal = to
        if (reducedMotion && pictured) {
            put(to)
            goal = null
        }
    }

    private fun put(to: Float) {
        p = to
        glass = phiOf(to) / 2
        speed = 0f
    }

    // A move under way stops where it is.
    fun holdLift(millis: Long = 0L): Boolean {
        if (lift != null || holdingChair) return false
        lift = Lift(p, 0f, millis, goal)
        goal = null
        speed = 0f
        return true
    }

    fun dragLift(to: Float, millis: Long) {
        val held = lift ?: return
        val target = to.coerceIn(0f, 1f)
        val seconds = maxOf(8L, millis - held.millis) / 1000f
        val moving = mix(held.speed, (target - held.target) / seconds, min(1f, seconds / .05f))
        lift = held.copy(target = target, speed = moving, millis = millis)
        if (reducedMotion && pictured) put(target)
    }

    fun releaseLift(millis: Long) {
        val held = lift ?: return
        lift = null
        settle(if (millis - held.millis < 90) held.speed else 0f, held.target)
    }

    fun tapLift() {
        val held = lift ?: return
        lift = null
        goal = held.stopped
        toggle()
    }

    // Let go: a flick carries on, a small lift falls back, a ghost stays a ghost, and the lamp
    // stays where it was put.
    private fun settle(flick: Float, at: Float) =
        goTo(
            when {
                flick > 1.5f -> 1f
                flick < -1.5f -> 0f
                at < .24f -> 0f
                at < TiltShare + .05f -> StillGhost
                at > .90f -> 1f
                else -> at
            },
        )

    val chairSolid: Boolean
        get() = lampOf(p) > .3f

    fun holdChair(): Boolean {
        if (!chairSolid || lift != null || holdingChair) return false
        holdingChair = true
        return true
    }

    fun dragChair(to: ChairPlace) = moveChair(to)

    fun releaseChair(): ChairSpot {
        holdingChair = false
        return when {
            target.z > 3.6f -> ChairSpot.Back
            target.z < 2.85f -> ChairSpot.Close
            else -> ChairSpot.Room
        }
    }

    fun nudge(x: Float, z: Float) = moveChair(boundChair(target.x + x, target.z + z))

    private fun moveChair(to: ChairPlace) {
        target = to
        if (reducedMotion) place = to
    }

    fun cancelDrag() {
        holdingChair = false
        val held = lift ?: return
        lift = null
        settle(0f, held.target)
    }

    fun backProgress(progress: Float) {
        val started = back ?: Back(p, goal ?: p).also { back = it }
        goal = null
        val at = started.from * (1 - progress.coerceIn(0f, 1f))
        lift = Lift(at, 0f, 0L, null)
        if (reducedMotion) put(at)
    }

    fun backCompleted() = endBack(0f)

    fun backCancelled() {
        back?.let { endBack(it.heading) }
    }

    private fun endBack(at: Float) {
        back = null
        lift = null
        goTo(at)
    }

    fun pick(velvet: Velvet) {
        if (velvet == this.velvet) return
        if (wipe >= 1f) brush(velvet) else next = velvet
    }

    private fun brush(velvet: Velvet) {
        from = to
        to = velvet
        wipe = if (reducedMotion && velvet in readyVelvets) 1f else 0f
        next = null
    }

    fun advance(seconds: Float, onEvent: (GhostEvent) -> Unit) {
        var left = seconds.coerceIn(0f, LongestFrame)
        var slid = 0f
        var time = 0f
        do {
            val h = min(left, Step)
            if (h > 0f) {
                if (pictured) turn(h, onEvent)
                slid += slide(h)
                brushOn(h)
                time += h
            }
            left -= h
        } while (left > 1e-6f)
        slideSpeed = if (time > 0f) slid / time else 0f
    }

    private fun turn(h: Float, onEvent: (GhostEvent) -> Unit) {
        val held = lift
        val heading = goal
        if (reducedMotion) {
            val at = held?.target ?: heading
            if (at != null) put(at)
            if (held == null) goal = null
        } else if (held != null) {
            val before = p
            p += (held.target - p) * (1 - exp(-h * 26))
            if (abs(held.target - p) < 1e-4f) p = held.target
            speed = mix(speed, (p - before) / h, .3f)
        } else if (heading != null) {
            // Speed eases in and out, and a change of mind turns round without a jump.
            val left = heading - p
            val wanted = sign(left) * min(.62f, .035f + abs(left) * 2.1f)
            speed += (wanted - speed) * (1 - exp(-h * 6))
            p += speed * h
            if (abs(heading - p) < .0015f || (heading - p) * left < 0) {
                p = heading
                speed = 0f
                goal = null
            }
        }
        p = p.coerceIn(0f, 1f)
        follow(h)
        arrive(onEvent)
    }

    // The glass follows the photo at half its angle, a beat behind, so the reflection leans while
    // things move.
    private fun follow(h: Float) {
        val half = phiOf(p) / 2
        val eased = glass + (half - glass) * (1 - exp(-h * 13))
        val held = eased.coerceIn(maxOf(0f, half - .16f), min(half * 2, half + .10f))
        glass = if (abs(held - half) < 1e-4f) half else held
    }

    private fun arrive(onEvent: (GhostEvent) -> Unit) {
        val now = stageOf(p)
        val was = stage
        if (now == was) return
        stage = now
        when {
            now == GhostStage.Ghost && was < GhostStage.Ghost -> onEvent(GhostEvent.Stood)
            now == GhostStage.Turning && was == GhostStage.Ghost -> onEvent(GhostEvent.Unstood)
            now == GhostStage.Lit -> onEvent(GhostEvent.Lit)
            now == GhostStage.Photo -> {
                target = ChairPlace.Home
                place = ChairPlace.Home
                onEvent(GhostEvent.Flat)
            }
        }
    }

    private fun slide(h: Float): Float {
        val old = place
        if (old == target) return 0f
        val k = 1 - exp(-h * 20)
        var x = old.x + (target.x - old.x) * k
        var z = old.z + (target.z - old.z) * k
        if (hypot(target.x - x, target.z - z) < 4e-4f) {
            x = target.x
            z = target.z
        }
        place = ChairPlace(x, z)
        return hypot(x - old.x, z - old.z)
    }

    private fun brushOn(h: Float) {
        if (wipe >= 1f || to !in readyVelvets) return
        val queued = next
        wipe = if (reducedMotion) 1f else min(1f, wipe + h * if (queued != null) 4f else 1.25f)
        if (wipe >= 1f && queued != null) brush(queued)
    }
}
