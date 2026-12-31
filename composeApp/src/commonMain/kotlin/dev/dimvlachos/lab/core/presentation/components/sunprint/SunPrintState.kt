package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign

internal enum class SunPrintPhase {
    Chat,
    Select,
    Paper,
    Rinse,
    Print,
    Leave,
}

internal enum class SunPrintEvent {
    Brush,
    Lift,
    Pick,
    Drop,
    SheetFull,
    Printed,
    Home,
}

internal sealed interface SunPrintSaid {
    data class Selected(val count: Int) : SunPrintSaid

    data object Cleared : SunPrintSaid

    data object SheetFull : SunPrintSaid

    data object SelectMessages : SunPrintSaid

    data object Laid : SunPrintSaid

    data object SunFirst : SunPrintSaid

    data object SunMoving : SunPrintSaid

    data object ReadyToRinse : SunPrintSaid

    data object Rinsing : SunPrintSaid

    data object Printed : SunPrintSaid

    data object Back : SunPrintSaid

    data object InChat : SunPrintSaid

    data class LeftOut(val index: Int) : SunPrintSaid

    data class PutBack(val index: Int) : SunPrintSaid

    data object NothingLeft : SunPrintSaid

    data object ShareFailed : SunPrintSaid
}

internal enum class SunPrintNotice {
    SheetFull,
    ShareFailed,
}

// Runs at a limited speed and can turn round without a jump.
internal class Glide(private val max: Float, private val gain: Float) {
    var x = 0f
    var v = 0f
    var to = 0f

    val moving: Boolean
        get() = x != to || v != 0f

    fun run(h: Float) {
        val left = to - x
        if (left == 0f && v == 0f) return
        val target = sign(left) * min(max, .05f + abs(left) * gain)
        v += (target - v) * (1f - exp(-h * 7f))
        val n = x + v * h
        if ((left > 0f && n >= to) || (left < 0f && n <= to) || left == 0f) {
            snap(to)
        } else {
            x = n.coerceIn(0f, 1f)
            if (x != n) v = 0f
        }
    }

    fun snap(value: Float) {
        x = value
        v = 0f
    }

    fun reset() {
        snap(0f)
        to = 0f
    }
}

// [index] counts from 1, the date label being 0.
internal class SunPrintItem(val index: Int, val message: PrintMessage) {
    val fern: Boolean = message.picture == PrintPicture.Fern
    val mine: Boolean = message.mine
    var size = BlockSize(0f, 0f)
    var row = 0f
    var selected = false
    var out = false
    var check = 0f
    val outBy = Glide(1.7f, 4.5f)

    var cover = 0f
    var side = 0
    var dx = 0f
    var dy = 0f
    var press = 0f
    var placed: Placed? = null

    fun block(): SheetBlock = SheetBlock(index, size.width, size.height, fern, mine)

    fun clear() {
        selected = false
        out = false
        outBy.reset()
        cover = 0f
        side = 0
        dx = 0f
        dy = 0f
        check = 0f
        press = 0f
    }
}

private enum class TouchKind {
    None,
    Chat,
    Held,
    Scroll,
    MaybePull,
    Pull,
    Rinse,
    Sun,
    Maybe,
    Lift,
}

private class Touch(
    var x0: Float,
    var y0: Float,
    var time: Long,
) {
    var lx = x0
    var ly = y0
    var vx = 0f
    var vy = 0f
    var kind = TouchKind.None
    var base = 0f
    var to = 0f
    var item: SunPrintItem? = null
    var holdAt = 0f
    var moved = false
    var told = false
}

private const val Step = 1f / 120f
private const val Hold = .42f
private const val Slop = 9f
private const val SunGrab = 34f
private const val BackReach = .35f

// Positions are in dp on the stage, times in seconds.
@Stable
internal class SunPrintState(messages: List<PrintMessage>) {
    init {
        require(messages.size <= PaperLook.Zones) {
            "A sheet takes at most ${PaperLook.Zones} messages, not ${messages.size}"
        }
    }

    val items: List<SunPrintItem> = messages.mapIndexed { i, m -> SunPrintItem(i + 1, m) }

