package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The yarn is worked out as in the prototype's bake shaders: a tile of 16 by 16 stitches that
// repeats, 32 texels to a stitch either way.
internal const val TileStitches = 16
private const val PerStitch = 32
private const val Texels = TileStitches * PerStitch
private const val Wrap = Texels - 1

// A stitch's picture starts this far above its row and is this many rows tall, so it reaches over
// its neighbours.
internal const val SpriteAbove = .45f
internal const val SpriteRows = 1.9f

// The brightest a picture's grey stands for; the mesh's colours make up for it.
internal const val SpriteHeadroom = 1.06f

private const val YarnBrightness = .55f
private const val Samples = 3

internal const val FeltPerDp = 1.5f
internal const val FeltMargin = 33f

// The light the pictures are lit with, up and to the left. A pull leans it from here.
internal const val LightX = -.46f
internal const val LightY = -.6f
internal const val LightZ = .66f

private val RestLight: FloatArray =
    floatArrayOf(LightX, LightY, LightZ).also { light ->
        val length = sqrt(LightX * LightX + LightY * LightY + LightZ * LightZ)
        for (i in light.indices) light[i] /= length
    }

internal fun flatLight(rise: Float, ao: Float): Float =
    lit(0f, 0f, rise, RestLight[0], RestLight[1], RestLight[2], ao)

internal fun mixed(from: Float, to: Float, part: Float): Float = from + (to - from) * part

