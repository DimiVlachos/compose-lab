package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleGeometry.Companion.FREE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleGeometry.Companion.M0
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleGeometry.Companion.XFADE_START
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleGeometry.Companion.lerp
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.GLINT_SECONDS
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.ease
import dev.dimvlachos.lab.core.presentation.ui.ShipBottleColors
import dev.dimvlachos.lab.core.presentation.ui.ShipRandom
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ShipBottleLabels(
    val saltTitle: TextLayoutResult,
    val saltTime: TextLayoutResult,
    val capeTitle: TextLayoutResult,
    val capeTime: TextLayoutResult,
    val pull: TextLayoutResult,
)

private class Bottle(
    val back: ImageBitmap,
    val front: ImageBitmap,
    val mask: ImageBitmap,
    val rect: Rect,
)

private enum class Sails {
    None,
    Pages,
    Fill,
}

// Every length is in dp; the caller scales the canvas by its density, as the prototype draws in
// CSS pixels.
internal class ShipBottlePainter {
    private var layoutKey: ShipBottleGeometry? = null
    private var layoutStamp = 0
    private var colorsKey: ShipBottleColors? = null
    private var scaleKey = 0f
    private var b1: Bottle? = null
    private var b2: Bottle? = null
    private var fillMinis: List<ImageBitmap> = emptyList()
    private var pages: List<ImageBitmap> = emptyList()
    private var pageBrushes: List<ShaderBrush> = emptyList()
    private var minis: List<ImageBitmap> = emptyList()
    private var pagesKey: Any? = null
    private val hull = Path()
    private val keel = Path()
    private val path = Path()
    private val glintPaint = Paint()

    init {
        hull.moveTo(-30f, 0f)
        hull.lineTo(28f, -1.5f)
        hull.lineTo(30f, -3f)
        hull.lineTo(29f, 4f)
        hull.quadraticTo(20f, 9.5f, 0f, 9.5f)
        hull.quadraticTo(-22f, 9.5f, -30f, 0f)
        hull.close()
        keel.moveTo(-26f, 5.2f)
        keel.quadraticTo(-14f, 9.5f, 0f, 9.5f)
        keel.quadraticTo(20f, 9.5f, 28.6f, 5.5f)
        keel.lineTo(28.4f, 7f)
        keel.quadraticTo(20f, 11f, 0f, 11f)
        keel.quadraticTo(-16f, 11f, -26f, 5.2f)
        keel.close()
    }

    val ready: Boolean
        get() = pages.size == 3 && b2 != null

    fun prepare(g: ShipBottleGeometry, colors: ShipBottleColors, scale: Float) {
        if (g === layoutKey && g.stamp == layoutStamp && colors === colorsKey && scale == scaleKey)
            return
        layoutKey = g
        layoutStamp = g.stamp
        colorsKey = colors
        scaleKey = scale
        b1 = buildBottle(g, g.b1, g.ay1, g.plank1, colors, scale)
        b2 = buildBottle(g, g.b2, g.ay, g.plankTop, colors, scale)
        fillMinis = fakePages(g, colors, scale)
        pagesKey = null
    }

    // The article's three pages, at the reader's size; the sails are small copies of them, always
    // light paper, so in the dark theme each page is inverted and warmed.
    fun setPages(
        pages: List<ImageBitmap>,
        g: ShipBottleGeometry,
        colors: ShipBottleColors,
        dark: Boolean,
    ) {
        if (pages === pagesKey) return
        pagesKey = pages
        this.pages = pages
        pageBrushes = pages.map { ShaderBrush(ImageShader(it)) }
        val w = 120
        val h = max(1, (w / (g.readerW / g.readerH)).roundToInt())
        minis = pages.map { page ->
            // On Android the captured page is a hardware bitmap, and drawing one into the
            // minis' software canvas throws; the JVM tests' Skia bitmaps never are, so they
            // can't catch it.
            val source = page.drawableInSoftware()
            bitmap(w, h, 1f) {
                val filter = if (dark) ColorFilter.colorMatrix(InvertHue) else null
                imageInto(source, Rect(0f, 0f, w.toFloat(), h.toFloat()), colorFilter = filter)
                drawRect(colors.sailTint, blendMode = BlendMode.Multiply)
            }
        }
    }

