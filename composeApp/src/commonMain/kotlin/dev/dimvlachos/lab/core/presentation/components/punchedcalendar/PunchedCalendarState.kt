package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class CalendarSound {
    Fold,
    Open,
    Grab,
    Stack,
    Cut,
    Tick,
    Pat,
    Pick,
}

internal sealed interface CalendarSpeech {
    data object Folded : CalendarSpeech

    data object Rule : CalendarSpeech

    data object When : CalendarSpeech

    data object Saved : CalendarSpeech

    data class Folds(val everyOther: Boolean) : CalendarSpeech

    data class Skip(val cell: CalendarCell, val skipped: Boolean) : CalendarSpeech

    data class AlreadyPunched(val day: Int) : CalendarSpeech
}

internal enum class CalendarHint {
    FoldUp,
    TapHole,
    PressDay,
    PullDown,
    NextEveryWeek,
    NextEveryOther,
}

@Immutable internal data class HoleState(val cell: CalendarCell, val skipped: Boolean)

private const val SubStep = 1f / 120
private const val LongestStep = .15f
private const val Pi = PI.toFloat()

private const val Slop = 9f
private const val Flat = .05f
private const val Stacked = .93f
private const val Caught = .03f
private const val Spring = 7.2f
private const val Fastest = 3.2f
private const val FlickMillis = 260f
private const val PunchAfter = .42f
private const val MorphSeconds = .55f
private const val RestFold = .035f
private const val PinchTravel = 150f
private const val TickGapMillis = 40f

private class Gesture(
    val id: Long,
    val startX: Float,
    val startY: Float,
    var was: Float?,
    val startedAt: Float,
) {
    var kind: Kind? = null
    var x = startX
    var y = startY
    var day = 0
    var toolY = 0f
    var held = 0f
    var cut = false
    var dot: PaperDot? = null
    var row = 0f
    var offset = 0f
    var startFold = 0f

    enum class Kind {
        Press,
        Fold,
        Rub,
        Held,
    }
}

private class Pinch(
    val first: Long,
    var firstAt: Offset,
    val second: Long,
    var secondAt: Offset,
    val startFold: Float,
) {
    val startApart = (firstAt - secondAt).getDistance()
}

// Positions are in the dp of the stage given to `resize`, which has to be called first.
@Stable
internal class PunchedCalendarState(val event: CalendarCell) {
    var onSound: (CalendarSound) -> Unit = {}
    var onSpeech: (CalendarSpeech) -> Unit = {}
    var reducedMotion = false

    val scene = PageScene()

    var frame by mutableIntStateOf(0)
        private set

    var rule by mutableStateOf(repeatRule(scene.holes))
        private set

    var holes by mutableStateOf(emptyList<HoleState>())
        private set

    var hint by mutableStateOf(CalendarHint.FoldUp)
        private set

    var everyOther by mutableStateOf(false)
        private set

    var selected by mutableStateOf(event)
        private set

    var folded by mutableStateOf(false)
        private set

    var stacked by mutableStateOf(false)
        private set

    // [foldSet] as the stack last showed it. Without motion it can change while [stacked] stays.
    var stackedSet by mutableStateOf(FoldSet.Weekly)
        private set

    var open by mutableStateOf(true)
        private set

    var saved by mutableStateOf(false)
        private set

    var settled by mutableStateOf(true)
        private set

    val foldSet: FoldSet
        get() = scene.foldSet

    var f = 0f
        private set

    lateinit var stage: CalendarStage
        private set

    private var sized = false
    private var clock = 0f
    private var velocity = 0f
    private var to: Float? = 0f
    private var want: Float? = null
    private var refold = false
    private var crease = 0f
    private var creaseTo = 0f

    // The creases move from one set to another: 0 is [morphFrom], 1 is [morphTo].
    private var morphFrom = FoldSet.Weekly
    private var morphTo = FoldSet.Weekly
    private var morph = 1f

    private var gesture: Gesture? = null
    private var pinch: Pinch? = null
    private var backFrom: Float? = null
    private var toolPunching = 0f
    private var lastDot = 0
    private var lastTick = -TickGapMillis

    private val work = FoldedPage()
    private val spot = Projected()
    private val hit = PaperHit()

    private val holesAt: Array<PunchedHole?>
        get() = scene.holes

