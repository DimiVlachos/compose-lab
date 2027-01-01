@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val UndoWidth = 86f
internal const val UndoHeight = 62f
internal const val PanHalfHeight = 66f
internal const val PanEdge = 26f

private const val Step = 1f / 120f
private const val Slop = 7f
private const val UpAndDown = 1.3f
private const val Go = 104f
private const val Flick = 550f
private const val FlickLeast = 24f
private const val ThrownBack = 400f
private const val Fastest = 1800f
private const val StillAfterMs = 90L
private const val TapMs = 320L
private const val RowSpring = 11f
private const val TripSpring = 8.8f
private const val CoastFriction = 4.2f
private const val RowPad = 8f
private const val PanRoom = 164f
private const val WideRoom = 8f
private const val FilmLeft = .12f
private const val Script = -1L

internal class Recipe(val name: String, val from: String, val time: String)

internal enum class ButterPhase {
    Drag,
    Back,
    Falling,
    Melting,
    Film,
    Rushed,
    Returning,
}

internal enum class ButterSound {
    Drop,
    Land,
    Back,
}

internal enum class ButterNews {
    Deleted,
    Undone,
    Gone,
    Lapsed,
    Returned,
}

internal class ButterRow(val index: Int, val recipe: Recipe) {
    var y = 0f
    var v = 0f
    var gone = false
}

internal class ButterBody(val row: ButterRow) {
    var phase = ButterPhase.Drag
    var dx = 0f
    var vx = 0f
    var f = 0f
    var fv = 0f
    var m = 0f
    var thin = 0f
    var alpha = 1f
    var warm = 0f
    var arrived = false
    val seed = (row.index * .37f) % 1f

    val inPan
        get() =
            phase == ButterPhase.Falling ||
                phase == ButterPhase.Melting ||
                phase == ButterPhase.Film ||
                phase == ButterPhase.Rushed

    val holdsRow
        get() = !inPan
}

internal inline fun butterClamp(value: Float, low: Float = 0f, high: Float = 1f): Float =
    if (value < low) low else if (value > high) high else value

internal inline fun butterSmooth(from: Float, to: Float, value: Float): Float {
    val t = butterClamp((value - from) / (to - from))
    return t * t * (3 - 2 * t)
}

internal inline fun butterMix(from: Float, to: Float, part: Float): Float =
    from + (to - from) * part

internal fun butterProgress(dx: Float) = butterSmooth(0f, 150f, abs(dx))

internal fun butterMatter(dx: Float, f: Float) =
    1 - (1 - .5f * butterProgress(dx)) * (1 - f.coerceIn(0f, 1f))

// Everything in dp, the rows' and the pan's edges on whole pixels.
internal class ButterLayout(
    val width: Float,
    val height: Float,
    val density: Float,
    val wide: Boolean = isWideStage(width.dp, height.dp),
    rowHeight: Float = 62f,
    listTop: Float = 68f,
    val bottomInset: Float = 0f,
) {
    val rowHeight = snap(rowHeight)
    val listTop = snap(listTop)
    val listWidth = if (wide) snap(width / 2) else width
    val rowLeft = snap(RowPad)
    val rowWidth = listWidth - 2 * rowLeft
    val rowCentre = rowLeft + rowWidth / 2
    val panWidth = min((if (wide) width / 2 else width) - 24f, 372f)
    val panLeft = if (wide) width * .75f - panWidth / 2 else (width - panWidth) / 2
    val panRest = height - 82f
    val panDrop = 162f + bottomInset
    // Where the pat lies in the pan, moved left only where it would reach under Undo.
    val patX = panLeft + min(122f, panWidth - 98f - 91f - 6f)
    val bottomRoom = if (wide) WideRoom else PanRoom

    fun snap(value: Float) = (value * density).roundToInt() / density
}

private sealed class Touch(val id: Long) {
    class Press(
        id: Long,
        val row: ButterRow?,
        val x: Float,
        val y: Float,
        val at: Long,
    ) : Touch(id)

    class Drag(id: Long, val body: ButterBody, val x0: Float, var at: Long) : Touch(id) {
        var to = body.dx
        var speed = 0f
    }

