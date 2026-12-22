package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val BandCount = 5
internal val BandHz = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
internal const val MaxDb = 12f

private const val RimToWaterAtMinDb = .88f
private const val RimToWaterAtMaxDb = .16f

internal enum class GlassPreset(val db: List<Int>?) {
    Flat(listOf(0, 0, 0, 0, 0)),
    Warm(listOf(4, 3, -1, -4, -2)),
    Vocal(listOf(-5, -1, 4, 5, -3)),
    Bass(listOf(9, 4, -3, -5, -5)),
    Custom(null),
}

internal fun tOf(db: Float): Float =
    lerp(RimToWaterAtMinDb, RimToWaterAtMaxDb, (db + MaxDb) / (2 * MaxDb))

internal fun dbOf(t: Float): Float =
    (t - RimToWaterAtMinDb) / (RimToWaterAtMaxDb - RimToWaterAtMinDb) * 2 * MaxDb - MaxDb

private val NoteHz = floatArrayOf(587.33f, 739.99f, 880f, 1174.66f, 1479.98f)

// French (1983): the note falls with the fourth power of the water height.
private fun stiffness(db: Float): Float = sqrt(1 + 3 * (1 - tOf(db)).pow(4))

internal fun glassPitch(band: Int, db: Float): Float = NoteHz[band] * stiffness(0f) / stiffness(db)

internal fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun smooth(a: Float, b: Float, x: Float): Float {
    if (b <= a) return if (x >= b) 1f else 0f
    val t = clamp01((x - a) / (b - a))
    return t * t * (3 - 2 * t)
}

