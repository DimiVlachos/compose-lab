package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.SpriteBatch
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// from and to are the lit stretch of the seam, in units across the stone. print is how much of the
// fingerprint under the thumb has swept in, and each glow how strongly it shows.
internal data class GeodeTrace(
    val from: Float = 0f,
    val to: Float = 0f,
    val glow: Float = 0f,
    val finger: Offset = Offset.Unspecified,
    val print: Float = 0f,
    val printGlow: Float = 0f,
)

private const val SeamEnd = 1.05f
private const val SeamSoft = .05f
private const val SeamSteps = 32
private const val PrintDp = 108
private const val PrintPerDp = 2
private const val PrintSide = PrintDp * PrintPerDp
private const val PrintOuter = 44f
private const val GlintSide = 64
private const val TurnDegrees = 360f

// The print's ridges and a glint, too slow to work out in a frame.
internal class GeodeSeamArt {
    val print = printImage().sent()
    val glint = glintImage().sent()
}

internal suspend fun loadGeodeSeamArt(): GeodeSeamArt =
    withContext(Dispatchers.Default) { GeodeSeamArt() }

// The light drawn over either version of the stone: along the seam behind the thumb, the print
// under it, and the glints of the small crystals. The last two wait for their pictures.
internal class GeodeSeam(art: GeodeSeamArt? = null) {
    private val path = Path()
    private val print = art?.let { ShaderBrush(smoothImageShader(it.print)) }
    private val glints = art?.let { SpriteBatch(it.glint, GeodeShape.sparks.size, adds = true) }

    fun DrawScope.drawTrace(pose: GeodePose, trace: GeodeTrace) {
        val glow = trace.glow * (1f - smoothStep(.05f, .4f, pose.open))
        if (glow > 0f && trace.to > trace.from) drawSeamLight(pose, trace, glow)
        if (trace.printGlow > 0f && trace.print > 0f) {
            drawPrint(trace, trace.printGlow * (1f - smoothStep(.05f, .4f, pose.open)))
        }
    }

