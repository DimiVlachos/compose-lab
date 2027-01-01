@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

internal const val TeaSteps = 43
internal const val TeaRim = 58f
internal const val TeaMaxHits = 4
internal const val TeaMaxRings = 6

private const val Tick = 1f / 120f
private const val LongestFrame = .1f
private const val LongestLiquidStep = 1f / 24f

private const val BagFromEdge = 74f
private const val BagRest = 76f
private const val BagMiddle = 44f
private const val BagFoot = 76f
private const val BagDrip = 78f
private const val BagReach = 44f
private const val BagTouchTop = 4f
private const val BagTouchBelow = 52f

private const val LemonFromBag = 92f
private const val LemonReach = 42f
private const val LemonAbove = 12f
private const val LemonBelow = 58f
private const val LemonTip = 41f

private const val DeadPull = 10f
private const val LongestPull = 400f
private const val PortraitTaken = 204f
private const val WideTaken = 162f

private const val Slop = 6f
private const val HoldAfter = .24f
private const val SqueezeDropEvery = .46f
private const val LightenPerSecond = 11f
private const val DripAfter = .62f
private const val MaxDrops = 4
private const val Fall = 1500f
private const val DipSeconds = 1.05f
private const val RingSeconds = 2.6f
private const val HitSeconds = .16f
private const val HintSeconds = .45f

private val Spots =
    floatArrayOf(.40f, .46f, .66f, .74f, .18f, .80f, .80f, .40f, .48f, .62f, .24f, .34f)

internal enum class TeaMode {
    Steep,
    Lemon,
}

internal enum class TeaHint {
    Pull,
    LetGo,
    Clear,
}

internal enum class TeaSound {
    Dip,
    Squeeze,
    Drop,
    Drip,
}

internal class TeaPlace(
    val width: Float,
    val height: Float,
    val wide: Boolean,
    val anchor: Float,
    val rest: Float,
    val range: Float,
) {
    val lemonX: Float
        get() = anchor - LemonFromBag
}

// [end] is what the system holds at the stage's end, such as a side navigation bar.
internal fun teaPlace(width: Float, height: Float, end: Float = 0f): TeaPlace {
    val wide = isWideStage(width.dp, height.dp)
    val taken = if (wide) WideTaken else PortraitTaken
    val range = (min(height - taken, LongestPull) - DeadPull).coerceAtLeast(1f)
    return TeaPlace(width, height, wide, width - end - BagFromEdge, BagRest, range)
}

internal fun teaKelvin(step: Int): Int = 6500 - step * 100

