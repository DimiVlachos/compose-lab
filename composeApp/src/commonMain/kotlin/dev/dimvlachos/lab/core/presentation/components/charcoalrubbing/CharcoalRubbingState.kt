package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val LETTER_FLIGHT = .56f

internal enum class RubbingMode {
    Idle,
    Moving,
    Draped,
    Copied,
}

internal sealed interface RubbingStatus {
    data object Photo : RubbingStatus

    data object RubHint : RubbingStatus

    data object Reading : RubbingStatus

    data class LinesUp(val count: Int, val total: Int) : RubbingStatus

    data object AllUp : RubbingStatus

    data class Copied(val count: Int) : RubbingStatus

    data class EditKept(val count: Int) : RubbingStatus
}

internal enum class RubbingAction {
    CopyText,
    RubAll,
    Rubbing,
    Lift,
    Undo,
}

internal sealed interface RubbingEvent {
    data object Paper : RubbingEvent

    data object Draped : RubbingEvent

    data class Read(val line: Int) : RubbingEvent

    data object AllRead : RubbingEvent

    data class Tick(val letter: Int) : RubbingEvent

    data object Done : RubbingEvent

    data class Copied(val count: Int) : RubbingEvent

    data object NothingCopied : RubbingEvent

    data object WordsBack : RubbingEvent

    data class EditKept(val count: Int) : RubbingEvent

    data object PutAway : RubbingEvent
}

internal class CharcoalRubbingReturn(
    val lines: List<Int>,
    val leaves: FloatArray,
    val kept: Int,
    val wiped: List<Int>,
)

internal interface CharcoalRubbingPage {
    fun dab(x: Float, y: Float, directionX: Float, directionY: Float, press: Float)

    fun darkLines(): List<Int>

    fun clean()

    fun freeze(offFlat: Boolean, taken: List<Int>)

    fun take(lines: List<Int>): FloatArray

    fun land()

    fun unland(): CharcoalRubbingReturn

    fun drop()

    fun hasText(): Boolean

    fun reset()
}

private enum class SheetValue {
    Drape,
    Peel,
}

private class Stroke(
    var x: Float,
    var y: Float,
    var time: Long,
    val id: Int,
    val scripted: Boolean,
) {
    var directionX = 1f
    var directionY = 0f
    var press = 1f
}

private class Drag(
    val value: SheetValue,
    val id: Int,
    val x: Float,
    val y: Float,
    val start: Float,
    val goal: Float?,
    val from: Float,
    val scripted: Boolean,
    var time: Long,
) {
    var velocity = 0f
    var moved = false
}

private class AutoRub(
    val x: FloatArray,
    val y: FloatArray,
    val along: FloatArray,
    val duration: Float,
    val stroke: Stroke,
) {
    var time = 0f
    var at = 0f
}

// Lengths are in dp in the sheet's own space.
@Stable
internal class CharcoalRubbingState(val lineCount: Int, private val page: CharcoalRubbingPage) {
    var reducedMotion = false
    var onEvent: (RubbingEvent) -> Unit = {}

    var width = 0f
        private set

    var height = 0f
        private set

    private var boxes: List<Rect> = emptyList()

    var frame by mutableIntStateOf(0)
        private set

    var mode by mutableStateOf(RubbingMode.Idle)
        private set

    var status by mutableStateOf<RubbingStatus>(RubbingStatus.Photo)
        private set

    var action by mutableStateOf(RubbingAction.CopyText)
        private set

    var canPutAway by mutableStateOf(false)
        private set

    var takesBack by mutableStateOf(false)
        private set

    var landed by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set

    var u = 0f
        private set

    var p = 0f
        private set

    var curl = 0f
        private set

    var stick = 0f
        private set

    var stickX = 0f
        private set

    var stickY = 0f
        private set

    var stickAngle = 0f
        private set

    var hiss = 0f
        private set

