package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Names = TextStyle(fontWeight = FontWeight.Bold)
private val Airports = TextStyle(fontWeight = FontWeight.Medium)
private val Boston = Place("Boston", "BOS Logan")
private val Denver = Place("Denver", "DEN Intl")

class WaterGlassRowTest {
    // Before the measurer below, which needs it.
    init {
        registerComposeGraphics()
    }

    private val density = Density(2.625f)
    private val measurer = TextMeasurer(createFontFamilyResolver(), density, LayoutDirection.Ltr)
    private val plan = glassPlan(411f, 803f)

    private fun layout(from: Place = Boston, to: Place = Denver, at: Density = density) =
        layoutRow(
            plan,
            from,
            to,
            TextMeasurer(createFontFamilyResolver(), at, LayoutDirection.Ltr),
            at,
            Names,
            Airports,
        )

    @Test
    fun eachSideHasEveryLetterAndItsArrow() {
        val pieces = layout()

        for (side in 0..1) {
            val mine = pieces.filter { it.side == side }
            assertEquals("BostonDenver".length, mine.count { !it.small && it.text != null })
            assertEquals("BOSLoganDENIntl".length, mine.count { it.small })
            assertEquals(1, mine.count { it.text == null })
        }
        val first = pieces.first { it.side == 0 && !it.small }
        assertEquals("B", first.text!!.layoutInput.text.text)
        val swapped = pieces.first { it.side == 1 && !it.small }
        assertEquals("D", swapped.text!!.layoutInput.text.text)
    }

    @Test
    fun lettersStandWhereTheWholeWordPutsThem() {
        val pieces = layout().filter { it.side == 0 && !it.small && it.text != null }
        val size = pieces[0].text!!.layoutInput.style.fontSize

        val boston = measurer.measure("Boston", Names.copy(fontSize = size))
        val denver = measurer.measure("Denver", Names.copy(fontSize = size))
        val denverFrom = plan.rowWidth * density.density - denver.size.width
        for (i in 0 until 6) {
            val left = pieces[i].x * density.density
            assertTrue(abs(left - boston.getBoundingBox(i).left) < .5f, "Boston $i at $left")
            val right = pieces[6 + i].x * density.density
            val wanted = denverFrom + denver.getBoundingBox(i).left
            assertTrue(abs(right - wanted) < .5f, "Denver $i at $right, not $wanted")
        }
    }

    @Test
    fun theNamesKeepTheirSizeAndTheAirportsGrowOnlySoFarWithTheFontSize() {
        fun side(at: Density) = layout(at = at).filter { it.side == 0 && it.text != null }
        val usual = side(density)
        val large = side(Density(2.625f, fontScale = 2f))

        assertEquals(
            usual.map { it.text!!.layoutInput.text.text },
            large.map { it.text!!.layoutInput.text.text },
        )
        for ((a, b) in usual.zip(large)) {
            val grown = b.height / a.height
            val wanted = if (a.small) 1.3f else 1f
            assertTrue(abs(grown - wanted) < .05f, "grew $grown, not $wanted")
        }
    }

    @Test
    fun longNamesStayInsideTheRowAtALargeFontSize() {
        val pieces =
            layout(
                Place("San Francisco", "SFO International"),
                Place("Philadelphia", "PHL International"),
                Density(2.625f, fontScale = 2f),
            )

        for (piece in pieces) {
            assertTrue(piece.x >= -.5f, "${piece.x}")
            assertTrue(piece.x + piece.width <= plan.rowWidth + .5f, "${piece.x + piece.width}")
        }
        for (side in 0..1) {
            val arrow = pieces.single { it.side == side && it.text == null }
            val names = pieces.filter { it.side == side && !it.small && it.text != null }
            for (letter in names) {
                val clear = letter.x + letter.width <= arrow.x || letter.x >= arrow.x + arrow.width
                assertTrue(clear, "a letter under the arrow at ${letter.x}")
            }
        }
    }

    @Test
    fun everyCellOfTheSheetHasInkAndAClearMargin() {
        val colors = WaterGlassColors.Light
        val row = paintRow(layout(), plan, density, colors.ink, colors.muted)
        val pixels = row.sheet.pixels()

        assertEquals(row.pieces.size, row.cells.size)
        for (cell in row.cells) {
            var ink = 0
            for (y in cell.top until cell.bottom) for (x in cell.left until cell.right) {
                val alpha = pixels[y * row.sheet.width + x] ushr 24
                if (alpha > 0) ink++
                if (cell.inMargin(x, y)) assertEquals(0, alpha, "ink in the margin at $x, $y")
            }
            assertTrue(ink > 10, "$cell")
        }
        for (a in row.cells.indices) for (b in 0 until a) {
            assertTrue(!row.cells[a].overlaps(row.cells[b]))
        }
    }

    @Test
    fun theWatersCopyIsClearAtItsEndsAndHoldsTheFirstSide() {
        val colors = WaterGlassColors.Dark
        val row = paintRow(layout(), plan, density, colors.ink, colors.muted)
        val water = row.water
        val pixels = water.pixels()

        assertTrue(abs(water.width - plan.rowWidth * 1.5f) <= 6, "${water.width}")
        var ink = 0
        for (y in 0 until water.height) for (x in 0 until water.width) {
            val alpha = pixels[y * water.width + x] ushr 24
            if (alpha > 0) ink++
            if (x < 2 || x >= water.width - 2 || y < 2 || y >= water.height - 2) {
                assertEquals(0, alpha, "at $x, $y")
            }
        }
        assertTrue(ink > 400, "$ink")
    }

    private fun IntRect.inMargin(x: Int, y: Int) =
        x < left + 2 || x >= right - 2 || y < top + 2 || y >= bottom - 2

    private fun ImageBitmap.pixels() = IntArray(width * height).also { readPixels(it) }
}
