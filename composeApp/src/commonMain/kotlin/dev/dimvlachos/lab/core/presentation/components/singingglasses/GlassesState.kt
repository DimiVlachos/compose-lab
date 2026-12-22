package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

internal class Glass(val index: Int, db: Float) {
    var level = db
    var v = 0f
    var target = db

    var goal = db
        set(value) {
            field = value
            wholeGoal = value.roundToInt()
        }

    // The goal as it is read out: it changes, and so recomposes, only by whole decibels.
    var wholeGoal by mutableIntStateOf(db.roundToInt())
        private set

    var w = 9f
    var th = 0f
    var thv = 0f
    var b = 0f
    var bv = 0f
    var sing = 0f
    var touch = 0f
    var touchFor = 0f
    var node = 0f
    var lean = 0f
    var leanv = 0f
    var leanTarget = 0f
    var env = 0f
    var held = false
    // The bar under a held glass's label, faded in and out.
    var grip = 0f

    val atRest: Boolean
        get() =
            v == 0f &&
                level == target &&
                sing == 0f &&
                env == 0f &&
                grip == 0f &&
                touchFor == 0f &&
                abs(th) + abs(thv) * .1f <= .0008f &&
                abs(b) + abs(bv) * .05f <= .02f &&
                abs(lean) <= 1e-4f
}

// A null end is past the edge of the screen.
internal class Flow(val from: Glass?, val to: Glass?, val amount: Float)

internal class WaterStream(
    val from: Glass?,
    val to: Glass?,
    val amount: Float,
    val width: Float,
    val lane: Int,
    val lanes: Int,
    val seed: Float,
    val fromMouth: Float,
    val toMouth: Float,
    var p: Float = 0f,
) {
    var head = 0f
    var tail = 0f
    var q = 0f
    var rate = 1f
    var closing = false
    var arrivedAt: Float? = null
}

internal class Pour(val flows: List<Flow>, val from: FloatArray, val to: FloatArray) {
    var p = 0f
    val glasses = mutableSetOf<Glass>()
}

internal sealed interface GlassesEvent {
    data class BandSet(val band: Int, val db: Int) : GlassesEvent

    data class Chosen(val preset: GlassPreset) : GlassesEvent

    data class Playing(val playing: Boolean) : GlassesEvent
}

private class Finger(val id: Long, val startX: Float, val startY: Float, val since: Float) {
    var x = startX
    var y = startY
    var moved = false
    var ran = false
    var glass: Glass? = null
    var grabY = 0f
    var grabLevel = 0f
}

@Stable
internal class GlassesState(private val envelopes: (seconds: Double, out: FloatArray) -> Unit) {
    val glasses = List(BandCount) { Glass(it, checkNotNull(GlassPreset.Warm.db)[it].toFloat()) }
    val streams = mutableListOf<WaterStream>()

    var pour: Pour? = null
        private set

    var layout: GlassesLayout? by mutableStateOf(null)
        private set

    var playing by mutableStateOf(true)
        private set

    var preset by mutableStateOf(GlassPreset.Warm)
        private set

    var custom: List<Int>? by mutableStateOf(null)
        private set

    // The audio output parks while this is false.
    var awake by mutableStateOf(true)
        private set

    // Bumped whenever anything drawn moves.
    var frame by mutableIntStateOf(0)
        private set

    var reducedMotion = false
    var onEvent: ((GlassesEvent) -> Unit)? = null

    var song = 0.0
        private set

    var time = 0f
        private set

    var playK = 1f
        private set

    private var finger: Finger? = null
    private val beat = FloatArray(BandCount)

    val still: Boolean
        get() =
            pour == null && streams.isEmpty() && glasses.all { it.level == it.target && it.v == 0f }

    // The frame loop may sleep while this is true, until [frame] changes.
    val settled: Boolean
        get() =
            !playing &&
                finger == null &&
                pour == null &&
                streams.isEmpty() &&
                playK == 0f &&
                glasses.all { it.atRest }

    fun layout(width: Float, height: Float) {
        val old = layout
        if (old != null && old.width == width && old.height == height) return
        cancelPointer()
        layout = GlassesLayout.of(width, height)
        changed()
    }

    fun ringPulse(ring: Int): Float = .55f + .45f * sin(time * RingRate + ring * 1.9f)

    fun togglePlay() {
        playing = !playing
        onEvent?.invoke(GlassesEvent.Playing(playing))
        changed()
    }

    fun ring(band: Int) {
        val g = glasses[band]
        g.touch = max(g.touch, .9f)
        g.touchFor = .28f
        changed()
    }

