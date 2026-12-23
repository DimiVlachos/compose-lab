package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.random.Random

// In dp.
internal const val SnowCell = 3

private const val BrushRadius = 28f
private const val GrabRadius = 36f
private const val WalkSpeed = 13f
private const val FullHour = 60f
private const val CoverSeconds = 3.2f
private const val ClearingSeconds = 1.5f
private const val FillingMinutes = 10f
private const val PressSeconds = .42f
private const val PressGap = .084f
private const val PanLimit = 40f
internal const val MaxPowder = 90
private const val Substep = 1f / 90f

internal fun smooth(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal enum class SnowMessage {
    SharingStopped,
    HourUp,
    SharingStarted,
    Brushing,
    HourLeft,
    MinutesLeft,
}

internal sealed interface SnowEvent {
    data object Crunch : SnowEvent

    data class Swish(val length: Float) : SnowEvent

    data object Fall : SnowEvent

    data class Said(val message: SnowMessage, val minutes: Int = 0) : SnowEvent
}

// In map dp. age counts the hour's minutes since the print was made or swept.
internal class BootPrint(val index: Int, spot: PrintSpot) {
    val s = spot.s
    val x = spot.x
    val y = spot.y
    val dx = spot.dx
    val dy = spot.dy
    val side = spot.side
    var age = 0f
    var press = 1f
    var pressing = 0f
    var wait = 0f
    var swept = false
    var clear = false
}

internal class SweepGrid(val width: Int, val height: Int) {
    val amount = FloatArray(width * height)
    val dirX = FloatArray(width * height)
    val dirY = FloatArray(width * height)
}

// In map dp.
internal class Powder(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val size: Float,
    private val startAlpha: Float,
    private val seconds: Float,
) {
    var alpha = 0f
        private set

    private var age = 0f

    fun fly(h: Float): Boolean {
        age += h / seconds
        if (age >= 1f) return false
        val drag = exp(-h * 3.4f)
        vx *= drag
        vy = vy * drag + 26f * h
        x += vx * h
        y += vy * h
        alpha = startAlpha * smooth(0f, .12f, age) * (1f - smooth(.3f, 1f, age))
        return true
    }
}

private sealed interface Gesture

private class SweepGesture(var x: Float, var y: Float, val downMillis: Long) : Gesture {
    val startX = x
    val startY = y
    var fromX = x
    var fromY = y
    var tap = true
    var met = false
}

private class PanGesture(
    val startX: Float,
    val startY: Float,
    val startPan: Offset,
    var movedMillis: Long,
) : Gesture {
    fun heldStill(millis: Long) = millis - movedMillis > 90
}

private class AutoSweep(val from: Offset, val to: Offset, var length: Float) {
    var time = 0f
    var last: Offset? = null
}

// Touches and brush are in the dp of the map's visible area; prints and swept cells are in map dp.
@Stable
internal class SnowFootprintsState(
    private val names: SnowTownNames,
    private val startMinutes: Float = 34f,
    private val secondsPerMinute: Float = 3f,
    private val random: Random = Random.Default,
) {
    var reducedMotion = false
    var onEvent: (SnowEvent) -> Unit = {}

    var town: SnowTown? = null
        private set

    var grid: SweepGrid? = null
        private set

    // Rises when the swept snow is levelled or the town rebuilt: whatever was lit before is void.
    var gridEpoch = 0
        private set

    var sharing by mutableStateOf(true)
        private set

    var minutesLeft by mutableFloatStateOf(startMinutes)
        private set

    var frame by mutableIntStateOf(0)
        private set

    var walked = 0f
        private set

    var cover = 0f
        private set

    var fall = 0f
        private set

    var pan = Offset.Zero
        private set

    var brush = Offset.Zero
        private set

    var brushAngle = 0f
        private set

    var brushLift = 0f
        private set

    private val laid = mutableListOf<BootPrint>()
    val prints: List<BootPrint>
        get() = laid

    private val flying = mutableListOf<Powder>()
    val powder: List<Powder>
        get() = flying

    private var walkSpeed = 0f
    private var coverTime = 0f
    private var owedMinutes = 0f
    private var announceMinutes = false
    private var neededMinutes = 0f
    private var fillSum = 1f
    private var dust = 0f
    private var said: SnowEvent.Said? = null
    private var panSpeed = Offset.Zero
    private var brushSpeed = Offset.Zero
    private var away = false
    private var gesture: Gesture? = null
    private var auto: AutoSweep? = null

    private var sweepClock = 0f
    private var liveCells = IntArray(0)
    private var liveCount = 0
    private var changedCells = IntArray(0)
    private var changedCount = 0
    private var cellChanged = BooleanArray(0)

    val pace: Float
        get() = walkSpeed / WalkSpeed

    val held: Boolean
        get() = gesture != null

    val autoSweeping: Boolean
        get() = auto != null

    val etaMinutes: Int
        get() {
            val trail = town?.trail ?: return 0
            return ceil((trail.length - walked) / WalkSpeed / secondsPerMinute).toInt()
        }

    val snowing: Float
        get() {
            if (reducedMotion) return 0f
            val steady = if (sharing) .32f + .3f * (1f - minutesLeft / FullHour) else 0f
            return (steady + dust).coerceIn(0f, 1f)
        }

    val asleep: Boolean
        get() =
            !sharing &&
                coverTime >= 1f &&
                dust < .004f &&
                !away &&
                gesture == null &&
                panSpeed == Offset.Zero &&
                abs(pan.x) <= PanLimit &&
                abs(pan.y) <= PanLimit &&
                abs(brushLift) < .003f

    fun fillOf(print: BootPrint): Float = 1f - exp(-print.age / FillingMinutes)

    // Before the closing snow is counted.
    fun pressedDepthOf(print: BootPrint): Float =
        print.press *
            (.05f + .95f * exp(-print.age / FillingMinutes)) *
            (.62f + .38f * minutesLeft / FullHour)

    fun depthOf(print: BootPrint): Float = pressedDepthOf(print) * (1f - cover)

    fun layout(width: Float, height: Float, card: Float = SnowCardRoom) {
        val old = town
        if (
            old != null &&
                old.width == width &&
                old.height == height &&
                old.cardRoom == snowCardRoom(width, height, card)
        ) {
            return
        }
        val next = snowTown(width, height, names, card)
        if (old == null) {
            build(next)
            reset()
            return
        }
        val kept = walked / old.trail.length
        val ages = laid.map { it.age }
        endGesture(cancel = true, millis = null)
        build(next)
        walked = kept * next.trail.length
        layPrints(next, ages)
        auto?.let {
            it.last = null
            it.length *= next.trail.length / old.trail.length
        }
        pan = Offset.Zero
        panSpeed = Offset.Zero
        if (!away) {
            brush = next.brushHome
            brushSpeed = Offset.Zero
        }
        frame++
    }

    fun reset() {
        val town = town ?: return
        gesture = null
        auto = null
        sharing = true
        minutesLeft = startMinutes
        owedMinutes = 0f
        announceMinutes = false
        cover = 0f
        coverTime = 0f
        walked = town.trail.length * .56f
        walkSpeed = if (reducedMotion) 0f else WalkSpeed
        dust = 0f
        said = null
        away = false
        brush = town.brushHome
        brushSpeed = Offset.Zero
        brushAngle = 0f
        brushLift = 0f
        pan = Offset.Zero
        panSpeed = Offset.Zero
        flatten()
        layPrints(town, null)
        frame++
    }

    fun down(x: Float, y: Float, millis: Long) {
        val town = town ?: return
        if (gesture != null) return
        val onBrush = hypot(x - brush.x, y - brush.y) < GrabRadius
        if (y < town.top - 2f || (y > town.bottom + 8f && !onBrush)) return
        val downY = min(y, town.bottom + 2f)
        if (auto != null) {
            auto = null
            if (!onBrush) away = true
        }
        gesture =
            if (sharing && onBrush) {
                away = true
                beginSweep()
                SweepGesture(x, downY, millis)
            } else {
                PanGesture(x, downY, pan, millis)
            }
        frame++
    }

    fun move(x: Float, y: Float, millis: Long) {
        val town = town ?: return
        when (val current = gesture) {
            null -> return
            is SweepGesture -> moveSweep(town, current, x, y)
            is PanGesture -> movePan(current, x, y, millis)
        }
        frame++
    }

    fun up(x: Float, y: Float, millis: Long) {
        val ending = gesture ?: return
        // Asked before the lift's own move, which may carry the finger a last dp.
        val still = ending is PanGesture && ending.heldStill(millis)
        move(x, y, millis)
        if (still) panSpeed = Offset.Zero
        endGesture(cancel = false, millis = millis)
    }

    fun cancel(millis: Long) = endGesture(cancel = true, millis = millis)

    fun sweepTrail() {
        val town = town ?: return
        if (!sharing || auto != null) return
        beginSweep()
        val end = town.trail.pointAt(walked - 4f)
        auto =
            AutoSweep(
                from = brush,
                to = Offset(end.x - SnowMapMargin, end.y - SnowMapMargin) + pan,
                length = max(1f, walked - 4f),
            )
        away = true
        say(SnowMessage.Brushing)
        if (reducedMotion) {
            for (print in laid) {
                print.age = 0f
                print.swept = true
            }
            minutesLeft = FullHour
            owedMinutes = 0f
            auto = null
            say(SnowMessage.HourLeft)
        }
        frame++
    }

    fun stop() = stop(SnowMessage.SharingStopped)

    fun shareAgain() {
        val town = town ?: return
        if (sharing) return
        sharing = true
        minutesLeft = FullHour
        owedMinutes = 0f
        walkSpeed = 0f
        if (coverTime >= 1f) {
            // Ben had arrived, so a new hour is a new walk.
            if (walked > town.trail.length - 40f) walked = town.trail.length * .56f
            layPrints(town, null)
            if (!reducedMotion) {
                for (print in laid) {
                    print.press = 0f
                    print.wait = .35f + print.index * PressGap
                }
            }
        }
        if (reducedMotion) {
            coverTime = 0f
            cover = 0f
        }
        say(SnowMessage.SharingStarted)
        frame++
    }

    fun advance(dt: Float) {
        val town = town ?: return
        if (asleep) return
        var left = dt.coerceIn(0f, .15f)
        while (left > 1e-5f) {
            val h = min(left, Substep)
            step(town, h)
            left -= h
        }
        frame++
    }

    inline fun drainChangedCells(each: (Int) -> Unit) {
        for (n in 0 until changedCount) {
            val cell = changedCells[n]
            cellChanged[cell] = false
            each(cell)
        }
        changedCount = 0
    }

    private fun build(next: SnowTown) {
        town = next
        val across = ceil(next.mapWidth / SnowCell.toFloat()).toInt() + 1
        val down = ceil(next.mapHeight / SnowCell.toFloat()).toInt() + 1
        grid = SweepGrid(across, down)
        liveCells = IntArray(across * down)
        liveCount = 0
        changedCells = IntArray(across * down)
        changedCount = 0
        cellChanged = BooleanArray(across * down)
        gridEpoch++
    }

    private fun say(message: SnowMessage, minutes: Int = 0) {
        val next = SnowEvent.Said(message, minutes)
        if (next == said) return
        said = next
        onEvent(next)
    }

    private fun stop(why: SnowMessage) {
        if (!sharing) return
        endGesture(cancel = true, millis = null)
        auto = null
        away = true
        sharing = false
        owedMinutes = 0f
        say(why)
        onEvent(SnowEvent.Fall)
        if (reducedMotion) {
            coverTime = 1f
            cover = 1f
            flatten()
        }
        frame++
    }

    private fun flatten() {
        grid?.amount?.fill(0f)
        liveCount = 0
        cellChanged.fill(false)
        changedCount = 0
        flying.clear()
        gridEpoch++
    }

    private fun layPrints(town: SnowTown, ages: List<Float>?) {
        laid.clear()
        repeat(town.printCount(walked)) { index ->
            val print = BootPrint(index, town.printAt(index))
            print.age =
                ages?.getOrNull(index) ?: max(0f, (walked - print.s) / WalkSpeed / secondsPerMinute)
            laid += print
        }
    }

    private fun toMap(x: Float, y: Float) =
        Offset(x - pan.x + SnowMapMargin, y - pan.y + SnowMapMargin)

    private fun beginSweep() {
        var sum = 0f
        for (print in laid) {
            print.swept = false
            sum += fillOf(print)
        }
        fillSum = max(.001f, sum)
        neededMinutes = FullHour - minutesLeft - owedMinutes
    }

    // One short stroke, in map dp.
    private fun sweep(a: Offset, b: Offset) {
        if (!sharing) return
        val grid = grid ?: return
        val length = hypot(b.x - a.x, b.y - a.y)
        if (length < .3f) return
        val ux = (b.x - a.x) / length
        val uy = (b.y - a.y) / length
        val x0 = max(0, ((min(a.x, b.x) - BrushRadius) / SnowCell).toInt())
        val x1 = min(grid.width - 1, ((max(a.x, b.x) + BrushRadius) / SnowCell + 1).toInt())
        val y0 = max(0, ((min(a.y, b.y) - BrushRadius) / SnowCell).toInt())
        val y1 = min(grid.height - 1, ((max(a.y, b.y) + BrushRadius) / SnowCell + 1).toInt())
        for (cy in y0..y1) {
            for (cx in x0..x1) {
                val d = distanceToStroke((cx * SnowCell).toFloat(), (cy * SnowCell).toFloat(), a, b)
                if (d >= BrushRadius) continue
                val cell = cy * grid.width + cx
                val v = 1f - smooth(BrushRadius * .42f, BrushRadius, d)
                if (v > grid.amount[cell]) {
                    if (grid.amount[cell] == 0f) liveCells[liveCount++] = cell
                    grid.amount[cell] = v
                }
                val k = v * min(1f, length / 14f)
                grid.dirX[cell] = lerp(grid.dirX[cell], ux, k)
                grid.dirY[cell] = lerp(grid.dirY[cell], uy, k)
                markChanged(cell)
            }
        }
        for (i in laid.indices) {
            val print = laid[i]
            if (distanceToStroke(print.x, print.y, a, b) >= BrushRadius * .82f) continue
            print.clear = true
            if (!print.swept) {
                print.swept = true
                owedMinutes += neededMinutes * fillOf(print) / fillSum
            }
        }
        if (!reducedMotion) throwPowder(a, b, length, ux, uy)
        onEvent(SnowEvent.Swish(length))
    }

    private fun throwPowder(a: Offset, b: Offset, length: Float, ux: Float, uy: Float) {
        var thrown = 0
        while (thrown < min(5f, length / 5f + random.nextFloat())) {
            if (flying.size >= MaxPowder) flying.removeAt(0)
            val along = random.nextFloat()
            val side = if (random.nextFloat() < .5f) -1f else 1f
            val out = BrushRadius * (.5f + .5f * random.nextFloat())
            val speed = 26f + 50f * random.nextFloat()
            flying +=
                Powder(
                    x = lerp(a.x, b.x, along) - uy * side * out,
                    y = lerp(a.y, b.y, along) + ux * side * out,
                    vx = ux * speed * .8f - uy * side * speed * .7f,
                    vy = uy * speed * .8f + ux * side * speed * .7f - 14f,
                    size = 4f + 9f * random.nextFloat(),
                    startAlpha = .3f + .4f * random.nextFloat(),
                    seconds = .5f + .5f * random.nextFloat(),
                )
            thrown++
        }
    }

    private fun markChanged(cell: Int) {
        if (cellChanged[cell]) return
        cellChanged[cell] = true
        changedCells[changedCount++] = cell
    }

    private fun moveSweep(town: SnowTown, sweep: SweepGesture, x: Float, y: Float) {
        val toX = x.coerceIn(6f, town.areaWidth - 6f)
        val toY = y.coerceIn(town.top + 6f, town.bottom + 2f)
        if (hypot(toX - sweep.startX, toY - sweep.startY) > 7f) sweep.tap = false
        if (!sweep.tap) {
            val a = toMap(sweep.fromX, sweep.fromY)
            val b = toMap(toX, toY)
            var from = a
            if (!sweep.met) {
                // Nothing is swept on the way from the brush's rest to the first print.
                val steps = max(1, ceil((b - a).getDistance() / 4f).toInt())
                var i = 0
                while (i <= steps && !sweep.met) {
                    val at = lerp(a, b, i / steps.toFloat())
                    if (laid.any { hypot(it.x - at.x, it.y - at.y) < BrushRadius * .8f }) {
                        sweep.met = true
                        from = at
                    }
                    i++
                }
            }
            if (sweep.met) sweep(from, b)
        }
        if (!sweep.tap || hypot(toX - sweep.fromX, toY - sweep.fromY) > 7f) {
            sweep.fromX = toX
            sweep.fromY = toY
        }
        sweep.x = toX
        sweep.y = toY
    }

    private fun movePan(drag: PanGesture, x: Float, y: Float, millis: Long) {
        val next =
            Offset(
                stretched(drag.startPan.x + x - drag.startX),
                stretched(drag.startPan.y + y - drag.startY),
            )
        val seconds = max(8L, millis - drag.movedMillis) / 1000f
        panSpeed = lerp(panSpeed, (next - pan) / seconds, .5f)
        // A screen may report a resting finger again, which is not a move.
        if (next != pan) drag.movedMillis = millis
        moveMap(next)
    }

    private fun stretched(value: Float): Float {
        val over = abs(value) - PanLimit
        if (over <= 0f) return value
        return sign(value) * (PanLimit + (SnowMapMargin - PanLimit) * (1f - exp(-over / 40f)))
    }

    // The resting brush lies in the snow, so it goes where the map goes.
    private fun moveMap(to: Offset) {
        if (gesture !is SweepGesture && auto == null) brush += to - pan
        pan = to
    }

    private fun endGesture(cancel: Boolean, millis: Long?) {
        val ended = gesture ?: return
        gesture = null
        when (ended) {
            is PanGesture -> if (millis != null && ended.heldStill(millis)) panSpeed = Offset.Zero
            is SweepGesture -> {
                away = true
                if (!cancel && ended.tap && millis != null && millis - ended.downMillis < 450) {
                    sweepTrail()
                }
            }
        }
        frame++
    }

    private fun step(town: SnowTown, h: Float) {
        stepCover(h)
        val dustTarget = if (!sharing && coverTime < .82f) .75f else 0f
        dust += (dustTarget - dust) * (1f - exp(-h * if (dustTarget > 0f) 3f else 1.6f))
        fall += h * (.085f + .09f * dust)
        if (sharing) {
            stepHour(h)
            stepWalk(town, h)
        }
        stepSweptSnow(h)
        for (i in flying.indices.reversed()) if (!flying[i].fly(h)) flying.removeAt(i)
        stepBrush(town, h)
        stepPan(h)
    }

    private fun stepCover(h: Float) {
        val target = if (sharing) 0f else 1f
        if (coverTime == target) return
        coverTime =
            if (sharing) max(0f, coverTime - h / ClearingSeconds)
            else min(1f, coverTime + h / CoverSeconds)
        cover = smooth(0f, 1f, coverTime)
        if (!sharing && coverTime >= 1f) flatten()
    }

    private fun stepHour(h: Float) {
        var minutes = minutesLeft - h / secondsPerMinute
        if (owedMinutes > 0f) {
            val paid = owedMinutes * (1f - exp(-h * 5.5f))
            minutes += paid
            owedMinutes -= paid
            if (owedMinutes < .02f) {
                minutes += owedMinutes
                owedMinutes = 0f
                if (announceMinutes) {
                    announceMinutes = false
                    say(SnowMessage.MinutesLeft, ceil(minutes - .02f).toInt())
                }
            } else {
                announceMinutes = true
            }
        }
        minutesLeft = minutes.coerceIn(0f, FullHour)
        if (minutesLeft <= 0f) stop(SnowMessage.HourUp)
    }

    private fun stepWalk(town: SnowTown, h: Float) {
        if (!sharing) return
        val end = town.trail.length - 6f
        var waiting = coverTime > .05f
        for (i in laid.indices) if (laid[i].wait > 0f) waiting = true
        val target = if (waiting) 0f else ((end - walked) * 1.4f).coerceIn(0f, WalkSpeed)
        walkSpeed += (target - walkSpeed) * (1f - exp(-h * 3f))
        walked = min(end, walked + walkSpeed * h)
        while (laid.size < town.printCount(walked)) {
            val print = BootPrint(laid.size, town.printAt(laid.size))
            print.press = if (reducedMotion) 1f else 0f
            laid += print
            onEvent(SnowEvent.Crunch)
        }
        for (i in laid.indices) {
            val print = laid[i]
            if (print.wait > 0f) {
                print.wait -= h
                if (print.wait <= 0f && print.index % 3 == 0) onEvent(SnowEvent.Crunch)
            } else if (print.press < 1f) {
                print.pressing = min(1f, print.pressing + h / PressSeconds)
                print.press = smooth(0f, 1f, print.pressing)
            }
            if (print.clear) {
                print.age *= exp(-h * 9f)
                if (print.age < .03f) print.clear = false
            } else {
                print.age += h / secondsPerMinute
            }
        }
    }

    private fun stepSweptSnow(h: Float) {
        val grid = grid ?: return
        if (liveCount == 0) return
        sweepClock += h
        if (sweepClock <= .1f) return
        val kept = exp(-sweepClock / 42f)
        sweepClock = 0f
        var live = 0
        for (n in 0 until liveCount) {
            val cell = liveCells[n]
            val before = grid.amount[cell]
            val after = if (before < .008f) 0f else before * kept
            grid.amount[cell] = after
            if (after > 0f) liveCells[live++] = cell
            markChanged(cell)
        }
        liveCount = live
    }

    private fun stepBrush(town: SnowTown, h: Float) {
        val home = town.brushHome + pan
        val held = gesture as? SweepGesture
        val running = auto
        when {
            running != null -> runAutoSweep(town, running, h)
            held != null -> pullBrush(Offset(held.x, held.y), 34f, h)
            away -> {
                pullBrush(home, 7f, h)
                if ((brush - home).getDistance() < .3f && brushSpeed.getDistance() < 2f) {
                    away = false
                }
            }
        }
        if (auto == null && held == null && !away) {
            brush = home
            brushSpeed = Offset.Zero
        }
        val lifted = auto != null || held != null
        brushLift += ((if (lifted) 1f else 0f) - brushLift) * (1f - exp(-h * 8f))
        val lean = if (lifted) (brushSpeed.x * .06f).coerceIn(-26f, 26f) else 0f
        brushAngle += (lean - brushAngle) * (1f - exp(-h * 9f))
    }

    // A critically damped spring.
    private fun pullBrush(target: Offset, stiffness: Float, h: Float) {
        brushSpeed +=
            ((target - brush) * (stiffness * stiffness) - brushSpeed * (2f * stiffness)) * h
        brush += brushSpeed * h
    }

    private fun runAutoSweep(town: SnowTown, sweep: AutoSweep, h: Float) {
        sweep.time += h
        val reach = .55f
        if (sweep.time < reach) {
            val t = sweep.time / reach
            val eased = if (t < .5f) 2f * t * t else 1f - (2f - 2f * t) * (2f - 2f * t) / 2f
            brushSpeed = Offset.Zero
            brush = lerp(sweep.from, sweep.to, eased)
            return
        }
        val run = (sweep.length / 330f).coerceIn(1.1f, 2.6f)
        val e = smooth(0f, 1f, (sweep.time - reach) / run)
        val here = town.trail.pointAt((1f - e) * sweep.length)
        sweep.last?.let { sweep(it, here) }
        sweep.last = here
        val next = Offset(here.x - SnowMapMargin, here.y - SnowMapMargin) + pan
        brushSpeed = lerp(brushSpeed, (next - brush) / h, .2f)
        brush = next
        if (e >= 1f) auto = null
    }

    private fun stepPan(h: Float) {
        if (gesture is PanGesture) return
        val excessX = pan.x - pan.x.coerceIn(-PanLimit, PanLimit)
        val excessY = pan.y - pan.y.coerceIn(-PanLimit, PanLimit)
        if (panSpeed == Offset.Zero && excessX == 0f && excessY == 0f) return
        val friction = exp(-h * 5f)
        fun speed(now: Float, excess: Float) =
            now * friction - excess * 130f * h - if (excess != 0f) now * 14f * h else 0f
        var speedX = speed(panSpeed.x, excessX)
        var speedY = speed(panSpeed.y, excessY)
        var x = (pan.x + speedX * h).coerceIn(-SnowMapMargin, SnowMapMargin)
        var y = (pan.y + speedY * h).coerceIn(-SnowMapMargin, SnowMapMargin)
        // The spring's last hair is snapped, or the loop would never find the map at rest.
        if (excessX != 0f && abs(x) - PanLimit < .05f && abs(speedX) < 2f) {
            x = x.coerceIn(-PanLimit, PanLimit)
            speedX = 0f
        }
        if (excessY != 0f && abs(y) - PanLimit < .05f && abs(speedY) < 2f) {
            y = y.coerceIn(-PanLimit, PanLimit)
            speedY = 0f
        }
        val resting = hypot(speedX, speedY) < .5f && excessX == 0f && excessY == 0f
        panSpeed = if (resting) Offset.Zero else Offset(speedX, speedY)
        moveMap(Offset(x, y))
    }

    private fun distanceToStroke(x: Float, y: Float, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val squared = dx * dx + dy * dy
        val t =
            (((x - a.x) * dx + (y - a.y) * dy) / (if (squared == 0f) 1f else squared)).coerceIn(
                0f,
                1f,
            )
        return hypot(x - a.x - dx * t, y - a.y - dy * t)
    }
}
