package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

internal const val LeafSections = 6

internal enum class LeafGrip {
    None,
    Pinch,
    Pill,
    Grab,
    Slide,
}

internal sealed interface LeafVeinsEvent {
    data class Vein(val section: Int) : LeafVeinsEvent

    data class Opened(val section: Int) : LeafVeinsEvent

    data object Landed : LeafVeinsEvent

    // [section] is -1 for the article where it was.
    data class Said(val open: Boolean, val section: Int) : LeafVeinsEvent
}

internal interface LeafHits {
    fun vein(x: Float, y: Float): Int

    fun onButton(x: Float, y: Float): Boolean
}

internal class LeafPage(
    val height: Float,
    val maxScroll: Float,
    val sectionTops: FloatArray,
    val sectionBottoms: FloatArray,
    val sectionLines: IntArray,
)

// In the stage's dp.
internal class LeafPlaces(
    val width: Float,
    val height: Float,
    val button: Offset,
    val stops: List<Offset>,
)

// As if come back to: two sections read and some of the third.
internal fun leafReadAtFirst(): FloatArray = floatArrayOf(1f, 1f, .3f, 0f, 0f, 0f)

private const val Slop = 8f
private const val DragSlop = 7f
private const val PinchRatio = 2.7f
private const val NarrowestStart = 40f
private const val Narrowest = 24f
private const val FastestRelease = 2.3f
private const val Longest = 1f / 120f
private const val BackLimit = .72f
private const val OpensAt = .85f
private const val SlidesAt = .86f
private const val SectionTop = 64f
private const val UnderHeader = 76f