    private val dots: ArrayList<PaperDot>
        get() = scene.dots

    private val target: FoldSet
        get() = FoldSet.of(everyOther, selected.week)

    private val goingUp: Boolean
        get() = to?.let { it > .5f } ?: (f > .5f)

    private val busy: Boolean
        get() = gesture?.kind == Gesture.Kind.Fold || pinch != null || backFrom != null

    fun resize(next: CalendarStage) {
        if (sized && stage.sameAs(next)) return
        stage = next
        if (!sized) {
            sized = true
            scene.ringWeek = selected.week
            scene.ringDay = selected.day
            settle()
            return
        }
        val held = gesture?.takeIf { it.kind == Gesture.Kind.Held }?.dot
        gesture = null
        pinch = null
        backFrom = null
        for (dot in dots) {
            when (dot.place) {
                DotPlace.Tray,
                DotPlace.Falling -> {
                    dot.place = DotPlace.Tray
                    dot.slot = slot(dot)
                    dot.x = dot.slot.x
                    dot.y = dot.slot.y
                    dot.flip = 0f
                    dot.front = false
                }
                DotPlace.Home -> arrive(dot)
                else -> Unit
            }
        }
        held?.let { drop(it, 0f, front = false) }
        want = null
        if (to == null) to = if (f > .5f) 1f else 0f
        if (to == 1f) landCreases()
        settle()
    }

    fun step(seconds: Float) {
        var left = seconds.coerceIn(0f, LongestStep)
        while (left > 1e-6f) {
            val dt = min(left, SubStep)
            left -= dt
            advance(dt)
        }
        settle()
    }

    fun down(x: Float, y: Float, id: Long) {
        if (pinch != null) return
        val current = gesture
        if (current != null) {
            val second =
                current.id != id &&
                    current.kind != Gesture.Kind.Held &&
                    stage.onSheet(x, y) &&
                    stage.onSheet(current.x, current.y)
            if (!second) return
            gesture = null
            pinch = Pinch(current.id, Offset(current.x, current.y), id, Offset(x, y), f)
            to = null
            want = f
            refold = false
            toolPunching = 0f
            settle()
            return
        }
        if (!stage.onSheet(x, y)) return
        val next = Gesture(id, x, y, to, clock)
        gesture = next
        if (f > Caught && f < Stacked) {
            val was = if (velocity == 0f) next.was else if (velocity > 0) 1f else 0f
            startFold(next, x, y)
            next.was = was
            velocity = 0f
        } else if (f >= Stacked && stage.onStack(foldSet, y)) {
            next.kind = Gesture.Kind.Press
            next.day = stage.colAt(x)
            next.toolY = stage.toolY(foldSet, y)
            if (scene.toolShown < .05f) scene.toolX = stage.colX(next.day)
        } else if (f < Flat) {
            next.dot = dotNear(x, y)
        }
        settle()
    }

    fun move(x: Float, y: Float, id: Long) {
        val two = pinch
        if (two != null) {
            when (id) {
                two.first -> two.firstAt = Offset(x, y)
                two.second -> two.secondAt = Offset(x, y)
                else -> return
            }
            val apart = (two.firstAt - two.secondAt).getDistance()
            want = (two.startFold + (two.startApart - apart) / PinchTravel).coerceIn(0f, 1f)
            settle()
            return
        }
        val current = gesture?.takeIf { it.id == id } ?: return
        val from = current.x
        current.x = x
        current.y = y
        if (current.kind == null || current.kind == Gesture.Kind.Press) {
            val dx = x - current.startX
            val dy = y - current.startY
            if (hypot(dx, dy) < Slop) return
            val dot = current.dot
            when {
                dot != null && dot.place == DotPlace.Tray && dy < 0 -> {
                    current.kind = Gesture.Kind.Held
                    dot.place = DotPlace.Held
                    dot.front = true
                    onSound(CalendarSound.Pick)
                }
                current.kind == Gesture.Kind.Press && abs(dx) > abs(dy) -> {
                    if (current.cut) return
                    current.kind = Gesture.Kind.Rub
                    scene.rubX = current.startX
                    toolPunching = 0f
                    rub(current.startX, x)
                    settle()
                    return
                }
                abs(dy) >= abs(dx) * .8f -> {
                    val towards = if (dy < 0) -1f else 1f
                    startFold(current, x, y - towards * min(Slop, abs(dy)))
                }
                else -> return
            }
        }
        when (current.kind) {
            Gesture.Kind.Fold -> want = solve(stage, foldSet, y + current.offset, current.row, work)
            Gesture.Kind.Rub -> rub(from, x)
            Gesture.Kind.Held ->
                current.dot?.let {
                    it.x = x
                    it.y = y - 30
                    it.size = 1.15f
                }
            else -> Unit
        }
        settle()
    }

