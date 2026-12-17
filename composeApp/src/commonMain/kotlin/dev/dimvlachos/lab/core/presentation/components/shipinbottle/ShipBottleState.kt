package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

internal enum class ShipPhase {
    Article,
    Folding,
    InBottle,
    Raising,
    Saved,
    Removing,
}

internal enum class ShipEvent {
    Fold,
    Tink,
    Creak,
    Cork,
    Pop,
}

internal enum class ShipSay {
    Idle,
    Bottled,
    Saved,
    Removed,
    Cancelled,
}

@Stable
internal class ShipBottleState {
    var t = 0f
        private set

    var velocity = 0f
        private set

    var goal = 0f
        private set

    var dragTo: Float? = null
        private set

    var wasSaved = false
        private set

    var hintAlpha = 0f
        private set

    var glintAt = -1e9f
        private set

    var simNow = 0f
        private set

    var scrollFrom = 0f
        private set

    var scrollT0 = 0f
        private set

    var reducedMotion = false

    var onEvent: ((ShipEvent) -> Unit)? = null

    var readScroll: () -> Float = { 0f }

    var said by mutableStateOf(ShipSay.Idle)
        private set

    var version by mutableIntStateOf(0)
        private set

    var frame by mutableIntStateOf(0)
        private set

    private class Press(
        val id: Long,
        val x: Float,
        val y: Float,
        val scripted: Boolean,
    ) {
        var dragging = false
        var p = 0f
    }

    private var press: Press? = null

    private var touched = false

    private var asked = false

    val pressId: Long?
        get() = press?.id

    val dragging: Boolean
        get() = dragTo != null

    val saved: Boolean
        get() = goal == TE && t == TE

    val bottled: Boolean
        get() = t >= TW + RAISE

    val hintShown: Boolean
        get() = hintAlpha > 0f

    val tagShown: Boolean
        get() = (goal == TW && t >= TW - 1e-6f && t < TW + RAISE) || dragging

    val phase: ShipPhase
        get() =
            when {
                goal == 0f && t == 0f -> ShipPhase.Article
                goal == 0f -> ShipPhase.Removing
                saved -> ShipPhase.Saved
                goal == TW && t == TW && !dragging -> ShipPhase.InBottle
                t >= TW -> ShipPhase.Raising
                else -> ShipPhase.Folding
            }

    val moving: Boolean
        get() =
            t != goal ||
                dragging ||
                (t >= FOLD_START && t < TW + 1.4f) ||
                simNow - glintAt < GLINT_SECONDS + .05f ||
                hintAlpha > 0f

    fun tapPill(scripted: Boolean = false) {
        if (!scripted) touched = true
        // A pending thread pull dies with the cancel; otherwise its release would overwrite the
        // goal.
        if (press != null) {
            press = null
            dragTo = null
        }
        setGoal(
            when {
                goal > 0f -> 0f
                reducedMotion || t > TW + 1e-6f -> TE
                else -> TW
            },
        )
    }

    fun pull() {
        if (goal == TW && t >= TW - 1e-6f) setGoal(TE)
    }

    fun tapBottle(scripted: Boolean = false) {
        if (!scripted) touched = true
        if (goal == TW && t >= TW - 1e-6f) pull()
        else if (t == TE) {
            glintAt = simNow
            onEvent?.invoke(ShipEvent.Tink)
            frame++
        }
    }

    fun pressDown(x: Float, y: Float, id: Long = 0L, scripted: Boolean = false): Boolean {
        if (!(goal == TW && t >= TW - 1e-6f && t <= TW + .02f)) return false
        if (!scripted) touched = true
        press = Press(id, x, y, scripted)
        return true
    }

    fun pressMove(x: Float, y: Float, scripted: Boolean = false) {
        val p = press ?: return
        if (p.scripted != scripted) return
        val dx = x - p.x
        val dy = y - p.y
        val amount = -dx * .85f + dy * .45f
        if (!p.dragging && hypot(dx, dy) > 6f) {
            p.dragging = true
            dragTo = t
        }
        if (p.dragging) {
            p.p = ((amount - 4f) / 72f).coerceIn(0f, 1f)
            dragTo = TW + p.p * RAISE
            frame++
        }
    }

    fun pressUp(scripted: Boolean = false) {
        val p = press ?: return
        if (p.scripted != scripted) return
        press = null
        if (p.dragging) {
            dragTo = null
            setGoal(if (p.p > PULL_SETTLE) TE else TW)
        } else pull()
    }

    fun pressCancel(scripted: Boolean = false) {
        val p = press ?: return
        if (p.scripted != scripted) return
        press = null
        if (p.dragging) {
            dragTo = null
            setGoal(if (p.p > PULL_SETTLE) TE else TW)
        }
    }

    fun stopScript() = pressCancel(scripted = true)

    // The script's own end resets; a touch since the last reset means the user took over.
    fun resetUnlessTouched() {
        if (!touched) reset()
    }

    fun reset() {
        t = 0f
        velocity = 0f
        dragTo = null
        goal = 0f
        press = null
        hintAlpha = 0f
        glintAt = -1e9f
        scrollFrom = 0f
        scrollT0 = 0f
        wasSaved = false
        touched = false
        asked = false
        said = ShipSay.Idle
        version++
        frame++
    }

