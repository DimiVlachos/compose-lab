package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class Lettering(val film: ColdBreathFilm, val atlas: ColdBreathAtlas)

@OptIn(ExperimentalTestApi::class)
internal fun withLettering(
    width: Float = 411f,
    height: Float = 385f,
    check: Lettering.() -> Unit,
) = runComposeUiTest {
    lateinit var measurer: TextMeasurer
    lateinit var font: FontFamily
    setContent {
        measurer = rememberTextMeasurer()
        font = coldBreathFont()
    }
    waitForIdle()
    val film = ColdBreathFilm(width, height, measure = captionMeasure(measurer, font))
    val painter = ColdBreathAtlasPainter(film, measurer, font)
    while (painter.paintNext()) Unit
    Lettering(film, painter.bake()).check()
}

internal fun word(text: String): SpokenWord = ColdBreathScript.words.first { it.text == text }

class ColdBreathLettersTest {
    @Test
    fun eachWordsCellHoldsItsTextAndBlurPadding() = withLettering {
        val ink = atlas.crisp.toPixelMap()
        val scale = ink.width / atlas.width
        assertEquals(2, scale)
        for (word in ColdBreathScript.words) {
            val cell = atlas.cells[word.id]
            assertTrue(cell.width >= film.wordWidth(word) + 2 * CellPadding, word.text)
            assertTrue(cell.height >= film.hangSize * 1.3f + 2 * CellPadding, word.text)
            assertTrue(cell.x >= 0 && cell.x + cell.width <= atlas.width, word.text)
            assertTrue(cell.y >= 0 && cell.y + cell.height <= atlas.height, word.text)
            var inked = 0
            for (y in cell.y * scale until (cell.y + cell.height) * scale) {
                for (x in cell.x * scale until (cell.x + cell.width) * scale) {
                    if (ink[x, y].alpha == 0f) continue
                    inked++
                    val across = x / scale - cell.x
                    val down = y / scale - cell.y
                    val clear = (CellPadding - 3).toInt()
                    assertTrue(across in clear until cell.width - clear, "${word.text} $across")
                    assertTrue(down in clear until cell.height - clear, "${word.text} $down")
                }
            }
            assertTrue(inked > 50, "${word.text} is drawn")
        }
    }

    // Whether a bitmap can change only tells on Android, so this checks that the painted one is
    // not the one handed over.
    @Test
    fun theAtlasHandsOverACopyOfWhatWasPainted() = runComposeUiTest {
        lateinit var measurer: TextMeasurer
        lateinit var font: FontFamily
        setContent {
            measurer = rememberTextMeasurer()
            font = coldBreathFont()
        }
        waitForIdle()
        val film = ColdBreathFilm(411f, 385f, measure = captionMeasure(measurer, font))
        val painter = ColdBreathAtlasPainter(film, measurer, font)
        while (painter.paintNext()) Unit

        val atlas = painter.bake()

        assertNotSame(painter.crisp, atlas.crisp)
        val painted = painter.crisp.toPixelMap()
        val handed = atlas.crisp.toPixelMap()
        assertEquals(painted.width, handed.width)
        assertEquals(painted.height, handed.height)
        for (y in 0 until painted.height) {
            for (x in 0 until painted.width) assertEquals(painted[x, y].alpha, handed[x, y].alpha)
        }
    }

    @Test
    fun aWordSaidTwiceSharesItsCellAndNoTwoWordsOverlap() = withLettering {
        val repeated = ColdBreathScript.words.groupBy { it.text }.values.filter { it.size > 1 }
        assertTrue(repeated.isNotEmpty())
        for ((first, second) in repeated) assertSame(atlas.cells[first.id], atlas.cells[second.id])
        val cells = atlas.cells.distinct()
        assertEquals(ColdBreathScript.words.map { it.text }.distinct().size, cells.size)
        for ((i, a) in cells.withIndex()) {
            for (b in cells.drop(i + 1)) {
                val apart =
                    a.x + a.width <= b.x ||
                        b.x + b.width <= a.x ||
                        a.y + a.height <= b.y ||
                        b.y + b.height <= a.y
                assertTrue(apart, "cells at ${a.x},${a.y} and ${b.x},${b.y}")
            }
        }
    }

    // The mesh and the breath must gather by the same noise as the word shader.
    @Test
    fun aLineOfNoiseIsTheNoiseAtEachOfItsPoints() {
        val value = ColdBreathNoise::value
        // Steps under and over one square of the noise, and lines far from the start.
        for (step in listOf(.26f, 1.83f)) {
            val across = FloatArray(40) { -3.4f + it * step }
            val line = NoiseRow(across.size)
            val grain = FractalRow(across.size)
            across.forEachIndexed { point, x ->
                line.place(point, x)
                grain.place(point, x)
            }
            val values = FloatArray(across.size)
            val grains = FloatArray(across.size)
            for (y in listOf(-2.7f, .2f, 517.7f)) {
                line.read(y, across.size, values)
                grain.read(y, across.size, grains)
                across.forEachIndexed { point, x ->
                    assertEquals(value(x, y), values[point], .0001f)
                    val fractal =
                        .55f * value(x, y) +
                            .3f * value(x * 2.1f + 7.3f, y * 2.1f + 7.3f) +
                            .15f * value(x * 4.3f + 3.1f, y * 4.3f + 3.1f)
                    assertEquals(fractal, grains[point], .0001f)
                }
            }
        }
    }

    @Test
    fun aSpaceHasAWidth() = withLettering {
        val line = ColdBreathScript.lines[0].words
        var words = 0f
        for (word in line) words += film.wordWidth(word)
        val spaces = film.captionWidth(0) - words * film.captionSize / film.hangSize

        assertTrue(spaces > film.captionSize * .15f * (line.size - 1), "$spaces")
    }
}
