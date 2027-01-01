@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val Offsets = floatArrayOf(-9f, -3f, 0f, 1.5f, 4f, 9f, 16f, 26f, 40f)
private val Contact = floatArrayOf(-4f, 0f, 1f, 2f, 3.5f, 5.5f, 8f, 11f, 16f)
private const val HalfPi = (PI / 2).toFloat()
private const val Quarter = ButterColumns / 4

private inline fun butterShaded(d: Float, soft: Float) = 1 - butterSmooth(-soft, soft, d)

internal class ButterShade {
    val shadow = FloatArray(ButterColumns * Offsets.size * 2)
    val shadowColours = IntArray(ButterColumns * Offsets.size)
    val core = FloatArray((ButterColumns + 1) * 2)
    val coreColours = IntArray(ButterColumns + 1)
    val contact = FloatArray(ButterColumns * Contact.size * 2)
    val contactColours = IntArray(ButterColumns * Contact.size)
    val glow = FloatArray(ButterColumns * Offsets.size * 2)
    val glowColours = IntArray(ButterColumns * Offsets.size)

    var shadowShows = false
        private set

    var onPanShows = false
        private set

    // A core that rings can shrink to without folding, laid out as the outline is.
    private val round = FloatArray(ButterColumns * 6)
    private val offsets = FloatArray(Offsets.size)

    // [shape]'s outline must be up to date.
    fun set(shape: ButterShape) {
        val on = butterSmooth(0f, .3f, shape.s)
        val soft = 5 + shape.lift * .9f + shape.hh * .22f
        val cast = (shape.lift + shape.hh * .28f) / ButterLightZ
        val castX = -ButterLightX * cast
        val castY = -ButterLightY * cast
        val strength = butterMix(.2f, .62f, shape.onPan) * on * shape.alpha

        val hw = shape.hw
        val hd = shape.hd
        val corner = min(shape.corner, min(hw, hd))
        val alpha = shape.alpha
        val onPan = shape.onPan
        val thin = shape.thin

        shadowShows = strength > .004f
        if (shadowShows) {
            val rounded = min(min(max(corner, soft), hw), hd)
            val round = round
            for (q in 0 until 4) {
                val cornerX = (if (q == 0 || q == 3) 1 else -1) * (hw - rounded)
                val cornerY = (if (q < 2) 1 else -1) * (hd - rounded)
                for (i in 0 until Quarter) {
                    val a = (q + i.toFloat() / (Quarter - 1)) * HalfPi
                    val nx = cos(a)
                    val ny = sin(a)
                    val p = (q * Quarter + i) * 6
                    round[p] = cornerX + nx * rounded
                    round[p + 1] = cornerY + ny * rounded
                    round[p + 2] = nx
                    round[p + 3] = ny
                    round[p + 4] = nx
                    round[p + 5] = ny
                }
            }
            val first = max(-soft, -rounded * .99f)
            for (j in offsets.indices) {
                offsets[j] = butterMix(first, soft, j.toFloat() / (offsets.size - 1))
            }
            rings(shape, shadow, shadowColours, offsets, round, castX, castY) { d, _, _ ->
                butterColour(0f, 0f, 0f, butterShaded(d, soft) * strength)
            }
            shadow.copyInto(core, 0, 0, ButterColumns * 2)
            shadowColours.copyInto(coreColours, 0, 0, ButterColumns)
            var x = 0f
            var y = 0f
            for (i in 0 until ButterColumns) {
                x += shadow[i * 2]
                y += shadow[i * 2 + 1]
            }
            core[ButterColumns * 2] = x / ButterColumns
            core[ButterColumns * 2 + 1] = y / ButterColumns
            coreColours[ButterColumns] = shadowColours[0]
        }

        onPanShows = onPan > .01f
        if (onPanShows) {
            rings(shape, contact, contactColours, Contact, shape.outline, 0f, 0f) { d, x, y ->
                val near = exp(-max(d, 0f) / 3.2f) * .62f * onPan * on * alpha
                val under = butterBox(x - castX, y - castY, hw, hd, corner)
                val already = butterShaded(under, soft) * strength
                butterColour(0f, 0f, 0f, max(0f, (near - already) / (1 - already)))
            }
            rings(shape, glow, glowColours, Offsets, shape.outline, 0f, 0f) { d, _, _ ->
                val light =
                    if (d >= 40) 0f
                    else {
                        exp(-max(d - 2, 0f) / 15) * onPan * (1 - thin) * .13f * alpha
                    }
                butterColour(.95f, .55f, .13f, light)
            }
        }
    }

    private inline fun rings(
        shape: ButterShape,
        positions: FloatArray,
        colours: IntArray,
        at: FloatArray,
        outline: FloatArray,
        shiftX: Float,
        shiftY: Float,
        colour: (d: Float, x: Float, y: Float) -> Int,
    ) {
        val least = -min(shape.hw, shape.hd) * .98f
        val left = shape.cx + shape.slide
        val cy = shape.cy
        val cosTh = shape.cosTh
        for (j in at.indices) {
            val d = at[j]
            val out = max(d, least)
            for (i in 0 until ButterColumns) {
                val k = j * ButterColumns + i
                val x = outline[i * 6] + outline[i * 6 + 4] * out + shiftX
                val y = outline[i * 6 + 1] + outline[i * 6 + 5] * out + shiftY
                positions[k * 2] = left + x
                positions[k * 2 + 1] = cy - y * cosTh
                colours[k] = colour(d, x, y)
            }
        }
    }

    companion object {
        val Rings = butterGrid(ButterColumns, Offsets.size)
        val Fan =
            ShortArray(ButterColumns * 3) {
                val i = it / 3
                when (it % 3) {
                    0 -> i
                    1 -> (i + 1) % ButterColumns
                    else -> ButterColumns
                }.toShort()
            }
    }
}