internal fun smooth(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal fun lit(
    nx: Float,
    ny: Float,
    nz: Float,
    lx: Float,
    ly: Float,
    lz: Float,
    ao: Float,
): Float {
    val facing = (nx * lx + ny * ly + nz * lz) / sqrt(nx * nx + ny * ny + nz * nz)
    val wrapped = ((facing + .28f) / 1.28f).coerceIn(0f, 1f)
    return .30f * mixed(.35f, 1f, ao) +
        1.02f * wrapped * wrapped * mixed(.3f, 1f, ao) +
        .16f * wrapped
}

private fun fraction(value: Float): Float = value - floor(value)

private fun hash(x: Float, y: Float): Float {
    var a = fraction(x * .1031f)
    var b = fraction(y * .1031f)
    var c = a
    val dot = a * (b + 33.33f) + b * (c + 33.33f) + c * (a + 33.33f)
    a += dot
    b += dot
    c += dot
    return fraction((a + b) * c)
}

private fun stitchHash(x: Float, y: Float): Float =
    hash(x.mod(TileStitches.toFloat()), y.mod(TileStitches.toFloat()))

private fun noise(x: Float, y: Float): Float {
    val i = floor(x)
    val j = floor(y)
    var a = x - i
    var b = y - j
    a = a * a * (3 - 2 * a)
    b = b * b * (3 - 2 * b)
    return mixed(
        mixed(hash(i, j), hash(i + 1, j), a),
        mixed(hash(i, j + 1), hash(i + 1, j + 1), a),
        b,
    )
}

private fun spun(along: Float, around: Float, seed: Float): Float {
    val ply = sin(along * 15 + around * 1.7f + seed * 6)
    val fibres =
        noise(along * 7 + around * 2.2f + seed * 40 + 50, around * 5 - along * 5 + seed * 17 + 50) *
            .6f + noise(along * 13 + around * 5 + seed * 9 + 90, around * 13 - along * 9 + 90) * .4f
    return ply * .014f + (fibres - .5f) * .075f
}

internal class YarnPoint {
    var height = 0f
    var owner = 0
    var tone = .5f

    fun bare(height: Float) {
        this.height = height
        owner = 0
        tone = .5f
    }

    fun offer(height: Float, owner: Int, tone: Float) {
        if (height > this.height) {
            this.height = height
            this.owner = owner
            this.tone = tone
        }
    }
}

// The three plain stitches that can lie over a column of the grid at one height. Their shape is
// the same all along a row of texels, so it is worked out once for the row.
private class PlainRun {
    private val seeds = FloatArray(3)
    private val others = FloatArray(3)
    private val along = FloatArray(3)
    private val centres = FloatArray(3)
    private val leans = FloatArray(3)
    private val radii = FloatArray(3)

    fun at(column: Float, y: Float) {
        val row = floor(y)
        for (k in -1..1) {
            val n = k + 1
            radii[n] = 0f
            val j = row + k
            val seed = stitchHash(column, j)
            val other = stitchHash(j + 5, column + 9)
            val up = (j + 1 - y) * KnitAspect + (other - .5f) * .05f
            val t = (up + .28f) / 1.3f
            if (t <= 0f || t >= 1f) continue
            val slope = min(.30f * .8f * t.pow(-.2f) / 1.3f, .9f)
            seeds[n] = seed
            others[n] = other
            along[n] = t
            centres[n] = .02f + .30f * t.pow(.8f)
            leans[n] = sqrt(1 + slope * slope)
            radii[n] =
                .222f * (1 + (seed - .5f) * .13f) * max(sin(3.1416f * t.pow(.9f)), 0f).pow(.42f)
        }
    }

    fun over(middle: Float, into: YarnPoint) {
        into.bare(-.16f)
        for (n in 0 until 3) {
            val radius = radii[n]
            if (radius <= 0f) continue
            val seed = seeds[n]
            var across = middle - (seed - .5f) * .05f
            val side = if (across < 0) -1f else 1f
            across = abs(across) + (others[n] - .5f) * .02f * side
            val q = (across - centres[n]) / leans[n] / radius
            if (abs(q) >= 1f) continue
            val around = asin(q)
            val t = along[n]
            val fibre = spun(t * 1.5f * side + side, around * side, seed)
            val z = .17f * sin(3.1416f * t) + radius * sqrt(1 - q * q) * .95f + fibre - .12f
            into.offer(z, n - 1, .5f + fibre * 5 + (seed - .5f) * .5f)
        }
    }
}

// What a ribbed stitch and its neighbours on either side are like at one place across a column,
// the same all the way down it.
private class RibProfile(val middle: Float) {
    val covers = BooleanArray(3)
    val centres = FloatArray(3)
    val leans = FloatArray(3)
    val tapers = FloatArray(3)
    val crests = FloatArray(3)

    init {
        for (i in -1..1) {
            val n = i + 1
            val t = (middle - i) / .66f
            if (abs(t) >= 1f) continue
            covers[n] = true
            centres[n] = .28f + .15f * cos(t * 3.1416f)
            val slope = -.15f * 3.1416f / .66f * sin(t * 3.1416f)
            leans[n] = sqrt(1 + slope * slope)
            tapers[n] = (1 - t * t).pow(.3f)
            crests[n] = .13f * cos(t * 1.57f)
        }
    }
}

private class RibRun {
    private val ups = FloatArray(3)
    private val seeds = FloatArray(9)

    fun at(column: Float, y: Float) {
        val row = floor(y)
        for (k in -1..1) {
            val j = row + k
            ups[k + 1] = (j + 1 - y) * KnitAspect
            for (i in -1..1) seeds[(k + 1) * 3 + i + 1] = stitchHash(column + i + 3, j + 3)
        }
    }

    fun over(profile: RibProfile, into: YarnPoint) {
        into.bare(-.2f)
        for (k in -1..1) {
            for (i in -1..1) {
                val n = i + 1
                if (!profile.covers[n]) continue
                val seed = seeds[(k + 1) * 3 + n]
                val radius = .2f * (1 + (seed - .5f) * .14f) * profile.tapers[n]
                val q = (ups[k + 1] - profile.centres[n]) / profile.leans[n] / radius
                if (!(abs(q) < 1f)) continue
                val fibre = spun((profile.middle - i) * 1.2f, asin(q), seed)
                val z = profile.crests[n] + radius * sqrt(1 - q * q) + fibre - .2f
                into.offer(z, k, .5f + fibre * 5 + (seed - .5f) * .5f)
            }
        }
    }
}

// x and y are in stitches.
internal fun yarnAt(ribbed: Boolean, x: Float, y: Float, into: YarnPoint) {
    val column = floor(x)
    val middle = x - column - .5f
    if (ribbed) {
        RibRun().apply { at(column, y) }.over(RibProfile(middle), into)
    } else {
        PlainRun().apply { at(column, y) }.over(middle, into)
    }
}

internal class YarnTile(val light: FloatArray, val owner: ByteArray)

private class Rings {
    private val angles = FloatArray(Count) { it * 2.4f }
    val reaches = FloatArray(Count) { .07f + .022f * it }
    private val xs = FloatArray(Count) { cos(angles[it]) * reaches[it] * PerStitch }
    private val ys = FloatArray(Count) { sin(angles[it]) / KnitAspect * reaches[it] * PerStitch }
    val dx = IntArray(Count) { floor(xs[it]).toInt() }
    val dy = IntArray(Count) { floor(ys[it]).toInt() }
    val fx = FloatArray(Count) { xs[it] - floor(xs[it]) }
    val fy = FloatArray(Count) { ys[it] - floor(ys[it]) }

    companion object {
        const val Count = 14
    }
}

private fun FloatArray.between(x: Int, y: Int, fx: Float, fy: Float): Float {
    val top = (y and Wrap) * Texels
    val bottom = (y + 1 and Wrap) * Texels
    val left = x and Wrap
    val right = x + 1 and Wrap
    return mixed(
        mixed(this[top + left], this[top + right], fx),
        mixed(this[bottom + left], this[bottom + right], fx),
        fy,
    )
}

// The slopes and the shade are read from one height map, as working the yarn out again for each
// would take seconds. Every row of the map has to be shaped before any is lit.
private class TileBake(private val ribbed: Boolean) {
    private val height = FloatArray(Texels * Texels)
    private val tone = FloatArray(Texels * Texels)
    private val owner = ByteArray(Texels * Texels)
    private val light = FloatArray(Texels * Texels)
    private val rings = Rings()

    fun shape(from: Int, until: Int) {
        val point = YarnPoint()
        val plain = PlainRun()
        val rib = RibRun()
        val profiles =
            if (ribbed) Array(PerStitch) { RibProfile((it + .5f) / PerStitch - .5f) } else null
        for (y in from until until) {
            val atY = (y + .5f) / PerStitch
            for (column in 0 until TileStitches) {
                if (profiles == null) plain.at(column.toFloat(), atY)
                else rib.at(column.toFloat(), atY)
                for (p in 0 until PerStitch) {
                    if (profiles == null) plain.over((p + .5f) / PerStitch - .5f, point)
                    else rib.over(profiles[p], point)
                    val at = y * Texels + column * PerStitch + p
                    height[at] = point.height
                    tone[at] = point.tone.coerceIn(0f, 1f)
                    owner[at] = point.owner.toByte()
                }
            }
        }
    }

    fun shade(from: Int, until: Int) {
        for (y in from until until) shadeRow(y)
    }

    private fun shadeRow(y: Int) {
        val step = .035f
        val stepX = step * PerStitch
        val stepY = step / KnitAspect * PerStitch
        val beforeX = floor(-stepX).toInt()
        val afterX = floor(stepX).toInt()
        val beforeY = floor(-stepY).toInt()
        val afterY = floor(stepY).toInt()
        val steep = if (ribbed) .7f else 1.25f
        val sheen = .055f / sqrt(YarnBrightness)
        val deep = mixed(1f, sqrt(YarnBrightness + .02f), .55f)
        for (x in 0 until Texels) {
            val at = y * Texels + x
            val here = height[at]
            val slopeX =
                (height.between(x + afterX, y, stepX - afterX, 0f) -
                    height.between(x + beforeX, y, -stepX - beforeX, 0f)) / (2 * step)
            val slopeY =
                (height.between(x, y + afterY, 0f, stepY - afterY) -
                    height.between(x, y + beforeY, 0f, -stepY - beforeY)) / (2 * step)
            val length = sqrt(slopeX * slopeX + slopeY * slopeY + 1.15f * 1.15f)
            val nx = -slopeX / length * steep
            val ny = -slopeY / length * steep

            var hidden = 0f
            for (ring in 0 until Rings.Count) {
                val there =
                    height.between(
                        x + rings.dx[ring],
                        y + rings.dy[ring],
                        rings.fx[ring],
                        rings.fy[ring],
                    )
                hidden += ((there - here) / (rings.reaches[ring] + .12f)).coerceIn(0f, 1f)
            }
            var ao = (1 - hidden / Rings.Count * 1.9f).coerceIn(0f, 1f) * smooth(-.3f, .16f, here)
            ao = mixed(ao, ao * ao, .35f)
            if (ribbed) ao = mixed(ao, .8f, .45f)

            val facing = .86f / sqrt(nx * nx + ny * ny + .86f * .86f)
            val glance = max(1 - facing, 0f)
            light[at] =
                lit(nx, ny, .86f, RestLight[0], RestLight[1], RestLight[2], ao) *
                    (.86f + .28f * tone[at]) *
                    mixed(deep, 1f, ao) + sheen * glance * sqrt(glance) * ao
        }
    }

    fun finish(): YarnTile = YarnTile(light, owner)
}

internal fun bakeYarnTile(ribbed: Boolean): YarnTile {
    val bake = TileBake(ribbed)
    bake.shape(0, Texels)
    bake.shade(0, Texels)
    return bake.finish()
}

// Enough bands that the slower cores of a phone do not hold up the rest.
private const val Bands = 16

private suspend fun inBands(rows: Int, work: (from: Int, until: Int) -> Unit) = coroutineScope {
    repeat(Bands) {
        launch(Dispatchers.Default) { work(rows * it / Bands, rows * (it + 1) / Bands) }
    }
}

private suspend fun bakeYarnTileInBands(ribbed: Boolean): YarnTile {
    val bake = TileBake(ribbed)
    inBands(Texels, bake::shape)
    inBands(Texels, bake::shade)
    return bake.finish()
}

private const val NapSide = 512

// The prototype's random numbers, so the hairs and the felt fall where they did there.
private class Random(private var state: Int) {
    fun next(): Float {
        state += 0x6D2B79F5
        var t = (state xor (state ushr 15)) * (1 or state)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0).toFloat()
    }
}