    class Scroll(id: Long, val y0: Float, val from: Float, var last: Float, var at: Long) :
        Touch(id) {
        var speed = 0f
    }

    class Hold(
        id: Long,
        val x: Float,
        val y: Float,
        val at: Long,
        val pan: Float,
        val onUndo: Boolean,
    ) : Touch(id) {
        var slid = false
    }

    class Ignored(id: Long) : Touch(id)
}

internal class ButterMeltState(recipes: List<Recipe>) {
    val rows = recipes.mapIndexed { i, r -> ButterRow(i, r) }
    val bodies = mutableListOf<ButterBody>()

    var layout: ButterLayout? = null
        private set

    var reducedMotion = false
    var lifeSeconds = 6f
    var onSound: ((ButterSound) -> Unit)? = null
    var onNews: ((ButterNews, ButterRow) -> Unit)? = null

    // Moves with everything drawn, with the rows entering or leaving the tree, and with any input.
    var frame by mutableIntStateOf(0)
        private set

    var listVersion by mutableIntStateOf(0)
        private set

    var wake by mutableIntStateOf(0)
        private set

    var pan = 0f
        private set

    private var panSpeed = 0f

    var panAlpha = 1f
        private set

    var cool = 0f
        private set

    var heat = 0f
        private set

    var time = 0f
        private set

    var scroll = 0f
        private set

    var undoShade = 1f
        private set

    var pressed = 0f
        private set

    private var coast = 0f
    private var revealTo = Float.NaN
    private var listHeight = 0f
    private var listSpeed = 0f
    private var touch: Touch? = null
    private var focused: ButterRow? = null
    private var listKey = 0L
    private var drawn = 0L

    val liveRows: List<ButterRow>
        get() = rows.filter { !it.gone || bodyOf(it)?.phase == ButterPhase.Returning }

    val savedCount: Int
        get() = rows.count { !it.gone }

    val undoable: ButterBody?
        get() = bodies.firstOrNull {
            it.phase == ButterPhase.Falling ||
                it.phase == ButterPhase.Melting ||
                it.phase == ButterPhase.Film && it.thin < FilmLeft
        }

    val undoPressed: Boolean
        get() = (touch as? Touch.Hold)?.let { it.onUndo && !it.slid } == true

    val paused: Boolean
        get() = undoable != null && (touch as? Touch.Hold)?.onUndo == false && cool > .5f

    val panY: Float
        get() = layout?.let { it.panRest + (1 - pan) * it.panDrop } ?: 0f

    val panShows: Boolean
        get() = pan > .001f

    val undoShows: Boolean
        get() = pan > .01f || undoable != null

    val undoLeft: Float
        get() = layout?.let { it.panLeft + it.panWidth - 98f } ?: 0f

    val undoTop: Float
        get() = panY - UndoHeight / 2

    val maxScroll: Float
        get() = layout?.let { scrollLimit(it, listHeight) } ?: 0f

    val settled: Boolean
        get() {
            val l = layout ?: return true
            val moving = touch is Touch.Drag || touch is Touch.Scroll
            return bodies.isEmpty() &&
                !moving &&
                coast == 0f &&
                revealTo.isNaN() &&
                pan == 0f &&
                (reducedMotion || panSpeed == 0f) &&
                cool == 0f &&
                heat == 0f &&
                pressed == 0f &&
                listHeight == savedCount * l.rowHeight &&
                rows.all { it.y == slot(it, l) && it.v == 0f }
        }

    fun isHeld(row: ButterRow): Boolean = bodyOf(row) != null

    // The first of the row's bodies that still stands for it in the list.
    fun bodyOf(row: ButterRow): ButterBody? {
        for (body in bodies) if (body.row === row && body.holdsRow) return body
        return null
    }

    fun rowTop(row: ButterRow): Float {
        val l = layout ?: return 0f
        return l.snap(l.listTop + row.y - scroll)
    }

    fun centreX(body: ButterBody): Float {
        val l = layout ?: return 0f
        return butterMix(l.rowCentre + body.dx, l.patX, body.f)
    }

