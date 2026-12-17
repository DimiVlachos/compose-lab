package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.ui.TreeRingWoodColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// The slice's wood and the shadow under it, each [size] px square at [density] px per dp, centred
// on the slice's centre.
internal class TreeRingWood(
    val wood: ImageBitmap,
    val size: Int,
    val shadow: ImageBitmap,
    val shadowSize: Int,
    val density: Float,
    val r: Float,
    val dark: Boolean,
)

private class Rgb(var r: Float, var g: Float, var b: Float) {
    fun set(o: Rgb) = apply {
        r = o.r
        g = o.g
        b = o.b
    }

    fun mix(o: Rgb, t: Float) = apply {
        r += (o.r - r) * t
        g += (o.g - g) * t
        b += (o.b - b) * t
    }

    fun times(k: Float) = apply {
        r *= k
        g *= k
        b *= k
    }

    companion object {
        fun of(rgb: Int) =
            Rgb(
                (rgb shr 16 and 255).toFloat(),
                (rgb shr 8 and 255).toFloat(),
                (rgb and 255).toFloat(),
            )
    }
}

private fun hash(x: Int, y: Int): Float {
    var h = x * 374761393 + y * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)).toLong() and 0xFFFFFFFFL).toFloat() / 4294967295f
}

private fun vnoise(x: Float, y: Float): Float {
    val xi = floor(x).toInt()
    val yi = floor(y).toInt()
    val xf = x - xi
    val yf = y - yi
    val u = xf * xf * (3 - 2 * xf)
    val v = yf * yf * (3 - 2 * yf)
    val a = hash(xi, yi)
    val b = hash(xi + 1, yi)
    val c = hash(xi, yi + 1)
    val d = hash(xi + 1, yi + 1)
    return lerp(lerp(a, b, u), lerp(c, d, u), v)
}

// Periodic in angle, so the seam at ±π never shows.
private fun anoise(th: Float, k: Float, y: Float): Float {
    val a = ((th % TAU) + TAU) % TAU
    return lerp(vnoise(a * k, y), vnoise((a - TAU) * k, y), a / TAU)
}