internal inline fun smooth(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal class TeaInput {
    var time = 0f
    var dt = 0f
    var strength = 0f
    var bagX = 0f
    var bagY = 0f
    var bagSpeedX = 0f
    var bagSpeedY = 0f
    var stir = 0f
    var emit = 0f
    var mode = TeaMode.Steep
    var quiet = 0f
    var wipe = false
    var dark = false
    var hitCount = 0
    val hitX = FloatArray(TeaMaxHits)
    val hitY = FloatArray(TeaMaxHits)
    val hitLemon = BooleanArray(TeaMaxHits)
    var ringCount = 0
    val ringX = FloatArray(TeaMaxRings)
    val ringY = FloatArray(TeaMaxRings)
    val ringAge = FloatArray(TeaMaxRings)
    val ringReach = FloatArray(TeaMaxRings)
}

@Stable
internal class TeaDrop(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val amber: Boolean,
    delay: Float,
    val onLand: (() -> Unit)?,
) {
    val duration: Float = sqrt(2f * max(20f, y1 - y0) / Fall)

    var time by mutableFloatStateOf(-delay)
}

private class Ripple(val x: Float, val y: Float, val amber: Boolean) {
    var age = 0f
    var hit = HitSeconds
}

private class Pull(
    val pointer: Long,
    val fromX: Float,
    val startX: Float,
    val startY: Float,
    var target: Float,
    val base: Float,
) {
    var moved = false
}

private class Press(val pointer: Long) {
    var time = 0f
    var held = false
    var nextDrop = 0f
    var lightening = false
    var warmth = 0f
}

private class Dip(val from: Float) {
    var time = 0f
}

@Stable
internal class TeaSteepState {
    var reducedMotion = false

    var onSound: ((TeaSound) -> Unit)? = null

    var place: TeaPlace? by mutableStateOf(null)
        private set

    var warmth by mutableIntStateOf(0)
        private set

    var tagWarmth by mutableIntStateOf(0)
        private set

    var announced: Int? by mutableStateOf(null)
        private set

    var hint by mutableStateOf(TeaHint.Pull)
        private set

    var hintBefore by mutableStateOf(TeaHint.Pull)
        private set

    var hintRoll by mutableFloatStateOf(1f)
        private set

    var awake by mutableStateOf(false)
        private set

    // Bumped by every input, to wake a sleeping loop.
    var wake by mutableIntStateOf(0)
        private set

    var time by mutableFloatStateOf(3f)
        private set

    var depth by mutableFloatStateOf(0f)
        private set

    var depthSpeed by mutableFloatStateOf(0f)
        private set

    var sway by mutableFloatStateOf(0f)
        private set

    var swaySpeed by mutableFloatStateOf(0f)
        private set

    var tagSwell by mutableFloatStateOf(0f)
        private set

    var wetness by mutableFloatStateOf(0f)
        private set

    var lemonArrival by mutableFloatStateOf(0f)
        private set

    var pinch by mutableFloatStateOf(0f)
        private set

    val lemonOffered: Boolean by derivedStateOf { lemonArrival > .5f && warmth > 0 }

    private val falling = mutableStateListOf<TeaDrop>()
    val drops: List<TeaDrop>
        get() = falling

    private var pull: Pull? by mutableStateOf(null)
    val held: Boolean
        get() = pull != null

    private var press: Press? = null
    private val gripped: Boolean
        get() = pull != null || press != null

    private var dip: Dip? = null
    private val ripples = ArrayList<Ripple>(TeaMaxRings)

    private var startWarmth = 0
    private var shown = 0f
    private var swayTo = 0f
    private var pinchSpeed = 0f
    private var autoPinch = 0f
    private var emit = 0f
    private var mode = TeaMode.Steep
    private var token = 0
    private var spot = 0
    private var dripIn = 0f
    private var dripToken = 0

    private var quiet = 0f
    private var due = 0f
    private var wipe by mutableStateOf(true)
    private var before by mutableFloatStateOf(0f)

    val strength: Float
        get() = warmth.toFloat() / TeaSteps

    val evenStrength: Float
        get() = if (awake && wipe) before else strength

    val settled: Boolean
        get() =
            !awake &&
                pull == null &&
                press == null &&
                dip == null &&
                dripIn <= 0f &&
                falling.isEmpty() &&
                ripples.isEmpty() &&
                depth == 0f &&
                depthSpeed == 0f &&
                sway == 0f &&
                swaySpeed == 0f &&
                autoPinch <= 0f &&
                pinch == 0f &&
                pinchSpeed == 0f &&
                shown == warmth.toFloat() &&
                tagSwell == 0f &&
                lemonArrival == (if (lemonWanted()) 1f else 0f) &&
                wetness == (if (warmth > 0) 1f else 0f) &&
                hintRoll == 1f &&
                hint == wantedHint()

    fun size(width: Float, height: Float, end: Float = 0f) {
        val old = place
        val new = teaPlace(width, height, end)
        if (old != null && old.width == width && old.height == height && old.anchor == new.anchor) {
            return
        }
        cancel()
        place = new
        before = strength
        wipe = true
        wake++
    }

    fun down(x: Float, y: Float, pointer: Long): Boolean {
        val place = place ?: return false
        if (gripped) return false
        if (
            lemonArrival > .4f &&
                abs(x - place.lemonX) < LemonReach &&
                y > TeaRim - LemonAbove &&
                y < TeaRim + LemonBelow
        ) {
            press = Press(pointer)
            onSound?.invoke(TeaSound.Squeeze)
            wake++
            return true
        }
        val middle = place.rest + depth + BagMiddle
        if (
            abs(x - place.anchor - sway) >= BagReach ||
                y <= BagTouchTop ||
                y >= middle + BagTouchBelow
        ) {
            return false
        }
        dip = null
        token++
        startWarmth = warmth
        pull = Pull(pointer, x - sway, x, y, depth, if (depth > 1f) depth else 0f)
        wake++
        return true
    }

    fun move(x: Float, y: Float, pointer: Long) {
        val place = place ?: return
        val held = pull
        if (held == null || held.pointer != pointer) return
        if (!held.moved && hypot(x - held.startX, y - held.startY) > Slop) {
            held.moved = true
            if (held.base < 40f) onSound?.invoke(TeaSound.Dip)
        }
        if (!held.moved) return
        val deepest = place.height - place.rest - BagFoot
        held.target = min(pullTo(y - held.startY, place.range) + held.base, deepest)
        val across = x - held.fromX
        swayTo = sign(across) * 30f * (1f - exp(-abs(across) / 60f))
        wake++
    }

    fun release(pointer: Long, cancelled: Boolean = false) {
        val held = pull
        if (held != null && held.pointer == pointer) {
            pull = null
            swayTo = 0f
            if (!held.moved && !cancelled) {
                dunk()
            } else {
                announce()
                if (held.target > 20f && !reducedMotion) drip()
            }
            wake++
        }
        val squeezed = press
        if (squeezed != null && squeezed.pointer == pointer) {
            press = null
            if (!squeezed.held && !cancelled) squeezeLemon() else announce()
            wake++
        }
    }

    fun cancel() {
        pull?.let { release(it.pointer, cancelled = true) }
        press?.let { release(it.pointer, cancelled = true) }
    }

    fun dunk() {
        if (gripped) return
        token++
        startWarmth = warmth
        dip = if (reducedMotion) null else Dip(depth)
        if (warmth < TeaSteps) {
            mode = TeaMode.Steep
            turnTo(warmth + 5)
        }
        announce()
        onSound?.invoke(TeaSound.Dip)
        wake++
    }

    fun squeezeLemon() {
        val place = place ?: return
        if (gripped || warmth == 0) return
        val mine = ++token
        dip = null
        autoPinch = .42f
        wake++
        if (reducedMotion) {
            lightenTo(0)
            announce()
            return
        }
        for (i in 0..2) {
            val clear =
                if (i > 0) {
                    null
                } else {
                    {
                        if (mine == token) {
                            lightenTo(0)
                            announce()
                        }
                    }
                }
            squeezeDrop(place, i, .10f + i * .15f, clear)
        }
    }

    fun changeWarmth(by: Int) {
        if (gripped) return
        token++
        startWarmth = TeaSteps
        mode = TeaMode.Steep
        turnTo(warmth + by)
        announce()
        // Tints evenly: nobody wants to wait for a current 43 times.
        quiet = 3f
        wake++
    }

    fun reset() {
        token++
        pull = null
        press = null
        dip = null
        dripIn = 0f
        falling.clear()
        ripples.clear()
        warmth = 0
        tagWarmth = 0
        shown = 0f
        startWarmth = 0
        depth = 0f
        depthSpeed = 0f
        sway = 0f
        swaySpeed = 0f
        swayTo = 0f
        pinch = 0f
        pinchSpeed = 0f
        autoPinch = 0f
        lemonArrival = 0f
        wetness = 0f
        tagSwell = 0f
        mode = TeaMode.Steep
        emit = 0f
        quiet = 0f
        due = 0f
        awake = false
        wipe = true
        before = 0f
        announced = null
        hint = TeaHint.Pull
        hintBefore = TeaHint.Pull
        hintRoll = 1f
        wake++
    }

    fun step(seconds: Float) {
        val place = place ?: return
        val frame = seconds.coerceIn(0f, LongestFrame)
        var left = frame
        while (left > 1e-6f) {
            val h = min(left, Tick)
            advance(h, place)
            left -= h
        }
        val wanted = wantedHint()
        if (wanted != hint && hintRoll >= 1f) {
            hintBefore = hint
            hint = wanted
            hintRoll = if (reducedMotion) 1f else 0f
        }
        if (awake) due = min(due + frame, LongestLiquidStep)
    }

    fun take(input: TeaInput): Boolean {
        val place = place ?: return false
        if (!awake || due <= 0f) return false
        val dt = due
        due = 0f
        // A finger still drawing tea out of the bag holds the settling off.
        if (pull == null || emit <= .31f) quiet += dt
        input.time = time
        input.dt = dt
        input.strength = if (wipe) before else strength
        input.bagX = place.anchor + sway
        input.bagY = place.rest + depth + BagMiddle
        input.bagSpeedX = swaySpeed
        input.bagSpeedY = depthSpeed.coerceIn(-700f, 700f)
        input.stir = if (reducedMotion) 0f else smooth(2f, 24f, depth)
        input.emit = emit
        input.mode = mode
        input.quiet = if (reducedMotion) 1f else smooth(2.4f, 4.2f, quiet)
        input.wipe = wipe
        fillRipples(input)
        wipe = false
        if (quiet > 6.5f && ripples.isEmpty()) awake = false
        return true
    }

    private fun fillRipples(input: TeaInput) {
        var hits = 0
        var rings = 0
        if (!reducedMotion) {
            for (i in ripples.indices) {
                val ripple = ripples[i]
                input.ringX[rings] = ripple.x
                input.ringY[rings] = ripple.y
                input.ringAge[rings] = ripple.age
                input.ringReach[rings] = if (ripple.amber) 74f else 190f
                rings++
                if (ripple.hit > 0f && hits < TeaMaxHits) {
                    input.hitX[hits] = ripple.x
                    input.hitY[hits] = ripple.y
                    input.hitLemon[hits] = !ripple.amber
                    hits++
                }
            }
        }
        input.hitCount = hits
        input.ringCount = rings
    }

    private fun advance(h: Float, place: TeaPlace) {
        ripen(h, place)
        time += h
        moveDepth(h, place)
        moveSway(h)
        holdLemon(h, place)
        movePinch(h)
        moveLemon(h)
        wet(h)
        pour()
        count(h)
        drop(h)
        ripple(h)
        if (hintRoll < 1f) hintRoll = min(1f, hintRoll + h / HintSeconds)
    }

    private fun drip() {
        dripIn = DripAfter
        dripToken = token
    }

    private fun ripen(h: Float, place: TeaPlace) {
        if (dripIn <= 0f) return
        dripIn -= h
        if (dripIn > 0f || dripToken != token || pull != null) return
        val x = place.anchor + sway
        val y = place.rest + depth + BagDrip
        spill(0f, x, y, x, min(place.height * .74f, y + 130f), amber = true, onLand = null)
    }

    private fun spill(
        delay: Float,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        amber: Boolean,
        onLand: (() -> Unit)?,
    ) {
        if (falling.size >= MaxDrops) {
            onLand?.invoke()
            return
        }
        falling.add(TeaDrop(x0, y0, x1, y1, amber, delay, onLand))
    }

    private fun squeezeDrop(place: TeaPlace, at: Int, delay: Float, onLand: (() -> Unit)?) {
        spill(
            delay,
            place.lemonX,
            TeaRim + LemonTip,
            Spots[at * 2] * place.width,
            Spots[at * 2 + 1] * place.height,
            amber = false,
            onLand = onLand,
        )
    }

    private fun land(x: Float, y: Float, amber: Boolean) {
        if (ripples.size >= TeaMaxRings) ripples.removeAt(0)
        ripples.add(Ripple(x, y, amber))
        if (!awake) before = strength
        stirTea()
        onSound?.invoke(if (amber) TeaSound.Drip else TeaSound.Drop)
    }

    private fun stirTea() {
        if (!awake) {
            awake = true
            wipe = true
            due = 0f
        }
        quiet = 0f
    }

    private fun turnTo(step: Int) {
        val next = step.coerceIn(0, TeaSteps)
        if (next == warmth) return
        if (!awake) before = strength
        stirTea()
        warmth = next
    }

    private fun lightenTo(step: Int) {
        mode = TeaMode.Lemon
        turnTo(step)
    }

    private fun announce() {
        announced = warmth
    }

    // One pull is measured from the strength the tea already has, so a second one only adds to it.
    private fun pullTo(distance: Float, range: Float): Float {
        val over = max(0f, distance - DeadPull - range)
        val step =
            (startWarmth + max(0f, distance - DeadPull) / (range / TeaSteps))
                .roundToInt()
                .coerceIn(0, TeaSteps)
        if (step != warmth) {
            mode = TeaMode.Steep
            turnTo(step)
        }
        return if (distance < 0f) {
            -sqrt(-distance) * 1.1f
        } else {
            distance - over + sqrt(over) * 2.2f
        }
    }

    private fun moveDepth(h: Float, place: TeaPlace) {
        val from = depth
        val held = pull
        val dipping = dip
        if (held != null) {
            depth += (held.target - depth) * (1f - exp(-h * 42f))
            depthSpeed = (depth - from) / h
        } else if (dipping != null) {
            dipping.time += h
            val p = (dipping.time / DipSeconds).coerceIn(0f, 1f)
            // A Float's pi is past the half turn, and a power of the negative sine there is NaN.
            val swing = max(0f, sin(PI.toFloat() * p.pow(.85f)))
            depth = dipping.from * (1f - smooth(0f, .4f, p)) + 74f * swing.pow(1.6f)
            depthSpeed = (depth - from) / h
            if (p >= 1f) {
                dip = null
                drip()
            }
        } else if (reducedMotion) {
            depth += -depth * (1f - exp(-h * 14f))
            depthSpeed = 0f
            if (abs(depth) < .04f) depth = 0f
        } else {
            val w = 6.2f
            var speed = min(depthSpeed, 500f)
            speed = max(speed + (-w * w * depth - 1.72f * w * speed) * h, -1150f)
            var next = depth + speed * h
            if (abs(next) < .04f && abs(speed) < .5f) {
                next = 0f
                speed = 0f
            }
            depth = next
            depthSpeed = speed
        }
    }

    private fun moveSway(h: Float) {
        val held = pull != null
        val stiffness = if (held) 260f else min(81f, 2600f / (30f + max(0f, depth)))
        val damping = if (held) 26f else 1.3f
        var speed = swaySpeed + (stiffness * (swayTo - sway) - damping * swaySpeed) * h
        var next = sway + speed * h
        // Under a pixel of swing is left: the prototype's finer limit keeps frames coming for 10 s.
        if (reducedMotion || !held && abs(next) < .2f && abs(speed) < 1.8f) {
            next = 0f
            speed = 0f
        }
        sway = next
        swaySpeed = speed
    }

    private fun holdLemon(h: Float, place: TeaPlace) {
        val squeezed = press ?: return
        squeezed.time += h
        if (squeezed.time <= HoldAfter) return
        if (!squeezed.held) {
            squeezed.held = true
            squeezed.warmth = warmth.toFloat()
            token++
        }
        if (warmth == 0) return
        squeezed.nextDrop -= h
        if (squeezed.nextDrop <= 0f) {
            squeezed.nextDrop = SqueezeDropEvery
            val at = spot++ % (Spots.size / 2)
            if (reducedMotion) {
                squeezed.lightening = true
            } else {
                squeezeDrop(place, at, 0f) { squeezed.lightening = true }
            }
        }
        if (squeezed.lightening) {
            squeezed.warmth -= h * LightenPerSecond
            lightenTo(squeezed.warmth.roundToInt())
        }
    }

    private fun movePinch(h: Float) {
        if (autoPinch > 0f) autoPinch -= h
        val squeezed = press
        val target =
            when {
                squeezed != null -> min(1f, .72f + squeezed.time)
                autoPinch > 0f -> 1f
                else -> 0f
            }
        var speed = pinchSpeed + (300f * (target - pinch) - 26f * pinchSpeed) * h
        var next = pinch + speed * h
        if (target == 0f && abs(next) < .002f && abs(speed) < .02f) {
            next = 0f
            speed = 0f
        }
        pinch = next
        pinchSpeed = speed
    }

    private fun lemonWanted(): Boolean =
        press != null ||
            autoPinch > 0f ||
            warmth > 0 && (pull == null && dip == null || lemonArrival > .9f) ||
            lemonArrival > .5f && falling.any { !it.amber }

    private fun moveLemon(h: Float) {
        val goal = if (lemonWanted()) 1f else 0f
        lemonArrival += (goal - lemonArrival).coerceIn(-h / .55f, h / .65f)
    }

    private fun wet(h: Float) {
        val under = smooth(6f, 30f, depth)
        val goal = if (under > 0f || warmth > 0) 1f else 0f
        val next = wetness + (goal - wetness) * (1f - exp(-h * (if (under > 0f) 4.5f else .8f)))
        wetness = if (abs(goal - next) < .003f) goal else next
    }

    private fun pour() {
        val under = smooth(6f, 30f, depth)
        val growing = mode == TeaMode.Steep && warmth > startWarmth
        emit =
            if (reducedMotion || !growing) {
                0f
            } else if (pull != null || dip != null) {
                under *
                    (.30f + abs(depthSpeed) / 260f).coerceIn(0f, 1f) *
                    exp(-max(0f, quiet - .2f) * .55f)
            } else {
                under * .25f * (-depthSpeed / 300f).coerceIn(0f, 1f)
            }
    }

    private fun count(h: Float) {
        val dragged = pull?.moved == true
        shown += (warmth - shown) * (if (dragged) 1f else 1f - exp(-h * 9f))
        if (abs(warmth - shown) < .3f) shown = warmth.toFloat()
        tagWarmth = shown.roundToInt()
        val goal = if (dragged) 1f else 0f
        val next = tagSwell + (goal - tagSwell) * (1f - exp(-h * 9f))
        tagSwell = if (abs(goal - next) < .002f) goal else next
    }

    private fun drop(h: Float) {
        for (i in falling.lastIndex downTo 0) {
            val drop = falling[i]
            drop.time += h
            if (drop.time < drop.duration) continue
            falling.removeAt(i)
            land(drop.x1, drop.y1, drop.amber)
            drop.onLand?.invoke()
        }
    }

    private fun ripple(h: Float) {
        for (i in ripples.lastIndex downTo 0) {
            val ripple = ripples[i]
            ripple.age += h
            ripple.hit -= h
            if (ripple.age > RingSeconds) ripples.removeAt(i)
        }
    }

    private fun wantedHint(): TeaHint =
        when {
            pull?.moved == true -> TeaHint.LetGo
            warmth > 0 -> TeaHint.Clear
            else -> TeaHint.Pull
        }
}