    private fun DrawScope.drawSeamLight(pose: GeodePose, trace: GeodeTrace, glow: Float) {
        val from = (trace.from - SeamSoft).coerceIn(-SeamEnd, SeamEnd)
        val to = (trace.to + SeamSoft).coerceIn(-SeamEnd, SeamEnd)
        if (to <= from) return
        val c = cos(pose.tilt)
        val s = sin(pose.tilt)
        fun at(x: Float): Offset {
            val y = geodeSeamDrop(x, pose.grow)
            return pose.center + Offset(c * x - s * y, s * x + c * y) * pose.unit
        }
        path.reset()
        for (i in 0..SeamSteps) {
            val point = at(lerp(from, to, i / SeamSteps.toFloat()))
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        val fade = (2f * SeamSoft / (to - from)).coerceAtMost(.5f)
        val start = at(from)
        val end = at(to)
        // The prototype's widths are in its own px, which are dp here.
        val spread = .45f * pose.unit / density / 58f
        fun line(colour: Color, width: Float, alpha: Float) {
            val clear = colour.copy(alpha = 0f)
            drawPath(
                path,
                Brush.linearGradient(
                    0f to clear,
                    fade to colour,
                    1f - fade to colour,
                    1f to clear,
                    start = start,
                    end = end,
                ),
                alpha = (alpha * glow).coerceIn(0f, 1f),
                style = Stroke(width * density, cap = StrokeCap.Round, join = StrokeJoin.Round),
                blendMode = BlendMode.Plus,
            )
        }
        val purple = Color(.70f, .42f, .92f)
        line(purple, 35f * spread, .07f)
        line(purple, 17f * spread, .12f)
        line(purple, 7f * spread, .20f)
        val warm = Color(1f, .80f, .56f)
        val core = sqrt((1.1f * spread + .6f) / 2f)
        line(warm, 4f * core, .30f)
        line(warm, 2f * core, .75f)
    }

    private fun DrawScope.drawPrint(trace: GeodeTrace, alpha: Float) {
        val brush = print
        if (brush == null || alpha <= 0f || !trace.finger.isSpecified) return
        val dp = density / PrintPerDp
        // The print sweeps round from below the thumb, its leading fifth of a turn still faint.
        val reached = trace.print * 1.2f
        translate(
            trace.finger.x - PrintSide / 2 * dp,
            trace.finger.y - PrintSide / 2 * dp,
        ) {
            scale(dp, dp, Offset.Zero) {
                fun wedge(from: Float, to: Float, strength: Float) {
                    val first = from.coerceIn(0f, 1f)
                    val last = to.coerceIn(0f, 1f)
                    if (last <= first) return
                    drawArc(
                        brush = brush,
                        startAngle = 90f + first * TurnDegrees,
                        sweepAngle = (last - first) * TurnDegrees,
                        useCenter = true,
                        size = Size(PrintSide.toFloat(), PrintSide.toFloat()),
                        alpha = (alpha * strength).coerceIn(0f, 1f),
                        blendMode = BlendMode.Plus,
                    )
                }
                wedge(0f, reached - .2f, 1f)
                for (step in 0..3) {
                    val from = reached - .2f + step * .05f
                    wedge(from, from + .05f, .875f - step * .25f)
                }
            }
        }
    }

    fun DrawScope.drawSparkles(pose: GeodePose, light: GeodeLight, lit: Float, photoDim: Float) {
        val strength = lit * smoothStep(.35f, .95f, pose.open) * (1f - photoDim)
        val glints = glints
        if (glints == null || strength <= .02f) return
        val x = light.x.coerceIn(-1.3f, 1.3f)
        val y = light.y.coerceIn(-1.3f, 1.3f)
        val length = sqrt(x * x + y * y + .82f * .82f)
        for (spark in GeodeShape.sparks) {
            val at = spark.at
            val off =
                hypot(
                    x / length * 1.35f - at.x * .5f - spark.facing.x,
                    -y / length * 1.35f -
                        (abs(at.y) - GeodeShape.Depth) * sign(at.y) * .5f -
                        spark.facing.y,
                )
            val glint = (1f - smoothStep(0f, .70f, off)).pow(1.3f) * strength
            if (glint < .03f) continue
            val screen = pose.toScreen(at)
            val side = spark.size * (1.1f + .9f * glint) * density
            glints.add(
                (screen.x - side / 2f).roundToInt(),
                (screen.y - side / 2f).roundToInt(),
                side.roundToInt(),
                glint * .85f,
            )
        }
        drawIntoCanvas { glints.draw(it) }
    }
}

private fun hash(x: Float, y: Float): Float {
    var px = x * 123.34f
    var py = y * 345.45f
    px -= floor(px)
    py -= floor(py)
    val d = px * (px + 34.345f) + py * (py + 34.345f)
    px += d
    py += d
    val product = px * py
    return product - floor(product)
}

private fun noise(x: Float, y: Float): Float {
    val ix = floor(x)
    val iy = floor(y)
    val fx = (x - ix).let { it * it * (3f - 2f * it) }
    val fy = (y - iy).let { it * it * (3f - 2f * it) }
    return lerp(
        lerp(hash(ix, iy), hash(ix + 1f, iy), fx),
        lerp(hash(ix, iy + 1f), hash(ix + 1f, iy + 1f), fx),
        fy,
    )
}

// Ridges around the thumb, a little uneven and broken as a print is.
private fun printImage(): ImageBitmap =
    imageBitmapOf(
        IntArray(PrintSide * PrintSide) {
            val x = (it % PrintSide + .5f) / PrintPerDp - PrintDp / 2
            val down = (it / PrintSide + .5f) / PrintPerDp - PrintDp / 2
            val round = atan2(x, -down) / (2f * PI.toFloat()) + .5f
            val y = down * .86f
            val r =
                hypot(x, y) +
                    1.6f * sin(atan2(y, x) * 2f + 1f) +
                    2f * (noise(x * .12f + 3f, y * .12f + 3f) - .5f) * 2f
            val ridge = .5f + .5f * sin(r * 1.55f)
            val ring = floor(r * 1.55f / (2f * PI.toFloat()))
            val broken = smoothStep(.34f, .6f, noise(round * 26f, ring * 3.7f))
            val strength =
                ridge *
                    ridge *
                    (.35f + .65f * broken) *
                    smoothStep(5f, 11f, r) *
                    (1f - smoothStep(PrintOuter - 13f, PrintOuter, r)) *
                    .34f
            ((strength * 255f).roundToInt() shl 24) or 0xDB9EFA
        },
        PrintSide,
        PrintSide,
    )

// A soft point with a thin cross through it.
private fun glintImage(): ImageBitmap =
    imageBitmapOf(
        IntArray(GlintSide * GlintSide) {
            val x = (it % GlintSide + .5f) / GlintSide * 2f - 1f
            val y = (it / GlintSide + .5f) / GlintSide * 2f - 1f
            val r = hypot(x, y)
            val strength =
                (exp(-r * r * 20f) +
                    .6f * exp(-abs(x) * 15f - abs(y) * 3.6f) +
                    .6f * exp(-abs(y) * 15f - abs(x) * 3.6f) +
                    .10f * exp(-r * r * 5f)) * (1f - smoothStep(.55f, 1f, r))
            ((strength.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFF2E6
        },
        GlintSide,
        GlintSide,
    )