    fun scrollTarget(): Float? {
        if (goal <= 0f || t >= CARD_END + .1f || t <= scrollT0) return null
        val k = ease(smooth(scrollT0, max(scrollT0 + .05f, .8f), t))
        return scrollFrom + (0f - scrollFrom) * k
    }

    fun step(dt: Float) {
        var left = dt
        while (left > 1e-6f) {
            val h = min(left, 1f / 120f)
            simNow += h
            stepOnce(h)
            left -= h
        }
        frame++
    }

    private fun stepOnce(h: Float) {
        val prev = t
        val to = dragTo
        if (to != null) {
            // Sparse touch samples would step T; a short spring turns them into one continuous
            // pull.
            val next = t + (to - t) * (1f - exp(-h / DRAG_SPRING))
            velocity = (next - t) / h
            t = next
        } else if (t != goal) {
            // Accelerate toward the cruise rate and brake into the goal, so a turnaround or a
            // release never jumps in speed.
            val d = goal - t
            val dir = sign(d)
            val cruise = dir * (if (dir > 0) RATE_OPEN else RATE_CLOSE)
            val excess = abs(velocity) - RATE_CLOSE
            if (sign(velocity) == -dir && excess > 0f) {
                // A flick's speed against the new goal fades as the drag's own spring would, so
                // the ship coasts about as far as the finger went and no further.
                velocity = sign(velocity) * (RATE_CLOSE + excess * exp(-h / DRAG_SPRING))
            }
            velocity += (cruise - velocity).coerceIn(-ACCEL * h, ACCEL * h)
            val vmax = sqrt(2f * ACCEL * abs(d)) + .02f
            if (abs(velocity) > vmax && sign(velocity) == dir) {
                // Brakes as hard as it must to stop at the goal, so a fast release slows over
                // several frames instead of dropping to the braking curve at once.
                val brake = velocity * velocity / (2f * abs(d)) * h
                velocity = dir * max(vmax, abs(velocity) - brake)
            }
            val next = t + velocity * h
            if ((dir > 0 && next >= goal) || (dir < 0 && next <= goal) || abs(d) < 1e-4f) {
                t = goal
                velocity = 0f
                arrived()
            } else t = next
        } else velocity = 0f
        crossings(prev, t)
        val waiting = goal == TW && abs(t - TW) < 1e-6f && !dragging
        hintAlpha += ((if (waiting) 1f else 0f) - hintAlpha) * min(1f, h * 3.5f)
        if (hintAlpha < .002f) hintAlpha = 0f
        val tag = tagShown
        if (tag != lastTag) {
            lastTag = tag
            version++
        }
        val b = bottled
        if (b != lastBottled) {
            lastBottled = b
            version++
        }
        val hint = hintShown
        if (hint != lastHint) {
            lastHint = hint
            version++
        }
    }

    private var lastTag = false
    private var lastBottled = false
    private var lastHint = false

    private fun crossings(prev: Float, now: Float) {
        val up = now > prev
        val emit = onEvent ?: return
        if (up && prev < 2.2f && now >= 2.2f) emit(ShipEvent.Fold)
        if (up && prev < 3.85f && now >= 3.85f) emit(ShipEvent.Tink)
        val foldNow = 1f - ease(smooth(TW, TW + RAISE, now))
        val foldPrev = 1f - ease(smooth(TW, TW + RAISE, prev))
        for (f in CREAKS) if (foldPrev > f && foldNow <= f) emit(ShipEvent.Creak)
        if (up && prev < CORK_END - .05f && now >= CORK_END - .05f) emit(ShipEvent.Cork)
        if (!up && prev > CORK_START + .2f && now <= CORK_START + .2f) emit(ShipEvent.Pop)
        if (!up && prev > 3.9f && now <= 3.9f) emit(ShipEvent.Tink)
    }

    private fun arrived() {
        when {
            goal == TW -> say(ShipSay.Bottled)
            goal == TE -> {
                wasSaved = true
                say(ShipSay.Saved)
            }
            asked -> say(if (wasSaved) ShipSay.Removed else ShipSay.Cancelled)
        }
        version++
    }

    private fun say(k: ShipSay) {
        if (k != said) said = k
    }

    private fun setGoal(g: Float) {
        if (g > 0f && goal == 0f && t < CARD_END) {
            scrollFrom = readScroll()
            scrollT0 = t
        }
        if (g > 0f && goal == 0f) wasSaved = false
        if (g > 0f) asked = true
        goal = g
        if (reducedMotion) {
            t = g
            velocity = 0f
            arrived()
        }
        version++
        frame++
    }

    internal companion object {
        const val TW = 4.3f
        const val RAISE = 1.2f
        const val TE = TW + 2.3f
        const val RATE_OPEN = 1f
        const val RATE_CLOSE = 1.6f
        const val ACCEL = 7f
        const val PULL_SETTLE = .4f
        const val DRAG_SPRING = .045f
        const val CARD_END = .9f
        const val FOLD_START = 2.15f
        const val CORK_START = TW + 1f
        const val CORK_END = TW + 1.6f
        const val GLINT_SECONDS = .9f
        private val CREAKS = floatArrayOf(.66f, .33f, .02f)

        fun ease(t: Float) = if (t < .5f) 2f * t * t else 1f - (-2f * t + 2f).let { it * it } / 2f

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
