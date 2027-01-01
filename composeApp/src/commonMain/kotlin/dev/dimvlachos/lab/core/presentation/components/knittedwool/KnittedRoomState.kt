package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

internal enum class KnitSound {
    Press,
    Needles,
    Wave,
}

// Only a new scene is said aloud: it changes controls other than the one in hand.
internal data class KnitNews(val scene: KnitScene, val degrees: Int, val percent: Int)

internal data class RoomReading(
    val degrees: Int,
    val percent: Int,
    val music: Boolean,
    val fireplace: Boolean,
)

private const val LongestFrame = .1f
private const val LongestStep = 1f / 60f
private const val FirstRepeat = 480f
private const val NextRepeat = 300f
private const val Moved = 9f
private const val Strayed = 34f
private const val PastEdge = 12f
private const val ThumbGrip = 26f
private const val Lean = .34f

private class Spring(var at: Float, private val speed: Float) {
    private var velocity = 0f

    fun step(to: Float, h: Float, atOnce: Boolean): Boolean {
        if (at == to && velocity == 0f) return false
        if (atOnce || abs(to - at) < .0005f && abs(velocity) < .005f) {
            at = to
            velocity = 0f
        } else {
            velocity += (speed * speed * (to - at) - 2 * speed * .92f * velocity) * h
            at += velocity * h
        }
        return true
    }

    fun snap(to: Float) {
        at = to
        velocity = 0f
    }
}

private class Press(
    val pointer: Long,
    val target: KnitTarget,
    val x: Float,
    val y: Float,
    var toX: Float,
    var toY: Float,
) {
    var unread = false
    var moved = false
    var swiped = false
    var nextRepeat = 0f
    var repeated = false
    var thumbOffset = 0f
    var slidFrom: Float? = null
    var lastX = Float.NaN
}

internal class KnittedRoomState(var onSound: (KnitSound) -> Unit = {}) {
    private var settings = openingSettings()
    private val current: RoomSettings
        get() = settings[scene.ordinal]

    var scene by mutableStateOf(KnitScene.Day)
        private set

    // A state each, so that a drag composes only what shows the value it changes.
    var degrees by mutableIntStateOf(settings[0].degrees)
        private set

    var percent by mutableIntStateOf(percentOf(settings[0]))
        private set

    var music by mutableStateOf(settings[0].music)
        private set

    var fireplace by mutableStateOf(settings[0].fireplace)
        private set

    val reading: RoomReading
        get() = RoomReading(degrees, percent, music, fireplace)

    var news by mutableStateOf<KnitNews?>(null)
        private set

    var frame by mutableIntStateOf(0)
        private set

    private var awake by mutableStateOf(false)
    val idle: Boolean
        get() = !awake

    var reducedMotion = false

    var layout: KnitLayout? = null
        private set

    var stitches: KnitStitches? = null
        private set

    var cloth: KnitCloth? = null
        private set

    private val knobs = floatArrayOf(1f, 0f)
    private val knobSprings = listOf(Spring(1f, 19f), Spring(0f, 19f))
    private val thumbSpring = Spring(settings[0].lamps, 30f)
    private val patchSpring = Spring(0f, 13f)
    private var want = IntArray(0)
    private val lift = KnitStart { column, row ->
        val layout = this.layout
        if (!reducedMotion && layout != null) {
            cloth?.bump(
                (column + .5f) * layout.stitchWidth,
                (row + .5f) * layout.stitchHeight,
                .5f,
            )
        }
    }
    private var press: Press? = null
    private var time = 0f
    private var leanToX = 0f
    private var leanToY = 0f

    val thumbPosition: Float
        get() = thumbSpring.at

    val patchPosition: Float
        get() = patchSpring.at

    fun knobPosition(switch: Int): Float = knobSprings[switch].at

    var lightShiftX = 0f
        private set

    var lightShiftY = 0f
        private set