    fun DrawScope.drawScene(
        state: ShipBottleState,
        g: ShipBottleGeometry,
        colors: ShipBottleColors,
        labels: ShipBottleLabels,
    ) {
        val first = b1 ?: return
        val second = b2 ?: return
        val t = state.t
        val k = g.k
        image(first.back, first.rect)
        val p1 = ShipPose(g.b1 + 75f * k, g.ay1 + .5f * k, g.smallScale, 0f)
        drawRig(g, colors, p1, 1f, Sails.Fill, free = false, paperMix = 1f, rigA = 1f)
        drawHull(colors, p1, 1f)
        image(first.front, first.rect)
        drawCork(colors, g.b1 + 3f * k, g.ay1, k)
        drawLabel(g, colors, g.b1, g.plank1, 1f, labels.saltTitle, labels.saltTime)

        image(second.back, second.rect)
        val paperMix = g.paperMix(t)
        val rigA = g.rigAlpha(t)
        val p = g.pose(t)
        val hullA = g.hullAlpha(t)
        val showShip = t > XFADE_START && t < TE + 1f && pages.size == 3
        if (showShip && t > M0) {
            val free = t < FREE
            if (hullA > 0f) {
                drawRig(
                    g,
                    colors,
                    p,
                    hullA,
                    if (free) Sails.None else Sails.Pages,
                    free,
                    paperMix,
                    rigA,
                )
                drawHull(colors, p, hullA)
            }
            if (free) drawPages(g, colors, t)
        } else if (showShip) drawPages(g, colors, t)
        image(second.front, second.rect)
        drawThread(state, g, colors, p, labels.pull)
        val cork = g.corkAt(t)
        drawCork(colors, cork.x, cork.y, k)
        drawLabel(g, colors, g.b2, g.plankTop, g.labelAlpha(t), labels.capeTitle, labels.capeTime)
        drawGlint(second, g.glint(t))
        drawGlint(second, (state.simNow - state.glintAt) / GLINT_SECONDS)
    }

    private fun DrawScope.drawHull(colors: ShipBottleColors, p: ShipPose, alpha: Float) {
        withTransform(
            {
                translate(p.x, p.y)
                scale(p.s, p.s, Offset.Zero)
            },
        ) {
            drawPath(hull, colors.hull, alpha)
            drawPath(keel, colors.keel, alpha)
            drawLine(
                colors.stripe,
                Offset(-28.5f, 1.8f),
                Offset(28.6f, .6f),
                1.1f,
                alpha = alpha,
            )
            for (i in -16..16 step 8) drawCircle(
                colors.port,
                .9f,
                Offset(i.toFloat(), 3.6f),
                alpha,
            )
            drawLine(
                colors.spar,
                Offset(-29f, -.5f),
                Offset(-41f, -4f),
                1.2f,
                StrokeCap.Round,
                alpha = alpha,
            )
        }
    }