private fun Canvas.strands(
    count: Int,
    seed: Int,
    shortest: Float,
    longest: Float,
    thinnest: Float,
    thickest: Float,
    blend: BlendMode,
    color: (Random) -> Color,
) {
    val random = Random(seed)
    val side = NapSide.toFloat()
    val paint =
        Paint().apply {
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Round
            blendMode = blend
        }
    val path = Path()
    repeat(count) {
        val x = random.next() * side
        val y = random.next() * side
        val angle = random.next() * 6.283f
        val length = shortest + random.next() * (longest - shortest)
        val bend = (random.next() - .5f) * 2.2f
        val endX = cos(angle) * length
        val endY = sin(angle) * length
        val midX = cos(angle + bend * .5f) * length * .55f
        val midY = sin(angle + bend * .5f) * length * .55f
        paint.strokeWidth = thinnest + random.next() * (thickest - thinnest)
        paint.color = color(random)
        for (ox in -1..1) {
            for (oy in -1..1) {
                val startX = x + ox * side
                val startY = y + oy * side
                if (startX < -length || startX > side + length) continue
                if (startY < -length || startY > side + length) continue
                path.reset()
                path.moveTo(startX, startY)
                path.quadraticTo(startX + midX, startY + midY, startX + endX, startY + endY)
                drawPath(path, paint)
            }
        }
    }
}

