package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal enum class GlassStage {
    InPhoto,
    Glass,
    Gone,
}

internal enum class GlassHint {
    Circle,
    CircleMore,
    Pour,
    Under,
    PullDown,
    Miss,
    Saved,
}

internal sealed interface GlassEvent {
    data class Drained(val thing: GlassObject) : GlassEvent

    data class Coloured(val thing: GlassObject) : GlassEvent

    data class Landed(val things: List<GlassObject>) : GlassEvent

    data class Restored(val things: List<GlassObject>) : GlassEvent

    data object Missed : GlassEvent

    data object Saved : GlassEvent
}

internal const val OilRest = .085f
internal const val OilOff = -.045f

private const val Step = 1f / 120f
private const val Spring = 4.1f
private const val Slop = 7f

// Pointers are in dp from the photo's top left corner; size() says how large the photo is.
@Stable
internal class VanishingGlassState(var reducedMotion: Boolean = false) : GlassScene {
    private class Thing {
        var colour = 0f
        var glass = false
        var batch = 0
        var fade = 0f
    }

    private class Press(
        val pointer: Long,
        val x: Float,
        val y: Float,
        val oil: Boolean,
        val time: Long,
    )

    private class Loop(val pointer: Long, val points: MutableList<Float>)

    // A back gesture under way, and where the oil and the colours were when it began.
    private class Back(val oil: Float, val colours: List<Float>) {
        var progress = 0f
    }

    private class Drag(val pointer: Long, val from: Float, var time: Long) {
        var speed = 0f
        var last = 0f
        var to = Float.NaN
    }

    private val things = List(GlassObject.entries.size) { Thing() }
    private var shapes: List<ObjectShape> = emptyList()

    private var oil = OilOff
    private var speed = 0f
    private var goal = OilOff
    private var ripple = 0f
    private var moved = 0f
    private var press: Press? = null
    private var circle: Loop? = null
    private var drag: Drag? = null
    private var back: Back? = null
    private var turning: GlassMorph? = null
    private var batches = 0
    private var undoing = false
    private var saved = false
    private var missFor = 0f
    private var landed = false
    private var grip = 0f
    private var width = 0f
    private var height = 0f

    var onEvent: ((GlassEvent) -> Unit)? = null

    var images by mutableStateOf<VanishingGlassImages?>(null)
        private set

    // Where the oil is heading, from off and rest to full.
    var target by mutableFloatStateOf(OilOff)
        private set

    // Bumped with every change to what is drawn: drawing reads it.
    var frame by mutableIntStateOf(0)
        private set

    // Bumped as the finger's circle grows, apart from [frame]: the photo under it has not changed.
    var ink by mutableIntStateOf(0)
        private set

    // Bumped by every touch and button, to wake a sleeping loop.
    var wake by mutableIntStateOf(0)
        private set

    var ready by mutableStateOf(false)
        private set

    var hint by mutableStateOf(GlassHint.Circle)
        private set

    var canUndo by mutableStateOf(false)
        private set

    var canSave by mutableStateOf(false)
        private set

    var isSaved by mutableStateOf(false)
        private set

    // Whether a back gesture takes the glass away rather than leaving: glass stands and the oil is
    // not yet over it.
    var takesBack by mutableStateOf(false)
        private set

    private val stages = List(GlassObject.entries.size) { mutableStateOf(GlassStage.InPhoto) }

    fun stage(i: Int): GlassStage = stages[i].value

    fun load(shapes: List<ObjectShape>) {
        this.shapes = shapes
        ready = true
        publish()
    }

    fun show(images: VanishingGlassImages) {
        this.images = images
        load(images.shapes)
    }

    // A preview draws one frame, so it is put there before it.
    fun pose(colours: List<Float>, level: Float) {
        things.forEachIndexed { i, thing ->
            thing.glass = colours[i] > 0f
            thing.colour = colours[i]
        }
        oil = level
        goal = if (anyUp()) level else OilOff
        grip = if (anyUp()) 1f else 0f
        publish()
    }

