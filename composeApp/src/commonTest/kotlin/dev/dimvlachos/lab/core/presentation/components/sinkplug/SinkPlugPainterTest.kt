package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Scale = 2f

private val Widths = listOf(328f, 379f, 395f)

// How far inside the basin's inner rounded rect a place is, below 0 outside it.
private fun inside(x: Float, y: Float, width: Float, inset: Float): Float {
    val corner = 22f - inset
    val qx = abs(x - width / 2f) - (width / 2f - inset - corner)
    val qy = abs(y - 30f) - (30f - inset - corner)
    return corner - hypot(max(qx, 0f), max(qy, 0f)) - min(max(qx, qy), 0f)
}

// The polygon's edge, seen from the drain, along [angle].
private fun SinkPlugShore.edgeAlong(angle: Float): Float {
    var before = rays - 1
    var after = 0
    for (i in 0 until rays) {
        if (angle(i) > angle) {
            after = i
            before = (i + rays - 1) % rays
            break
        }
        before = i
        after = (i + 1) % rays
    }
    val a = radius(before)
    val b = radius(after)
    val ax = a * cos(angle(before))
    val ay = a * sin(angle(before))
    val bx = b * cos(angle(after))
    val by = b * sin(angle(after))
    val cross = cos(angle) * (by - ay) - sin(angle) * (bx - ax)
    return if (abs(cross) < 1e-6f) a else (ax * by - ay * bx) / cross
}

class SinkPlugPainterTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun atRestTheWaterReachesTheInnerRimAllRound() {
        for (width in Widths) {
            val geometry = SinkPlugGeometry(width)
            val shore = SinkPlugShore()
            shore.lay(geometry, level = 0f, spin = 0f, whirl = 0f)
            val inset = waterInset(0f)
            for (step in 0 until 2000) {
                val angle = (-PI + 2 * PI * step / 2000).toFloat()
                val edge = shore.edgeAlong(angle)
                val off =
                    inside(
                        geometry.drainX + edge * cos(angle),
                        geometry.drainY + edge * sin(angle),
                        width,
                        inset,
                    )
                assertTrue(abs(off) <= .5f, "$off dp off at $angle, width $width")
            }
            for (cx in listOf(inset, width - inset)) {
                for (cy in listOf(inset, 60f - inset)) {
                    val middle = 22f - inset
                    val x = cx + (if (cx < width / 2) middle else -middle) * (1f - .7071f)
                    val y = cy + (if (cy < 30f) middle else -middle) * (1f - .7071f)
                    val angle = atan2(y - geometry.drainY, x - geometry.drainX)
                    val far = hypot(x - geometry.drainX, y - geometry.drainY)
                    assertTrue(abs(shore.edgeAlong(angle) - far) <= .5f, "corner at $x, $y")
                }
            }
        }
    }

    @Test
    fun theMeshHasNoGapAtAnyLevel() {
        for (width in Widths) {
            val geometry = SinkPlugGeometry(width)
            val shore = SinkPlugShore()
            val mesh = SinkPlugMesh(WaterRings)
            for (step in 0..50) {
                for (whirl in listOf(-.55f, 0f, .4f, 1f)) {
                    val level = step / 50f
                    shore.lay(geometry, level, spin = step * .7f, whirl)
                    mesh.lay(geometry, shore, level, whirl)
                    for (ray in 0 until shore.rays) {
                        val next = (ray + 1) % shore.rays
                        var turn = shore.angle(next) - shore.angle(ray)
                        if (next == 0) turn += (2 * PI).toFloat()
                        assertTrue(turn >= 0f && turn < 1f, "turn $turn at ray $ray, $level")
                        var last = 0f
                        for (ring in 0 until mesh.rings) {
                            val at = (ray * mesh.rings + ring) * 2
                            val reach =
                                hypot(
                                    mesh.corners[at] - geometry.drainX,
                                    mesh.corners[at + 1] - geometry.drainY,
                                )
                            assertTrue(reach >= last - .01f, "folded at $ray, $ring, $level")
                            last = reach
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theWaterlineMovesWithoutSteps() {
        val geometry = SinkPlugGeometry(379f)
        val shore = SinkPlugShore()
        val sampled = FloatArray(90)
        for (step in 0..2000) {
            val level = step / 2000f
            shore.lay(geometry, level, spin = level * 20f, whirl = .6f)
            for (i in sampled.indices) {
                val angle = (-PI + 2 * PI * (i + .5) / sampled.size).toFloat()
                val edge = shore.edgeAlong(angle)
                if (step > 0) {
                    assertTrue(
                        abs(edge - sampled[i]) < 4f,
                        "${sampled[i]} to $edge at level $level",
                    )
                }
                sampled[i] = edge
            }
        }
    }

    // Where the waterline runs into the rim the water has a corner, and no ray may cut it off.
    @Test
    fun theWaterFillsTheCornersWhereTheWaterlineMeetsTheRim() {
        val geometry = SinkPlugGeometry(379f)
        val shore = SinkPlugShore()
        for (step in 0..100) {
            val level = .45f + .45f * step / 100f
            shore.lay(geometry, level, spin = 0f, whirl = 0f)
            val inset = waterInset(level)
            val reach = geometry.waterRadius(level)
            for (y in listOf(inset + .5f, 60f - inset - .5f)) {
                var x = 30f
                while (x < geometry.drainX) {
                    val dx = x - geometry.drainX
                    val dy = y - geometry.drainY
                    val far = hypot(dx, dy)
                    // Well inside both the waterline's raggedness and the rounded junction.
                    if (far < reach - 7f) {
                        val edge = shore.edgeAlong(atan2(dy, dx))
                        assertTrue(edge >= far - .6f, "dry by ${far - edge} at $x, $y, $level")
                    }
                    x += 1f
                }
            }
        }
    }

    @Test
    fun aDryBasinHasNothingWet() {
        val shore = SinkPlugShore()
        shore.lay(SinkPlugGeometry(379f), level = 1f, spin = 4f, whirl = 0f)

        for (ray in 0 until shore.rays) assertTrue(shore.radius(ray) == 0f)
    }

    private fun placeholderOf(measurer: TextMeasurer, colors: SinkPlugColors, width: Float) =
        sinkPlugPlaceholder(
            measurer,
            "Search colors",
            TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
            colors,
            SinkPlugGeometry(width),
            Scale,
            baseline = 8f,
        )

    private fun render(
        painter: SinkPlugPainter,
        state: SinkPlugState,
        placeholder: SinkPlugPlaceholder,
        hint: Float,
    ): IntArray {
        val width = (state.geometry.width * Scale).toInt()
        val height = (60 * Scale).toInt()
        val image = ImageBitmap(width, height)
        CanvasDrawScope().draw(
            Density(Scale),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(width.toFloat(), height.toFloat()),
        ) {
            with(painter) { drawBelow(state, placeholder, hint) }
        }
        return IntArray(width * height).also { image.readPixels(it) }
    }

    private val letterStyle =
        TextStyle(
            color = Color.Black,
            fontSize = 22.sp,
            textDirection = TextDirection.Content,
        )

    private fun painted(width: Int, draw: DrawScope.() -> Unit): PixelMap {
        val image = ImageBitmap((width * Scale).toInt(), (60 * Scale).toInt())
        CanvasDrawScope()
            .draw(
                Density(Scale),
                LayoutDirection.Ltr,
                Canvas(image),
                Size(image.width.toFloat(), image.height.toFloat()),
                draw,
            )
        return image.toPixelMap()
    }

    private class Ink(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        // How much further right the ink at half height lies than the ink at the top: below 0 for
        // an
        // opening bracket, above it for a closing one.
        var bulge = 0f
    }

    private fun PixelMap.ink(until: Float): Ink {
        val columns = (until * Scale).toInt()
        val rows =
            (0 until height).mapNotNull { y ->
                val inked =
                    (0 until columns).filter { x ->
                        this[x, y].let { it.alpha >= .5f && it.luminance() <= .5f }
                    }
                if (inked.isEmpty()) null else y to inked
            }
        val ink =
            Ink(
                rows.minOf { it.second.first() } / Scale,
                rows.first().first / Scale,
                rows.maxOf { it.second.last() } / Scale,
                rows.last().first / Scale,
            )
        val half = rows[rows.size / 2].second.average() - rows.first().second.average()
        return ink.also { it.bulge = half.toFloat() / Scale }
    }

    private fun lettersOf(
        measurer: TextMeasurer,
        text: String,
        scroll: Float = 0f,
    ): Pair<PixelMap, TextLayoutResult> {
        val state = SinkPlugState(FakeText(text))
        state.reducedMotion = true
        state.resize(328f)
        val layout =
            measurer.measure(
                text,
                letterStyle,
                softWrap = false,
                maxLines = 1,
                density = Density(Scale),
            )
        state.follow(layout, Scale, quiet = true)
        state.scroll = scroll
        val colors = SinkPlugColors.Light
        val sprites =
            SinkPlugSprites(
                measurer,
                letterStyle,
                Density(Scale),
                lip = Color.White,
                shade = .3f,
                rim = Color.White,
            )
        val painter = SinkPlugPainter(bakeSinkPlug(328f, Scale, colors), colors, sprites)
        return painted(328) { with(painter) { drawAbove(state) } } to layout
    }

    private fun drawnAndWritten(
        vararg texts: String,
        check: (text: String, drawn: Ink, written: Ink) -> Unit,
    ) = withMeasurer { measurer ->
        for (text in texts) {
            val (drawn, layout) = lettersOf(measurer, text)
            val latin = measurer.measure("x", letterStyle, density = Density(Scale))
            val own =
                painted(328) {
                    drawText(
                        layout,
                        topLeft =
                            Offset(
                                22f * Scale,
                                30f * Scale - latin.size.height / 2f + latin.firstBaseline -
                                    layout.firstBaseline,
                            ),
                    )
                }

            check(text, drawn.ink(until = 200f), own.ink(until = 200f))
        }
    }

    @Test
    fun everyScriptSitsOnOneBaseline() =
        drawnAndWritten("(", "g", "ب", "ล่", "नि", "한") { text, drawn, written ->
            assertEquals(written.top, drawn.top, .8f, "$text is off the line")
            assertEquals(written.bottom, drawn.bottom, .8f, "$text is off the line")
        }

    // The mark turns the line right to left and has no ink of its own.
    @Test
    fun bracketsInRightToLeftTextAreMirrored() =
        drawnAndWritten("\u200F(", "\u200F[") { text, drawn, written ->
            assertEquals(written.bulge, drawn.bulge, .8f, "$text is drawn another way round")
        }

    @Test
    fun aWideWordStaysInTheWater() = withMeasurer { measurer ->
        val word = "مرحبابالعالم".repeat(4)
        for (scroll in listOf(0f, 60f, 140f)) {
            val (drawn, layout) = lettersOf(measurer, word, scroll)
            assertTrue(layout.size.width / Scale > 400f)
            val ink = drawn.ink(until = 250f)
            assertTrue(ink.left >= waterInset(0f) - .5f, "over the rim at ${ink.left}, $scroll")
            assertTrue(ink.right <= 328f - 54f - 30f + 8.5f, "on the plug at ${ink.right}, $scroll")
            assertTrue(ink.right > 200f, "gone at $scroll")
        }
    }

    @Test
    fun thePlaceholderReadsWetAndDry() = withMeasurer { measurer ->
        for (colors in listOf(SinkPlugColors.Light, SinkPlugColors.Dark)) {
            val rig = SinkPlugRig("", width = 328f)
            val painter =
                SinkPlugPainter(
                    bakeSinkPlug(328f, Scale, colors),
                    colors,
                    SinkPlugSprites(
                        measurer,
                        TextStyle(color = colors.letter, fontSize = 22.sp),
                        Density(Scale),
                        lip = colors.letterLip,
                        shade = .3f,
                        rim = colors.letterRim,
                    ),
                )
            val placeholder = placeholderOf(measurer, colors, 328f)
            for (dry in listOf(false, true)) {
                if (dry) {
                    rig.tap()
                    rig.runUntil { rig.drained }
                }
                val bare = render(painter, rig.state, placeholder, 0f)
                val written = render(painter, rig.state, placeholder, 1f)
                val ink = if (dry) colors.placeholderDry else colors.placeholderWet
                var worst = Float.MAX_VALUE
                var covered = 0
                for (i in bare.indices) {
                    val x = (i % (328 * 2)) / Scale
                    if (x > 200f || bare[i] == written[i]) continue
                    covered++
                    val behind = Color(bare[i]).luminance()
                    val text = ink.luminance()
                    val ratio = (max(behind, text) + .05f) / (min(behind, text) + .05f)
                    worst = min(worst, ratio)
                }
                assertTrue(covered > 300, "no placeholder: $covered")
                assertTrue(worst >= 4.5f, "$worst to 1, dry=$dry, night=${colors.night}")
            }
        }
    }
}
