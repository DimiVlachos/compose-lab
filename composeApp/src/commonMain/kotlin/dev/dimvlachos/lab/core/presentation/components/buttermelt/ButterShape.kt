@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val Arc = 9
private const val LongSide = 16
private const val ShortSide = 6
internal const val ButterColumns = 4 * Arc + 2 * LongSide + 2 * ShortSide

private const val Tilt = .68f
private const val PatWidth = 91f
private const val PatDepth = 29f
private const val PatHeight = 24f
private const val HalfPi = (PI / 2).toFloat()

// Pool blobs: x, y, radius under the cold pat, radius when all of it has melted.
private val Anchors =
    floatArrayOf(
        -66f,
        4f,
        17f,
        33f,
        -34f,
        -8f,
        18f,
        37f,
        2f,
        5f,
        18f,
        39f,
        36f,
        -7f,
        18f,
        36f,
        64f,
        3f,
        17f,
        31f,
        -52f,
        -12f,
        12f,
        30f,
        20f,
        13f,
        12f,
        31f,
        76f,
        -9f,
        8f,
        21f,
    )

// Android 12 without compiled code can leave small functions interpreted for a whole process.
internal inline fun butterLength(x: Float, y: Float): Float = sqrt(x * x + y * y)

internal inline fun butterBox(x: Float, y: Float, hx: Float, hy: Float, r: Float): Float {
    val a = abs(x) - hx + r
    val b = abs(y) - hy + r
    return min(max(a, b), 0f) + butterLength(max(a, 0f), max(b, 0f)) - r
}

internal class ButterNoise {
    val data = FloatArray(Size * Size * 4)

    init {
        var seed = 7L
        val layers =
            listOf(
                    listOf(
                        Layer(4, 4, .5),
                        Layer(8, 8, .28),
                        Layer(16, 16, .14),
                        Layer(32, 32, .08),
                    ),
                    listOf(Layer(64, 64, .3), Layer(128, 128, .4), Layer(256, 256, .3)),
                    listOf(Layer(6, 64, .4), Layer(12, 128, .3), Layer(3, 32, .3)),
                    listOf(
                        Layer(8, 8, .4),
                        Layer(16, 16, .3),
                        Layer(32, 32, .2),
                        Layer(64, 64, .1),
                    ),
                )
                .onEach { set ->
                    for (layer in set) {
                        for (i in layer.grid.indices) {
                            seed = seed * 16807 % 2147483647
                            layer.grid[i] = seed / 2147483647.0
                        }
                    }
                }
        for (y in 0 until Size) {
            for (x in 0 until Size) {
                for (channel in 0 until 4) {
                    var v = 0.0
                    for (layer in layers[channel]) v += layer.at(x, y) * layer.weight
                    data[(y * Size + x) * 4 + channel] = (255 * v).toInt() / 255f
                }
            }
        }
    }

    // Bilinear, as the prototype's texture was read.
    fun at(u: Float, v: Float, channel: Int): Float = butterNoiseAt(data, u, v, channel)

    private class Layer(val across: Int, val down: Int, val weight: Double) {
        val grid = DoubleArray(across * down)

        fun at(x: Int, y: Int): Double {
            val u = x.toDouble() / Size * across
            val v = y.toDouble() / Size * down
            val i = u.toInt()
            val j = v.toInt()
            val a = u - i
            val b = v - j
            val s = a * a * (3 - 2 * a)
            val t = b * b * (3 - 2 * b)
            val top = value(i, j) + (value(i + 1, j) - value(i, j)) * s
            val bottom = value(i, j + 1) + (value(i + 1, j + 1) - value(i, j + 1)) * s
            return top + (bottom - top) * t
        }

        private fun value(m: Int, n: Int) = grid[(n % down) * across + m % across]
    }

    companion object {
        const val Size = 256
    }
}

internal inline fun butterNoiseAt(data: FloatArray, u: Float, v: Float, channel: Int): Float {
    val size = ButterNoise.Size
    val x = (u - floor(u)) * size - .5f
    val y = (v - floor(v)) * size - .5f
    val i = floor(x).toInt()
    val j = floor(y).toInt()
    val a = x - i
    val b = y - j
    val left = i and 255
    val right = (i + 1) and 255
    val upper = (j and 255) shl 8
    val lower = ((j + 1) and 255) shl 8
    val top = data[(upper + left) * 4 + channel] * (1 - a) + data[(upper + right) * 4 + channel] * a
    val bottom =
        data[(lower + left) * 4 + channel] * (1 - a) + data[(lower + right) * 4 + channel] * a
    return top * (1 - b) + bottom * b
}

