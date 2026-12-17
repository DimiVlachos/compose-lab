package dev.dimvlachos.lab.core.presentation.components.crystalball

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class EventItem(val title: String, val venue: String)

internal sealed interface Suggestion {
    data class Event(val item: EventItem) : Suggestion

    data object Hints : Suggestion
}

internal enum class SlotPhase {
    Empty,
    Pending,
    Entering,
    Shown,
    Leaving,
}

internal enum class SweepResult {
    None,
    Stir,
    Clear,
}

internal enum class BallSound {
    Key,
    Tink,
    Shimmer,
    Swallow,
    Stir,
}

internal sealed interface Announcement {
    data class Count(val n: Int) : Announcement

    data object NoSuggestions : Announcement

    data class Picked(val title: String) : Announcement

    data object Cleared : Announcement
}

internal fun interface GlyphPlaces {
    fun at(text: String, index: Int): Offset?
}

@Stable
internal class Slot(val k: Int) {
    var item: Suggestion? by mutableStateOf(null)
        internal set

    var phase by mutableStateOf(SlotPhase.Empty)
        internal set

    var query by mutableStateOf("")
        internal set

    var picked by mutableStateOf(false)
        internal set

    val condense = Animatable(0f)

    val y = Animatable(0f)

    val room = Animatable(1f)

    // The row a handed-on row lands on, sinking in place under it.
    var ghost: EventItem? by mutableStateOf(null)
        internal set

    var ghostQuery by mutableStateOf("")
        internal set

    val ghostCondense = Animatable(0f)

    var anchor = Offset.Zero
        internal set

    internal var gen = 0
    internal var job: Job? = null
    internal var glide: Job? = null
    internal var fading: Job? = null
    internal var sunk = false
    internal var ghostJob: Job? = null
    internal var wisp: Wisp? = null
}

internal class Wisp(
    val slot: Slot,
    val dir: Int,
    val t0: Float,
    val dur: Float,
    val a0: Float,
    val spin: Float,
    var tx: Float,
    var ty: Float,
    val gen: Int,
) {
    var dying: Float? = null
        internal set
}

internal class Flight(
    val ch: Char,
    val sx: Float,
    val sy: Float,
    val t0: Float,
    val dur: Float,
    val peel: Boolean,
    val n: Int,
    val lift: Float,
) {
    var done = false
        internal set
}

private class FogTween(val from: Float, val to: Float, val t0: Float, val ms: Float)

private class Wipe(val scripted: Boolean, x: Float, y: Float) {
    var lx = x
    var ly = y
    var path = 0f
    var minX = x
    var maxX = x
}

