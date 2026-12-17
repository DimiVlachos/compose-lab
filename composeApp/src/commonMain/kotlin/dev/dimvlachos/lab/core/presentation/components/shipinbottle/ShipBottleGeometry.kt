package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.RAISE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TW
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.ease
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class Mast(val x: Float, val length: Float, val width: Float)

// Ship units: bow to the left, deck at v = 0, keel down.
internal data class ShipModel(val masts: List<Mast>) {
    internal companion object {
        val Default =
            ShipModel(listOf(Mast(-13f, 28f, 14f), Mast(0f, 36f, 18f), Mast(13f, 26f, 13f)))
        val pageToMast = intArrayOf(1, 0, 2)
        const val FOLD_RAD = 1.5f
    }
}

internal class BottleDims(k: Float) {
    val neckR = 9f * k
    val body = 26f * k
    val lip = 3f * k
    val neck = 18f * k
    val shoulder = 14f * k
    val bodyL = 70f * k
    val cap = 26f * k * .4f
    val glass = 1.3f * k
    val len = (3f + 18f + 14f + 70f + 10.4f) * k
}

internal class ShipPose(val x: Float, val y: Float, val s: Float, val fold: Float)

internal class ShipBottleGeometry(val model: ShipModel = ShipModel.Default) {
    var width = 0f
        private set

    var height = 0f
        private set

    var readerTop = 0f
        private set

    var readerH = 0f
        private set

    var readerW = 0f
        private set

    var wide = false
        private set

    var shelfLeft = 0f
        private set

    var shelfWidth = 0f
        private set

    var plankTop = 0f
        private set

    var plank1 = 0f
        private set

    var k = 1f
        private set

    var dims = BottleDims(1f)
        private set

    var ay = 0f
        private set

    var ay1 = 0f
        private set

    var b1 = 0f
        private set

    var b2 = 0f
        private set

    var smallScale = .6f
        private set

    var bigScale = 4f
        private set

    var stage = Offset.Zero
        private set

    var entry = Offset.Zero
        private set

    var inside = Offset.Zero
        private set

    var tag = Offset.Zero
        private set

    private var c1 = Offset.Zero
    private var c2 = Offset.Zero

    val sailH = FloatArray(model.masts.size)

    private var key = ""

    var stamp = 0
        private set

    fun layout(w: Float, h: Float, readerTop: Float, readerH: Float, plankTop: Float): Boolean {
        if (w <= 0f || h <= 0f || readerH <= 0f) return false
        if (!rekey("$w,$h,$readerTop,$readerH,$plankTop")) return false
        width = w
        height = h
        wide = false
        this.readerTop = readerTop
        this.readerH = readerH
        readerW = w
        shelfLeft = 0f
        shelfWidth = w
        k = ((w - 28f - 96f) / (BottleDims(1f).len * 2f)).coerceIn(.7f, 1.1f)
        dims = BottleDims(k)
        this.plankTop = plankTop
        plank1 = plankTop
        ay = plankTop - 6f * k - dims.body
        ay1 = ay
        b1 = 14f
        b2 = w - 14f - dims.len
        place()
        return true
    }

    // A wide stage: the reader fills the left under the bar, and the shelf is a column on the
    // right with one bottle above the other, each on its own plank with its caption under it.
    fun layoutWide(w: Float, h: Float, readerTop: Float): Boolean {
        val readerH = h - readerTop
        if (w <= 0f || h <= 0f || readerH <= 0f) return false
        if (!rekey("wide,$w,$h,$readerTop")) return false
        width = w
        height = h
        wide = true
        this.readerTop = readerTop
        this.readerH = readerH
        val len = BottleDims(1f).len
        val room = readerH - COLUMN_HEADER - COLUMN_FOOT
        val byHeight = (room / 2f - CAPTION_DEPTH) / BOTTLE_RISE
        val byWidth = (w * COLUMN_SHARE - 2f * COLUMN_PAD) / len
        k = min(byHeight, byWidth).coerceIn(.7f, 1.1f)
        dims = BottleDims(k)
        shelfWidth = max(dims.len + 2f * COLUMN_PAD, COLUMN_MIN)
        shelfLeft = w - shelfWidth
        readerW = shelfLeft
        val slot = BOTTLE_RISE * k + CAPTION_DEPTH
        val gap = max(0f, (room - 2f * slot) / 3f)
        plank1 = readerTop + COLUMN_HEADER + gap + BOTTLE_RISE * k
        plankTop = plank1 + CAPTION_DEPTH + gap + BOTTLE_RISE * k
        ay1 = plank1 - 6f * k - dims.body
        ay = plankTop - 6f * k - dims.body
        b1 = shelfLeft + (shelfWidth - dims.len) / 2f
        b2 = b1
        place()
        return true
    }

    private fun rekey(next: String): Boolean {
        if (next == key) return false
        key = next
        stamp++
        return true
    }