    private fun DrawScope.drawRig(
        g: ShipBottleGeometry,
        colors: ShipBottleColors,
        p: ShipPose,
        alpha: Float,
        sails: Sails,
        free: Boolean,
        paperMix: Float,
        rigA: Float,
    ) {
        val masts = g.model.masts
        val a = p.fold * ShipModel.FOLD_RAD
        val s = p.s
        val line = colors.rigLine
        // The jib from the fore masthead to the bowsprit, flattening with the fold.
        val ft = g.mastPoint(p, 0, masts[0].length * .96f * alpha)
        val fl = g.mastPoint(p, 0, 7f)
        val bt = g.bowsprit(p)
        path.reset()
        path.moveTo(bt.x, bt.y)
        path.lineTo(ft.x, ft.y)
        path.lineTo(fl.x, fl.y)
        path.close()
        drawPath(path, colors.sailPaper, alpha)
        val rigWidth = max(.6f, .35f * s)
        drawPath(path, line, alpha * .5f, Stroke(rigWidth, cap = StrokeCap.Round))
        val mt = g.mastPoint(p, 1, masts[1].length * alpha)
        val stern = g.shipPoint(p, 29f, -2f)
        drawLine(line, mt, stern, rigWidth, StrokeCap.Round, alpha = alpha * .5f)
        drawLine(line, mt, ft, rigWidth, StrokeCap.Round, alpha = alpha * .5f)
        for (mi in intArrayOf(0, 2, 1)) {
            val m = masts[mi]
            val base = g.shipPoint(p, m.x, 0f)
            val top = g.mastPoint(p, mi, m.length * alpha)
            drawLine(colors.spar, base, top, max(1f, 1.3f * s), StrokeCap.Round, alpha = alpha)
            if (free || sails == Sails.None) continue
            val sw = m.width * (1f - .82f * p.fold)
            val h = g.sailH[mi]
            val pi = ShipModel.pageToMast.indexOf(mi)
            val mix = if (sails == Sails.Fill) 1f else paperMix
            withTransform(
                {
                    translate(base.x, base.y)
                    rotateRad(a, Offset.Zero)
                },
            ) {
                val r = Rect(-sw * s / 2f, (-5f - h) * s, sw * s / 2f, -5f * s)
                if (mix < 1f && pages.size == 3) image(pages[pi], r, alpha)
                if (mix > 0f) {
                    val small =
                        if (sails == Sails.Fill) fillMinis.getOrNull(pi) else minis.getOrNull(pi)
                    if (small != null) image(small, r, alpha * mix)
                }
                val detail = alpha * rigA
                drawRect(
                    Brush.horizontalGradient(
                        0f to colors.sailShade.copy(alpha = .22f),
                        .35f to Color.Transparent,
                        .7f to colors.glint.copy(alpha = .18f),
                        1f to colors.sailShade.copy(alpha = .2f),
                        startX = r.left,
                        endX = r.right,
                    ),
                    r.topLeft,
                    r.size,
                    detail,
                )
                drawRect(line, r.topLeft, r.size, detail * .45f, Stroke(max(.5f, .25f * s)))
                val yard = max(.8f, .8f * s)
                drawLine(
                    colors.spar,
                    Offset(r.left - .8f * s, r.top),
                    Offset(r.right + .8f * s, r.top),
                    yard,
                    alpha = detail,
                )
                drawLine(
                    colors.spar,
                    Offset(r.left - .5f * s, r.bottom),
                    Offset(r.right + .5f * s, r.bottom),
                    yard,
                    alpha = detail,
                )
                if (mi == 1) {
                    path.reset()
                    path.moveTo(0f, -m.length * s)
                    path.lineTo(7f * s, -m.length * s + 1.5f * s)
                    path.lineTo(0f, -m.length * s + 3f * s)
                    path.close()
                    drawPath(path, colors.pennant, detail)
                }
            }
        }
    }

    private fun DrawScope.drawPages(g: ShipBottleGeometry, colors: ShipBottleColors, t: Float) {
        if (pages.size != 3) return
        for (pi in intArrayOf(2, 1, 0)) {
            val alpha = g.pageAlpha(pi, t)
            if (alpha <= 0f) continue
            val m = g.pageProgress(pi, t)
            val r = g.pageRect(pi, t)
            val rr = g.pageRadius(pi, t)
            val shadow = g.pageShadow(pi, t)
            if (shadow > 0f) {
                drawRoundRect(
                    colors.pageShadow,
                    Offset(r.left + 2f, r.top + 4f + 6f * (1f - m)),
                    r.size,
                    CornerRadius(rr),
                    alpha = alpha * shadow,
                )
            }
            val page = pages[pi]
            val sx = r.width / page.width
            val sy = r.height / page.height
            withTransform(
                {
                    translate(r.left, r.top)
                    scale(sx, sy, Offset.Zero)
                },
            ) {
                drawRoundRect(
                    pageBrushes[pi],
                    size = Size(page.width.toFloat(), page.height.toFloat()),
                    cornerRadius = CornerRadius(rr / sx, rr / sy),
                    alpha = alpha,
                )
            }
            drawRoundRect(
                colors.pageEdge,
                Offset(r.left + .5f, r.top + .5f),
                Size(r.width - 1f, r.height - 1f),
                CornerRadius(max(0f, rr - .5f)),
                alpha = alpha,
                style = Stroke(1f),
            )
        }
    }

