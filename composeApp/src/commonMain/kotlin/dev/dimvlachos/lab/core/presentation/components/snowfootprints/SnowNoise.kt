@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

internal const val DitherSteps = 32767

// A spark at least this high catches the sun.
private const val GlintFrom = .9965f

internal inline fun snowHash(x: Float, y: Float): Float {
    var px = fract(x * .1031f)
    var py = fract(y * .1173f)
    val dot = px * (py + 33.33f) + py * (px + 33.33f)
    px += dot
    py += dot
    return fract((px + py) * px * 7.13f)
}

internal inline fun fract(x: Float) = x - floor(x)

internal inline fun lengthOf(x: Float, y: Float) = sqrt(x * x + y * y)

internal inline fun floored(x: Float): Int {
    val i = x.toInt()
    return if (x < i) i - 1 else i
}

// Hashed ahead over -maxX..maxX by -maxY..maxY only: a sample from outside reads another one's.
internal class NoiseLattice(maxX: Float, maxY: Float) {
    private val reachX = ceil(maxX).toInt() + 1
    private val reachY = ceil(maxY).toInt() + 1
    val across = 2 * reachX + 2
    val origin = reachY * across + reachX
    val values = FloatArray(across * (2 * reachY + 2))

    init {
        for (n in values.indices) {
            values[n] = snowHash((n % across - reachX).toFloat(), (n / across - reachY).toFloat())
        }
    }
}

// Takes a lattice's parts, so that a pixel loop reads them from its own locals.
internal inline fun latticeAt(
    values: FloatArray,
    across: Int,
    origin: Int,
    x: Float,
    y: Float,
): Float {
    val ix = floored(x)
    val iy = floored(y)
    var fx = x - ix
    var fy = y - iy
    fx = fx * fx * (3f - 2f * fx)
    fy = fy * fy * (3f - 2f * fy)
    val n = iy * across + ix + origin
    val a = values[n]
    val b = values[n + across]
    val top = a + (values[n + 1] - a) * fx
    val bottom = b + (values[n + across + 1] - b) * fx
    return top + (bottom - top) * fy
}

// The grain that belongs to a pixel and never changes: its dither, and in the sign whether it
// glints.
internal fun speckleOf(width: Int, height: Int, scale: Float): ShortArray {
    val speckle = ShortArray(width * height)
    for (py in 0 until height) {
        val my = (py + .5f) / scale
        for (px in 0 until width) {
            val mx = (px + .5f) / scale
            val dither =
                (snowHash(mx * 2.7f + 3f, my * 2.7f + 3f) * DitherSteps)
                    .toInt()
                    .coerceAtMost(DitherSteps - 1)
            val glints = snowHash(floor(mx * 1.5f), floor(my * 1.5f)) >= GlintFrom
            speckle[py * width + px] = (if (glints) -1 - dither else dither).toShort()
        }
    }
    return speckle
}

internal inline fun ditherOf(speckle: Int): Float {
    val step = if (speckle < 0) -1 - speckle else speckle
    return ((step + .5f) * (1f / DitherSteps) - .5f) * .012f
}
