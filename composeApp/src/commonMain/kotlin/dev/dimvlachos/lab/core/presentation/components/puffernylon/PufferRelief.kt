@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Inline on purpose: a JIT-only phone can leave small functions in hot loops interpreted.

// Pixels of the jacket's pictures to a dp.
internal const val ReliefScale = 1.5f
// The maps keep heights in 256ths of a dp and the distance to a seam in 32nds.
internal const val HeightSteps = 256f
internal const val SeamSteps = 32f

private const val TileDp = 16
private const val GridDp = 3
private const val PuckerReach = 11f
private const val SeekStitchWidth = 2.4f
private const val Samples = 8
private const val StarAngles = 512
private const val StarDepths = 33
private const val ExpSteps = 256
// The finger's creases die out at four times their spread.
private const val ExpReach = 4
// Cloth creased less than this is left to the pictures.
internal const val CreaseShows = .03f
private const val Grain = .035f / 254f

private inline fun fraction(v: Float): Float {
    val f = v - v.toInt()
    return if (f < 0f) f + 1f else f
}

private inline fun unitSmooth(t: Float): Float =
    if (t <= 0f) 0f else if (t >= 1f) 1f else t * t * (3f - 2f * t)

private inline fun smooth(from: Float, to: Float, x: Float): Float =
    unitSmooth((x - from) / (to - from))

private inline fun within(i: Int, size: Int): Int = if (i < 0) 0 else if (i >= size) size - 1 else i

internal inline fun restingHeight(
    base: Float,
    pleats: Float,
    creases: Float,
    pucker: Float,
    pressure: Float,
): Float {
    val m = if (pressure < .04f) .04f else pressure
    val loose = if (m < 1f) 1f - m else 0f
    return base * m +
        pleats * (.86f + .4f * loose) +
        creases * (.015f + .75f * loose * loose) * unitSmooth((base + 4f * loose) / 12f) - pucker
}