    private fun place() {
        val aspect = readerW / readerH
        model.masts.forEachIndexed { i, m -> sailH[i] = min(m.width / aspect, m.length - 6f) }
        smallScale = .6f * k
        bigScale = min(4.4f, min(readerW * .86f / 71f, readerH * .62f / 46f))
        stage = Offset(readerW / 2f + 18f, readerTop + readerH * .64f)
        val last = model.masts.last()
        val lead = (last.x + last.length) * smallScale
        entry = Offset(b2 - lead - 4f * k, ay + .5f * k)
        inside = Offset(b2 + 75f * k, ay + .5f * k)
        val a = FLIGHT_SPLIT
        val d = (inside.x - entry.x) * a / (3f * (1f - a))
        c1 = Offset(stage.x - 10f, stage.y + 90f)
        c2 = Offset(entry.x - d, entry.y)
        tag = Offset(b2 - 24f * k, ay + 22f * k)
    }

    // One Bézier from the stage to the neck whose end tangent matches the straight slide inside.
    fun pathAt(u: Float): Offset {
        val a = FLIGHT_SPLIT
        if (u < a) return bez(stage, c1, c2, entry, u / a)
        val t = (u - a) / (1f - a)
        return Offset(lerp(entry.x, inside.x, t), lerp(entry.y, inside.y, t))
    }

    fun pose(t: Float): ShipPose {
        var x = stage.x
        var y = stage.y
        var s = bigScale
        var fold = 0f
        if (t > SHRINK_START) {
            s = lerp(bigScale, smallScale, ease(smooth(SHRINK_START, SHRINK_END, t)))
            fold = ease(smooth(FOLD_START, FOLD_END, t))
        }
        if (t > TRAVEL_START) {
            val p = pathAt(ease(smooth(TRAVEL_START, TRAVEL_END, t)))
            x = p.x
            y = p.y
        }
        if (t >= TW) {
            x = inside.x
            y = inside.y
            s = smallScale
            fold = 1f - ease(smooth(TW, TW + RAISE, t))
        }
        return ShipPose(x, y, s, fold)
    }

    fun foldAngle(t: Float) = pose(t).fold * ShipModel.FOLD_RAD

    fun readerScale(t: Float): Float =
        if (t < TW) lerp(1f, .7f, ease(smooth(CARD_START, CARD_END, t)))
        else lerp(.97f, 1f, ease(readerAlpha(t)))

    fun readerCorner(t: Float): Float = if (t < TW) smooth(0f, .4f, t) else 0f

    fun readerAlpha(t: Float): Float =
        if (t < TW) (if (t < XFADE_END) 1f else 0f) else smooth(BACK_START, BACK_END, t)

    fun cardShadow(t: Float): Float =
        readerCorner(t) * (if (t < TW) 1f - smooth(XFADE_START, XFADE_END, t) else 1f)

    fun chipAlpha(t: Float): Float = if (t >= TW) smooth(BACK_START + .3f, BACK_END, t) else 0f

    fun pageProgress(page: Int, t: Float): Float {
        val from = M0 + MSTEP * page
        return ease(smooth(from, from + MDUR, t))
    }

    fun pageAlpha(page: Int, t: Float): Float =
        if (page == 0) smooth(XFADE_START, XFADE_END, t)
        else if (pageProgress(page, t) > 0f) 1f else 0f

    fun pageShadow(page: Int, t: Float): Float =
        (1f - smooth(1.7f, FREE, t)) *
            (if (page == 0) 1f else smooth(0f, .25f, pageProgress(page, t)))

    fun cardRect(scale: Float): Rect {
        val cx = readerW / 2f
        val cy = readerTop + readerH / 2f
        return Rect(
            cx - readerW * scale / 2f,
            cy - readerH * scale / 2f,
            cx + readerW * scale / 2f,
            cy + readerH * scale / 2f,
        )
    }

    fun sailRect(p: ShipPose, mast: Int): Rect {
        val m = model.masts[mast]
        val h = sailH[mast]
        val left = p.x + (m.x - m.width / 2f) * p.s
        val top = p.y + (-5f - h) * p.s
        return Rect(left, top, left + m.width * p.s, top + h * p.s)
    }

    fun pageRect(page: Int, t: Float): Rect {
        val card = cardRect(readerScale(t))
        val sail = sailRect(pose(t), ShipModel.pageToMast[page])
        val m = pageProgress(page, t)
        return Rect(
            lerp(card.left, sail.left, m),
            lerp(card.top, sail.top, m),
            lerp(card.right, sail.right, m),
            lerp(card.bottom, sail.bottom, m),
        )
    }

    // The card's 16 dp corners, scaled with the page, and gone by the time it is a sail.
    fun pageRadius(page: Int, t: Float): Float =
        16f * pageRect(page, t).width / readerW * (1f - pageProgress(page, t))

    fun mastPoint(p: ShipPose, mast: Int, d: Float): Offset {
        val a = p.fold * ShipModel.FOLD_RAD
        val m = model.masts[mast]
        return Offset(p.x + (m.x + d * sin(a)) * p.s, p.y - d * cos(a) * p.s)
    }

    fun shipPoint(p: ShipPose, u: Float, v: Float) = Offset(p.x + u * p.s, p.y + v * p.s)

