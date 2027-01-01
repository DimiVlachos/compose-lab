package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.resources.Res
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.TimeSource
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val Tilt = .68f
private const val BlurReach = 9

internal class ButterArt(
    val noise: ButterNoise,
    val grain: ImageBitmap,
    val lumps: ImageBitmap,
    val hot: ImageBitmap,
    val cooled: ImageBitmap,
    val glint: ImageBitmap,
    val wetLight: ImageBitmap,
    val poolLight: ImageBitmap,
    val bubble: ImageBitmap,
)

// Slow enough to keep off the main thread.
internal fun bakeButterArt(): ButterArt {
    val started = TimeSource.Monotonic.markNow()
    val noise = ButterNoise()
    val art =
        ButterArt(
            noise,
            picture(GrainSize, butterGrainPixels(noise)),
            picture(LumpSize, butterLumpPixels(noise)),
            picture(PoolTile, butterPoolPixels(noise, 0f)),
            picture(PoolTile, butterPoolPixels(noise, 1f)),
            picture(PoolTile, butterGlintPixels(noise)),
            picture(CapSize, butterWetLightPixels()),
            picture(CapSize, butterPoolLightPixels()),
            picture(BubbleSize, butterBubblePixels()),
        )
    Logger.withTag("ButterMelt").d { "baked in ${started.elapsedNow().inWholeMilliseconds} ms" }
    return art
}

// 424 by 194 dp at 3x, its shadow in the alpha.
internal suspend fun loadButterPan(dark: Boolean): ImageBitmap {
    val name = if (dark) "dark" else "light"
    return Res.readBytes("files/buttermelt/pan_$name.webp").decodeToImageBitmap().also {
        it.freeze()
        it.prepareToDraw()
    }
}

private fun picture(size: Int, pixels: IntArray) =
    imageBitmapOf(pixels, size, size).also { it.prepareToDraw() }

private inline fun pixels(size: Int, at: (x: Int, y: Int) -> Int): IntArray {
    val out = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) out[y * size + x] = at(x, y)
    }
    return out
}

private fun argb(a: Float, r: Int, g: Int, b: Int): Int =
    ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or (r shl 16) or (g shl 8) or b

// Black or white at an alpha, so it darkens or lightens whatever is under it.
internal fun butterOver(value: Float): Int =
    if (value > 0) argb(value, 255, 255, 255) else argb(-value, 0, 0, 0)

private fun lit(nx: Float, ny: Float, nz: Float): Float {
    val length = sqrt(nx * nx + ny * ny + nz * nz)
    return (nx * ButterLightX + ny * ButterLightY + nz * ButterLightZ) / length - ButterLightZ
}

internal fun butterGrainPixels(noise: ButterNoise): IntArray =
    pixels(GrainSize) { x, y ->
        val qx = x.toFloat() / GrainSize * 260
        val qy = -y.toFloat() / GrainSize * 190
        val u = qx / 130
        val v = qy / 95
        val step = .006f
        val here = noise.at(u, v, 1)
        val right = noise.at(u + step, v, 1)
        val up = noise.at(u, v + step, 1)
        val streak = noise.at(qx / 260, qy / 190, 2) - noise.at(qx / 260, (qy + 1) / 190, 2)
        butterOver(lit((here - right) * .2f, (here - up) * .2f + streak * .34f, 1f) * .8f)
    }

internal fun butterLumpPixels(noise: ButterNoise): IntArray =
    pixels(LumpSize) { x, y ->
        val u = x.toFloat() / LumpSize
        val v = -y.toFloat() / LumpSize
        val step = 1.2f / 120
        val rise = 15 * .28f * .5f
        val nx = (noise.at(u - step, v, 3) - noise.at(u + step, v, 3)) * rise / 1.2f
        val ny = (noise.at(u, v - step, 3) - noise.at(u, v + step, 3)) * rise / 1.2f
        butterOver(lit(nx, ny, 1f) * .62f)
    }

private fun unit(x: Float, y: Float, z: Float): FloatArray {
    val length = sqrt(x * x + y * y + z * z)
    return floatArrayOf(x / length, y / length, z / length)
}

private fun facing(n: FloatArray, h: FloatArray) = max(0f, n[0] * h[0] + n[1] * h[1] + n[2] * h[2])

private fun ripple(noise: ButterNoise, u: Float, v: Float, here: Float) =
    unit((here - noise.at(u + .02f, v, 0)) * 1.9f, (here - noise.at(u, v + .02f, 0)) * 1.9f, 1f)

