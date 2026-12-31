package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.math.abs

internal fun blockStencil(width: Float, height: Float, fern: Boolean = false): Stencil {
    val scale = 3f
    val w = ((width + 2 * ArtPad) * scale).toInt()
    val h = ((height + 2 * ArtPad) * scale).toInt()
    val film = ByteArray(w * h)
    val words = ByteArray(w * h)
    val leaves = ByteArray(w * h)
    for (j in 0 until h) {
        for (i in 0 until w) {
            val x = i / scale - ArtPad
            val y = j / scale - ArtPad
            if (x < 0f || y < 0f || x > width || y > height) continue
            if (fern) {
                if (abs(x % 14f - 7f) < 2f && abs(y % 20f - 10f) < 6f) {
                    leaves[j * w + i] = 100
                }
                continue
            }
            val rim = x < 2.2f || y < 2.2f || x > width - 2.2f || y > height - 2.2f
            film[j * w + i] = if (rim) 120 else 84
            if (abs(y - height / 2f) < 4f && x > 14f && x < width - 14f && x.toInt() % 7 < 3) {
                words[j * w + i] = -1
            }
        }
    }
    return Stencil(
        w,
        h,
        scale,
        if (fern) null else film,
        if (fern) null else words,
        leaves.takeIf { fern },
    )
}

internal fun block(
    index: Int,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    fern: Boolean = false,
) =
    Occluder(
        index = index,
        placed = Placed(x, y, 1f, if (index % 2 == 0) .02f else -.015f),
        width = width,
        height = height,
        stencil = blockStencil(width, height, fern),
    )

internal fun testBlocks(): List<Occluder> =
    listOf(
        block(3, 90f, 60f, 130f, 60f, fern = true),
        block(5, 108f, 130f, 120f, 34f),
        block(6, 70f, 182f, 100f, 26f),
    )