    fun up(x: Float, y: Float, id: Long) {
        val two = pinch
        if (two != null) {
            if (id != two.first && id != two.second) return
            pinch = null
            release(null, two.startFold)
            settle()
            return
        }
        val current = gesture?.takeIf { it.id == id } ?: return
        gesture = null
        when (current.kind) {
            Gesture.Kind.Press ->
                if (!current.cut) {
                    toolPunching = .2f
                    scene.toolX = stage.colX(current.day)
                    punch(current.day, current.y)
                }
            Gesture.Kind.Held -> current.dot?.let { putDown(it, x, y) }
            Gesture.Kind.Fold -> {
                val asked = want ?: f
                if (abs(asked - current.startFold) < .02f && abs(y - current.startY) < 8) {
                    release(current.was, .5f)
                } else {
                    // A quick flick decides, even when the page has not caught up with the finger.
                    val flick =
                        abs(asked - current.startFold) > .12f &&
                            clock - current.startedAt < FlickMillis
                    val towards = if (y < current.startY) 1f else 0f
                    release(if (flick) towards else null, current.startFold)
                }
            }
            null -> if (f < Flat) tap(x, y)
            Gesture.Kind.Rub -> Unit
        }
        settle()
    }

    fun cancel(id: Long) {
        val nearer = if ((want ?: f) > .5f) 1f else 0f
        if (pinch != null) {
            pinch = null
            release(nearer, .5f)
        } else {
            val current = gesture?.takeIf { it.id == id } ?: return
            gesture = null
            if (current.kind == Gesture.Kind.Fold) release(nearer, .5f)
            if (current.kind == Gesture.Kind.Held) current.dot?.let { drop(it, 0f, front = true) }
        }
        settle()
    }

    fun iron() {
        creaseTo = 0f
        settle()
    }

    fun toggleFold() {
        if (gesture != null || pinch != null) return
        val up = !(refold || goingUp)
        refold = false
        setFold(up)
        settle()
    }

    fun chooseEveryOther(on: Boolean) {
        if (gesture != null || pinch != null || on == everyOther) return
        val again = refold || goingUp
        everyOther = on
        refold = again
        if (again) to = 0f
        onSound(CalendarSound.Fold)
        onSpeech(CalendarSpeech.Folds(on))
        if (reducedMotion) {
            snapMorph()
            if (again) {
                to = 1f
                f = 1f
                velocity = 0f
                refold = false
            }
        }
        updateHint()
        settle()
    }

    fun punchDay(day: Int) {
        if (gesture != null || pinch != null) return
        punch(day, stage.stackTop(foldSet) + stage.week / 2)
        settle()
    }

    fun clearDay(day: Int) {
        heal(listOf(day))
        settle()
    }

    fun clearRule() {
        heal((0 until January2027.Days).toList())
        settle()
    }

    fun toggleSkip(cell: CalendarCell) {
        holesAt[cell.index]?.let(::toggle)
        settle()
    }

    fun select(cell: CalendarCell) {
        if (!rule.isEmpty) return
        if (cell != selected) saved = false
        selected = cell
        onSound(CalendarSound.Pick)
        refresh()
        onSpeech(CalendarSpeech.When)
        settle()
    }

    fun save() {
        saved = true
        onSound(CalendarSound.Pick)
        onSpeech(CalendarSpeech.Saved)
    }

    fun backTo(progress: Float) {
        val from =
            backFrom
                ?: f.also {
                    gesture = null
                    pinch = null
                    backFrom = it
                    to = null
                    refold = false
                }
        want = from * (1 - .45f * progress.coerceIn(0f, 1f))
        settle()
    }

    fun backDone() {
        gesture = null
        pinch = null
        backFrom = null
        refold = false
        setFold(false)
        settle()
    }

