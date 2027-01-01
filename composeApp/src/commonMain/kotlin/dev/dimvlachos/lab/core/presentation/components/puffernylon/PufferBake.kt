@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// Inline on purpose: a JIT-only phone can leave small functions in hot loops interpreted.

internal object PufferLevel {
    const val Low = 0
    const val Full = 1
    const val High = 2
    const val Count = 3
}

internal const val LowPressure = .13f
internal const val HighPressure = 1.3f
private val LevelPressure = floatArrayOf(LowPressure, 1f, HighPressure)

internal const val AllChambers = (1 shl PufferChamberId.Count) - 1
internal const val PufferPictureCount = PufferLevel.Count * Songs

private const val LargestSide = 4096f
private const val CoverMargin = 8f
private const val MapStrips = 6
private const val StripRows = 32

internal class PufferPiece(val level: Int, val song: Int, val chambers: Int)

// Always from the maps' left edge, so that one x serves them and every picture.
internal class PufferRegion(val top: Int, val width: Int, val height: Int)

internal class PufferPicture(val chambers: Int, image: ImageBitmap) {
    val pen = SpritePen(image)
}

internal fun pufferFirstPieces(song: Int, volume: Float): List<PufferPiece> {
    val rest = PufferAir(volume).pressure
    var low = 0
    var high = 0
    for (j in rest.indices) {
        if (rest[j] < 1f) low = low or (1 shl j)
        if (rest[j] > 1f) high = high or (1 shl j)
    }
    return listOf(
            PufferPiece(PufferLevel.Full, song, AllChambers),
            PufferPiece(PufferLevel.Low, song, low),
            PufferPiece(PufferLevel.High, song, high),
        )
        .filter { it.chambers != 0 }
}

internal fun pufferLaterPieces(song: Int): List<PufferPiece> {
    val rest = listOf(PufferLevel.Low, PufferLevel.High).map { PufferPiece(it, song, AllChambers) }
    val others =
        (1 until Songs).flatMap { step ->
            listOf(PufferLevel.Full, PufferLevel.Low, PufferLevel.High).map {
                PufferPiece(it, (song + step) % Songs, AllChambers)
            }
        }
    return rest + others
}

internal fun pufferScale(pattern: PufferPattern): Float =
    min(ReliefScale, LargestSide / max(pattern.width, pattern.height))

internal fun pufferCoverRegion(pattern: PufferPattern, scale: Float): PufferRegion {
    val width = (pattern.width * scale).roundToInt()
    val height = (pattern.height * scale).roundToInt()
    if (pattern.wide) {
        val cover = ceil((pattern.coverWidth + CoverMargin) * scale).toInt()
        return PufferRegion(0, min(width, cover), height)
    }
    val top = max(0, floor((pattern.coverTop - CoverMargin) * scale).toInt())
    val bottom = min(height, ceil((pattern.labelTop + CoverMargin) * scale).toInt())
    return PufferRegion(top, width, bottom - top)
}

internal suspend fun bakePufferMaps(pattern: PufferPattern, scale: Float): PufferMaps {
    val maps = PufferMaps(pattern, scale)
    inStrips(maps.gridRows, MapStrips) { from, until -> maps.survey(from, until) }
    inStrips(maps.height, MapStrips) { from, until -> maps.fill(from, until) }
    return maps
}

