package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val Words = listOf("morning.", "mother's", "You", "kettle", "cheddar.")

private const val Scale = 3

private class Alphas(val width: Int, val height: Int, private val pixels: IntArray) {
    operator fun get(x: Int, y: Int): Int = pixels[y * width + x] ushr 24

    fun strongest(): Int = pixels.maxOf { it ushr 24 }

    fun centre(x: Int): Float? {
        var sum = 0f
        var count = 0
        for (y in 0 until height) {
            if (get(x, y) <= 127) continue
            sum += y
            count++
        }
        return if (count == 0) null else sum / count / Scale
    }
}

private fun Lettering.drawn(
    word: SpokenWord,
    draw: (Canvas) -> Unit,
): Alphas {
    val cell = atlas.cells[word.id]
    val image = ImageBitmap(cell.width * Scale, cell.height * Scale)
    val canvas = Canvas(image)
    canvas.scale(Scale.toFloat(), Scale.toFloat())
    draw(canvas)
    val pixels = IntArray(image.width * image.height)
    image.readPixels(pixels)
    return Alphas(image.width, image.height, pixels)
}

private fun Lettering.plain(word: SpokenWord): Alphas {
    val cell = atlas.cells[word.id]
    return drawn(word) { canvas ->
        canvas.drawImageRect(
            atlas.crisp,
            IntOffset(cell.x * 2, cell.y * 2),
            IntSize(cell.width * 2, cell.height * 2),
            IntOffset.Zero,
            IntSize(cell.width, cell.height),
            Paint(),
        )
    }
}

private fun Lettering.letters(
    word: SpokenWord,
    shader: PixelShader?,
    thin: Float,
    extras: Float = 0f,
): Alphas {
    val corner = Offset(CellPadding, film.hangSize + CellPadding)
    val pose =
        WordPose().apply {
            x = corner.x
            y = corner.y
            scaleX = 1f
            scaleY = 1f
            forming = 1f
            alpha = 1f
            gone = thin
            age = 1f
            flight = if (extras > 0f) .5f else 0f
        }
    val letters = ColdBreathLetters(atlas, film.hangSize)
    return drawn(word) { letters.draw(it, shader, word, pose, cold = 1f, time = 2.3f, extras) }
}

class ColdBreathShadersTest {
    private fun bothPaths(check: Lettering.(SpokenWord, PixelShader?, String) -> Unit) =
        withLettering {
            val shader = assertNotNull(compilePixelShader(ColdBreathWordShader), "it compiles")
            for (text in Words) {
                check(word(text), shader, "$text, shader")
                check(word(text), null, "$text, mesh")
            }
        }

    @Test
    fun aFormedWordIsItsCrispCell() = bothPaths { word, shader, name ->
        val expected = plain(word)
        val actual = letters(word, shader, thin = 0f)

        assertTrue(expected.strongest() > 250, name)
        for (y in 0 until expected.height) {
            for (x in 0 until expected.width) {
                val off = abs(expected[x, y] - actual[x, y])
                assertTrue(off <= 2, "$name is $off off at $x,$y")
            }
        }
    }

    // The squiggle check: warming letters may soften and rise, but never bend.
    @Test
    fun aThinningWordStaysUpright() = bothPaths { word, shader, name ->
        val crisp = plain(word)
        val thinned = letters(word, shader, thin = .1f)

        var inked = 0
        val moved = ArrayList<Float>()
        for (x in 0 until crisp.width) {
            val before = crisp.centre(x) ?: continue
            inked++
            val after = thinned.centre(x) ?: continue
            moved += after + .1f * 7f - before
        }
        assertTrue(moved.size >= inked * .95f, "$name keeps ${moved.size} of $inked columns")
        val middle = moved.sorted()[moved.size / 2]
        val off = moved.map { abs(it - middle) }.sorted()
        val most = off[((off.size - 1) * .8f).roundToInt()]
        assertTrue(most <= .5f, "$name bends by $most dp")
    }

    @Test
    fun halfThinnedNothingIsLeftToReadAndThinnedOutNothingAtAll() =
        bothPaths { word, shader, name ->
            assertTrue(letters(word, shader, thin = .5f).strongest() <= 127, name)
            assertTrue(letters(word, shader, thin = 1f).strongest() == 0, name)
            assertTrue(letters(word, shader, thin = 1f, extras = 1f).strongest() == 0, name)
        }
}