    fun backCancelled() {
        if (backFrom == null) return
        backFrom = null
        setFold(true)
        settle()
    }

    private fun setFold(up: Boolean) {
        // A change of creases that is still under way finishes first, and folds after.
        if (up && morphPending()) {
            refold = true
            to = 0f
            want = null
            return
        }
        to = if (up) 1f else 0f
        want = null
        if (up) creaseTo = 1f
        onSound(if (up) CalendarSound.Fold else CalendarSound.Open)
        onSpeech(if (up) CalendarSpeech.Folded else CalendarSpeech.Rule)
        if (reducedMotion) {
            f = if (up) 1f else 0f
            velocity = 0f
            finish()
        }
        updateHint()
    }

    private fun morphPending(): Boolean =
        foldSet != target || (morphFrom != morphTo && morph > 0 && morph < 1)

    private fun snapMorph() {
        morphFrom = target
        morphTo = target
        morph = 1f
        showMorph()
    }

    // The creases only move on an open page, so one about to stack keeps the size it shows.
    private fun landCreases() {
        if (!morphPending()) return
        everyOther = foldSet.everyOther
        snapMorph()
    }

    private fun showMorph() {
        scene.foldSet = if (morph > .5f) morphTo else morphFrom
        val eased = ease(morph)
        for (i in scene.marks.indices) {
            scene.marks[i] = lerp(morphFrom.marks[i], morphTo.marks[i], eased)
        }
    }

    private fun startFold(current: Gesture, x: Float, y: Float) {
        current.kind = Gesture.Kind.Fold
        // The page was chosen on a day of another week, and it is too late to move its creases.
        if (f < Flat && foldSet.everyOther == everyOther && foldSet != target) snapMorph()
        val tail = foldSet.tailRow
        var row = tail
        // Hold the paper where it was taken. Rows near the top hardly move, so they borrow the
        // pull of the middle.
        if (f < .9f) {
            work.fold(stage, shownFold(), foldSet)
            for (i in 0 until work.size) {
                if (work.hit(work[i], stage.cx, y, hit)) {
                    row = hit.row.coerceIn(min(3f, tail), tail)
                    break
                }
            }
        }
        current.row = row
        current.offset = work.fold(stage, f, foldSet).screenY(row) - y
        to = null
        refold = false
        want = f
        toolPunching = 0f
        current.startFold = f
        onSound(CalendarSound.Grab)
    }

    private fun release(direction: Float?, from: Float) {
        val asked = want ?: f
        want = null
        val past =
            when {
                from > .9f -> .86f
                from < .1f -> .3f
                else -> .5f
            }
        val next =
            direction
                ?: if (abs(velocity) > .9f && abs(asked - f) < .35f) {
                    if (velocity > 0) 1f else 0f
                } else if (asked > past) 1f else 0f
        if (next == 1f) landCreases()
        to = next
        if (next != f) onSound(if (next == 1f) CalendarSound.Fold else CalendarSound.Open)
        if (reducedMotion) {
            f = next
            velocity = 0f
        }
        updateHint()
    }

    private fun tap(x: Float, y: Float) {
        val cell = stage.cellAt(x, y) ?: return
        val hole = holesAt[cell.index]
        if (hole != null) toggle(hole) else select(cell)
    }

    private fun punch(day: Int, y: Float) {
        if (f < Stacked) return
        val set = foldSet
        val x = stage.colX(day)
        val at = stage.toolY(set, y) + if (stage.week < 46) stage.week * .04f else 0f
        var dropped = 0
        var changed = false
        val struck = mutableSetOf<Int>()
        punchThrough(stage, set, y, work) { row ->
            val week = floor(row).toInt().coerceIn(0, January2027.Weeks - 1)
            val cell = CalendarCell(week, day)
            struck += cell.index
            val old = holesAt[cell.index]
            if (old != null && !old.healing && !old.skipped) {
                if (old.cutWith != set) {
                    old.cutWith = set
                    changed = true
                }
                return@punchThrough
            }
            val hole =
                if (old != null) {
                    old.healing = false
                    old.skipped = false
                    old.fill = 0f
                    old.seam = 1f
                    old.open = 1f
                    old.cutWith = set
                    old.dot.x = x
                    old.dot.y = at
                    old.dot.flip = 0f
                    old
                } else {
                    val dot = PaperDot(++lastDot)
                    dot.x = x
                    dot.y = at
                    val cut = PunchedHole(cell, row - week, dot, set)
                    dot.hole = cut
                    holesAt[cell.index] = cut
                    dots += dot
                    cut
                }
            drop(hole.dot, .04f + dropped * .055f, front = false)
            dropped++
        }
        // The first punch after a change of size mends what the old folds left.
        var mended = 0
        for (hole in holesAt) {
            if (hole == null || hole.healing) continue
            if (hole.cell.index in struck || hole.cutWith == set) continue
            mend(hole, mended++)
        }
        changed = changed || dropped > 0 || mended > 0
        onSound(if (dropped > 0) CalendarSound.Cut else CalendarSound.Pick)
        if (reducedMotion) finish()
        if (changed) changedRule() else refresh()
        updateHint()
        if (!changed) onSpeech(CalendarSpeech.AlreadyPunched(day))
    }