    var reducedMotion = false
    var onEvent: (SunPrintEvent) -> Unit = {}

    val picking = Glide(3.4f, 7f)
    val laying = Glide(.78f, 2.4f)
    val sun = Glide(.42f, 3f)
    val rinse = Glide(.62f, 2.6f)
    val drying = Glide(.42f, 2.6f)
    val card = Glide(1f, 2.8f)
    val pulled = Glide(.95f, 2.6f)

    var stage: SunPrintStage? = null
        private set

    var labelSize = BlockSize(0f, 0f)
        private set

    var labelRow = 0f
        private set

    var overflow = 0f
        private set

    var scroll = 0f
        private set

    private var scrollSpeed = 0f

    var time = 0f
        private set

    var nudge = 0f
        private set

    // Smoothed, for their sounds.
    var flow = 0f
        private set

    var sweep = 0f
        private set

    // How much of the exposure shows.
    var lit = 0f
        private set

    private var mapsReady = false

    // For what is drawn; [revision] is for what is composed.
    var frame by mutableIntStateOf(0)
        private set

    var phase by mutableStateOf(SunPrintPhase.Chat)
        private set

    var revision by mutableIntStateOf(0)
        private set

    var laidRevision by mutableIntStateOf(0)
        private set

    private var heard by mutableStateOf<SunPrintSaid?>(null)

    // So that the same status twice running is told twice.
    var sayings by mutableIntStateOf(0)
        private set

    var said: SunPrintSaid?
        get() = heard
        private set(value) {
            heard = value
            sayings++
        }

    var notice by mutableStateOf<SunPrintNotice?>(null)
        private set

    var ready by mutableStateOf(false)
        private set

    private var noticeFor = 0f
    private var clock = 0f
    private var leaving = false
    private var chase = false
    private var touch: Touch? = null
    private var backHoldsLaying = false
    private var backHoldsPull = false
    private var backFrom = 0f
    private val outs = mutableListOf<SunPrintItem>()

    val touched: Boolean
        get() = touch != null

    val held: SunPrintItem?
        get() = touch?.takeIf { it.kind == TouchKind.Lift }?.item

    val chosen: List<SunPrintItem>
        get() = items.filter { it.selected && !it.out }

    val anyOut: Boolean
        get() = items.any { it.selected && it.out }

    val busy: Boolean
        get() =
            touch != null ||
                listOf(picking, sun, rinse, drying, card).any { it.moving } ||
                // A back gesture holds these where it has them.
                (laying.moving && !backHoldsLaying) ||
                (pulled.moving && !backHoldsPull) ||
                chase ||
                nudge > 0f ||
                noticeFor > 0f ||
                scrollSpeed != 0f ||
                scroll != scroll.coerceIn(0f, overflow) ||
                (leaving && rinse.x == 0f) ||
                (mapsReady && lit < 1f) ||
                flow > 0f ||
                sweep > 0f ||
                items.any { !settled(it) }

    private fun settled(m: SunPrintItem): Boolean =
        m.check == checkTarget(m) &&
            m.press == 0f &&
            !m.outBy.moving &&
            (m.out || (m.dx == 0f && m.dy == 0f)) &&
            m.cover == if (covers(m)) 1f else 0f

    private fun checkTarget(m: SunPrintItem) = if (m.selected && laying.x <= .5f) 1f else 0f

    private fun covers(m: SunPrintItem) =
        m.selected && !m.out && m.outBy.x < .12f && hypot(m.dx, m.dy) < 14f

    fun layout(stage: SunPrintStage, label: BlockSize, sizes: List<BlockSize>) {
        require(sizes.size == items.size)
        if (stage == this.stage && label == labelSize && sizes == measured) return
        this.stage = stage
        labelSize = label
        measured = sizes
        val fernAt = items.indexOfFirst { it.fern }
        val places = placeChat(stage, label, sizes, fernAt)
        items.forEachIndexed { i, m ->
            m.size = if (m.fern) places.fern else sizes[i]
            m.row = places.rows[i + 1]
        }
        labelRow = places.rows[0]
        overflow = places.overflow
        scroll = scroll.coerceIn(0f, overflow)
        compose()
        revision++
        changed()
    }

