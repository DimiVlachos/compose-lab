package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val Minus = "−"

internal fun signedDb(db: Int): String =
    when {
        db > 0 -> "+$db"
        db < 0 -> "$Minus${-db}"
        else -> "0"
    }

internal class GlassesLabels(
    measurer: TextMeasurer,
    bands: List<String>,
    slot: Float,
    density: Float,
) {
    private val level = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold)
    private val name = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium)

    val levels: List<TextLayoutResult> =
        measurer.fit(List(2 * MostDb + 1) { signedDb(it - MostDb) }, level, slot * density)
    val bands: List<TextLayoutResult> =
        measurer.fit(bands, name, slot * density, rise = (NameBaseline - LevelBaseline) * density)

    fun level(db: Int): TextLayoutResult = levels[db.coerceIn(-MostDb, MostDb) + MostDb]
}

private val MostDb = MaxDb.toInt()
private const val LevelBaseline = 10
private const val NameBaseline = 26
private const val SmallestSp = 4f

// The largest size, up to the design's, at which every text of a row fits, so that large text
// neither clips nor runs into its neighbours.
internal fun TextMeasurer.fit(
    texts: List<String>,
    style: TextStyle,
    width: Float,
    rise: Float = Float.MAX_VALUE,
): List<TextLayoutResult> {
    var size = style.fontSize
    while (true) {
        val laid = texts.map { measure(it, style.copy(fontSize = size)) }
        val fits = laid.all { it.size.width <= width && it.firstBaseline <= rise }
        if (fits || size.value <= SmallestSp) return laid
        size *= .95f
    }
}

private const val HalfRing = 24
private const val Ring = 32
private const val Stream = 44

// Past this many the stream's triangles are drawn in turns: their indices are 16 bits long.
private const val ManyVertices = 40_000

// The prototype's own drawing, in dp. Its meshes and arrays are reused from frame to frame.
internal class GlassesPainter(private val state: GlassesState) {
    private val arcCos = FloatArray(HalfRing + 1) { cos(it.toFloat() / HalfRing * PI.toFloat()) }
    private val arcSin = FloatArray(HalfRing + 1) { sin(it.toFloat() / HalfRing * PI.toFloat()) }
    private val ringCos = FloatArray(Ring) { cos(it.toFloat() / Ring * TAU) }
    private val ringSin = FloatArray(Ring) { sin(it.toFloat() / Ring * TAU) }
    private val sx = FloatArray(Stream + 1)
    private val sy = FloatArray(Stream + 1)
    private val nx = FloatArray(Stream + 1)
    private val ny = FloatArray(Stream + 1)
    private val sw = FloatArray(Stream + 1)
    private val st = FloatArray(Stream + 1)
    private val curve = StreamCurve()
    private val ink = InkMesh()
    private val water = WaterMesh(HalfRing + 3)

    private val scenePaint = Paint().apply { blendMode = BlendMode.Src }
    private val imagePaint = Paint()
    private val inkPaint = Paint().apply { color = Color.White }

    private var art: GlassesArt? = null
    private var waterPaints: List<Paint> = emptyList()
    private var flow: FlowTint? = null
    private var flowTop = 0f
    private var flowBottom = 0f

    // In ms, as the prototype's clock is.
    private var now = 0f

    fun DrawScope.paint(layout: GlassesLayout, baked: GlassesArt, labels: GlassesLabels) {
        take(baked, layout)
        now = state.time * 1000
        ink.pixel = 1 / density
        drawIntoCanvas { canvas ->
            canvas.save()
            canvas.scale(density, density)
            // The scene hides all that is under it: nothing need be blended.
            canvas.drawImage(baked.scene, 0f, 0f, layout.width, layout.height, scenePaint)
            for (g in state.glasses) drawGlass(canvas, layout, baked, g)
            for (s in state.streams) {
                drawStream(layout, baked, s)
                if (ink.vertices > ManyVertices) ink.draw(canvas, inkPaint)
            }
            ink.draw(canvas, inkPaint)
            canvas.restore()
        }
        drawLabels(layout, baked, labels)
    }

