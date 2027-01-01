package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal const val LinenScale = 3

// The linen's picture is kept this much darker than the cloth, so that its brightest threads are
// not cut off. The paint brightens it again.
internal const val LinenDim = .92f

internal const val WeaveSize = 510
private const val Threads = 102

internal class BedsheetLinen(
    val cloth: ImageBitmap,
    val band: ImageBitmap,
    val bandWidth: Float,
    val bandHeight: Float,
)

internal class Weave(val leanX: FloatArray, val leanY: FloatArray, val bright: FloatArray)

internal fun weave(): Weave {
    val leanX = FloatArray(WeaveSize * WeaveSize)
    val leanY = FloatArray(WeaveSize * WeaveSize)
    val bright = FloatArray(WeaveSize * WeaveSize)
    fun random(seed: Int): Double {
        val q = sin(seed * 127.1) * 43758.5453
        return q - floor(q)
    }
    fun thread(seed: Int) =
        doubleArrayOf(random(seed + 1), random(seed + 300) * 6.28, random(seed + 77))
    val across = Array(Threads) { thread(it) }
    val along = Array(Threads) { thread(it + 900) }
    fun slub(thread: DoubleArray, at: Int): Double =
        .5 + .5 * sin(at * 6.28318 / WeaveSize * (2 + (thread[2] * 4).toInt()) + thread[1])
    for (y in 0 until WeaveSize) {
        for (x in 0 until WeaveSize) {
            val a = x / 5f
            val b = y / 5f
            val i = a.toInt()
            val j = b.toInt()
            val fx = a - i - .5f
            val fy = b - j - .5f
            val over = (i + j) and 1 == 1
            val warp = across[i]
            val weft = along[j]
            val k = y * WeaveSize + x
            leanX[k] = (128 + if (over) 190 * fx else 60 * fx).toInt() / 255f - .5f
            leanY[k] = (128 + if (over) 60 * fy else 190 * fy).toInt() / 255f - .5f
            val own =
                if (over) (warp[0] - .5) * 150 + (slub(warp, y) - .5) * 90
                else (weft[0] - .5) * 150 + (slub(weft, x) - .5) * 90
            val dip = 90 * (abs(if (over) fx else fy) - .25f)
            bright[k] = (128 + own - dip).coerceIn(0.0, 255.0).toFloat() / 255f
        }
    }
    return Weave(leanX, leanY, bright)
}

private fun hash(x: Float, y: Float): Float {
    var px = x * 123.34f
    var py = y * 456.21f
    px -= floor(px)
    py -= floor(py)
    val d = px * (px + 45.32f) + py * (py + 45.32f)
    px += d
    py += d
    val product = px * py
    return product - floor(product)
}

private fun noise(x: Float, y: Float): Float {
    val ix = floor(x)
    val iy = floor(y)
    var fx = x - ix
    var fy = y - iy
    fx = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f)
    fy = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f)
    val a = hash(ix, iy)
    val b = hash(ix + 1f, iy)
    val c = hash(ix, iy + 1f)
    val d = hash(ix + 1f, iy + 1f)
    val top = a + (b - a) * fx
    return top + (c + (d - c) * fx - top) * fy
}

private fun rough(x: Float, y: Float): Float {
    var a = .5f
    var sum = 0f
    var px = x
    var py = y
    repeat(4) {
        sum += a * noise(px, py)
        val nx = (.8f * px - .6f * py) * 2.03f + 7.1f
        py = (.6f * px + .8f * py) * 2.03f + 7.1f
        px = nx
        a *= .5f
    }
    return sum
}

private fun crease(x: Float, y: Float): Float {
    val n = noise(x, y) * 2f - 1f
    return exp(-n * n * 16f)
}

private fun square(x: Float) = x * x