    private fun mend(hole: PunchedHole, order: Int) {
        hole.healing = true
        val dot = hole.dot
        if (dot.place == DotPlace.Held) gesture = null
        if (dot.place != DotPlace.In && dot.place != DotPlace.Home) {
            fly(dot, hole, order * .05f)
        }
    }

    private fun heal(days: List<Int>) {
        var mended = 0
        for (day in days) {
            for (week in 0 until January2027.Weeks) {
                val hole = holesAt[CalendarCell(week, day).index] ?: continue
                if (!hole.healing) mend(hole, mended++)
            }
        }
        if (mended == 0) return
        if (reducedMotion) finish()
        changedRule()
        updateHint()
    }

    private fun rub(from: Float, to: Float) {
        val reach = stage.cellWidth * .3f
        val crossed =
            (0 until January2027.Days).filter {
                val x = stage.colX(it)
                x > min(from, to) - reach && x < max(from, to) + reach
            }
        heal(crossed)
    }

    private fun toggle(hole: PunchedHole) {
        if (hole.healing) return
        val dot = hole.dot
        hole.skipped = !hole.skipped
        if (hole.skipped) {
            fly(dot, hole, 0f)
        } else {
            if (dot.place == DotPlace.In) {
                cellAt(hole)
                dot.x = spot.x
                dot.y = spot.y
                dot.turn = 0f
                dot.flip = 0f
            }
            hole.fill = 0f
            drop(dot, 0f, front = true)
        }
        onSound(CalendarSound.Pick)
        if (reducedMotion) finish()
        changedRule()
        onSpeech(CalendarSpeech.Skip(hole.cell, hole.skipped))
        updateHint()
    }

    private fun putDown(dot: PaperDot, x: Float, y: Float) {
        var nearest: PunchedHole? = null
        var reach = 44f
        for (hole in holesAt) {
            if (hole == null || hole.skipped || hole.healing) continue
            cellAt(hole)
            val away = min(hypot(spot.x - dot.x, spot.y - dot.y), hypot(spot.x - x, spot.y - y))
            if (away < reach) {
                reach = away
                nearest = hole
            }
        }
        dot.size = 1f
        val into = nearest
        if (into == null) {
            drop(dot, 0f, front = true)
            return
        }
        // The dot in the hand goes into this hole, and the hole's own takes its place.
        val own = into.dot
        val other = dot.hole
        if (own !== dot && other != null) {
            other.dot = own
            own.hole = other
            into.dot = dot
            dot.hole = into
        }
        dot.place = DotPlace.Tray
        toggle(into)
    }

    private fun cellAt(hole: PunchedHole) {
        work.fold(stage, shownFold(), foldSet)
        work.onPaper(stage.colX(hole.cell.day), hole.cell.week + hole.v, spot)
    }

    private fun dotNear(x: Float, y: Float): PaperDot? {
        var nearest: PaperDot? = null
        var reach = 26f
        for (dot in dots) {
            if (dot.place != DotPlace.Tray) continue
            val away = hypot(dot.x - x, dot.y - y)
            if (away < reach) {
                reach = away
                nearest = dot
            }
        }
        return nearest
    }

