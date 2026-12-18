package dev.dimvlachos.lab.core.presentation.components.underdrawing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState.Companion.lerp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class PostKind {
    Hero,
    Row,
}

internal enum class PostArt {
    Ridge,
    Lake,
    Orchard,
    Falls,
    River,
    Cabin,
}

internal class UnderDrawingPost(
    val kind: PostKind,
    val initials: String,
    val avatarColor: Color,
    val name: String,
    val place: String,
    val title: String,
    val body: String?,
    val meta: String,
    val art: PostArt,
)

internal enum class TextRole {
    Ink,
    Body,
    Muted,
}

internal sealed interface Contour {
    class Poly(val points: FloatArray) : Contour

    class Circle(val cx: Float, val cy: Float, val r: Float) : Contour
}

internal class ArtOutline(val contours: List<Contour>, val seedX: Float, val seedY: Float)

internal interface PathSink {
    fun moveTo(x: Float, y: Float)

    fun lineTo(x: Float, y: Float)
}

// The prototype's rng(): Park-Miller, so the same seeds wobble the same strokes.
internal class SketchRandom(seed: Int) {
    private var s = seed.toLong()

    fun next(): Float {
        s = (s * 16807L) % 2147483647L
        return (s / 2147483647.0).toFloat()
    }
}

internal class SketchLine(
    val x0: Float,
    val y0: Float,
    val ux: Float,
    val uy: Float,
    val nx: Float,
    val ny: Float,
    val length: Float,
    val ss: FloatArray,
    val ws: FloatArray,
)

internal class SketchRing(
    val cx: Float,
    val cy: Float,
    val r: Float,
    val a0: Float,
    val sweep: Float,
    val n: Int,
)

