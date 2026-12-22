package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The map reaches this far past the visible area on every side, so a pan has something to show.
internal const val SnowMapMargin = 56f

private const val WideColumn = 300f

// What a portrait stage keeps under the map for the card, at the least.
internal const val SnowCardRoom = 142f

internal fun snowCardRoom(width: Float, height: Float, card: Float) =
    if (isWideStage(width.dp, height.dp)) SnowCardRoom else max(card, SnowCardRoom)

// streets: the top, middle and bottom cross streets, then the left and right lanes.
internal class SnowTownNames(val streets: List<String>, val green: String)

internal class Street(val name: String, val a: Offset, val b: Offset)

internal class House(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val angle: Float,
    val chimney: Boolean,
    val lit: Boolean,
    val tone: Float,
)

internal class SnowTree(val x: Float, val y: Float, val r: Float)

internal class SnowLabel(
    val text: String,
    val x: Float,
    val y: Float,
    val angle: Float,
    val vertical: Boolean,
)

internal class SnowGreen(val x: Float, val y: Float, val label: SnowLabel)

internal class TrailPose(val x: Float, val y: Float, val dx: Float, val dy: Float)

internal class Trail(
    private val xs: FloatArray,
    private val ys: FloatArray,
    private val ss: FloatArray,
) {
    val length = ss[ss.size - 1]

    // The sample that starts the stretch [s] lies on.
    private fun before(s: Float): Int {
        var lo = 0
        var hi = ss.size - 1
        while (hi - lo > 1) {
            val m = (lo + hi) shr 1
            if (ss[m] <= s) lo = m else hi = m
        }
        return lo
    }

    // at() without its way, so that a frame's own questions make no objects.
    fun pointAt(s: Float): Offset {
        val to = s.coerceIn(0f, length)
        val lo = before(to)
        val span = ss[lo + 1] - ss[lo]
        val t = (to - ss[lo]) / (if (span == 0f) 1f else span)
        return Offset(xs[lo] + (xs[lo + 1] - xs[lo]) * t, ys[lo] + (ys[lo + 1] - ys[lo]) * t)
    }

    fun at(s: Float): TrailPose {
        val point = pointAt(s)
        val lo = before(s.coerceIn(0f, length))
        val dx = xs[lo + 1] - xs[lo]
        val dy = ys[lo + 1] - ys[lo]
        val l = hypot(dx, dy).let { if (it == 0f) 1f else it }
        return TrailPose(point.x, point.y, dx / l, dy / l)
    }

    // Smoothed over 10 dp, so a print on a corner turns with it.
    fun dirAt(s: Float): Offset {
        val a = pointAt(s - 5f)
        val b = pointAt(s + 5f)
        val l = hypot(b.x - a.x, b.y - a.y).let { if (it == 0f) 1f else it }
        return Offset((b.x - a.x) / l, (b.y - a.y) / l)
    }
}

internal class PrintSpot(
    val s: Float,
    val x: Float,
    val y: Float,
    val dx: Float,
    val dy: Float,
    val side: Int,
)

// Positions are in map dp, whose origin is SnowMapMargin up and left of the stage's, but brushHome
// is in stage dp with the map unpanned.
internal class SnowTown(
    val width: Float,
    val height: Float,
    val cardRoom: Float,
    val wide: Boolean,
    val areaWidth: Float,
    val mapWidth: Int,
    val mapHeight: Int,
    val top: Float,
    val bottom: Float,
    val scale: Float,
    val streets: List<Street>,
    val trail: Trail,
    val houses: List<House>,
    val trees: List<SnowTree>,
    val green: SnowGreen,
    val labels: List<SnowLabel>,
    val you: Offset,
    val brushHome: Offset,
) {
    val stride = 18f * scale
    val halfBoot = 10.5f * scale

    fun printCount(walked: Float) = max(0, floor((walked - 4f) / stride).toInt() + 1)

    fun printAt(index: Int): PrintSpot {
        val s = index * stride + 4f
        val p = trail.at(s)
        val d = trail.dirAt(s)
        val side = if (index % 2 == 1) 1 else -1
        return PrintSpot(
            s = s,
            x = p.x - d.y * side * 5.4f * scale,
            y = p.y + d.x * side * 5.4f * scale,
            dx = d.x * .995f - d.y * side * .1f,
            dy = d.y * .995f + d.x * side * .1f,
            side = side,
        )
    }
}

// The prototype's Park-Miller numbers: the seeds lay out the same town it did.
internal class ParkMiller(seed: Int) {
    private var s = seed.toLong()

    operator fun invoke(): Double {
        s = s * 16807L % 2147483647L
        return s / 2147483647.0
    }
}

private class Pt(val x: Double, val y: Double)

private class Road(val name: String, val a: Pt, val b: Pt) {
    fun distance(x: Double, y: Double): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = dx * dx + dy * dy
        val t =
            (((x - a.x) * dx + (y - a.y) * dy) / (if (len == 0.0) 1.0 else len)).coerceIn(0.0, 1.0)
        return hypot(x - a.x - dx * t, y - a.y - dy * t)
    }
}