    // The lowest free-looking place on the ledge near where the dot leaves from.
    private fun slot(dot: PaperDot): Offset {
        val radius = stage.dotRadius
        val base = stage.ledge - 4 - radius * .98f
        val low = stage.pageLeft + 14
        val high = stage.pageLeft + stage.pageWidth - 14
        val wanted = dot.x.coerceIn(low, high)
        var bestX = wanted
        var bestY = base
        var best = Float.MAX_VALUE
        for (i in 0 until 26) {
            val u = ((dot.id * 7 + i * 11) % 26) / 25f
            val x = (wanted + (u - .5f) * 210).coerceIn(low, high)
            var y = base
            for (other in dots) {
                val resting = other.place == DotPlace.Tray || other.place == DotPlace.Falling
                if (other === dot || !resting || other.slot == Offset.Unspecified) continue
                val dx = abs(other.slot.x - x)
                val apart = 1.5f * radius
                if (dx < apart) {
                    y = min(y, other.slot.y - sqrt(apart * apart - dx * dx) * .72f)
                }
            }
            val cost =
                (base - y) * 2.2f + abs(x - wanted) * .12f + ((dot.id * 13 + i * 17) % 23) * 1.1f
            if (cost < best) {
                best = cost
                bestX = x
                bestY = y
            }
        }
        return Offset(bestX, max(bestY, stage.bottom + radius * .55f))
    }

    private fun drop(dot: PaperDot, delay: Float, front: Boolean) {
        dot.place = DotPlace.Falling
        dot.front = front
        dot.slot = Offset.Unspecified
        dot.slot = slot(dot)
        dot.fromX = dot.x
        dot.fromY = dot.y
        dot.elapsed = -delay
        dot.duration = sqrt(2 * max(20f, dot.slot.y - dot.y) / 1500) + .1f
        dot.fromTurn = dot.turn
        dot.fromFlip = dot.flip
        dot.size = 1f
    }

    private fun fly(dot: PaperDot, hole: PunchedHole, delay: Float) {
        dot.place = DotPlace.Home
        hole.dot = dot
        dot.hole = hole
        dot.front = false
        dot.fromX = dot.x
        dot.fromY = dot.y
        dot.elapsed = -delay
        dot.duration = .62f
        dot.fromTurn = dot.turn
        dot.fromFlip = dot.flip
    }

    private fun arrive(dot: PaperDot) {
        dot.place = DotPlace.In
        dot.flip = 0f
        dot.size = 1f
        dot.hole?.let {
            it.fill = 1f
            it.seam = 1f
        }
    }

    private fun finish() {
        for (dot in dots) {
            if (dot.place == DotPlace.Falling) {
                dot.place = DotPlace.Tray
                dot.x = dot.slot.x
                dot.y = dot.slot.y
                dot.flip = 0f
                dot.front = false
            }
            if (dot.place == DotPlace.Home) arrive(dot)
        }
        for (hole in holesAt) {
            hole ?: continue
            hole.open = 1f
            if (hole.healing) remove(hole)
        }
    }

    private fun remove(hole: PunchedHole) {
        holesAt[hole.cell.index] = null
        dots.remove(hole.dot)
    }

    private fun tick() {
        if (clock - lastTick < TickGapMillis) return
        lastTick = clock
        onSound(CalendarSound.Tick)
    }

    private fun stepDots(dt: Float) {
        for (dot in dots) {
            if (dot.place != DotPlace.Falling && dot.place != DotPlace.Home) continue
            dot.elapsed += dt
            if (dot.elapsed <= 0) continue
            val p = min(1f, dot.elapsed / dot.duration)
            if (dot.place == DotPlace.Falling) {
                val sway = ((dot.id * 37) % 17 - 8).toFloat()
                dot.y = lerp(dot.fromY, dot.slot.y, p * p)
                dot.x =
                    lerp(dot.fromX, dot.slot.x, smooth(0f, 1f, p)) +
                        sin(p * 9 + dot.id) * sway * p * (1 - p) * 2.4f
                dot.flip = lerp(dot.fromFlip, Pi * (2 + dot.id % 2), p)
                dot.turn = lerp(dot.fromTurn, ((dot.id * 29) % 20 - 10) / 20f, p)
                if (dot.front && dot.y > stage.bottom + 2) dot.front = false
                if (p >= 1) {
                    dot.place = DotPlace.Tray
                    dot.flip = 0f
                    dot.front = false
                    tick()
                }
            } else {
                val hole = dot.hole ?: continue
                val e = ease(p)
                cellAt(hole)
                dot.front = true
                dot.x = lerp(dot.fromX, spot.x, e)
                dot.y = lerp(dot.fromY, spot.y, e) - sin(e * Pi) * 16
                dot.flip = dot.fromFlip + (Pi * 2 - dot.fromFlip) * e
                dot.turn = lerp(dot.fromTurn, 0f, e)
                dot.size = 1 + .22f * sin(e * Pi)
                if (p >= 1) {
                    arrive(dot)
                    onSound(CalendarSound.Pat)
                }
            }
        }
    }