internal fun butterPoolPixels(noise: ButterNoise, cool: Float): IntArray {
    val sin = sin(Tilt)
    val cos = cos(Tilt)
    val light = unit(-150f, 150f, 120f)
    val half = unit(light[0], light[1] - sin, light[2] + cos)
    val tint = floatArrayOf(1.5f, 1.1f, .35f)
    val sheen = floatArrayOf(1f, .93f, .78f)
    return pixels(PoolTile) { x, y ->
        val u = x.toFloat() / PoolTile
        val v = -y.toFloat() / PoolTile
        val here = noise.at(u, v, 0)
        val n = ripple(noise, u, v, here)
        val nh = facing(n, half)
        val nl = n[0] * light[0] + n[1] * light[1] + n[2] * light[2]
        val grazing = .03f + .97f * (1 - max(0f, n[1] * -sin + n[2] * cos)).pow(5)
        val body = 1 - exp(-3.2f * (.72f + .56f * here) * butterMix(.25f, .95f, cool))
        val curd = butterSmooth(.44f, .78f, noise.at(u, v + .37f, 0)) * .45f
        val set = (curd * .7f + cool * .75f).coerceIn(0f, 1f)
        val gloss =
            butterMix(1f, .22f, cool) * (nh.pow(18) * .06f + nh.pow(120) * 1.5f + grazing * .12f)
        var colour = 0xFF shl 24
        for (i in 0 until 3) {
            val gold =
                when (i) {
                    0 -> butterMix(1f, 1.05f, set)
                    1 -> butterMix(.5f, .74f, set)
                    else -> butterMix(.03f, .2f, set)
                }
            val value =
                .035f * butterMix(1f, tint[i], body) * (1 - body * .75f) +
                    gold * body * (.46f + .62f * nl) +
                    sheen[i] * gloss
            colour = colour or ((butterEncode(value) * 255).toInt() shl (16 - i * 8))
        }
        colour
    }
}

internal fun butterGlintPixels(noise: ButterNoise): IntArray {
    val half = unit(-.13f, .02f, 1f)
    // A highlight this tight picks the noise's own cells out as square blocks, so it is read off a
    // blurred copy: the same glints, with round edges.
    val soft = blurred(noise.data)
    return pixels(PoolTile) { x, y ->
        val u = x.toFloat() / PoolTile
        val v = -y.toFloat() / PoolTile
        val here = butterNoiseAt(soft, u, v, 0)
        val n =
            unit(
                (here - butterNoiseAt(soft, u + .02f, v, 0)) * 1.9f,
                (here - butterNoiseAt(soft, u, v + .02f, 0)) * 1.9f,
                1f,
            )
        argb(facing(n, half).pow(160) * .8f, 255, 245, 225)
    }
}

// Wrapped at the edges, so the tile still repeats.
private fun blurred(noise: FloatArray): FloatArray {
    val size = ButterNoise.Size
    val weights = FloatArray(2 * BlurReach + 1) { exp(-(it - BlurReach).toFloat().pow(2) / 18) }
    val total = weights.sum()
    fun pass(from: FloatArray, dx: Int, dy: Int): FloatArray {
        val out = FloatArray(from.size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                var sum = 0f
                for (i in weights.indices) {
                    val across = (x + (i - BlurReach) * dx) and (size - 1)
                    val down = (y + (i - BlurReach) * dy) and (size - 1)
                    sum += weights[i] * from[(down * size + across) * 4]
                }
                out[(y * size + x) * 4] = sum / total
            }
        }
        return out
    }
    return pass(pass(noise, 1, 0), 0, 1)
}

private fun lightPixels(value: (n: FloatArray) -> Float): IntArray =
    pixels(CapSize) { x, y ->
        val a = (x + .5f) / (CapSize / 2) - 1
        val b = (y + .5f) / (CapSize / 2) - 1
        val n = floatArrayOf(a, b, sqrt(max(0f, 1 - a * a - b * b)))
        argb(value(n), 255, 245, 218)
    }

private fun halfway(x: Float, y: Float, z: Float): FloatArray {
    val light = unit(x, y, z)
    return unit(light[0], light[1] - sin(Tilt), light[2] + cos(Tilt))
}

internal fun butterWetLightPixels(): IntArray {
    val half = halfway(-190f, 165f, 150f)
    return lightPixels { facing(it, half).pow(160) * 1.15f + facing(it, half).pow(26) * .10f }
}

internal fun butterPoolLightPixels(): IntArray {
    val half = halfway(-150f, 150f, 120f)
    return lightPixels { facing(it, half).pow(120) * 1.2f + facing(it, half).pow(18) * .05f }
}

internal fun butterBubblePixels(): IntArray =
    pixels(BubbleSize) { x, y ->
        val a = (x + .5f) / 14 - 16f / 14
        val b = (y + .5f) / 14 - 16f / 14
        val r = butterLength(a, b)
        val ring = butterSmooth(1.08f, .9f, r) * butterSmooth(.45f, .95f, r) * .6f
        val glint = butterSmooth(.42f, 0f, butterLength(a + .42f, b + .42f)) * .8f
        val alpha = 1 - (1 - ring) * (1 - glint)
        fun channel(ringed: Float, glinting: Float): Int {
            val premultiplied = ring * ringed * (1 - glint) + glint * glinting
            val straight = if (alpha > 0) premultiplied / alpha else 0f
            return (min(straight, 1f) * 255).toInt()
        }
        argb(alpha, channel(.9f, 1f), channel(.76f, .96f), channel(.41f, .85f))
    }

// The pictures that depend on nothing on the stage, kept while the list is composed again.
@Stable
internal class ButterMeltKept {
    var art: ButterArt? = null
    val pans = arrayOfNulls<ImageBitmap>(2)
}

// Watch starts the demo afresh: these are kept, so the pan does not vanish and bake again, and are
// let go on leaving.
private object KeptButter {
    class Run(val kept: ButterMeltKept, val number: Int)

    private var kept: ButterMeltKept? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: ButterMeltKept().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun rememberButterMeltKept(): ButterMeltKept {
    val run = remember { KeptButter.take() }
    DisposableEffect(run) { onDispose { KeptButter.release(run) } }
    return run.kept
}