private class Keep(val x: Double, val y: Double, val w: Double, val h: Double)

private fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t

internal fun snowTown(
    width: Float,
    height: Float,
    names: SnowTownNames,
    card: Float = SnowCardRoom,
): SnowTown {
    val cardRoom = snowCardRoom(width, height, card)
    val wide = isWideStage(width.dp, height.dp)
    val areaW = if (wide) width - WideColumn else width
    val top = if (wide) 12f else 58f
    val bottom = if (wide) height - 12f else height - cardRoom
    val w = areaW.toDouble()
    val vt = top.toDouble()
    val vb = bottom.toDouble()
    val m = SnowMapMargin.toDouble()
    val mapW = (areaW + 2 * SnowMapMargin).roundToInt()
    val mapH = (height + 2 * SnowMapMargin).roundToInt()
    val scale = 1 + .25f * ((areaW - 360f) / 67f).coerceIn(0f, 1.2f)
    // Above the card by the farthest pan and a margin, so no pan slides the brush under it.
    val home = Offset(areaW - 76f, if (wide) height - 76f else height - cardRoom - 36f)

    fun toMap(u: Double, v: Double) = Pt(m + u * w, m + vt + v * (vb - vt))
    fun road(i: Int, a: Pt, b: Pt) = Road(names.streets[i], a, b)
    val roads =
        listOf(
            road(0, toMap(-.5, .178), toMap(1.5, .098)),
            road(1, toMap(-.5, .555), toMap(1.5, .455)),
            road(2, toMap(-.5, .925), toMap(1.5, .825)),
            road(3, toMap(.225, -.6), toMap(.285, 1.7)),
            road(4, toMap(.735, -.6), toMap(.785, 1.7)),
        )
    val (maple, elm, mill, court, library) = roads

    fun cross(p: Road, q: Road): Pt {
        val d1x = p.b.x - p.a.x
        val d1y = p.b.y - p.a.y
        val d2x = q.b.x - q.a.x
        val d2y = q.b.y - q.a.y
        val t = ((q.a.x - p.a.x) * d2y - (q.a.y - p.a.y) * d2x) / (d1x * d2y - d1y * d2x)
        return Pt(p.a.x + d1x * t, p.a.y + d1y * t)
    }
    fun on(s: Road, u: Double): Pt {
        val x = m + u * w
        val t = (x - s.a.x) / (s.b.x - s.a.x)
        return Pt(x, mix(s.a.y, s.b.y, t))
    }

    val corners =
        listOf(
            on(maple, -.06),
            cross(maple, library),
            cross(library, elm),
            cross(elm, court),
            cross(court, mill),
            on(mill, .565),
        )
    val trail = roundedTrail(corners)
    val you = on(mill, .63)

    fun label(road: Road, u: Double, off: Double, vertical: Boolean): SnowLabel {
        val l = hypot(road.b.x - road.a.x, road.b.y - road.a.y)
        val dx = (road.b.x - road.a.x) / l
        val dy = (road.b.y - road.a.y) / l
        val t =
            if (vertical) (m + vt + u * (vb - vt) - road.a.y) / (road.b.y - road.a.y)
            else (m + u * w - road.a.x) / (road.b.x - road.a.x)
        val angle = atan2(dy, dx)
        return SnowLabel(
            road.name,
            (mix(road.a.x, road.b.x, t) - dy * off).toFloat(),
            (mix(road.a.y, road.b.y, t) + dx * off).toFloat(),
            (if (vertical) angle - PI else angle).toFloat(),
            vertical,
        )
    }
    val labels =
        listOf(
            label(maple, .5, -26.0, false),
            label(elm, .51, 26.0, false),
            label(mill, .5, -26.0, false),
            label(court, .32, -26.0, true),
            label(library, .66, 26.0, true),
        )

    val greenFrom = toMap(.33, .15)
    val greenTo = toMap(.68, .47)
    val greenX = (greenFrom.x + greenTo.x) / 2
    val greenY = (greenFrom.y + greenTo.y) / 2
    val th = atan2(elm.b.y - elm.a.y, elm.b.x - elm.a.x)

    val keep =
        labels.map {
            Keep(
                it.x.toDouble(),
                it.y.toDouble(),
                if (it.vertical) 11.0 else 42.0,
                if (it.vertical) 46.0 else 11.0,
            )
        } +
            Keep(you.x, you.y + 20, 26.0, 14.0) +
            Keep(greenX, greenY + 25, 44.0, 10.0) +
            Keep(home.x + m, home.y + m, 36.0, 38.0)

    fun clear(x: Double, y: Double, p: Double) = keep.all {
        abs(x - it.x) > it.w + p || abs(y - it.y) > it.h + p
    }
    fun inGreen(x: Double, y: Double) =
        x > greenFrom.x - 6 && x < greenTo.x + 6 && y > greenFrom.y && y < greenTo.y - 4
    fun toStreet(x: Double, y: Double): Double {
        var d = Double.MAX_VALUE
        for (s in roads) d = min(d, s.distance(x, y))
        return d
    }

    val r = ParkMiller(4242)
    val houses = mutableListOf<House>()
    val trees = mutableListOf<SnowTree>()
    var y = 26.0
    while (y < mapH - 10) {
        var x = 24.0
        while (x < mapW - 10) {
            val hx = x + (r() - .5) * 9
            val hy = y + (r() - .5) * 8
            val hw = 25 + r() * 9
            val hh = 18 + r() * 5
            val d = toStreet(hx, hy)
            x += 47
            if (inGreen(hx, hy) || !clear(hx, hy, 13.0)) continue
            if (d > 15 + hh * .5 + 10 && r() < .86) {
                val angle = th + if (r() < .3) PI / 2 else 0.0
                val chimney = r() < .7
                val lit = r() < .62
                val tone = r()
                houses +=
                    House(
                        hx.toFloat(),
                        hy.toFloat(),
                        hw.toFloat(),
                        hh.toFloat(),
                        angle.toFloat(),
                        chimney,
                        lit,
                        tone.toFloat(),
                    )
            } else if (d > 24 && r() < .8) {
                trees += SnowTree(hx.toFloat(), hy.toFloat(), (7 + r() * 3.5).toFloat())
            }
        }
        y += 45
    }
    var i = 0
    while (i < 420 && trees.size < 78) {
        i++
        val x = r() * mapW
        val ty = r() * mapH
        val d = toStreet(x, ty)
        val rad = if (inGreen(x, ty)) 6.5 + r() * 4.5 else 4.5 + r() * 3
        if (d < 15 + rad + 5 || !clear(x, ty, rad)) continue
        if (inGreen(x, ty) && hypot(x - greenX, ty - greenY) < 30) continue
        val underRoof = houses.any {
            abs(it.x - x) < it.w * .5 + rad + 5 && abs(it.y - ty) < it.w * .5 + rad + 4
        }
        val crowded = trees.any { hypot(it.x - x, it.y - ty) < (it.r + rad) * .95 }
        if (underRoof || crowded) continue
        trees += SnowTree(x.toFloat(), ty.toFloat(), rad.toFloat())
    }

    return SnowTown(
        width = width,
        height = height,
        cardRoom = cardRoom,
        wide = wide,
        areaWidth = areaW,
        mapWidth = mapW,
        mapHeight = mapH,
        top = top,
        bottom = bottom,
        scale = scale,
        streets =
            roads.map {
                Street(
                    it.name,
                    Offset(it.a.x.toFloat(), it.a.y.toFloat()),
                    Offset(it.b.x.toFloat(), it.b.y.toFloat()),
                )
            },
        trail = trail,
        houses = houses,
        trees = trees,
        green =
            SnowGreen(
                greenX.toFloat(),
                greenY.toFloat(),
                SnowLabel(
                    names.green,
                    greenX.toFloat(),
                    greenY.toFloat() + 25,
                    th.toFloat(),
                    false,
                ),
            ),
        labels = labels,
        you = Offset(you.x.toFloat(), you.y.toFloat()),
        brushHome = home,
    )
}