    // The middle of the pat's foot on its way, before it is thickened and lifted.
    fun centreY(body: ButterBody): Float {
        val l = layout ?: return 0f
        return butterMix(rowTop(body.row) + l.rowHeight / 2, panY + 10f, body.f)
    }

    fun arrange(layout: ButterLayout) {
        this.layout = layout
        for (row in rows) {
            row.y = slot(row, layout)
            row.v = 0f
        }
        listHeight = savedCount * layout.rowHeight
        listSpeed = 0f
        scroll = scroll.coerceIn(0f, scrollLimit(layout, listHeight))
        revealTo = Float.NaN
        focused?.takeIf { !it.gone }?.let { scroll = revealed(it, layout) ?: scroll }
        if (pan == 0f) panAlpha = if (reducedMotion) 0f else 1f
    }

    fun reset() {
        bodies.clear()
        touch = null
        focused = null
        for (row in rows) row.gone = false
        pan = 0f
        panSpeed = 0f
        cool = 0f
        heat = 0f
        pressed = 0f
        coast = 0f
        scroll = 0f
        undoShade = 1f
        layout?.let { arrange(it) }
        changed()
    }

    // ---------- Touch ----------

    fun down(x: Float, y: Float, at: Long, id: Long = 0, scripted: Boolean = false) {
        val l = layout ?: return
        val current = touch
        if (current != null) {
            if (scripted || current.id != Script) return
            cancel(Script)
        }
        val finger = if (scripted) Script else id
        coast = 0f
        revealTo = Float.NaN
        val undo = undoable
        val onUndo = undo != null && onUndoButton(x, y)
        val onPan = pan > .5f && y > panY - 84f && (!l.wide || x > l.listWidth)
        touch =
            when {
                onUndo || onPan && undo != null -> Touch.Hold(finger, x, y, at, pan, onUndo)
                onPan -> Touch.Ignored(finger)
                else -> Touch.Press(finger, caught(x, y, l) ?: rowAt(x, y, l), x, y, at)
            }
        wake++
    }

    fun move(x: Float, y: Float, at: Long, id: Long = 0, scripted: Boolean = false) {
        val current = touch ?: return
        if (current.id != if (scripted) Script else id) return
        when (current) {
            is Touch.Hold ->
                if (!current.slid && off(current, x, y)) {
                    current.slid = true
                    changed()
                }
            is Touch.Press -> claim(current, x, y, at)
            is Touch.Drag -> drag(current, x, at)
            is Touch.Scroll -> scrollTo(current, y, at)
            is Touch.Ignored -> Unit
        }
    }

    fun up(x: Float, y: Float, at: Long, id: Long = 0, scripted: Boolean = false) {
        val current = touch ?: return
        if (current.id != if (scripted) Script else id) return
        touch = null
        when (current) {
            is Touch.Hold -> {
                val quick = current.onUndo || at - current.at < TapMs
                if (quick && !current.slid && !off(current, x, y)) undo()
            }
            is Touch.Drag -> release(current, at)
            is Touch.Scroll ->
                if (at - current.at < StillAfterMs) {
                    coast = current.speed.coerceIn(-3 * Fastest, 3 * Fastest)
                }
            is Touch.Press,
            is Touch.Ignored -> Unit
        }
        wake++
    }

    // Lets the finger go without doing anything: a dragged row springs home.
    fun cancel(id: Long? = null) {
        val current = touch ?: return
        if (id != null && current.id != id) return
        touch = null
        if (current is Touch.Drag) {
            current.body.phase = ButterPhase.Back
            current.body.vx = 0f
        }
        changed()
    }

    fun cancelScripted() = cancel(Script)

    private fun onUndoButton(x: Float, y: Float, top: Float = undoTop) =
        x >= undoLeft && x < undoLeft + UndoWidth && y >= top && y < top + UndoHeight

    // The button rises with the pan, so a finger is held against where it was when it came down.
    private fun off(hold: Touch.Hold, x: Float, y: Float): Boolean {
        if (!hold.onUndo) return hypot(x - hold.x, y - hold.y) >= Slop
        val l = layout ?: return true
        return !onUndoButton(x, y, l.panRest + (1 - hold.pan) * l.panDrop - UndoHeight / 2)
    }