    fun setBand(band: Int, db: Float) {
        val g = glasses[band]
        leavePour(g)
        val whole = db.coerceIn(-MaxDb, MaxDb).roundToInt()
        g.goal = whole.toFloat()
        g.target = whole.toFloat()
        g.w = 8f
        if (reducedMotion) {
            g.level = g.goal
            g.v = 0f
        }
        markCustomUnlessChosen(g, whole)
        onEvent?.invoke(GlassesEvent.BandSet(band, whole))
        changed()
    }

    fun choose(chosen: GlassPreset) {
        val to = (if (chosen == GlassPreset.Custom) custom else chosen.db) ?: return
        endPointer(cancel = true, forPreset = true)
        preset = chosen
        for (g in glasses) g.goal = to[g.index].toFloat()
        onEvent?.invoke(GlassesEvent.Chosen(chosen))
        for (s in streams) s.closing = true
        if (reducedMotion) {
            for (g in glasses) {
                g.target = g.goal
                g.level = g.goal
                g.v = 0f
            }
            pour = null
        } else {
            startPour(to)
        }
        changed()
    }

    private fun startPour(to: List<Int>) {
        // Glasses that must give are matched with glasses that must take, left to right.
        val give = mutableListOf<Glass>()
        val take = mutableListOf<Glass>()
        val left = FloatArray(BandCount)
        for (g in glasses) {
            val d = to[g.index] - g.level
            left[g.index] = abs(d)
            if (d < -.02f) give += g else if (d > .02f) take += g
        }
        val flows = mutableListOf<Flow>()
        var a = 0
        var b = 0
        while (a < give.size && b < take.size) {
            val from = give[a]
            val into = take[b]
            val amount = min(left[from.index], left[into.index])
            if (amount > .001f) flows += Flow(from, into, amount)
            left[from.index] -= amount
            left[into.index] -= amount
            if (left[from.index] < 1e-6f) a++
            if (left[into.index] < 1e-6f) b++
        }
        // What the glasses cannot settle among themselves leaves, or arrives, past the edge.
        while (a < give.size) {
            val from = give[a++]
            if (left[from.index] > .001f) flows += Flow(from, null, left[from.index])
        }
        while (b < take.size) {
            val into = take[b++]
            if (left[into.index] > .001f) flows += Flow(null, into, left[into.index])
        }
        layout?.arcsFor(flows)?.forEachIndexed { i, arc ->
            val flow = flows[i]
            streams +=
                WaterStream(
                    from = flow.from,
                    to = flow.to,
                    amount = flow.amount,
                    width = 1.7f + sqrt(flow.amount) * .75f,
                    lane = arc.lane,
                    lanes = flows.size,
                    seed = streams.size * 2.3f + flow.amount,
                    fromMouth = arc.fromMouth,
                    toMouth = arc.toMouth,
                )
        }
        pour =
            Pour(
                    flows,
                    FloatArray(BandCount) { glasses[it].level },
                    FloatArray(BandCount) { to[it].toFloat() },
                )
                .also { it.glasses.addAll(glasses) }
        for (g in glasses) g.target = g.level
    }

    // A glass taken out of the pour takes no more water; its partners' water goes past the edge.
    private fun leavePour(g: Glass) {
        pour?.glasses?.remove(g)
        for (s in streams.toList()) {
            if ((s.from !== g && s.to !== g) || s.closing) continue
            s.closing = true
            val other = if (s.from === g) s.to else s.from
            if (other == null || pour == null || s.p >= .8f) continue
            streams +=
                WaterStream(
                        from = if (s.from === g) null else other,
                        to = if (s.to === g) null else other,
                        amount = s.amount,
                        width = s.width,
                        lane = s.lane,
                        lanes = s.lanes,
                        seed = s.seed,
                        fromMouth = s.fromMouth,
                        toMouth = s.toMouth,
                        p = s.p,
                    )
                    .also { it.rate = 2.5f }
        }
    }

    private fun markCustom() {
        custom = glasses.map { it.goal.roundToInt() }
        preset = GlassPreset.Custom
    }

    private fun markCustomUnlessChosen(g: Glass, db: Int) {
        val chosen = preset.db ?: custom
        if (db != chosen?.get(g.index)) markCustom()
    }

    fun down(x: Float, y: Float, pointer: Long): Boolean {
        val l = layout ?: return false
        if (finger != null || y < l.rimY - 32 || y > l.footY + 12) return false
        val press = Finger(pointer, x, y, time)
        if (l.onRim(y)) {
            if (x < l.rimStripStart) return false
            finger = press
            rub(l, x, x)
        } else {
            val band = l.glassAt(x)
            if (band < 0) return false
            finger = press
            hold(press, glasses[band])
        }
        changed()
        return true
    }