// Off the main thread it can be made in strips: every survey row first, then every
// fill row.
internal class PufferMaps(
    val pattern: PufferPattern,
    val scale: Float = ReliefScale,
    val slopes: FloatArray = pufferSlopes(),
) {
    val width = (pattern.width * scale).roundToInt()
    val height = (pattern.height * scale).roundToInt()
    val base = ShortArray(width * height)
    val pleats = ShortArray(width * height)
    val creases = ShortArray(width * height)
    val pucker = ShortArray(width * height)
    val seam = ByteArray(width * height)
    val chamber = ByteArray(width * height)
    // Noise at 13 and 9 dp, which turns the star of creases under a finger, and the weave's grain.
    val coarseNoise = ByteArray(width * height)
    val fineNoise = ByteArray(width * height)
    val grain = ByteArray(width * height)

    // Where the eight samples of a soft shadow lie, from near to far towards the window.
    val shadowX = IntArray(Samples)
    val shadowY = IntArray(Samples)
    val shadowDrop = FloatArray(Samples)
    val shadowFall = FloatArray(Samples)

    // Near a seam the distance to it over the loft is smooth, away from it the loft itself is: both
    // are kept on a grid 3 dp apart, with the seam nearest to each of its points.
    private val gridColumns = ceil(pattern.width / GridDp).toInt() + 2
    val gridRows = ceil(pattern.height / GridDp).toInt() + 2
    private val ratio = FloatArray(gridColumns * gridRows)
    private val loft = FloatArray(gridColumns * gridRows)
    private val near = IntArray(gridColumns * gridRows)

    private val segments = pattern.segments.size / 4
    private val startX = FloatArray(segments)
    private val startY = FloatArray(segments)
    private val wayX = DoubleArray(segments)
    private val wayY = DoubleArray(segments)
    private val length = DoubleArray(segments)

    init {
        val all = pattern.segments
        for (s in 0 until segments) {
            val dx = (all[s * 4 + 2] - all[s * 4]).toDouble()
            val dy = (all[s * 4 + 3] - all[s * 4 + 1]).toDouble()
            val l = sqrt(dx * dx + dy * dy)
            startX[s] = all[s * 4]
            startY[s] = all[s * 4 + 1]
            wayX[s] = dx / l
            wayY[s] = dy / l
            length[s] = l
        }
        for (i in 0 until Samples) {
            val t = (i + 1) * (i + 1) * .42f + 1f
            shadowX[i] = (PufferLight.towardsX * t * scale).toInt()
            shadowY[i] = (PufferLight.towardsY * t * scale).toInt()
            shadowDrop[i] = t * PufferLight.rise
            shadowFall[i] = 1f / (t * .55f + 1f)
        }
    }

    // In doubles: where two lengths of seam meet they are equally near, and rounding in floats
    // would pick the other one and fold the pleats another way.
    fun survey(from: Int, until: Int) {
        for (j in from until until) {
            val py = (j * GridDp).toDouble()
            for (i in 0 until gridColumns) {
                val px = (i * GridDp).toDouble()
                var pull = 0.0
                var best = 1e9
                var nearest = 0
                for (s in 0 until segments) {
                    val wx = px - startX[s]
                    val wy = py - startY[s]
                    val dx = wayX[s]
                    val dy = wayY[s]
                    val l = length[s]
                    val x = wx * dx + wy * dy
                    val t = if (x < 0.0) 0.0 else if (x > l) l else x
                    val ex = wx - dx * t
                    val ey = wy - dy * t
                    val m = ex * ex + ey * ey
                    if (m < best) {
                        best = m
                        nearest = s
                    }
                    var r2 = wx * wx + wy * wy - x * x
                    r2 = (if (r2 > 0.0) r2 else 0.0) + .2
                    val b = l - x
                    pull += (b / sqrt(r2 + b * b) + x / sqrt(r2 + x * x)) / r2
                }
                val o = j * gridColumns + i
                near[o] = nearest
                val open = 1 / sqrt(max(pull * .5, 1e-7))
                loft[o] = open.toFloat()
                ratio[o] = (sqrt(best + .2) / open).toFloat()
            }
        }
    }

    fun fill(from: Int, until: Int) {
        chambers(from, until)
        cloth(from, until)
        stitches(from, until)
    }

    inline fun restingHeight(o: Int, pressure: Float): Float =
        restingHeight(
            base[o] / HeightSteps,
            pleats[o] / HeightSteps,
            creases[o] / HeightSteps,
            pucker[o] / HeightSteps,
            pressure,
        )

    fun restingHeights(pressure: Float, from: Int, until: Int, into: FloatArray) {
        for (o in from * width until until * width) into[o] = restingHeight(o, pressure)
    }

    // tones holds each chamber's linear colour; the row is written as opaque ARGB.
    fun lightRow(
        heights: FloatArray,
        y: Int,
        from: Int,
        until: Int,
        tones: FloatArray,
        amb: Float,
        key: Float,
        into: IntArray,
        at: Int,
    ) {
        val slopes = slopes
        val gamma = PufferLight.gamma
        val width = width
        val height = height
        val scale = scale
        val py = (y + .5f) / scale
        for (x in from until until) {
            val o = y * width + x
            val h = heights[o]
            val right = heights[if (x < width - 1) o + 1 else o]
            val left = heights[if (x > 0) o - 1 else o]
            val below = heights[if (y < height - 1) o + width else o]
            val above = heights[if (y > 0) o - width else o]
            var shadow = 0f
            for (k in 0 until Samples) {
                val sample =
                    heights[within(y + shadowY[k], height) * width + within(x + shadowX[k], width)]
                val v = (sample - h - shadowDrop[k]) * shadowFall[k]
                if (v > shadow) shadow = v
            }
            val tone = chamber[o] * 3
            into[at + x - from] =
                nylonLight(
                    slopes,
                    (x + .5f) / scale,
                    py,
                    (right - left) * .5f * scale,
                    (below - above) * .5f * scale,
                    h,
                    (seam[o].toInt() and 255) / SeamSteps,
                    shadow,
                    grain[o] * Grain,
                    amb,
                    key,
                ) { body, wrap, red, green, blue ->
                    nylonColor(
                        gamma,
                        tones[tone],
                        tones[tone + 1],
                        tones[tone + 2],
                        body,
                        wrap,
                        red,
                        green,
                        blue,
                        255,
                    )
                }
        }
    }

    // Each chamber's outline, laid over the ones before it a row at a time.
    private fun chambers(from: Int, until: Int) {
        val all = pattern.chambers
        val crossings = FloatArray(all.maxOf { it.outline.size / 2 })
        for (y in from until until) {
            val py = (y + .5f) / scale
            val row = y * width
            for (c in all.indices) {
                val outline = all[c].outline
                var count = 0
                var j = outline.size - 2
                var i = 0
                while (i < outline.size) {
                    val y0 = outline[i + 1]
                    val y1 = outline[j + 1]
                    if ((y0 > py) != (y1 > py)) {
                        val x0 = outline[i]
                        val cross = (outline[j] - x0) * (py - y0) / (y1 - y0) + x0
                        var k = count++
                        while (k > 0 && crossings[k - 1] > cross) {
                            crossings[k] = crossings[k - 1]
                            k--
                        }
                        crossings[k] = cross
                    }
                    j = i
                    i += 2
                }
                for (pair in 0 until count - 1 step 2) {
                    // The pixels whose middles lie inside.
                    val first = max(0, ceil(crossings[pair] * scale - .5f).toInt())
                    val end = min(width, ceil(crossings[pair + 1] * scale - .5f).toInt())
                    if (end > first) chamber.fill(c.toByte(), row + first, row + end)
                }
            }
        }
    }

    // The noises work in doubles: in floats the hash gives other creases.
    private fun cloth(from: Int, until: Int) {
        val noise = Noise()
        val scale = scale.toDouble()
        for (y in from until until) {
            val py = (y + .5) / scale
            val v = py / GridDp
            val j = v.toInt()
            val fv = (v - j).toFloat()
            for (x in 0 until width) {
                val px = (x + .5) / scale
                val u = px / GridDp
                val i = u.toInt()
                val fu = (u - i).toFloat()
                val o = y * width + x
                var best = 1e9
                var footX = 0.0
                var footY = 0.0
                var alongX = 1.0
                var alongY = 0.0
                var was = -1
                for (corner in 0 until 4) {
                    val s = near[(j + (corner shr 1)) * gridColumns + i + (corner and 1)]
                    if (s == was) continue
                    was = s
                    val dx = wayX[s]
                    val dy = wayY[s]
                    val l = length[s]
                    var t = (px - startX[s]) * dx + (py - startY[s]) * dy
                    t = if (t < 0.0) 0.0 else if (t > l) l else t
                    val ax = startX[s] + dx * t
                    val ay = startY[s] + dy * t
                    val m = (px - ax) * (px - ax) + (py - ay) * (py - ay)
                    if (m < best) {
                        best = m
                        footX = ax
                        footY = ay
                        alongX = dx
                        alongY = dy
                    }
                }
                val d = sqrt(best)
                val far = d.toFloat()
                val at = j * gridColumns + i
                var reach = sqrt(best + .2).toFloat() / between(ratio, at, fu, fv)
                val share = smooth(4f, 9f, far)
                if (share > 0f) reach += (cubic(loft, i, j, fu, fv) - reach) * share
                base[o] = steps(2.95f * ((reach + .25f).pow(.68f) - .3896f))
                seam[o] = min(255, (far * SeamSteps).roundToInt()).toByte()
                pleats[o] = steps(pleatsAt(noise, px, py, footX, footY, alongX, alongY, d, reach))
                creases[o] = steps(creasesAt(noise, px, py, far))
                coarseNoise[o] = (noise.at(px / 13, py / 13) * 127).roundToInt().toByte()
                fineNoise[o] = (noise.at(px / 9, py / 9) * 127).roundToInt().toByte()
                grain[o] = ((hash(x.toDouble(), y.toDouble()) - .5) * 254).roundToInt().toByte()
            }
        }
    }

    // Pleats run in from the seam that gathers them, at [d] dp from its nearest point.
    private fun pleatsAt(
        noise: Noise,
        px: Double,
        py: Double,
        footX: Double,
        footY: Double,
        alongX: Double,
        alongY: Double,
        d: Double,
        reach: Float,
    ): Float {
        val bend = noise.at(px / 21, py / 21) * .32 + noise.at(px / 48 + 9, py / 48 + 9) * .3
        val gx0 = footX + alongX * d * bend
        val gy0 = footY + alongY * d * bend
        val gx = turnX(gx0, gy0)
        val gy = turnY(gx0, gy0)
        val rx = turnX(footX, footY)
        val ry = turnY(footX, footY)
        val long = 9 + 13 * (noise.at(rx / 17, ry / 17) + 1)
        val short = 4 + 6 * (noise.at(rx / 11 + 5, ry / 11 + 5) + 1)
        var fold =
            .9 * noise.at(gx / 11 + 50, gy / 11 + 50) * exp(-d / 16) -
                2.3 * crease(noise.at(gx / 15, gy / 15)) * exp(-d / long) -
                1.35 * crease(noise.at(gx / 7.4 + 31, gy / 7.4 + 31)) * exp(-d / short)
        if (d < 22) fold -= .55 * crease(noise.at(gx / 3.6 + 71, gy / 3.6 + 71)) * exp(-d / 4.5)
        val far = d.toFloat()
        return fold.toFloat() * smooth(-.5f, 2.2f, far) * (1f - smooth(1.06f, 1.38f, far / reach))
    }

    private fun creasesAt(noise: Noise, px: Double, py: Double, d: Float): Float {
        val wx = px + 9 * noise.at(px / 31, py / 31)
        val wy = py + 9 * noise.at(px / 31 + 40, py / 31 + 40)
        val rx = turnX(wx, wy)
        val ry = turnY(wx, wy)
        val r1 = turnX(rx, ry)
        val r2 = turnY(rx, ry)
        val all =
            -2.6 * crease(noise.at(rx * .030 + 3, ry * .058 + 3)) -
                1.5 * crease(noise.at(r1 * .085 + 13, r2 * .05 + 13)) -
                .7 * crease(noise.at(wx * .15 + 23, wy * .15 + 23)) +
                .9 * noise.at(wx / 24 + 60, wy / 24 + 60)
        return all.toFloat() * smooth(0f, 9f, d)
    }

    private fun between(grid: FloatArray, at: Int, u: Float, v: Float): Float {
        val top = grid[at] + (grid[at + 1] - grid[at]) * u
        val foot =
            grid[at + gridColumns] + (grid[at + gridColumns + 1] - grid[at + gridColumns]) * u
        return top + (foot - top) * v
    }

    // Catmull-Rom over the grid: bilinear would leave facets in the highlights.
    private fun cubic(grid: FloatArray, i: Int, j: Int, u: Float, v: Float): Float {
        val gu = 1f - u
        val a0 = -.5f * u * gu * gu
        val a1 = 1f + u * u * (1.5f * u - 2.5f)
        val a2 = 1f + gu * gu * (1.5f * gu - 2.5f)
        val a3 = -.5f * gu * u * u
        val gv = 1f - v
        var sum = 0f
        for (b in 0 until 4) {
            val weight =
                when (b) {
                    0 -> -.5f * v * gv * gv
                    1 -> 1f + v * v * (1.5f * v - 2.5f)
                    2 -> 1f + gv * gv * (1.5f * gv - 2.5f)
                    else -> -.5f * gv * v * v
                }
            val row = within(j + b - 1, gridRows) * gridColumns
            sum +=
                weight *
                    (grid[row + within(i - 1, gridColumns)] * a0 +
                        grid[row + within(i, gridColumns)] * a1 +
                        grid[row + within(i + 1, gridColumns)] * a2 +
                        grid[row + within(i + 2, gridColumns)] * a3)
        }
        return sum
    }

    private fun stitches(from: Int, until: Int) {
        val sewn = pattern.stitches
        for (i in sewn.indices step StitchStride) stitch(sewn, i, sewn[i + 4], from, until)
        val seek = pattern.seekStitches
        for (i in seek.indices step StitchStride) stitch(seek, i, SeekStitchWidth, from, until)
        val still = pattern.stillStitches()
        for (i in still.indices step StitchStride) stitch(still, i, still[i + 4], from, until)
    }

    private fun stitch(list: FloatArray, at: Int, thread: Float, from: Int, until: Int) {
        val x = list[at]
        val y = list[at + 1]
        val cosine = cos(list[at + 2])
        val sine = sin(list[at + 2])
        val half = list[at + 3] / 2
        val top = max(from, floor((y - PuckerReach) * scale).toInt())
        val bottom = min(until, ceil((y + PuckerReach) * scale).toInt())
        val left = max(0, floor((x - PuckerReach) * scale).toInt())
        val right = min(width, ceil((x + PuckerReach) * scale).toInt())
        for (row in top until bottom) {
            val ey = (row + .5f) / scale - y
            for (column in left until right) {
                val ex = (column + .5f) / scale - x
                val v = steps(puckerOf(ex, ey, cosine, sine, half, thread))
                val o = row * width + column
                if (v > pucker[o]) pucker[o] = v
            }
        }
    }

    private fun steps(dp: Float): Short = (dp * HeightSteps).roundToInt().toShort()
}