    val photoWidth: Float
        get() = width

    val photoHeight: Float
        get() = height

    // Where the photo's corner is in the editor, in dp: a tour's finger is drawn there.
    var photoAt = Offset.Zero

    // Everything as the photo was taken: no glass, nothing removed, no oil.
    val asShot: Boolean
        get() =
            oil <= OilOff + .001f && things.all { !it.glass && it.colour == 0f && it.fade == 0f }

    // Back to that, over time: the oil drains and the colours return.
    fun restore() {
        cancelAll()
        for (thing in things) {
            thing.glass = false
            thing.batch = 0
        }
        goal = OilOff
        undoing = false
        saved = false
        landed = false
        missFor = 0f
        changed()
    }

    fun size(width: Float, height: Float) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        cancelAll()
    }

    override val level: Float
        get() = oil

    override val swell: Float
        get() = ripple

    override val time: Float
        get() = moved

    override val tint: Float
        get() = oilTint(oil)

    override fun colour(i: Int): Float {
        val c = things[i].colour
        val eased = smoothstep(0f, 1f, c)
        return eased + (c - eased) * .35f
    }

    override fun gone(i: Int): Float = smoothstep(0f, 1f, things[i].fade)

    override fun sub(i: Int): Float =
        if (shapes.isEmpty()) 1f else shadowGone(shapes[i].box, oil, gone(i))

    fun rawColour(i: Int): Float = things[i].colour

    fun isGlass(i: Int): Boolean = things[i].glass

    fun isGone(i: Int): Boolean = things[i].batch > 0

    // The line under a circling finger, u, v, u, v, ...
    val loop: List<Float>
        get() = circle?.points.orEmpty()

    val morph: GlassMorph?
        get() = turning

    val dragging: Boolean
        get() = drag != null

    val gripShown: Float
        get() = smoothstep(0f, 1f, grip) * smoothstep(-.03f, .05f, oil)

    val flow: Float
        get() = if (oil > 0f) min(.05f, abs(speed) * .055f) / .05f else 0f

    // A finger or a back gesture held still leaves nothing to draw, so the loop can sleep under it.
    val settled: Boolean
        get() {
            val held = drag
            val oilRests =
                when {
                    held != null -> held.to.isNaN() || oil == held.to
                    press?.oil == true || back != null -> true
                    else -> oil == goal
                }
            val standing = up()
            return oilRests &&
                speed == 0f &&
                ripple == 0f &&
                turning == null &&
                missFor <= 0f &&
                !(undoing && standing.isNotEmpty() && held == null) &&
                grip == (if (standing.isNotEmpty()) 1f else 0f) &&
                things.indices.all { i ->
                    val thing = things[i]
                    (back != null && i in standing ||
                        thing.colour == (if (thing.glass) 1f else 0f)) &&
                        thing.fade == (if (thing.batch > 0) 1f else 0f)
                }
        }

    // Glass that still stands: turned, and not yet gone for good.
    private fun up(): List<Int> =
        things.indices.filter { things[it].glass && things[it].batch == 0 }

    private fun anyUp(): Boolean = things.any { it.glass && it.batch == 0 }

    private val full: Boolean
        get() = goal == 1f && oil > .97f

    private fun removed(): List<Int> =
        things.indices.filter { things[it].batch > 0 || things[it].glass && full }

    fun step(seconds: Float) {
        var left = seconds
        while (left > 1e-6f) {
            val h = min(left, Step)
            advance(h)
            left -= h
        }
        publish()
    }

    private fun advance(h: Float) {
        val gesture = back
        things.forEachIndexed { i, thing ->
            if (gesture == null || i !in up()) {
                thing.colour =
                    (thing.colour + (if (thing.glass) h else -h) / 1.35f).coerceIn(0f, 1f)
            }
            thing.fade = (thing.fade + (if (thing.batch > 0) h else -h) / .6f).coerceIn(0f, 1f)
        }
        val before = oil
        val held = drag
        val caught = press?.oil == true
        if (gesture != null) {
            speed = 0f
        } else if (held != null) {
            val to = if (held.to.isNaN()) oil else held.to
            oil += (to - oil) * (1 - exp(-h * 38))
            if (abs(to - oil) < .0002f) oil = to
            speed = (oil - before) / max(h, 1e-4f)
        } else if (caught) {
            speed *= exp(-h * 20)
            if (abs(speed) < .0005f) speed = 0f
            oil += speed * h
        } else {
            speed += (Spring * Spring * (goal - oil) - 2 * Spring * speed) * h
            speed = speed.coerceIn(-1.5f, 1.5f)
            oil += speed * h
            if (abs(goal - oil) < .0008f && abs(speed) < .004f) {
                oil = goal
                speed = 0f
            }
            if (oil > 1f) {
                oil = 1f
                speed = 0f
            }
        }
        val swelling = min(.0075f, abs(speed) * .012f)
        ripple += (swelling - ripple) * (1 - exp(-h * (if (abs(speed) > .05f) 6f else 1.6f)))
        if (ripple < .00006f) ripple = 0f else moved += h
        if (reducedMotion) land()
        if (goal == 1f && oil > .985f && !landed && drag == null && anyUp()) {
            landed = true
            onEvent?.invoke(GlassEvent.Landed(up().map { GlassObject.entries[it] }))
        }
        if (undoing && anyUp() && drag == null && oil < OilRest + .03f) {
            undoing = false
            up().forEach { toColour(it) }
        }
        turning?.let {
            it.progress += h / it.seconds
            if (it.progress >= 1f) turning = null
        }
        if (missFor > 0f) missFor -= h
        val wanted = if (anyUp()) 1f else 0f
        grip += (wanted - grip).coerceIn(-h / .3f, h / .3f)
    }

    // With less motion everything is where it is going at once.
    private fun land() {
        things.forEachIndexed { i, thing ->
            if (back == null || i !in up()) thing.colour = if (thing.glass) 1f else 0f
            thing.fade = if (thing.batch > 0) 1f else 0f
        }
        if (drag == null && back == null) {
            oil = goal
            speed = 0f
        }
        ripple = 0f
        turning = null
        grip = if (anyUp()) 1f else 0f
    }

    private fun publish() {
        target = goal
        hint = hintNow()
        canUndo = things.any { it.glass }
        val gone = removed()
        isSaved = saved
        canSave = gone.isNotEmpty() && !saved && up().all { it in gone }
        takesBack = ready && anyUp() && !full
        for (i in things.indices) {
            stages[i].value =
                when {
                    !things[i].glass -> GlassStage.InPhoto
                    i in gone -> GlassStage.Gone
                    else -> GlassStage.Glass
                }
        }
        frame++
    }

    private fun changed() {
        if (reducedMotion) land()
        publish()
        wake++
    }

    private fun hintNow(): GlassHint =
        when {
            missFor > 0f -> GlassHint.Miss
            saved -> GlassHint.Saved
            !anyUp() -> if (things.any { it.batch > 0 }) GlassHint.CircleMore else GlassHint.Circle
            goal == 1f && drag == null -> GlassHint.PullDown
            oil < OilRest + .03f && drag == null -> GlassHint.Pour
            else -> GlassHint.Under
        }

    private fun toGlass(i: Int) {
        val thing = things[i]
        if (thing.glass) return
        undoing = false
        // The oil is over the top and the finished photo is clean, so what is gone can stay gone
        // and a new pour starts below.
        if (anyUp() && full) finishPour()
        thing.glass = true
        thing.batch = 0
        saved = false
        if (goal < OilRest) goal = OilRest
        onEvent?.invoke(GlassEvent.Drained(GlassObject.entries[i]))
    }

    private fun finishPour() {
        batches++
        for (i in up()) {
            things[i].batch = batches
            things[i].fade = 1f
        }
        oil = OilOff
        goal = OilOff
        speed = 0f
    }

    private fun toColour(i: Int) {
        val thing = things[i]
        if (!thing.glass) return
        thing.glass = false
        thing.batch = 0
        saved = false
        onEvent?.invoke(GlassEvent.Coloured(GlassObject.entries[i]))
        if (!anyUp()) goal = OilOff
    }

    private fun aim(full: Boolean) {
        if (!anyUp()) return
        goal = if (full) 1f else OilRest
        landed = false
        if (!full) saved = false
    }

    fun colourBack(i: Int) {
        if (!ready) return
        toColour(i)
        changed()
    }

    fun turnToGlass(i: Int) {
        if (!ready) return
        toGlass(i)
        changed()
    }

    fun pour(full: Boolean) {
        aim(full)
        changed()
    }

    // Colour, glass and gone are one step each, and the last step comes back the way it went.
    fun toggle(i: Int) {
        if (!ready) return
        val thing = things[i]
        when {
            !thing.glass -> toGlass(i)
            thing.batch > 0 -> sayRestored(recall(thing.batch))
            // Under a full pour the chip says Gone too: the oil drains off all that stands.
            full -> {
                aim(false)
                sayRestored(up())
            }
            else -> aim(goal != 1f)
        }
        changed()
    }

    private fun sayRestored(back: List<Int>) {
        onEvent?.invoke(GlassEvent.Restored(back.map { GlassObject.entries[it] }))
    }

    // Brings an earlier removal back under the oil, ready to be poured off.
    private fun recall(batch: Int): List<Int> {
        if (anyUp() && full) finishPour()
        val alone = !anyUp()
        val back = things.indices.filter { things[it].batch == batch }
        for (i in back) {
            things[i].batch = 0
            if (alone) things[i].fade = 0f
        }
        if (alone) {
            oil = 1f
            speed = 0f
        }
        aim(false)
        return back
    }

    fun undo() {
        saved = false
        if (anyUp()) {
            undoing = true
            if (oil > OilRest + .02f) aim(false)
        } else {
            val batch = things.maxOf { it.batch }
            if (batch > 0) {
                recall(batch)
                undoing = true
            }
        }
        changed()
    }

    fun save() {
        if (removed().isEmpty()) return
        saved = true
        onEvent?.invoke(GlassEvent.Saved)
        changed()
    }

    fun setGoal(to: Float) {
        if (!anyUp()) return
        goal = to.coerceIn(OilRest, 1f)
        if (goal > .985f) goal = 1f
        landed = false
        if (goal < 1f) saved = false
        changed()
    }

    private fun midOfGlass(): Float {
        val glass = up()
        if (glass.isEmpty()) return .5f
        return 1f - (glass.minOf { shapes[it].box.top } + glass.maxOf { shapes[it].box.bottom }) / 2
    }

    fun down(x: Float, y: Float, pointer: Long, millis: Long): Boolean {
        if (!ready || width <= 0f || back != null) return false
        if (drag != null || press != null || circle != null) return false
        if (x <= -14 || x >= width + 14 || y <= -14 || y >= height + 14) return false
        val pours = anyUp() && (oil < .9f || y < 64f || goal < 1f || things.none { !it.glass })
        press = Press(pointer, x, y, pours, millis)
        undoing = false
        changed()
        return true
    }

    fun move(x: Float, y: Float, pointer: Long, millis: Long) {
        val start = press
        if (start != null && start.pointer == pointer) {
            if (hypot(x - start.x, y - start.y) < Slop) return
            press = null
            if (start.oil) {
                drag = Drag(pointer, oil + start.y / height, start.time).also { it.last = oil }
                landed = false
                saved = false
                speed = 0f
            } else {
                circle = Loop(pointer, mutableListOf(start.x / width, start.y / height))
                turning = null
            }
        }
        val round = circle
        if (round != null && round.pointer == pointer) {
            val u = x.coerceIn(0f, width) / width
            val v = y.coerceIn(0f, height) / height
            val last = round.points.size - 2
            if (hypot((u - round.points[last]) * .75f, v - round.points[last + 1]) > .004f) {
                round.points += u
                round.points += v
                ink++
            }
            return
        }
        val held = drag
        if (held != null && held.pointer == pointer) {
            val dt = max(8L, millis - held.time) / 1000f
            val to = (held.from - y / height).coerceIn(.02f, 1f)
            held.speed += ((to - held.last) / dt - held.speed) * min(1f, dt / .05f)
            held.last = to
            held.time = millis
            held.to = to
            changed()
        }
    }

    fun up(x: Float, y: Float, pointer: Long, millis: Long) {
        move(x, y, pointer, millis)
        val tap = press
        val round = circle
        val held = drag
        when {
            tap != null && tap.pointer == pointer -> {
                press = null
                tapped(tap.x / width, tap.y / height)
            }
            round != null && round.pointer == pointer -> {
                circle = null
                close(round.points.toFloatArray())
            }
            held != null && held.pointer == pointer -> {
                drag = null
                val fling = if (millis - held.time < 90) held.speed else 0f
                val at = if (held.to.isNaN()) oil else held.to
                speed = fling.coerceIn(-2.2f, 2.2f)
                aim(fling > .9f || fling >= -.9f && at > midOfGlass())
            }
            else -> return
        }
        changed()
    }

    private fun tapped(u: Float, v: Float) {
        val i = hit(u, v, shapes) ?: return
        val thing = things[i]
        if (thing.batch > 0) return
        if (!thing.glass) toGlass(i) else if (oil < 1 - shapes[i].box.top - .02f) toColour(i)
    }

    private fun close(points: FloatArray) {
        var left = points[0]
        var right = points[0]
        var top = points[1]
        var bottom = points[1]
        for (p in 0 until points.size / 2) {
            left = min(left, points[2 * p])
            right = max(right, points[2 * p])
            top = min(top, points[2 * p + 1])
            bottom = max(bottom, points[2 * p + 1])
        }
        val large =
            points.size / 2 > 3 && (right - left) * width > 24 && (bottom - top) * height > 24
        val picked = if (large) pick(points, shapes) { !things[it].glass } else null
        if (picked == null) {
            turning = morphAway(points)
            missFor = 2.6f
            onEvent?.invoke(GlassEvent.Missed)
        } else {
            turning = morphOnto(points, shapes[picked].outline)
            missFor = 0f
            toGlass(picked)
        }
    }

    // A drag the system took away settles by where it is, as a release does.
    fun cancel(pointer: Long) {
        if (press?.pointer == pointer) press = null
        if (circle?.pointer == pointer) circle = null
        drag
            ?.takeIf { it.pointer == pointer }
            ?.let {
                val at = if (it.to.isNaN()) oil else it.to
                drag = null
                speed = 0f
                aim(at > midOfGlass())
            }
        changed()
    }

    fun cancelAll() {
        press?.let { cancel(it.pointer) }
        circle?.let { cancel(it.pointer) }
        drag?.let { cancel(it.pointer) }
    }

    // The gesture moves the oil and the colour itself; letting go of it sends them on or back.
    fun backProgressed(progress: Float) {
        if (back == null) {
            if (!takesBack) return
            cancelAll()
            back = Back(oil, things.map { it.colour })
        }
        val gesture = back ?: return
        gesture.progress = progress.coerceIn(0f, 1f)
        oil = lerp(gesture.oil, OilOff, gesture.progress)
        speed = 0f
        for (i in up()) things[i].colour = gesture.colours[i] * (1 - gesture.progress)
        changed()
    }

    fun backCancelled() {
        if (back == null) return
        back = null
        changed()
    }

    fun backCompleted() {
        if (back == null && !takesBack) return
        back = null
        undoing = false
        up().forEach { toColour(it) }
        changed()
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
