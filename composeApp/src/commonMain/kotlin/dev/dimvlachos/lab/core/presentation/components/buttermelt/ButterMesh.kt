package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val SideRings = 4
private const val BevelRings = 9
private const val TopRings = 5
internal const val ButterRings = 1 + SideRings + BevelRings + TopRings

private const val Corners = ButterColumns * ButterRings
// The first corner of the top face, and of the band of lumps just below it.
private const val TopFrom = ButterColumns * (1 + SideRings)
private const val LumpsFrom = TopFrom - ButterColumns * 2
private const val HalfPi = (PI / 2).toFloat()

// The direction to the light that the butter and its pool are shaded from.
internal const val ButterLightX = -.606f
internal const val ButterLightY = .535f
internal const val ButterLightZ = .589f

internal const val GrainSize = 512
internal const val LumpSize = 256
internal const val CapSize = 128

// The stage's colours as the corner light needs them: red, green and blue from 0 to 1.
internal class ButterTone(val ground: FloatArray, val ink: FloatArray, val warm: Boolean)

private val Toffee = floatArrayOf(.40f, .25f, .09f)
private val BrownInk = floatArrayOf(.36f, .205f, .035f)

internal fun butterColour(r: Float, g: Float, b: Float, a: Float): Int =
    (channel(a) shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)

private fun channel(value: Float) = (value.coerceIn(0f, 1f) * 255 + .5f).toInt()

// Tone mapped and gamma encoded, as the prototype's enc().
internal fun butterEncode(value: Float): Float {
    val v = value * (1 + value * .12f) / (1 + value * .34f)
    return v.coerceIn(0f, 1f).pow(1 / 2.2f)
}

// Triangles of a sheet of rings that closes on itself, its first corner at [from].
internal fun butterGrid(columns: Int, rings: Int, from: Int = 0): ShortArray {
    val indices = ShortArray(columns * (rings - 1) * 6)
    var k = 0
    for (r in 0 until rings - 1) {
        for (c in 0 until columns) {
            val a = from + r * columns + c
            val b = from + r * columns + (c + 1) % columns
            indices[k++] = a.toShort()
            indices[k++] = b.toShort()
            indices[k++] = (a + columns).toShort()
            indices[k++] = b.toShort()
            indices[k++] = (b + columns).toShort()
            indices[k++] = (a + columns).toShort()
        }
    }
    return indices
}

// The pat: its corners on the stage, their light, and what each picture laid on it needs.
internal class ButterMesh {
    val positions = FloatArray(Corners * 2)
    val base = IntArray(Corners)

    val grainUv = FloatArray(Corners * 2)
    val grain = IntArray(Corners)
    val lumpUv = FloatArray(Corners * 2)
    val lumps = IntArray(Corners)
    val inkUv = FloatArray(Corners * 2)
    val dent = IntArray(Corners)
    val sharp = IntArray(Corners)
    val soft = IntArray(Corners)
    val smallUv = FloatArray(Corners * 2)
    val small = IntArray(Corners)
    val wetUv = FloatArray(Corners * 2)
    val wet = IntArray(Corners)

    var grainShows = false
        private set

    var lumpsShow = false
        private set

    var dentShows = false
        private set

    var sharpShows = false
        private set

    var softShows = false
        private set

    var smallShows = false
        private set

    var wetShows = false
        private set

    private val point = FloatArray(Corners * 3)
    private val normal = FloatArray(Corners * 3)

    fun set(shape: ButterShape, noise: ButterNoise, tone: ButterTone) {
        shape.outline(noise)
        corners(shape, noise)
        light(shape, noise, tone)
        pictures(shape, tone)
    }

    private fun put(i: Int, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
        val p = i * 3
        point[p] = x
        point[p + 1] = y
        point[p + 2] = z
        val length = butterLength(butterLength(nx, ny), nz).takeIf { it > 0f } ?: 1f
        normal[p] = nx / length
        normal[p + 1] = ny / length
        normal[p + 2] = nz / length
    }