    private var measured: List<BlockSize> = emptyList()

    private fun compose() {
        val stage = stage ?: return
        val picked = items.filter { it.selected }
        val placed = compose(stage, picked.map { it.block() })
        items.forEach { it.placed = placed[it.index] }
        if (picked.isNotEmpty()) {
            laidRevision++
            lit = 0f
            mapsReady = false
        }
    }

    fun story(): Story {
        val stage = checkNotNull(stage)
        return Story(
            stage = stage,
            laid = laying.x * (1f - pulled.x),
            picking = picking.x,
            rinse = rinse.x,
            card = card.x,
            pulled = pulled.x,
            time = time,
            scroll = scroll,
            count = items.size,
        )
    }

    fun look(m: SunPrintItem): Look =
        Look(
            index = m.index,
            size = m.size,
            row = m.row,
            mine = m.mine,
            fern = m.fern,
            selected = m.selected,
            check = m.check,
            press = m.press,
            placed = m.placed,
            out = m.out,
            outBy = m.outBy.x,
            side = m.side,
            dx = m.dx,
            dy = m.dy,
        )

    fun pose(m: SunPrintItem, story: Story = story()): MessagePose = poseOf(story, look(m))

    fun sunPose(): SunPose =
        sunPose(checkNotNull(stage), sun.x, laying.x * (1f - pulled.x), card.x, nudge)

    fun headHeight(): Float = headHeight(checkNotNull(stage), laying.x * (1f - pulled.x), card.x)

    fun down(x: Float, y: Float, atMillis: Long) {
        val stage = stage ?: return
        if (touch != null) return
        val g = Touch(x, y, atMillis)
        touch = g
        val below =
            if (stage.wide) x > stage.paperWidth && y > stage.sky else y > stage.height - stage.bar
        if (!below) begin(g, x, y, stage)
        changed()
    }

    private fun begin(g: Touch, x: Float, y: Float, stage: SunPrintStage) {
        when {
            laying.x < .02f && laying.to == 0f -> {
                g.kind = TouchKind.Chat
                if (y > stage.head) {
                    g.item = hit(x, y)
                    if (g.item != null && phase == SunPrintPhase.Chat) g.holdAt = clock + Hold
                }
                g.base = scroll
                scrollSpeed = 0f
            }
            rinse.x == 1f -> {
                if (y > headHeight() && pulled.x < .75f) {
                    g.kind = if (pulled.x > 0f) TouchKind.Pull else TouchKind.MaybePull
                    g.base = pulled.x
                    g.to = pulled.x
                    if (pulled.x > 0f) pulled.to = 0f
                }
            }
            rinse.x > 0f -> {
                if (y > headHeight()) {
                    g.kind = TouchKind.Rinse
                    g.base = rinse.x
                    g.to = rinse.x
                    leaving = false
                }
            }
            laying.x < .25f -> Unit
            y < headHeight() + 4f -> {
                g.kind = TouchKind.Sun
                g.base = sun.x
                leaving = false
                laying.to = 1f
                if (abs(x - stage.sunAt(sun.x).x) < SunGrab) {
                    sun.to = sun.x
                    sun.v = 0f
                }
            }
            !leaving -> {
                g.kind = TouchKind.Maybe
                g.item = hit(x, y)
            }
        }
    }

