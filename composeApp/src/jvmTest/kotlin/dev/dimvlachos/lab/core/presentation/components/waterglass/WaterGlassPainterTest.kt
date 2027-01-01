package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val Stage = 360f
private const val Tall = 340

class WaterGlassPainterTest {
    private val plan = glassPlan(Stage, 600f)
    private val colors = WaterGlassColors.Light

    init {
        registerComposeGraphics()
    }

    @Test
    fun anOldWallIsScaledToTheStripWhileANewOneBakes() {
        val wider = 480f
        val old = runBlocking {
            val light = traceTableLight(coroutineContext)
            bakeWaterGlass(plan, Stage, 1f, colors, light, coroutineContext)
        }
        val stretched =
            WaterGlassPainter(glassPlan(wider, 600f), wider, 1f, colors, old, row = null)
        val image = ImageBitmap(wider.toInt(), Tall)
        val size = Size(wider, Tall.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
            with(stretched) { drawWall() }
        }

        for (x in listOf(120, 240, 360)) {
            val column = IntArray(64).also { image.readPixels(it, x, 0, 1, 64) }
            val red = column.sumOf { it shr 16 and 0xFF } / 64f
            val wanted = wallColour(colors, (x + .5f) / wider)[0] * 255
            assertTrue(abs(red - wanted) < 1f, "column $x is $red, not $wanted")
        }
    }

    @Test
    fun theWallRunsOnPastTheStripsSidesAndFoot() {
        val wide = wideGlassPlan(Stage, 270f, 52f)
        val art = runBlocking {
            val light = traceTableLight(coroutineContext)
            bakeWaterGlass(wide, Stage, 1f, colors, light, coroutineContext)
        }
        val overrun = WallOverrun(left = 48f, right = 22f, foot = 40f)
        val runsOn = WaterGlassPainter(wide, Stage, 1f, colors, art, row = null, overrun)
        val image = ImageBitmap(430, 310)
        val size = Size(430f, 310f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
            translate(48f, 0f) { with(runsOn) { drawWall() } }
        }
        val pixels = IntArray(430 * 310).also { image.readPixels(it) }
        fun red(x: Int, y: Int) = pixels[y * 430 + x] shr 16 and 0xFF

        assertTrue(pixels.all { it ushr 24 == 255 }, "bare past the strip")
        for (y in 0 until 310) {
            assertTrue(abs(red(0, y) - red(48, y % 270)) <= 3, "left of the strip at $y")
            assertTrue(abs(red(429, y) - red(407, y % 270)) <= 3, "right of the strip at $y")
        }
    }

    private val painter: WaterGlassPainter by lazy {
        val density = Density(1f)
        val measurer = TextMeasurer(createFontFamilyResolver(), density, LayoutDirection.Ltr)
        val pieces =
            layoutRow(
                plan,
                Place("Boston", "BOS Logan"),
                Place("Denver", "DEN Intl"),
                measurer,
                density,
                TextStyle(),
                TextStyle(),
            )
        val row = paintRow(pieces, plan, density, colors.ink, colors.muted)
        val art = runBlocking {
            val light = traceTableLight(coroutineContext)
            bakeWaterGlass(plan, Stage, 1f, colors, light, coroutineContext)
        }
        WaterGlassPainter(plan, Stage, 1f, colors, art, row)
    }

    private fun draw(block: WaterGlassPainter.(DrawScope) -> Unit): IntArray {
        val image = ImageBitmap(Stage.toInt(), Tall)
        val size = Size(Stage, Tall.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
            painter.block(this)
        }
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private fun glass(q: Float, tilt: Float = 0f, ripple: Float = 0f) = draw { scope ->
        with(scope) { drawGlass(q, tilt, ripple, 2f, 1f) }
    }

    @Test
    fun noLetterIsDrawnOverTheGlass() {
        for (q in listOf(0f, .25f, .5f, .75f, 1f)) {
            val row = draw { scope -> with(scope) { drawRow(q) } }
            val glass = glass(q)
            assertTrue(row.count { it ushr 24 > 128 } > 200, "the row shows at $q")
            val over = row.indices.count { row[it] ushr 24 > 32 && glass[it] ushr 24 > 128 }
            assertTrue(over == 0, "$over pixels of the row over the glass at $q")
        }
    }

    @Test
    fun theInkInTheWaterStaysInsideTheGlass() {
        var seen = 0
        for (q in listOf(0f, .25f, .5f, .75f, 1f)) {
            val ink = draw { scope -> with(scope) { drawInk(q, 1f) } }
            val glass = glass(q)
            seen += ink.count { it ushr 24 > 128 }
            val outside = ink.indices.count { ink[it] ushr 24 > 32 && glass[it] ushr 24 == 0 }
            assertTrue(outside == 0, "$outside pixels of ink outside the glass at $q")
        }
        assertTrue(seen > 500, "$seen")
    }

    @Test
    fun theWaterLineTiltsAsAStraightShear() {
        val level = painter.glassMesh(0f, 0f, 0f, 0f)
        for (tilt in listOf(-.15f, .15f)) {
            val tilted = painter.glassMesh(0f, tilt, 0f, 0f)
            val waterY = plan.foot - WaterLine * .980067f * plan.radius
            val across = BodyColumns + 1
            var checked = 0
            for (row in 0..BodyRows) {
                val y = level[row * across * 2 + 1]
                if (abs(y - waterY) > .2f * plan.radius) continue
                for (i in 0..BodyColumns) {
                    val at = (row * across + i) * 2
                    val fromMiddle = level[at] - plan.first
                    val dropped = tilted[at + 1] - level[at + 1]
                    assertTrue(abs(dropped + tilt * .980067f * fromMiddle) < .01f, "$dropped")
                    assertTrue(tilted[at] == level[at])
                    checked++
                }
            }
            assertTrue(checked >= across, "$checked")
        }
    }

    @Test
    fun aSloshingGlassHasNoSeams() {
        for (tilt in listOf(-.15f, .15f)) {
            val glass = glass(.5f, tilt, .045f)
            val middle = plan.glassAt(.5f).toInt()
            val half = (plan.radius * .7f).toInt()
            for (x in middle - half..middle + half) {
                val column = (0 until Tall).filter { glass[it * Stage.toInt() + x] ushr 24 == 255 }
                assertTrue(column.size > plan.radius * 2, "column $x")
                assertTrue(column.last() - column.first() + 1 == column.size, "a seam in $x")
            }
        }
    }
}