    private fun corners(shape: ButterShape, noise: ButterNoise) {
        val cos = shape.cosTh
        val sin = shape.sinTh
        val height = shape.hh
        val least = min(shape.hw, shape.hd)
        val outline = shape.outline
        val feather = shape.feather
        val left = shape.cx + shape.slide
        fun flare(z: Float) = shape.flare * exp(-max(z, 0f) * .34f)
        for (c in 0 until ButterColumns) {
            val x = outline[c * 6]
            val y = outline[c * 6 + 1]
            val nx = outline[c * 6 + 2]
            val ny = outline[c * 6 + 3]
            val mx = outline[c * 6 + 4]
            val my = outline[c * 6 + 5]
            val widest = min(shape.edge, min(height * .8f, least * .62f))
            val h = max(.02f, shape.top(noise, x - nx * widest, y - ny * widest))
            val e = min(widest, h * .92f)
            val foot = h - e

            // Where the side turns away from the eye it is left out, so nothing folds over.
            val turn = atan2(ny * sin, cos)
            val length = butterLength(nx, ny * cos).takeIf { it > 0f } ?: 1f
            val dx = nx / length
            val dy = ny * cos / length
            fun reach(out: Float, z: Float) = out * (nx * dx + ny * cos * dy) + z * sin * dy
            // The two upright sides have no y in their normal but for float noise, and both are
            // front.
            val low =
                ny <= 1e-4f ||
                    reach(flare(0f), 0f) >= reach(-e + e * cos(turn), foot + e * sin(turn))
            val from = if (low) 0f else max(0f, turn)

            for (s in 0 until SideRings) {
                val i = (1 + s) * ButterColumns + c
                if (low) {
                    val z = foot * (s.toFloat() / SideRings).pow(1.5f)
                    val out = flare(z)
                    put(i, x + nx * out, y + ny * out, z, mx, my, flare(z) * .34f)
                } else {
                    val z = foot + e * sin(from)
                    val out = -e + e * cos(from)
                    put(
                        i,
                        x + nx * out,
                        y + ny * out,
                        z,
                        mx * cos(from),
                        my * cos(from),
                        sin(from),
                    )
                }
            }
            for (b in 0 until BevelRings) {
                val a = butterMix(from, HalfPi, b.toFloat() / (BevelRings - 1))
                val z = foot + e * sin(a)
                val out = -e + e * cos(a) + flare(z)
                put(
                    (1 + SideRings + b) * ButterColumns + c,
                    x + nx * out,
                    y + ny * out,
                    z,
                    mx * cos(a),
                    my * cos(a),
                    sin(a),
                )
            }
            val ix = x - nx * e
            val iy = y - ny * e
            for (t in 1..TopRings) {
                val k = 1 - t.toFloat() / TopRings
                val px = ix * k
                val py = iy * k
                val z = butterMix(h, shape.top(noise, px, py), ((1 - k) * 2.5f).coerceIn(0f, 1f))
                put(
                    (SideRings + BevelRings + t) * ButterColumns + c,
                    px,
                    py,
                    z,
                    2 * height * shape.dome * px / (shape.hw * shape.hw + 1),
                    2 * height * shape.dome * py / (shape.hd * shape.hd + 1),
                    1f,
                )
            }
            point.copyInto(point, c * 3, (ButterColumns + c) * 3, (ButterColumns + c) * 3 + 3)
            normal.copyInto(normal, c * 3, (ButterColumns + c) * 3, (ButterColumns + c) * 3 + 3)
            for (r in 0 until ButterRings) {
                val i = r * ButterColumns + c
                val out = if (r == 0) feather else if (r == 1) -feather * .5f else 0f
                positions[i * 2] = left + point[i * 3] + dx * out
                positions[i * 2 + 1] =
                    shape.cy - (point[i * 3 + 1] * cos + point[i * 3 + 2] * sin) - dy * out
            }
        }
    }