    private fun take(baked: GlassesArt, layout: GlassesLayout) {
        if (baked !== art) {
            art = baked
            waterPaints =
                baked.glasses.map { sprite ->
                    Paint().apply {
                        color = Color.White
                        shader = smoothShader(sprite.full)
                    }
                }
            flow = null
        }
        val top = layout.rimY - 46
        val bottom = layout.rimY + layout.bowlHeight
        if (flow == null || top != flowTop || bottom != flowBottom) {
            flowTop = top
            flowBottom = bottom
            flow = FlowTint(top, bottom, baked.flow)
        }
    }

    private fun Canvas.drawImage(
        image: ImageBitmap,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        paint: Paint,
        rows: Int = image.height,
    ) {
        save()
        translate(x, y)
        scale(width / image.width, height / image.height)
        val size = IntSize(image.width, rows)
        drawImageRect(image, IntOffset.Zero, size, IntOffset.Zero, size, paint)
        restore()
    }

    private fun drawGlass(c: Canvas, l: GlassesLayout, art: GlassesArt, g: Glass) {
        val colors = art.colors
        val sprite = art.glasses[g.index]
        // The art of another stage is stretched to this one until its own is baked.
        val w = sprite.width * l.spriteWidth / art.layout.spriteWidth
        val h = sprite.height * l.spriteHeight / art.layout.spriteHeight
        val cx = l.centre(g.index)
        val y = l.levelY(g.level)
        val rw = l.glassRadius(y) - 1.1f
        val ry = rw * GlassDepth
        val env = if (state.reducedMotion) 0f else g.env
        val left = -(l.radius + 5)
        val top = -SpriteTop
        val shake = env * .5f * sin(now * .083f + g.index * 1.7f) + g.sing * .35f * sin(now * .11f)
        val wet = 1 - tOf(g.level)

        // Light on the table: longer and brighter with more water, trembling with the band.
        val length = 12 + 62 * wet
        val lean = (cx - l.sunX) * .16f
        c.save()
        c.translate(cx + shake, l.footY + 2)
        c.skew(lean / 40 + g.th * .5f, 0f)
        imagePaint.alpha = tableLightAlpha(colors.dark, g.level, env, g.sing)
        val across = -l.radius * 1.5f * (1 + g.b * .02f)
        c.drawImage(art.caustics, across, 0f, l.radius * 3, length, imagePaint)
        imagePaint.alpha = 1f
        c.restore()

        c.save()
        c.translate(cx, l.footY)
        c.rotate(g.lean * 180 / PI.toFloat())
        c.translate(shake * .6f, l.rimY - l.footY)
        c.drawImage(sprite.empty, left, top, w, h, imagePaint)
        val slope = g.th - g.lean
        val bob = g.b
        val rip = env * .55f + g.sing * 1.1f
        val phase = now * .021f
        fun disp(u: Float): Float =
            slope * u * rw +
                bob * (1 - 2.2f * u * u) * .5f +
                rip * .55f * cos(u * 9 + g.index) * sin(phase)

        // Everything under the front edge of the water is the full glass.
        water.top(0, l.radius + 4, y + disp(1f))
        for (k in 0..HalfRing) {
            water.top(k + 1, arcCos[k] * (rw + 1.4f), y + arcSin[k] * ry + disp(arcCos[k]))
        }
        water.top(HalfRing + 2, -l.radius - 4, y + disp(-1f))
        water.shape(l.bowlHeight + 3, ink.pixel)
        val paint = waterPaints[g.index]
        water.draw(c, paint, left, top, sprite.full.width / w, sprite.full.height / h)

        val rise = y + bob * .2f
        c.save()
        c.translate(0f, rise)
        c.skew(0f, slope)
        c.drawImage(art.surface, -rw, -ry, 2 * rw, 2 * ry, imagePaint)
        c.restore()
        val ripples = (env * .5f + g.sing * .95f).coerceIn(0f, .95f)
        if (ripples > .03f) {
            // Standing ripples: fixed rings that brighten and fade, pinched four ways round the
            // glass when it sings.
            for (ring in 0 until 5) {
                val round = .93f - ring * .165f
                val bright = ripples * state.ringPulse(ring) * (1 - ring * .1f)
                if (bright < .03f) continue
                for (m in 0 until Ring) {
                    val f = m.toFloat() / Ring * TAU
                    val pinch = round * (1 + g.sing * .085f * cos(4 * (f - g.node)))
                    ink.point(ringCos[m] * pinch * rw, ringSin[m] * pinch * ry)
                }
                val colour = colors.ripple.copy(alpha = min(1f, bright))
                ink.ring(0f, rise, .9f, colour, slope = slope, blunt = true)
            }
        }

        for (k in 0..HalfRing) {
            ink.point(arcCos[k] * rw, y + arcSin[k] * ry + disp(arcCos[k]) + 1.5f)
        }
        ink.line(1.6f, colors.waterLineShade)
        for (k in 1 until HalfRing) {
            ink.point(arcCos[k] * rw, y + arcSin[k] * ry + disp(arcCos[k]))
        }
        ink.line(1.1f, colors.waterLine)
        for (k in 0..HalfRing) {
            ink.point(arcCos[k] * rw, y - arcSin[k] * ry + disp(arcCos[k]) * .7f)
        }
        ink.line(.8f, colors.waterLineBack)
        ink.draw(c, inkPaint)

        c.drawImage(sprite.shine, left, top, w, h, imagePaint, sprite.shineRows)
        if (g.sing > .02f) {
            val mouth = l.glassRadius(0f) - .5f
            fun glow(width: Float, alpha: Float) {
                ink.oval(mouth, mouth * GlassDepth)
                ink.ring(0f, 0f, width, colors.singGlow.copy(alpha = alpha * clamp01(g.sing)))
            }
            glow(6f, .14f)
            glow(3f, .3f)
            glow(1.6f, .9f)
            ink.draw(c, inkPaint)
        }
        c.restore()
    }

