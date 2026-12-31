package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.graphics.ImageBitmap
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.mulberry
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal const val LightPerUnit = 2f
internal const val PrintPerUnit = 2.25f

private val log = Logger.withTag("SunPrint")
private val logged = mutableSetOf<String>()

internal inline fun <T> timedBake(name: String, bake: () -> T): T {
    val (value, taken) = measureTimedValue(bake)
    logBake(name, taken)
    return value
}

internal fun logBake(name: String, taken: Duration) {
    if (logged.add(name)) log.i { "Baked $name in ${taken.inWholeMilliseconds} ms" }
}

internal fun bakeNoise(): NoiseTile = timedBake("noise") { noiseTile() }

private fun noiseTile(): NoiseTile {
    val n = NoiseSize
    val r = mulberry(9)
    fun field(): FloatArray {
        val s = FloatArray(n * n)
        var amp = .5f
        for (cells in intArrayOf(8, 16, 32, 64)) {
            val v = FloatArray(cells * cells) { r().toFloat() }
            val z = n / cells
            for (y in 0 until n) {
                val down = y.toFloat() / z
                val j = down.toInt()
                val b = smooth(0f, 1f, down - j)
                val top = (j % cells) * cells
                val foot = ((j + 1) % cells) * cells
                for (x in 0 until n) {
                    val across = x.toFloat() / z
                    val i = across.toInt()
                    val a = smooth(0f, 1f, across - i)
                    val left = i % cells
                    val right = (i + 1) % cells
                    s[y * n + x] +=
                        amp *
                            lerp(
                                lerp(v[top + left], v[top + right], a),
                                lerp(v[foot + left], v[foot + right], a),
                                b,
                            )
                }
            }
            amp *= .5f
        }
        return s
    }
    val first = field()
    val second = field()
    fun level(v: Float) = (((v / .94f - .5f) * 1.5f + .5f).coerceIn(0f, 1f) * 255f).toInt()
    val tile =
        IntArray(n * n) {
            val grain = (r() * 255).toInt()
            (255 shl 24) or (level(first[it]) shl 16) or (level(second[it]) shl 8) or grain
        }
    val side = n + 2
    return NoiseTile(
        IntArray(side * side) {
            val x = (it % side - 1 + n) % n
            val y = (it / side - 1 + n) % n
            tile[y * n + x]
        },
    )
}

// [perUnit] pixels to a dp of the message, with [ArtPad] dp of room around it.
internal class Stencil(
    val width: Int,
    val height: Int,
    val perUnit: Float,
    val film: ByteArray?,
    val words: ByteArray?,
    val fern: ByteArray?,
)

// [index] is the zone, counting from 1.
internal class Occluder(
    val index: Int,
    val placed: Placed,
    val width: Float,
    val height: Float,
    val stencil: Stencil,
)

private class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

private fun Occluder.bounds(pad: Float): Bounds {
    val w = (width + 2 * pad) * placed.scale
    val h = (height + 2 * pad) * placed.scale
    val c = kotlin.math.abs(cos(placed.rotation))
    val s = kotlin.math.abs(sin(placed.rotation))
    val across = (w * c + h * s) / 2f
    val down = (w * s + h * c) / 2f
    return Bounds(placed.x - across, placed.y - down, placed.x + across, placed.y + down)
}

// Four numbers a message, by index: its box and its shadows, up to halfway to the next.
internal fun zonesOf(occluders: List<Occluder>, width: Float, height: Float): FloatArray {
    val zones = FloatArray(PaperLook.Zones * 4)
    val boxes = occluders.map { it.bounds(0f) }
    for ((i, o) in occluders.withIndex()) {
        val box = boxes[i]
        var left = 8f
        var top = 8f
        var right = 8f
        var bottom = 8f
        for ((k, other) in boxes.withIndex()) {
            if (k == i) continue
            val beside = other.left < box.right + 8f && box.left - 8f < other.right
            val level = other.top < box.bottom + 8f && box.top - 8f < other.bottom
            if (beside && other.top >= box.bottom - 2f) {
                bottom = min(bottom, max(0f, (other.top - box.bottom) / 2f))
            }
            if (beside && other.bottom <= box.top + 2f) {
                top = min(top, max(0f, (box.top - other.bottom) / 2f))
            }
            if (level && other.left >= box.right - 2f) {
                right = min(right, max(0f, (other.left - box.right) / 2f))
            }
            if (level && other.right <= box.left + 2f) {
                left = min(left, max(0f, (box.left - other.right) / 2f))
            }
        }
        val j = (o.index - 1) * 4
        zones[j] = max(0f, box.left - left)
        zones[j + 1] = max(0f, box.top - top)
        zones[j + 2] = min(width, box.right + right)
        zones[j + 3] = min(height, box.bottom + bottom)
    }
    return zones
}