internal fun pufferMaps(pattern: PufferPattern, scale: Float = ReliefScale): PufferMaps =
    PufferMaps(pattern, scale).also {
        it.survey(0, it.gridRows)
        it.fill(0, it.height)
    }

// How far a stitch of [thread] dp pulls the cloth in, [ex], [ey] from its middle.
private inline fun puckerOf(
    ex: Float,
    ey: Float,
    cosine: Float,
    sine: Float,
    half: Float,
    thread: Float,
): Float {
    val along = cosine * ex + sine * ey
    var a = (if (along < 0f) -along else along) - half
    if (a < 0f) a = 0f
    val b = -sine * ex + cosine * ey
    val away = a * a + b * b
    if (away >= 81f) return 0f
    val spread = thread * 1.25f + .4f
    return thread * 1.15f * exp(-away / (2 * spread * spread)) * (1f - smooth(2f, 9f, sqrt(away)))
}

// The pattern's own stitches hold only the seams.
internal fun PufferPattern.stillStitches(): FloatArray {
    val out = ArrayList<Float>()
    fun sew(chamber: Int, icon: FloatArray, flip: Float, grow: Float, long: Float, thread: Float) {
        for (i in icon.indices step IconStride) {
            out.add(centres[chamber * 2] + icon[i] * flip * grow)
            out.add(centres[chamber * 2 + 1] + icon[i + 1] * grow)
            out.add(if (flip < 0) PI.toFloat() - icon[i + 2] else icon[i + 2])
            out.add(long * grow)
            out.add(thread)
        }
    }
    sew(PufferChamberId.Previous, PufferIcons.next, -1f, iconScale, 4.7f, 2.5f)
    sew(PufferChamberId.Next, PufferIcons.next, 1f, iconScale, 4.7f, 2.5f)
    sew(PufferChamberId.VolumeDown, PufferIcons.minus, 1f, 1f, 5.6f, 2.3f)
    sew(PufferChamberId.VolumeUp, PufferIcons.plus, 1f, 1f, 5.4f, 2.3f)
    return out.toFloatArray()
}