private fun nap(ground: Color, draw: Canvas.() -> Unit): IntArray {
    val image = ImageBitmap(NapSide, NapSide)
    val canvas = Canvas(image)
    val all = Size(NapSide.toFloat(), NapSide.toFloat()).toRect()
    canvas.drawRect(all, Paint().apply { color = ground })
    canvas.draw()
    return IntArray(NapSide * NapSide).also { image.readPixels(it) }
}

internal fun bakeHairs(): IntArray =
    nap(Color.Black) {
        strands(900, 5, 7f, 26f, .5f, .95f, BlendMode.Plus) {
            Color(1f, 0f, 0f, .2f + it.next() * .55f)
        }
        strands(1100, 9, 5f, 15f, .5f, 1f, BlendMode.Plus) {
            Color(0f, 1f, 0f, .25f + it.next() * .6f)
        }
    }

internal fun bakeFeltNap(): IntArray =
    nap(Color(128, 128, 128)) {
        strands(9000, 21, 6f, 24f, .6f, 1.6f, BlendMode.SrcOver) {
            val red = (96 + it.next() * 64).toInt()
            val green = (96 + it.next() * 64).toInt()
            val blue = (70 + it.next() * 120).toInt()
            Color(red, green, blue, 107)
        }
    }

internal class CardShapes(layout: KnitLayout) {
    private val shapes =
        FloatArray(layout.cards.size * 4).also { shapes ->
            layout.cards.forEachIndexed { i, card ->
                val rect = layout.rect(card.column, card.row, card.width, card.height)
                shapes[i * 4] = rect.left + rect.width / 2
                shapes[i * 4 + 1] = rect.top + rect.height / 2
                shapes[i * 4 + 2] = rect.width / 2
                shapes[i * 4 + 3] = rect.height / 2
            }
        }