    fun arrange(layout: KnitLayout) {
        cancel()
        this.layout = layout
        want = IntArray(layout.columns * layout.rows)
        paint(layout)
        stitches = KnitStitches(layout, want)
        cloth = KnitCloth(layout.width, layout.height)
        thumbSpring.snap(current.lamps)
        patchSpring.snap(scene.ordinal.toFloat())
        knobSprings.forEachIndexed { i, spring -> spring.snap(knobs[i]) }
        lightShiftX = 0f
        lightShiftY = 0f
        awake = false
        frame++
    }

    fun reset() {
        cancel()
        settings = openingSettings()
        scene = KnitScene.Day
        knobs[0] = if (current.music) 1f else 0f
        knobs[1] = if (current.fireplace) 1f else 0f
        knobSprings.forEachIndexed { i, spring -> spring.snap(knobs[i]) }
        thumbSpring.snap(current.lamps)
        read()
        news = null
        layout?.let { knit(delayOf = wave(it.columns / 2f, it.rows.toFloat(), pace = .01f)) }
        wake()
    }

    fun press(x: Float, y: Float, pointer: Long = 0): Boolean {
        val layout = layout ?: return false
        if (press != null) return false
        val target = layout.targetAt(x, y)
        val next = Press(pointer, target, x, y, x, y)
        press = next
        if (target == KnitTarget.Raise || target == KnitTarget.Lower) {
            next.nextRepeat = time + FirstRepeat
        }
        cloth?.press(
            x,
            y,
            when (target) {
                KnitTarget.Lamps -> .25f
                KnitTarget.Wool -> 1f
                else -> .55f
            },
        )
        if (target == KnitTarget.Lamps) {
            val off = x - (layout.thumbColumn(current.lamps) + .5f) * layout.stitchWidth
            if (abs(off) < ThumbGrip) next.thumbOffset = off else lampsTo(lampsAt(x), tapped = true)
        }
        onSound(KnitSound.Press)
        wake()
        return true
    }

    fun move(x: Float, y: Float, pointer: Long = 0) {
        val press = press?.takeIf { it.pointer == pointer } ?: return
        press.toX = x
        press.toY = y
        press.unread = true
        if (hypot(x - press.x, y - press.y) > Moved) press.moved = true
        if (abs(x - press.x) > Moved) press.swiped = true
        awake = true
    }

    // A finger can move several times in a frame, and knitting at each of them made frames late.
    private fun follow() {
        val layout = layout ?: return
        val press = press?.takeIf { it.unread } ?: return
        press.unread = false
        val x = press.toX
        val y = press.toY
        cloth?.drag(x, y)
        leanToX = ((x - press.x) / layout.width).coerceIn(-1f, 1f) * Lean
        leanToY = ((y - press.y) / layout.height).coerceIn(-1f, 1f) * Lean
        when (press.target) {
            KnitTarget.Lamps -> {
                if (x != press.lastX) lampsTo(lampsAt(x - press.thumbOffset), tapped = false)
                press.lastX = x
            }
            KnitTarget.Music,
            KnitTarget.Fireplace -> slide(press, x)
            else -> Unit
        }
        wake()
    }

    fun release(x: Float, y: Float, pointer: Long = 0) {
        if (press?.pointer != pointer) return
        move(x, y, pointer)
        end(cancelled = false)
    }

    fun cancel(pointer: Long? = null) {
        if (pointer != null && press?.pointer != pointer) return
        end(cancelled = true)
    }

    fun raise() = heatBy(1)

    fun lower() = heatBy(-1)

    fun setLamps(value: Float) {
        lampsTo(value, tapped = true)
    }

    fun flip(target: KnitTarget) {
        val i = switchOf(target)
        switchTo(i, !isOn(i), slid = false)
    }

