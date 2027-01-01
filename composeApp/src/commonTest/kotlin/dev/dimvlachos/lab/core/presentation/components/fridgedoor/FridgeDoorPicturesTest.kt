package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val Stages = listOf(320 to 480, 360 to 640, 411 to 790, 640 to 270, 780 to 270, 600 to 900)

class FridgeDoorPicturesTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun thePicturesDecodeAtTheirSizesAndAreOpaque() = runTest {
        val sizes =
            mapOf(
                "shelves-light.jpg" to (1030 to 1975),
                "shelves-dark.jpg" to (1030 to 1975),
                "wide-light.jpg" to (1950 to 675),
                "wide-dark.jpg" to (1950 to 675),
                "lake.jpg" to (1089 to 1011),
            )
        for ((name, size) in sizes) {
            val picture = readFridgePicture(name)

            assertEquals(size, picture.width to picture.height, name)
            assertTrue(picture.pixels().all { it ushr 24 == 255 }, "$name is not opaque")
        }
    }

    @Test
    fun theStretchHasNoEmptyOrReversedPiece() {
        for ((width, height) in Stages) {
            val layout = FridgeDoorLayout(width.toFloat(), height.toFloat())

            assertRises(layout.cutsX, width, "$width x $height across")
            assertRises(layout.cutsY, height, "$width x $height down")
        }
    }

    @Test
    fun theStretchFillsEveryStage() = runTest {
        for ((width, height) in Stages) {
            val wide = width > height
            val picture = readFridgePicture(fridgeInteriorName(dark = false, wide = wide))

            val stretched = stretchFridgeInterior(picture, width * 2, height * 2, density = 2f)

            assertEquals(width * 2 to height * 2, stretched.width to stretched.height)
            assertTrue(stretched.pixels().all { it ushr 24 == 255 }, "$width x $height has a gap")
        }
    }

    @Test
    fun atTheSizeItWasMadeForTheStretchIsThePicture() = runTest {
        for (wide in listOf(false, true)) {
            for (dark in listOf(false, true)) {
                val name = fridgeInteriorName(dark, wide)
                val picture = readFridgePicture(name)

                val stretched =
                    stretchFridgeInterior(picture, picture.width, picture.height, density = 2.5f)

                val expected = picture.pixels()
                val actual = stretched.pixels()
                val worst = expected.indices.maxOf { difference(expected[it], actual[it]) }
                assertTrue(worst <= 3, "$name differs by $worst")
            }
        }
    }

    private fun assertRises(cuts: FloatArray, end: Int, what: String) {
        assertEquals(0f, cuts.first(), what)
        assertEquals(end.toFloat(), cuts.last(), what)
        for (i in 1 until cuts.size) {
            assertTrue(cuts[i] > cuts[i - 1], "$what: ${cuts.toList()}")
        }
    }

    private fun ImageBitmap.pixels() = IntArray(width * height).also { readPixels(it) }

    private fun difference(a: Int, b: Int): Int =
        maxOf(
            abs((a shr 16 and 0xff) - (b shr 16 and 0xff)),
            abs((a shr 8 and 0xff) - (b shr 8 and 0xff)),
            abs((a and 0xff) - (b and 0xff)),
        )
}
