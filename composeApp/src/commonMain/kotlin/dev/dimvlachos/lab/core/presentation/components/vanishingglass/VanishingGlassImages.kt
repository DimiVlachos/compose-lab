package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.resources.Res
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

internal const val PhotoWidth = 900
internal const val PhotoHeight = 1200

// The size masks are worked out at, a quarter of the photo's each way.
internal const val MaskWidth = 225
internal const val MaskHeight = 300

internal class GlassCell(
    val owner: GlassObject,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val atlasLeft: Int,
)

internal class GlassArea(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int
        get() = right - left

    val height: Int
        get() = bottom - top
}

// One each per object, in the order of GlassObject.
internal val GlassCells =
    listOf(
        GlassCell(GlassObject.PasserBy, 651, 447, 188, 356, atlasLeft = 0),
        GlassCell(GlassObject.Umbrella, 0, 397, 240, 302, atlasLeft = 188),
        GlassCell(GlassObject.TrashCan, 0, 737, 204, 320, atlasLeft = 428),
    )

// What each object's shadow and drained figure can reach.
internal val GlassAreas =
    listOf(
        GlassArea(632, 450, 900, 887),
        GlassArea(0, 404, 656, 743),
        GlassArea(0, 740, 638, 1183),
    )

// The ragged edge the colour runs down along reaches this far above and below its own line, and the
// darker pigment under it this much further.
internal const val DripAbove = 40
internal const val DripBelow = 40
internal const val PigmentAbove = 46
internal const val PigmentBelow = 75

// Drips and pigments are half their figure's width; the meniscus is the softened cover, 0 to 1.
internal class VanishingGlassImages(
    val photo: ImageBitmap,
    val clean: ImageBitmap,
    val glass: ImageBitmap,
    val covers: List<ImageBitmap>,
    val shadows: List<ImageBitmap>,
    val specks: List<ImageBitmap>,
    val drips: List<ImageBitmap>,
    val pigments: List<ImageBitmap>,
    val light: ImageBitmap,
    val meniscus: FloatArray,
    val boxes: List<Rect>,
)

internal suspend fun loadVanishingGlassImages(): VanishingGlassImages =
    withContext(Dispatchers.Default) {
        suspend fun read(name: String) =
            Res.readBytes("files/vanishingglass/$name").decodeToImageBitmap()

        vanishingGlassImages(
            read("photo.jpg"),
            read("clean.jpg"),
            read("glass.jpg"),
            read("ground.png"),
        )
    }

// Ground's red is the shadows, its green where the objects are, its blue the same softened.
private fun vanishingGlassImages(
    photo: ImageBitmap,
    clean: ImageBitmap,
    glass: ImageBitmap,
    ground: ImageBitmap,
): VanishingGlassImages {
    val pixels = IntArray(PhotoWidth * PhotoHeight).also { ground.readPixels(it) }
    return VanishingGlassImages(
        photo = photo,
        clean = clean,
        glass = glass,
        covers = GlassCells.map { coverOf(pixels, it) },
        shadows =
            GlassAreas.mapIndexed { i, area -> shadowOf(pixels, area, GlassObject.entries[i]) },
        specks =
            GlassAreas.mapIndexed { i, area -> specksOf(pixels, area, GlassObject.entries[i]) },
        drips = GlassCells.map { dripOf(it) },
        pigments = GlassCells.map { pigmentOf(it) },
        light = lightTile(),
        meniscus = meniscusOf(pixels),
        boxes = GlassCells.map { boxOf(maskOf(pixels, it)) },
    )
}

private fun coverOf(ground: IntArray, cell: GlassCell): ImageBitmap =
    picture(cell.width, cell.height) { x, y ->
        (ground[(cell.top + y) * PhotoWidth + cell.left + x] shr 8 and 0xff) shl 24
    }

// Where a figure covers the photo, a quarter of its size each way.
private fun maskOf(ground: IntArray, cell: GlassCell): BooleanArray =
    BooleanArray(MaskWidth * MaskHeight) { i ->
        val x = i % MaskWidth * (PhotoWidth / MaskWidth) + 2
        val y = i / MaskWidth * (PhotoHeight / MaskHeight) + 2
        x in cell.left until cell.left + cell.width &&
            y in cell.top until cell.top + cell.height &&
            (ground[y * PhotoWidth + x] shr 8 and 0xff) > 110
    }

// From the centre of the first covered cell to the centre of the last, 0 to 1.
private fun boxOf(mask: BooleanArray): Rect {
    var left = 1f
    var top = 1f
    var right = 0f
    var bottom = 0f
    for (i in mask.indices) {
        if (!mask[i]) continue
        val u = (i % MaskWidth + .5f) / MaskWidth
        val v = (i / MaskWidth + .5f) / MaskHeight
        left = minOf(left, u)
        top = minOf(top, v)
        right = maxOf(right, u)
        bottom = maxOf(bottom, v)
    }
    return Rect(left, top, right, bottom)
}