// Only [base] gets the whole jacket, so that a late song never uploads the rest of it again.
internal suspend fun bakePufferPicture(
    maps: PufferMaps,
    heights: FloatArray,
    piece: PufferPiece,
    base: Int,
    colors: PufferNylonColors,
): PufferPicture {
    val region =
        if (piece.song == base) PufferRegion(0, maps.width, maps.height)
        else pufferCoverRegion(maps.pattern, maps.scale)
    val width = region.width
    val wanted =
        if (piece.chambers == AllChambers) null
        else under(maps.pattern, piece.chambers, region, maps.scale)

    var above = -1
    var below = 1
    for (reach in maps.shadowY) {
        above = min(above, reach)
        below = max(below, reach)
    }
    val read = BooleanArray(maps.height)
    for (y in 0 until region.height) {
        if (wanted != null && (y * width until (y + 1) * width).none { wanted[it] }) continue
        val row = region.top + y
        read.fill(true, max(0, row + above), min(maps.height, row + below + 1))
    }
    val pressure = LevelPressure[piece.level]
    inStrips(maps.height, stripsOf(maps.height)) { from, until ->
        for (y in from until until) {
            if (read[y]) maps.restingHeights(pressure, y, y + 1, heights)
        }
    }

    val tones = pufferTones(colors, piece.song)
    val pixels = IntArray(width * region.height)
    inStrips(region.height, stripsOf(region.height)) { from, until ->
        for (y in from until until) {
            val row = y * width
            var x = 0
            while (x < width) {
                var end = width
                if (wanted != null) {
                    while (x < width && !wanted[row + x]) x++
                    end = x
                    while (end < width && wanted[row + end]) end++
                }
                if (end > x) {
                    maps.lightRow(
                        heights,
                        region.top + y,
                        x,
                        end,
                        tones,
                        colors.amb,
                        colors.key,
                        pixels,
                        row + x,
                    )
                }
                x = end
            }
        }
    }
    val image = imageBitmapOf(pixels, width, region.height)
    // Uploaded now, so that the first frame to draw it does not wait.
    image.prepareToDraw()
    return PufferPicture(piece.chambers, image)
}

private fun stripsOf(rows: Int): Int = (rows + StripRows - 1) / StripRows

// More strips than workers, so that a slow one is not waited for and a cancel stops early.
private suspend fun inStrips(rows: Int, strips: Int, work: (Int, Int) -> Unit) = coroutineScope {
    for (s in 0 until strips) {
        launch { work(rows * s / strips, rows * (s + 1) / strips) }
    }
}

private fun under(
    pattern: PufferPattern,
    chambers: Int,
    region: PufferRegion,
    scale: Float,
): BooleanArray {
    val out = BooleanArray(region.width * region.height)
    val quads = pattern.quads
    for (at in quads.indices step QuadStride) {
        if (chambers shr quads[at + 6].toInt() and 1 == 0) continue
        val left = max(0, floor(quads[at] * scale).toInt() - 1)
        val right = min(region.width, ceil(quads[at + 1] * scale).toInt() + 1)
        val top = floor(min(quads[at + 2], quads[at + 3]) * scale).toInt() - 1 - region.top
        val bottom = ceil(max(quads[at + 4], quads[at + 5]) * scale).toInt() + 1 - region.top
        if (right <= left) continue
        for (y in max(0, top) until min(region.height, bottom)) {
            out.fill(true, y * region.width + left, y * region.width + right)
        }
    }
    return out
}

internal class PufferLit(
    val painter: PufferJacketPainter,
    val song: Int,
    val firstLow: Int,
    val firstHigh: Int,
    private val pictures: Array<PufferPicture?> = arrayOfNulls(PufferPictureCount),
) {
    constructor(
        painter: PufferJacketPainter,
        song: Int,
        first: List<PufferPiece>,
    ) : this(
        painter,
        song,
        first.firstOrNull { it.level == PufferLevel.Low }?.chambers ?: 0,
        first.firstOrNull { it.level == PufferLevel.High }?.chambers ?: 0,
    )

    val songs: Int =
        (0 until Songs).fold(0) { mask, s ->
            val there = if (s == song) this[PufferLevel.Full, s] != null else whole(s)
            if (there) mask or (1 shl s) else mask
        }

    operator fun get(level: Int, song: Int): PufferPicture? = pictures[level * Songs + song]

    fun has(level: Int, song: Int, chamber: Int): Boolean =
        (this[level, song]?.chambers ?: 0) shr chamber and 1 != 0

    fun holds(piece: PufferPiece): Boolean =
        this[piece.level, piece.song]?.chambers == piece.chambers

    fun whole(level: Int, song: Int): Boolean = this[level, song]?.chambers == AllChambers

    fun whole(song: Int): Boolean = (0 until PufferLevel.Count).all { whole(it, song) }

    fun with(level: Int, song: Int, picture: PufferPicture): PufferLit =
        copy(pictures.copyOf().also { it[level * Songs + song] = picture })

    fun keeping(songs: Int): PufferLit =
        copy(
            Array(PufferPictureCount) { i ->
                pictures[i].takeIf { i % Songs == song || songs shr i % Songs and 1 != 0 }
            },
        )

    private fun copy(pictures: Array<PufferPicture?>) =
        PufferLit(painter, song, firstLow, firstHigh, pictures)
}