    fun move(x: Float, y: Float, atMillis: Long) {
        val g = touch ?: return
        val stage = stage ?: return
        val dt = maxOf(6L, atMillis - g.time) / 1000f
        val k = min(1f, dt / .05f)
        g.vx = lerp(g.vx, (x - g.lx) / dt, k)
        g.vy = lerp(g.vy, (y - g.ly) / dt, k)
        g.lx = x
        g.ly = y
        g.time = atMillis
        val dx = x - g.x0
        val dy = y - g.y0
        val far = hypot(dx, dy) > Slop
        if (g.kind == TouchKind.Chat && far) {
            g.holdAt = 0f
            g.kind = TouchKind.Scroll
        }
        if (g.kind == TouchKind.Scroll) {
            val t = g.base + dy
            val c = t.coerceIn(0f, overflow)
            scroll = c + (t - c) * .32f
        }
        if (g.kind == TouchKind.MaybePull && far) {
            g.kind = if (dy > abs(dx) * .6f) TouchKind.Pull else TouchKind.None
            g.y0 = y - Slop * sign(dy)
        }
        if (g.kind == TouchKind.Pull) {
            g.to = (g.base + (y - g.y0) / (stage.height - stage.printHead + 10f)).coerceIn(0f, 1f)
        }
        if (g.kind == TouchKind.Sun && (g.moved || abs(dx) > 5f)) {
            g.moved = true
            chase = true
            sun.to = (g.base + dx / (stage.trackRight - stage.trackLeft)).coerceIn(0f, 1f)
            if (sun.to >= SunReady && !g.told) {
                g.told = true
                said = SunPrintSaid.ReadyToRinse
            }
        }
        if (g.kind == TouchKind.Maybe && far) {
            val item = g.item
            if (dy > abs(dx) * .9f) {
                if (sun.x >= SunReady && chosen.isNotEmpty()) {
                    g.kind = TouchKind.Rinse
                    g.base = rinse.x
                    g.to = rinse.x
                    g.y0 = y - Slop
                } else {
                    g.kind = TouchKind.None
                    startRinse()
                }
            } else if (item != null) {
                g.kind = TouchKind.Lift
                onEvent(SunPrintEvent.Pick)
            } else {
                g.kind = TouchKind.None
            }
        }
        if (g.kind == TouchKind.Rinse) {
            g.to = (g.base + (y - g.y0) * 1.5f / (stage.paperHeight + 262f)).coerceIn(0f, 1f)
            if (reducedMotion) rinse.snap(g.to)
        }
        if (g.kind == TouchKind.Lift) {
            g.item?.let {
                it.dx = dx
                it.dy = dy
            }
        }
        changed()
    }

    fun up(x: Float, y: Float, atMillis: Long, lost: Boolean = false) {
        val g = touch ?: return
        val stage = stage ?: return
        touch = null
        val fresh = !lost && atMillis - g.time < 90L
        val vx = if (fresh) g.vx else 0f
        val vy = if (fresh) g.vy else 0f
        val item = g.item
        when (g.kind) {
            TouchKind.Chat ->
                if (item != null && !lost && phase == SunPrintPhase.Select) toggle(item)
            TouchKind.Scroll -> scrollSpeed = vy.coerceIn(-1800f, 1800f) * .5f
            TouchKind.Sun ->
                if (!g.moved && !lost && abs(x - stage.sunAt(sun.x).x) > 30f) {
                    chase = false
                    sun.to =
                        ((x - stage.trackLeft) / (stage.trackRight - stage.trackLeft)).coerceIn(
                            0f,
                            1f,
                        )
                }
            TouchKind.Rinse -> {
                val on = !lost && vy >= -300f && (rinse.x > .24f || g.to > .24f || vy > 420f)
                rinse.to = if (on) 1f else 0f
                rinse.v = (vy * 1.5f / (stage.paperHeight + 262f)).coerceIn(-1.4f, 1.4f)
                if (on) said = SunPrintSaid.Rinsing
            }
            TouchKind.Pull -> {
                val on = !lost && vy >= -300f && (g.to > .17f || vy > 450f)
                pulled.to = if (on) 1f else 0f
                pulled.v = (vy / stage.height).coerceIn(-1.4f, 1.4f)
                if (on) {
                    onEvent(SunPrintEvent.Lift)
                    said = SunPrintSaid.Back
                }
            }
            TouchKind.Lift ->
                if (item != null) {
                    val d = abs(item.dx)
                    if (!lost && (d > 70f || (d > 24f && abs(vx) > 450f) || item.dy < -110f)) {
                        val way =
                            if (item.dx != 0f) sign(item.dx).toInt()
                            else if (item.side != 0) item.side else if (item.mine) 1 else -1
                        leaveOut(item, way)
                    }
                }
            else -> Unit
        }
        changed()
    }