private fun shadeAt(ground: IntArray, x: Int, y: Int, owner: GlassObject): Float =
    if (ownerOf((x + .5f) / PhotoWidth, (y + .5f) / PhotoHeight) != owner) 0f
    else (ground[y * PhotoWidth + x] shr 16 and 0xff) / 255f

private fun shadowOf(ground: IntArray, area: GlassArea, owner: GlassObject): ImageBitmap =
    picture(area.width, area.height) { x, y ->
        val shade = shadeAt(ground, area.left + x, area.top + y, owner)
        opaque(1f - .48f * shade, 1f - .42f * shade, 1f - .32f * shade)
    }

// Warm specks in the shadow, as light through the glass leaves them.
private fun specksOf(ground: IntArray, area: GlassArea, owner: GlassObject): ImageBitmap =
    picture(area.width, area.height) { x, y ->
        val shade = shadeAt(ground, area.left + x, area.top + y, owner)
        val u = (area.left + x + .5) / PhotoWidth
        val v = (area.top + y + .5) / PhotoHeight
        val speck =
            if (shade == 0f) 0f
            else shade * shade * smoothstep(.45f, .72f, noise(u * 46, v * 70).toFloat()) * .55f
        opaque(.42f * speck, .30f * speck, .14f * speck)
    }

private fun dripOf(cell: GlassCell): ImageBitmap =
    edgeMask(cell, -DripAbove, DripAbove + DripBelow) { d -> 1f - smoothstep(-21.6f, 21.6f, d) }

private fun pigmentOf(cell: GlassCell): ImageBitmap =
    edgeMask(cell, -PigmentAbove, PigmentAbove + PigmentBelow) { d ->
        .22f * exp(-((d - 14.4f) / 24f).pow(2))
    }

// A mask that follows a ragged line across the figure: its alpha is [alpha] of the distance below
// that line, from [from] photo pixels above the straight one.
private fun edgeMask(cell: GlassCell, from: Int, tall: Int, alpha: (Float) -> Float): ImageBitmap {
    val width = cell.width / 2
    val edge =
        FloatArray(width) { x ->
            val across = (x * 2 + cell.left + 1.0) / PhotoWidth * 60
            ((noise(across, 1.5) - .5) * 24).toFloat()
        }
    return picture(width, tall) { x, y -> byte(alpha(y + from + .5f - edge[x])) shl 24 }
}

// Caustics that repeat both ways, to drift over the oil.
private fun lightTile(): ImageBitmap =
    picture(MaskWidth, MaskHeight) { x, y ->
        val u = (x + .5) / MaskWidth
        val v = (y + .5) / MaskHeight
        val bend = 1.5 * noise(u * 7, v * 9, 7, 9)
        val ridge = 1 - abs(noise(u * 13 + bend, v * 8 + bend, 13, 8) - .5) * 2
        val light = max(ridge, 0.0).pow(5).toFloat()
        opaque(.05f * light, .034f * light, .006f * light)
    }

private fun meniscusOf(ground: IntArray): FloatArray =
    FloatArray(MaskWidth * MaskHeight) { i ->
        val x = i % MaskWidth * (PhotoWidth / MaskWidth) + 2
        val y = i / MaskWidth * (PhotoHeight / MaskHeight) + 2
        (ground[y * PhotoWidth + x] and 0xff) / 255f
    }

private inline fun picture(width: Int, height: Int, argb: (x: Int, y: Int) -> Int): ImageBitmap =
    imageBitmapOf(IntArray(width * height) { argb(it % width, it / width) }, width, height)

private fun byte(value: Float): Int = (value * 255f).roundToInt().coerceIn(0, 255)

private fun opaque(red: Float, green: Float, blue: Float): Int =
    (0xff shl 24) or (byte(red) shl 16) or (byte(green) shl 8) or byte(blue)

internal fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// The prototype's own hash and noise, which repeats every nx by ny cells when asked to.
private fun hash(x: Double, y: Double): Double {
    var a = (x * .1031).mod(1.0)
    var b = (y * .1030).mod(1.0)
    val d = a * (b + 33.33) + b * (a + 33.33)
    a += d
    b += d
    return ((a + b) * a * 7.31).mod(1.0)
}

private fun noise(x: Double, y: Double, nx: Int = 0, ny: Int = 0): Double {
    val i = floor(x)
    val j = floor(y)
    val f = fade(x - i)
    val e = fade(y - j)
    fun corner(p: Double, q: Double) =
        hash(if (nx > 0) p.mod(nx.toDouble()) else p, if (ny > 0) q.mod(ny.toDouble()) else q)
    val top = corner(i, j) * (1 - f) + corner(i + 1, j) * f
    val bottom = corner(i, j + 1) * (1 - f) + corner(i + 1, j + 1) * f
    return top * (1 - e) + bottom * e
}

private fun fade(t: Double): Double = t * t * t * (t * (t * 6 - 15) + 10)
