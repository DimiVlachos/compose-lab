package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// Every formula here has its twin in SunPrintShaderSource: change both.

// Where the sheet's shadow and the brush's edge fall.
internal const val PaperMargin = 40f

// Out of the prototype's fourteen sun positions.
internal val SunStops = intArrayOf(2, 4, 6, 8, 11, 14)

// A quarter of the root of pi: the area under the sun's bell, halved.
private const val Bell = .22156f

private fun erf(x: Float): Float {
    val a = abs(x)
    var d = 1f + a * (.278393f + a * (.230389f + a * (.000972f + a * .078108f)))
    d *= d
    d *= d
    val y = 1f - 1f / d
    return if (x < 0f) -y else y
}

// The prototype's fourteen suns as one smooth curve, [across] the sheet from 0 to 1.
internal fun openLight(across: Float, sun: Float): Float {
    val c = .27f + .46f * across
    val from = erf(-c / .25f)
    return (.12f * sun + Bell * (erf((sun - c) / .25f) - from)) /
        (.12f + Bell * (erf((1f - c) / .25f) - from))
}

internal fun exposureOf(fraction: Float): Float = (1f - exp(-3.4f * fraction)) / .9666267f

internal fun stopWeights(sun: Float, out: FloatArray) {
    out.fill(0f)
    val n = sun * 14f
    if (n <= SunStops[0]) {
        out[0] = 1f
        return
    }
    var i = 0
    while (i < 4 && n > SunStops[i + 1]) i++
    val f = ((n - SunStops[i]) / (SunStops[i + 1] - SunStops[i])).coerceIn(0f, 1f)
    out[i] = 1f - f
    out[i + 1] = f
}

private fun ramp(e: Float, stops: FloatArray, colours: FloatArray, out: FloatArray) {
    var i = 0
    while (i < stops.size - 2 && e >= stops[i + 1]) i++
    val t = (e - stops[i]) / (stops[i + 1] - stops[i])
    for (c in 0 until 3) {
        out[c] = colours[i * 3 + c] + (colours[i * 3 + 3 + c] - colours[i * 3 + c]) * t
    }
}

private val RawStops = floatArrayOf(0f, .4f, .72f, 1f)
private val RawColours =
    floatArrayOf(
        .875f,
        .885f,
        .600f,
        .640f,
        .705f,
        .470f,
        .435f,
        .510f,
        .455f,
        .395f,
        .388f,
        .348f,
    )

internal fun rawColour(e: Float, out: FloatArray) = ramp(e, RawStops, RawColours, out)

private val BlueA = floatArrayOf(.955f, .948f, .912f)
private val BlueB = floatArrayOf(.700f, .795f, .862f)
private val BlueC = floatArrayOf(.225f, .420f, .640f)
private val BlueD = floatArrayOf(.043f, .150f, .340f)

internal fun blueColour(e: Float, out: FloatArray) {
    for (i in 0 until 3) {
        out[i] =
            when {
                e < .3f -> lerp(BlueA[i], BlueB[i], e / .3f)
                e < .68f -> {
                    val t = (e - .3f) / .38f
                    lerp(BlueB[i], BlueC[i], smooth(0f, 1f, t) * .35f + .65f * t)
                }
                else -> lerp(BlueC[i], BlueD[i], (e - .68f) / .32f)
            }
    }
}

internal fun argb(r: Float, g: Float, b: Float, a: Float): Int =
    (byte(a) shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)

private fun byte(v: Float): Int = (v * 255f + .5f).toInt().coerceIn(0, 255)

// Read as a shader reads it: between pixel centres, clamped at its edges.
internal class Plane(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val perUnit: Float,
) {
    // [x] and [y] are in pixels here, and in dp for [sample].
    fun at(x: Float, y: Float, out: FloatArray) {
        val fx = x - .5f
        val fy = y - .5f
        val x0 = floor(fx)
        val y0 = floor(fy)
        val tx = fx - x0
        val ty = fy - y0
        val i = x0.toInt()
        val j = y0.toInt()
        val left = i.coerceIn(0, width - 1)
        val right = (i + 1).coerceIn(0, width - 1)
        val top = j.coerceIn(0, height - 1) * width
        val foot = (j + 1).coerceIn(0, height - 1) * width
        val p = pixels[top + left]
        val q = pixels[top + right]
        val r = pixels[foot + left]
        val s = pixels[foot + right]
        val a = (1f - tx) * (1f - ty) / 255f
        val b = tx * (1f - ty) / 255f
        val c = (1f - tx) * ty / 255f
        val d = tx * ty / 255f
        out[0] =
            (p shr 16 and 255) * a +
                (q shr 16 and 255) * b +
                (r shr 16 and 255) * c +
                (s shr 16 and 255) * d
        out[1] =
            (p shr 8 and 255) * a +
                (q shr 8 and 255) * b +
                (r shr 8 and 255) * c +
                (s shr 8 and 255) * d
        out[2] = (p and 255) * a + (q and 255) * b + (r and 255) * c + (s and 255) * d
    }

    fun sample(x: Float, y: Float, out: FloatArray) = at(x * perUnit, y * perUnit, out)
}

