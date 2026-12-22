package dev.dimvlachos.lab.core.presentation.components.stereocard

internal const val SoftHalf = 12f

// max(x, 0) with the corner rounded off over SoftHalf either side, so a print never stops dead.
internal fun softMax0(x: Float): Float =
    when {
        x > SoftHalf -> x
        x < -SoftHalf -> 0f
        else -> (x + SoftHalf) * (x + SoftHalf) / (4 * SoftHalf)
    }

internal fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal fun separation(u: Float, s: Float): Float = 2 * softMax0(s / 2 - u)

// The distance between the two eyes, 1 as the photos were taken and 0 at the lock.
internal fun baseline(u: Float, s: Float, lockedAt: Float): Float =
    1 - smooth(s / 2 - 16, lockedAt, u)

internal fun layerDisparity(a: Float, b: Float, y: Float): Float = a + b * y

// A ground plane's disparity runs evenly from d0 at y0 to d1 at y1, which is a skew.
internal fun groundPlane(d0: Float, y0: Float, d1: Float, y1: Float): Pair<Float, Float> {
    val b = (d1 - d0) / (y1 - y0)
    return d0 - b * y0 to b
}

internal fun layerGap(disparity: Float, u: Float, s: Float, lockedAt: Float, pw: Float): Float =
    separation(u, s) + baseline(u, s, lockedAt) * disparity * pw / 100
