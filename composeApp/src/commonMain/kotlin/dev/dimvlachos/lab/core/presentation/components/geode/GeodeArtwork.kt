package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.graphics.ImageBitmap
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.resources.Res
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val Folder = "files/geode"

// The sand's grains repeat every 512 px, inside a 4 px border that holds the far side.
internal const val SandSide = 512
internal const val SandBorder = 4
internal const val SandHalfLeft = SandSide + 2 * SandBorder
internal const val SandQuarterLeft = SandHalfLeft + SandSide / 2 + 2 * SandBorder
private const val SandStripWidth = SandQuarterLeft + SandSide / 4 + 2 * SandBorder
private const val SandStripHeight = SandSide + 2 * SandBorder

internal const val PhotoCellWidth = 384
internal const val PhotoCellHeight = 480
internal const val PhotoColumns = 5
private const val PhotoRows = 2

// The simple version's skin is half the file's size: it has no smaller copies to stop the grain
// shimmering as a small pebble.
private const val SimpleSkinSide = 512

private val Log = Logger.withTag("Geode")

// Sent to the GPU as it is made, not on the frame that first draws it. The work between one
// picture and the next keeps the uploads apart.
internal fun ImageBitmap.sent(): ImageBitmap = also { it.prepareToDraw() }

// The small ones stand in for the mipmaps a shader's images don't have. sand holds its full,
// half and quarter sizes side by side.
internal class GeodeMaps(
    val normal: ImageBitmap,
    val normalSmall: ImageBitmap,
    val height: ImageBitmap,
    val heightSmall: ImageBitmap,
    val id: ImageBitmap,
    val agate: ImageBitmap,
    val agateSmall: ImageBitmap,
    val skin: ImageBitmap,
    val skinSmall: ImageBitmap,
    val sand: ImageBitmap,
)

// The half size is for the crystals' slanted sides. A photo that couldn't be read leaves its
// cell clear.
internal class GeodePhotos(val full: ImageBitmap, val half: ImageBitmap)