internal object PufferThread {
    const val Seam = 0
    const val Seek = 1
    const val Thick = 2
    const val Count = 3
    val length = floatArrayOf(4.2f, 5f, 5.2f)
    val width = floatArrayOf(1.15f, 2.4f, 2.9f)
}

internal const val PufferAtlasAngles = 24
internal const val PufferAtlasCell = 39
internal const val PufferStitchSpan = 11f
private const val AtlasPixelsPerDp = 3.5f
private const val White = 4
internal const val PufferAtlasWidth = PufferAtlasAngles * PufferAtlasCell
internal const val PufferAtlasHeight = PufferThread.Count * PufferAtlasCell + White + 1

private inline fun ramp(from: Float, to: Float, x: Float): Float {
    val t = (x - from) / (to - from)
    return if (t <= 0f) 0f else if (t >= 1f) 1f else t * t * (3f - 2f * t)
}

internal fun pufferAtlas(): IntArray {
    val out = IntArray(PufferAtlasWidth * PufferAtlasHeight)
    for (thread in 0 until PufferThread.Count) {
        val long = PufferThread.length[thread]
        val wide = PufferThread.width[thread]
        val r = wide / 2
        val half = max(long / 2 - r, 0f)
        for (step in 0 until PufferAtlasAngles) {
            val angle = step.toFloat() / PufferAtlasAngles * PI.toFloat()
            val ca = cos(angle)
            val sa = sin(angle)
            val lx = ca * -.6f + sa * -.79f
            val ly = -sa * -.6f + ca * -.79f
            val ll = sqrt(lx * lx + ly * ly + .9f * .9f)
            for (y in 0 until PufferAtlasCell) {
                for (x in 0 until PufferAtlasCell) {
                    val ex = (x + .5f) / AtlasPixelsPerDp - PufferStitchSpan / 2
                    val ey = (y + .5f) / AtlasPixelsPerDp - PufferStitchSpan / 2
                    val vx = ca * ex + sa * ey
                    val vy = -sa * ex + ca * ey
                    val qx = max(abs(vx) - half, 0f)
                    val d = hypot(qx, vy) - r
                    val covers = (.5f - d * AtlasPixelsPerDp).coerceIn(0f, 1f)
                    val s1 = max(abs(vx + lx * (r * .75f + .2f)) - half, 0f)
                    val s2 = vy + ly * (r * .75f + .2f)
                    val shadow = (1f - ramp(-r * .6f, r * .9f + .5f, hypot(s1, s2) - r)) * .55f
                    val alpha = covers + shadow * (1f - covers)
                    if (alpha <= 0f) continue
                    val nx = sign(vx) * qx / r
                    val ny = vy / r
                    val nz = sqrt(max(1f - nx * nx - ny * ny, 0f))
                    val twist = .5f + .5f * sin((vx + vy * 1.3f) * 6.2832f / max(wide * .8f, 1.2f))
                    val lit = .36f + .74f * max((nx * lx + ny * ly + nz * .9f) / ll, 0f)
                    val spun = if (wide > 1.5f) lerp(.8f, 1.06f, twist) else 1f
                    val light = min(1f, (lit * spun).pow(1 / 2.2f))
                    val grey = (light * covers / alpha * 255).toInt()
                    out[
                        (thread * PufferAtlasCell + y) * PufferAtlasWidth +
                            step * PufferAtlasCell +
                            x] =
                        ((alpha * 255).toInt() shl 24) or (grey shl 16) or (grey shl 8) or grey
                }
            }
        }
    }
    for (y in PufferAtlasHeight - White until PufferAtlasHeight) {
        out.fill(-1, (y + 1) * PufferAtlasWidth - White, (y + 1) * PufferAtlasWidth)
    }
    return out
}