    private fun DrawScope.drawThread(
        state: ShipBottleState,
        g: ShipBottleGeometry,
        colors: ShipBottleColors,
        p: ShipPose,
        pull: TextLayoutResult,
    ) {
        val t = state.t
        val a = g.threadAlpha(t)
        if (a <= 0f) return
        val k = g.k
        val now = state.simNow
        val bt = g.bowsprit(p)
        val tp = g.tagAt(t, p, now)
        val stroke = Stroke(.9f, cap = StrokeCap.Round)
        path.reset()
        for (i in g.model.masts.indices) {
            val top = g.mastPoint(p, i, g.model.masts[i].length)
            path.moveTo(top.x, top.y)
            path.lineTo(bt.x, bt.y)
        }
        val c = g.threadControl(t, p, tp)
        path.moveTo(bt.x, bt.y)
        path.quadraticTo(c.x, c.y, tp.x, tp.y - 3f * k)
        drawPath(path, colors.thread, a, stroke)
        val pulse = state.hintAlpha * (.5f + .5f * sin(now * 1000f / 260f))
        withTransform(
            {
                translate(tp.x, tp.y)
                rotateRad(.18f + sin(now * 1000f / 700f) * .04f, Offset.Zero)
            },
        ) {
            val w = 13f * k
            val h = 19f * k
            if (pulse > 0f) drawCircle(colors.accent, 16f * k, Offset(0f, h / 2f), a * .25f * pulse)
            path.reset()
            path.moveTo(-w / 2f, 2.5f * k)
            path.lineTo(0f, -2f * k)
            path.lineTo(w / 2f, 2.5f * k)
            path.lineTo(w / 2f, h)
            path.lineTo(-w / 2f, h)
            path.close()
            drawPath(path, colors.tag, a)
            drawPath(path, colors.tagEdge, a * .4f, Stroke(.7f))
            drawCircle(colors.eyelet, 1.6f * k, Offset(0f, 1.6f * k), a)
            drawText(
                pull,
                colors.tagInk,
                Offset(-pull.size.width / 2f, 12f * k - pull.firstBaseline),
                alpha = a,
            )
        }
    }

    private fun DrawScope.drawCork(colors: ShipBottleColors, x: Float, y: Float, k: Float) {
        translate(x, y) {
            val l = 12f * k
            val h = 15.5f * k
            path.reset()
            path.moveTo(-l / 2f, -h / 2f + .8f * k)
            path.lineTo(l / 2f, -h / 2f)
            path.lineTo(l / 2f, h / 2f)
            path.lineTo(-l / 2f, h / 2f - .8f * k)
            path.close()
            drawPath(path, colors.cork)
            drawRect(
                colors.corkGrain.copy(alpha = .35f),
                Offset(-l / 2f, h / 6f),
                Size(l, h / 3f),
            )
            val ry = h / 2f - .8f * k
            drawOval(colors.corkEnd, Offset(-l / 2f - 1.6f * k, -ry), Size(3.2f * k, ry * 2f))
            for (i in 0 until 5) {
                drawRect(
                    colors.corkGrain.copy(alpha = .5f),
                    Offset(-l / 2f + 2f * k + i * 2f * k, -h / 4f + (i % 2) * 3f * k),
                    Size(1f, 1f),
                )
            }
        }
    }

    // The shelf's caption under each bottle, like a label strip on the plank's lip; in the wide
    // stage's narrow column the time goes on a line of its own.
    private fun DrawScope.drawLabel(
        g: ShipBottleGeometry,
        colors: ShipBottleColors,
        x0: Float,
        plank: Float,
        alpha: Float,
        title: TextLayoutResult,
        time: TextLayoutResult,
    ) {
        if (alpha <= 0f) return
        val cx = x0 + g.dims.len * .56f
        val baseline = plank + 27f
        val w1 = title.size.width.toFloat()
        val w2 = time.size.width.toFloat()
        val left = g.shelfLeft + 12f
        val right = g.shelfLeft + g.shelfWidth - 12f
        fun start(w: Float) = (cx - w / 2f).coerceIn(left, max(left, right - w))
        if (g.wide) {
            drawText(
                title,
                colors.ink,
                Offset(start(w1), baseline - title.firstBaseline),
                alpha = alpha,
            )
            drawText(
                time,
                colors.shelfInk,
                Offset(start(w2), baseline + 14f - time.firstBaseline),
                alpha = alpha,
            )
            return
        }
        val x = start(w1 + w2)
        drawText(title, colors.ink, Offset(x, baseline - title.firstBaseline), alpha = alpha)
        drawText(
            time,
            colors.shelfInk,
            Offset(x + w1, baseline - time.firstBaseline),
            alpha = alpha,
        )
    }

