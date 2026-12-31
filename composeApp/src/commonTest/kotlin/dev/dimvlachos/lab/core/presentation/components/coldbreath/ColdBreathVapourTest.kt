package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Frame = 1f / 60f

private fun film() = ColdBreathFilm(411f, 385f) { text, size -> text.length * size * .52f }

private fun vapour() = ColdBreathVapour(film())

private fun ColdBreathVapour.densities() =
    FloatArray(columns * rows) { get(it % columns, it / columns) }

private fun ColdBreathVapour.breathe(seconds: Float, cold: Float = 1f) {
    var time = 0f
    while (time < seconds) {
        step(Frame, time, cold)
        time += Frame
    }
}

private fun Lettering.hanging(left: Float, top: Float, atAge: Float) =
    WordPose().apply {
        x = left + CellPadding
        y = top + film.hangSize + CellPadding
        scaleX = 1f
        scaleY = 1f
        forming = 1f
        alpha = 1f
        age = atAge
    }

class ColdBreathVapourTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun theGridIsFourDpCells() {
        val vapour = vapour()

        assertEquals(103, vapour.columns)
        assertEquals(97, vapour.rows)
    }

    @Test
    fun withoutASourceThePeakNeverGrowsAndTheCloudEndsAtExactlyZero() {
        val vapour = vapour()
        for (row in 40..50) for (column in 30..45) vapour[column, row] = 2f
        var peak = 2f
        var time = 0f
        while (time < 8f) {
            vapour.step(Frame, time, 1f)
            val densities = vapour.densities()
            assertTrue(densities.all { it >= 0f })
            val now = densities.max()
            assertTrue(now <= peak, "$now over $peak at $time")
            peak = now
            time += Frame
        }

        assertEquals(0f, peak)
        assertTrue(vapour.boxIsEmpty)
        vapour.step(Frame, time, 1f)
        assertEquals(0, vapour.workedCells)
    }

    @Test
    fun aStepInAWarmSceneLeavesNoCloudToComeBack() {
        val vapour = vapour()
        for (row in 40..50) for (column in 30..45) vapour[column, row] = 2f

        vapour.step(Frame, 0f, cold = 0f)

        assertTrue(vapour.boxIsEmpty)
        assertEquals(0f, vapour.densities().max())
    }

    @Test
    fun theSameStepsGiveTheSameCloud() {
        val clouds =
            List(2) {
                vapour().apply {
                    puff(Speaker.Her, 120f, 190f, strength = 1f, cold = 1f, time = .4f)
                    breathe(.5f)
                }
            }

        assertTrue(clouds[0].densities().max() > 0f)
        assertContentEquals(clouds[0].densities(), clouds[1].densities())
    }

    @Test
    fun aStepWorksOnlyWhereTheCloudIs() {
        val vapour = vapour()
        vapour[50, 50] = 1f

        vapour.step(Frame, 0f, 1f)

        assertTrue(vapour.workedCells in 1..150, "${vapour.workedCells}")
    }

    @Test
    fun aPuffLeavesTheMouthOnlyWhenItIsCold() {
        val warm = vapour()
        val cold = vapour()

        warm.puff(Speaker.Her, 120f, 190f, strength = 1f, cold = .05f, time = 0f)
        cold.puff(Speaker.Her, 120f, 190f, strength = 1f, cold = 1f, time = 0f)
        warm.breathe(.2f)
        cold.breathe(.2f)

        assertEquals(0f, warm.densities().max())
        assertTrue(cold.densities().max() > .1f)
    }

    @Test
    fun oneBlurSpreadsADotAsWideAsThePrototypes() {
        val vapour = vapour()
        vapour[50, 50] = 1f

        vapour.blur(Frame)

        var total = 0f
        var across = 0f
        var down = 0f
        for (row in 45..55) {
            for (column in 45..55) {
                val density = vapour[column, row]
                val dx = (column - 50) * 4f
                val dy = (row - 50) * 4f
                total += density
                across += density * dx * dx
                down += density * dy * dy
            }
        }
        // Four taps 2.4 dp out, mixed in by 1 - e^(-16 dt).
        val prototype = (1f - exp(-Frame * 16f)) * 2.4f * 2.4f / 2f
        assertEquals(1f, total, .001f)
        assertEquals(prototype, across / total, prototype * .05f)
        assertEquals(prototype, down / total, prototype * .05f)
    }

    @Test
    fun aWordAloneAddsDensityInsideItsCell() = withLettering {
        val vapour = ColdBreathVapour(film)
        val word = word("morning.")
        val cell = atlas.cells[word.id]

        vapour.add(word, hanging(200f, 80f, atAge = .1f), atlas.masks[word.id], Frame, 1f, 1f)

        assertFalse(vapour.boxIsEmpty)
        var inside = 0f
        for (row in 0 until vapour.rows) {
            for (column in 0 until vapour.columns) {
                val density = vapour[column, row]
                if (density == 0f) continue
                inside += density
                assertTrue((column + .5f) * 4f in 200f..200f + cell.width)
                assertTrue((row + .5f) * 4f in 80f..80f + cell.height)
            }
        }
        assertTrue(inside > 0f)
        val before = vapour.densities()
        vapour.step(Frame, 0f, 1f)
        assertTrue(vapour.workedCells >= cell.width / 4 * (cell.height / 8), "the box covers it")
        assertTrue(vapour.densities().max() <= before.max())
    }

    @Test
    fun anOlderWordEatsTheCloudWhereItStands() = withLettering {
        val vapour = ColdBreathVapour(film)
        for (row in 0 until vapour.rows) {
            for (column in 0 until vapour.columns) vapour[column, row] = 1f
        }
        val word = word("morning.")
        val cell = atlas.cells[word.id]

        vapour.eat(hanging(200f, 80f, atAge = .5f), atlas.masks[word.id], Frame, 1f)

        val middle =
            vapour[((200f + cell.width / 2f) / 4f).toInt(), ((80f + cell.height / 2f) / 4f).toInt()]
        assertTrue(middle < .95f, "$middle")
        assertEquals(1f, vapour[10, 10])
        assertTrue(vapour.densities().all { it >= 0f })
    }

    @Test
    fun aPausedCloudDrawsNothingInAWarmScene() {
        val vapour = vapour()
        for (row in 40..50) for (column in 30..45) vapour[column, row] = 2f

        assertEquals(0f, vapour.drawn(cold = 0f)[150, 180].alpha)
        val cold = vapour.drawn(cold = 1f)
        assertTrue(cold[150, 180].alpha > .5f)
        assertEquals(0f, cold[20, 20].alpha)
        vapour.clear()
        assertEquals(0f, vapour.drawn(cold = 1f)[150, 180].alpha)
    }

    // Only the part of the grid with cloud in it is drawn, which must not show.
    @Test
    fun theCloudLooksAsItWouldWithTheWholeGridDrawn() {
        for ((left, top) in listOf(30 to 40, 0 to 0, 92 to 86)) {
            val vapour = vapour()
            for (row in top until top + 11) {
                for (column in left until left + 11) {
                    vapour[column, row] = .2f * (1 + (row + column) % 9)
                }
            }
            val whole = ImageBitmap(vapour.columns * 4, vapour.rows * 4)
            Canvas(whole)
                .drawImageRect(
                    image = vapour.shade(),
                    dstSize = IntSize(whole.width, whole.height),
                    paint = Paint().apply { filterQuality = FilterQuality.Low },
                )
            val want = whole.toPixelMap()
            val got = vapour.drawn(cold = 1f)

            for (y in 0 until want.height) {
                for (x in 0 until want.width) {
                    val off = abs(want[x, y].alpha - got[x, y].alpha) * 255f
                    assertTrue(off <= 1f, "$off off at $x,$y with the cloud at $left,$top")
                }
            }
        }
    }

    private fun ColdBreathVapour.drawn(cold: Float): PixelMap {
        val picture = ImageBitmap(columns * 4, rows * 4)
        draw(Canvas(picture), cold)
        return picture.toPixelMap()
    }
}
