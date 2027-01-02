package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SoapDropColors
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SoapDropFilmedPictureTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun theFilmPaintedIntoThePictureLooksLikeTheFilmOverIt() = runTest {
        for (wide in listOf(false, true)) {
            for (colours in listOf(SoapDropColors.Light, SoapDropColors.Dark)) {
                val state = if (wide) testState(803f, 300f) else testState()
                val image = readSoapPicture(wide)
                val painter = SoapDropPainter()
                val over = painter.drawn(state, image, wide, colours)
                painter.paintFilm(state, image, pictureHorizon(wide), colours)
                val inside = painter.drawn(state, image, wide, colours)

                val apart = apart(over, inside)
                assertTrue(apart.max() > 0, "the painted picture was not used")
                assertTrue(apart.average() < 1.5, "mean ${apart.average()}")
                // The glass of the chips bends the photo, and the film is now part of it.
                val seen = apart.count { it > 4 }
                assertTrue(seen < apart.size / 50, "$seen pixels apart")
                assertTrue(apart.max() <= 24, "most ${apart.max()}")
            }
        }
    }

    @Test
    fun anOpenHoleIsDrawnWithTheFilmOnItsOwn() = runTest {
        val image = readSoapPicture(false)
        val plain = SoapDropPainter()
        val painted = SoapDropPainter()
        painted.paintFilm(testState(), image, pictureHorizon(false), SoapDropColors.Light)
        val state = testState()
        state.touch(200f, 400f)
        state.lift(200f, 400f)
        state.run(.3f)
        assertTrue(state.holes.isNotEmpty())

        val apart =
            apart(
                plain.drawn(state, image, false, SoapDropColors.Light),
                painted.drawn(state, image, false, SoapDropColors.Light),
            )
        assertEquals(0, apart.max())
    }

    private fun SoapDropPainter.drawn(
        state: SoapDropState,
        image: ImageBitmap,
        wide: Boolean,
        colours: SoapDropColors,
    ): IntArray {
        val width = state.width.toInt()
        val height = state.height.toInt()
        val out = ImageBitmap(width, height)
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            Canvas(out),
            Size(width.toFloat(), height.toFloat()),
        ) {
            draw(state, image, pictureHorizon(wide), colours, 1f)
        }
        return IntArray(width * height).also { out.readPixels(it) }
    }

    private fun apart(a: IntArray, b: IntArray) =
        IntArray(a.size) { i ->
            maxOf(
                abs((a[i] shr 16 and 0xff) - (b[i] shr 16 and 0xff)),
                abs((a[i] shr 8 and 0xff) - (b[i] shr 8 and 0xff)),
                abs((a[i] and 0xff) - (b[i] and 0xff)),
            )
        }
}
