package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.resources.Res
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.decodeToImageBitmap

class VanishingGlassImagesTest {
    @Test
    fun eachImageDecodesAtItsSizeAndIsOpaque() = runTest {
        val sizes =
            mapOf(
                "photo.jpg" to (900 to 1200),
                "clean.jpg" to (900 to 1200),
                "glass.jpg" to (632 to 356),
                "ground.png" to (900 to 1200),
            )
        for ((name, size) in sizes) {
            val image = read(name)

            assertEquals(size, image.width to image.height, name)
            assertTrue(image.pixels().all { it ushr 24 == 255 }, "$name is not opaque")
        }
    }

    @Test
    fun theCleanPhotoDiffersOnlyWhereEachOwnerCleans() = runTest {
        val photo = read("photo.jpg").pixels()
        val clean = read("clean.jpg").pixels()
        val outside = IntArray(GlassObject.entries.size)

        for (y in 0 until 1200) {
            for (x in 0 until 900) {
                val i = y * 900 + x
                if (difference(photo[i], clean[i]) <= 6) continue
                val owner = ownerOf((x + .5f) / 900, (y + .5f) / 1200)
                val (xs, ys) = Areas.getValue(owner)
                if (x !in xs || y !in ys) outside[owner.ordinal]++
            }
        }

        assertTrue(outside.all { it <= 10 }, "Pixels changed outside: ${outside.toList()}")
    }

    @Test
    fun theCoverMasksAreClearOutsideTheFigures() = runTest {
        val images = loadVanishingGlassImages()
        val ground = read("ground.png").pixels()

        for (cell in GlassCells) {
            val cover = images.covers[cell.owner.ordinal]
            assertEquals(cell.width to cell.height, cover.width to cover.height)
            val alpha = cover.pixels()
            for (y in 0 until cell.height) {
                for (x in 0 until cell.width) {
                    val at = y * cell.width + x
                    val edge = x == 0 || y == 0 || x == cell.width - 1 || y == cell.height - 1
                    if (edge) assertEquals(0, alpha[at] ushr 24, "${cell.owner} at $x, $y")
                }
            }
            assertTrue(alpha.count { it ushr 24 > 110 } > 10_000, "${cell.owner} has no figure")
        }
        for (y in 0 until 1200) {
            for (x in 0 until 900) {
                val inACell = GlassCells.any {
                    x in it.left until it.left + it.width && y in it.top until it.top + it.height
                }
                if (!inACell) assertEquals(0, ground[y * 900 + x] shr 8 and 0xff, "at $x, $y")
            }
        }
    }

    @Test
    fun theLightTileRepeatsWithoutASeam() = runTest {
        val light = loadVanishingGlassImages().light
        val pixels = light.pixels()
        val w = light.width
        val h = light.height
        fun at(x: Int, y: Int) = pixels[y * w + x]

        var across = 0
        var acrossSeam = 0
        for (y in 0 until h) {
            for (x in 1 until w) across = maxOf(across, difference(at(x - 1, y), at(x, y)))
            acrossSeam = maxOf(acrossSeam, difference(at(w - 1, y), at(0, y)))
        }
        var down = 0
        var downSeam = 0
        for (x in 0 until w) {
            for (y in 1 until h) down = maxOf(down, difference(at(x, y - 1), at(x, y)))
            downSeam = maxOf(downSeam, difference(at(x, h - 1), at(x, 0)))
        }

        assertTrue(acrossSeam <= across, "seam $acrossSeam across, $across inside")
        assertTrue(downSeam <= down, "seam $downSeam down, $down inside")
        assertTrue(across > 0 && down > 0, "the tile is flat")
    }

    private suspend fun read(name: String): ImageBitmap =
        Res.readBytes("files/vanishingglass/$name").decodeToImageBitmap()

    private fun ImageBitmap.pixels() = IntArray(width * height).also { readPixels(it) }

    private fun difference(a: Int, b: Int): Int =
        maxOf(
            abs((a shr 16 and 0xff) - (b shr 16 and 0xff)),
            abs((a shr 8 and 0xff) - (b shr 8 and 0xff)),
            abs((a and 0xff) - (b and 0xff)),
        )

    private companion object {
        val Areas =
            mapOf(
                GlassObject.PasserBy to (632 until 900 to (450 until 887)),
                GlassObject.Umbrella to (0 until 656 to (404 until 743)),
                GlassObject.TrashCan to (0 until 638 to (740 until 1183)),
            )
    }
}