    private fun rowAt(x: Float, y: Float, l: ButterLayout): ButterRow? {
        if (y < l.listTop || x >= l.listWidth) return null
        return rows.firstOrNull {
            !it.gone && y >= rowTop(it) && y < rowTop(it) + l.rowHeight
        }
    }

    // A row on its way home is caught where it is headed while it is still near there.
    private fun caught(x: Float, y: Float, l: ButterLayout): ButterRow? {
        if (x >= l.listWidth) return null
        return bodies
            .firstOrNull {
                it.phase == ButterPhase.Returning &&
                    it.f < .5f &&
                    abs(y - rowTop(it.row) - l.rowHeight / 2) < l.rowHeight / 2
            }
            ?.row
    }

    private fun claim(press: Touch.Press, x: Float, y: Float, at: Long) {
        val dx = x - press.x
        val dy = y - press.y
        if (hypot(dx, dy) < Slop) return
        val row = press.row
        when {
            abs(dy) > abs(dx) * UpAndDown -> touch = Touch.Scroll(press.id, y, scroll, y, at)
            row == null -> touch = Touch.Ignored(press.id)
            else -> {
                val body = grab(row)
                body.vx = 0f
                val claimed = Touch.Drag(press.id, body, press.x - body.dx, press.at)
                touch = claimed
                drag(claimed, x, at)
            }
        }
        changed()
    }

    private fun grab(row: ButterRow): ButterBody {
        val body = bodyOf(row) ?: ButterBody(row).also { bodies.add(it) }
        body.phase = ButterPhase.Drag
        body.arrived = false
        row.gone = false
        return body
    }

    private fun drag(drag: Touch.Drag, x: Float, at: Long) {
        val n = x - drag.x0
        if (n == drag.to) return
        val dt = max(8L, at - drag.at) / 1000f
        drag.speed += ((n - drag.to) / dt - drag.speed) * min(1f, dt / .04f)
        drag.to = n
        drag.at = at
        frame++
    }

    private fun scrollTo(scrolling: Touch.Scroll, y: Float, at: Long) {
        val dt = max(8L, at - scrolling.at) / 1000f
        scrolling.speed += ((scrolling.last - y) / dt - scrolling.speed) * min(1f, dt / .04f)
        scrolling.last = y
        scrolling.at = at
        scroll = (scrolling.from - (y - scrolling.y0)).coerceIn(0f, maxScroll)
        changed()
    }

    private fun release(drag: Touch.Drag, at: Long) {
        val v = if (at - drag.at < StillAfterMs) drag.speed.coerceIn(-Fastest, Fastest) else 0f
        val to = drag.to
        val far = abs(to) > Go && v * to > -ThrownBack * abs(to)
        val flicked = abs(v) > Flick && abs(to) > FlickLeast && v * to > 0f
        if (far || flicked) {
            remove(drag.body.row, v)
        } else {
            drag.body.phase = ButterPhase.Back
            drag.body.vx = v
        }
        changed()
    }

    // ---------- Actions ----------

    fun delete(row: ButterRow): Boolean = remove(row, 0f)

    private fun remove(row: ButterRow, velocity: Float): Boolean {
        if (row.gone) return false
        for (body in bodies) {
            if (body.row !== row && body.inPan) body.phase = ButterPhase.Rushed
        }
        val body = grab(row)
        if ((touch as? Touch.Drag)?.body === body) touch = null
        body.phase = ButterPhase.Falling
        body.vx = velocity
        body.warm = 0f
        row.gone = true
        if (focused === row) focused = null else focused?.let { reveal(it) }
        if (reducedMotion) {
            body.f = 1f
            body.fv = 0f
            body.dx = 0f
            body.vx = 0f
            body.alpha = 0f
        }
        onSound?.invoke(ButterSound.Drop)
        onNews?.invoke(ButterNews.Deleted, row)
        changed()
        return true
    }

