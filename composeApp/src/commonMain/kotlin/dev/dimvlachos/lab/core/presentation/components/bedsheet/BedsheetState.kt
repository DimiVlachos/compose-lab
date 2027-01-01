package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal enum class SheetEnd {
    Shut,
    Open,
}

internal enum class SheetRelease {
    Tap,
    Drag,
    None,
}

private const val Inset = 8f
private const val Widest = 640f

private const val Tail = 70f

internal class SheetPlace(
    val width: Float,
    val height: Float,
    val cuff: Float,
    val open: Float,
    val shut: Float,
) {
    val sheetWidth: Float
        get() = widthOn(width)

    val left: Float
        get() = (width - sheetWidth) / 2

    val length: Float
        get() = height - open + Tail

    override fun equals(other: Any?): Boolean =
        other is SheetPlace &&
            width == other.width &&
            height == other.height &&
            cuff == other.cuff &&
            open == other.open &&
            shut == other.shut

    override fun hashCode(): Int = listOf(width, height, cuff, open, shut).hashCode()

    companion object {
        fun widthOn(width: Float): Float = min(width - 2 * Inset, Widest)
    }
}

internal const val SheetSlop = 5f
private const val Fling = 350f
private const val Fresh = 90L
// One length of step whatever the frame rate, or the same throw would fall differently.
private const val Step = 1.0 / 240
private const val LongestFrame = .05f
private const val TapUp = -1900f
private const val TapDown = 250f
private const val BackReach = .3f

// Pointers are in dp on the stage, their times in milliseconds.
@Stable
internal class BedsheetState(var reducedMotion: Boolean = false) {
    private class Touch(val x: Float, val y: Float, val offset: Float)

    private class Drag(val offset: Float, var y: Float, var time: Long, val from: SheetEnd) {
        var speed = 0f
    }

    private var placed: SheetPlace? = null
    private var woven: BedsheetCloth? = null
    private var touch: Touch? = null
    private var drag: Drag? = null
    private var backing = false
    private var hemTo = 0f
    private var smoothed = 0f
    private var clock = 0f
    private var owed = 0.0
    private var atY = 0f
    private var atZ = 0f
    private var wasY = 0f
    private var wasZ = 0f
    private var bandTo = Float.NaN
    private var dentTo = 0f

    val place: SheetPlace
        get() = checkNotNull(placed)

    val isPlaced: Boolean
        get() = placed != null

    val cloth: BedsheetCloth
        get() = checkNotNull(woven)

    var end by mutableStateOf(SheetEnd.Shut)
        private set

    var moving by mutableStateOf(false)
        private set

    var awake by mutableStateOf(false)
        private set

    var dragging by mutableStateOf(false)
        private set

    var frame by mutableIntStateOf(0)
        private set

    var hemY = 0f
        private set

    var hemV = 0f
        private set

    var hemZ = 0f
        private set

    var air = 0f
        private set

    var fingerX = 0f
        private set

    var band = Float.NaN
        private set

    var dent = 0f
        private set

    var dentU = 0f
        private set

    var dentV = 0f
        private set

    val hemSeen: Float
        get() = seenY(hemY, hemZ, place.height / 2)

    fun placeOn(width: Float, height: Float): SheetPlace? = placed?.takeIf {
        it.width == width && it.height == height
    }

    fun place(place: SheetPlace) {
        if (place == placed) return
        placed = place
        woven = BedsheetCloth(place)
        touch = null
        letGo()
        backing = false
        band = Float.NaN
        bandTo = Float.NaN
        dent = 0f
        dentTo = 0f
        fingerX = place.width / 2
        lay(at(end))
    }

    fun down(x: Float, y: Float, time: Long) {
        touch = Touch(x, y, y - hemSeen)
        fingerX = x
    }

    fun move(x: Float, y: Float, time: Long) {
        val press = touch
        if (press != null && drag == null && abs(y - press.y) > SheetSlop) grab(press, y, time)
        val held = drag ?: return
        val dt = max(6L, time - held.time) / 1000f
        held.speed += ((y - held.y) / dt - held.speed) * min(1f, dt / .035f)
        held.y = y
        held.time = time
        fingerX = x

        var to = y - held.offset
        val open = place.open
        if (to < open) to = open - 46f * (1f - exp(-(open - to) / 120f))
        pullTo(min(to, place.shut + 26f))
    }

    fun up(time: Long): SheetRelease {
        dentTo = 0f
        val press = touch
        touch = null
        val held = drag
        if (held == null) {
            wakeDent()
            return if (press != null) SheetRelease.Tap else SheetRelease.None
        }
        letGo()
        val speed = held.speedAt(time)
        val to =
            when {
                speed < -Fling -> SheetEnd.Open
                speed > Fling -> SheetEnd.Shut
                hemTo < (place.open + place.shut) / 2 -> SheetEnd.Open
                else -> SheetEnd.Shut
            }
        go(to, thrown(speed))
        return SheetRelease.Drag
    }

    fun cancel(time: Long) {
        dentTo = 0f
        touch = null
        val held = drag
        if (held == null) {
            wakeDent()
            return
        }
        letGo()
        go(held.from, thrown(held.speedAt(time)))
    }

    fun tapHem() {
        fingerX = place.width / 2
        if (end == SheetEnd.Open) go(SheetEnd.Shut, TapDown) else go(SheetEnd.Open, TapUp)
    }

    fun close() = go(SheetEnd.Shut)

    fun step(to: SheetEnd) {
        end = to
        touch = null
        letGo()
        backing = false
        if (placed != null) lay(at(to))
    }

    fun back(progress: Float) {
        if (end != SheetEnd.Open || drag != null) return
        backing = true
        pullTo(place.open + (place.shut - place.open) * BackReach * progress)
        if (!reducedMotion) wake()
    }