// Every plane is opaque: Android caps a shader's colour at its alpha.
internal class LightMaps(
    val width: Float,
    val height: Float,
    val lightA: Plane,
    val lightB: Plane,
    val print: Plane,
    val zones: FloatArray,
) {
    val lightAImage: ImageBitmap by lazy { lightA.image() }
    val lightBImage: ImageBitmap by lazy { lightB.image() }
    val printImage: ImageBitmap by lazy { print.image() }

    // So that the first frame to draw them needn't make them.
    fun makeImages() {
        lightAImage
        lightBImage
        printImage
    }

    private fun Plane.image() = imageBitmapOf(pixels, width, height)
}

internal fun bakeMaps(
    width: Float,
    height: Float,
    occluders: List<Occluder>,
    noise: NoiseTile,
    images: Boolean = false,
): LightMaps {
    val (a, b) = timedBake("light map") { bakeLight(width, height, occluders) }
    val print = timedBake("print map") { bakePrint(width, height, occluders, noise) }
    return LightMaps(width, height, a, b, print, zonesOf(occluders, width, height))
}

/** One of the stencils' channels laid on the paper, [perUnit] pixels to a dp: the most wins. */
private fun coverage(
    into: ByteArray,
    wide: Int,
    high: Int,
    perUnit: Float,
    occluders: List<Occluder>,
    channel: (Stencil) -> ByteArray?,
) {
    for (o in occluders) {
        val source = channel(o.stencil) ?: continue
        val box = o.bounds(ArtPad)
        val c = cos(o.placed.rotation)
        val s = sin(o.placed.rotation)
        val k = o.stencil.perUnit / o.placed.scale
        val midX = (o.width / 2f + ArtPad) * o.stencil.perUnit
        val midY = (o.height / 2f + ArtPad) * o.stencil.perUnit
        val sw = o.stencil.width
        val sh = o.stencil.height
        val x0 = max(0, floor(box.left * perUnit).toInt())
        val x1 = min(wide - 1, ceil(box.right * perUnit).toInt())
        val y0 = max(0, floor(box.top * perUnit).toInt())
        val y1 = min(high - 1, ceil(box.bottom * perUnit).toInt())
        for (j in y0..y1) {
            val dy = (j + .5f) / perUnit - o.placed.y
            var at = j * wide + x0
            for (i in x0..x1) {
                val dx = (i + .5f) / perUnit - o.placed.x
                val u = (dx * c + dy * s) * k + midX - .5f
                val v = (dy * c - dx * s) * k + midY - .5f
                if (u > -1f && v > -1f && u < sw && v < sh) {
                    val iu = floor(u).toInt()
                    val iv = floor(v).toInt()
                    val tu = u - iu
                    val tv = v - iv
                    fun texel(x: Int, y: Int): Int =
                        if (x < 0 || y < 0 || x >= sw || y >= sh) 0
                        else source[y * sw + x].toInt() and 255
                    val top = texel(iu, iv) * (1f - tu) + texel(iu + 1, iv) * tu
                    val foot = texel(iu, iv + 1) * (1f - tu) + texel(iu + 1, iv + 1) * tu
                    val value = (top * (1f - tv) + foot * tv + .5f).toInt()
                    if (value > (into[at].toInt() and 255)) into[at] = value.toByte()
                }
                at++
            }
        }
    }
}

private const val Suns = 14