    fun undo(): Boolean {
        val body = undoable ?: return false
        body.phase = ButterPhase.Returning
        if (touch is Touch.Hold) touch = null
        onSound?.invoke(ButterSound.Back)
        onNews?.invoke(ButterNews.Undone, body.row)
        changed()
        return true
    }

    fun restoreAll() {
        undo()
        for (row in rows) row.gone = false
        scroll = 0f
        coast = 0f
        revealTo = Float.NaN
        layout?.let { l ->
            for (row in rows) {
                row.y = slot(row, l)
                row.v = 0f
            }
            listHeight = savedCount * l.rowHeight
            listSpeed = 0f
        }
        changed()
    }

    // Scrolls [row] out from under the pan, or back onto the stage.
    fun reveal(row: ButterRow) {
        val l = layout ?: return
        revealTo = revealed(row, l) ?: return
        coast = 0f
        wake++
    }

    fun focusChanged(row: ButterRow, has: Boolean) {
        if (has) {
            focused = row
            reveal(row)
        } else if (focused === row) {
            focused = null
        }
    }

    private fun revealed(row: ButterRow, l: ButterLayout): Float? {
        val top = l.listTop + slot(row, l)
        val covered = !l.wide && (undoable != null || pan > .5f)
        val foot = if (covered) l.panRest - PanHalfHeight else l.height
        val target =
            when {
                top - scroll < l.listTop -> top - l.listTop
                top + l.rowHeight - scroll > foot -> top + l.rowHeight - foot
                else -> return null
            }
        return target.coerceIn(0f, scrollLimit(l, savedCount * l.rowHeight))
    }

    fun scrollBy(by: Float): Float {
        val before = scroll
        scroll = (scroll + by).coerceIn(0f, maxScroll)
        coast = 0f
        revealTo = Float.NaN
        if (scroll != before) changed()
        return scroll - before
    }

    // ---------- Motion ----------

    fun step(seconds: Float) {
        val l = layout ?: return
        handBack()
        var left = seconds.coerceIn(0f, .1f)
        while (left > 1e-6f) {
            val h = min(Step, left)
            advance(h, l)
            left -= h
        }
        arrive(l)
        val now = picture()
        if (now != drawn) {
            drawn = now
            frame++
        }
        list()
    }

    private fun changed() {
        frame++
        wake++
        list()
    }

    private fun list() {
        var key = (undoable?.row?.index ?: -1).toLong()
        for (row in rows) key = key * 31 + if (row.gone) 1 else 0
        for (body in bodies) {
            if (body.phase == ButterPhase.Returning) key = key * 31 + body.row.index
        }
        if (key != listKey) {
            listKey = key
            listVersion++
        }
    }

    // A fingerprint of what is drawn: the clock alone, under a held pan, draws nothing new.
    private fun picture(): Long {
        var key = 17L
        fun mix(value: Float) {
            key = key * 1000003 + value.toRawBits()
        }
        mix(pan)
        mix(panAlpha)
        mix(cool)
        mix(scroll)
        mix(pressed)
        mix(undoShade)
        for (row in rows) {
            mix(row.y)
            if (row.gone) mix(1f)
        }
        for (body in bodies) {
            mix(body.phase.ordinal.toFloat())
            mix(body.dx)
            mix(body.f)
            mix(body.m)
            mix(body.thin)
            mix(body.alpha)
        }
        return key
    }

    private fun handBack() {
        var i = 0
        while (i < bodies.size) {
            val body = bodies[i]
            if (body.arrived) {
                bodies.removeAt(i)
                body.row.gone = false
                if (body.phase == ButterPhase.Returning) {
                    onNews?.invoke(ButterNews.Returned, body.row)
                }
            } else {
                i++
            }
        }
    }