    fun cancelBack() {
        if (!backing) return
        backing = false
        go(SheetEnd.Open)
    }

    fun completeBack() {
        backing = false
        go(SheetEnd.Shut)
    }

    fun bandTo(middle: Float) {
        if (middle == bandTo) return
        bandTo = middle
        if (band.isNaN() || reducedMotion) {
            band = middle
            frame++
        } else {
            awake = true
        }
    }

    fun shiftBand(middle: Float) {
        if (band.isNaN()) return bandTo(middle)
        if (middle == bandTo) return
        band += middle - bandTo
        bandTo = middle
        frame++
    }

    fun press(u: Float, v: Float) {
        if (reducedMotion) return
        dentU = u
        dentV = v
        dentTo = 1f
        awake = true
    }

    fun release() {
        dentTo = 0f
        wakeDent()
    }

    fun lieDown() {
        band = bandTo
        dent = 0f
        dentTo = 0f
        step(end)
    }

    fun advance(seconds: Float): Boolean {
        val dt = seconds.coerceIn(0f, LongestFrame)
        if (placed == null || dt == 0f) return awake
        val easing = ease(dt)
        if (moving) {
            fly(dt.toDouble())
            frame++
        }
        awake = moving || easing
        return awake
    }

    private fun ease(dt: Float): Boolean {
        val bandLeft = !band.isNaN() && band != bandTo
        if (!bandLeft && dent == dentTo) return false
        if (bandLeft) band += (bandTo - band) * (1f - exp(-dt * 14f))
        dent += (dentTo - dent) * (1f - exp(-dt * if (dentTo > 0f) 30f else 11f))
        val bandStill = !bandLeft || abs(bandTo - band) < .1f
        val dentStill = abs(dentTo - dent) < .004f
        if (bandLeft && bandStill) band = bandTo
        if (dentStill) dent = dentTo
        frame++
        return !bandStill || !dentStill
    }

    private fun fly(dt: Double) {
        owed += dt
        val steps = floor(owed / Step + 1e-3).toInt()
        owed -= steps * Step
        repeat(steps) {
            if (it == steps - 1) {
                cloth.keep()
                wasY = atY
                wasZ = atZ
            }
            substep(Step.toFloat())
        }
        val settled =
            drag == null &&
                !backing &&
                air == 0f &&
                abs(atY - hemTo) < .15f &&
                abs(hemV) < 2f &&
                cloth.farthest(atY) < .35f
        if (settled) {
            lay(hemTo)
        } else {
            val along = (owed / Step).toFloat().coerceIn(0f, 1f)
            cloth.show(along)
            hemY = wasY + (atY - wasY) * along
            hemZ = wasZ + (atZ - wasZ) * along
        }
    }

    private fun substep(h: Float) {
        clock += h
        val shut = place.shut
        val was = atY
        val to = underY(hemTo, atZ, place.height / 2)
        if (drag != null || backing) {
            atY += (to - atY) * (1f - exp(-h * 48f))
            smoothed += ((atY - was) / h - smoothed) * (1f - exp(-h * 40f))
            hemV = smoothed
        } else {
            val w = if (end == SheetEnd.Open) 13.5f else 12f
            hemV += ((to - atY) * w * w - 2f * w * hemV) * h
            atY += hemV * h
            smoothed = hemV
        }
        // Only a fast way up, low on the stage, traps air under the cloth.
        val up = (-hemV).coerceIn(0f, 2600f)
        if (up > 420f) {
            val low = smooth(shut, shut - 130f, atY)
            air += min(1f, (up - 420f) / 700f) * 12f * (1.08f - air) * low * h
        }
        val leak = BedsheetBillow.Leak * sqrt(air) + .25f + max(0f, hemV) / 420f
        air = max(0f, air - leak * h)
        val rise =
            (up / 2000f).coerceIn(0f, 1f) * 44f + air * 26f + (hemV / 1500f).coerceIn(0f, 1f) * 16f
        atZ += (rise - atZ) * (1f - exp(-h * 15f))
        if (atZ < .02f) atZ = 0f
        cloth.step(h, atY, hemV, atZ, air, fingerX, clock)
    }

    private fun grab(press: Touch, y: Float, time: Long) {
        val slop = if (y > press.y) SheetSlop else -SheetSlop
        drag = Drag(press.offset + slop, press.y, time, end)
        dragging = true
        touch = null
        backing = false
        dentTo = 0f
        smoothed = hemV
        if (!reducedMotion) wake()
    }

    private fun letGo() {
        drag = null
        dragging = false
    }

    private fun Drag.speedAt(now: Long) = if (now - time < Fresh) speed else 0f

    private fun thrown(speed: Float) = (if (speed != 0f) speed else hemV).coerceIn(-3600f, 3000f)

    private fun pullTo(y: Float) {
        hemTo = y
        if (reducedMotion) lay(y)
    }

    private fun go(to: SheetEnd, speed: Float? = null) {
        end = to
        hemTo = at(to)
        if (speed != null) hemV = speed
        if (reducedMotion) lay(hemTo) else wake()
    }

    private fun at(end: SheetEnd) = if (end == SheetEnd.Open) place.open else place.shut

    private fun lay(y: Float) {
        hemY = y
        atY = y
        wasY = y
        hemTo = y
        hemV = 0f
        hemZ = 0f
        atZ = 0f
        wasZ = 0f
        owed = 0.0
        air = 0f
        smoothed = 0f
        cloth.lay(y)
        moving = false
        awake = dent != dentTo || (!band.isNaN() && band != bandTo)
        frame++
    }

    private fun wake() {
        moving = true
        awake = true
    }

    private fun wakeDent() {
        if (dent != dentTo) awake = true
    }
}