internal const val NoiseSize = 256

// With a pixel of wrapped border all round, so [pixels] is two wider than [NoiseSize].
internal class NoiseTile(val pixels: IntArray) {
    private val plane = Plane(pixels, NoiseSize + 2, NoiseSize + 2, 1f)
    private val read = FloatArray(3)

    fun at(u: Float, v: Float, channel: Int): Float {
        plane.at((u - floor(u)) * NoiseSize + 1f, (v - floor(v)) * NoiseSize + 1f, read)
        return read[channel]
    }

    fun at(u: Float, v: Float, out: FloatArray) {
        plane.at((u - floor(u)) * NoiseSize + 1f, (v - floor(v)) * NoiseSize + 1f, out)
    }

    // A tile read from two threads at once must not share its scratch.
    fun copy(): NoiseTile = NoiseTile(pixels)
}

internal class PaperLook(val width: Float, val height: Float) {
    var sun = 0f

    var lit = 1f

    var lay = 1f
    var awake = true
    var front = -62f
    var dry = 0f
    var card = 0f
    var dark = false
    var time = 0f
    var sunX = 0f
    var sunOn = 0f
    val covers = FloatArray(Zones) { 1f }

    var moving = false

    companion object {
        const val Zones = 7
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

// One per thread.
internal class PaperScratch {
    val a = FloatArray(3)
    val b = FloatArray(3)
    val print = FloatArray(3)
    val raw = FloatArray(3)
    val blue = FloatArray(3)
    val wave = FloatArray(3)
    val drift = FloatArray(3)
    val stops = FloatArray(6)
    var stopsFor = -1f
}

// Premultiplied, into [out] as red, green, blue, alpha.
internal fun paperAt(
    px: Float,
    py: Float,
    look: PaperLook,
    maps: LightMaps,
    noise: NoiseTile,
    out: FloatArray,
    scratch: PaperScratch = PaperScratch(),
) {
    val w = look.width
    val h = look.height
    val card = look.card
    val dk = (noise.at((px + py * .7f) / 210f, (py - px * .7f) / 210f, 0) - .5f) * 3.2f * card
    val qx = abs(px - w * .5f) - w * .5f + 3f + dk
    val qy = abs(py - h * .5f) - h * .5f + 3f + dk
    val ox = max(qx, 0f)
    val oy = max(qy, 0f)
    var sd = sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - 3f
    sd = mix(sd - 3f, sd, card)
    val ins = 1f - smooth(-.7f, .5f, sd)
    val sx = max(abs(px - w * .5f) - w * .5f + 16f, 0f)
    val sy = max(abs(py - h * .5f - 9f) - h * .5f + 16f, 0f)
    val ds = max(0f, sqrt(sx * sx + sy * sy) - 14f)
    val shade = card * mix(.26f, .55f, if (look.dark) 1f else 0f) * exp(-ds * ds / 420f)

    val ey = look.lay * (h + 150f) - py
    var on = 1f
    var cast = 0f
    var brushed = 1f
    if (!look.awake) {
        on = smooth(-.6f, .6f, ey)
        cast = .22f * exp(-(max(0f, -ey) / 15f).pow(1.4f)) * smooth(0f, .06f, look.lay)
        val br = noise.at(px / 70f, py / 900f, 1) - .5f
        val b2 = noise.at(px / 330f, .71f, 0) - .5f
        brushed = smooth(0f, 34f, ey - 62f - br * 110f - b2 * 40f)
    }

    val t = look.time
    val w0 = look.front + wobble(noise, px, t) - py
    val film = smooth(0f, 10f, w0) * (1f - look.dry)
    var ar = .5f
    var br = .5f
    var bg = .5f
    var x = px
    var y = py
    if (w0 > -28f) {
        noise.at(px / 310f + t * .006f, py / 310f - t * .06f, scratch.wave)
        noise.at(py / 250f - t * .045f, px / 250f + t * .012f, scratch.drift)
        ar = scratch.wave[0]
        br = scratch.drift[0]
        bg = scratch.drift[1]
        val bend = mix(4.5f, 2f, smooth(0f, 200f, w0)) * film
        x += (ar - br) * bend
        y += (scratch.wave[1] - bg) * bend
    }

    maps.lightA.sample(x, y, scratch.a)
    maps.lightB.sample(x, y, scratch.b)
    maps.print.sample(x, y, scratch.print)
    if (scratch.stopsFor != look.sun) {
        stopWeights(look.sun, scratch.stops)
        scratch.stopsFor = look.sun
    }
    var ratio = 0f
    for (i in 0 until 3) {
        ratio += scratch.a[i] * scratch.stops[i] + scratch.b[i] * scratch.stops[i + 3]
    }
    var words = scratch.print[0]
    val coat = scratch.print[1] * brushed
    val dens = scratch.print[2] * 1.1f
    if (look.moving) {
        val zones = maps.zones
        for (i in 0 until PaperLook.Zones) {
            val j = i * 4
            if (x > zones[j] && x < zones[j + 2] && y > zones[j + 1] && y < zones[j + 3]) {
                ratio = mix(1f, ratio, look.covers[i])
                words = mix(1f, words, look.covers[i])
            }
        }
    }
    val e = exposureOf(openLight(x / w, look.sun) * ratio * words) * look.lit

    val tooth = noise.at(px / 128f, py / 128f, 2) - .5f
    val gr = tooth * .034f + (noise.at(px / 61f, py / 61f, 0) - .5f) * .045f
    val xr = (e * dens + tooth * .012f).coerceIn(0f, 1f)
    rawColour(xr, scratch.raw)
    var ed = xr * coat
    ed *= 1f + gr * .9f
    blueColour((ed * mix(.93f, 1f, look.dry)).coerceIn(0f, 1f), scratch.blue)

    val wash = smooth(2f, 150f, w0 + (ar - .5f) * 60f)
    val turn = smooth(0f, 1f, wash * 1.15f)
    var stain = 0f
    if (film > 0f) {
        stain =
            coat *
                film *
                (1f - wash) *
                smooth(.36f, .70f, noise.at(px / 46f, py / 420f - t * .09f, 0))
    }
    val under = if (w0 <= 0f && look.front >= -40f) .20f * exp(-(max(0f, -w0) / 9f).pow(2f)) else 0f
    var glint = 0f
    if (film > 0f) {
        val net = (1f - abs(ar - bg) * 2.1f).coerceIn(0f, 1f).pow(6f)
        val lip = exp(-((w0 - 4f) / 3.2f).pow(2f))
        glint =
            film *
                (net * (.02f + .09f * exp(-max(w0, 0f) / 130f)) + lip * .26f) *
                if (look.dark) .5f else 1f
    }
    val pool = exp(-((px - look.sunX) / (w * .42f)).pow(2f))
    val cp = on * ins
    val alpha = max(cp, (1f - cp) * max(shade * (1f - ins), cast * ins))
    for (i in 0 until 3) {
        val paper = PaperWhite[i] * (1f + gr * .8f)
        val dry = mix(paper, scratch.raw[i] * (1f + gr) * (1f - .10f * (1f - dens)), coat)
        val blue = scratch.blue[i] * (1f + gr * .8f)
        var c = mix(dry, blue, turn)
        c = mix(c, Stain[i], stain * .34f)
        c *= 1f - under
        c *= mix(1f, .95f, film)
        c += Glint[i] * glint
        c *= 1f + look.sunOn * Sunlight[i] * (pool * .13f - .10f)
        c *= if (look.dark) .86f else 1f
        out[i] = (c * cp).coerceIn(0f, 1f)
    }
    out[3] = alpha.coerceIn(0f, 1f)
}

private val PaperWhite = floatArrayOf(.957f, .950f, .915f)
private val Stain = floatArrayOf(.80f, .835f, .60f)
private val Glint = floatArrayOf(.92f, .98f, 1f)
private val Sunlight = floatArrayOf(1f, .93f, .70f)

// The mask and the mesh share it, so that their edges agree.
internal fun wobble(noise: NoiseTile, x: Float, time: Float): Float =
    (noise.at(x / 300f, .13f + time * .012f, 0) - .5f) * 62f +
        (noise.at(x / 84f, .4f + time * .02f, 1) - .5f) * 20f