    fun choose(to: KnitScene, fromX: Float? = null, fromY: Float? = null) {
        if (to == scene) return
        scene = to
        knobs[0] = if (current.music) 1f else 0f
        knobs[1] = if (current.fireplace) 1f else 0f
        read()
        layout?.let { layout ->
            val patch = layout.target(KnitTarget.entries[KnitTarget.Day.ordinal + to.ordinal])
            val column = (fromX ?: (patch.left + patch.width / 2)) / layout.stitchWidth
            val row = (fromY ?: (patch.top + patch.height / 2)) / layout.stitchHeight
            knit(delayOf = wave(column, row, pace = .017f))
        }
        news = KnitNews(to, current.degrees, percent)
        wake()
    }

    fun step(seconds: Float) {
        if (!awake) return
        follow()
        var left = seconds.coerceIn(0f, LongestFrame)
        while (left > 1e-6f) {
            val h = left.coerceAtMost(LongestStep)
            advance(h)
            left -= h
        }
        frame++
    }

    private fun advance(h: Float) {
        time += h * 1000
        val held = press
        if (held != null && held.nextRepeat > 0f && !held.moved && time >= held.nextRepeat) {
            held.nextRepeat = time + NextRepeat
            held.repeated = true
            heatBy(if (held.target == KnitTarget.Raise) 1 else -1)
        }
        stitches?.step(h, lift)
        cloth?.step(h, reducedMotion)
        var busy = thumbSpring.step(current.lamps, h, reducedMotion)
        busy = patchSpring.step(scene.ordinal.toFloat(), h, reducedMotion) || busy
        for (i in 0..1) busy = knobSprings[i].step(knobs[i], h, reducedMotion) || busy
        val towards = 1 - exp(-h * 6)
        if (abs(leanToX - lightShiftX) > .0008f) {
            lightShiftX += (leanToX - lightShiftX) * towards
            busy = true
        }
        if (abs(leanToY - lightShiftY) > .0008f) {
            lightShiftY += (leanToY - lightShiftY) * towards
            busy = true
        }
        awake = busy || press != null || stitches?.moving == true || cloth?.calm == false
    }

    private fun end(cancelled: Boolean) {
        follow()
        val ended = press ?: return
        press = null
        cloth?.release()
        leanToX = 0f
        leanToY = 0f
        wake()
        val slidFrom = ended.slidFrom
        if (slidFrom != null) {
            val i = switchOf(ended.target)
            val on = if (cancelled) slidFrom > .5f else knobs[i] > .5f
            switchTo(i, on, slid = true, silent = cancelled)
            return
        }
        if (cancelled || ended.target == KnitTarget.Wool) return
        val rect = layout?.target(ended.target) ?: return
        val x = ended.toX
        val y = ended.toY
        val off =
            x < rect.left - PastEdge ||
                x > rect.right + PastEdge ||
                y < rect.top - PastEdge ||
                y > rect.bottom + PastEdge ||
                hypot(x - ended.x, y - ended.y) > Strayed
        if (off) return
        when (ended.target) {
            KnitTarget.Raise -> if (!ended.repeated) heatBy(1)
            KnitTarget.Lower -> if (!ended.repeated) heatBy(-1)
            KnitTarget.Music,
            KnitTarget.Fireplace -> flip(ended.target)
            KnitTarget.Day -> choose(KnitScene.Day, ended.x, ended.y)
            KnitTarget.Evening -> choose(KnitScene.Evening, ended.x, ended.y)
            KnitTarget.Night -> choose(KnitScene.Night, ended.x, ended.y)
            KnitTarget.Lamps,
            KnitTarget.Wool -> Unit
        }
    }

    private fun heatBy(by: Int) {
        val degrees = (current.degrees + by).coerceIn(LowestDegrees, HighestDegrees)
        if (degrees == current.degrees) return
        current.degrees = degrees
        news = null
        read()
        layout?.let { layout ->
            val column = layout.digits.column
            val foot = layout.digits.row + 15
            knit { c, r ->
                (foot - r) * .019f + (if (r and 1 == 1) c - column else 22 - (c - column)) * .009f
            }
        }
        wake()
    }