    private fun arrive(l: ButterLayout) {
        val half = .5f / l.density
        for (body in bodies) {
            val goingHome =
                body.phase == ButterPhase.Back ||
                    body.phase == ButterPhase.Returning && !reducedMotion
            if (!goingHome || body.arrived) continue
            val row = body.row
            val flight =
                max(
                    abs(panY + 10f - rowTop(row) - l.rowHeight / 2),
                    abs(l.patX - l.rowCentre),
                )
            val near =
                body.m == 0f &&
                    body.thin == 0f &&
                    abs(body.dx) < half &&
                    abs(body.vx) < 6f &&
                    abs(body.f) * flight < half &&
                    abs(body.fv) < .03f &&
                    abs(row.y - slot(row, l)) < half
            if (!near) continue
            body.dx = 0f
            body.vx = 0f
            body.f = 0f
            body.fv = 0f
            row.y = slot(row, l)
            row.v = 0f
            body.arrived = true
        }
    }

    private fun advance(h: Float, l: ButterLayout) {
        time += h * (1 - cool * .95f)
        val held = touch is Touch.Hold
        cool += ((if (held) 1f else 0f) - cool) * (1 - exp(-h * 5))
        if (abs(cool - if (held) 1f else 0f) < .001f) cool = if (held) 1f else 0f
        pressed += ((if (undoPressed) 1f else 0f) - pressed) * (1 - exp(-h * 20))
        if (abs(pressed - if (undoPressed) 1f else 0f) < .005f) {
            pressed = if (undoPressed) 1f else 0f
        }
        var want = 0f
        var melting = false
        var i = 0
        while (i < bodies.size) {
            val body = bodies[i]
            if (!body.arrived && !stepBody(body, h, l)) {
                bodies.removeAt(i)
                continue
            }
            if (body.phase == ButterPhase.Melting) melting = true
            want = max(want, wanted(body))
            i++
        }
        stepPan(want, h)
        shade()
        stepRows(h, l)
        stepScroll(h, l)
        heat += ((if (melting && !reducedMotion) 1 - cool else 0f) - heat) * (1 - exp(-h * 4))
        if (!melting && heat < .001f) heat = 0f
    }

    // False once the body has nothing left to show.
    private fun stepBody(body: ButterBody, h: Float, l: ButterLayout): Boolean {
        val drag = (touch as? Touch.Drag)?.takeIf { it.body === body }
        if (drag != null) {
            val before = body.dx
            body.dx += (drag.to - body.dx) * (1 - exp(-h * 55))
            if (abs(drag.to - body.dx) < .01f) body.dx = drag.to
            body.vx = (body.dx - before) / h
        } else {
            val w = if (body.inPan) 9.5f else 13f
            body.vx += (w * w * -body.dx - 2 * w * body.vx) * h
            body.dx += body.vx * h
        }
        val returning = body.phase == ButterPhase.Returning
        val stay = body.inPan || returning && body.m >= .22f
        val to = if (stay) 1f else 0f
        body.fv += (TripSpring * TripSpring * (to - body.f) - 2 * TripSpring * body.fv) * h
        body.f += body.fv * h
        if (stay && 1 - body.f < .0006f && abs(body.fv) < .01f) {
            body.f = 1f
            body.fv = 0f
        }
        if (reducedMotion) {
            if (body.inPan) body.alpha = min(1f, body.alpha + h / .25f)
            if (returning) {
                body.f = 1f
                body.fv = 0f
                if (body.m < .03f) body.alpha -= h / .25f
                if (body.alpha <= 0f) {
                    body.row.gone = false
                    onNews?.invoke(ButterNews.Returned, body.row)
                    return false
                }
            }
        }
        if (body.phase == ButterPhase.Falling && body.f > .965f) {
            body.phase = ButterPhase.Melting
            onSound?.invoke(ButterSound.Land)
        }
        return stepMelt(body, h)
    }