    private fun light(shape: ButterShape, noise: ButterNoise, tone: ButterTone) {
        val viewY = -shape.sinTh
        val viewZ = shape.cosTh
        val height = shape.hh
        val wetness = butterSmooth(.02f, .45f, shape.m) * (1 - shape.cool * .55f)
        val on = butterSmooth(0f, .42f, shape.s)
        val toned = butterSmooth(.2f, 1f, on)
        val brown = butterSmooth(0f, .55f, on)
        val fade = butterSmooth(0f, .45f, height) * shape.alpha
        val halfWet = wetness * .5f
        val green = butterMix(.8f, .66f, halfWet)
        val blue = butterMix(.36f, .13f, halfWet)
        val shine = butterMix(.05f, .2f, wetness)
        val ground = tone.ground
        for (i in 0 until Corners) {
            val x = point[i * 3]
            val y = point[i * 3 + 1]
            val z = point[i * 3 + 2]
            val nx = normal[i * 3]
            val ny = normal[i * 3 + 1]
            val nz = normal[i * 3 + 2]
            val alpha = if (i < ButterColumns) 0f else fade
            var red: Float
            var gre: Float
            var blu: Float
            if (on <= 0f) {
                red = ground[0]
                gre = ground[1]
                blu = ground[2]
            } else {
                val top = butterSmooth(.55f, .9f, nz)
                var lx = -190 - x
                var ly = 165 - y
                var lz = 150 - z
                var length = butterLength(butterLength(lx, ly), lz)
                lx /= length
                ly /= length
                lz /= length
                var hx = lx
                var hy = ly + viewY
                var hz = lz + viewZ
                length = butterLength(butterLength(hx, hy), hz)
                hx /= length
                hy /= length
                hz /= length
                val nl = nx * lx + ny * ly + nz * lz
                var diffuse = ((nl + .28f) / 1.28f).coerceIn(0f, 1f)
                diffuse *= diffuse * .35f + .65f
                val thin =
                    1 -
                        (-shape.slab(noise, x - nx * 9, y - ny * 9, z - nz * 9) / 9).coerceIn(
                            0f,
                            1f,
                        )
                val deep =
                    (-shape.slab(
                            noise,
                            x - ButterLightX * 9 - nx * 2,
                            y - ButterLightY * 9 - ny * 2,
                            z - ButterLightZ * 9 - nz * 2,
                        ) / 10)
                        .coerceIn(0f, 1f)
                val low = butterSmooth(height * .9f + .01f, 0f, z) * (1 - top)
                val through = .55f + .45f * (nl + .8f).coerceIn(0f, 1f)
                val glow =
                    (thin * .34f + low * .26f + (1 - deep) * .12f) *
                        through *
                        (1 - shape.cool * .25f)
                val shaded =
                    butterMix(
                        1f,
                        .60f + .40f * butterSmooth(0f, 7f, z),
                        (1 - top) * shape.onPan * .85f,
                    )
                val nh = max(0f, nx * hx + ny * hy + nz * hz)
                val grazing = (1 - max(0f, ny * viewY + nz * viewZ)).pow(4)
                val spark = nh.pow(14) * .10f * (1 - wetness) + nh.pow(40) * .05f * (1 - wetness)
                val gloss = spark + grazing * shine
                red = butterEncode((diffuse * 1.72f + .27f + .95f * glow) * shaded + gloss)
                gre =
                    butterEncode(
                        (green * (diffuse * 1.6f + .24f) + .53f * glow) * shaded + .95f * gloss,
                    )
                blu =
                    butterEncode(
                        (blue * (diffuse * 1.36f + .2f) + .085f * glow) * shaded + .84f * gloss,
                    )
                if (tone.warm) {
                    red = butterMix(butterMix(ground[0], Toffee[0], brown), red, toned)
                    gre = butterMix(butterMix(ground[1], Toffee[1], brown), gre, toned)
                    blu = butterMix(butterMix(ground[2], Toffee[2], brown), blu, toned)
                } else {
                    red = butterMix(ground[0], red, on)
                    gre = butterMix(ground[1], gre, on)
                    blu = butterMix(ground[2], blu, on)
                }
            }
            base[i] = butterColour(red, gre, blu, alpha)
        }
    }