    fun move(x: Float, y: Float, pointer: Long) {
        val l = layout ?: return
        val press = finger?.takeIf { it.id == pointer } ?: return
        if (hypot(x - press.startX, y - press.startY) > 7) press.moved = true
        if (press.glass == null) {
            val under = l.glassAt(press.startX)
            val dy = y - press.startY
            // Straight down from a rim: they meant the water.
            if (under >= 0 && !press.ran && dy > 14 && dy > 1.6f * abs(x - press.startX)) {
                press.y = press.startY
                hold(press, glasses[under])
            } else {
                if (abs(x - press.startX) > 14) press.ran = true
                if (y > l.rimY - 60 && y < l.rimY + 60) rub(l, press.x, x)
                press.x = x
                press.y = y
            }
        }
        press.glass?.let { drag(l, press, it, x, y) }
        changed()
    }

    fun owns(pointer: Long): Boolean = finger?.id == pointer

    fun release(pointer: Long, cancel: Boolean = false) {
        if (finger?.id == pointer) endPointer(cancel, forPreset = false)
    }

    fun cancelPointer() {
        endPointer(cancel = true, forPreset = false)
    }

    private fun hold(press: Finger, g: Glass) {
        press.glass = g
        leavePour(g)
        g.held = true
        g.w = 26f
        press.grabY = press.y
        press.grabLevel = g.level
        g.target = g.level
    }

    private fun drag(l: GlassesLayout, press: Finger, g: Glass, x: Float, y: Float) {
        val span = l.levelY(-MaxDb) - l.levelY(MaxDb)
        val db = press.grabLevel - (y - press.grabY) / span * 2 * MaxDb
        val over = db.coerceIn(-MaxDb, MaxDb)
        g.target = over + ((db - over) * .06f).coerceIn(-.5f, .5f)
        g.goal = ((over * 2).roundToInt() / 2f).coerceIn(-MaxDb, MaxDb)
        g.thv += ((x - press.x) * .035f).coerceIn(-.5f, .5f)
        press.x = x
        press.y = y
        if (press.moved) markCustomUnlessChosen(g, g.goal.roundToInt())
    }

    private fun endPointer(cancel: Boolean, forPreset: Boolean) {
        val press = finger ?: return
        finger = null
        val g = press.glass
        if (g != null) {
            g.held = false
            g.w = 11f
            val l = layout
            if (!cancel && !press.moved && time - press.since < TapSeconds && l != null) {
                setBand(g.index, dbOf((press.y - l.rimY) / l.bowlHeight))
                return
            }
            val rest =
                if (press.moved) {
                    if (abs(g.goal) < .8f) 0 else g.goal.roundToInt()
                } else {
                    g.level.coerceIn(-MaxDb, MaxDb).roundToInt()
                }
            g.goal = rest.toFloat()
            g.target = rest.toFloat()
            if (reducedMotion) {
                g.level = g.goal
                g.v = 0f
            }
            // A preset picked over a held glass leaves the stored Custom levels alone.
            if (!forPreset) {
                markCustomUnlessChosen(g, rest)
                if (press.moved) onEvent?.invoke(GlassesEvent.BandSet(g.index, rest))
            }
        }
        changed()
    }

    private fun rub(l: GlassesLayout, x0: Float, x1: Float) {
        val from = min(x0, x1)
        val to = max(x0, x1)
        val mouth = l.glassRadius(0f)
        for (g in glasses) {
            val cx = l.centre(g.index)
            if (to > cx - mouth && from < cx + mouth) {
                g.touch = .95f
                g.touchFor = .16f
                g.node = acos(((x1 - cx) / mouth).coerceIn(-1f, 1f))
            }
        }
    }

    fun step(dt: Float) {
        var left = min(dt, MaxFrame)
        while (left > 1e-6f) {
            val h = min(left, Step)
            advance(h)
            left -= h
        }
        changed()
    }

    private fun changed() {
        val sound =
            playing || finger?.let { it.glass == null } == true || glasses.any { it.sing > 0 }
        if (sound != awake) awake = sound
        frame++
    }

    private fun advance(h: Float) {
        time += h
        playK = clamp01(playK + (if (playing) h else -h) / .32f)
        if (playing) song += h
        if (playing && !reducedMotion) envelopes(song, beat) else beat.fill(0f)
        stepPour(h)
        stepStreams(h)
        for (g in glasses) stepGlass(g, h)
    }