    fun distance(x: Float, y: Float): Float {
        var nearest = 1000f
        for (i in shapes.indices step 4) {
            val dx = abs(x - shapes[i]) - shapes[i + 2] + Corner
            val dy = abs(y - shapes[i + 1]) - shapes[i + 3] + Corner
            // Not hypot, which is slow, and this is asked a few million times a bake.
            val outside = if (dx > 0f && dy > 0f) sqrt(dx * dx + dy * dy) else max(max(dx, dy), 0f)
            nearest = min(nearest, outside + min(max(dx, dy), 0f) - Corner)
        }
        return nearest
    }

    private companion object {
        const val Corner = 9f
    }
}

internal class KnitAtlas(
    val image: ImageBitmap,
    val density: Float,
    val spriteWidth: Int,
    val spriteHeight: Int,
    val fuzzHeight: Int,
) {
    private val cellWidth = spriteWidth + 2
    private val cellHeight = spriteHeight + 2

    fun spriteLeft(column: Int, ribbed: Boolean): Float =
        (2 + (column % TileStitches + if (ribbed) TileStitches else 0) * cellWidth).toFloat()

    fun spriteTop(row: Int): Float = (2 + row % TileStitches * cellHeight).toFloat()

    fun fuzzLeft(at: Int): Float = (1 + at % 30 * cellWidth).toFloat()

    val fuzzWidth: Float
        get() = cellWidth.toFloat()

    fun fuzzTop(strip: Int): Float =
        (TileStitches * cellHeight + 2 + strip * (fuzzHeight + 2)).toFloat()

    val whiteX: Float
        get() = 4f

    val whiteY: Float
        get() = image.height - 1f
}

private class AtlasBake(layout: KnitLayout, val density: Float) {
    private val stitchWidth = layout.stitchWidth
    private val stitchHeight = layout.stitchHeight
    val spriteWidth = (stitchWidth * density).roundToInt()
    val spriteHeight = (stitchHeight * density * SpriteRows).roundToInt()
    private val cellWidth = spriteWidth + 2
    private val cellHeight = spriteHeight + 2
    private val fuzzHeight = ceil(7 * density).toInt()
    private val width = 2 * TileStitches * cellWidth + 2
    private val height = TileStitches * cellHeight + 2 * (fuzzHeight + 2) + 2
    private val pixels = IntArray(width * height)

    private class Sample {
        var light = 0
        var hair = 0
        var shadow = 0
        val ownerRows = IntArray(4)
        val ownValues = IntArray(4)
    }

    fun row(j: Int, tiles: List<YarnTile>, hairs: IntArray) {
        // A stitch's own yarn runs on 4 px under the row drawn after it, so no gap opens there.
        val under = 1.3f * SpriteRows / spriteHeight
        val samples = List(Samples) { Sample() }
        for (y in -1..spriteHeight) {
            for (sy in 0 until Samples) {
                val sample = samples[sy]
                val v = j - SpriteAbove + (y + (sy + .5f) / Samples) / spriteHeight * SpriteRows
                sample.light = (floor(v * PerStitch).toInt() and Wrap) * Texels
                val hairY = (v * stitchHeight * FeltPerDp).toInt().mod(NapSide)
                sample.hair = hairY * NapSide
                sample.shadow = (hairY + 2) % NapSide * NapSide
                for (k in 0 until 4) {
                    val above = v - k * under
                    sample.ownerRows[k] = (floor(above * PerStitch).toInt() and Wrap) * Texels
                    sample.ownValues[k] = j - floor(above).toInt()
                }
            }
            for ((kind, tile) in tiles.withIndex()) {
                for (c in 0 until TileStitches) {
                    val left = 1 + (c + kind * TileStitches) * cellWidth
                    val line = (1 + j * cellHeight + y + 1) * width + left
                    for (x in -1..spriteWidth) {
                        pixels[line + x + 1] = pixel(tile, hairs, samples, c, x)
                    }
                }
            }
        }
    }