    private fun drawStream(l: GlassesLayout, art: GlassesArt, s: WaterStream) {
        if (s.head - s.tail < .01f) return
        val colors = art.colors
        streamGeometry(l, s, curve)
        var top = Float.MAX_VALUE
        for (k in 0..Stream) {
            st[k] = lerp(s.tail, s.head, k.toFloat() / Stream)
            sx[k] = curve.x(st[k])
            sy[k] = curve.y(st[k])
            top = min(top, sy[k])
        }
        for (k in 0..Stream) {
            val a = max(0, k - 1)
            val b = min(Stream, k + 1)
            val dx = sx[b] - sx[a]
            val dy = sy[b] - sy[a]
            val d = hypot(dx, dy).let { if (it == 0f) 1f else it }
            val t = st[k]
            nx[k] = -dy / d
            ny[k] = dx / d
            // Water speeds up as it falls, so the same flow gets thinner, then starts to bead.
            val fall = if (t > .5f) smooth(0f, 150f, sy[k] - top) else 0f
            val thin = (20 / (20 + sy[k] - top)).pow(if (t > .5f) .56f else .24f)
            val bead =
                1 +
                    (.07f + .3f * fall) * sin(t * (26 + 14 * fall) - now * .017f + s.seed) +
                    .1f * sin(t * 11 - now * .009f + s.seed * 2)
            val atHead = if (s.head >= .999f) 1f else sqrt(clamp01((1 - k.toFloat() / Stream) * 6))
            val atTail = if (s.tail <= .001f) 1f else sqrt(clamp01(k.toFloat() / Stream * 6))
            sw[k] = max(.35f, s.width * .92f * thin * bead) * atHead * atTail
        }
        for (k in 0..Stream) ink.point(sx[k], sy[k], nx[k], ny[k], sw[k])
        ink.band(checkNotNull(flow))
        // Light catches the stream in short pieces that travel with the water; the far side shows a
        // broken shadow.
        for (m in 0 until 9) {
            val u = ((m + .5f * sin(m * 7.3f + s.seed)) / 9 + now * .00042f).mod(1f)
            val a = (u * Stream).roundToInt()
            val pieces = 2 + (m * 5 + s.seed.roundToInt()) % 4
            val b = min(Stream, a + pieces)
            if (b - a < 2) continue
            val lit = m % 3 != 2
            val offset = if (lit) -.42f else .62f
            val thick = if (lit) .26f else .2f
            for (k in a..b) {
                val e = if (k == a || k == b) 0f else sin(PI.toFloat() * (k - a) / (b - a)) * thick
                val off = sw[k] * offset
                ink.point(sx[k] + nx[k] * off, sy[k] + ny[k] * off, nx[k], ny[k], sw[k] * e)
            }
            ink.band(if (lit) colors.streamLight else colors.streamShade)
        }
        s.to?.let { drawSplash(l, art, s, it) }
    }