    private fun lampsAt(x: Float): Float {
        val layout = layout ?: return current.lamps
        return (x / layout.stitchWidth - .5f - layout.slider.column - 2) / (layout.slider.width - 5)
    }

    private fun lampsTo(value: Float, tapped: Boolean) {
        val lamps = value.coerceIn(0f, 1f)
        val from = layout?.thumbColumn(current.lamps) ?: 0f
        current.lamps = lamps
        news = null
        read()
        layout?.let { layout ->
            val middle = layout.slider.row + 3
            paintSlider(layout, scene, lamps, want)
            knitWant(within = layout.slider) { c, r ->
                if (tapped) abs(c - from) * .009f + abs(r - middle) * .008f
                else abs(r - middle) * .007f
            }
        }
        wake()
    }

    private fun isOn(switch: Int): Boolean = if (switch == 0) current.music else current.fireplace

    private fun setOn(switch: Int, on: Boolean) {
        if (on != isOn(switch)) news = null
        if (switch == 0) current.music = on else current.fireplace = on
        read()
    }

    private fun slide(press: Press, x: Float) {
        val layout = layout ?: return
        if (press.slidFrom == null && !press.swiped) return
        val i = switchOf(press.target)
        val from = press.slidFrom ?: knobs[i].also { press.slidFrom = it }
        val track = layout.switches[i].track
        val knob =
            (from + (x - press.x) / ((track.width - 6) * layout.stitchWidth)).coerceIn(0f, 1f)
        if (knob == knobs[i]) return
        knobs[i] = knob
        if (knob > .6f) setOn(i, true) else if (knob < .4f) setOn(i, false)
        knit { _, r -> abs(r - track.row - 3) * .007f }
    }

    private fun switchTo(switch: Int, on: Boolean, slid: Boolean, silent: Boolean = false) {
        setOn(switch, on)
        knobs[switch] = if (on) 1f else 0f
        layout?.let { layout ->
            val at = layout.switches[switch]
            val track = at.track
            knit(silent) { c, r ->
                (if (on) c - at.iconColumn else track.column + track.width - c) *
                    (if (slid) .008f else .013f) + abs(r - track.row - 3) * .01f
            }
        }
        wake()
    }

    private fun switchOf(target: KnitTarget): Int = if (target == KnitTarget.Music) 0 else 1

    private fun paint(layout: KnitLayout) {
        paintRoom(layout, scene, current, knobs[0], knobs[1], want)
    }

    private fun knit(silent: Boolean = false, delayOf: KnitDelay) {
        val layout = layout ?: return
        paint(layout)
        knitWant(silent = silent, delayOf = delayOf)
    }

    private fun knitWant(within: KnitBox? = null, silent: Boolean = false, delayOf: KnitDelay) {
        val wait = delayOf.takeUnless { reducedMotion }
        val differing = stitches?.knit(want, wait, within) ?: return
        if (silent || differing <= 3) return
        onSound(if (differing > 900) KnitSound.Wave else KnitSound.Needles)
    }

    private fun wave(column: Float, row: Float, pace: Float) = KnitDelay { c, r ->
        hypot(c - column, (r - row) * KnitAspect) * pace + (c * 7 + r * 13) % 5 * .006f
    }

    private fun openingSettings() =
        listOf(
            RoomSettings(68, .35f, music = true, fireplace = false),
            RoomSettings(71, .6f, music = true, fireplace = true),
            RoomSettings(64, .1f, music = false, fireplace = false),
        )

    private fun wake() {
        awake = true
        frame++
    }

    private fun read() {
        degrees = current.degrees
        percent = percentOf(current)
        music = current.music
        fireplace = current.fireplace
    }

    private fun percentOf(settings: RoomSettings) = (settings.lamps * 100).roundToInt()
}