    private fun pictures(shape: ButterShape, tone: ButterTone) {
        val wetness = butterSmooth(.02f, .45f, shape.m) * (1 - shape.cool * .55f)
        val on = butterSmooth(0f, .42f, shape.s)
        val fade = butterSmooth(0f, .45f, shape.hh) * shape.alpha
        val name = shape.name

        val grainAlpha = on * (1 - wetness * .85f) * fade
        val lumpAlpha = (shape.wobble / 15 * fade).coerceIn(0f, 1f)
        val dentAlpha = shape.dent * fade
        val soften = butterSmooth(.2f, .9f, shape.s)
        val sharpAlpha = shape.ink * (1 - soften) * fade
        val softAlpha = shape.ink * soften * fade
        val smallAlpha = shape.small * shape.alpha
        val wetAlpha = wetness * fade * .8f
        grainShows = grainAlpha > .01f
        lumpsShow = lumpAlpha > .1f
        dentShows = shape.dent > .01f
        sharpShows = sharpAlpha > .01f
        softShows = softAlpha > .01f
        smallShows = shape.small > .01f
        wetShows = wetness > .01f

        // The ink turns brown as the ground under it turns light.
        val middle = base[ButterColumns * (ButterRings - 1)]
        val brown =
            if (tone.warm) {
                val lum =
                    .2126f * ((middle shr 16 and 255) / 255f).pow(2.2f) +
                        .7152f * ((middle shr 8 and 255) / 255f).pow(2.2f) +
                        .0722f * ((middle and 255) / 255f).pow(2.2f)
                butterSmooth(.17f, .29f, lum)
            } else {
                butterSmooth(.02f, .24f, shape.s)
            }
        val inkRed = butterMix(tone.ink[0], BrownInk[0], brown)
        val inkGreen = butterMix(tone.ink[1], BrownInk[1], brown)
        val inkBlue = butterMix(tone.ink[2], BrownInk[2], brown)

        val inkAcross = shape.inkScaleX * name.pictureWidth
        val inkDown = shape.inkScaleY * name.pictureHeight
        for (i in 0 until Corners) {
            val x = point[i * 3]
            val y = point[i * 3 + 1]
            val nx = normal[i * 3]
            val ny = normal[i * 3 + 1]
            val nz = normal[i * 3 + 2]
            val u = i * 2
            val v = u + 1
            grainUv[u] = ((x + 130) / 260 + shape.seed) * GrainSize
            grainUv[v] = ((95 - y) / 190 + shape.seed) * GrainSize
            grain[i] = butterColour(1f, 1f, 1f, grainAlpha * butterSmooth(.55f, .9f, nz))
            lumpUv[u] = ((x + shape.slide) / 120 + shape.seed + .3f) * LumpSize
            lumpUv[v] = -(y / 120 + shape.seed + .3f) * LumpSize
            lumps[i] = butterColour(1f, 1f, 1f, lumpAlpha)
            inkUv[u] = ((x - shape.inkX) / inkAcross + .5f) * name.inkWidth
            inkUv[v] = (.5f - (y - shape.inkY) / inkDown) * name.inkHeight
            val facing = butterSmooth(.3f, .7f, nz)
            dent[i] = butterColour(1f, 1f, 1f, dentAlpha * facing)
            sharp[i] = butterColour(inkRed, inkGreen, inkBlue, sharpAlpha * facing)
            soft[i] = butterColour(inkRed, inkGreen, inkBlue, softAlpha * facing)
            smallUv[u] = (x / shape.rowWidth + .5f) * name.smallWidth
            smallUv[v] = (.5f - y / shape.rowHeight) * name.smallHeight
            small[i] = butterColour(1f, 1f, 1f, smallAlpha)
            wetUv[u] = (nx * .5f + .5f) * CapSize
            wetUv[v] = (ny * .5f + .5f) * CapSize
            wet[i] = butterColour(1f, 1f, 1f, if (i < ButterColumns) 0f else wetAlpha)
        }
    }

    companion object {
        val All = butterGrid(ButterColumns, ButterRings)
        val Top = butterGrid(ButterColumns, ButterRings - 1 - SideRings, TopFrom)
        val Lumps = butterGrid(ButterColumns, ButterRings + 1 - SideRings, LumpsFrom)
    }
}
