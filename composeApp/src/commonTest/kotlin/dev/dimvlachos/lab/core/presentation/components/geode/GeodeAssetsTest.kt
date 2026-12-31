package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.resources.Res
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

private val Names =
    listOf("normal", "height", "id", "agate", "skin", "sand") +
        List(10) { "photo_$it" } +
        List(5) { "album_$it" } +
        List(5) { "face_$it" }

private fun sizeOf(name: String): Pair<Int, Int> =
    when {
        name in listOf("normal", "height", "id", "agate") -> 992 to 1400
        name == "skin" -> 1024 to 1024
        name == "sand" -> 520 to 520
        name.startsWith("photo") -> 512 to 640
        name.startsWith("album") -> 512 to 430
        else -> 672 to 948
    }

@OptIn(ExperimentalResourceApi::class)
private suspend fun decoded(name: String): ImageBitmap =
    Res.readBytes("files/geode/$name.webp").decodeToImageBitmap()

private fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }

private fun Int.red(): Int = this shr 16 and 255

private fun Int.green(): Int = this shr 8 and 255

private fun Int.blue(): Int = this and 255

private fun apart(a: Int, b: Int): Int =
    maxOf(abs(a.red() - b.red()), abs(a.green() - b.green()), abs(a.blue() - b.blue()))

// The same sum over dwebp's own decoding of the file.
private fun hashOfColours(pixels: IntArray): Int {
    var hash = 1
    for (p in pixels) {
        hash = 31 * hash + p.red()
        hash = 31 * hash + p.green()
        hash = 31 * hash + p.blue()
    }
    return hash
}

private fun ImageBitmap.sample(at: Float, down: Float, channel: (Int) -> Int): Float {
    val x = at * width - .5f
    val y = down * height - .5f
    val left = x.toInt()
    val top = y.toInt()
    val pixel = IntArray(4).also { readPixels(it, left, top, 2, 2) }
    val fx = x - left
    val fy = y - top
    val upper = channel(pixel[0]) * (1 - fx) + channel(pixel[1]) * fx
    val lower = channel(pixel[2]) * (1 - fx) + channel(pixel[3]) * fx
    return upper * (1 - fy) + lower * fy
}

class GeodeAssetsTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun everyPictureHasItsSizeAndNoClearPixel() = runTest {
        for (name in Names) {
            val image = decoded(name)

            assertEquals(sizeOf(name), image.width to image.height, name)
            assertTrue(image.pixels().all { it ushr 24 == 255 }, "$name is opaque")
        }
    }

    @Test
    fun theyWeighNoMoreThanAllowed() = runTest {
        val bytes = Names.sumOf { Res.readBytes("files/geode/$it.webp").size }

        assertTrue(bytes <= 3_200_000, "$bytes bytes")
    }

    @Test
    fun theLosslessMapsDecodeToTheSamePixelsEverywhere() = runTest {
        assertEquals(1480785235, hashOfColours(decoded("normal").pixels()), "normal")
        assertEquals(1329153586, hashOfColours(decoded("height").pixels()), "height")
        assertEquals(-1603501673, hashOfColours(decoded("id").pixels()), "id")
    }

    @Test
    fun theIdMapHoldsOnlyCrystalsAndFacetsThatExist() = runTest {
        val codes = decoded("id").pixels().mapTo(HashSet()) { it.red() }

        assertTrue(codes.all { it / 16 <= 10 && it % 16 <= 8 }, "$codes")
        assertEquals((0..10).toSet(), codes.mapTo(HashSet()) { it / 16 })
    }

    // Lossy, so each side of the border is near the other one and not equal to it.
    @Test
    fun theSandsBorderRepeatsItsOppositeSide() = runTest {
        val sand = decoded("sand").pixels()
        fun at(x: Int, y: Int) = sand[y * 520 + x]
        var border = 0
        var neighbours = 0
        var worst = 0
        var count = 0
        for (i in 0 until 520) {
            for (k in 0 until 8) {
                val down = apart(at(i, k), at(i, k + 512))
                val across = apart(at(k, i), at(k + 512, i))
                border += down + across
                worst = maxOf(worst, down, across)
                neighbours += apart(at(i, 100 + k), at(i, 101 + k)) * 2
                count += 2
            }
        }

        assertTrue(border / count.toFloat() < 8f, "mean ${border / count.toFloat()}")
        assertTrue(worst <= 24, "worst $worst")
        assertTrue(border * 3 < neighbours, "nearer than the grains next to each other are")
    }

    @Test
    fun theSkinRunsAcrossTheHingeLineWithoutAStep() = runTest {
        val skin = decoded("skin")
        for (step in -16..16) {
            val x = step * .05f
            fun colourAt(y: Float): List<Float> {
                val z = GeodeShape.Depth * sqrt((1f - x * x).coerceAtLeast(0f))
                var reach = 1f
                repeat(12) { reach /= GeodeShape.rho(x * reach, y * reach, z * reach) }
                val at = GeodeShape.skinAt(x * reach, y * reach, z * reach)
                return listOf(
                        { p: Int -> p.red() },
                        { p: Int -> p.green() },
                        { p: Int -> p.blue() },
                    )
                    .map { skin.sample(at.x, at.y, it) }
            }
            val above = colourAt(-.001f)
            val below = colourAt(.001f)

            assertTrue(abs(above[0] - below[0]) < 24f, "albedo at x $x: $above, $below")
            assertTrue(abs(above[1] - below[1]) < 24f, "x bump at x $x: $above, $below")
            // The bump down is kept in the map's frame, where the two halves mirror each other.
            assertTrue(abs(above[2] + below[2] - 255f) < 24f, "y bump at x $x: $above, $below")
        }
    }

    @Test
    fun theMapsComeWithTheirSmallerCopies() = runTest {
        val maps = assertNotNull(loadGeodeMaps())

        for (small in listOf(maps.normalSmall, maps.heightSmall, maps.agateSmall)) {
            assertEquals(248 to 350, small.width to small.height)
        }
        assertEquals(256 to 256, maps.skinSmall.width to maps.skinSmall.height)
        assertEquals(920 to 520, maps.sand.width to maps.sand.height)

        val full = maps.height.pixels()
        val expected = (0 until 16).sumOf { full[(it / 4) * 992 + it % 4].red() } / 16f
        assertTrue(abs(maps.heightSmall.pixels()[0].red() - expected) <= 1f)
    }

    // Each sand level wraps on its own: its border is its own far side.
    @Test
    fun eachSandLevelHasItsOwnWrappedBorder() = runTest {
        val sand = assertNotNull(loadGeodeMaps()).sand.pixels()
        for ((left, side) in listOf(520 to 256, 784 to 128)) {
            fun at(x: Int, y: Int) = sand[y * 920 + left + x]
            for (i in 0 until side + 8) {
                for (k in 0 until 4) {
                    assertEquals(at(k + side, i), at(k, i), "$side left")
                    assertEquals(at(i, 4 + k), at(i, side + 4 + k), "$side below")
                }
            }
        }
    }

    @Test
    fun aMapThatCannotBeReadGivesNoMaps() = runTest {
        val maps = loadGeodeMaps { path ->
            if (path.endsWith("id.webp")) error("gone") else Res.readBytes(path)
        }

        assertNull(maps)
    }

    @Test
    fun thePhotosStandInOneAtlasAndAHalfSizeCopy() = runTest {
        val files = List(10) { "files/geode/photo_$it.webp" }

        val photos = loadGeodePhotos(files)

        assertEquals(1920 to 960, photos.full.width to photos.full.height)
        assertEquals(960 to 480, photos.half.width to photos.half.height)
        val atlas = photos.full.pixels()
        val photo = decoded("photo_7").pixels()
        // The third cell of the second row, three quarters the size of the photo.
        fun cell(x: Int, y: Int) = atlas[(480 + y) * 1920 + 2 * 384 + x]
        for ((x, y) in listOf(30 to 60, 192 to 240, 300 to 420)) {
            val mean =
                (0 until 16).sumOf {
                    photo[(y * 4 / 3 + it / 4 - 1) * 512 + x * 4 / 3 + it % 4 - 1].green()
                } / 16
            assertTrue(abs(cell(x, y).green() - mean) < 30, "at $x, $y")
        }
    }

    @Test
    fun aMissingPhotoLeavesItsCellClearAndTheOthersIn() = runTest {
        val files =
            List(10) { if (it == 3) "files/geode/none.webp" else "files/geode/photo_$it.webp" }

        val photos = loadGeodePhotos(files)

        val atlas = photos.full.pixels()
        assertEquals(0, atlas[240 * 1920 + 3 * 384 + 192] ushr 24)
        assertEquals(255, atlas[240 * 1920 + 2 * 384 + 192] ushr 24)
        assertEquals(255, atlas[240 * 1920 + 4 * 384 + 192] ushr 24)
    }
}
