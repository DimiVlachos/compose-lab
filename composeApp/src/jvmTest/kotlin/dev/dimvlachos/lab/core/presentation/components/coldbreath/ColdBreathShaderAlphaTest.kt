package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

// Android cuts a shader's colour down to its alpha, and Skia here does not. So the pixels are read
// as the shader left them, premultiplied.
class ColdBreathShaderAlphaTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private fun ImageBitmap.assertNoColourOverAlpha(what: String): Int {
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        val bytes = assertNotNull(asSkiaBitmap().readPixels(info, width * 4, 0, 0))
        var shown = 0
        for (at in bytes.indices step 4) {
            val alpha = bytes[at + 3].toInt() and 255
            if (alpha > 0) shown++
            for (channel in 0 until 3) {
                val colour = bytes[at + channel].toInt() and 255
                assertTrue(colour <= alpha, "$what: $colour over an alpha of $alpha")
            }
        }
        return shown
    }

    @Test
    fun theWordShaderNeverGivesMoreColourThanAlpha() = withLettering {
        val shader = assertNotNull(compilePixelShader(ColdBreathWordShader), "it compiles")
        val letters = ColdBreathLetters(atlas, film.hangSize)
        var shown = 0
        for (text in listOf("morning.", "You", "cheddar.")) {
            val word = word(text)
            val cell = atlas.cells[word.id]
            for (formed in listOf(.2f, .6f, 1f)) {
                for (thinned in listOf(0f, .2f, .45f, .8f)) {
                    for (fallen in listOf(0f, .5f, 1f)) {
                        val image = ImageBitmap(cell.width, cell.height)
                        val pose =
                            WordPose().apply {
                                x = CellPadding
                                y = film.hangSize + CellPadding
                                scaleX = 1f
                                scaleY = 1f
                                forming = formed
                                alpha = 1f
                                gone = thinned
                                age = 1f
                                flight = fallen
                            }
                        letters.draw(Canvas(image), shader, word, pose, cold = 1f, time = 2.3f)
                        shown += image.assertNoColourOverAlpha("$text $formed $thinned $fallen")
                    }
                }
            }
        }
        assertTrue(shown > 10_000, "$shown")
    }

    @Test
    fun theAirShaderNeverGivesMoreColourThanAlpha() = runTest {
        val film = ColdBreathFilm(214f, 200f) { text, size -> text.length * size * .52f }
        val painting =
            ColdBreathPainting(
                film,
                readColdBreathPictures(wide = false, EmptyCoroutineContext),
            )
        val shader = assertNotNull(compilePixelShader(ColdBreathAirShader), "it compiles")
        for (chill in listOf(0f, .5f, 1f)) {
            val image = ImageBitmap(film.width.toInt(), film.height.toInt())
            painting.drawAir(Canvas(image), shader, chill, time = 7.3f, snow = 1f, density = 1f)
            assertTrue(image.assertNoColourOverAlpha("air at $chill") > 0)
        }
    }
}