    fun shipPoints(p: ShipPose): List<Offset> = buildList {
        add(shipPoint(p, 0f, 9.5f))
        add(shipPoint(p, -30f, 0f))
        add(shipPoint(p, 30f, -3f))
        add(shipPoint(p, 29f, 4f))
        add(shipPoint(p, -41f, -4f))
        val a = p.fold * ShipModel.FOLD_RAD
        val ca = cos(a)
        val sa = sin(a)
        model.masts.forEachIndexed { i, m ->
            add(mastPoint(p, i, m.length))
            val sw = m.width * (1f - .82f * p.fold) / 2f
            val h = sailH[i]
            for ((lx, ly) in listOf(-sw to -5f, sw to -5f, -sw to -5f - h, sw to -5f - h)) {
                add(Offset(p.x + (m.x + lx * ca - ly * sa) * p.s, p.y + (lx * sa + ly * ca) * p.s))
            }
        }
    }

    fun bowsprit(p: ShipPose) = shipPoint(p, -41f, -4f)

    fun tagAt(t: Float, p: ShipPose, now: Float): Offset {
        val pull = if (t > TW) smooth(TW, TW + RAISE, t) else 0f
        val rest = Offset(tag.x - 28f * k * pull, tag.y - 6f * k * pull)
        if (t >= TW) return rest
        val bt = bowsprit(p)
        val free = Offset(bt.x - 16f * k, bt.y + 14f * k + sin(now * 1000f / 400f) * 1.5f)
        if (t <= TRAVEL_START) return free
        val u = smooth(TRAVEL_START, TRAVEL_END, t)
        val w = smooth(.75f, 1f, u)
        return Offset(lerp(free.x, rest.x, w), lerp(free.y, rest.y, w))
    }

    fun threadBend(t: Float): Float =
        when {
            t >= TW -> 1f
            t > TRAVEL_START -> smooth(.7f, 1f, smooth(TRAVEL_START, TRAVEL_END, t))
            else -> 0f
        }

    fun threadAlpha(t: Float): Float =
        if (t < TW + 1.1f) smooth(FOLD_START, 2.5f, t) else 1f - smooth(TW + 1.1f, TW + 1.3f, t)

    fun threadControl(t: Float, p: ShipPose, tagAt: Offset): Offset {
        val bt = bowsprit(p)
        val neck = Offset(b2 - 1f, ay + 1.5f * k)
        val slack = if (t >= TW) 1f - smooth(TW, TW + RAISE, t) else 1f
        val bend = threadBend(t)
        return Offset(
            lerp((bt.x + tagAt.x) / 2f, neck.x, bend),
            lerp((bt.y + tagAt.y) / 2f + 8f * k, neck.y + 4f * k * slack, bend),
        )
    }

    fun corkAt(t: Float): Offset {
        val c = ease(smooth(ShipBottleState.CORK_START, ShipBottleState.CORK_END, t))
        return Offset(
            lerp(b2 - 7f * k, b2 + 3f * k, c),
            lerp(plankTop - 8f * k, ay, c) - sin(PI.toFloat() * c) * 16f * k,
        )
    }

    fun labelAlpha(t: Float) = smooth(TW + 1.2f, TW + 1.8f, t)

    fun glint(t: Float) = (t - (TW + 1.5f)) / .9f

    fun paperMix(t: Float) = if (t >= TW) 1f else smooth(FOLD_START, 2.8f, t)

    fun rigAlpha(t: Float) = if (t >= TW) 1f else smooth(FREE, FREE + .35f, t)

    fun hullAlpha(t: Float) = smooth(HULL_START, HULL_END, t)

    internal companion object {
        const val CARD_START = 0f
        const val CARD_END = .9f
        const val XFADE_START = .7f
        const val XFADE_END = 1f
        const val M0 = 1f
        const val MDUR = .85f
        const val MSTEP = .05f
        const val HULL_START = 1.35f
        const val HULL_END = 2f
        const val FREE = 2.1f
        const val FOLD_START = 2.15f
        const val FOLD_END = 2.95f
        const val SHRINK_START = 2.1f
        const val SHRINK_END = 3.5f
        const val TRAVEL_START = 2.95f
        const val TRAVEL_END = 4.3f
        const val BACK_START = TW + 1.3f
        const val BACK_END = TW + 2.3f
        const val FLIGHT_SPLIT = .55f
        const val BOTTLE_RISE = 58f
        const val CAPTION_DEPTH = 45f
        const val COLUMN_HEADER = 44f
        const val COLUMN_FOOT = 8f
        const val COLUMN_PAD = 14f
        const val COLUMN_MIN = 136f
        const val COLUMN_SHARE = .4f

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        private fun bez(p0: Offset, p1: Offset, p2: Offset, p3: Offset, u: Float): Offset {
            val v = 1f - u
            return Offset(
                v * v * v * p0.x + 3 * v * v * u * p1.x + 3 * v * u * u * p2.x + u * u * u * p3.x,
                v * v * v * p0.y + 3 * v * v * u * p1.y + 3 * v * u * u * p2.y + u * u * u * p3.y,
            )
        }
    }
}
