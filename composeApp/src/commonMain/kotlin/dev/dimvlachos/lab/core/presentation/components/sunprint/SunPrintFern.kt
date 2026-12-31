package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.mulberry
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// The fern's own units, and the pixels drawn for each.
internal const val FernHeight = 300f
internal const val FernWidth = FernHeight * FernAspect
internal const val FernPerUnit = 2.6f

private const val Seed = 41
private const val Fronds = 20

// Drawn twice from the same leaves: in colour, and as the light each one stops, in blue.
internal fun drawFern(colors: SunPrintColors, dark: Boolean): Pair<ImageBitmap, ByteArray> {
    val wide = ceil((FernWidth + 2 * ArtPad) * FernPerUnit).toInt()
    val high = ceil((FernHeight + 2 * ArtPad) * FernPerUnit).toInt()
    val colour = ImageBitmap(wide, high)
    val density = ImageBitmap(wide, high)
    val g = Canvas(colour)
    val d = Canvas(density)
    d.drawRect(Rect(0f, 0f, wide.toFloat(), high.toFloat()), Paint().apply { color = Color.Black })
    Fern(g, d, colors, dark).draw()
    colour.freeze()
    val pixels = IntArray(wide * high)
    density.readPixels(pixels)
    return colour to ByteArray(wide * high) { pixels[it].toByte() }
}

