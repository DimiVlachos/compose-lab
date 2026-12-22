package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

class PinholeRoomStreetTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private fun painted(width: Int, height: Int): ImageBitmap {
        val street = PinholeStreet()
        street.paintNow(width.toFloat(), height.toFloat(), 1f)
        val canvas = Canvas2D.create(width, height)
        street.draw(canvas, width / 2f, height / 2f, 1f, 0f, 0f)
        return canvas.bitmap
    }

    @Test
    fun onAWideStageTheWholeStreetShowsFromTheSkyToTheRoad() {
        val width = 780
        val height = 270
        val pixels = painted(width, height).toPixelMap()
        // The road's place, in a street as tall as the stage's 360 units.
        val road = (height / 2 + 115 * height / 360f).roundToInt()
        val across = (1..19).map { pixels[width * it / 20, road] }
        val grey = across.count { abs(it.red - it.green) < .08f && abs(it.green - it.blue) < .08f }
        assertTrue(grey >= 17, "the road: $grey of ${across.size} grey")
        val sky = pixels[width / 10, 4]
        assertTrue(sky.blue > sky.red + .1f, "the sky: $sky")
    }
}
