package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal class LeafStage(
    val width: Float,
    val height: Float,
    val inset: Float = 0f,
    val wide: Boolean = false,
)

// A side vein: it leaves the midrib [t] below the tip, towards [side] (-1 left, 1 right).
internal class LeafVein(
    val t: Float,
    val side: Int,
    val labelWidth: Float,
    val mid: Float,
    val end: Float,
    val stop: Float,
)

// Where a point is on the blade: [t] its row, [d] from the midrib, [u] how far down its section.
internal class LeafSpot(val section: Int, val t: Float, val d: Float, val side: Int, val u: Float)

internal class LeafLook(
    val z: Float,
    val wash: Float,
    val green: Float,
    val lace: Float,
    val dim: Float,
)

// A corner of a strip: its place on the page (x, y) and on the leaf (x, y), its height in the
// one-column sheet, and how far the sheet moves it sideways.
internal const val LeafCorner = 6
internal const val LeafStripPad = 4f

internal fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun zOf(p: Float): Float {
    val q = (p / .62f).coerceIn(0f, 1f)
    val e = lerp(q, q * q * (3f - 2f * q), .65f)
    return (.2f.pow(e) - .2f) / .8f
}

internal fun washOf(p: Float): Float =
    smooth(0f, 1f, (p - .53f) / .47f) * .5f + ((p - .53f) / .47f).coerceIn(0f, 1f) * .5f

internal fun zxOf(z: Float): Float = ((z - .36f) / .64f).coerceIn(0f, 1f).pow(1.25f)

internal fun seqOf(z: Float): Float = smooth(0f, .4f, z)

internal fun leafLook(p: Float, sap: FloatArray, chosen: Int): LeafLook {
    val z = zOf(p)
    val held = chosen >= 0
    var dim = 0f
    for (i in sap.indices) if (i != chosen) dim = max(dim, (sap[i] * 2.8f).coerceIn(0f, 1f))
    return LeafLook(
        z = z,
        wash = if (held) 1f else washOf(p),
        green = smooth(0f, 1f, (1f - z) / .86f),
        lace = smooth(.42f, .06f, z),
        dim = if (held) 0f else dim,
    )
}