    private fun DrawScope.drawGlint(b: Bottle, t: Float) {
        if (t <= 0f || t >= 1f) return
        val r = b.rect
        glintPaint.alpha = sin(PI.toFloat() * t)
        drawContext.canvas.saveLayer(r, glintPaint)
        val x = r.left + lerp(-.2f, 1.2f, ease(t)) * r.width
        val w = r.width * .12f
        path.reset()
        path.moveTo(x, r.top)
        path.lineTo(x + w, r.top)
        path.lineTo(x + w - r.height * .5f, r.bottom)
        path.lineTo(x - r.height * .5f, r.bottom)
        path.close()
        drawPath(path, Color.White.copy(alpha = .55f))
        image(b.mask, r, blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
    }

    private fun bottlePath(target: Path, x0: Float, ay: Float, k: Float): FloatArray {
        val b = BottleDims(k)
        val l = x0 + b.lip
        val n = l + b.neck
        val s = n + b.shoulder
        val e = s + b.bodyL
        target.reset()
        target.moveTo(x0, ay - b.neckR - 1.5f * k)
        target.lineTo(l, ay - b.neckR - 1.5f * k)
        target.lineTo(l, ay - b.neckR)
        target.lineTo(n, ay - b.neckR)
        target.cubicTo(
            n + b.shoulder * .5f,
            ay - b.neckR,
            n + b.shoulder * .35f,
            ay - b.body,
            s,
            ay - b.body,
        )
        target.lineTo(e, ay - b.body)
        target.arcTo(Rect(e - b.cap, ay - b.body, e + b.cap, ay + b.body), -90f, 180f, false)
        target.lineTo(s, ay + b.body)
        target.cubicTo(
            n + b.shoulder * .35f,
            ay + b.body,
            n + b.shoulder * .5f,
            ay + b.neckR,
            n,
            ay + b.neckR,
        )
        target.lineTo(l, ay + b.neckR)
        target.lineTo(l, ay + b.neckR + 1.5f * k)
        target.lineTo(x0, ay + b.neckR + 1.5f * k)
        target.close()
        return floatArrayOf(n, s, e)
    }

    // Each bottle is cached as two layers so the ship can be drawn between them: back (tint, sea,
    // cradles, shadow) and front (rim, highlights), with its silhouette for the glint.
    private fun buildBottle(
        g: ShipBottleGeometry,
        x0: Float,
        ay: Float,
        pt: Float,
        colors: ShipBottleColors,
        scale: Float,
    ): Bottle {
        val k = g.k
        val b = g.dims
        val pad = 8f
        val rect =
            Rect(
                x0 - pad,
                ay - b.body - pad,
                x0 - pad + b.len + pad * 2f,
                ay + b.body + pad + 10f * k,
            )
        val pw = max(1, (rect.width * scale).roundToInt())
        val ph = max(1, (rect.height * scale).roundToInt())
        val shape = Path()
        val (n, s, e) = bottlePath(shape, x0, ay, k).let { Triple(it[0], it[1], it[2]) }
        fun layer(block: DrawScope.() -> Unit) =
            bitmap(pw, ph, scale) { translate(-rect.left, -rect.top) { block() } }
        val back = layer {
            drawOval(
                colors.bottleShadow,
                Offset(x0 + b.len * .55f - b.len * .48f, pt + 1f - 3.5f * k),
                Size(b.len * .96f, 7f * k),
            )
            for (cx in floatArrayOf(s + 10f * k, e - 4f * k)) {
                val cradle =
                    Path().apply {
                        moveTo(cx - 9f * k, pt)
                        lineTo(cx - 7f * k, ay + b.body * .72f)
                        quadraticTo(cx, ay + b.body + 2f * k, cx + 7f * k, ay + b.body * .72f)
                        lineTo(cx + 9f * k, pt)
                        close()
                    }
                drawPath(cradle, colors.cradle)
                drawRect(
                    colors.cradleSheen.copy(alpha = .25f),
                    Offset(cx - 8f * k, pt - 2f * k),
                    Size(16f * k, 1f),
                )
            }
            drawPath(
                shape,
                Brush.verticalGradient(
                    listOf(colors.glassTop, colors.glassFoot),
                    ay - b.body,
                    ay + b.body,
                ),
            )
            clipPath(shape) {
                val top = ay + 6f * k
                fun wave(x: Float) =
                    top + sin((x - x0) * .21f / k) * 1.2f * k + sin((x - x0) * .07f / k) * 1.4f * k
                val sea = Path()
                sea.moveTo(n, top)
                var x = n
                while (x <= e + b.cap) {
                    sea.lineTo(x, wave(x))
                    x += 3f
                }
                sea.lineTo(e + b.cap, ay + b.body + 2f)
                sea.lineTo(n, ay + b.body + 2f)
                sea.close()
                drawPath(
                    sea,
                    Brush.verticalGradient(
                        listOf(colors.putty, colors.puttyDeep),
                        top,
                        ay + b.body,
                    ),
                )
                val r = ShipRandom(x0.roundToInt() + 3L)
                repeat(26) {
                    val fx = n + r.next() * (e - n + b.cap)
                    val fy = wave(fx) - .4f
                    drawRect(
                        colors.glint.copy(alpha = .55f),
                        Offset(fx, fy),
                        Size(1.6f + r.next() * 2.4f, 1f),
                    )
                }
                drawPath(shape, colors.glassEdge, style = Stroke(5f * k))
            }
        }
        val front = layer {
            drawPath(shape, colors.rim, style = Stroke(1.4f * k))
            drawPath(shape, colors.glint.copy(alpha = .5f), style = Stroke(.8f * k))
            fun streak(x1: Float, y: Float, x2: Float, alpha: Float, width: Float) =
                drawLine(
                    colors.glint.copy(alpha = alpha),
                    Offset(x1, y),
                    Offset(x2, y),
                    width,
                    StrokeCap.Round,
                )
            streak(s + 2f * k, ay - b.body * .72f, e - 2f * k, .55f, 3.4f * k)
            streak(s + 10f * k, ay - b.body * .5f, e - 14f * k, .25f, 1.6f * k)
            streak(x0 + 4f * k, ay - b.neckR * .55f, n - 1f * k, .25f, 1.6f * k)
            streak(s + 6f * k, ay + b.body * .82f, e - 6f * k, .2f, 2f * k)
            drawRect(
                colors.lip,
                Offset(x0, ay - b.neckR - 1.5f * k),
                Size(b.lip, (b.neckR + 1.5f * k) * 2f),
            )
        }
        val mask = layer { drawPath(shape, Color.White) }
        return Bottle(back, front, mask, rect)
    }

    // Salt & Smoke's pages: plain paper with a title and ruled lines.
    private fun fakePages(
        g: ShipBottleGeometry,
        colors: ShipBottleColors,
        scale: Float,
    ): List<ImageBitmap> {
        val w = 90f
        val h = w / (g.readerW / g.readerH)
        return List(3) { i ->
            bitmap(max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()), scale) {
                drawRect(colors.fakePaper, Offset.Zero, Size(w, h))
                if (i == 0) {
                    drawRect(colors.fakeTitle, Offset(8f, 10f), Size(w * .55f, 7f))
                    drawRect(colors.fakeTitle, Offset(8f, 20f), Size(w * .7f, 7f))
                }
                var y = if (i == 0) 34 else 12
                while (y < h - 8f) {
                    val lw = (w - 16f) * (if (y % 30 == 0) .6f else 1f)
                    drawRect(
                        colors.fakeLines.copy(alpha = .35f),
                        Offset(8f, y.toFloat()),
                        Size(lw, 2f),
                    )
                    y += 6
                }
            }
        }
    }