    fun hit(x: Float, y: Float): SunPrintItem? {
        val story = story()
        return items.lastOrNull { m ->
            if (m.out || (laying.x > .5f && !m.selected)) return@lastOrNull false
            val q = pose(m, story)
            val reach = if (m.fern && laying.x > .5f) -8f else 4f
            abs(x - q.x) < m.size.width * q.scale / 2f + reach &&
                abs(y - q.y) < m.size.height * q.scale / 2f + reach
        }
    }

    fun scrollBy(dy: Float) {
        scrollSpeed = 0f
        scroll = (scroll - dy).coerceIn(0f, overflow)
        changed()
    }

    fun reveal(m: SunPrintItem) {
        val stage = stage ?: return
        if (phase != SunPrintPhase.Chat && phase != SunPrintPhase.Select) return
        val top = m.row + scroll - m.size.height / 2f
        val above = top - stage.head - 8f
        val below = top + m.size.height - (stage.height - stage.bar - 8f)
        if (above < 0f) scrollBy(above) else if (below > 0f) scrollBy(below)
    }

    fun openPicker() {
        if (phase != SunPrintPhase.Chat) return
        picking.to = 1f
        said = SunPrintSaid.SelectMessages
        changed()
    }

    fun toggle(m: SunPrintItem) {
        if (phase != SunPrintPhase.Chat && phase != SunPrintPhase.Select) return
        val stage = stage ?: return
        if (
            !m.selected && !fits(stage, items.filter { it.selected || it === m }.map { it.block() })
        ) {
            showNotice(SunPrintNotice.SheetFull)
            said = SunPrintSaid.SheetFull
            onEvent(SunPrintEvent.SheetFull)
            changed()
            return
        }
        m.selected = !m.selected
        picking.to = 1f
        onEvent(if (m.selected) SunPrintEvent.Pick else SunPrintEvent.Drop)
        val n = items.count { it.selected }
        if (n == 0) picking.to = 0f
        said = if (n == 0) SunPrintSaid.Cleared else SunPrintSaid.Selected(n)
        revision++
        changed()
    }

    fun toPaper() {
        if (items.none { it.selected }) return
        for (m in items) {
            m.out = false
            m.outBy.reset()
            m.cover = if (m.selected) 1f else 0f
            m.side = 0
        }
        compose()
        picking.to = 0f
        laying.to = 1f
        sun.reset()
        leaving = false
        chase = false
        outs.clear()
        lit = 0f
        mapsReady = false
        revision++
        onEvent(SunPrintEvent.Brush)
        said = SunPrintSaid.Laid
        changed()
    }

    fun startRinse() {
        // The last message is on its way off, and the sheet goes with it.
        if (chosen.isEmpty()) return
        if (sun.x < SunReady) {
            if (!reducedMotion) nudge = 1f
            said = SunPrintSaid.SunFirst
        } else {
            leaving = false
            rinse.to = 1f
            said = SunPrintSaid.Rinsing
        }
        changed()
    }

    fun goBack() {
        when (phase) {
            SunPrintPhase.Select -> {
                items.forEach { it.selected = false }
                picking.to = 0f
                said = SunPrintSaid.Cleared
                revision++
            }
            SunPrintPhase.Print -> {
                pulled.to = 1f
                onEvent(SunPrintEvent.Lift)
                said = SunPrintSaid.Back
            }
            SunPrintPhase.Paper,
            SunPrintPhase.Rinse -> {
                leaving = true
                rinse.to = 0f
                said = SunPrintSaid.Back
            }
            else -> Unit
        }
        changed()
    }

    fun leaveOut(m: SunPrintItem, way: Int) {
        if (rinse.x > 0f || m.out || !m.selected) return
        m.out = true
        m.side = way
        m.outBy.to = 1f
        outs += m
        onEvent(SunPrintEvent.Drop)
        said = SunPrintSaid.LeftOut(m.index)
        revision++
        changed()
    }

    fun putBack() {
        val m = outs.removeLastOrNull() ?: return
        m.out = false
        m.outBy.to = 0f
        onEvent(SunPrintEvent.Pick)
        said = SunPrintSaid.PutBack(m.index)
        revision++
        changed()
    }