internal fun ease(t: Float): Float = if (t < .5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

internal const val TrembleLight = .22f

internal fun tableLightAlpha(dark: Boolean, db: Float, tremble: Float, sing: Float): Float =
    clamp01((if (dark) .42f else .75f) + .5f * (1 - tOf(db)) + tremble * TrembleLight + sing * .3f)

internal const val CardY = 80f
internal const val CardHeight = 60f
private const val ArcRoom = 76f

// Every position and size is in dp.
internal class GlassesLayout
private constructor(
    val width: Float,
    val height: Float,
    val wide: Boolean,
    val columnWidth: Float,
    private val spacing: Float,
    val radius: Float,
    val rimY: Float,
    val footY: Float,
    val labelY: Float,
) {
    val bowlHeight = (footY - rimY) * .68f
    val tableY = footY - 26
    val sunX = width * .6f
    val sunY = rimY + bowlHeight * .3f
    val cardBottom = if (wide) 0f else CardY + CardHeight

    private val middle = if (wide) (columnWidth + width) / 2 else width / 2

    val rimStripStart = if (wide) centre(0) - radius else 0f

    fun centre(band: Int): Float = middle + (band - (BandCount - 1) / 2f) * spacing

    fun levelY(db: Float): Float = tOf(db) * bowlHeight

    fun bowlRadius(t: Float): Float {
        if (t <= .45f) return radius * (.86f + .14f * sin(t / .45f * PI.toFloat() / 2))
        val s = clamp01((t - .45f) / .55f)
        return radius * sqrt(max(0f, 1 - s.pow(2.7f)))
    }

    fun stemRadius(y: Float): Float {
        val top = bowlHeight * .985f
        val k = clamp01((y - top) / (footY - rimY - top))
        return 2.5f + 5 * exp(-k * 9) + radius * .5f * k.pow(11)
    }

    fun glassRadius(y: Float): Float {
        val bowl = if (y < bowlHeight) bowlRadius(y / bowlHeight) else 0f
        return if (y > bowlHeight * .95f) max(bowl, stemRadius(y)) else bowl
    }

    fun glassAt(x: Float): Int {
        var best = 0
        for (band in 1 until BandCount) {
            if (abs(x - centre(band)) < abs(x - centre(best))) best = band
        }
        return if (abs(x - centre(best)) <= radius + 6) best else -1
    }

    // Short of the +12 mark in a short bowl, so that a tap can still reach it.
    val rimStripFoot
        get() = rimY + min(20f, levelY(MaxDb) - 1)

    fun onRim(y: Float): Boolean = y > rimY - 32 && y < rimStripFoot

    fun edgeSide(band: Int): Int = if (centre(band) > width / 2) 1 else -1

    fun edgeX(side: Int): Float = width / 2 + side * (width / 2 + 26)

    companion object {
        fun of(width: Float, height: Float): GlassesLayout? {
            if (width <= 0f || height <= 0f) return null
            val wide = isWideStage(width.dp, height.dp)
            val column = if (wide) min(width * .4f, 320f) else width
            val spacing = min(74f, (width - (if (wide) column else 0f) - 34) / BandCount)
            val radius = min(30f, spacing / 2 - 4)
            val labelY = if (wide) height - 38 else height - 84 - 38
            val footY = labelY - if (!wide && height > 680) 34 else 26
            val room = footY - if (wide) 46f else CardY + CardHeight + ArcRoom
            val tall = min(room, radius * 15.5f)
            if (radius <= 0f || tall <= 0f) return null
            return GlassesLayout(
                width,
                height,
                wide,
                column,
                spacing,
                radius,
                footY - tall,
                footY,
                labelY,
            )
        }
    }
}

internal class Arc(val lane: Int, val fromMouth: Float, val toMouth: Float)

// Each flow gets its own height, the shortest lowest, and its own place in the mouth of each glass,
// or the arcs of water bunch together.
internal fun GlassesLayout.arcsFor(flows: List<Flow>): List<Arc> {
    fun end(glass: Glass?, other: Glass?): Float =
        glass?.let { centre(it.index) } ?: edgeX(edgeSide(checkNotNull(other).index))
    // In tenths of a dp, so that equal spans tie and keep the flows' order.
    val byHeight =
        flows.indices.sortedBy {
            val flow = flows[it]
            (abs(end(flow.to, flow.from) - end(flow.from, flow.to)) * 10).roundToInt()
        }

    fun mouth(glass: Glass?, flow: Flow): Float {
        if (glass == null) return 0f
        val here = flows.filter { it.from === glass || it.to === glass }
        val ordered = here.sortedBy {
            if (it.from === glass) end(it.to, glass) else end(it.from, glass)
        }
        val apart = min(12f, 36f / here.size)
        return (ordered.indexOf(flow) - (here.size - 1) / 2f) * apart
    }

    return flows.mapIndexed { i, flow ->
        Arc(byHeight.indexOf(i), mouth(flow.from, flow), mouth(flow.to, flow))
    }
}

internal class StreamCurve {
    var x0 = 0f
        private set

    var x1 = 0f
        private set

    var y0 = 0f
        private set

    var y1 = 0f
        private set

    private var control = 0f
    private var leaving = 0f
    private var landing = 1f

    fun x(t: Float): Float = lerp(x0, x1, smooth(leaving, landing, t))

    fun y(t: Float): Float {
        val q = 1 - t
        return q * q * q * y0 + 3 * q * t * control + t * t * t * y1
    }

    fun set(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        crest: Float,
        fromGlass: Boolean,
        toGlass: Boolean,
    ) {
        this.x0 = x0
        this.y0 = y0
        this.x1 = x1
        this.y1 = y1
        leaving = if (fromGlass) .17f else -.1f
        landing = if (toGlass) .83f else 1.1f
        control = controlFor(crest, max(.001f, y0 - crest), max(.001f, y1 - crest))
    }

    // The control height at which the curve's highest point is exactly the crest. With u = t / (1 -
    // t), the curve touches the crest where b u^3 (u + 2) = a (2 u + 1), a and b being how far the
    // ends hang below it; Newton's method from above the root cannot overshoot it.
    private fun controlFor(crest: Float, a: Float, b: Float): Float {
        var u = (2 * a / b).pow(1f / 3f)
        repeat(8) {
            u -= (b * u * u * u * (u + 2) - a * (2 * u + 1)) / (b * u * u * (4 * u + 6) - 2 * a)
        }
        return crest - (a + b * u * u * u) / (3 * u * (1 + u))
    }
}

internal fun streamGeometry(layout: GlassesLayout, stream: WaterStream, into: StreamCurve) {
    val from = stream.from
    val to = stream.to
    val step = min(16f, (layout.rimY - 20 - (layout.cardBottom + 8)) / max(1, stream.lanes - 1))
    val y0 = if (from != null) layout.rimY + layout.levelY(from.level) else layout.rimY - 14
    val y1 = if (to != null) layout.rimY + layout.levelY(to.level) else layout.rimY - 14
    val edge = layout.edgeX(layout.edgeSide(checkNotNull(from ?: to).index))
    into.set(
        x0 = endX(layout, from, stream.fromMouth, y0, edge),
        y0 = y0,
        x1 = endX(layout, to, stream.toMouth, y1, edge),
        y1 = y1,
        crest = layout.rimY - 20 - stream.lane * step,
        fromGlass = from != null,
        toGlass = to != null,
    )
}

// A leaning glass turns about its foot, and the stream's end goes with it.
private fun endX(layout: GlassesLayout, glass: Glass?, mouth: Float, y: Float, edge: Float): Float =
    if (glass == null) edge
    else layout.centre(glass.index) + mouth + glass.lean * (layout.footY - y)