    private fun shownFold(): Float {
        val rest = RestFold * crease * abs(1 - 2 * morph)
        val near = smooth(0f, .2f, f)
        return max(f, rest * (1 - near) + f * near)
    }

    private fun advance(dt: Float) {
        clock += dt * 1000
        moveFold(dt)
        moveCreases(dt)
        moveLampAndRing(dt)
        moveTool(dt)
        var mended = false
        for (hole in holesAt) {
            hole ?: continue
            hole.open = min(1f, hole.open + dt / .09f)
            if (hole.healing && hole.fill >= 1) {
                hole.seam -= dt / .7f
                if (hole.seam <= 0) {
                    remove(hole)
                    mended = true
                }
            }
        }
        if (mended) updateHint()
        stepDots(dt)
    }

    private fun moveFold(dt: Float) {
        val before = f
        val asked = want
        val goal = to
        if (asked != null) {
            val k = 1 - exp(-dt * 38)
            f += ((asked - f) * k).coerceIn(-11 * dt, 11 * dt)
            velocity = lerp(velocity, (f - before) / dt, 1 - exp(-dt * 22))
            // Closed by halves, the gap would never quite close.
            if (abs(asked - f) < .0005f) {
                f = asked
                velocity = 0f
            }
        } else if (goal != null && f != goal) {
            velocity += (Spring * Spring * (goal - f) - 2 * Spring * velocity) * dt
            velocity = velocity.coerceIn(-Fastest, Fastest)
            f += velocity * dt
            val near = abs(goal - f) < .0012f && abs(velocity) < .02f
            if (near || (f - goal) * (before - goal) < 0) {
                f = goal
                velocity = 0f
                if (goal == 1f) onSound(CalendarSound.Stack)
                updateHint()
            }
        } else {
            velocity = 0f
        }
        f = f.coerceIn(0f, 1f)
    }

    private fun moveCreases(dt: Float) {
        if (f > .3f) creaseTo = 1f
        crease += (creaseTo - crease) * (1 - exp(-dt * 6))
        if (abs(creaseTo - crease) < .003f) crease = creaseTo

        if (f >= Flat || busy) return
        val next = target
        val atAnEnd = morph <= 0 || morph >= 1
        if (next != morphFrom && next != morphTo && atAnEnd) {
            morphFrom = if (morph > .5f) morphTo else morphFrom
            morphTo = next
            morph = 0f
        }
        val goal =
            when {
                next == morphTo -> 1f
                next == morphFrom -> 0f
                morph > .5f -> 1f
                else -> 0f
            }
        if (morph != goal) {
            val moved = dt / MorphSeconds
            morph = if (goal > morph) min(goal, morph + moved) else max(goal, morph - moved)
            showMorph()
        }
        if (refold && !morphPending()) {
            refold = false
            setFold(true)
        }
    }

    private fun moveLampAndRing(dt: Float) {
        val lit = 1 - smooth(.05f, .95f, f)
        scene.lamp += (lit - scene.lamp) * (1 - exp(-dt * 9))
        if (abs(lit - scene.lamp) < .002f) scene.lamp = lit

        // The pencil ring marks a single date. It is drawn off when the event repeats, and on
        // again somewhere else.
        val marked = rule.isEmpty
        if (marked && selected.day == scene.ringDay && selected.week == scene.ringWeek) {
            scene.ringDrawn = min(1f, scene.ringDrawn + dt / .5f)
        } else if (scene.ringDrawn > 0) {
            scene.ringDrawn = max(0f, scene.ringDrawn - dt / .35f)
        } else if (marked) {
            scene.ringWeek = selected.week
            scene.ringDay = selected.day
        }
    }