    private val read = BooleanArray(lineCount)
    private val wash = FloatArray(lineCount)

    private var targetU: Float? = null
    private var targetP: Float? = null
    private var speedU = 0f
    private var speedP = 0f
    private var ramp = 0f
    private var drag: Drag? = null
    private var rub: Stroke? = null
    private var auto: AutoRub? = null
    private var putAwayNext = false
    private var backFrom: Float? = null
    private var pendingRead = false
    private var editKept = 0
    private var taken: List<Int>? = null
    private var leaves = FloatArray(0)
    private var ticked = BooleanArray(0)
    private var sinceTick = TICK_GAP

    val takenLines: List<Int>
        get() = taken.orEmpty()

    fun isRead(line: Int): Boolean = read[line]

    fun wash(line: Int): Float = wash[line]

    fun layout(width: Float, height: Float, lines: List<Rect>) {
        if (width == this.width && height == this.height && lines == boxes) return
        this.width = width
        this.height = height
        boxes = lines
        auto = null
        rub = null
        if (drag != null) endDrag(null)
        changed()
        ui()
    }

    fun act() {
        if (drag != null) endDrag(null)
        putAwayNext = false
        when (action) {
            RubbingAction.CopyText,
            RubbingAction.Undo -> drape()
            RubbingAction.RubAll -> rubAll()
            RubbingAction.Lift -> lift()
            RubbingAction.Rubbing -> Unit
        }
    }

    fun drape() {
        onEvent(RubbingEvent.Paper)
        if (p > 0f) {
            val kept = unland()
            go(SheetValue.Peel, 0f)
            if (kept == 0) onEvent(RubbingEvent.WordsBack)
        } else {
            editKept = 0
            go(SheetValue.Drape, 1f)
            onEvent(RubbingEvent.Draped)
        }
        if (reducedMotion) finish()
        changed()
    }

    fun lift() {
        auto = null
        if (p <= 0f) take()
        editKept = 0
        onEvent(RubbingEvent.Paper)
        go(SheetValue.Peel, 1f)
        if (reducedMotion) finish()
        changed()
    }

    fun putAway() {
        if (u <= 0f || p >= 1f) return
        auto = null
        if (p > 0f) {
            putAwayNext = true
            go(SheetValue.Peel, 0f)
        } else {
            onEvent(RubbingEvent.Paper)
            go(SheetValue.Drape, 0f)
            onEvent(RubbingEvent.PutAway)
        }
        if (reducedMotion) finish()
        changed()
    }