private fun hash(x: Double, y: Double): Double {
    var a = x * .1031
    a -= floor(a)
    var b = y * .1031
    b -= floor(b)
    val d = a * (b + 33.33) + b * (a + 33.33) + a * (a + 33.33)
    val sum = (a + d + b + d) * (a + d)
    return sum - floor(sum)
}

// Value noise. Neighbouring pixels ask for the same corners over and over, so the hashes of the
// corners are kept as they are first asked for.
private class Noise {
    private val kept = FloatArray(Across * Across) { -1f }

    fun at(x: Double, y: Double): Double {
        val i = floor(x)
        val j = floor(y)
        var u = x - i
        var v = y - j
        u = u * u * u * (u * (u * 6 - 15) + 10)
        v = v * v * v * (v * (v * 6 - 15) + 10)
        val column = i.toInt()
        val row = j.toInt()
        val a = corner(column, row)
        val b = corner(column, row + 1)
        val top = a + (corner(column + 1, row) - a) * u
        val foot = b + (corner(column + 1, row + 1) - b) * u
        return (top + (foot - top) * v) * 2 - 1
    }

    private fun corner(i: Int, j: Int): Double {
        val x = i + Below
        val y = j + Below
        if (x < 0 || y < 0 || x >= Across || y >= Across) return hash(i.toDouble(), j.toDouble())
        val o = y * Across + x
        var value = kept[o]
        if (value < 0f) {
            value = hash(i.toDouble(), j.toDouble()).toFloat()
            kept[o] = value
        }
        return value.toDouble()
    }

    private companion object {
        const val Across = 512
        const val Below = 192
    }
}

private fun crease(n: Double): Double {
    val a = 1 - min(1.0, abs(n) * 1.55)
    return a * a * a
}

// The prototype's shader turns its noise by this matrix so that no fold runs with the screen.
private fun turnX(x: Double, y: Double) = .8 * x - .6 * y

private fun turnY(x: Double, y: Double) = .6 * x + .8 * y