    private fun drawSplash(l: GlassesLayout, art: GlassesArt, s: WaterStream, into: Glass) {
        val colors = art.colors
        val k = smooth(.94f, 1f, s.head) * (1 - smooth(.9f, 1f, s.tail))
        if (k < .02f) return
        val cx = l.centre(into.index)
        val level = l.levelY(into.level)
        val y = l.rimY + level
        val r = l.glassRadius(level) - 2
        val big = (s.width / 4).coerceIn(.5f, 1.1f)
        for (m in 0 until 3) {
            val u = (now * .0013f + m / 3f + s.seed).mod(1f)
            val alpha = k * (1 - u) * smooth(0f, .15f, u) * .85f
            val rx = max(1f, r * u)
            val ry = max(.3f, r * u * GlassDepth)
            ink.oval(rx, ry)
            ink.ring(cx, y, 1f, colors.splashRing.copy(alpha = alpha), flat = ry / rx)
        }
        ink.disc(cx, y, 4.5f * big, 1.5f * big, colors.splashPool.copy(alpha = .7f * k))
        for (m in 0 until 7) {
            val u = (now * .0021f + m * .377f + s.seed).mod(1f)
            val side = (if (m % 2 == 1) 1 else -1) * (.35f + .65f * ((m * .618f) % 1))
            val x = cx + side * r * .62f * u
            val rise = (9 + 8 * ((m * .37f) % 1)) * big * 4 * u * (1 - u)
            val size = (.7f + .6f * ((m * .29f) % 1)) * (1 - .3f * u)
            val colour = if (m % 3 != 0) colors.drop else colors.dropTint
            val seen = colour.copy(alpha = colour.alpha * k * (1 - u * u))
            ink.disc(x, y - rise, size, size, seen)
        }
    }

    private fun DrawScope.drawLabels(
        l: GlassesLayout,
        art: GlassesArt,
        labels: GlassesLabels,
    ) {
        val colors = art.colors
        fun centred(text: TextLayoutResult, x: Float, baseline: Float) =
            Offset(x * density - text.size.width / 2f, baseline * density - text.firstBaseline)
        for (g in state.glasses) {
            val cx = l.centre(g.index)
            val db = g.level.roundToInt()
            val level = labels.level(db)
            drawText(
                level,
                colors.ink,
                centred(level, cx - if (db != 0) 2 else 0, l.labelY + LevelBaseline),
            )
            if (g.grip > 0f) {
                drawRoundRect(
                    colors.ink.copy(alpha = g.grip),
                    Offset((cx - 9) * density, (l.labelY + 32) * density),
                    Size(18 * density, 2.5f * density),
                    CornerRadius(1.2f * density),
                )
            }
            val name = labels.bands[g.index]
            drawText(name, colors.sub, centred(name, cx, l.labelY + NameBaseline))
        }
    }
}