// The prototype's fourteen suns, each casting its shadow its own way, kept at six stops.
internal fun bakeLight(
    width: Float,
    height: Float,
    occluders: List<Occluder>,
): Pair<Plane, Plane> {
    val wide = ceil(width * LightPerUnit).toInt()
    val high = ceil(height * LightPerUnit).toInt()
    val film = ByteArray(wide * high)
    val leaves = ByteArray(wide * high)
    coverage(film, wide, high, LightPerUnit, occluders) { it.film }
    coverage(leaves, wide, high, LightPerUnit, occluders) { it.fern }
    val filmThrough = FloatArray(256) { (1f - it / 255f).pow(2.5f) }
    val leafThrough = FloatArray(256) { (1f - it / 255f).pow(2.6f) }

    val dx = FloatArray(Suns)
    val dy = FloatArray(Suns)
    for (i in 0 until Suns) {
        val s = (i + .5f) / Suns
        dx[i] = -(s * 2f - 1f) * 5.2f * LightPerUnit
        dy[i] = (3f - 1.6f * sin(s * PI.toFloat())) * LightPerUnit
    }
    val weights = FloatArray(wide * Suns)
    for (x in 0 until wide) {
        val c = .27f + .46f * ((x + .5f) / LightPerUnit / width)
        for (i in 0 until Suns) {
            val d = ((i + .5f) / Suns - c) / .25f
            weights[x * Suns + i] = .12f + exp(-d * d)
        }
    }

    val open = -1
    val a = IntArray(wide * high) { open }
    val b = IntArray(wide * high) { open }
    val film0 =
        Shifted(film, wide, high, FloatArray(Suns) { -dx[it] }, FloatArray(Suns) { -dy[it] })
    val leaf0 =
        Shifted(
            leaves,
            wide,
            high,
            FloatArray(Suns) { -dx[it] * .16f },
            FloatArray(Suns) { -dy[it] * .16f },
        )
    val ratios = FloatArray(6)
    val done = BooleanArray(wide * high)
    // Only the messages' own zones can be shaded; the rest is open paper.
    val zones = zonesOf(occluders, width, height)
    for (z in 0 until PaperLook.Zones) {
        if (zones[z * 4 + 2] <= zones[z * 4]) continue
        val x0 = max(0, floor(zones[z * 4] * LightPerUnit).toInt() - 1)
        val y0 = max(0, floor(zones[z * 4 + 1] * LightPerUnit).toInt() - 1)
        val x1 = min(wide - 1, ceil(zones[z * 4 + 2] * LightPerUnit).toInt() + 1)
        val y1 = min(high - 1, ceil(zones[z * 4 + 3] * LightPerUnit).toInt() + 1)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val at = y * wide + x
                if (done[at]) continue
                done[at] = true
                var sum = 0f
                var all = 0f
                var stop = 0
                for (i in 0 until Suns) {
                    val w = weights[x * Suns + i]
                    sum += w * filmThrough[film0.at(x, y, i)] * leafThrough[leaf0.at(x, y, i)]
                    all += w
                    if (i + 1 == SunStops[stop]) {
                        ratios[stop] = sum / all
                        stop++
                    }
                }
                a[at] = argb(ratios[0], ratios[1], ratios[2], 1f)
                b[at] = argb(ratios[3], ratios[4], ratios[5], 1f)
            }
        }
    }
    return Plane(a, wide, high, LightPerUnit) to Plane(b, wide, high, LightPerUnit)
}

// The offsets are the same everywhere, so their weights are worked out once.
private class Shifted(
    private val source: ByteArray,
    private val wide: Int,
    private val high: Int,
    dx: FloatArray,
    dy: FloatArray,
) {
    private val ix = IntArray(dx.size) { floor(dx[it]).toInt() }
    private val iy = IntArray(dy.size) { floor(dy[it]).toInt() }
    private val w00 = FloatArray(dx.size) { (1f - (dx[it] - ix[it])) * (1f - (dy[it] - iy[it])) }
    private val w10 = FloatArray(dx.size) { (dx[it] - ix[it]) * (1f - (dy[it] - iy[it])) }
    private val w01 = FloatArray(dx.size) { (1f - (dx[it] - ix[it])) * (dy[it] - iy[it]) }
    private val w11 = FloatArray(dx.size) { (dx[it] - ix[it]) * (dy[it] - iy[it]) }

    fun at(x: Int, y: Int, i: Int): Int {
        val x0 = (x + ix[i]).coerceIn(0, wide - 1)
        val x1 = (x + ix[i] + 1).coerceIn(0, wide - 1)
        val y0 = (y + iy[i]).coerceIn(0, high - 1) * wide
        val y1 = (y + iy[i] + 1).coerceIn(0, high - 1) * wide
        return ((source[y0 + x0].toInt() and 255) * w00[i] +
                (source[y0 + x1].toInt() and 255) * w10[i] +
                (source[y1 + x0].toInt() and 255) * w01[i] +
                (source[y1 + x1].toInt() and 255) * w11[i] +
                .5f)
            .toInt()
    }
}