    private fun pixel(
        tile: YarnTile,
        hairs: IntArray,
        samples: List<Sample>,
        c: Int,
        x: Int,
    ): Int {
        var grey = 0f
        var covered = 0
        for (sy in 0 until Samples) {
            val sample = samples[sy]
            for (sx in 0 until Samples) {
                val u = c + (x + (sx + .5f) / Samples) / spriteWidth
                val tx = (u * PerStitch).toInt() and Wrap
                for (k in 0 until 4) {
                    if (tile.owner[sample.ownerRows[k] + tx].toInt() == sample.ownValues[k]) {
                        covered++
                        break
                    }
                }
                val hairX = (u * stitchWidth * FeltPerDp).toInt().mod(NapSide)
                val hair = red(hairs[sample.hair + hairX])
                val shadow = red(hairs[sample.shadow + (hairX + 1) % NapSide])
                var light = tile.light[sample.light + tx]
                light *= 1 - .16f * shadow * (1 - hair)
                light = mixed(light, 1.12f, hair * .34f)
                grey += sqrt(light) / SpriteHeadroom
            }
        }
        val value = (grey / (Samples * Samples)).coerceIn(0f, 1f)
        val alpha = covered / (Samples * Samples).toFloat()
        return (alpha * 255).roundToInt() shl 24 or (value * 255).roundToInt() * 0x010101
    }

    fun finish(hairs: IntArray): KnitAtlas {
        val top = TileStitches * cellHeight + 2
        for (strip in 0..1) {
            for (y in 0 until fuzzHeight) {
                val out = y / density
                val napY = (out * FeltPerDp + if (strip == 1) 200 else 40).toInt().mod(NapSide)
                val fade = 1 - smooth(0f, 6.5f, out)
                val root = .16f * (1 - smooth(-1f, 3f, out))
                for (x in 0 until 2 * TileStitches * cellWidth) {
                    val napX = (x / density * FeltPerDp).toInt().mod(NapSide)
                    val long = red(hairs[napY * NapSide + napX])
                    val short =
                        green(hairs[(napY + 300) % NapSide * NapSide + (napX + 190) % NapSide])
                    val alpha =
                        ((long * .9f + short * .8f).coerceIn(0f, 1f) * fade * .75f + root).coerceIn(
                            0f,
                            1f,
                        )
                    pixels[(top + strip * (fuzzHeight + 2) + y) * width + 1 + x] =
                        (alpha * 255).roundToInt() shl 24 or 0xFFFFFF
                }
            }
        }
        for (y in height - 2 until height) {
            pixels.fill(-1, y * width, y * width + 32)
        }
        return KnitAtlas(
            imageBitmapOf(pixels, width, height),
            density,
            spriteWidth,
            spriteHeight,
            fuzzHeight,
        )
    }
}

private fun red(pixel: Int): Float = (pixel shr 16 and 0xFF) / 255f

private fun green(pixel: Int): Float = (pixel shr 8 and 0xFF) / 255f

private fun blue(pixel: Int): Float = (pixel and 0xFF) / 255f

internal suspend fun bakeKnitAtlas(layout: KnitLayout, density: Float): KnitAtlas =
    withContext(Dispatchers.Default) {
        val plain = async { bakeYarnTileInBands(ribbed = false) }
        val ribbed = async { bakeYarnTileInBands(ribbed = true) }
        val hairs = async { bakeHairs() }
        val bake = AtlasBake(layout, density)
        val tiles = listOf(plain.await(), ribbed.await())
        val nap = hairs.await()
        List(TileStitches) { async { bake.row(it, tiles, nap) } }.awaitAll()
        bake.finish(nap)
    }

// The same on the caller's thread, for a preview, which has one frame to draw.
internal fun bakeKnitAtlasNow(layout: KnitLayout, density: Float): KnitAtlas {
    val tiles = listOf(bakeYarnTile(ribbed = false), bakeYarnTile(ribbed = true))
    val hairs = bakeHairs()
    val bake = AtlasBake(layout, density)
    repeat(TileStitches) { bake.row(it, tiles, hairs) }
    return bake.finish(hairs)
}