private class Relief(
    val width: Float,
    val length: Float,
    val cuff: Float,
    val button: Rect?,
) {
    fun at(x: Float, y: Float): Float {
        val wx = x + 26f * rough(x / 90f, y / 90f)
        val wy = y + 26f * rough(x / 90f + 9f, y / 90f + 9f)
        val body = smooth(0f, 1f, (y - cuff) / 14f)
        var h = 9f * rough(wx / 120f, wy / 90f) + 3.2f * rough(wx / 26f + 3f, wy / 40f + 3f)
        h +=
            (2f * crease((.86f * wx - .5f * wy) / 150f + 2f, (.5f * wx + .86f * wy) / 46f + 2f) +
                .9f *
                    crease(
                        (.93f * wx - .36f * wy) / 190f + 7f,
                        (.36f * wx + .93f * wy) / 52f + 7f,
                    )) * (.5f + .5f * body)
        h += 1.1f * exp(-abs(x - width * .5f) / 2.2f) * body
        h += 1.5f * exp(-abs(y - cuff - (length - cuff) * .36f) / 1.6f)
        h += 2.2f * (1f - smooth(cuff - 1.2f, cuff + 1.2f, y))
        h += .55f * sin(x * 1.43f) * exp(-square((y - 51.5f) / 5f))
        h += rough(x / 5f, y / 16f) * exp(-square((y - cuff + 4f) / 8f))
        val edge = min(x, width - x)
        h +=
            1.3f * smooth(0f, 2.5f, edge) + .9f * exp(-square((edge - 3.5f) / 3f)) -
                .9f * exp(-square((edge - 8f) / 1.2f)) +
                .5f * sin(y * .9f) * exp(-square((edge - 6f) / 3f))
        h += 1.4f * smooth(0f, 2.5f, y)
        val patch = button
        if (patch != null) {
            val b = outside(x, y, patch, 5f)
            h +=
                1.8f * smooth(1f, -1.5f, b) - .8f * exp(-square((b + 5f) / 1.6f)) +
                    .45f * sin((x + y) * .79f) * exp(-square((b + 3f) / 3.5f)) +
                    .8f * rough(x / 7f, y / 7f) * exp(-square((b - 4f) / 6f))
        }
        return h
    }
}

private fun outside(x: Float, y: Float, rect: Rect, radius: Float): Float {
    val dx = abs(x - rect.center.x) - rect.width / 2 + radius
    val dy = abs(y - rect.center.y) - rect.height / 2 + radius
    val ox = max(dx, 0f)
    val oy = max(dy, 0f)
    return sqrt(ox * ox + oy * oy) + min(max(dx, dy), 0f) - radius
}

private const val Workers = 4

private const val Around = 6

private suspend fun inStrips(rows: Int, action: (Int) -> Unit) = coroutineScope {
    (0 until Workers)
        .map { worker ->
            async {
                for (row in rows * worker / Workers until rows * (worker + 1) / Workers) {
                    ensureActive()
                    action(row)
                }
            }
        }
        .awaitAll()
}

internal suspend fun weaveBedsheetLinen(
    width: Float,
    length: Float,
    cuff: Float,
    button: Rect?,
    bandWidth: Float,
    bandHeight: Float,
    colors: BedsheetColors,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): BedsheetLinen =
    withContext(dispatcher) {
        val weave = weave()
        BedsheetLinen(
            cloth = cloth(weave, Relief(width, length, cuff, button), colors),
            band = band(weave, bandWidth, bandHeight, colors),
            bandWidth = bandWidth,
            bandHeight = bandHeight,
        )
    }

private suspend fun cloth(weave: Weave, relief: Relief, colors: BedsheetColors): ImageBitmap {
    val across = ceil(relief.width).toInt() + 1
    val down = ceil(relief.length).toInt() + 1
    val stride = across + 2 * Around
    val height = FloatArray(stride * (down + 2 * Around))
    inStrips(down + 2 * Around) { row ->
        for (column in 0 until stride) {
            height[row * stride + column] =
                relief.at((column - Around).toFloat(), (row - Around).toFloat())
        }
    }
    val slopeX = FloatArray(across * down)
    val slopeY = FloatArray(across * down)
    val proud = FloatArray(across * down)
    inStrips(down) { row ->
        for (column in 0 until across) {
            val at = (row + Around) * stride + column + Around
            val around =
                height[at + Around] +
                    height[at - Around] +
                    height[at + Around * stride] +
                    height[at - Around * stride]
            val i = row * across + column
            slopeX[i] = ((height[at + 1] - height[at - 1]) / 2f).coerceIn(-1f, 1f)
            slopeY[i] = ((height[at + stride] - height[at - stride]) / 2f).coerceIn(-1f, 1f)
            proud[i] = (.5f + (height[at] - around * .25f) * .14f).coerceIn(0f, 1f)
        }
    }

    val wide = ceil(relief.width * LinenScale).toInt()
    val tall = ceil(relief.length * LinenScale).toInt()
    val pixels = IntArray(wide * tall)
    val hem = Hemstitch(relief.width, colors)
    val linen = colors.linen
    val ambient = colors.ambient
    val sun = colors.sun
    val flatRed = ambient.red + sun.red * .86f
    val flatGreen = ambient.green + sun.green * .86f
    val flatBlue = ambient.blue + sun.blue * .86f
    inStrips(tall) { row ->
        val v = (row + .5f) / LinenScale
        val cellY = min(v.toInt(), down - 2)
        val fy = (v - cellY).coerceIn(0f, 1f)
        val out = FloatArray(3)
        for (column in 0 until wide) {
            val u = (column + .5f) / LinenScale
            val cellX = min(u.toInt(), across - 2)
            val fx = (u - cellX).coerceIn(0f, 1f)
            val at = cellY * across + cellX
            fun between(map: FloatArray): Float {
                val top = map[at] + (map[at + 1] - map[at]) * fx
                val foot = map[at + across] + (map[at + across + 1] - map[at + across]) * fx
                return top + (foot - top) * fy
            }
            val thread = row % WeaveSize * WeaveSize + column % WeaveSize
            val gx = between(slopeX) * .62f + weave.leanX[thread] * .34f
            val gy = between(slopeY) * .62f + weave.leanY[thread] * .34f
            val raised = between(proud)
            val bright = weave.bright[thread]
            val nz = 1f / sqrt(gx * gx + gy * gy + 1f)
            val facing = max((-gx * SunDirectionX - gy * SunDirectionY + SunDirectionZ) * nz, 0f)
            val lit = facing / SunDirectionZ
            val open = .8f + .28f * raised
            val sky = (.8f + .2f * nz) * open
            val window = .86f * lit * (1f + (open - 1f) * .5f)
            val grain = .955f + .09f * bright
            out[0] = linen.red * grain * (ambient.red * sky + sun.red * window) / flatRed
            out[1] = linen.green * grain * (ambient.green * sky + sun.green * window) / flatGreen
            out[2] = linen.blue * grain * (ambient.blue * sky + sun.blue * window) / flatBlue
            hem.over(out, u, v, bright, raised)
            for (k in 0 until 3) {
                val c = out[k].coerceIn(0f, 1f)
                out[k] = (c + (c * c * (3f - 2f * c) - c) * .1f) * LinenDim
            }
            pixels[row * wide + column] = argb(1f, out[0], out[1], out[2])
        }
    }
    return imageBitmapOf(pixels, wide, tall)
}

