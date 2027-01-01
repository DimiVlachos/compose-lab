package dev.dimvlachos.lab.core.presentation.components.sinkplug

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The range of each packed value: a byte of 128 is 0, 255 is the range and 1 its negative.
internal const val SlopeRange = .5f
internal const val CurveRange = .64f

private const val Cell = 2f
private const val Flat = 0xFF808080.toInt()

internal class SinkPlugWaves(width: Float) {
    val columns = max(4, (width / Cell).roundToInt())
    val rows = (BasinHeight / Cell).roundToInt()

    private val height = FloatArray(columns * rows)
    private val velocity = FloatArray(columns * rows)
    private val solid = BooleanArray(columns * rows)

    var active = false
        private set

    init {
        for (y in 0 until rows) {
            for (x in 0 until columns) {
                val a = abs((x + .5f) * Cell - width / 2f) - width / 2f + BasinCorner
                val b = abs((y + .5f) * Cell - BasinHeight / 2f) - BasinHeight / 2f + BasinCorner
                val outside = min(max(a, b), 0f) + hypot(max(a, 0f), max(b, 0f)) - BasinCorner
                val rim = x == 0 || y == 0 || x == columns - 1 || y == rows - 1
                solid[y * columns + x] = rim || outside > -7f
            }
        }
    }

    fun poke(x: Float, y: Float, radius: Float, amount: Float) {
        val cx = x / Cell - .5f
        val cy = y / Cell - .5f
        val reach = ceil(radius).toInt()
        for (row in max(1, floor(cy - reach).toInt())..min(rows - 2, floor(cy + reach).toInt())) {
            val from = max(1, floor(cx - reach).toInt())
            val to = min(columns - 2, floor(cx + reach).toInt())
            for (column in from..to) {
                val i = row * columns + column
                if (solid[i]) continue
                val dx = column - cx
                val dy = row - cy
                velocity[i] += amount * exp(-(dx * dx + dy * dy) / (radius * radius * .3f))
            }
        }
        active = true
    }

    fun step() {
        if (!active) return
        var most = 0f
        for (i in height.indices) {
            if (solid[i]) continue
            val here = height[i]
            val around =
                at(i - 1, here) + at(i + 1, here) + at(i - columns, here) + at(i + columns, here)
            velocity[i] = (velocity[i] + .17f * (around - 4f * here) - here * .0012f) * .984f
        }
        for (i in height.indices) {
            height[i] += velocity[i]
            most = max(most, abs(height[i]))
        }
        if (most <= .006f) still()
    }

    fun still() {
        height.fill(0f)
        velocity.fill(0f)
        active = false
    }

    fun heightAt(x: Float, y: Float): Float = height[nearest(x, y)]

    fun slopeAt(x: Float, y: Float): Float {
        val i = nearest(x, y)
        return (height[i + 1] - height[i - 1]) / 4f
    }

    // An opaque map for the shader: the two slopes in red and green, the curvature in blue.
    fun pack(into: IntArray) {
        for (i in height.indices) {
            if (solid[i]) {
                into[i] = Flat
                continue
            }
            val here = height[i]
            val left = at(i - 1, here)
            val right = at(i + 1, here)
            val up = at(i - columns, here)
            val down = at(i + columns, here)
            val red = packed((right - left) / 4f, SlopeRange)
            val green = packed((down - up) / 4f, SlopeRange)
            val blue = packed(-(left + right + up + down - 4f * here) / 2f, CurveRange)
            into[i] = (255 shl 24) or (red shl 16) or (green shl 8) or blue
        }
    }

    private fun packed(value: Float, range: Float): Int =
        (128f + value / range * 127f).roundToInt().coerceIn(1, 255)

    private fun at(i: Int, otherwise: Float): Float = if (solid[i]) otherwise else height[i]

    private fun nearest(x: Float, y: Float): Int {
        val row = (y / Cell).roundToInt().coerceIn(1, rows - 2)
        val column = (x / Cell).roundToInt().coerceIn(1, columns - 2)
        return row * columns + column
    }
}