@Stable
internal class LeafVeinsState(
    private val reducedMotion: Boolean = false,
    val read: FloatArray = leafReadAtFirst(),
) {
    var p = 0f
        private set

    val sap = FloatArray(LeafSections)
    var chosen = -1
        private set

    var rustle = 0f
        private set

    var frame by mutableIntStateOf(0)
        private set

    // Moves only while the leaf shows, so that a scroll under the article redraws nothing.
    var picture by mutableIntStateOf(0)
        private set

    private var pictured = 0f

    var pointed by mutableIntStateOf(-1)
        private set

    var percent by mutableIntStateOf(0)
        private set

    var covered by mutableStateOf(false)
        private set

    var veinsTappable by mutableStateOf(false)
        private set

    var expanded by mutableStateOf(false)
        private set

    var pastHalf by mutableStateOf(false)
        private set

    var scrollTarget by mutableStateOf<Float?>(null)
        private set

    var hits: LeafHits? = null
    var places: LeafPlaces? = null
    var onEvent: ((LeafVeinsEvent) -> Unit)? = null

    var page: LeafPage? = null
        set(value) {
            field = value
            changed()
        }

    var scroll = 0f
        set(value) {
            if (field != value) {
                field = value
                changed()
            }
        }

    var ready = false
        set(value) {
            field = value
            if (value && pendingToggle) {
                pendingToggle = false
                toggle()
            }
            changed()
        }

    private val fingers = LinkedHashMap<Long, Offset>()
    var grip = LeafGrip.None
        private set

    // The fingers a finished gesture leaves behind start nothing new.
    private var spent = false
    private var holder = 0L
    private var other = 0L
    private var from = Offset.Zero
    private var startP = 0f
    private var moved = false
    private var startDistance = 0f
    private var slop = 0f
    // Two fingers arrive one at a time, so their distance is read once both have.
    private var spreading = false
    private var wanted: Float? = null
    private var direction = 0
    private var velocity = 0f
    private var opening = -1
    private var pendingToggle = false
    private var touring = false
    private var backFrom: Float? = null
    private var backDirection = 0

    val claims: Boolean
        get() = grip != LeafGrip.None || spent || p > 0f

    val settled: Boolean
        get() =
            direction == 0 &&
                (wanted == null || (p == wanted && velocity == 0f)) &&
                !spreading &&
                rustle == 0f &&
                sap.indices.all { sap[it] == sapAim(it) } &&
                !filling()

    fun down(id: Long, at: Offset): Boolean {
        if (id in fingers) return claims
        fingers[id] = at
        if (!spent) {
            when (fingers.size) {
                1 -> press(id, at)
                2 -> if (!(grip == LeafGrip.Pill && moved)) pinch()
            }
        }
        changed()
        return claims
    }

    private fun press(id: Long, at: Offset) {
        holder = id
        from = at
        startP = p
        moved = false
        val hits = hits ?: return
        grip =
            when {
                hits.onButton(at.x, at.y) -> LeafGrip.Pill
                p <= 0f -> LeafGrip.None
                ready && p > SlidesAt && direction >= 0 && chosen < 0 -> LeafGrip.Slide
                else -> LeafGrip.Grab
            }
        if (grip == LeafGrip.Slide) point(hits.vein(at.x, at.y))
    }

    private fun pinch() {
        val (first, second) = fingers.keys.toList()
        holder = first
        other = second
        point(-1)
        direction = 0
        grip = LeafGrip.Pinch
        startP = p
        moved = false
        startDistance = distance()
        spreading = false
        wanted = if (ready) p else null
    }

    private fun distance(): Float {
        val a = fingers[holder] ?: return 0f
        val b = fingers[other] ?: return 0f
        return (a - b).getDistance()
    }

    fun move(id: Long, at: Offset) {
        if (id !in fingers) return
        fingers[id] = at
        when (grip) {
            LeafGrip.None -> return
            LeafGrip.Pinch -> {
                if (id != holder && id != other) return
                spreading = true
            }
            else -> {
                if (id != holder) return
                drag(at)
            }
        }
        changed()
    }

    private fun spread() {
        if (!spreading) return
        spreading = false
        val apart = distance()
        if (!ready) {
            startDistance = apart
            return
        }
        if (!moved) {
            if (abs(apart - startDistance) <= Slop) return
            moved = true
            slop = sign(apart - startDistance) * Slop
        }
        val start = max(NarrowestStart, startDistance)
        val now = max(Narrowest, start + (apart - startDistance) - slop)
        wanted = (startP + ln(start / now) / ln(PinchRatio)).coerceIn(0f, 1f)
    }

    private fun drag(at: Offset) {
        if (!ready) {
            if (moved || (at - from).getDistance() >= DragSlop) {
                moved = true
                from = at
                startP = p
            }
            return
        }
        if (!moved) {
            if ((at - from).getDistance() < DragSlop) return
            moved = true
            if (grip == LeafGrip.Pill || grip == LeafGrip.Grab) {
                direction = 0
                startP = p
            }
        }
        val dy = at.y - from.y
        if (grip == LeafGrip.Slide) {
            point(hits?.vein(at.x, at.y) ?: -1)
        } else {
            val range = if (dy > 0f && startP > .9f) 95f else dragRange
            wanted = (startP - dy / range).coerceIn(0f, 1f)
        }
    }

    val dragRange: Float
        get() = min((page?.height ?: 0f) * .42f, 270f)

    fun up(id: Long) = release(id, cancelled = false)

    fun cancel(id: Long) = release(id, cancelled = true)

    private fun release(id: Long, cancelled: Boolean) {
        if (grip == LeafGrip.Pinch) spread()
        if (fingers.remove(id) == null) return
        val was = grip
        val ends =
            when (was) {
                LeafGrip.None -> false
                LeafGrip.Pinch -> id == holder || id == other
                else -> id == holder
            }
        if (ends) {
            val up = wantsOpen()
            grip = LeafGrip.None
            when (was) {
                // Two fingers that only rested on the page have nothing to settle.
                LeafGrip.Pinch -> if (ready && (moved || p > 0f)) settle(up)
                LeafGrip.Pill ->
                    if (moved) {
                        if (ready) settle(up)
                    } else if (!cancelled) toggle()
                LeafGrip.Grab -> if (moved && ready) settle(up)
                LeafGrip.Slide ->
                    if (cancelled) point(-1)
                    else if (pointed >= 0) open(pointed) else if (!moved) settle(false)
                LeafGrip.None -> Unit
            }
            spent = true
        }
        if (fingers.isEmpty()) spent = false
        changed()
    }

    private fun wantsOpen(): Boolean {
        val base = if (grip == LeafGrip.None) p else startP
        return p + velocity * .16f > if (base > .5f) BackLimit else .3f
    }

    private fun settle(up: Boolean) {
        wanted = null
        direction = if (up) 1 else -1
        velocity = velocity.coerceIn(-FastestRelease, FastestRelease)
        if (!up && chosen < 0) point(-1)
        if (reducedMotion && grip == LeafGrip.None) {
            p = if (up) 1f else 0f
            finish()
        }
    }

    private fun finish(heard: Boolean = true) {
        val up = p >= 1f
        direction = 0
        velocity = 0f
        chosen = -1
        if (!up) sap.fill(0f)
        // A finger still sliding keeps its section, to choose it when it lifts.
        if (!(up && grip == LeafGrip.Slide)) point(-1)
        expanded = up
        onEvent?.invoke(LeafVeinsEvent.Said(up, if (up) -1 else opening))
        if (heard && !up && opening >= 0) onEvent?.invoke(LeafVeinsEvent.Landed)
        opening = -1
    }

    private fun point(section: Int) {
        if (section == pointed) return
        pointed = section
        if (section >= 0) onEvent?.invoke(LeafVeinsEvent.Vein(section))
    }

    fun focus(section: Int) {
        if (!veinsTappable || grip != LeafGrip.None) return
        point(section)
        changed()
    }

    fun open(section: Int) {
        if (p < OpensAt) return
        page?.let {
            scrollTarget = (it.sectionTops[section] - SectionTop).coerceIn(0f, it.maxScroll)
        }
        opening = section
        chosen = section
        pointed = -1
        for (i in sap.indices) if (i != section) sap[i] = min(sap[i], .36f)
        onEvent?.invoke(LeafVeinsEvent.Opened(section))
        settle(false)
        changed()
    }

    fun scrollTo(y: Float) {
        scrollTarget = y.coerceIn(0f, page?.maxScroll ?: 0f)
    }

    fun scrolled() {
        scrollTarget = null
    }

    fun toggle() {
        if (!ready) {
            pendingToggle = true
            return
        }
        settle(if (direction != 0) direction < 0 else p < .5f)
        changed()
    }

    fun close() {
        if (p <= 0f) return
        settle(false)
        changed()
    }

    fun backProgress(progress: Float) {
        val start =
            backFrom
                ?: run {
                    if (p <= 0f) return
                    backDirection = direction
                    direction = 0
                    p.also { backFrom = it }
                }
        wanted = start - progress * max(0f, start - BackLimit)
        changed()
    }

    fun backCompleted() {
        backFrom = null
        close()
    }

    fun backCancelled() {
        val start = backFrom ?: return
        backFrom = null
        settle(if (backDirection != 0) backDirection > 0 else start > .5f)
        changed()
    }

    fun halt() {
        val up = if (direction != 0) direction > 0 else wantsOpen()
        val moving = grip != LeafGrip.None || direction != 0 || wanted != null
        fingers.clear()
        spent = false
        spreading = false
        grip = LeafGrip.None
        backFrom = null
        // Nothing steps it down while the loop is stopped, and the sound follows it.
        rustle = 0f
        if (moving && p > 0f) {
            p = if (up) 1f else 0f
            wanted = null
            // The app is leaving, or the art is laid out anew: nothing is heard landing.
            finish(heard = false)
        } else {
            wanted = null
            direction = 0
        }
        changed()
    }

    fun startTour() {
        touring = true
    }

    fun stopTour() {
        if (!touring) return
        touring = false
        // Not released: a release has thresholds of its own, and the tour's end has none.
        val up = p >= .5f
        fingers.clear()
        spent = false
        spreading = false
        grip = LeafGrip.None
        wanted = null
        backFrom = null
        point(-1)
        if (p > 0f) {
            settle(up)
        } else {
            direction = 0
            velocity = 0f
        }
        changed()
    }

    fun step(seconds: Float) {
        if (seconds <= 0f || settled) return
        if (grip == LeafGrip.Pinch) spread()
        var left = seconds
        while (left > 1e-6f) {
            val h = min(left, Longest)
            advance(h)
            left -= h
        }
        changed()
    }

    private fun advance(h: Float) {
        val before = p
        val aim = wanted
        if (aim != null) {
            p += (aim - p) * (1f - exp(-h * 20f))
            if (abs(aim - p) < .0004f) p = aim
            velocity += ((p - before) / h - velocity) * (1f - exp(-h * 18f))
            if (p == aim && abs(velocity) < .001f) velocity = 0f
        } else if (direction != 0) {
            val left = if (direction > 0) 1f - p else p
            val speed = direction * min(.66f, .05f + left * 2.1f)
            velocity += (speed - velocity) * (1f - exp(-h * 5f))
            p = (p + velocity * h).coerceIn(0f, 1f)
            if ((direction > 0 && p >= 1f) || (direction < 0 && p <= 0f)) finish()
        }
        if (chosen >= 0 && p <= .53f) {
            chosen = -1
            sap.fill(0f)
        }
        for (i in sap.indices) {
            val now = sap[i]
            val to = sapAim(i)
            var next =
                if (chosen == i && to > now) to
                else now + (to - now) * (1f - exp(-h * if (to > now) 5.5f else 4f))
            if (abs(next - to) < .002f) next = to
            sap[i] = next
        }
        fill(h)
        val loudness = min(1f, abs(p - before) / h / 1.1f)
        rustle += (loudness - rustle) * (1f - exp(-h * 9f))
        if (loudness == 0f && rustle < .005f) rustle = 0f
    }

    private fun sapAim(section: Int): Float =
        when (section) {
            chosen -> max(.36f * smoothstep(1f, .97f, p), ((1f - p) / .44f).coerceIn(0f, 1f))
            pointed -> .4f
            else -> 0f
        }

    private fun reached(section: Int): Float {
        val page = page ?: return 0f
        if (p > 0f || touring) return 0f
        val top = page.sectionTops[section]
        val bottom = page.sectionBottoms[section]
        val line = scroll + page.height * .66f
        if (bottom <= scroll + UnderHeader || line <= top + 30f) return 0f
        return ((line - top) / (bottom - top)).coerceIn(0f, 1f)
    }

    private fun filling(): Boolean = read.indices.any { reached(it) > read[it] }

    private fun fill(h: Float) {
        for (i in read.indices) {
            val to = reached(i)
            if (to > read[i]) read[i] = min(to, read[i] + h * .45f)
        }
    }

    private fun changed() {
        frame++
        if (p > 0f || pictured > 0f) picture++
        pictured = p
        covered = p > 0f
        veinsTappable = p > .97f && chosen < 0
        pastHalf = p > .5f
        page?.let { page ->
            var all = 0
            var done = 0f
            for (i in read.indices) {
                all += page.sectionLines[i]
                done += page.sectionLines[i] * read[i]
            }
            if (all > 0) percent = (done / all * 100f).roundToInt()
        }
    }
}

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