internal suspend fun loadGeodeMaps(
    read: suspend (String) -> ByteArray = { Res.readBytes(it) },
): GeodeMaps? =
    withContext(Dispatchers.Default) {
        try {
            suspend fun map(name: String): ImageBitmap = decode(read("$Folder/$name.webp"))
            val normal = map("normal").sent()
            val height = map("height").sent()
            val agate = map("agate").sent()
            val skin = map("skin").sent()
            GeodeMaps(
                normal = normal,
                normalSmall = quarterOf(normal).sent(),
                height = height,
                heightSmall = quarterOf(height).sent(),
                id = map("id").sent(),
                agate = agate,
                agateSmall = quarterOf(agate).sent(),
                skin = skin,
                skinSmall = quarterOf(skin).sent(),
                sand = sandStrip(map("sand")).sent(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(e) { "The stone's maps couldn't be read" }
            null
        }
    }

// What the version without shaders draws from: the faces lit beforehand in GeodeFaceLights' order,
// the skin in plain colour, a plain tile of sand and what it works out for itself.
internal class GeodeSimpleMaps(
    val faces: List<ImageBitmap>,
    val skin: GeodeSkin,
    val sand: ImageBitmap,
    val art: GeodeSimpleArt = GeodeSimpleArt(),
)

internal suspend fun loadGeodeSimpleMaps(
    read: suspend (String) -> ByteArray = { Res.readBytes(it) },
): GeodeSimpleMaps? =
    withContext(Dispatchers.Default) {
        try {
            suspend fun map(name: String): ImageBitmap = decode(read("$Folder/$name.webp"))
            val skin = map("skin")
            GeodeSimpleMaps(
                faces = List(GeodeFaceLights.size) { map("face_$it").sent() },
                skin =
                    litSkin(
                        shrink(skin.pixels(), skin.width, skin.height, skin.width / SimpleSkinSide),
                        SimpleSkinSide,
                    ),
                sand = plainSand(map("sand")).sent(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(e) { "The stone's pictures couldn't be read" }
            null
        }
    }

private fun plainSand(tile: ImageBitmap): ImageBitmap {
    val full = tile.pixels()
    val inner =
        IntArray(SandSide * SandSide) {
            full[(it / SandSide + SandBorder) * tile.width + it % SandSide + SandBorder]
        }
    return imageBitmapOf(shrink(inner, SandSide, SandSide, 2), SandSide / 2, SandSide / 2)
}

// One at a time, so only one full photo is decoded at once.
internal suspend fun loadGeodePhotos(
    files: List<String>,
    read: suspend (String) -> ByteArray = { Res.readBytes(it) },
): GeodePhotos =
    withContext(Dispatchers.Default) {
        val width = PhotoCellWidth * PhotoColumns
        val height = PhotoCellHeight * PhotoRows
        val atlas = IntArray(width * height)
        files.forEachIndexed { i, file ->
            ensureActive()
            try {
                val photo = decode(read(file))
                val left = i % PhotoColumns * PhotoCellWidth
                val top = i / PhotoColumns * PhotoCellHeight
                photo.scaleInto(atlas, width, left, top)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(e) { "A photo couldn't be read: $file" }
            }
        }
        GeodePhotos(
            full = imageBitmapOf(atlas, width, height).sent(),
            half = imageBitmapOf(shrink(atlas, width, height, 2), width / 2, height / 2).sent(),
        )
    }

// One picture at its own size: a cover, or the lifted photo.
internal suspend fun loadGeodePicture(
    file: String,
    read: suspend (String) -> ByteArray = { Res.readBytes(it) },
): ImageBitmap? =
    withContext(Dispatchers.Default) {
        try {
            decode(read(file)).sent()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(e) { "A picture couldn't be read: $file" }
            null
        }
    }

@OptIn(ExperimentalResourceApi::class)
private fun decode(bytes: ByteArray): ImageBitmap = bytes.decodeToImageBitmap().also { it.freeze() }

private fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }

private fun quarterOf(image: ImageBitmap): ImageBitmap =
    imageBitmapOf(
        shrink(image.pixels(), image.width, image.height, 4),
        image.width / 4,
        image.height / 4,
    )

// Each pixel the mean of a factor × factor block.
private fun shrink(pixels: IntArray, width: Int, height: Int, factor: Int): IntArray {
    val w = width / factor
    val h = height / factor
    val count = factor * factor
    val half = count / 2
    return IntArray(w * h) { at ->
        val left = at % w * factor
        val top = at / w * factor
        var a = half
        var r = half
        var g = half
        var b = half
        for (y in top until top + factor) {
            for (x in left until left + factor) {
                val p = pixels[y * width + x]
                a += p ushr 24
                r += p shr 16 and 255
                g += p shr 8 and 255
                b += p and 255
            }
        }
        (a / count shl 24) or (r / count shl 16) or (g / count shl 8) or (b / count)
    }
}

private fun sandStrip(tile: ImageBitmap): ImageBitmap {
    val full = tile.pixels()
    val strip = IntArray(SandStripWidth * SandStripHeight)
    for (y in 0 until tile.height) {
        full.copyInto(strip, y * SandStripWidth, y * tile.width, (y + 1) * tile.width)
    }
    var side = SandSide
    var level =
        IntArray(side * side) {
            full[(it / side + SandBorder) * tile.width + it % side + SandBorder]
        }
    for (left in intArrayOf(SandHalfLeft, SandQuarterLeft)) {
        level = shrink(level, side, side, 2)
        side /= 2
        for (y in 0 until side + 2 * SandBorder) {
            for (x in 0 until side + 2 * SandBorder) {
                strip[y * SandStripWidth + left + x] =
                    level[(y - SandBorder).mod(side) * side + (x - SandBorder).mod(side)]
            }
        }
    }
    return imageBitmapOf(strip, SandStripWidth, SandStripHeight)
}

// Into one cell of the atlas, blending the four nearest pixels.
private fun ImageBitmap.scaleInto(atlas: IntArray, atlasWidth: Int, left: Int, top: Int) {
    val from = pixels()
    val across = width / PhotoCellWidth.toFloat()
    val down = height / PhotoCellHeight.toFloat()
    for (y in 0 until PhotoCellHeight) {
        val sy = ((y + .5f) * down - .5f).coerceIn(0f, height - 1f)
        val y0 = sy.toInt()
        val y1 = minOf(y0 + 1, height - 1)
        val fy = sy - y0
        for (x in 0 until PhotoCellWidth) {
            val sx = ((x + .5f) * across - .5f).coerceIn(0f, width - 1f)
            val x0 = sx.toInt()
            val x1 = minOf(x0 + 1, width - 1)
            val fx = sx - x0
            val a = from[y0 * width + x0]
            val b = from[y0 * width + x1]
            val c = from[y1 * width + x0]
            val d = from[y1 * width + x1]
            var mixed = 0xFF shl 24
            for (shift in intArrayOf(16, 8, 0)) {
                val upper = (a shr shift and 255) * (1 - fx) + (b shr shift and 255) * fx
                val lower = (c shr shift and 255) * (1 - fx) + (d shr shift and 255) * fx
                mixed = mixed or ((upper * (1 - fy) + lower * fy + .5f).toInt() shl shift)
            }
            atlas[(top + y) * atlasWidth + left + x] = mixed
        }
    }
}