internal fun pufferTones(colors: PufferNylonColors, song: Int): FloatArray {
    val dyes = colors.songs[song]
    val cover = listOf(dyes.sky, dyes.ring, dyes.sun, dyes.farHill, dyes.nearHill, dyes.frontHill)
    val tones = FloatArray(PufferChamberId.Count * 3)
    for (j in 0 until PufferChamberId.Count) {
        val color = cover.getOrNull(j - PufferChamberId.Sky) ?: colors.app
        tones[j * 3] = color.red.pow(2.2f)
        tones[j * 3 + 1] = color.green.pow(2.2f)
        tones[j * 3 + 2] = color.blue.pow(2.2f)
    }
    return tones
}

// 2.5 MB, so it is not kept for the whole process but lives as long as the maps it lights.
internal fun pufferSlopes(): FloatArray = PufferLight.slopes()

internal object PufferLight {
    const val Slopes = 320
    // The steepest slope in the table, either way.
    const val Steepest = 3.1f
    const val Stride = 6

    private val length = sqrt(.5 * .5 + .66 * .66 + .62 * .62)
    private val x = -.5 / length
    private val y = -.66 / length
    private val z = .62 / length
    private val flat = hypot(x, y)

    // How the shadow samples step towards the window, and how fast its ray climbs.
    val towardsX = (x / flat).toFloat()
    val towardsY = (y / flat).toFloat()
    val rise = (z / flat).toFloat()

    val gamma = IntArray(4097) { (255 * (it / 4096.0).pow(1 / 2.2)).roundToInt() }

    // For each slope: light from above, from the window and wrapped round the back for the cloth,
    // then the window's image, its glint and the sky's for its shine.
    fun slopes(): FloatArray =
        FloatArray(Slopes * Slopes * Stride).also { table ->
            for (j in 0 until Slopes) {
                for (i in 0 until Slopes) {
                    val nx = (i / (Slopes - 1.0) * 2 - 1) * 3.1
                    val ny = (j / (Slopes - 1.0) * 2 - 1) * 3.1
                    val nl = 1 / sqrt(nx * nx + ny * ny + 1)
                    val facing = (nx * x + ny * y + z) * nl
                    val x2 = 2 * nl * nl * nx
                    val y2 = 2 * nl * nl * ny
                    val z2 = 2 * nl * nl - 1
                    val qd = 1 / (1 + max(z2, -.6))
                    val qx = x2 * qd
                    val qy = y2 * qd
                    val fresnel = .045 + .5 * (1 - nl).pow(3)
                    val o = (j * Slopes + i) * Stride
                    table[o] = (.20 + .34 * (.5 - .5 * ny * nl)).toFloat()
                    table[o + 1] = (1.02 * max(facing, 0.0)).toFloat()
                    table[o + 2] = (.22 * (facing * .5 + .5)).toFloat()
                    table[o + 3] = (box(qx, qy, -.27, -.36, .15, .13, .17) * .46).toFloat()
                    val glint = max(x2 * x + y2 * y + z2 * z, 0.0).pow(5) * .10
                    val strip = box(qx, qy, .52, .05, .05, .5, .12) * .018
                    val sky = (1 - ramp(-.75, .15, qy)) * .30 * fresnel
                    // Both glints go through one float, whose rounding the look was judged with.
                    val packed = (glint + 1000 * ((strip + sky) * 1e4).roundToInt()).toFloat()
                    val thousands = floor(packed.toDouble() / 1000)
                    table[o + 4] = (packed - thousands * 1000).toFloat()
                    table[o + 5] = (thousands * 1e-4).toFloat()
                }
            }
        }