@Stable
internal class CrystalBallState(
    val items: List<EventItem>,
    val field: TextFieldState,
    private val scope: CoroutineScope,
) {
    var reducedMotion = false

    private var rows by mutableIntStateOf(4)

    // The keyboard changes the room: a row it takes away or gives back fades, and the panel's
    // spring eases to the new height.
    var maxRows: Int
        get() = rows
        set(value) {
            if (value == rows) return
            rows = value
            nudge()
            for (s in slots) {
                val to = if (s.k < value) 1f else 0f
                if (s.room.targetValue == to) continue
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    if (reducedMotion) s.room.snapTo(to)
                    else s.room.animateTo(to, tween((360f * Soft).toInt(), 0, Ease))
                }
            }
        }

    val slots = List(4) { Slot(it) }

    private val _wisps = mutableListOf<Wisp>()
    val wisps: List<Wisp>
        get() = _wisps

    private val _flights = mutableListOf<Flight>()
    val flights: List<Flight>
        get() = _flights

    // Bumped every frame, so a draw block that reads it draws again without recomposing.
    var frame by mutableIntStateOf(0)
        private set

    var query = ""
        private set

    var reading: Job? = null
        private set

    var clearing by mutableStateOf(false)
        private set

    var hush by mutableStateOf(false)
        private set

    var announcement by mutableStateOf<Announcement?>(null)
        private set

    var activeSlot by mutableIntStateOf(-1)
        private set

    var activeChip by mutableIntStateOf(-1)
        private set

    var panelH by mutableFloatStateOf(0f)
        private set

    var onSound: ((BallSound, Int) -> Unit)? = null

    var glyphs: GlyphPlaces? = null

    var ball = Offset.Zero
        private set

    var ballR = 15f
        private set

    var now = 0f
        private set

    var glow = 0f
        private set

    var warm = 0f
        private set

    var fog = 0f
        private set

    var swirl = 0f
        private set

    // The mist's own clock, which eases to a stop at rest.
    var mist = 0f
        private set

    var focused = false
        set(value) {
            field = value
            nudge()
        }

    private var ambient = 0f
    private var amb = 0f
    private val wake = Channel<Unit>(Channel.CONFLATED)

    private var glowT = 0f
    private var glow1 = 0f
    private var warmT = 0f
    private var warm1 = 0f
    private var busyS = 0f
    private var fogV = 0f
    private var panelV = 0f
    private var acc = 0f
    private var lastTink = -1000f
    private var fogTween: FogTween? = null
    private var clearJob: Job? = null
    private var wipe: Wipe? = null

    val expanded: Boolean
        get() = slots.any { it.phase == SlotPhase.Entering || it.phase == SlotPhase.Shown }

    fun ballAt(center: Offset, r: Float) {
        ball = center
        ballR = r
        nudge()
    }

    fun anchorAt(k: Int, at: Offset) {
        slots[k].anchor = at
    }

    // A row takes a pick as soon as it shows at all, and goes on condensing: a tap made while it
    // was still mist used to only close the keyboard.
    fun pickable(slot: Slot): Boolean =
        slot.item != null &&
            slot.k < maxRows &&
            (slot.phase == SlotPhase.Shown ||
                (slot.phase == SlotPhase.Entering && slot.condense.value > .02f))

    fun onText(text: String) {
        if (text != query) setQuery(text)
    }

    private fun setQuery(v: String) {
        nudge()
        val prev = query
        query = v
        if (v.length > prev.length && v.startsWith(prev)) {
            for (i in prev.length until v.length) {
                onSound?.invoke(BallSound.Key, i)
                if (v[i] == ' ') continue
                val p = glyphs?.at(v, i) ?: continue
                flyIn(v[i], p.x, p.y, 0f, peel = true, n = i)
            }
        }
        slots.forEach { it.picked = false }
        setActive(-1, -1)
        if (clearing && v.isNotEmpty()) {
            clearJob?.cancel()
            clearJob = null
            clearing = false
            hush = false
            fogTween = null
        }
        reading?.cancel()
        if (v.isBlank()) {
            reading = null
            slots.forEach { leave(it, it.k * 50f) }
            return
        }
        reading = scope.launch {
            delay(if (reducedMotion) 0L else ReadMs)
            reading = null
            showFor(query)
        }
    }

    private fun flyIn(ch: Char, x: Float, y: Float, delay: Float, peel: Boolean, n: Int) {
        if (reducedMotion) return
        val d = hypot(x - ball.x, y - ball.y)
        _flights += Flight(ch, x, y, now + delay, (440f + d * 1.4f) * Soft, peel, n, 16f + d * .22f)
    }

    private fun absorb(n: Int) {
        glowT = min(1.4f, glowT + .32f)
        warmT = min(1f, warmT + .25f)
        if (now - lastTink >= 30f) {
            lastTink = now
            onSound?.invoke(BallSound.Tink, n)
        }
    }

    private fun showFor(q: String) {
        val found = match(items, q, maxRows)
        // Where each row is now, before any is handed on: a row handed on mid-glide or still
        // condensing goes on from there.
        val ys = slots.map { it.y.value }
        val cs = slots.map { it.condense.value }
        var waitLeave = 0f
        var entering = 0
        // A row that still matches but sits at a new index glides there instead of sinking and
        // rising again.
        val moves = mutableMapOf<Int, Int>()
        found.forEachIndexed { k, it ->
            if (it == Suggestion.Hints || slots[k].item == it) return@forEachIndexed
            val j = slots.indexOfFirst { o ->
                o.item == it &&
                    o.k < maxRows &&
                    (o.phase == SlotPhase.Shown ||
                        (o.phase == SlotPhase.Entering && o.condense.value > .5f))
            }
            if (j >= 0) moves[k] = j
        }
        val handed = moves.values.toSet()
        slots.forEachIndexed { k, s ->
            val keep =
                s.item != null &&
                    s.item == found.getOrNull(k) &&
                    (s.phase == SlotPhase.Shown || s.phase == SlotPhase.Entering)
            if (keep) {
                s.query = q
                return@forEachIndexed
            }
            if (k in moves) return@forEachIndexed
            if (k in handed) {
                s.gen++
                s.job?.cancel()
                s.glide?.cancel()
                s.phase = SlotPhase.Empty
                s.item = null
                s.wisp = null
                snap(s.condense, 0f)
                snap(s.y, 0f)
                return@forEachIndexed
            }
            if (s.phase != SlotPhase.Empty) {
                leave(s, k * 50f)
                waitLeave = 420f * Soft
            }
        }
        moves.forEach { (k, j) ->
            val s = slots[k]
            if (k !in handed) sink(s, cs[k], wisp = !(s.fading?.isActive == true && s.sunk))
            s.gen++
            s.job?.cancel()
            s.fading?.cancel()
            s.item = found[k]
            s.query = q
            s.picked = false
            s.phase = SlotPhase.Shown
            s.wisp = null
            val c = cs[j]
            s.job =
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    s.condense.snapTo(c)
                    if (!reducedMotion && c < 1f)
                        s.condense.animateTo(1f, tween(((1f - c) * CondenseMs).toInt(), 0, Ease))
                    s.condense.snapTo(1f)
                }
            s.glide?.cancel()
            val from = (j - k) * RowH + ys[j]
            s.glide =
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    s.y.snapTo(from)
                    if (!reducedMotion) s.y.animateTo(0f, tween((520f * Soft).toInt(), 0, Ease))
                    s.y.snapTo(0f)
                }
        }
        slots.forEachIndexed { k, s ->
            val it = found.getOrNull(k) ?: return@forEachIndexed
            if (s.item == it && (s.phase == SlotPhase.Shown || s.phase == SlotPhase.Entering))
                return@forEachIndexed
            if (k in moves) return@forEachIndexed
            enter(s, it, q, waitLeave + entering * 150f * Soft)
            entering++
        }
        val real = found.count { it is Suggestion.Event }
        if (found.isNotEmpty())
            say(if (real > 0) Announcement.Count(real) else Announcement.NoSuggestions)
    }

    private fun enter(s: Slot, item: Suggestion, q: String, delay: Float) {
        s.gen++
        val g = s.gen
        s.job?.cancel()
        s.phase = SlotPhase.Pending
        // A row still sinking from this slot sinks all the way first, so it neither freezes nor
        // vanishes.
        val sinking = s.fading
        s.job = scope.launch {
            delay(delay.toLong())
            sinking?.join()
            if (s.gen != g) return@launch
            s.item = item
            s.query = q
            s.picked = false
            s.phase = SlotPhase.Entering
            s.condense.snapTo(0f)
            if (reducedMotion) {
                s.condense.snapTo(1f)
                s.phase = SlotPhase.Shown
                return@launch
            }
            val dur = 980f * Soft
            val w =
                Wisp(
                    s,
                    1,
                    now,
                    dur,
                    (-PI * .5 + s.k * 1.3).toFloat(),
                    if (s.k % 2 == 1) -1f else 1f,
                    s.anchor.x,
                    s.anchor.y,
                    g,
                )
            s.wisp = w
            _wisps += w
            onSound?.invoke(BallSound.Shimmer, s.k)
            s.condense.animateTo(1f, tween(CondenseMs.toInt(), (dur * .6f).toInt(), Ease))
            if (s.gen == g) s.phase = SlotPhase.Shown
        }
    }

    private fun leave(s: Slot, delay: Float = 0f) {
        if (s.phase == SlotPhase.Empty || s.phase == SlotPhase.Leaving) return
        s.gen++
        val g = s.gen
        s.job?.cancel()
        if (s.phase == SlotPhase.Pending) {
            s.phase = if (s.fading?.isActive == true) SlotPhase.Leaving else SlotPhase.Empty
            return
        }
        s.phase = SlotPhase.Leaving
        if (reducedMotion) {
            s.phase = SlotPhase.Empty
            s.item = null
            snap(s.condense, 0f)
            return
        }
        s.sunk = false
        // Not cancelled when the slot is given its next row: that row waits for this one.
        s.fading = scope.launch {
            launch {
                delay((delay + 160f * Soft).toLong())
                sinkWisp(s, g)
            }
            launch {
                delay((delay + 400f * Soft).toLong())
                s.item = null
                s.picked = false
                if (s.phase == SlotPhase.Leaving) s.phase = SlotPhase.Empty
            }
            s.condense.animateTo(0f, tween((360f * Soft).toInt(), delay.toInt(), Ease))
        }
    }

    private fun sinkWisp(s: Slot, g: Int) {
        s.sunk = true
        _wisps +=
            Wisp(
                s,
                -1,
                now,
                860f * Soft,
                (-PI * .5 + s.k * 1.3).toFloat(),
                if (s.k % 2 == 1) -1f else 1f,
                s.anchor.x,
                s.anchor.y,
                g,
            )
    }

    // The row under a handed-on row sinks where it is, as a row that stops matching does, and its
    // wisp takes it back into the ball.
    private fun sink(s: Slot, from: Float, wisp: Boolean) {
        val item = (s.item as? Suggestion.Event)?.item ?: return
        if (from <= .01f || reducedMotion) return
        s.ghostJob?.cancel()
        s.ghost = item
        s.ghostQuery = s.query
        val g = s.gen
        s.ghostJob = scope.launch {
            if (wisp)
                launch {
                    delay((160f * Soft * from).toLong())
                    sinkWisp(s, g)
                }
            s.ghostCondense.snapTo(from)
            s.ghostCondense.animateTo(0f, tween((360f * Soft * from).toInt(), 0, Ease))
            s.ghost = null
        }
    }

    fun pick(k: Int): Boolean {
        val s = slots[k]
        val item = (s.item as? Suggestion.Event)?.item ?: return false
        if (!pickable(s)) return false
        nudge()
        reading?.cancel()
        reading = null
        setActive(-1, -1)
        query = item.title
        field.setTextAndPlaceCursorAtEnd(item.title)
        s.picked = true
        slots.forEach { if (it !== s) leave(it) }
        say(Announcement.Picked(item.title))
        return true
    }

    fun pickHint(word: String) {
        field.setTextAndPlaceCursorAtEnd(word)
        setQuery(word)
    }

    fun clear() {
        nudge()
        setActive(-1, -1)
        val v = query
        reading?.cancel()
        reading = null
        clearJob?.cancel()
        onSound?.invoke(BallSound.Stir, 0)
        if (reducedMotion) {
            query = ""
            field.clearText()
            slots.forEach { leave(it) }
            say(Announcement.Cleared)
            return
        }
        clearing = true
        fogTween = FogTween(fog, 1f, now, 320f * Soft)
        // The real glyphs leave the field on the same frame their copies start flying, so nothing
        // blinks.
        val places =
            v.indices.filter { v[it] != ' ' }.mapNotNull { i -> glyphs?.at(v, i)?.let { i to it } }
        hush = true
        query = ""
        field.clearText()
        slots.forEach { it.picked = false }
        places.forEachIndexed { j, (i, p) ->
            flyIn(v[i], p.x, p.y, j * 42f * Soft, peel = false, n = i)
        }
        slots.forEach { leave(it, 60f + it.k * 70f) }
        if (v.isNotEmpty() || slots.any { it.phase != SlotPhase.Empty })
            onSound?.invoke(BallSound.Swallow, 0)
        val hold = max(places.size * 42f + 700f, 900f) * Soft
        clearJob = scope.launch {
            delay(hold.toLong())
            hush = false
            fogTween = FogTween(fog, 0f, now, 1000f * Soft)
            delay((1000f * Soft).toLong())
            fogTween = null
            clearing = false
            if (v.isNotEmpty()) say(Announcement.Cleared)
        }
    }

    fun moveActive(down: Boolean) {
        val options = buildList {
            for (s in slots) {
                if (!pickable(s)) continue
                if (s.item == Suggestion.Hints) HintWords.indices.forEach { add(s.k to it) }
                else add(s.k to -1)
            }
        }
        if (options.isEmpty()) return
        nudge()
        var i = options.indexOf(activeSlot to activeChip)
        i = if (down) (i + 1) % options.size else if (i <= 0) options.size - 1 else i - 1
        setActive(options[i].first, options[i].second)
    }

    fun pickActive(): Boolean {
        val k = activeSlot
        if (k < 0) return false
        val s = slots[k]
        if (!pickable(s)) return false
        if (s.item == Suggestion.Hints) {
            pickHint(HintWords[activeChip.coerceIn(0, HintWords.lastIndex)])
            return true
        }
        return pick(k)
    }

    private fun setActive(slot: Int, chip: Int) {
        activeSlot = slot
        activeChip = chip
    }

    private fun say(a: Announcement) {
        announcement = a
    }

    // The strip left of the ball, out to the screen's edge, counts too: the system's back gesture
    // is kept off it, so a sweep that starts there must be the ball's.
    fun onBall(x: Float, y: Float): Boolean {
        val reach = ballR + 22f
        return hypot(x - ball.x, y - ball.y) <= reach || (x < ball.x && abs(y - ball.y) <= reach)
    }

    fun sweepDown(x: Float, y: Float, scripted: Boolean = false): Boolean {
        if (!onBall(x, y)) {
            if (!scripted) wipe = null
            return false
        }
        wipe = Wipe(scripted, x, y)
        nudge()
        return true
    }

    fun sweepMove(x: Float, y: Float, scripted: Boolean = false) {
        val w = wipe ?: return
        if (w.scripted != scripted) return
        w.path += hypot(x - w.lx, y - w.ly)
        w.lx = x
        w.ly = y
        w.minX = min(w.minX, x)
        w.maxX = max(w.maxX, x)
        if (!clearing) fog = max(fog, smooth(0f, 1f, w.path / 70f) * .9f)
        glowT = min(1.2f, glowT + .02f)
    }

    fun sweepUp(scripted: Boolean = false): SweepResult {
        val w = wipe ?: return SweepResult.None
        if (w.scripted != scripted) return SweepResult.None
        wipe = null
        nudge()
        return when {
            w.path >= SweepPath || w.maxX - w.minX >= SweepAcross -> {
                clear()
                SweepResult.Clear
            }
            w.path < 8f -> {
                glowT = min(1.2f, glowT + .25f)
                onSound?.invoke(BallSound.Stir, 0)
                SweepResult.None
            }
            else -> SweepResult.Stir
        }
    }

    fun sweepCancel(scripted: Boolean = false) {
        if (wipe?.scripted == scripted) wipe = null
    }

    private fun nudge() {
        wake.trySend(Unit)
    }

    private fun quiet() =
        !focused &&
            query.isEmpty() &&
            reading == null &&
            !clearing &&
            wipe == null &&
            _flights.isEmpty() &&
            _wisps.isEmpty() &&
            panelH == 0f &&
            slots.all { it.phase == SlotPhase.Empty && it.ghost == null }

    private fun settled() =
        ambient == 0f &&
            fogTween == null &&
            fog < Rest &&
            abs(fogV) < Rest &&
            max(glowT, max(glow1, glow)) < Still &&
            max(warmT, max(warm1, warm)) < Still &&
            busyS < Still &&
            quiet()

    // At rest the frames stop: the loop sleeps until a touch, a key or a focus change wakes it.
    suspend fun animate() {
        var last = -1L
        while (true) {
            if (settled()) {
                wake.tryReceive()
                wake.receive()
                last = -1L
            }
            withFrameNanos { t ->
                if (last >= 0) advance(((t - last) / 1e6f).coerceAtLeast(0f))
                last = t
            }
        }
    }

    // The clock keeps the frames' time, as the rows' condense and the timers do, so a long frame
    // can't leave the wisps late. Only the springs' catch-up is capped.
    fun advance(ms: Float) {
        now += ms
        val dt = min(ms, 150f) / 1000f
        ambient =
            if (quiet()) max(0f, ambient - dt / AmbientS) else min(1f, ambient + dt / AmbientS)
        amb = ease(ambient)
        mist += dt * amb
        acc += dt
        while (acc >= Step) {
            step(Step)
            acc -= Step
        }
        for (i in _flights.indices.reversed()) {
            val p = _flights[i]
            if (now - p.t0 >= p.dur && !p.done) {
                p.done = true
                absorb(p.n)
            }
            if (p.done) _flights.removeAt(i)
        }
        for (i in _wisps.indices.reversed()) {
            val w = _wisps[i]
            val q = ((now - w.t0) / w.dur).coerceIn(0f, 1f)
            // A wisp whose row was dropped before it landed fades where it is instead of arriving
            // at an empty row.
            if (w.dir > 0 && w.gen != w.slot.gen && w.dying == null) w.dying = now
            if (w.dir > 0 && w.dying == null) {
                w.tx = w.slot.anchor.x
                w.ty = w.slot.anchor.y
            }
            if (q >= 1f || dyingFade(w) <= 0f) {
                _wisps.removeAt(i)
                if (w.dir < 0) absorb(w.slot.k + 3)
            }
        }
        updatePanel(ms / 1000f)
        if (activeSlot >= 0 && !pickable(slots[activeSlot])) setActive(-1, -1)
        frame++
    }

    fun dyingFade(w: Wisp): Float {
        val d = w.dying ?: return 1f
        return 1f - smooth(0f, 1f, (now - d) / (300f * Soft))
    }

    private fun step(dt: Float) {
        glowT *= exp(-dt * 1.4f)
        warmT *= exp(-dt * .6f)
        val k = 1 - exp(-dt * 14f)
        glow1 += (glowT - glow1) * k
        glow += (glow1 - glow) * k
        warm1 += (warmT - warm1) * k
        warm += (warm1 - warm) * k
        val tw = fogTween
        if (tw != null) {
            val p = if (tw.ms > 0f) ((now - tw.t0) / tw.ms).coerceIn(0f, 1f) else 1f
            fog = tw.from + (tw.to - tw.from) * ease(p)
            fogV = 0f
        } else if (!clearing && wipe == null) {
            // After a touch that did not clear, the fog settles on a critically damped spring: it
            // eases off instead of dropping away.
            val w = 3.2f
            fogV += (-w * w * fog - 2 * w * fogV) * dt
            fog = max(0f, fog + fogV * dt)
        } else fogV = 0f
        val busy = (if (reading != null) 1f else 0f) + _wisps.size * .25f
        busyS += (busy - busyS) * (1 - exp(-dt * 3f))
        swirl += dt * (.55f * amb + glow * 1.6f + busyS * 1.4f + fog * 2.2f)
    }

    // A critically damped spring: it starts from rest and carries its speed when a new row
    // retargets it, so there is no leap and no stop-start.
    private fun updatePanel(dt: Float) {
        var lastUsed = -1
        for (s in slots) {
            val w = s.wisp
            val arriving = s.phase == SlotPhase.Entering && w != null && now - w.t0 < w.dur * .3f
            if (
                s.phase != SlotPhase.Empty &&
                    (s.phase != SlotPhase.Pending || s.fading?.isActive == true) &&
                    !arriving &&
                    s.k < maxRows
            )
                lastUsed = s.k
        }
        val target =
            if (lastUsed >= 0)
                (0..lastUsed).sumOf { heightOf(slots[it]).toDouble() }.toFloat() +
                    PanelPadTop +
                    FooterH
            else 0f
        if (reducedMotion) {
            panelH = target
            panelV = 0f
            return
        }
        var h = panelH
        var t = dt
        while (t > 0f) {
            val st = min(t, 1f / 120f)
            val w = 10f
            panelV += (w * w * (target - h) - 2 * w * panelV) * st
            h += panelV * st
            t -= 1f / 120f
        }
        if (abs(h - target) < .3f && abs(panelV) < 2f) {
            h = target
            panelV = 0f
        }
        panelH = h
    }

    fun heightOf(s: Slot) = if (s.item == Suggestion.Hints) HintRowH else RowH

    private fun snap(a: Animatable<Float, *>, v: Float) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { a.snapTo(v) }
    }

    internal companion object {
        const val Soft = 1.3f

        const val ReadMs = 560L

        private const val CondenseMs = 980f * Soft * .4f + 300f

        const val RowH = 54f
        const val HintRowH = 84f
        const val PanelPadTop = 6f
        const val FooterH = 40f

        const val SweepPath = 40f
        const val SweepAcross = 32f

        val HintWords = listOf("pumpkin", "ghost", "cider")

        private const val Step = 1f / 120f
        private const val AmbientS = 1f
        private const val Rest = .002f
        private const val Still = .01f

        private val Splits = Regex("[\\s&-]+")

        fun match(items: List<EventItem>, q: String, maxRows: Int): List<Suggestion> {
            val qq = q.trim().lowercase()
            if (qq.isEmpty()) return emptyList()
            val hits = items.filter {
                val lo = it.title.lowercase()
                lo.split(Splits).any { w -> w.startsWith(qq) } || lo.startsWith(qq)
            }
            return if (hits.isNotEmpty()) hits.take(maxRows).map { Suggestion.Event(it) }
            else listOf(Suggestion.Hints)
        }

        fun markOf(title: String, q: String): IntRange? {
            val qq = q.trim().lowercase()
            if (qq.isEmpty()) return null
            val lo = title.lowercase()
            if (lo.startsWith(qq)) return qq.indices
            var i = lo.indexOf(qq)
            while (i > 0) {
                val before = lo[i - 1]
                if (before.isWhitespace() || before == '&' || before == '-')
                    return i until i + qq.length
                i = lo.indexOf(qq, i + 1)
            }
            return null
        }

        fun rowsFor(avail: Float) = floor(avail / RowH).toInt().coerceIn(2, 4)

        fun ease(p: Float) = if (p < .5f) 2 * p * p else 1 - (-2 * p + 2).pow(2) / 2

        fun ease3(p: Float) = if (p < .5f) 4 * p * p * p else 1 - (-2 * p + 2).pow(3) / 2

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }

        val Ease = Easing { ease(it) }

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    }
}