    // The bottom button, but for sharing the finished print.
    fun main() {
        when (phase) {
            SunPrintPhase.Select -> toPaper()
            SunPrintPhase.Paper ->
                if (sun.x >= SunReady) {
                    startRinse()
                } else {
                    leaving = false
                    chase = false
                    sun.to = 1f
                    said = SunPrintSaid.SunMoving
                    changed()
                }
            else -> Unit
        }
    }

    // The bottom-left button.
    fun left() {
        when (phase) {
            SunPrintPhase.Select -> goBack()
            SunPrintPhase.Paper -> putBack()
            else -> Unit
        }
    }

    fun setSun(value: Float) {
        chase = false
        sun.to = value.coerceIn(0f, 1f)
        if (rinse.x == 0f) leaving = false
        changed()
    }

    fun shareFailed() {
        showNotice(SunPrintNotice.ShareFailed)
        said = SunPrintSaid.ShareFailed
        changed()
    }

    private fun showNotice(what: SunPrintNotice) {
        notice = what
        noticeFor = 2.4f
    }

    fun mapsBaked() {
        mapsReady = true
        if (reducedMotion) lit = 1f
        changed()
    }

    fun backProgress(progress: Float) {
        if (phase == SunPrintPhase.Paper) {
            if (!backHoldsLaying) backFrom = laying.x
            backHoldsLaying = true
            laying.snap(backFrom * (1f - progress * BackReach))
        } else if (phase == SunPrintPhase.Print) {
            if (!backHoldsPull) backFrom = pulled.x
            backHoldsPull = true
            pulled.snap(backFrom + (1f - backFrom) * progress * BackReach)
        }
        changed()
    }

    fun backCancelled() {
        backHoldsLaying = false
        backHoldsPull = false
        changed()
    }

    fun backCompleted() {
        backHoldsLaying = false
        backHoldsPull = false
        goBack()
    }

    fun step(dt: Float) {
        if (stage == null) return
        var left = dt
        do {
            val h = min(left, Step)
            if (h > 0f) advance(h)
            left -= h
        } while (left > 1e-6f)
        changed()
    }

    private fun go(g: Glide, h: Float) {
        if (reducedMotion && g.x != g.to) g.snap(g.to) else g.run(h)
    }

    private fun near(v: Float, to: Float, k: Float, h: Float, close: Float = .001f): Float {
        if (reducedMotion) return to
        val n = v + (to - v) * (1f - exp(-h * k))
        return if (abs(n - to) < close) to else n
    }