    private fun ramp(from: Double, to: Double, v: Double): Double {
        val t = ((v - from) / (to - from)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    private fun box(
        x: Double,
        y: Double,
        cx: Double,
        cy: Double,
        sx: Double,
        sy: Double,
        soft: Double,
    ) = (1 - ramp(-soft, soft, abs(x - cx) - sx)) * (1 - ramp(-soft, soft, abs(y - cy) - sy))
}

private inline fun slopeAt(nx: Float, ny: Float): Int {
    val per = (PufferLight.Slopes - 1) / (2 * PufferLight.Steepest)
    val i = within(((nx + PufferLight.Steepest) * per + .5f).toInt(), PufferLight.Slopes)
    val j = within(((ny + PufferLight.Steepest) * per + .5f).toInt(), PufferLight.Slopes)
    return (j * PufferLight.Slopes + i) * PufferLight.Stride
}

// use gets what multiplies the cloth's linear colour, what multiplies its square, and
// the white shine's red, green and blue: one call lights a point for every dye.
internal inline fun <R> nylonLight(
    table: FloatArray,
    x: Float,
    y: Float,
    gx: Float,
    gy: Float,
    h: Float,
    seam: Float,
    shadow: Float,
    grain: Float,
    amb: Float,
    key: Float,
    use: (Float, Float, Float, Float, Float) -> R,
): R {
    val steep = 1f / sqrt(1f + (gx * gx + gy * gy) * .1f)
    // The ripstop's ridges, which sit on the cloth and so shift with its slope and height.
    val across = fraction((x - gx * steep * h * .3f) / 5.6f) - .5f
    val down = fraction((y - gy * steep * h * .3f) / 5.6f) - .5f
    val lx = 1f - unitSmooth((2.62f - (if (across < 0f) -across else across) * 5.6f) / .57f)
    val ly = 1f - unitSmooth((2.62f - (if (down < 0f) -down else down) * 5.6f) / .57f)
    val ridge = if (lx > ly) lx else ly
    val nx = -gx * steep * .92f
    val ny = -gy * steep * .92f
    val a = slopeAt(nx, ny)
    val b = slopeAt(nx + grain + (ly - .15f) * .05f, ny + grain + (lx - .15f) * .05f)
    val lit = 1f - .75f * unitSmooth(shadow * 1.5f)
    val ao = (.30f + .70f * unitSmooth((h + 2.5f) / 10f)) * (.55f + .45f * unitSmooth(seam / 3.5f))
    val white = table[b + 3] * lit + table[b + 4]
    val sky = table[b + 5] * ao
    val raised = 1f + .10f * ridge
    val window = key * (1f - .22f * ridge) * raised
    return use(
        (amb * table[a] * ao + key * table[a + 1] * lit) * raised,
        table[a + 2] * ao * raised,
        (white + .86f * sky) * window,
        (.975f * white + .93f * sky) * window,
        (.94f * white + sky) * window,
    )
}

internal inline fun nylonColor(
    gamma: IntArray,
    c0: Float,
    c1: Float,
    c2: Float,
    body: Float,
    wrap: Float,
    red: Float,
    green: Float,
    blue: Float,
    alpha: Int,
): Int {
    val r = c0 * body + c0 * c0 * wrap + red
    val g = c1 * body + c1 * c1 * wrap + green
    val b = c2 * body + c2 * c2 * wrap + blue
    var most = if (r > g) r else g
    if (b > most) most = b
    // A soft shoulder, 1.10 / (1 + .16 most), times the 4096 steps of the gamma table.
    val tone = 4505.6f / (1f + most * .16f)
    var ir = (r * tone).toInt()
    var ig = (g * tone).toInt()
    var ib = (b * tone).toInt()
    if (ir > 4096) ir = 4096
    if (ig > 4096) ig = 4096
    if (ib > 4096) ib = 4096
    return (alpha shl 24) or (gamma[ir] shl 16) or (gamma[ig] shl 8) or gamma[ib]
}

// The star of creases round a finger, by angle and by how the noise there turns it.
private object PufferStars {
    val wide = star(2.6, 4.0, .25, 4.2)
    val fine = star(5.5, 19.0, .2, 2.0)

    val falloff = FloatArray(ExpReach * ExpSteps + 2) { exp(-it.toFloat() / ExpSteps) }

    private fun star(arms: Double, shift: Double, turn: Double, depth: Double): FloatArray {
        val noise = Noise()
        val table = FloatArray(StarAngles * StarDepths)
        for (n in 0 until StarDepths) {
            val k = n / (StarDepths - 1.0) * 2 - 1
            for (a in 0 until StarAngles) {
                val angle = a.toDouble() / StarAngles * 2 * PI
                val x = cos(angle) * arms + shift + turn * k
                val y = sin(angle) * arms + shift + turn * k
                table[n * StarAngles + a] = (depth * crease(noise.at(x, y))).toFloat()
            }
        }
        return table
    }
}

private inline fun starAt(table: FloatArray, angle: Float, noise: Int): Float {
    val u = (noise / 254f + .5f) * (StarDepths - 1)
    val i = u.toInt()
    val f = u - i
    val next = (if (i < StarDepths - 1) i + 1 else i) * StarAngles
    val a = angle.toInt()
    val g = angle - a
    val c = a and (StarAngles - 1)
    val d = (a + 1) and (StarAngles - 1)
    val row = i * StarAngles
    return (table[row + c] * (1f - g) + table[row + d] * g) * (1f - f) +
        (table[next + c] * (1f - g) + table[next + d] * g) * f
}

// Within .0015 radians, which is an eighth of a step of the star table.
private inline fun angleOf(y: Float, x: Float): Float {
    val ax = if (x < 0f) -x else x
    val ay = if (y < 0f) -y else y
    val long = if (ax > ay) ax else ay
    if (long == 0f) return 0f
    val a = (if (ax > ay) ay else ax) / long
    val s = a * a
    var r = ((-.0464964749f * s + .15931422f) * s - .327622764f) * s * a + a
    if (ay > ax) r = 1.57079637f - r
    if (x < 0f) r = 3.14159274f - r
    return if (y < 0f) -r else r
}

// The cubic B-spline's four weights.
private inline fun spline(f: Float, into: (Float, Float, Float, Float) -> Unit) {
    val g = 1f - f
    val a = g * g * g / 6f
    val b = (4f - 6f * f * f + 3f * f * f * f) / 6f
    val d = f * f * f / 6f
    into(a, b, 1f - a - b - d, d)
}

// added holds, for every pixel of the maps, the height in HeightSteps that the touch
// had added to the cloth before the job.
internal class PufferTouch(
    val cloth: PufferCloth,
    val fingers: PufferFingers,
    val pressure: FloatArray,
    val tones: FloatArray,
    val amb: Float,
    val key: Float,
    val added: ShortArray,
    val icon: FloatArray? = null,
)

// One to a thread.
internal class PufferTile(private val maps: PufferMaps) {
    val size = (TileDp * maps.scale).roundToInt()
    val side = size + 2
    // ARGB of the last tile, its alpha how much it covers the pictures under it.
    val pixels = IntArray(side * side)
    // What the touch adds to the cloth's height in the tile's own pixels, without the border.
    val added = ShortArray(size * size)

    // The heights have one more pixel round them than the picture, for its slopes.
    private val around = side + 2
    private val heights = FloatArray(around * around)
    private val cover = FloatArray(around * around)
    private val icon = FloatArray(around * around)
    private val rowDent = FloatArray(clothColumns(maps.pattern.width))
    private val rowCrease = FloatArray(rowDent.size)

    private val fingerX = FloatArray(FingerSlots)
    private val fingerY = FloatArray(FingerSlots)
    private val spread = FloatArray(FingerSlots)
    private val cut = FloatArray(FingerSlots)
    private val power = FloatArray(FingerSlots)
    private var near = 0

    // While two dyes cross, the tile stays at least as opaque as kept says it was, or a
    // ring of the old dye shows.
    fun light(
        column: Int,
        row: Int,
        touch: PufferTouch,
        kept: ByteArray? = null,
        crossing: Boolean = false,
    ) {
        val pattern = maps.pattern
        val dp = size / maps.scale
        val middleX = (column + .5f) * dp
        val middleY = (row + .5f) * dp
        val play =
            hypot(middleX - pattern.playX, middleY - pattern.playY) < 30 * pattern.iconScale + 18
        gather(touch.fingers, middleX, middleY, dp / 2)
        icon.fill(0f)
        val x0 = column * size - 2
        val y0 = row * size - 2
        if (play) touch.icon?.let { sew(it, x0, y0) }
        shape(x0, y0, touch, play)
        shade(x0, y0, touch, kept, crossing)
    }

    private fun gather(fingers: PufferFingers, x: Float, y: Float, half: Float) {
        near = 0
        for (i in 0 until FingerSlots) {
            val weight = fingers.weight[i]
            if (weight <= .004f) continue
            val strength = fingers.strength[i]
            val dx = max(abs(fingers.x[i] - x) - half, 0f)
            val dy = max(abs(fingers.y[i] - y) - half, 0f)
            if (hypot(dx, dy) >= 60 + 24 * strength) continue
            val z = 13 + 8 * strength
            fingerX[near] = fingers.x[i]
            fingerY[near] = fingers.y[i]
            spread[near] = z * z * 5.5f
            cut[near] = z
            power[near] = weight * strength
            near++
        }
    }

    private fun sew(stitches: FloatArray, x0: Int, y0: Int) {
        val scale = maps.scale
        for (at in stitches.indices step StitchStride) {
            val x = stitches[at]
            val y = stitches[at + 1]
            val cosine = cos(stitches[at + 2])
            val sine = sin(stitches[at + 2])
            val half = stitches[at + 3] / 2
            val thread = stitches[at + 4]
            val top = max(0, floor((y - PuckerReach) * scale).toInt() - y0)
            val bottom = min(around, ceil((y + PuckerReach) * scale).toInt() - y0)
            val left = max(0, floor((x - PuckerReach) * scale).toInt() - x0)
            val right = min(around, ceil((x + PuckerReach) * scale).toInt() - x0)
            for (j in top until bottom) {
                val ey = (y0 + j + .5f) / scale - y
                for (i in left until right) {
                    val ex = (x0 + i + .5f) / scale - x
                    val v = puckerOf(ex, ey, cosine, sine, half, thread)
                    val q = j * around + i
                    if (v > icon[q]) icon[q] = v
                }
            }
        }
    }

    // The heights of the tile, and how much of it the touch has creased enough to be drawn.
    private fun shape(x0: Int, y0: Int, touch: PufferTouch, play: Boolean) {
        val around = around
        val width = maps.width
        val height = maps.height
        val scale = maps.scale
        val base = maps.base
        val pleats = maps.pleats
        val creases = maps.creases
        val pucker = maps.pucker
        val chamber = maps.chamber
        val coarse = maps.coarseNoise
        val fine = maps.fineNoise
        val heights = heights
        val cover = cover
        val icon = icon
        val added = added
        val size = size
        val pressure = touch.pressure
        val dent = touch.cloth.dent
        val crease = touch.cloth.crease
        val columns = touch.cloth.columns
        val rows = touch.cloth.rows
        val rowDent = rowDent
        val rowCrease = rowCrease
        val near = near
        val wide = PufferStars.wide
        val thin = PufferStars.fine
        val falloff = PufferStars.falloff
        val turns = StarAngles / TAU.toFloat()
        val first = within((x0 / scale / ClothSpacing).toInt() - 2, columns)
        val last = within(((x0 + around) / scale / ClothSpacing).toInt() + 3, columns)
        for (y in 0 until around) {
            val mapY = within(y0 + y, height)
            val py = (mapY + .5f) / scale
            val v = py / ClothSpacing
            val j = v.toInt()
            spline(v - j) { w0, w1, w2, w3 ->
                val r0 = within(j - 1, rows) * columns
                val r1 = within(j, rows) * columns
                val r2 = within(j + 1, rows) * columns
                val r3 = within(j + 2, rows) * columns
                for (i in first..last) {
                    rowDent[i] =
                        dent[r0 + i] * w0 +
                            dent[r1 + i] * w1 +
                            dent[r2 + i] * w2 +
                            dent[r3 + i] * w3
                    rowCrease[i] =
                        crease[r0 + i] * w0 +
                            crease[r1 + i] * w1 +
                            crease[r2 + i] * w2 +
                            crease[r3 + i] * w3
                }
            }
            for (x in 0 until around) {
                val mapX = within(x0 + x, width)
                val px = (mapX + .5f) / scale
                val o = mapY * width + mapX
                val u = px / ClothSpacing
                val i = u.toInt()
                var dented = 0f
                var creased = 0f
                spline(u - i) { w0, w1, w2, w3 ->
                    val c0 = within(i - 1, columns)
                    val c1 = within(i, columns)
                    val c2 = within(i + 1, columns)
                    val c3 = within(i + 2, columns)
                    dented =
                        rowDent[c0] * w0 + rowDent[c1] * w1 + rowDent[c2] * w2 + rowDent[c3] * w3
                    creased =
                        rowCrease[c0] * w0 +
                            rowCrease[c1] * w1 +
                            rowCrease[c2] * w2 +
                            rowCrease[c3] * w3
                }
                var m = pressure[chamber[o].toInt()]
                if (m < .04f) m = .04f
                val loose = if (m < 1f) 1f - m else 0f
                val body = base[o] / HeightSteps
                val fold = pleats[o] / HeightSteps
                val wrinkle = creases[o] / HeightSteps
                val sewn = pucker[o] / HeightSteps
                val q = y * around + x
                var h =
                    body * m * (1f - .8f * dented) +
                        fold * (.86f + .4f * loose) +
                        wrinkle *
                            (.015f + .75f * loose * loose + .85f * creased * (1f - .5f * dented)) *
                            unitSmooth((body + 4f * loose) / 12f) -
                        (if (sewn > icon[q]) sewn else icon[q])
                if (creased > CreaseShows) {
                    for (f in 0 until near) {
                        val vx = px - fingerX[f]
                        val vy = py - fingerY[f]
                        val r2 = vx * vx + vy * vy
                        val t = r2 / spread[f]
                        if (t >= ExpReach) continue
                        val at = t * ExpSteps
                        val n = at.toInt()
                        val fade = falloff[n] + (falloff[n + 1] - falloff[n]) * (at - n)
                        val angle = angleOf(vy, vx) * turns + StarAngles
                        val z = cut[f]
                        h -=
                            power[f] *
                                smooth(CreaseShows, .14f, creased) *
                                smooth(z * .2f, z * 1.1f, sqrt(r2)) *
                                fade *
                                (starAt(wide, angle, coarse[o].toInt()) +
                                    starAt(thin, angle, fine[o].toInt())) *
                                unitSmooth(body / 9f)
                    }
                }
                heights[q] = h
                cover[q] = if (play) 1f else smooth(CreaseShows, CreaseShows * 2.5f, creased)
                if (x >= 2 && y >= 2 && x < around - 2 && y < around - 2) {
                    val rest = restingHeight(body, fold, wrinkle, sewn, m)
                    added[(y - 2) * size + x - 2] =
                        ((h - rest) * HeightSteps).roundToInt().toShort()
                }
            }
        }
    }

    private fun shade(
        x0: Int,
        y0: Int,
        touch: PufferTouch,
        kept: ByteArray?,
        crossing: Boolean,
    ) {
        val around = around
        val side = side
        val width = maps.width
        val height = maps.height
        val scale = maps.scale
        val chamber = maps.chamber
        val seam = maps.seam
        val grain = maps.grain
        val shadowX = maps.shadowX
        val shadowY = maps.shadowY
        val drop = maps.shadowDrop
        val fall = maps.shadowFall
        val heights = heights
        val cover = cover
        val pixels = pixels
        val slopes = maps.slopes
        val gamma = PufferLight.gamma
        val tones = touch.tones
        val pressure = touch.pressure
        val before = touch.added
        val amb = touch.amb
        val key = touch.key
        for (y in 1 until around - 1) {
            val mapY = within(y0 + y, height)
            val py = (mapY + .5f) / scale
            for (x in 1 until around - 1) {
                val mapX = within(x0 + x, width)
                val o = mapY * width + mapX
                val q = y * around + x
                val at = (y - 1) * side + x - 1
                var alpha = cover[q]
                if (kept != null) {
                    if (crossing) {
                        val was = (kept[at].toInt() and 255) / 255f
                        if (was > alpha) alpha = was
                    }
                    kept[at] = (alpha * 255).toInt().toByte()
                }
                if (alpha <= 0f) {
                    pixels[at] = 0
                    continue
                }
                val h = heights[q]
                var shadow = 0f
                for (k in 0 until Samples) {
                    val sx = x + shadowX[k]
                    val sy = y + shadowY[k]
                    val sample =
                        if (sx >= 0 && sy >= 0) {
                            heights[sy * around + sx]
                        } else {
                            // Past the tile the cloth is as it was before this job.
                            val p =
                                within(mapY + shadowY[k], height) * width +
                                    within(mapX + shadowX[k], width)
                            maps.restingHeight(p, pressure[chamber[p].toInt()]) +
                                before[p] / HeightSteps
                        }
                    val v = (sample - h - drop[k]) * fall[k]
                    if (v > shadow) shadow = v
                }
                val tone = chamber[o] * 3
                pixels[at] =
                    nylonLight(
                        slopes,
                        (mapX + .5f) / scale,
                        py,
                        (heights[q + 1] - heights[q - 1]) * .5f * scale,
                        (heights[q + around] - heights[q - around]) * .5f * scale,
                        h,
                        (seam[o].toInt() and 255) / SeamSteps,
                        shadow,
                        grain[o] * Grain,
                        amb,
                        key,
                    ) { body, wrap, red, green, blue ->
                        nylonColor(
                            gamma,
                            tones[tone],
                            tones[tone + 1],
                            tones[tone + 2],
                            body,
                            wrap,
                            red,
                            green,
                            blue,
                            (alpha * 255).toInt(),
                        )
                    }
            }
        }
    }
}