    private fun stepMelt(body: ButterBody, h: Float): Boolean {
        when (body.phase) {
            ButterPhase.Melting -> {
                body.warm = min(1f, body.warm + h / .5f)
                body.m = min(1f, body.m + h / (lifeSeconds - .25f) * body.warm * (1 - cool))
                if (body.m >= 1f) {
                    body.phase = ButterPhase.Film
                    onNews?.invoke(ButterNews.Gone, body.row)
                }
            }
            ButterPhase.Rushed -> body.m = min(1f, body.m + h / .5f)
            ButterPhase.Drag,
            ButterPhase.Back,
            ButterPhase.Returning -> {
                body.warm = 0f
                body.thin = max(0f, body.thin - h / .2f)
                body.m *= exp(-h * 6.5f)
                if (body.m < .002f) body.m = 0f
                if (body.phase == ButterPhase.Returning && body.f < .9f && !reducedMotion) {
                    body.row.gone = false
                }
            }
            ButterPhase.Falling,
            ButterPhase.Film -> Unit
        }
        val rushed = body.phase == ButterPhase.Rushed
        if (body.m >= 1f && (rushed || body.phase == ButterPhase.Film)) {
            val before = body.thin
            body.thin = min(1f, body.thin + h / if (rushed) .45f else 1.5f)
            if (!rushed && before < FilmLeft && body.thin >= FilmLeft) {
                onNews?.invoke(ButterNews.Lapsed, body.row)
            }
            if (body.thin >= 1f) return false
        }
        return true
    }

    private fun wanted(body: ButterBody): Float =
        when {
            body.inPan -> if (body.phase == ButterPhase.Film && body.thin > .72f) 0f else 1f
            body.phase == ButterPhase.Returning -> butterSmooth(.25f, .8f, body.f)
            else -> .3f * butterProgress(body.dx)
        }

    private fun stepPan(want: Float, h: Float) {
        if (reducedMotion) {
            panAlpha = (panAlpha + (if (want > .5f) h else -h) / .25f).coerceIn(0f, 1f)
            pan = if (panAlpha > 0f) 1f else 0f
            return
        }
        panAlpha = 1f
        val w = if (want > .9f) 9.5f else 7.5f
        panSpeed += (w * w * (want - pan) - 2 * w * panSpeed) * h
        pan += panSpeed * h
        if (abs(pan - want) < .0008f && abs(panSpeed) < .01f) {
            pan = want
            panSpeed = 0f
        }
    }

    private fun shade() {
        if (!undoShows) {
            if (bodies.isEmpty() && pan == 0f) undoShade = 1f
            return
        }
        val film = bodies.firstOrNull { it.phase == ButterPhase.Film }
        if (film != null && undoable == null) {
            undoShade = 1 - butterSmooth(FilmLeft, .5f, film.thin)
        } else if (bodies.isNotEmpty()) {
            undoShade = 1f
        }
    }

    private fun stepRows(h: Float, l: ButterLayout) {
        var n = 0
        for (row in rows) {
            val to = n * l.rowHeight
            row.v += (RowSpring * RowSpring * (to - row.y) - 2 * RowSpring * row.v) * h
            row.y += row.v * h
            if (reducedMotion || abs(row.y - to) < .05f && abs(row.v) < 1f) {
                row.y = to
                row.v = 0f
            }
            if (!row.gone) n++
        }
        val height = n * l.rowHeight
        listSpeed += (RowSpring * RowSpring * (height - listHeight) - 2 * RowSpring * listSpeed) * h
        listHeight += listSpeed * h
        if (reducedMotion || abs(listHeight - height) < .05f && abs(listSpeed) < 1f) {
            listHeight = height
            listSpeed = 0f
        }
    }

    private fun stepScroll(h: Float, l: ButterLayout) {
        val limit = scrollLimit(l, listHeight)
        if (coast != 0f) {
            scroll += coast * h
            coast *= exp(-h * CoastFriction)
            if (abs(coast) < 10f || scroll <= 0f || scroll >= limit) coast = 0f
        }
        if (!revealTo.isNaN()) {
            scroll += (revealTo - scroll) * (1 - exp(-h * 12))
            if (abs(revealTo - scroll) < .25f) {
                scroll = revealTo
                revealTo = Float.NaN
            }
        }
        scroll = scroll.coerceIn(0f, limit)
    }

    private fun scrollLimit(l: ButterLayout, height: Float) =
        max(0f, l.listTop + height + l.bottomRoom - l.height)

    // The row's place in the list: under the rows above it that are still there.
    private fun slot(row: ButterRow, l: ButterLayout): Float {
        var n = 0
        for (other in rows) {
            if (other === row) break
            if (!other.gone) n++
        }
        return n * l.rowHeight
    }
}