    private fun advance(h: Float) {
        val stage = stage ?: return
        val g = touch
        clock += h
        if (rinse.x > 0f && drying.x < 1f) time += h
        if (noticeFor > 0f) {
            noticeFor = maxOf(0f, noticeFor - h)
            if (noticeFor == 0f) notice = null
        }
        nudge = maxOf(0f, nudge - h / .9f)
        if (g != null && g.holdAt != 0f && clock >= g.holdAt) {
            g.holdAt = 0f
            g.kind = TouchKind.Held
            g.item?.let { toggle(it) }
        }
        if (leaving && rinse.x == 0f) {
            laying.to = 0f
            if (laying.x == 0f) home()
        }
        val s = sun.x
        val before = rinse.x * (stage.paperHeight + 262f)
        go(picking, h)
        if (!backHoldsLaying) go(laying, h)
        if (chase) {
            sun.x = near(sun.x, sun.to, 26f, h, .0004f)
            sun.v = 0f
            if (sun.x == sun.to) chase = false
        } else {
            go(sun, h)
        }
        if (g != null && g.kind == TouchKind.Rinse) {
            rinse.x = near(rinse.x, g.to, 30f, h)
            rinse.v = 0f
            if (g.to >= 1f && rinse.x > .985f) {
                rinse.x = 1f
                rinse.to = 1f
                g.kind = TouchKind.None
            }
        } else {
            go(rinse, h)
        }
        if (g != null && g.kind == TouchKind.Pull) {
            pulled.x = near(pulled.x, g.to, 34f, h)
            pulled.v = 0f
        } else if (!backHoldsPull) {
            go(pulled, h)
        }
        if (rinse.x == 1f) {
            if (drying.to == 0f) {
                drying.to = 1f
                said = SunPrintSaid.Printed
                onEvent(SunPrintEvent.Printed)
            }
            if (drying.x > .22f) card.to = 1f
            go(drying, h)
            go(card, h)
        }
        // Taken before the sheet can be put away, whose reset would sound as water and hum.
        flow = lerp(flow, abs(rinse.x * (stage.paperHeight + 262f) - before) / h, .06f)
        if (flow < 1f) flow = 0f
        sweep = lerp(sweep, abs(sun.x - s) / h, .06f)
        if (sweep < .005f) sweep = 0f
        if (pulled.x == 1f && pulled.to == 1f) {
            home()
            said = SunPrintSaid.InChat
        }
        for (m in items) advance(m, h)
        if (
            laying.to == 1f &&
                laying.x == 1f &&
                !leaving &&
                items.any { it.selected } &&
                items.all { !it.selected || (it.out && it.outBy.x == 1f) }
        ) {
            leaving = true
            said = SunPrintSaid.NothingLeft
        }
        if (touch?.kind != TouchKind.Scroll && (scroll != 0f || scrollSpeed != 0f)) {
            val c = scroll.coerceIn(0f, overflow)
            scroll += scrollSpeed * h
            scrollSpeed *= exp(-h * 4f)
            if (abs(scrollSpeed) < 4f) scrollSpeed = 0f
            scroll += (c - scroll) * (1f - exp(-h * 12f))
            if (abs(scroll - c) < .05f && scrollSpeed == 0f) scroll = c
        }
        if (laying.x > .5f && scroll != 0f) {
            scroll *= exp(-h * 6f)
            if (scroll < .05f) scroll = 0f
        }
        if (mapsReady && lit < 1f) lit = near(lit, 1f, 5f, h, .004f)
    }

    private fun advance(m: SunPrintItem, h: Float) {
        val g = touch
        m.check = near(m.check, checkTarget(m), 13f, h)
        m.press = near(m.press, if (g != null && g.item === m && g.holdAt != 0f) 1f else 0f, 10f, h)
        go(m.outBy, h)
        if (held !== m) {
            if (m.out) {
                if (m.outBy.x == 1f) {
                    m.dx = 0f
                    m.dy = 0f
                }
            } else {
                m.dx = near(m.dx, 0f, 11f, h, .05f)
                m.dy = near(m.dy, 0f, 11f, h, .05f)
            }
        }
        // Lifted off, its place catches up with the light around it.
        val most = if (m.selected) 1f else 0f
        m.cover =
            if (reducedMotion) {
                if (covers(m)) 1f else 0f
            } else {
                (m.cover + if (covers(m)) h / .5f else -h / 1.5f).coerceIn(0f, most)
            }
    }

    private fun home() {
        clearStory()
        said = SunPrintSaid.InChat
        onEvent(SunPrintEvent.Home)
        revision++
    }

    private fun clearStory() {
        listOf(picking, laying, sun, rinse, drying, card, pulled).forEach { it.reset() }
        items.forEach { it.clear() }
        leaving = false
        chase = false
        backHoldsLaying = false
        backHoldsPull = false
        outs.clear()
        lit = 0f
        mapsReady = false
        flow = 0f
        sweep = 0f
    }

    // Silent: no event and nothing said.
    fun reset() {
        clearStory()
        touch = null
        scroll = 0f
        scrollSpeed = 0f
        nudge = 0f
        time = 0f
        noticeFor = 0f
        notice = null
        said = null
        revision++
        changed()
    }

    private fun changed() {
        phase =
            if (laying.to == 0f || pulled.to == 1f) {
                if (laying.x == 0f) {
                    if (picking.to != 0f) SunPrintPhase.Select else SunPrintPhase.Chat
                } else {
                    SunPrintPhase.Leave
                }
            } else if (rinse.x == 1f) {
                SunPrintPhase.Print
            } else if (rinse.to == 1f || rinse.x > 0f) {
                SunPrintPhase.Rinse
            } else {
                SunPrintPhase.Paper
            }
        ready = sun.x >= SunReady
        frame++
    }
}