// The prototype's buildSlice(), a pixel at a time: rings from the radius table, rays, pores, a
// drying check and bark, with the rim's vignette baked in; and its shadow, blurred once here
// rather than in every frame.
internal fun buildTreeRingWood(
    slice: SliceGeometry,
    months: List<MonthRing>,
    density: Float,
    dark: Boolean,
): TreeRingWood {
    val r = slice.r
    val rw = slice.wood
    val e = slice.edges
    val n = slice.months
    val size = (ceil(2 * r * density).toInt() + 4).coerceAtLeast(4)
    val surface = PixelSurface(size, size)
    val px = surface.pixels
    val half = size / 2f
    val dim = if (dark) .82f else 1f
    val crackA = .62f
    val crackIn = rw * .56f
    val aa = .9f / density
    val early = Rgb.of(TreeRingWoodColors.Early)
    val late = Rgb.of(TreeRingWoodColors.Late)
    val line = Rgb.of(TreeRingWoodColors.Line)
    val lateLine = Rgb.of(TreeRingWoodColors.Late).mix(line, .75f)
    val pith = Rgb.of(TreeRingWoodColors.Pith)
    val barkLight = Rgb.of(TreeRingWoodColors.BarkLight)
    val barkDeep = Rgb.of(TreeRingWoodColors.BarkDeep)
    val innerBark = Rgb.of(TreeRingWoodColors.InnerBark)
    val check = Rgb.of(TreeRingWoodColors.Check)
    val vignette = Rgb.of(TreeRingWoodColors.Vignette)
    val earlyOf =
        Array(n) { m ->
            val t = months[m].tint
            Rgb(early.r, early.g, early.b).mix(Rgb(t.red * 255, t.green * 255, t.blue * 255), .085f)
        }
    val col = Rgb(0f, 0f, 0f)
    val tmp = Rgb(0f, 0f, 0f)
    var m = 0
    for (j in 0 until size) {
        for (i in 0 until size) {
            val x = (i + .5f - half) / density
            val y = (j + .5f - half) / density
            val rr = hypot(x, y)
            if (rr > r * 1.06f) continue
            val th = atan2(y, x)
            val rn = rr / warp(th)
            val edge = r * (1 - .012f * anoise(th, 26f, 3.1f))
            val a = clamp01((edge - rn) * density + .5f)
            if (a <= 0f) continue
            if (rn > rw) {
                // Bark: ridged plates, deep fissures, and a pale band of inner bark by the wood.
                val t = (rn - rw) / (r - rw)
                val ridge = anoise(th, 70f, rn * .22f)
                val fis = anoise(th, 34f, 9.7f + rn * .05f)
                col.set(barkLight)
                    .mix(barkDeep, t)
                    .times((.72f + .5f * ridge) * if (fis < .28f) .55f else 1f)
                col.mix(innerBark, smooth(1.8f, .2f, rn - rw) * .85f)
            } else if (rn < e[0] + 1) {
                col.set(pith).mix(early, smooth(e[0] - 1, e[0] + 1, rn))
            } else {
                val rj =
                    rn +
                        (vnoise(x * .11f + 40, y * .11f) - .5f) * 1.4f +
                        (vnoise(x * .03f, y * .03f + 7) - .5f) * 1.6f
                while (m < n - 1 && rj >= e[m + 1]) m++
                while (m > 0 && rj < e[m]) m--
                val f = clamp01((rj - e[m]) / (e[m + 1] - e[m]))
                val lw = smooth(.58f, .93f, f)
                col.set(earlyOf[m]).mix(late, lw * .92f).mix(line, smooth(.9f, 1f, f) * .75f)
                // Soften the step from one ring's latewood into the next one's earlywood.
                val d1 = e[m + 1] - rj
                val d0 = rj - e[m]
                if (d1 < aa && m < n - 1) col.mix(earlyOf[m + 1], (1 - d1 / aa) * .5f)
                if (d0 < aa && m > 0) col.mix(lateLine, (1 - d0 / aa) * .5f)
                // Rays: a few thin pale lines running outward, each from its own radius.
                val rp = ((th + PI.toFloat()) / TAU) * 140 + anoise(th, 3f, rn * .02f) * 2.5f
                val rk = floor(rp).toInt()
                val ray = abs(rp - rk - .5f)
                if (ray < .05f && hash(rk, 7) > .6f && rn > r * (.12f + .5f * hash(rk, 9))) {
                    val k = 1.03f + .04f * hash(rk, 4)
                    col.r = col.r * k + 2
                    col.g = col.g * k + 2
                    col.b = col.b * k + 2
                }
                if (lw < .4f && hash(i * 7 + 3, j * 13 + 1) > .985f) col.times(.86f)
                col.times(
                    .95f + .1f * vnoise(x * .018f + 11, y * .018f) + (hash(i, j) - .5f) * .03f,
                )
            }
            if (rn > crackIn) {
                val t = (rn - crackIn) / (r - crackIn)
                val w = t * t * 3.6f + .25f
                val off = crackA + .012f * sin(rn * .05f) + .01f * (vnoise(rn * .2f, 5f) - .5f)
                val da = abs(atan2(sin(th - off), cos(th - off)) * rr)
                val k = smooth(w * .5f + .7f, w * .5f - .3f, da)
                val rim = smooth(w * .5f + 2.2f, w * .5f + .4f, da) * (1 - k)
                col.mix(check, k * .92f).times(1 - rim * .08f)
            }
            col.times(dim)
            // The rim's darker vignette, laid over the wood as the prototype's source-atop fill.
            val vg = clamp01((rr - rw * .7f) / (rw * .32f)) * .14f
            tmp.set(col).mix(vignette, vg)
            px[j * size + i] = argb(a, tmp)
        }
    }
    val wood = surface.commit()

    val margin = ceil(36 * density).toInt()
    val shadowSize = size + 2 * margin
    val shadowSurface = PixelSurface(shadowSize, shadowSize)
    val sp = shadowSurface.pixels
    val sHalf = shadowSize / 2f
    val shade = Rgb.of(if (dark) TreeRingWoodColors.ShadowDark else TreeRingWoodColors.Shadow)
    val shadeA = if (dark) .55f else .2f
    val under = Rgb.of(if (dark) TreeRingWoodColors.UnderDark else TreeRingWoodColors.Under)
    // A canvas shadowBlur of 20 is a Gaussian of sigma 10.
    val sigma = 10f
    for (j in 0 until shadowSize) {
        for (i in 0 until shadowSize) {
            val x = (i + .5f - sHalf) / density
            val y = (j + .5f - sHalf) / density
            val d = hypot(x, y) - r * .985f * warp(atan2(y, x))
            val sa = shadeA * .5f * erfc(d / (sigma * sqrt(2f)))
            val ua = clamp01(.5f - d * density)
            val out = ua + sa * (1 - ua)
            if (out <= .002f) continue
            tmp.r = (under.r * ua + shade.r * sa * (1 - ua)) / out
            tmp.g = (under.g * ua + shade.g * sa * (1 - ua)) / out
            tmp.b = (under.b * ua + shade.b * sa * (1 - ua)) / out
            sp[j * shadowSize + i] = argb(out, tmp)
        }
    }
    val shadow = shadowSurface.commit()
    return TreeRingWood(wood, size, shadow, shadowSize, density, r, dark)
}

private fun channel(v: Float) = v.roundToInt().coerceIn(0, 255)

private fun argb(a: Float, c: Rgb): Int =
    (channel(a * 255) shl 24) or (channel(c.r) shl 16) or (channel(c.g) shl 8) or channel(c.b)

// Abramowitz and Stegun 7.1.26: good to 1.5e-7, far finer than a byte of alpha.
private fun erfc(x: Float): Float {
    val z = abs(x)
    val t = 1 / (1 + .3275911f * z)
    val y =
        t *
            (.254829592f +
                t * (-.284496736f + t * (1.421413741f + t * (-1.453152027f + t * 1.061405429f)))) *
            exp(-z * z)
    return if (x >= 0) y else 2 - y
}