    private companion object {
        // CSS invert(1) hue-rotate(180deg): the page's lightness flipped, its hues kept.
        val InvertHue =
            ColorMatrix(
                floatArrayOf(
                    .574f,
                    -1.43f,
                    -.144f,
                    0f,
                    255f,
                    -.426f,
                    -.43f,
                    -.144f,
                    0f,
                    255f,
                    -.426f,
                    -1.43f,
                    .856f,
                    0f,
                    255f,
                    0f,
                    0f,
                    0f,
                    1f,
                    0f,
                ),
            )

        fun bitmap(w: Int, h: Int, scale: Float, block: DrawScope.() -> Unit): ImageBitmap {
            val image = ImageBitmap(w, h)
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                Canvas(image),
                Size(w.toFloat(), h.toFloat()),
            ) {
                scale(scale, scale, Offset.Zero) { block() }
            }
            return image
        }

        fun DrawScope.image(
            image: ImageBitmap,
            r: Rect,
            alpha: Float = 1f,
            blendMode: BlendMode = BlendMode.SrcOver,
        ) = imageInto(image, r, alpha, blendMode = blendMode)

        fun DrawScope.imageInto(
            image: ImageBitmap,
            r: Rect,
            alpha: Float = 1f,
            colorFilter: ColorFilter? = null,
            blendMode: BlendMode = BlendMode.SrcOver,
        ) {
            withTransform(
                {
                    translate(r.left, r.top)
                    scale(r.width / image.width, r.height / image.height, Offset.Zero)
                },
            ) {
                drawImage(image, alpha = alpha, colorFilter = colorFilter, blendMode = blendMode)
            }
        }
    }
}