private class Fern(
    private val colour: Canvas,
    private val density: Canvas,
    private val colors: SunPrintColors,
    private val dark: Boolean,
) {
    private var random = mulberry(Seed)
    private var measuring = true
    private val box = floatArrayOf(1e9f, 1e9f, -1e9f, -1e9f)
    private val fill = Paint()
    private val line =
        Paint().apply {
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Round
        }
    private val light = Paint().apply { blendMode = BlendMode.Plus }
    private val lightLine =
        Paint().apply {
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Round
            blendMode = BlendMode.Plus
        }
    private val path = Path()
    private val spine =
        floatArrayOf(
            14f,
            FernHeight - 14f,
            FernWidth * .30f,
            FernHeight * .80f,
            FernWidth * .66f,
            FernHeight * .56f,
            FernWidth - 24f,
            40f,
        )

    private fun r(): Float = random().toFloat()

    private fun at(t: Float): Offset {
        val u = 1f - t
        val a = u * u * u
        val b = 3 * u * u * t
        val c = 3 * u * t * t
        val e = t * t * t
        return Offset(
            a * spine[0] + b * spine[2] + c * spine[4] + e * spine[6],
            a * spine[1] + b * spine[3] + c * spine[5] + e * spine[7],
        )
    }

    private fun heading(t: Float): Float {
        val a = at(t - .004f)
        val b = at(t + .004f)
        return atan2(b.y - a.y, b.x - a.x)
    }

    fun draw() {
        // Measure the leaves first, then draw them to fill the picture exactly.
        leaves()
        measuring = false
        random = mulberry(Seed)
        box[0] = min(box[0], spine[0])
        box[3] = max(box[3], spine[1])
        val fit = min(FernWidth / (box[2] - box[0] + 8f), FernHeight / (box[3] - box[1] + 8f))
        val ox = (FernWidth - fit * (box[0] + box[2])) / 2f
        val oy = (FernHeight - fit * (box[1] + box[3])) / 2f
        for (canvas in listOf(colour, density)) {
            canvas.translate((ArtPad + ox) * FernPerUnit, (ArtPad + oy) * FernPerUnit)
            canvas.scale(FernPerUnit * fit, FernPerUnit * fit)
        }
        leaves()
        stem()
    }

    private fun leaf(
        x: Float,
        y: Float,
        angle: Float,
        length: Float,
        width: Float,
        hue: Float,
        lit: Float,
    ) {
        if (measuring) {
            val tipX = x + cos(angle) * length
            val tipY = y + sin(angle) * length
            box[0] = min(box[0], tipX)
            box[1] = min(box[1], tipY)
            box[2] = max(box[2], tipX)
            box[3] = max(box[3], tipY)
            r()
            r()
            return
        }
        val c = cos(angle)
        val s = sin(angle)
        fun px(u: Float, v: Float) = x + c * u - s * v
        fun py(u: Float, v: Float) = y + s * u + c * v
        val k = r() * .16f - .08f
        path.reset()
        path.moveTo(px(0f, -width * .34f), py(0f, -width * .34f))
        path.cubicTo(
            px(length * .25f, -width * .62f),
            py(length * .25f, -width * .62f),
            px(length * .72f, -width * (.60f + k)),
            py(length * .72f, -width * (.60f + k)),
            px(length, width * k),
            py(length, width * k),
        )
        path.cubicTo(
            px(length * .74f, width * (.62f - k)),
            py(length * .74f, width * (.62f - k)),
            px(length * .25f, width * .62f),
            py(length * .25f, width * .62f),
            px(0f, width * .34f),
            py(0f, width * .34f),
        )
        path.close()
        fill.color = Color.hsl(hue, if (dark) .34f else .38f, lit / 100f, .9f)
        colour.drawPath(path, fill)
        val stops = (72f + r() * 28f).toInt()
        light.color = Color(0f, 0f, stops / 255f)
        density.drawPath(path, light)
        if (length > 5f) {
            val from = Offset(x, y)
            line.color = Color.hsl(hue - 6f, .40f, (lit + 13f) / 100f, .55f)
            line.strokeWidth = .5f
            colour.drawLine(from, Offset(px(length * .85f, 0f), py(length * .85f, 0f)), line)
            lightLine.color = Color(0f, 0f, 84f / 255f)
            lightLine.strokeWidth = .6f
            density.drawLine(from, Offset(px(length * .82f, 0f), py(length * .82f, 0f)), lightLine)
        }
    }

    private fun profile(t: Float): Float = (1f - t).pow(.74f) * smooth(-.16f, .24f, t) * 1.16f

    private fun leaves() {
        for (pass in 0 until 2) {
            for (i in 0 until Fronds) {
                frond(i, pass)
            }
        }
    }

    private fun frond(i: Int, pass: Int) {
        val side = if (pass == 1) 1f else -1f
        val place = (i + (if (pass == 1) .42f else 0f) + (r() - .5f) * .24f) / Fronds
        val t = .13f + .865f * place.pow(.93f)
        val root = at(min(t, .998f))
        val length = FernHeight * .47f * profile(t) * (.94f + r() * .1f)
        val base = heading(min(.99f, t)) + side * lerp(1.28f, .72f, t) + (r() - .5f) * .07f
        if (length < 4f) {
            leaf(root.x, root.y, base, 5f, 2.4f, 92f, if (dark) 47f else 40f)
            return
        }
        val bend = -side * (.20f + r() * .14f)
        val pairs = max(3, (length / 6.1f).roundToInt())
        val hue = 84f + r() * 18f - if (r() < .12f) 13f else 0f
        val lit = (if (dark) 41f else 32f) + r() * 7f
        var x = root.x
        var y = root.y
        val rib = Path()
        rib.moveTo(x, y)
        for (j in 0 until pairs) {
            val u = (j + 1) / (pairs + .3f)
            val angle = base + bend * u * u
            val step = length / (pairs + .3f)
            x += cos(angle) * step
            y += sin(angle) * step
            rib.lineTo(x, y)
            val small =
                min(15f, length * .175f) * (1f - u).pow(.62f) * smooth(-.35f, .12f, u) + 1.6f
            for (s in floatArrayOf(-1f, 1f)) {
                if (r() > .012f) {
                    leaf(
                        x - cos(angle) * step * .5f,
                        y - sin(angle) * step * .5f,
                        angle + s * lerp(1.12f, .66f, u) + (r() - .5f) * .1f,
                        small * if (s == side) 1f else .92f,
                        min(step * .98f, small * .62f + 1f),
                        hue + (r() - .5f) * 9f,
                        lit + (r() - .5f) * 7f + u * 5f,
                    )
                }
            }
        }
        leaf(x, y, base + bend, 4.6f, 2.2f, hue, lit + 6f)
        if (!measuring) {
            val thick = (length / 90f).coerceIn(.5f, 1.1f)
            line.color = Color.hsl(hue - 14f, .36f, (lit + 15f) / 100f)
            line.strokeWidth = thick
            colour.drawPath(rib, line)
            lightLine.color = Color(0f, 0f, 150f / 255f)
            lightLine.strokeWidth = 1.1f * thick
            density.drawPath(rib, lightLine)
        }
    }

    private fun stem() {
        for (i in 0 until 60) {
            val a = at(i / 60f)
            val b = at((i + 1) / 60f)
            val thick = lerp(3.4f, .6f, i / 60f)
            line.color = colors.fernStem
            line.strokeWidth = thick
            colour.drawLine(a, b, line)
            line.color = colors.fernShine
            line.strokeWidth = thick * .35f
            colour.drawLine(a, b, line)
            lightLine.color = Color.Blue
            lightLine.strokeWidth = thick * 1.05f
            density.drawLine(a, b, lightLine)
        }
    }
}