    fun rubAll() {
        if (boxes.isEmpty()) return
        val xs = mutableListOf<Float>()
        val ys = mutableListOf<Float>()
        for (box in boxes) {
            for (k in floatArrayOf(-.3f, .3f)) {
                val y = box.center.y + k * box.height
                val left = box.left - 6f
                val right = box.right + 6f
                val backwards = (xs.size / 2) % 2 == 1
                xs += if (backwards) right else left
                xs += if (backwards) left else right
                ys += y
                ys += y
            }
        }
        val along = FloatArray(xs.size)
        for (i in 1 until xs.size) along[i] =
            along[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        editKept = 0
        auto =
            AutoRub(
                x = xs.toFloatArray(),
                y = ys.toFloatArray(),
                along = along,
                duration = if (reducedMotion) .01f else RUB_ALL_SECONDS,
                stroke = Stroke(xs[0], ys[0], 0, AUTO_ID, scripted = false),
            )
        ui()
        changed()
    }

    fun press(x: Float, y: Float, id: Int, timeMillis: Long, scripted: Boolean = false): Boolean {
        if (drag != null || rub != null) return false
        val inPhoto = x >= GRIP && x <= width - GRIP && y >= -14f && y <= height + 4f
        when (mode) {
            RubbingMode.Moving -> {
                if (!inPhoto) return false
                putAwayNext = false
                grab(
                    if (u < 1f) SheetValue.Drape else SheetValue.Peel,
                    x,
                    y,
                    id,
                    timeMillis,
                    scripted,
                )
            }
            RubbingMode.Idle,
            RubbingMode.Copied -> {
                if (!inPhoto) return false
                val value = if (mode == RubbingMode.Idle) SheetValue.Drape else SheetValue.Peel
                grab(value, x, y, id, timeMillis, scripted)
            }
            RubbingMode.Draped ->
                if (onCorner(x, y)) {
                    auto = null
                    take()
                    grab(SheetValue.Peel, x, y, id, timeMillis, scripted)
                } else if (x in 0f..width && y in 0f..height) {
                    auto = null
                    rub = Stroke(x, y, timeMillis, id, scripted)
                    stickX = x
                    stickY = y
                    ui()
                } else {
                    return false
                }
        }
        changed()
        return true
    }

    fun drag(x: Float, y: Float, id: Int, timeMillis: Long) {
        val stroke = rub
        if (stroke != null && stroke.id == id) {
            strokeTo(stroke, x, y, timeMillis)
            changed()
            return
        }
        val d = drag?.takeIf { it.id == id } ?: return
        val travel =
            if (d.value == SheetValue.Drape) {
                (y - d.y) / height
            } else {
                ((d.y - y) * .88f + (d.x - x) * .42f) / (height * .92f)
            }
        val to = (d.start + travel).coerceIn(0f, 1f)
        val seconds = max(8L, timeMillis - d.time) / 1000f
        d.velocity = lerp(d.velocity, (to - value(d.value)) / seconds, .7f)
        d.time = timeMillis
        if (d.value == SheetValue.Peel && to < 1f) unland()
        if (to != value(d.value)) {
            set(d.value, to)
            d.moved = true
        }
        changed()
    }

    // [timeMillis] is null for a lift that carries no speed: a cancel, or an interruption.
    fun release(id: Int, timeMillis: Long?) {
        if (rub?.id == id) {
            rub = null
        } else if (drag?.id == id) {
            endDrag(timeMillis)
        }
        changed()
    }

    fun artChanged() = changed()

    fun endScripted() {
        if (drag?.scripted == true) endDrag(null)
        if (rub?.scripted == true) rub = null
        changed()
    }

    fun backProgressed(fraction: Float) {
        if (u <= 0f || landed || p > 0f || drag != null) return
        val from = backFrom ?: u.also { backFrom = it }
        auto = null
        rub = null
        targetU = null
        speedU = 0f
        u = from * (1f - fraction.coerceIn(0f, 1f))
        changed()
    }

    fun backCancelled() {
        if (backFrom == null) return
        backFrom = null
        go(SheetValue.Drape, 1f)
        if (reducedMotion) finish()
        changed()
    }

    fun backCompleted() {
        if (backFrom == null) {
            putAway()
            return
        }
        backFrom = null
        onEvent(RubbingEvent.Paper)
        go(SheetValue.Drape, 0f)
        onEvent(RubbingEvent.PutAway)
        if (reducedMotion) finish()
        changed()
    }

    fun reset() {
        drag = null
        rub = null
        auto = null
        targetU = null
        targetP = null
        speedU = 0f
        speedP = 0f
        u = 0f
        p = 0f
        curl = 0f
        stick = 0f
        hiss = 0f
        putAwayNext = false
        backFrom = null
        pendingRead = false
        taken = null
        landed = false
        page.reset()
        forget()
        ui()
        changed()
    }

    fun advance(seconds: Float) {
        var left = seconds
        while (left > 1e-6f) {
            val h = min(left, SUBSTEP)
            step(h)
            left -= h
        }
        if (pendingRead) checkRead()
        changed()
    }

    private fun step(h: Float) {
        sinceTick += h
        for (which in SheetValue.entries) {
            val to = target(which) ?: continue
            ramp = min(1f, ramp + h / .45f)
            val stiffness =
                (if (which == SheetValue.Drape) 6.4f else 4.3f) * (.25f + .75f * ease(ramp))
            var speed = if (which == SheetValue.Drape) speedU else speedP
            speed += (stiffness * stiffness * (to - value(which)) - 2 * stiffness * speed) * h
            if (which == SheetValue.Drape) speedU = speed else speedP = speed
            set(which, value(which) + speed * h)
            if (which == SheetValue.Peel) {
                if (to < 1f) unland()
                tick(to)
            }
            val now = value(which)
            if ((to == 1f && now > .9992f) || (to == 0f && now < .0008f) || now > 1f || now < 0f) {
                if (abs(now - to) < .02f) {
                    set(which, to)
                    settle(which, to)
                } else {
                    set(which, now.coerceIn(0f, 1f))
                }
            }
        }
        curl = if (u >= 1f) min(1f, curl + h / .7f) else 0f
        for (line in 0 until lineCount) {
            if (read[line] && wash[line] < 1f) wash[line] = min(1f, wash[line] + h / .75f)
        }
        if (u >= 1f && p <= 0f) auto?.let { autoStep(it, h) }
        stick =
            if (rub != null || auto != null) min(1f, stick + h / .16f)
            else max(0f, stick - h / .22f)
        (rub ?: auto?.stroke)?.let { turnStick(it, h) }
        hiss *= exp(-h * 14f)
        if (hiss < .02f) hiss = 0f
    }

    private fun turnStick(stroke: Stroke, h: Float) {
        val wanted = atan2(stroke.directionY, stroke.directionX) + PI.toFloat() / 2
        var turn = wanted - stickAngle
        // The stick has no front or back, so it takes the shorter half turn.
        turn = atan2(sin(2 * turn), cos(2 * turn)) / 2
        stickAngle += turn * (1 - exp(-h * 12f))
    }

    private fun tick(to: Float) {
        for (i in leaves.indices) {
            val flown = ((p - leaves[i]) / LETTER_FLIGHT).coerceIn(0f, 1f)
            if (flown >= .97f && !ticked[i]) {
                ticked[i] = true
                if (to == 1f && sinceTick >= TICK_GAP) {
                    sinceTick = 0f
                    onEvent(RubbingEvent.Tick(i))
                }
            } else if (flown < .9f) {
                ticked[i] = false
            }
        }
    }

    private fun autoStep(a: AutoRub, h: Float) {
        a.time = min(a.duration, a.time + h)
        val parts = if (reducedMotion) 400 else 1
        val from = a.at
        val to = a.along.last() * ease(a.time / a.duration)
        for (k in 1..parts) {
            val q = lerp(from, to, k / parts.toFloat())
            var i = 1
            while (i < a.along.size - 1 && a.along[i] < q) i++
            val span = (a.along[i] - a.along[i - 1]).takeIf { it != 0f } ?: 1f
            val f = ((q - a.along[i - 1]) / span).coerceIn(0f, 1f)
            val x = lerp(a.x[i - 1], a.x[i], f)
            val y = lerp(a.y[i - 1], a.y[i], f)
            if (hypot(x - a.stroke.x, y - a.stroke.y) > 3f) {
                a.stroke.time = 0
                strokeTo(a.stroke, x, y, 9)
            }
        }
        a.at = to
        if (a.time >= a.duration) {
            auto = null
            checkRead()
            onEvent(RubbingEvent.AllRead)
            ui()
        }
    }

    private fun strokeTo(stroke: Stroke, x: Float, y: Float, timeMillis: Long) {
        val dx = x - stroke.x
        val dy = y - stroke.y
        val length = hypot(dx, dy)
        if (length < MIN_STROKE) return
        val speed = length / max(6L, timeMillis - stroke.time)
        stroke.press = lerp(stroke.press, lerp(1.25f, .55f, smooth(.15f, 1.9f, speed)), .5f)
        val dabs = max(1, ceil(length / 4.5f).toInt())
        val vx = dx / length
        val vy = dy / length
        if (stroke.directionX * vx + stroke.directionY * vy < 0f) {
            stroke.directionX = -stroke.directionX
            stroke.directionY = -stroke.directionY
        }
        for (i in 1..dabs) {
            val q = i / dabs.toFloat()
            stroke.directionX = lerp(stroke.directionX, vx, .4f)
            stroke.directionY = lerp(stroke.directionY, vy, .4f)
            val norm = hypot(stroke.directionX, stroke.directionY).takeIf { it != 0f } ?: 1f
            page.dab(
                stroke.x + dx * q,
                stroke.y + dy * q,
                stroke.directionX / norm,
                stroke.directionY / norm,
                stroke.press,
            )
        }
        stroke.x = x
        stroke.y = y
        stroke.time = timeMillis
        stickX = x
        stickY = y
        hiss = max(hiss, speed.coerceIn(.1f, 1.4f))
        pendingRead = true
    }

    private fun checkRead() {
        pendingRead = false
        var any = false
        for (line in page.darkLines()) {
            if (read[line]) continue
            read[line] = true
            any = true
            editKept = 0
            onEvent(RubbingEvent.Read(line))
        }
        if (any) ui()
    }

    private fun take() {
        if (taken != null) page.drop()
        val lines = (0 until lineCount).filter { read[it] }
        taken = lines
        editKept = 0
        leaves = page.take(lines)
        ticked = BooleanArray(leaves.size)
    }

    private fun unland(): Int {
        if (!landed) return 0
        landed = false
        val back = page.unland()
        taken = back.lines
        leaves = back.leaves
        ticked = BooleanArray(leaves.size) { true }
        for (line in back.wiped) {
            read[line] = false
            wash[line] = 0f
        }
        if (back.kept > 0) {
            editKept = back.kept
            onEvent(RubbingEvent.EditKept(back.kept))
        }
        ui()
        return back.kept
    }

    private fun grab(
        which: SheetValue,
        x: Float,
        y: Float,
        id: Int,
        timeMillis: Long,
        scripted: Boolean,
    ) {
        val goal = target(which)
        val from = if (goal == null) value(which) else 1f - goal
        drag = Drag(which, id, x, y, value(which), goal, from, scripted, timeMillis)
        backFrom = null
        if (which == SheetValue.Drape) {
            targetU = null
            speedU = 0f
        } else {
            targetP = null
            speedP = 0f
        }
        onEvent(RubbingEvent.Paper)
    }

    private fun endDrag(timeMillis: Long?) {
        val d = drag ?: return
        drag = null
        val velocity =
            if (timeMillis != null && timeMillis - d.time < 90) d.velocity.coerceIn(-4f, 4f) else 0f
        val aim = value(d.value) + velocity * .2f
        val to =
            if (!d.moved && d.goal != null) {
                d.goal
            } else if (d.from <= .5f) {
                if (aim > .3f) 1f else 0f
            } else {
                if (aim < .7f) 0f else 1f
            }
        if (d.value == SheetValue.Drape) {
            speedU = velocity
            targetU = to
        } else {
            speedP = velocity
            targetP = to
        }
        ramp = min(1f, abs(velocity))
        if (reducedMotion) finish()
        ui()
    }

    private fun go(which: SheetValue, to: Float) {
        if (which == SheetValue.Drape) targetU = to else targetP = to
        ramp = 0f
        ui()
    }

    private fun settle(which: SheetValue, to: Float) {
        if (which == SheetValue.Drape) {
            targetU = null
            speedU = 0f
            if (to == 0f) {
                page.clean()
                forget()
            }
        } else {
            targetP = null
            speedP = 0f
            if (to == 1f) settleLifted() else if (to == 0f && settlePutBack()) return
        }
        ui()
    }

    private fun settleLifted() {
        val count = taken.orEmpty().size
        if (count == 0) {
            val kept = page.hasText()
            p = 0f
            u = 0f
            taken = null
            leaves = FloatArray(0)
            page.drop()
            page.clean()
            forget()
            onEvent(if (kept) RubbingEvent.PutAway else RubbingEvent.NothingCopied)
        } else {
            page.land()
            landed = true
            editKept = 0
            onEvent(RubbingEvent.Done)
            onEvent(RubbingEvent.Copied(count))
        }
    }

    private fun settlePutBack(): Boolean {
        page.drop()
        taken = null
        leaves = FloatArray(0)
        if (!putAwayNext) return false
        putAwayNext = false
        go(SheetValue.Drape, 0f)
        return true
    }

    private fun finish() {
        while (targetU != null || targetP != null) {
            for (which in SheetValue.entries) {
                val to = target(which) ?: continue
                set(which, to)
                settle(which, to)
            }
        }
        curl = if (u >= 1f) 1f else 0f
    }

    private fun forget() {
        read.fill(false)
        wash.fill(0f)
        editKept = 0
    }

    private fun value(which: SheetValue): Float = if (which == SheetValue.Drape) u else p

    private fun set(which: SheetValue, to: Float) {
        if (which == SheetValue.Drape) u = to else p = to
    }

    private fun target(which: SheetValue): Float? =
        if (which == SheetValue.Drape) targetU else targetP

    private fun onCorner(x: Float, y: Float): Boolean =
        x >= width - 93f && x <= width - 27f && y >= height - 58f && y <= height + 8f

    private fun changed() {
        mode =
            when {
                u >= 1f && p >= 1f -> RubbingMode.Copied
                u >= 1f && p <= 0f -> RubbingMode.Draped
                u <= 0f -> RubbingMode.Idle
                else -> RubbingMode.Moving
            }
        takesBack = !landed && u > 0f && targetU != 0f
        busy =
            targetU != null ||
                targetP != null ||
                auto != null ||
                pendingRead ||
                curl != (if (u >= 1f) 1f else 0f) ||
                stick != (if (rub != null) 1f else 0f) ||
                hiss > 0f ||
                (0 until lineCount).any { read[it] && wash[it] < 1f }
        page.freeze(u > 0f && (u < 1f || p > 0f), if (p > 0f) takenLines else emptyList())
        frame++
    }

    private fun ui() {
        val count = read.count { it }
        val up = targetP == 1f || (p > 0f && targetP == null && p > .5f)
        val over = targetU == 1f || u >= 1f
        val out = over && u > 0f && targetU != 0f
        var nextStatus: RubbingStatus = RubbingStatus.Photo
        var nextAction = RubbingAction.CopyText
        if (out) {
            when {
                up && count > 0 -> {
                    nextAction = RubbingAction.Undo
                    nextStatus = RubbingStatus.Copied(count)
                }
                auto != null -> {
                    nextAction = RubbingAction.Rubbing
                    nextStatus = RubbingStatus.Reading
                }
                count > 0 -> {
                    nextAction = RubbingAction.Lift
                    nextStatus =
                        if (count == lineCount) {
                            RubbingStatus.AllUp
                        } else {
                            RubbingStatus.LinesUp(count, lineCount)
                        }
                }
                else -> {
                    nextAction = RubbingAction.RubAll
                    nextStatus = RubbingStatus.RubHint
                }
            }
            if (editKept > 0) nextStatus = RubbingStatus.EditKept(editKept)
        }
        status = nextStatus
        action = nextAction
        canPutAway = out && !up
    }

    private companion object {
        const val SUBSTEP = 1f / 120f
        const val RUB_ALL_SECONDS = 4.2f
        const val TICK_GAP = .04f
        const val MIN_STROKE = .667f
        const val GRIP = 29f
        const val AUTO_ID = Int.MIN_VALUE

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        fun ease(t: Float) = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).let { it * it } / 2

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }
    }
}
