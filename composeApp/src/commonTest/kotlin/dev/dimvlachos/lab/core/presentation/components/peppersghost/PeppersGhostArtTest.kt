package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.decodeToImageBitmap

class PeppersGhostArtTest {
    init {
        registerComposeGraphics()
    }

    private suspend fun picture(name: String): ImageBitmap =
        Res.readBytes("files/peppersghost/$name.webp").decodeToImageBitmap()

    private fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }

    private fun ImageBitmap.at(x: Int, y: Int): Int =
        IntArray(1).also { readPixels(it, x, y, 1, 1) }[0]

    @Test
    fun thePicturesDecodeAtTheirSizesAndAreOpaque() = runTest {
        val sizes =
            listOf(
                "chair_studio" to (960 to 883),
                "chair_lamp" to (960 to 883),
                "chair_side" to (960 to 883),
                "room_evening" to (1009 to 1132),
                "room_lamp" to (1009 to 1132),
            )
        for ((name, size) in sizes) {
            val image = picture(name)
            assertEquals(size, image.width to image.height, name)
            assertTrue(image.pixels().all { it ushr 24 == 255 }, "$name is opaque")
        }
    }

    @Test
    fun theSeatIsSolidAndTheCornerIsClear() = runTest {
        // The studio picture's blue channel is the chair's alpha.
        val studio = picture("chair_studio")
        assertEquals(255, studio.at(560, 400) and 255)
        assertEquals(0, studio.at(0, 0) and 255)
    }

    @Test
    fun rawValuesSurviveDecoding() = runTest {
        val texels =
            mapOf(
                "chair_studio" to
                    listOf(
                        Triple(560, 400, 0xC2A0FF),
                        Triple(330, 400, 0x4B56FF),
                        Triple(600, 560, 0xAE40FF),
                        Triple(200, 330, 0xC047FF),
                    ),
                "chair_lamp" to
                    listOf(
                        Triple(560, 400, 0xCD8D00),
                        Triple(330, 400, 0x304500),
                        Triple(600, 560, 0xA23C00),
                        Triple(200, 330, 0xB94700),
                    ),
                "chair_side" to
                    listOf(
                        Triple(225, 77, 0x8B5E00),
                        Triple(521, 77, 0x73C100),
                        Triple(330, 400, 0x006800),
                        Triple(720, 520, 0x000000),
                    ),
            )
        for ((name, expected) in texels) {
            val image = picture(name)
            for ((x, y, rgb) in expected) {
                assertEquals(rgb, image.at(x, y) and 0xFFFFFF, "$name at $x, $y")
            }
        }
    }
}