// The leaf hangs from its stem, so it reads from top to bottom. A row leaves the midrib at `t` and
// sweeps out and down by `sweep(d)`: text rows, side veins and the sheet all use the same rows.
internal class LeafVeinsShape(
    val stage: LeafStage,
    val page: LeafPageText,
    fontScale: Float,
) : LeafHits {
    val cx = stage.width / 2f
    val top = if (stage.wide) 24f else 100f
    val bottom = stage.height - stage.inset - if (stage.wide) 10f else 104f
    val length = bottom - top
    val half = min(stage.width / 2f - 15f, max(length * .37f, 152f))
    private val plainSize =
        when {
            stage.wide -> 15f
            stage.width >= 410f -> 17f
            length < 400f -> 15f
            else -> 16f
        }

    // Headings grow with the font scale, up to where they still fit the leaf.
    private var grown = min(fontScale, 1.15f)
    var headingSize = plainSize * grown
        private set

    val band: Float
        get() = grown * if (stage.wide) 21f else 25f

    private val extents =
        FloatArray(ceil(length).toInt() + 2) { extentAt(min(it.toFloat(), length)) }
    private val arcs =
        FloatArray(floor(half * 1.15f).toInt() + 1).also {
            for (d in 1 until it.size) {
                val slope = slope(d - .5f)
                it[d] = it[d - 1] + sqrt(1f + slope * slope)
            }
        }

    private val rowT = FloatArray(page.lines.size)
    private val rowScale = FloatArray(page.lines.size)
    private val rowAcross = FloatArray(page.lines.size)
    private val rowSide = IntArray(page.lines.size)
    private val partStart = FloatArray(page.lines.size)

    private val headings =
        Array(LeafSections) { section ->
            page.lines.indices.filter {
                page.lines[it].kind == LeafKind.Heading && page.lines[it].section == section
            }
        }
    private val labels = FloatArray(LeafSections)

    val veins: List<LeafVein>

    init {
        val space = page.headingSize * .25f
        val widths = FloatArray(LeafSections)
        for (section in 0 until LeafSections) {
            var along = 0f
            for (index in headings[section]) {
                partStart[index] = along
                along += page.lines[index].width + space
            }
            widths[section] = along - space
        }
        fun lay(): List<LeafVein> {
            for (i in labels.indices) labels[i] = widths[i] * headingSize / page.headingSize
            return layRows()
        }
        var laid = lay()
        while (
            grown > 1f && laid.any { overhangs(it.side, it.t, arc(it.mid) + it.labelWidth / 2f) }
        ) {
            grown = max(1f, grown - .05f)
            headingSize = plainSize * grown
            laid = lay()
        }
        veins = laid
    }

    fun mx(y: Float): Float =
        cx + half * .055f * sin(y / length * 4.2f - .5f) * smooth(-.05f, .3f, y / length)

    fun hw(y: Float): Float {
        val u = (y / length).coerceIn(0f, 1f)
        return half *
            max(0f, sin(PI.toFloat() * u.pow(.98f))).pow(.58f) *
            (1f - .46f * smooth(.85f, 1f, u)) *
            (1f - .12f * smooth(.2f, 0f, u)) +
            .9f * sin(y * .21f) * smooth(.02f, .1f, u) * smooth(1f, .9f, u)
    }

    fun sweep(d: Float): Float = .28f * d + .24f * d * d / half

    private fun slope(d: Float): Float = .28f + .48f * d / half

    private fun extentAt(t: Float): Float {
        var low = 0f
        var high = half * 1.1f
        repeat(24) {
            val mid = (low + high) / 2f
            if (hw(t + sweep(mid)) > mid) low = mid else high = mid
        }
        return low
    }

    fun extent(t: Float): Float {
        val at = t.coerceIn(0f, length)
        val i = floor(at).toInt()
        return lerp(extents[i], extents[min(extents.size - 1, i + 1)], at - i)
    }

    fun arc(d: Float): Float {
        val i = min(arcs.size - 2, floor(d).toInt())
        return lerp(arcs[i], arcs[i + 1], d - i)
    }

    fun dAt(arcLength: Float): Float {
        if (arcLength <= 0f) return arcLength
        var low = 0
        var high = arcs.size - 1
        while (high - low > 1) {
            val mid = (low + high) / 2
            if (arcs[mid] <= arcLength) low = mid else high = mid
        }
        return low + (arcLength - arcs[low]) / (arcs[high] - arcs[low])
    }

    fun pt(side: Int, t: Float, d: Float): Offset {
        val y = t + sweep(abs(d))
        return Offset(mx(y) + side * d, top + y)
    }

    private fun seqY(pageY: Float): Float = top + (pageY + 60f) / (page.length + 300f) * length

    private fun layRows(): List<LeafVein> {
        val lines = page.lines
        val dek = lines.indices.filter { lines[it].kind == LeafKind.Body && lines[it].section < 0 }
        val sides =
            List(2) { q ->
                val items = mutableListOf<Int>()
                items += dek.filterIndexed { i, _ -> i % 2 == q }
                for (section in q until LeafSections step 2) {
                    // A heading stands for itself, however many lines the page gave it.
                    items += -1 - section
                    items +=
                        lines.indices.filter {
                            lines[it].kind == LeafKind.Body && lines[it].section == section
                        }
                }
                items
            }
        val column = page.width - 2 * page.margin
        val at = FloatArray(LeafSections)
        var from = .05f

        fun run(q: Int, k: Float, boost: Float): Float {
            var t = length * if (q == 1) from else .012f
            var tails = 0f
            for (item in sides[q]) {
                if (item < 0) {
                    val section = -1 - item
                    t += tails + band
                    var tries = 0
                    while (
                        arc(extent(t - headingSize * 1.2f)) < labels[section] + 36f &&
                            t < length * .45f &&
                            tries++ < 400
                    ) {
                        t++
                    }
                    at[section] = t
                    for (index in headings[section]) {
                        rowT[index] = t
                        rowSide[index] = if (q == 1) 1 else -1
                    }
                    t += 5f
                    tails = 0f
                } else {
                    val line = lines[item]
                    val room = max(8f, arc(extent(t)) - 17f)
                    val scale = room / column
                    val pitch =
                        k *
                            line.height *
                            lerp(.42f, scale, .35f) *
                            (if (line.startsParagraph) 1.28f else 1f) *
                            if (line.section == LeafSections - 2 + q) boost else 1f
                    t += pitch
                    rowT[item] = t
                    rowScale[item] = scale
                    rowAcross[item] = min(scale * 1.15f, pitch / line.height * .92f)
                    rowSide[item] = if (q == 1) 1 else -1
                    tails = line.height * 17.5f / 27f * .25f * rowAcross[item] + 1f
                }
            }
            return t
        }

        fun place() {
            for (q in 0..1) {
                var boost = 1f
                val last = LeafSections - 2 + q
                for (attempt in 0 until 24) {
                    var low = .1f
                    var high = 3f
                    repeat(26) {
                        val mid = (low + high) / 2f
                        if (run(q, mid, boost) > length * .94f) high = mid else low = mid
                    }
                    run(q, low, boost)
                    val t = at[last]
                    if (
                        arc(extent(t)) > labels[last] + 38f &&
                            arc(extent(t - headingSize * 1.2f)) > labels[last] + 22f
                    ) {
                        break
                    }
                    boost *= 1.07f
                }
            }
        }

        fun apart(by: Float) = (1 until LeafSections).all { at[it] > at[it - 1] + by }

        fun settled(latest: Float): Boolean {
            var by = length * .06f
            while (by > 3f) {
                from = .05f
                do {
                    place()
                    if (apart(by)) return true
                    from += .012f
                } while (from < latest)
                by -= 4f
            }
            return false
        }

        // On a broad leaf a long last section can need the right side to start lower still.
        if (!settled(.17f) && !apart(0f)) settled(.34f)

        // Along the midrib each heading gets a fair stretch for the finger, even where two veins
        // leave close together.
        val stops = FloatArray(LeafSections) { at[it] + 6f }
        repeat(60) {
            for (i in 1 until LeafSections) {
                val short = 30f - (stops[i] - stops[i - 1])
                if (short > 0f) {
                    stops[i - 1] -= short / 2f
                    stops[i] += short / 2f
                }
            }
        }

        return List(LeafSections) { i ->
            val t = at[i]
            val ext = extent(t)
            val room = min(arc(ext) - 14f, arc(extent(t - headingSize * 1.2f)) - 5f)
            val side = if (i % 2 == 0) -1 else 1
            val nearest = 10f + labels[i] / 2f
            var along = max(nearest, min(arc(ext) * .5f, room - labels[i] / 2f))
            // The tall letters lean outwards from the row, past the edge on a broad leaf.
            while (along > nearest && overhangs(side, t, along + labels[i] / 2f)) along -= 1f
            LeafVein(
                t = t,
                side = side,
                labelWidth = labels[i],
                mid = dAt(along),
                end = if (i + 2 < LeafSections) at[i + 2] - band else length,
                stop = stops[i],
            )
        }
    }

    private fun overhangs(side: Int, t: Float, arcLength: Float): Boolean {
        val d = dAt(arcLength)
        val slope = slope(d)
        val norm = sqrt(1f + slope * slope)
        val on = pt(side, t, d)
        val rise = headingSize * 1.08f
        val x = on.x + side * slope / norm * rise
        val y = on.y - rise / norm - top
        return abs(x - mx(y)) > hw(y)
    }

    fun spot(x: Float, y: Float): LeafSpot {
        val dx = x - mx(y - top)
        val d = abs(dx)
        val t = y - top - sweep(min(d, half))
        val q = if (dx < 0f) 0 else 1
        var section = -1
        for (i in q until LeafSections step 2) if (t >= veins[i].t - band) section = i
        val u =
            if (section < 0) 0f
            else ((t - veins[section].t) / (veins[section].end - veins[section].t)).coerceIn(0f, 1f)
        return LeafSpot(section, t, d, if (q == 1) 1 else -1, u)
    }

    override fun vein(x: Float, y: Float): Int {
        val v = y - top
        val dx = x - mx(v)
        val d = abs(dx)
        if (v < -14f || v > length + 16f || d > max(30f, hw(v) + 16f)) return -1
        if (d < 26f) return veins.indices.minBy { abs(v - veins[it].stop) }
        val spot = spot(x, y)
        return if (spot.section >= 0) spot.section else if (spot.side < 0) 0 else 1
    }

    override fun onButton(x: Float, y: Float): Boolean {
        val foot = stage.height - stage.inset
        return if (stage.wide) {
            x > stage.width + 24f && x < stage.width + 148f && y > foot - 76f && y < foot - 32f
        } else {
            abs(x - cx) < 70f && y > foot - 82f && y < foot - 24f
        }
    }

    private fun flat(
        side: Int,
        t: Float,
        arcLength: Float,
        off: Float,
        pageY: Float,
        out: FloatArray,
    ) {
        val d = dAt(abs(arcLength))
        val slope = slope(d)
        val norm = sqrt(1f + slope * slope)
        val on = pt(side, t, d)
        val x = on.x - side * slope / norm * off
        val row = (seqY(pageY) - top).coerceIn(0f, length)
        val sheet = pt(side, row, d / max(1f, extent(t)) * extent(row)).x
        out[2] = x
        out[3] = on.y + off / norm
        out[4] = seqY(pageY) + off
        out[5] = x - sheet
    }

    fun lineCorner(index: Int, a: Float, q: Float, out: FloatArray) {
        val line = page.lines[index]
        val strip = line.width + 2 * LeafStripPad
        val down = q * line.height * 1.16f
        val pageY = line.y - line.height * .08f + down
        out[0] = line.x - LeafStripPad + a * strip
        out[1] = pageY
        val fromBaseline = down - line.height * .08f - line.baseline
        when (line.kind) {
            LeafKind.Body -> {
                val t = rowT[index]
                val side = rowSide[index]
                val x = (a * strip - LeafStripPad) * rowScale[index]
                val arcLength = if (side > 0) 9f + x else arc(extent(t)) - 8f - x
                flat(
                    side,
                    t,
                    max(.01f, arcLength),
                    fromBaseline * rowAcross[index],
                    line.y + line.baseline,
                    out,
                )
            }
            LeafKind.Heading -> {
                val vein = veins[line.section]
                val scale = headingSize / page.headingSize
                val x = (partStart[index] + a * strip - LeafStripPad) * scale - vein.labelWidth / 2f
                flat(
                    vein.side,
                    vein.t,
                    arc(vein.mid) + if (vein.side > 0) x else -x,
                    fromBaseline * scale - headingSize * .36f,
                    line.y + line.baseline,
                    out,
                )
            }
            LeafKind.Small -> {
                val y = seqY(line.y) + down * .4f
                out[2] = page.margin + stage.width * .16f + a * strip * .5f
                out[3] = y
                out[4] = y
                out[5] = 0f
            }
            // Painted on the sheet, so it narrows with it and never leaves it.
            LeafKind.Title -> onSheet((out[0] - cx) / cx, (pageY + 60f) / (page.length + 300f), out)
        }
    }

    private fun onSheet(s: Float, down: Float, out: FloatArray) {
        val t = down * length
        val on = pt(if (s < 0f) -1 else 1, t, abs(s) * extent(t))
        out[2] = on.x
        out[3] = on.y
        out[4] = top + t
        out[5] = 0f
    }

    fun placeAll(corners: FloatArray, z: Float, scroll: Float, density: Float, out: FloatArray) {
        val across = zxOf(z)
        val sequence = seqOf(z)
        for (i in 0 until out.size / 2) {
            val at = i * LeafCorner
            out[2 * i] =
                lerp(corners[at + 2] - corners[at + 5] * sequence, corners[at], across) * density
            out[2 * i + 1] =
                lerp(
                    lerp(corners[at + 3], corners[at + 4], sequence),
                    corners[at + 1] - scroll,
                    z,
                ) * density
        }
    }

    fun cornerAt(x: Float, y: Float, out: FloatArray) {
        val v = y - top
        val dx = x - mx(v)
        val t = (v - sweep(abs(dx))).coerceIn(0f, length)
        val s = (dx / max(.01f, extent(t))).coerceIn(-1f, 1f)
        out[0] = cx + s * cx
        out[1] = lerp(-60f, page.length + 240f, t / length)
        out[2] = x
        out[3] = y
        out[4] = top + t
        out[5] = 0f
    }

    // [s] runs from edge to edge, -1 to 1, and [down] from tip to tip.
    fun sheetCorner(s: Float, down: Float, out: FloatArray) {
        out[0] = cx + s * cx
        out[1] = lerp(-60f, page.length + 240f, down)
        onSheet(s, down, out)
    }

    // [z] is 1 for the page and 0 for the leaf.
    fun place(corner: FloatArray, z: Float, scroll: Float): Offset {
        val across = zxOf(z)
        val sequence = seqOf(z)
        return Offset(
            lerp(corner[2] - corner[5] * sequence, corner[0], across),
            lerp(lerp(corner[3], corner[4], sequence), corner[1] - scroll, z),
        )
    }

    fun lineAlpha(index: Int, z: Float): Float {
        val line = page.lines[index]
        return when (line.kind) {
            LeafKind.Title -> smooth(.56f, .92f, z)
            LeafKind.Small -> smooth(.86f, 1f, z)
            LeafKind.Body -> if (line.section < 0) smooth(.4f, .85f, z) else 1f
            LeafKind.Heading -> 1f
        }
    }

    // Only the leaf's x and y are filled.
    fun leafTitleCorner(index: Int, a: Float, q: Float, out: FloatArray) {
        val titles = page.lines.filter { it.kind == LeafKind.Title }
        val line = page.lines[index]
        val size = if (stage.width >= 410f) 22f else 20f
        val scale = size / page.titleSize
        val gap = size * .24f
        val whole = titles.sumOf { it.width.toDouble() }.toFloat() * scale + gap * (titles.size - 1)
        var x = cx - whole / 2f
        for (before in titles) {
            if (before === line) break
            x += before.width * scale + gap
        }
        out[0] = x + (a * (line.width + 2 * LeafStripPad) - LeafStripPad) * scale
        out[1] = top - 27f + (q * line.height * 1.16f - line.height * .08f - line.baseline) * scale
    }

    fun veinHalfWidth(section: Int, a: Float): Float {
        val u = if (veins[section].side > 0) a else 1f - a
        return lerp(1.55f, .5f, u.pow(.75f)) + 1.2f * kotlin.math.exp(-u * 26f)
    }

    fun veinCorner(section: Int, a: Float, q: Float, out: FloatArray) {
        val vein = veins[section]
        val rule = page.rules[section]
        out[0] = page.margin + a * (page.width - 2 * page.margin)
        out[1] = rule + .5f + (q - .5f) * 3f
        val arcLength = (if (vein.side > 0) a else 1f - a) * arc(extent(vein.t))
        val off = (q - .5f) * 2f * (veinHalfWidth(section, a) + 1.6f)
        flat(vein.side, vein.t, arcLength, off, rule, out)
    }

    fun stemHalfWidth(a: Float): Float = lerp(2.5f, 2.3f, a)

    fun stemCorner(a: Float, q: Float, out: FloatArray) {
        val from = page.lines[headings[0].first()].y - 90f
        out[0] = cx + (q - .5f) * 6f
        out[1] = from + a * 20f
        val y = -21f + a * 22f
        out[2] = mx(0f) + (q - .5f) * 2f * (lerp(2f, 2.4f, a) + 1.6f) + 5f * (1f - a) * (1f - a)
        out[3] = top + y
        out[4] = top + y
        out[5] = 0f
    }
}