    private fun stepPour(h: Float) {
        val pouring = pour ?: return
        pouring.p = min(1f, pouring.p + h / PourSeconds)
        val done = pouring.p >= 1f
        for (g in pouring.glasses) {
            val from = pouring.from[g.index]
            val d = pouring.to[g.index] - from
            // The givers go first, so water is in the air before it lands.
            val start = if (d < 0) .02f else .24f
            g.target =
                if (done) pouring.to[g.index]
                else from + d * ease(clamp01((pouring.p - start) / .76f))
            g.w = 24f
        }
        if (done) pour = null
    }

    private fun stepStreams(h: Float) {
        for (g in glasses) g.leanTarget = 0f
        for (k in streams.indices.reversed()) {
            val s = streams[k]
            s.p = min(1f, s.p + h / PourSeconds * if (s.closing) 2.2f else 1f)
            s.q = min(1f, s.q + h / PourSeconds / .3f * s.rate)
            if (s.closing) {
                s.tail = min(s.head, s.tail + h * 2.6f)
            } else {
                s.head = max(s.head, smooth(0f, 1f, s.q))
                if (s.q >= 1f) {
                    val arrived = s.arrivedAt ?: s.p.also { s.arrivedAt = it }
                    s.tail = min(s.head, smooth(max(.7f, arrived), 1f, s.p))
                }
            }
            s.from?.let { from ->
                val l = layout ?: return@let
                val to = s.to
                val towards =
                    if (to != null) sign(l.centre(to.index) - l.centre(from.index))
                    else l.edgeSide(from.index).toFloat()
                from.leanTarget += towards * .018f * sin(PI.toFloat() * clamp01(s.p / .85f))
            }
            val into = s.to
            if (into != null && s.head > .97f && s.tail < .97f) {
                into.bv += sin(time * 30 + k) * 60 * h * 2
            }
            val drained = s.tail > 0f && s.tail >= s.head - .004f
            if (drained || s.p >= 1f || (s.closing && s.head == 0f)) streams.removeAt(k)
        }
    }

    private fun stepGlass(g: Glass, h: Float) {
        val before = g.v
        val damping = if (g.held) .95f else 1f
        g.v += ((g.target - g.level) * g.w * g.w - 2 * damping * g.w * g.v) * h
        g.level += g.v * h
        if (abs(g.level) > MaxDb + .6f) {
            g.level = g.level.coerceIn(-MaxDb - .6f, MaxDb + .6f)
            g.v *= .5f
        }
        if (!g.held && abs(g.target - g.level) < .004f && abs(g.v) < .02f) {
            g.level = g.target
            g.v = 0f
        }
        val acceleration = ((g.v - before) / h).coerceIn(-900f, 900f)
        val leanBefore = g.leanv
        g.leanv += ((g.leanTarget.coerceIn(-.1f, .1f) - g.lean) * 90 - 17 * g.leanv) * h
        g.lean += g.leanv * h
        val side = if (g.index % 2 == 0) -1 else 1
        g.thv +=
            (-g.th * 150 - g.thv * 3.2f +
                (g.leanv - leanBefore) / h * .4f +
                acceleration * .0022f * side) * h
        g.th = (g.th + g.thv * h).coerceIn(-.32f, .32f)
        g.bv += (-g.b * 330 - g.bv * 4.4f + acceleration * .34f) * h
        g.b = (g.b + g.bv * h).coerceIn(-4.5f, 4.5f)
        g.touchFor = max(0f, g.touchFor - h)
        if (g.touchFor == 0f) g.touch = 0f
        g.sing +=
            (if (g.touch > g.sing) (g.touch - g.sing) * 11
            else -g.sing * if (g.held) 5f else .95f) * h
        if (g.sing < .004f) g.sing = 0f
        val loud = (beat[g.index] * 10f.pow(g.level / 26)).coerceIn(0f, 1.35f)
        // As slow to rise as to fall, so that the light never flickers with the kick.
        g.env += (loud - g.env) * 14 * h
        if (g.env < .002f) g.env = 0f
        g.grip += ((if (g.held) 1f else 0f) - g.grip) * GripRate * h
        if (!g.held && g.grip < .02f) g.grip = 0f
    }

    private companion object {
        const val Step = 1f / 120
        const val MaxFrame = .15f
        const val PourSeconds = 1.9f
        const val TapSeconds = .45f
        // The prototype's fifth of the way at each frame, 60 a second.
        const val GripRate = 13.4f
        // Half the prototype's rate, which blinked at about 4 Hz.
        const val RingRate = 21f * 1.3f / 2
    }
}
