package dev.dimvlachos.lab.core.presentation.components.underdrawing

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

internal enum class UnderDrawingEvent {
    Pencil,
    Nib,
    Wash,
    Erase,
    Tick,
}

internal enum class UnderDrawingSaid {
    None,
    Loading,
    Refreshing,
    Loaded,
}

internal enum class PostPhase {
    Sketching,
    Waiting,
    Inking,
    Flooding,
    Drying,
    Crisp,
    Backing,
}

// The load clock is in seconds; lengths are in dp, y from the feed's top.
@Stable
internal class UnderDrawingState(
    private val posts: Int = FirstText.size,
    private val random: Random = Random.Default,
) {
    var reducedMotion = false
    var onEvent: ((UnderDrawingEvent) -> Unit)? = null

    var frame by mutableIntStateOf(0)
        private set

    var awake by mutableStateOf(false)
        private set

    var said by mutableStateOf(UnderDrawingSaid.None)
        private set

    var loaded by mutableStateOf(false)
        private set

    val busy: Boolean
        get() = !loaded

    var clock = 0f
        private set

    val textArrives = FirstText.copyOf(posts)
    val photoArrives = FirstPhoto.copyOf(posts)
    val hatch = FloatArray(posts)

    var backing = false
        private set

    var back = 0f
        private set

    var pull = 0f
        private set

    var scroll = 0f
        private set

    var velocity = 0f
        private set

    var height = 0f
        private set

    var top = 0f
        private set

    private var contentHeight = 0f
    private var laidOut = false
    private var started = false
    private var acc = 0f
    private val inkSpans = FloatArray(posts)
    private val hatchCounts = IntArray(posts)
    private val cueSketch = BooleanArray(posts)
    private val cueInk = BooleanArray(posts)
    private val cuePhoto = BooleanArray(posts)
    private var press: Press? = null

    private class Press(val x: Float, val y: Float) {
        var decided = false
        var scrollOnly = false
        var yRef = 0f
        var s0 = 0f
        var armed = false
        val trailY = ArrayDeque<Float>()
        val trailT = ArrayDeque<Long>()
        var lastX = x
        var lastY = y
    }

    val maxScroll: Float
        get() = max(0f, contentHeight + 8f - height)

    val pulling: Boolean
        get() = press?.let { it.decided && !it.scrollOnly } == true && pull > 0f

    val keep: Float
        get() = 1f - ease(back)

    fun layout(
        height: Float,
        top: Float,
        contentHeight: Float,
        inkSpans: FloatArray,
        hatchCounts: IntArray,
    ) {
        this.height = height
        this.top = top
        this.contentHeight = contentHeight
        inkSpans.copyInto(this.inkSpans)
        hatchCounts.copyInto(this.hatchCounts)
        laidOut = true
        wake()
    }

    fun start() {
        if (started) return
        started = true
        if (reducedMotion) {
            clock = 30f
            textArrives.fill(SketchEnd)
            photoArrives.fill(SketchEnd)
        }
        wake()
    }

    fun sketch(i: Int) = ease(win(sketchFrom(i), sketchTo(i), clock))

    fun avatar(i: Int) = ease(win(textArrives[i] + .12f, textArrives[i] + .85f, clock))

    fun flood(i: Int) = win(photoArrives[i], photoArrives[i] + Flood, clock)

    fun wet(i: Int) = smooth(photoArrives[i] + Flood, photoArrives[i] + Flood + Dry, clock)

    fun crisp(i: Int) = crispAt(i).let { smooth(it, it + Crisp, clock) }

    fun doneAt(i: Int) = crispAt(i) + Crisp

    fun ink(i: Int, t0: Float, t1: Float) =
        ease(win(textArrives[i] + t0, textArrives[i] + t1, clock))

    fun phase(i: Int): PostPhase =
        when {
            backing -> PostPhase.Backing
            clock < sketchTo(i) -> PostPhase.Sketching
            clock < textArrives[i] -> PostPhase.Waiting
            clock < photoArrives[i] -> PostPhase.Inking
            clock < photoArrives[i] + Flood -> PostPhase.Flooding
            clock < doneAt(i) -> PostPhase.Drying
            else -> PostPhase.Crisp
        }

    private fun crispAt(i: Int) = max(textArrives[i] + inkSpans[i] + .1f, photoArrives[i] + Flood)

    private fun allDone(): Boolean {
        if (!laidOut || backing) return false
        for (i in 0 until posts) if (clock < doneAt(i)) return false
        return true
    }

    fun down(x: Float, y: Float, atMs: Long) {
        velocity = 0f
        press = Press(x, y)
        wake()
    }

    fun move(x: Float, y: Float, atMs: Long) {
        val p = press ?: return
        p.lastX = x
        p.lastY = y
        if (!p.decided) {
            val dy = y - p.y
            if (abs(dy) <= Slop || abs(dy) <= abs(x - p.x) * .7f) return
            p.decided = true
            // The first delta still counts from where the finger went down, less the slop.
            p.yRef = p.y + if (dy > 0f) Slop else -Slop
            // A drag begun during a refresh stays a scroll to the end, as the prototype decides.
            p.scrollOnly = backing
            // A grab on a springing pull or stretch takes it over where it is, with no snap.
            val mx = maxScroll
            p.s0 =
                when {
                    !p.scrollOnly && pull > 0f -> -unrubber(pull)
                    scroll > mx -> mx + unrubber((scroll - mx) * 2f)
                    else -> scroll
                }
            p.trailY.clear()
            p.trailT.clear()
        }
        val want = p.s0 - (y - p.yRef)
        val mx = maxScroll
        if (want >= 0f || p.scrollOnly) {
            if (!p.scrollOnly) pull = 0f
            scroll =
                when {
                    want < 0f -> 0f
                    want > mx -> mx + rubber(want - mx) * .5f
                    else -> want
                }
        } else {
            scroll = 0f
            pull = rubber(-want)
            if (!p.armed && pull >= PullThreshold) {
                p.armed = true
                emit(UnderDrawingEvent.Tick)
            }
        }
        p.trailY.addLast(y)
        p.trailT.addLast(atMs)
        while (p.trailT.size > 2 && atMs - p.trailT.first() > TrailMs) {
            p.trailY.removeFirst()
            p.trailT.removeFirst()
        }
        frame++
        wake()
    }

    fun up(x: Float, y: Float, atMs: Long) {
        val p = press ?: return
        if (x != p.lastX || y != p.lastY) move(x, y, atMs)
        finish(cancel = false, atMs)
    }

    fun cancel() = finish(cancel = true, atMs = 0L)

    private fun finish(cancel: Boolean, atMs: Long) {
        val p = press ?: return
        press = null
        if (p.decided && !p.scrollOnly && pull > 0f) {
            if (!cancel && pull >= PullThreshold) refresh()
        } else if (p.decided && !cancel) {
            // Measured up to the lift, so a finger that stopped before lifting doesn't fling.
            if (p.trailT.lastOrNull() != atMs) {
                p.trailY.addLast(p.lastY)
                p.trailT.addLast(atMs)
            }
            while (p.trailT.size > 2 && atMs - p.trailT.first() > TrailMs) {
                p.trailY.removeFirst()
                p.trailT.removeFirst()
            }
            if (p.trailY.size > 1) {
                val dt = max(16L, p.trailT.last() - p.trailT.first()) / 1000f
                val v = (-(p.trailY.last() - p.trailY.first()) / dt).coerceIn(-MaxFling, MaxFling)
                velocity = if (abs(v) < MinFling) 0f else v
            }
        }
        wake()
    }

    fun scrollBy(dy: Float): Boolean {
        val to = (scroll + dy).coerceIn(0f, maxScroll)
        if (to == scroll) return false
        velocity = 0f
        scroll = to
        frame++
        wake()
        return true
    }

    fun refresh() {
        if (backing) return
        backing = true
        back = if (reducedMotion) .999f else 0f
        said = UnderDrawingSaid.Refreshing
        loaded = false
        emit(UnderDrawingEvent.Erase)
        wake()
    }

    fun step(dt: Float) {
        acc += dt
        while (acc >= Substep) {
            substep(Substep)
            acc -= Substep
        }
        frame++
        val still =
            (loaded || !started) &&
                press == null &&
                pull == 0f &&
                velocity == 0f &&
                scroll >= 0f &&
                scroll <= maxScroll
        if (still) awake = false
    }

    private fun substep(h: Float) {
        if (started) {
            if (backing) {
                back = min(1f, back + h / Back)
                // The sketch doesn't wait for data, so it keeps drawing through the fade.
                if (clock < SketchEnd) clock = min(SketchEnd, clock + h)
                if (back >= 1f) endBacking()
            } else {
                clock += h
            }
            for (i in 0 until posts) {
                if (!backing && clock >= sketchTo(i) && clock < textArrives[i]) {
                    hatch[i] = min(hatchCounts[i].toFloat(), hatch[i] + h / .34f)
                }
            }
        }
        val p = press
        if (p == null || !p.decided || p.scrollOnly) {
            pull += (0f - pull) * (1f - exp(-h * 9f))
            if (pull < .05f) pull = 0f
        }
        if (p == null || !p.decided) {
            val mx = maxScroll
            if (velocity != 0f) {
                scroll += velocity * h
                velocity *= exp(-h * 2.6f)
                if (abs(velocity) < 8f) velocity = 0f
            }
            if (scroll < 0f) {
                scroll = 0f
                velocity = 0f
            }
            if (scroll > mx) {
                velocity = min(velocity, 0f) * exp(-h * 30f)
                scroll += (mx - scroll) * (1f - exp(-h * 10f))
                if (scroll - mx < .05f) scroll = mx
            }
        }
        if (started) {
            for (i in 0 until posts) {
                if (!cueSketch[i] && clock > sketchFrom(i) && clock < sketchTo(i)) {
                    cueSketch[i] = true
                    emit(UnderDrawingEvent.Pencil)
                }
                if (!cueInk[i] && !backing && clock > textArrives[i]) {
                    cueInk[i] = true
                    emit(UnderDrawingEvent.Nib)
                }
                if (!cuePhoto[i] && !backing && clock > photoArrives[i]) {
                    cuePhoto[i] = true
                    emit(UnderDrawingEvent.Wash)
                }
            }
            val done = allDone()
            if (done && said != UnderDrawingSaid.Loaded) said = UnderDrawingSaid.Loaded
            if (!done && said == UnderDrawingSaid.None) said = UnderDrawingSaid.Loading
            if (done != loaded) loaded = done
        }
    }

    private fun endBacking() {
        backing = false
        back = 0f
        hatch.fill(0f)
        // Counted from the end of the sketch, so a refresh during it never makes the clock jump.
        val base = max(clock, SketchEnd)
        for (i in 0 until posts) {
            textArrives[i] = base + .85f + i * .42f + random.nextFloat() * .25f
            photoArrives[i] =
                textArrives[i] + .55f + random.nextFloat() * .55f + if (i == 0) .1f else 0f
        }
        cueSketch.fill(false)
        cueInk.fill(false)
        cuePhoto.fill(false)
        if (reducedMotion) clock += 30f
    }

    private fun emit(e: UnderDrawingEvent) {
        onEvent?.invoke(e)
    }

    private fun wake() {
        if (!awake) awake = true
    }

    internal companion object {
        // The prototype's four, and two more past the fold on its refresh spacing.
        val FirstText = floatArrayOf(2.0f, 2.55f, 2.95f, 3.4f, 3.85f, 4.3f)
        val FirstPhoto = floatArrayOf(2.6f, 3.5f, 3.7f, 4.55f, 4.7f, 4.95f)
        const val Flood = 2.0f
        const val Dry = .8f
        const val Crisp = .8f
        const val Back = 1.15f
        const val SketchEnd = 1.5f + 5 * .22f + .05f
        const val PullThreshold = 64f
        const val Slop = 6f
        const val Substep = 1f / 120f
        const val TrailMs = 120L
        const val MaxFling = 7000f
        const val MinFling = 60f

        fun sketchFrom(i: Int) = .15f + i * .22f

        fun sketchTo(i: Int) = 1.5f + i * .22f

        fun rubber(d: Float) = if (d <= 0f) 0f else 150f * (1f - exp(-d / 150f))

        fun unrubber(r: Float) = -150f * ln(1f - r.coerceIn(0f, 149.9f) / 150f)

        fun win(a: Float, b: Float, x: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f)

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = win(a, b, x)
            return t * t * (3 - 2 * t)
        }

        fun ease(t: Float): Float = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).pow(2) / 2

        fun easeOut(t: Float) = 1 - (1 - t) * (1 - t)

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    }
}