internal inline fun butterTop(
    data: FloatArray,
    x: Float,
    y: Float,
    hw: Float,
    hd: Float,
    hh: Float,
    dome: Float,
    wobble: Float,
    slide: Float,
    seed: Float,
): Float {
    val a = x / max(hw, 1f)
    val b = y / max(hd, 1f)
    val lumps = butterNoiseAt(data, (x + slide) / 120 + seed + .3f, y / 120 + seed + .3f, 3) - .5f
    return hh * (1 - dome * min(a * a + b * b, 1.6f)) + lumps * wobble * .28f
}

internal inline fun butterSlab(
    data: FloatArray,
    x: Float,
    y: Float,
    z: Float,
    hw: Float,
    hd: Float,
    hh: Float,
    round: Float,
    edge: Float,
    flare: Float,
    dome: Float,
    wobble: Float,
    slide: Float,
    seed: Float,
): Float {
    val foot =
        butterBox(x, y, hw, hd, round) +
            (butterNoiseAt(data, (x + slide) / 170 + seed, y / 170 + seed, 0) - .5f) * wobble
    val d = foot - flare * exp(-max(z, 0f) * .34f)
    val h = butterTop(data, x, y, hw, hd, hh, dome, wobble, slide, seed)
    val e = min(edge, max(h, .1f) * .92f)
    val a = d + e
    val b = z - h + e
    return min(max(a, b), 0f) + butterLength(max(a, 0f), max(b, 0f)) - e
}

private inline fun butterOutlinePoint(
    outline: FloatArray,
    data: FloatArray,
    n: Int,
    x: Float,
    y: Float,
    nx: Float,
    ny: Float,
    wobble: Float,
    slide: Float,
    seed: Float,
) {
    val out = -(butterNoiseAt(data, (x + slide) / 170 + seed, y / 170 + seed, 0) - .5f) * wobble
    outline[n] = x + nx * out
    outline[n + 1] = y + ny * out
    outline[n + 2] = nx
    outline[n + 3] = ny
}

// What a row's pictures measure: where the name sits from the row's middle, y up, and the sizes of
// the two pictures in dp and in pixels.
internal class ButterName(
    val width: Float,
    val centreX: Float,
    val centreY: Float,
    val pictureWidth: Float,
    val pictureHeight: Float,
    val inkWidth: Int,
    val inkHeight: Int,
    val smallWidth: Int,
    val smallHeight: Int,
)

internal class ButterShape {
    var s = 0f
    var th = 0f
    var cosTh = 1f
    var sinTh = 0f
    var lift = 0f
    var hw = 0f
    var hd = 0f
    var hh = 0f
    var corner = 0f
    var edge = 0f
    var cx = 0f
    var cy = 0f
    var slide = 0f
    var m = 0f
    var thin = 0f
    var cool = 0f
    var alpha = 1f
    var time = 0f
    var wobble = 0f
    var flare = 0f
    var dome = 0f
    var poolShows = 0f
    var dent = 0f
    var ink = 0f
    var small = 0f
    var seed = 0f
    var onPan = 0f
    var bubbles = 0f
    var inkX = 0f
    var inkY = 0f
    var inkScaleX = 1f
    var inkScaleY = 1f
    var rowWidth = 0f
    var rowHeight = 0f
    var density = 1f
    lateinit var name: ButterName

    val blobs = FloatArray(Anchors.size / 4 * 3)

    // x, y, the side's normal and the normal of the outline as drawn, for each column.
    val outline = FloatArray(ButterColumns * 6)

    val live
        get() = hh > .02f && hw > .5f

    val feather
        get() = .53f * min(1f, s * 20f)