// Corners rounded at 20 dp and sampled about every pixel, with the distance walked to each sample.
private fun roundedTrail(corners: List<Pt>): Trail {
    val out = mutableListOf<Pt>()
    fun add(p: Pt) {
        val q = out.lastOrNull()
        if (q == null || hypot(p.x - q.x, p.y - q.y) > .4) out += p
    }
    fun lineTo(p: Pt) {
        val q = out.last()
        val n = ceil(hypot(p.x - q.x, p.y - q.y)).toInt()
        for (k in 1..n) add(Pt(mix(q.x, p.x, k.toDouble() / n), mix(q.y, p.y, k.toDouble() / n)))
    }
    for (i in corners.indices) {
        val p = corners[i]
        if (i == 0) {
            add(p)
            continue
        }
        if (i == corners.size - 1) {
            lineTo(p)
            continue
        }
        val a = corners[i - 1]
        val b = corners[i + 1]
        val radius = 20.0
        val la = hypot(a.x - p.x, a.y - p.y)
        val lb = hypot(b.x - p.x, b.y - p.y)
        val s = Pt(p.x + (a.x - p.x) / la * radius, p.y + (a.y - p.y) / la * radius)
        val e = Pt(p.x + (b.x - p.x) / lb * radius, p.y + (b.y - p.y) / lb * radius)
        lineTo(s)
        for (k in 1..26) {
            val t = k / 26.0
            val u = 1 - t
            add(
                Pt(
                    u * u * s.x + 2 * u * t * p.x + t * t * e.x,
                    u * u * s.y + 2 * u * t * p.y + t * t * e.y,
                ),
            )
        }
    }
    val ss = FloatArray(out.size)
    var walked = 0.0
    for (i in 1 until out.size) {
        walked += hypot(out[i].x - out[i - 1].x, out[i].y - out[i - 1].y)
        ss[i] = walked.toFloat()
    }
    return Trail(
        FloatArray(out.size) { out[it].x.toFloat() },
        FloatArray(out.size) { out[it].y.toFloat() },
        ss,
    )
}