// The rows share their columns, so a pixel costs one mix instead of a call into the tile.
private class NoiseRow(private val noise: NoiseTile, channel: Int, across: FloatArray) {
    private val shift = 16 - channel * 8
    private val at = IntArray(across.size)
    private val t = FloatArray(across.size)
    private val line = FloatArray(NoiseSize + 2)

    init {
        for (i in across.indices) {
            val x = (across[i] - floor(across[i])) * NoiseSize + .5f
            at[i] = x.toInt()
            t[i] = x - at[i]
        }
    }

    fun to(v: Float) {
        val y = (v - floor(v)) * NoiseSize + .5f
        val top = y.toInt()
        val down = y - top
        val side = NoiseSize + 2
        for (x in 0 until side) {
            val above = noise.pixels[top * side + x] shr shift and 255
            val below = noise.pixels[(top + 1) * side + x] shr shift and 255
            line[x] = (above * (1f - down) + below * down) / 255f
        }
    }

    operator fun get(i: Int): Float {
        val left = line[at[i]]
        return left + (line[at[i] + 1] - left) * t[i]
    }
}

// Red: the words that touch the paper. Green: the coat brushed on. Blue: how thick it lies.
internal fun bakePrint(
    width: Float,
    height: Float,
    occluders: List<Occluder>,
    noise: NoiseTile,
): Plane {
    val wide = ceil(width * PrintPerUnit).toInt()
    val high = ceil(height * PrintPerUnit).toInt()
    val words = ByteArray(wide * high)
    coverage(words, wide, high, PrintPerUnit, occluders) { it.words }
    val through = IntArray(256) { ((1f - it / 255f).pow(2.2f) * 255f + .5f).toInt() }
    val tile = noise.copy()
    val b2 = FloatArray(wide) { tile.at((it + .5f) / PrintPerUnit / 330f, .71f, 0) - .5f }
    val pixels = IntArray(wide * high)
    val slow = FloatArray(3)
    val rough = FloatArray(3)
    for (j in 0 until high) {
        val y = (j + .5f) / PrintPerUnit
        val lf = tile.at(.21f, y / 420f, 0) - .5f
        val rt = tile.at(.63f, y / 420f, 1) - .5f
        for (i in 0 until wide) {
            val x = (i + .5f) / PrintPerUnit
            tile.at(x / 70f, y / 1500f, slow)
            tile.at(x / 26f, y / 420f, rough)
            val br = slow[1] - .5f
            val fine = rough[0] - .5f
            val top = y - (17f + br * 15f + b2[i] * 11f)
            val foot = height - 17f + br * 15f - b2[i] * 11f - y
            val ed = min(top, foot)
            val side = min(x - (14f + lf * 8f), width - 14f + rt * 8f - x) + fine * 2f
            val near = min(ed, side)
            var coat = smooth(0f, 2.4f, near)
            coat *= lerp(1f, smooth(-.16f, .06f, fine + br * .5f), 1f - smooth(0f, 11f, ed))
            val dens = 1f - .085f * smooth(-.1f, .42f, br + fine * .2f) - .07f * b2[i]
            val pool = 1f - smooth(0f, 7f, near)
            val at = j * wide + i
            val word = through[words[at].toInt() and 255]
            pixels[at] =
                (255 shl 24) or
                    (word shl 16) or
                    ((coat * 255f + .5f).toInt() shl 8) or
                    (dens * (1f + .05f * pool) / 1.1f * 255f + .5f).toInt().coerceIn(0, 255)
        }
    }
    return Plane(pixels, wide, high, PrintPerUnit)
}