    fun set(
        body: ButterBody,
        layout: ButterLayout,
        rowTop: Float,
        panY: Float,
        time: Float,
        cool: Float,
        name: ButterName,
        reduced: Boolean,
    ) {
        this.name = name
        rowWidth = layout.rowWidth
        rowHeight = layout.rowHeight
        density = layout.density
        val f = body.f
        s = butterMatter(body.dx, f)
        val e = butterSmooth(0f, 1f, s)
        m = body.m
        val left = max(0f, 1 - m)
        th = Tilt * e
        cosTh = cos(th)
        sinTh = sin(th)
        lift =
            if (reduced) 0f else max(0f, 52 * f * (1 - f) + 5 * butterProgress(body.dx) * (1 - f))
        hw = butterMix(rowWidth / 2, PatWidth * left.pow(.55f), e)
        hd = butterMix(rowHeight / 2, PatDepth * left.pow(.45f), e)
        hh = butterMix(.5f, PatHeight * left.pow(.52f), e)
        if (hh < .002f || left < .002f) hh = 0f
        cx = butterMix(layout.rowCentre + body.dx, layout.patX, f)
        cy =
            butterMix(rowTop + rowHeight / 2, panY + 10, f) + hh * sinTh * .5f * (1 - f) -
                lift * sinTh
        slide = if (reduced) 0f else 7 * butterSmooth(.1f, .9f, m)
        thin = body.thin
        this.cool = if (m > 0) cool else 0f
        alpha = butterClamp(body.alpha)
        this.time = if (reduced) 0f else time
        wobble = 1.1f * e + 15 * butterSmooth(0f, .8f, m) * sqrt(left)
        flare = 5.5f * butterSmooth(0f, .2f, m) * sqrt(left)
        dome = .24f * butterSmooth(0f, .7f, m)
        corner = butterMix(1f, min(8 + 20 * butterSmooth(0f, .5f, m), min(hw, hd)), e)
        edge = butterMix(.3f, 4.2f + 8 * butterSmooth(0f, .6f, m), e)
        poolShows = butterSmooth(0f, .03f, m)
        val sink = 1 - butterSmooth(.22f, .78f, m)
        dent = butterSmooth(.25f, .95f, s) * sink
        ink = butterMix(1f, .74f, butterSmooth(.3f, 1f, s)) * sink
        small = 1 - butterSmooth(.02f, .3f, s)
        seed = body.seed
        onPan = butterSmooth(.8f, 1f, f)
        bubbles =
            if (reduced) 0f
            else butterSmooth(.02f, .2f, m) * (1 - butterSmooth(0f, .5f, thin)) * (1 - cool)
        inkX = butterMix(name.centreX, 0f, e)
        inkY = butterMix(name.centreY, 1f, e)
        val fit = min(1.08f, 158 / name.width)
        inkScaleX = butterMix(1f, fit, e)
        inkScaleY = inkScaleX * butterMix(1f, 1 / cos(Tilt).pow(.62f), e)
        setBlobs()
    }

    private fun setBlobs() {
        val grow = butterSmooth(0f, 1f, m.pow(.62f))
        val shrink = 1 - .22f * butterSmooth(0f, 1f, thin)
        for (i in 0 until Anchors.size / 4) {
            val q = butterClamp((grow - i * .01f) / .93f)
            val run = if (i == 7) q * q else 0f
            blobs[i * 3] = Anchors[i * 4] * butterMix(.94f, 1f, q) + run * 17 + slide * .5f
            blobs[i * 3 + 1] = Anchors[i * 4 + 1] - run * 11
            blobs[i * 3 + 2] =
                (butterMix(Anchors[i * 4 + 2], Anchors[i * 4 + 3], q) - 7 * (1 - q)) * shrink +
                    .5f * sin(time * .6f + i * 2)
        }
    }

    fun outline(noise: ButterNoise) {
        val data = noise.data
        val outline = outline
        val hw = hw
        val hd = hd
        val wobble = wobble
        val slide = slide
        val seed = seed
        val r = min(corner, min(hw, hd))
        var n = 0
        for (q in 0 until 4) {
            val cornerX = (if (q == 0 || q == 3) 1 else -1) * (hw - r)
            val cornerY = (if (q < 2) 1 else -1) * (hd - r)
            for (i in 0 until Arc) {
                val a = (q + i.toFloat() / (Arc - 1)) * HalfPi
                val nx = cos(a)
                val ny = sin(a)
                val x = cornerX + nx * r
                val y = cornerY + ny * r
                butterOutlinePoint(outline, data, n, x, y, nx, ny, wobble, slide, seed)
                n += 6
            }
            val points = if (q % 2 == 1) ShortSide else LongSide
            val a = (q + 1) * HalfPi
            val nx = cos(a)
            val ny = sin(a)
            val endX = if (q == 0) -(hw - r) else if (q == 2) hw - r else cornerX
            val endY = if (q == 1) -(hd - r) else if (q == 3) hd - r else cornerY
            for (i in 1..points) {
                val t = i.toFloat() / (points + 1)
                val x = butterMix(cornerX, endX, t) + nx * r
                val y = butterMix(cornerY, endY, t) + ny * r
                butterOutlinePoint(outline, data, n, x, y, nx, ny, wobble, slide, seed)
                n += 6
            }
        }
        for (i in 0 until ButterColumns) {
            val before = ((i + ButterColumns - 1) % ButterColumns) * 6
            val after = ((i + 1) % ButterColumns) * 6
            val tx = outline[after] - outline[before]
            val ty = outline[after + 1] - outline[before + 1]
            val length = butterLength(tx, ty)
            val own = wobble < 1.5f || length <= .02f
            outline[i * 6 + 4] = if (own) outline[i * 6 + 2] else ty / length
            outline[i * 6 + 5] = if (own) outline[i * 6 + 3] else -tx / length
        }
    }

    fun top(noise: ButterNoise, x: Float, y: Float): Float =
        butterTop(noise.data, x, y, hw, hd, hh, dome, wobble, slide, seed)

    fun box(x: Float, y: Float): Float = butterBox(x, y, hw, hd, min(corner, min(hw, hd)))
}
