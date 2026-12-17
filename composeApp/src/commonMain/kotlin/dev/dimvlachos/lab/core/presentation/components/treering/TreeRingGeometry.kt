package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

@Immutable
internal data class PhotoCard(
    val caption: String,
    val sky: List<Color>,
    val sunX: Float = .72f,
    val sunY: Float = .26f,
)

@Immutable
internal data class ChatMessage(
    val id: Int,
    val year: Int,
    val month: Int,
    val fromMe: Boolean,
    val text: String,
    val photo: PhotoCard? = null,
)

@Immutable
internal data class MonthRing(
    val year: Int,
    val month: Int,
    val count: Int,
    val photos: Int,
    val tint: Color,
    val inner: Float = 0f,
    val outer: Float = 0f,
)

internal const val TAU = (2 * PI).toFloat()

internal fun warp(th: Float): Float =
    1 +
        .016f * sin(3 * th + 1.3f) +
        .011f * sin(5 * th + .4f) +
        .008f * sin(2 * th - 2.1f) +
        .006f * sin(7 * th + 2.2f)

internal fun clamp01(v: Float) = v.coerceIn(0f, 1f)

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun ease(t: Float) = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).pow(2) / 2

internal fun easeIO(t: Float) = if (t < .5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

internal fun smooth(a: Float, b: Float, x: Float): Float {
    val t = clamp01((x - a) / (b - a))
    return t * t * (3 - 2 * t)
}

private fun wrapAngle(a: Float) = atan2(sin(a), cos(a))

internal fun ringEdges(counts: IntArray, pith: Float, outer: Float): FloatArray {
    val most = counts.max().toFloat()
    val weights = FloatArray(counts.size) { .16f + (counts[it] / most).pow(1.05f) }
    val sum = weights.sum()
    val edges = FloatArray(counts.size + 1)
    edges[0] = pith
    for (m in counts.indices) edges[m + 1] = edges[m] + (outer - pith) * weights[m] / sum
    return edges
}

internal fun layoutRings(months: List<MonthRing>, slice: SliceGeometry): List<MonthRing> =
    months.mapIndexed { m, ring ->
        ring.copy(inner = slice.edges[m], outer = slice.edges[m + 1])
    }

internal class SliceGeometry(
    val cx: Float,
    val cy: Float,
    val r: Float,
    val edges: FloatArray,
) {
    val wood = r * .9f
    val months = edges.size - 1

    fun ringMid(m: Int) = (edges[m] + edges[m + 1]) / 2

    fun ringThick(m: Int) = edges[m + 1] - edges[m]

    fun ringPoint(m: Int, th: Float): Offset {
        val rr = ringMid(m) * warp(th)
        return Offset(cx + cos(th) * rr, cy + sin(th) * rr)
    }

    fun hitMonth(x: Float, y: Float): Int {
        val dx = x - cx
        val dy = y - cy
        val rn = hypot(dx, dy) / warp(atan2(dy, dx))
        if (rn > r + 16) return -1
        if (rn >= wood) return months - 1
        for (m in 0 until months) if (rn < edges[m + 1]) return m
        return months - 1
    }

    companion object {
        fun of(cx: Float, cy: Float, r: Float, counts: IntArray) =
            SliceGeometry(cx, cy, r, ringEdges(counts, r * .03f, r * .9f))
    }
}

internal class CurlPath(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val month: Int,
    val rad: Float,
    val dir: Float,
    val a0: Float,
    val span: Float,
    val t2: Float,
    val dts: FloatArray,
    val d: Float,
) {
    val end = min(rad, h / 2)
    val l0 = x + end
    val l1 = x + w - end
    val ly = y + h / 2
}

internal const val CurlPoints = 22

internal fun curlPath(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    month: Int,
    slice: SliceGeometry,
    chatTop: Float,
    chatH: Float,
    rad: Float = 18f,
): CurlPath {
    val rm = slice.ringMid(month)
    val arc = min(w * .7f, TAU * rm * .3f)
    val tc = atan2(y + h / 2 - slice.cy, x + w / 2 - slice.cx)
    val dir = if (sin(tc) > .15f) -1f else 1f
    val span = arc / rm * dir
    val a0 = tc - span / 2
    val t2 = max(1.3f, slice.ringThick(month) * .78f)
    val end = min(rad, h / 2)
    val l0 = x + end
    val l1 = x + w - end
    val ly = y + h / 2
    val n = CurlPoints
    val raw =
        FloatArray(n + 1) { k ->
            val s = k.toFloat() / n
            val t1 = atan2(ly - slice.cy, lerp(l0, l1, s) - slice.cx)
            wrapAngle(a0 + s * span - t1)
        }
    // Unwrapped from the middle outward, so each point turns the same way as its neighbour.
    val k0 = n shr 1
    val dts = raw.copyOf()
    for (k in k0 + 1..n) dts[k] = dts[k - 1] + wrapAngle(raw[k] - dts[k - 1])
    for (k in k0 - 1 downTo 0) dts[k] = dts[k + 1] + wrapAngle(raw[k] - dts[k + 1])
    val d = (abs(ly - (chatTop + chatH / 2)) / chatH).coerceIn(0f, .5f) * .22f
    return CurlPath(x, y, w, h, month, rad, dir, a0, span, t2, dts, d)
}

internal fun curlPoint(
    c: CurlPath,
    slice: SliceGeometry,
    s: Float,
    e: Float,
    lx: Float,
    ly: Float,
): Offset {
    val dx = lx - slice.cx
    val dy = ly - slice.cy
    val r1 = hypot(dx, dy)
    val t1 = atan2(dy, dx)
    val t2 = c.a0 + s * c.span
    val r2 = slice.ringMid(c.month) * warp(t2)
    val fk = clamp01(s) * (c.dts.size - 1)
    val k = min(c.dts.size - 2, floor(fk).toInt())
    val ref = lerp(c.dts[k], c.dts[k + 1], fk - k)
    val dt = ref + wrapAngle(t2 - t1 - ref)
    // A little shared turn in the middle of the move, so it reads as a slow whirl, not a slide.
    val th = t1 + dt * e + sin(e * PI.toFloat()) * .22f
    val rr = lerp(r1, r2, e)
    // Near the very centre angles swing too fast, so those points just travel straight.
    val wgt = smooth(14f, 110f, r1)
    val ax = slice.cx + cos(t2) * r2
    val ay = slice.cy + sin(t2) * r2
    return Offset(
        lerp(lerp(lx, ax, e), slice.cx + cos(th) * rr, wgt),
        lerp(lerp(ly, ay, e), slice.cy + sin(th) * rr, wgt),
    )
}

internal fun centreline(c: CurlPath, slice: SliceGeometry, e: Float): Array<Offset> =
    Array(CurlPoints + 1) { k ->
        val s = k.toFloat() / CurlPoints
        curlPoint(c, slice, s, e, lerp(c.l0, c.l1, s), c.ly)
    }

internal class GlyphPlace(val x: Float, val y: Float, val angle: Float)

internal fun glyphPlace(
    c: CurlPath,
    slice: SliceGeometry,
    e: Float,
    gx: Float,
    dy: Float,
    scale: Float,
): GlyphPlace {
    val len = (c.l1 - c.l0).takeIf { it != 0f } ?: 1f
    val s = ((gx - c.l0) / len).coerceIn(-.2f, 1.2f)
    val p0 = curlPoint(c, slice, s - .01f, e, gx - .01f * len, c.ly)
    val p1 = curlPoint(c, slice, s + .01f, e, gx + .01f * len, c.ly)
    val pc = curlPoint(c, slice, s, e, gx, c.ly)
    val a = atan2(p1.y - p0.y, p1.x - p0.x)
    return GlyphPlace(pc.x - sin(a) * dy * scale, pc.y + cos(a) * dy * scale, a)
}

internal fun settleVelocity(from: Float, to: Float, v0: Float, duration: Float): Float {
    val dir = sign(to - from)
    val d = abs(to - from)
    if (dir == 0f || v0 == 0f) return 0f
    return if (sign(v0) == dir) min(abs(v0), 2.4f * d / duration) * dir
    else -dir * min(abs(v0), (if (dir > 0) from else 1 - from) / (.16f * duration))
}

internal fun hermite(from: Float, to: Float, v: Float, duration: Float, k: Float): Float {
    val k2 = k * k
    val k3 = k2 * k
    return (2 * k3 - 3 * k2 + 1) * from + (k3 - 2 * k2 + k) * duration * v + (3 * k2 - 2 * k3) * to
}