internal class SketchStroke(
    val xs: FloatArray,
    val ys: FloatArray,
    val line: SketchLine? = null,
    val ring: SketchRing? = null,
) {
    val cum = FloatArray(xs.size)
    val length: Float

    init {
        for (i in 1 until xs.size) cum[i] = cum[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        length = cum.last()
    }

    fun reveal(q: Float, sink: PathSink) {
        if (q <= 0f) return
        val lim = q * length
        sink.moveTo(xs[0], ys[0])
        for (i in 1 until xs.size) {
            if (cum[i] <= lim) {
                sink.lineTo(xs[i], ys[i])
            } else {
                val d = cum[i] - cum[i - 1]
                val t = (lim - cum[i - 1]) / (if (d == 0f) 1f else d)
                sink.lineTo(lerp(xs[i - 1], xs[i], t), lerp(ys[i - 1], ys[i], t))
                break
            }
        }
    }

    fun morph(m: Float, radius: Float, sink: PathSink) {
        val o = line
        val g = ring
        if (o != null) {
            val lo = min(radius, o.length / 2)
            val hi = max(o.length - radius, o.length / 2)
            for (i in o.ss.indices) {
                val t = lerp(o.ss[i], o.ss[i].coerceIn(lo, hi), m)
                val w = o.ws[i] * (1 - m)
                val x = o.x0 + o.ux * t + o.nx * w
                val y = o.y0 + o.uy * t + o.ny * w
                if (i == 0) sink.moveTo(x, y) else sink.lineTo(x, y)
            }
        } else if (g != null) {
            val sw = lerp(g.sweep, Tau, m)
            for (i in 0..g.n) {
                val a = g.a0 + sw * i / g.n
                val k = lerp(1 + .05f * sin(a * 2 + g.a0) + .03f * (i.toFloat() / g.n), 1f, m)
                val x = g.cx + cos(a) * g.r * k
                val y = g.cy + sin(a) * g.r * lerp(.97f, 1f, m) * k
                if (i == 0) sink.moveTo(x, y) else sink.lineTo(x, y)
            }
        }
    }
}

internal fun sketchLine(
    r: SketchRandom,
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    over: Float = 4f,
    wob: Float = .55f,
): SketchStroke {
    val len = hypot(x1 - x0, y1 - y0).let { if (it == 0f) 1f else it }
    val ux = (x1 - x0) / len
    val uy = (y1 - y0) / len
    val nx = -uy
    val ny = ux
    val a = -over * (.4f + r.next())
    val b = len + over * (.4f + r.next())
    val n = max(3, ((b - a) / 7f).roundToInt())
    val ph = r.next() * 6
    val ph2 = r.next() * 6
    val ss = FloatArray(n + 1)
    val ws = FloatArray(n + 1)
    val xs = FloatArray(n + 1)
    val ys = FloatArray(n + 1)
    for (i in 0..n) {
        val s = lerp(a, b, i.toFloat() / n)
        val w = sin(s / 23f + ph) * wob + sin(s / 7.3f + ph2) * wob * .35f
        ss[i] = s
        ws[i] = w
        xs[i] = x0 + ux * s + nx * w
        ys[i] = y0 + uy * s + ny * w
    }
    return SketchStroke(xs, ys, line = SketchLine(x0, y0, ux, uy, nx, ny, len, ss, ws))
}

internal fun sketchCircle(r: SketchRandom, cx: Float, cy: Float, radius: Float): SketchStroke {
    val a0 = r.next() * 6.28f
    val sweep = 6.28f + .35f + r.next() * .3f
    val n = max(14, (radius * 1.4f).roundToInt())
    val xs = FloatArray(n + 1)
    val ys = FloatArray(n + 1)
    for (i in 0..n) {
        val a = a0 + sweep * i / n
        val rr = radius * (1 + .05f * sin(a * 2 + a0) + .03f * (i.toFloat() / n))
        xs[i] = cx + cos(a) * rr
        ys[i] = cy + sin(a) * rr * .97f
    }
    return SketchStroke(xs, ys, ring = SketchRing(cx, cy, radius, a0, sweep, n))
}

internal fun sketchPoly(r: SketchRandom, points: FloatArray, wob: Float = .5f): SketchStroke {
    val ph = r.next() * 6
    val n = points.size / 2
    val xs = FloatArray(n)
    val ys = FloatArray(n)
    for (i in 0 until n) {
        xs[i] = points[2 * i] + sin(i * 1.7f + ph) * wob
        ys[i] = points[2 * i + 1] + cos(i * 1.3f + ph) * wob
    }
    return SketchStroke(xs, ys)
}

// [block] is the whole paragraph, in pixels; the rest is in dp, and [t0] and [t1] are seconds after
// the post's text arrives.
internal class SketchText(
    val block: TextLayoutResult,
    val line: Int,
    val role: TextRole,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val t0: Float,
    val t1: Float,
) {
    lateinit var rule: SketchStroke
}

internal class SketchBlob(
    val x: Float,
    val y: Float,
    val v: Int,
    val r: Float,
    val delay: Float,
)

internal class SketchCard(
    val index: Int,
    val post: UnderDrawingPost,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val lines: List<SketchText>,
    val strokes: List<SketchStroke>,
    val morph: List<Pair<SketchStroke, Float>>,
    val hatch: List<SketchStroke>,
    val photoX: Float,
    val photoY: Float,
    val photoW: Float,
    val photoH: Float,
    val photoRadius: Float,
    val avatarX: Float,
    val avatarY: Float,
    val avatarR: Float,
    val blobs: List<SketchBlob>,
) {
    val inkSpan: Float = lines.maxOf { it.t1 }
}

internal class SketchLayout(
    val width: Float,
    val top: Float,
    val cards: List<SketchCard>,
    val contentHeight: Float,
    val pixels: Float,
)

internal object SketchFonts {
    private val Lines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    private fun style(size: Float, weight: Int, line: Float) =
        TextStyle(
            fontSize = size.sp,
            fontWeight = FontWeight(weight),
            lineHeight = line.sp,
            lineHeightStyle = Lines,
        )

    val Name = style(13f, 600, 18f)
    val Place = style(12f, 400, 16f)
    val Title = style(16.5f, 600, 22f)
    val RowTitle = style(15f, 600, 20f)
    val Body = style(13.5f, 400, 19f)
    val Meta = style(12f, 500, 17f)
}

private const val Margin = 14f
private const val Pad = 12f
private const val Gap = 12f
private const val Tau = (2 * PI).toFloat()

// Measured with the real text, so each pencil rule is as long as the line written on it. Lengths
// are in dp; [density] measures the text in pixels.
internal fun layoutUnderDrawing(
    posts: List<UnderDrawingPost>,
    width: Float,
    top: Float,
    measurer: TextMeasurer,
    density: Density,
    outline: (PostArt, Float, Float) -> ArtOutline,
): SketchLayout {
    val px = density.density
    val cw = width - 2 * Margin
    fun measure(text: String, style: TextStyle, maxW: Float, maxLines: Int) =
        measurer.measure(
            text,
            style,
            overflow = TextOverflow.Ellipsis,
            maxLines = maxLines,
            constraints = Constraints(maxWidth = (maxW * px).toInt().coerceAtLeast(1)),
            density = density,
        )
    val cards = ArrayList<SketchCard>(posts.size)
    var y = top + 10f
    posts.forEachIndexed { i, p ->
        val r = SketchRandom(100 + i * 17)
        val lines = ArrayList<SketchText>()
        fun add(
            block: TextLayoutResult,
            role: TextRole,
            x: Float,
            ty: Float,
            t0: Float,
            t1: Float,
            dt: Float = 0f,
        ): Float {
            var at = ty
            for (k in 0 until block.lineCount) {
                val lh = (block.getLineBottom(k) - block.getLineTop(k)) / px
                val lw = ceil((block.getLineRight(k) - block.getLineLeft(k)) / px) + 3f
                lines += SketchText(block, k, role, x, at, lw, lh, t0 + dt * k, t1 + dt * k)
                at += lh
            }
            return at
        }
        val photoX: Float
        val photoY: Float
        val photoW: Float
        val photoH: Float
        val avX: Float
        val avY: Float
        val avR: Float
        val h: Float
        if (p.kind == PostKind.Hero) {
            avX = Margin + Pad + 16f
            avY = y + Pad + 16f
            avR = 16f
            val nx = Margin + Pad + 42f
            add(measure(p.name, SketchFonts.Name, cw, 1), TextRole.Ink, nx, y + Pad - 1f, 0f, .55f)
            add(
                measure(p.place, SketchFonts.Place, cw, 1),
                TextRole.Muted,
                nx,
                y + Pad + 16f,
                .18f,
                .7f,
            )
            photoX = Margin + Pad
            photoY = y + Pad + 42f
            photoW = cw - 2 * Pad
            photoH = (photoW * .46f).roundToInt().toFloat()
            var ty = photoY + photoH + 10f
            ty =
                add(
                    measure(p.title, SketchFonts.Title, photoW, 2),
                    TextRole.Ink,
                    photoX,
                    ty,
                    .3f,
                    1.05f,
                    .45f,
                )
            ty += 2f
            p.body?.let {
                ty =
                    add(
                        measure(it, SketchFonts.Body, photoW, 3),
                        TextRole.Body,
                        photoX,
                        ty,
                        .75f,
                        1.35f,
                        .36f,
                    )
            }
            ty += 5f
            ty =
                add(
                    measure(p.meta, SketchFonts.Meta, photoW, 1),
                    TextRole.Muted,
                    photoX,
                    ty,
                    1.3f,
                    1.85f,
                )
            h = ty + Pad - y
        } else {
            photoX = Margin + Pad
            photoY = y + Pad
            photoW = 88f
            photoH = 88f
            val tx = photoX + photoW + 12f
            val tw = cw - Pad - (tx - Margin)
            avX = tx + 9f
            avY = y + Pad + 9f
            avR = 9f
            add(
                measure("${p.name} · ${p.place}", SketchFonts.Place, tw - 24f, 1),
                TextRole.Muted,
                tx + 24f,
                y + Pad + 1f,
                0f,
                .6f,
            )
            var ty = y + Pad + 24f
            ty =
                add(
                    measure(p.title, SketchFonts.RowTitle, tw, 2),
                    TextRole.Ink,
                    tx,
                    ty,
                    .25f,
                    .95f,
                    .45f,
                )
            ty += 5f
            ty = add(measure(p.meta, SketchFonts.Meta, tw, 1), TextRole.Muted, tx, ty, 1.0f, 1.55f)
            h = max(photoH, ty - y - Pad) + 2 * Pad
        }
        val strokes = ArrayList<SketchStroke>()
        val morph = ArrayList<Pair<SketchStroke, Float>>()
        val x0 = Margin
        val x1 = Margin + cw
        val y0 = y
        val y1 = y + h
        val edges =
            listOf(
                sketchLine(r, x0, y0, x1, y0, 7f),
                sketchLine(r, x1, y0, x1, y1, 7f),
                sketchLine(r, x1, y1, x0, y1, 7f),
                sketchLine(r, x0, y1, x0, y0, 7f),
            )
        val ring = sketchCircle(r, avX, avY, avR)
        strokes += edges
        strokes += ring
        edges.forEach { morph += it to CardRadius }
        morph += ring to 0f
        lines.forEachIndexed { k, ln ->
            val yb = ln.y + ln.h * .8f
            val len = ln.w * (.9f + r.next() * .12f)
            ln.rule = sketchLine(r, ln.x + 1f, yb, ln.x + len, yb, 3f)
            strokes += ln.rule
            if (ln.h >= 20f && k > 1 && ln.t0 < 1.3f) {
                val ya = ln.y + ln.h * .28f
                strokes +=
                    sketchLine(r, ln.x + 1f, ya, ln.x + len * (.7f + r.next() * .2f), ya, 3f, .4f)
            }
        }
        val photoRadius = if (p.kind == PostKind.Hero) 10f else 9f
        val box =
            listOf(
                sketchLine(r, photoX, photoY, photoX + photoW, photoY, 5f),
                sketchLine(r, photoX + photoW, photoY, photoX + photoW, photoY + photoH, 5f),
                sketchLine(r, photoX + photoW, photoY + photoH, photoX, photoY + photoH, 5f),
                sketchLine(r, photoX, photoY + photoH, photoX, photoY, 5f),
            )
        strokes += box
        box.forEach { morph += it to photoRadius }
        val art = outline(p.art, photoW, photoH)
        for (c in art.contours) {
            strokes +=
                when (c) {
                    is Contour.Circle -> sketchCircle(r, photoX + c.cx, photoY + c.cy, c.r)
                    is Contour.Poly -> {
                        val pts = FloatArray(c.points.size)
                        for (j in 0 until c.points.size / 2) {
                            pts[2 * j] =
                                (photoX + c.points[2 * j]).coerceIn(
                                    photoX - 2f,
                                    photoX + photoW + 2f,
                                )
                            pts[2 * j + 1] =
                                (photoY + c.points[2 * j + 1]).coerceIn(
                                    photoY - 2f,
                                    photoY + photoH + 2f,
                                )
                        }
                        sketchPoly(r, pts, .45f)
                    }
                }
        }
        val hatch = ArrayList<SketchStroke>()
        for (k in 0 until 14) {
            val d = 7f + k * 5f
            if (d > min(photoW, photoH) * .85f) break
            hatch +=
                sketchLine(
                    r,
                    photoX + 3f,
                    photoY + photoH - d,
                    photoX + d,
                    photoY + photoH - 3f,
                    1.5f,
                    .3f,
                )
        }
        cards +=
            SketchCard(
                index = i,
                post = p,
                x = Margin,
                y = y,
                w = cw,
                h = h,
                lines = lines,
                strokes = strokes,
                morph = morph,
                hatch = hatch,
                photoX = photoX,
                photoY = photoY,
                photoW = photoW,
                photoH = photoH,
                photoRadius = photoRadius,
                avatarX = avX,
                avatarY = avY,
                avatarR = avR,
                blobs = blobs(i, p.kind, photoW, photoH, art.seedX, art.seedY),
            )
        y += h + Gap
    }
    return SketchLayout(width, top, cards, y, px)
}

// Each blob starts later the further it lies from the seed, so the wet front spreads evenly.
private fun blobs(
    i: Int,
    kind: PostKind,
    w: Float,
    h: Float,
    sx: Float,
    sy: Float,
): List<SketchBlob> {
    val sp = if (kind == PostKind.Hero) 26f else 17f
    val r = SketchRandom(300 + i)
    val xs = ArrayList<Float>()
    val ys = ArrayList<Float>()
    val vs = ArrayList<Int>()
    val rs = ArrayList<Float>()
    val ds = ArrayList<Float>()
    var dmax = 0f
    var gy = -sp / 2
    while (gy < h + sp) {
        var gx = -sp / 2
        while (gx < w + sp) {
            val bx = gx + (r.next() - .5f) * sp * .5f
            val by = gy + (r.next() - .5f) * sp * .5f
            val d = hypot(bx - sx, by - sy)
            dmax = max(dmax, d)
            xs += bx
            ys += by
            vs += (r.next() * 3).toInt()
            ds += d
            rs += sp * (1.08f + r.next() * .2f)
            gx += sp
        }
        gy += sp
    }
    return xs.indices.map { k ->
        SketchBlob(xs[k], ys[k], vs[k], rs[k], ds[k] / dmax * .66f + (r.next() - .5f) * .05f)
    }
}

internal const val CardRadius = 14f