// How far past each side of the stage the felt goes, in dp: far enough that a pull at an edge
// uncovers nothing.
internal data class FeltReach(
    val left: Float = FeltMargin,
    val top: Float = FeltMargin,
    val right: Float = FeltMargin,
    val bottom: Float = FeltMargin,
) {
    companion object {
        // Past insets too, by whole px of the felt, so its fibres fall where they did.
        fun past(left: Float, top: Float, right: Float, bottom: Float): FeltReach {
            fun margin(inset: Float) = FeltMargin + ceil(inset * FeltPerDp) / FeltPerDp
            return FeltReach(margin(left), margin(top), margin(right), margin(bottom))
        }
    }
}

private class FeltBake(
    private val layout: KnitLayout,
    private val felt: Int,
    val nap: IntArray,
    private val reach: FeltReach,
) {
    val width = ceil((layout.width + reach.left + reach.right) * FeltPerDp).toInt()
    val height = ceil((layout.height + reach.top + reach.bottom) * FeltPerDp).toInt()
    val pixels = IntArray(width * height)
    private val cards = CardShapes(layout)

    fun rows(from: Int, until: Int) {
        val longer = max(layout.width, layout.height)
        val (lightX, lightY, lightZ) = RestLight
        for (j in from until until) {
            val y = (j + .5f) / FeltPerDp - reach.top
            for (i in 0 until width) {
                val x = (i + .5f) / FeltPerDp - reach.left
                val u = x * FeltPerDp - .5f
                val v = y * FeltPerDp - .5f
                val left = floor(u).toInt()
                val top = floor(v).toInt()
                val a = u - left
                val b = v - top
                val p0 = at(left, top)
                val p1 = at(left + 1, top)
                val p2 = at(left, top + 1)
                val p3 = at(left + 1, top + 1)
                val nx =
                    (mixed(mixed(red(p0), red(p1), a), mixed(red(p2), red(p3), a), b) - .5f) * .9f
                val ny =
                    (mixed(mixed(green(p0), green(p1), a), mixed(green(p2), green(p3), a), b) -
                        .5f) * .9f
                val tone = mixed(mixed(blue(p0), blue(p1), a), mixed(blue(p2), blue(p3), a), b)
                val facing =
                    max(0f, (nx * lightX + ny * lightY + lightZ) / sqrt(nx * nx + ny * ny + 1))
                val wide = cards.distance(x + lightX * 9, y + lightY * 9)
                val near = cards.distance(x + lightX * 2.5f, y + lightY * 2.5f)
                val pool =
                    1.05f -
                        .2f *
                            hypot(
                                (x - layout.width * .18f) / longer,
                                (y - layout.height * .12f) / longer,
                            )
                val shade =
                    sqrt(
                        (.34f + .92f * facing) *
                            (.84f + .32f * tone) *
                            (1 - .42f * (1 - smooth(-9f, 13f, wide))) *
                            (1 - .5f * (1 - smooth(-3f, 4f, near))) *
                            pool,
                    )
                pixels[j * width + i] =
                    0xFF000000.toInt() or
                        (shaded(felt shr 16, shade) shl 16) or
                        (shaded(felt shr 8, shade) shl 8) or
                        shaded(felt, shade)
            }
        }
    }

    private fun at(x: Int, y: Int): Int = nap[y.mod(NapSide) * NapSide + x.mod(NapSide)]

    private fun shaded(channel: Int, shade: Float): Int =
        ((channel and 0xFF) * shade).roundToInt().coerceIn(0, 255)

    fun finish(): ImageBitmap = imageBitmapOf(pixels, width, height)
}

// felt is 0xRRGGBB.
internal suspend fun bakeKnitFelt(
    layout: KnitLayout,
    felt: Int,
    nap: IntArray,
    reach: FeltReach = FeltReach(),
): ImageBitmap =
    withContext(Dispatchers.Default) {
        val bake = FeltBake(layout, felt, nap, reach)
        inBands(bake.height, bake::rows)
        bake.finish()
    }

internal fun bakeKnitFeltNow(
    layout: KnitLayout,
    felt: Int,
    nap: IntArray,
    reach: FeltReach = FeltReach(),
): ImageBitmap {
    val bake = FeltBake(layout, felt, nap, reach)
    bake.rows(0, bake.height)
    return bake.finish()
}