private class Hemstitch(private val width: Float, colors: BedsheetColors) {
    private val hole = colors.hemHole
    private val thread = colors.hemThread

    fun over(out: FloatArray, u: Float, v: Float, bright: Float, raised: Float) {
        if (v < 46f || v > 57f || u < 9f || u > width - 9f) return
        val rung = floor((u - 10f) / 4.4f)
        if (rung >= 0f && 10f + rung * 4.4f < width - 9f) {
            val from = 10f + rung * 4.4f
            val d = outside(u, v, Rect(from, 48.5f, from + 2f, 54.5f), 1f)
            lay(out, hole, (.5f - d * LinenScale).coerceIn(0f, 1f), bright, raised)
        }
        val half = .5f / LinenScale
        val along = covered(u, half, 10f, width - 10f)
        val rows = covered(v, half, 47.3f, 48.2f) + covered(v, half, 54.9f, 55.8f)
        lay(out, thread, along * rows, bright, raised)
    }

    private fun covered(at: Float, half: Float, from: Float, to: Float) =
        max(0f, min(at + half, to) - max(at - half, from)) / (2 * half)

    private fun lay(out: FloatArray, color: Color, cover: Float, bright: Float, raised: Float) {
        if (cover <= 0f) return
        val alpha = color.alpha * cover
        val under = 1f - alpha * (.95f + .05f * bright)
        val shade = (.94f + .12f * (bright - .5f)) * (1f + (raised * .3f - .15f) * .6f) * alpha
        out[0] = out[0] * under + color.red * shade
        out[1] = out[1] * under + color.green * shade
        out[2] = out[2] * under + color.blue * shade
    }
}

private fun band(weave: Weave, width: Float, height: Float, colors: BedsheetColors): ImageBitmap {
    val wide = ceil((width + 2) * LinenScale).toInt()
    val tall = ceil((height + 2) * LinenScale).toInt()
    val pixels = IntArray(wide * tall)
    val half = height / 2
    val dye = colors.dye
    for (row in 0 until tall) {
        val v = (row + .5f) / LinenScale - 1f
        val from = abs(v - half)
        val inside = smooth(half + .5f, half - .5f, from)
        val in_ = half - from
        val stripe =
            max(
                smooth(.6f, -.6f, abs(in_ - 3f) - 1.6f),
                smooth(.6f, -.6f, abs(in_ - 7f) - .55f),
            )
        for (column in 0 until wide) {
            val u = (column + .5f) / LinenScale - 1f
            val cover = inside * min(u + .5f, width - u + .5f).coerceIn(0f, 1f)
            if (cover <= 0f) continue
            val thread = row % WeaveSize * WeaveSize + column % WeaveSize
            val bright = weave.bright[thread]
            val taken = (.72f + .5f * (bright - .5f) + .25f * weave.leanX[thread]).coerceIn(0f, 1f)
            val tint = cover * colors.bandTint
            val dyed = cover * stripe * taken
            val alpha = 1f - (1f - tint) * (1f - dyed)
            val grain = (.955f + .09f * bright) * LinenDim
            pixels[row * wide + column] =
                argb(alpha, dye.red * grain, dye.green * grain, dye.blue * grain)
        }
    }
    return imageBitmapOf(pixels, wide, tall)
}