    private fun moveTool(dt: Float) {
        val current = gesture
        var shown = scene.toolShown
        var press = scene.toolDown
        if (current?.kind == Gesture.Kind.Press) {
            val follow = if (shown < .05f) 1f else 1 - exp(-dt * 24)
            scene.toolX += (stage.colX(current.day) - scene.toolX) * follow
            scene.toolY = current.toolY
            val calm = hypot(current.x - current.startX, current.y - current.startY) < 3.5f
            if (calm) current.held += dt
            if (calm && current.held > .07f) {
                shown = min(1f, shown + dt / .14f)
                press = min(1f, press + dt / .26f)
            } else if (!calm) {
                shown = max(0f, shown - dt / .17f)
                press = max(0f, press - dt / .26f)
            }
            if (current.held > PunchAfter && !current.cut) {
                current.cut = true
                toolPunching = .16f
                scene.toolX = stage.colX(current.day)
                punch(current.day, current.y)
            }
        } else if (toolPunching > 0) {
            toolPunching -= dt
            shown = min(1f, shown + dt / .08f)
            press = min(1f, press + dt / .08f)
        } else {
            press = max(0f, press - dt / .26f)
            shown = max(0f, shown - dt / .17f * (1 - smooth(.45f, 1f, press)))
        }
        scene.toolShown = shown
        scene.toolDown = press

        if (current?.kind == Gesture.Kind.Rub) {
            scene.rubShown = min(1f, scene.rubShown + dt / .15f)
            scene.rubX += (current.x - scene.rubX) * (1 - exp(-dt * 26))
        } else {
            scene.rubShown = max(0f, scene.rubShown - dt / .35f)
        }
    }

    // Anything that changes the rule also takes back "Saved".
    private fun changedRule() {
        saved = false
        refresh()
        onSpeech(CalendarSpeech.Rule)
    }

    private fun refresh() {
        rule = repeatRule(holesAt)
        holes = holesAt.mapNotNull { hole ->
            hole?.takeUnless { it.healing }?.let { HoleState(it.cell, it.skipped) }
        }
    }

    private fun updateHint() {
        var any = false
        var other = false
        for (hole in holesAt) {
            if (hole == null || hole.healing) continue
            any = true
            if (hole.cutWith.everyOther != everyOther) other = true
        }
        hint =
            when {
                other && everyOther -> CalendarHint.NextEveryOther
                other -> CalendarHint.NextEveryWeek
                goingUp && any -> CalendarHint.PullDown
                goingUp -> CalendarHint.PressDay
                any -> CalendarHint.TapHole
                else -> CalendarHint.FoldUp
            }
    }

    private fun publish() {
        folded = refold || backFrom != null || goingUp
        stacked = to == 1f && f > .97f
        if (stacked) stackedSet = foldSet
        open = to == 0f && f < Flat && !refold
    }

    private fun resting(): Boolean {
        if (gesture != null || pinch != null || refold) return false
        // A back swipe held still moves nothing until it goes on.
        val held = backFrom != null && want == f
        if (!held && (want != null || to != f)) return false
        if (velocity != 0f || crease != creaseTo || morphPending()) return false
        if (scene.lamp != 1 - smooth(.05f, .95f, f)) return false
        if (scene.toolShown > 0 || scene.toolDown > 0 || toolPunching > 0) return false
        if (scene.rubShown > 0) return false
        val ringed = rule.isEmpty
        val ringDone =
            if (ringed) {
                scene.ringDrawn == 1f &&
                    scene.ringWeek == selected.week &&
                    scene.ringDay == selected.day
            } else {
                scene.ringDrawn == 0f
            }
        if (!ringDone) return false
        if (holesAt.any { it != null && (it.open < 1 || it.healing) }) return false
        return dots.all { it.place == DotPlace.Tray || it.place == DotPlace.In }
    }

    // Brings what is read outside this class up to date, after a step or a touch.
    private fun settle() {
        scene.f = shownFold()
        scene.ironed = crease * abs(1 - 2 * morph) * .8f
        scene.refold(stage)
        publish()
        settled = resting()
        frame++
    }
}

internal fun ease(t: Float): Float = if (t < .5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

private fun CalendarStage.sameAs(other: CalendarStage): Boolean =
    width == other.width &&
        height == other.height &&
        insetLeft == other.insetLeft &&
        insetRight == other.insetRight &&
        insetBottom == other.insetBottom &&
        fontScale == other.fontScale
