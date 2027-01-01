@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.soapdrop

import kotlin.jvm.JvmField
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal const val WaterCell = 4f
private const val Border = 2
private const val WaveTick = 1f / 120f
private const val Stillness = .004f
private const val SteepestSlope = .7f

internal class SoapWater(private val width: Float, private val height: Float) {
    @JvmField val columns = ceil(width / WaterCell).toInt() + 2 * Border
    @JvmField val rows = ceil(height / WaterCell).toInt() + 2 * Border
    val heights = FloatArray(columns * rows)
    private val speeds = FloatArray(columns * rows)
    @JvmField val slopesX = FloatArray(columns * rows)
    @JvmField val slopesY = FloatArray(columns * rows)
    private var pending = 0f

    var moving = false
        private set

    fun splat(x: Float, y: Float, radius: Float, amount: Float) {
        if (x < -40f || y < -40f || x > width + 40f || y > height + 40f) return
        val centreX = x / WaterCell + 1.5f
        val centreY = y / WaterCell + 1.5f
        val cells = radius / WaterCell
        val spread = ceil(cells * 2f).toInt()
        val scale = 1f / (cells * cells)
        val top = max(1, floor(centreY).toInt() - spread)
        val bottom = min(rows - 2, ceil(centreY).toInt() + spread)
        val left = max(1, floor(centreX).toInt() - spread)
        val right = min(columns - 2, ceil(centreX).toInt() + spread)
        for (row in top..bottom) {
            for (column in left..right) {
                val dx = column - centreX
                val dy = row - centreY
                val distance = (dx * dx + dy * dy) * scale
                if (distance < 4f) heights[row * columns + column] += amount * exp(-distance * 1.6f)
            }
        }
        moving = true
    }

    // [after] is the time the caller's frame has still to add. Slopes are only looked at once the
    // frame is over, so they are worked out at its last tick alone.
    fun advance(seconds: Float, hidden: Boolean, after: Float = 0f) {
        if (!moving) return
        pending += seconds
        var ticked = false
        // The slack keeps the count of ticks the same however the time is cut into frames.
        while (pending >= WaveTick - 1e-5f) {
            pending -= WaveTick
            if (tick(if (hidden) .945f else .968f) < Stillness) {
                calm()
                return
            }
            ticked = true
        }
        if (ticked && pending + after < WaveTick - 1e-5f) slope()
    }

    fun calm() {
        heights.fill(0f)
        speeds.fill(0f)
        slopesX.fill(0f)
        slopesY.fill(0f)
        pending = 0f
        moving = false
    }

    // Inline: on some phones a small function in a hot loop stays interpreted all process long.
    inline fun slopeX(x: Float, y: Float) = sample(slopesX, x, y)

    inline fun slopeY(x: Float, y: Float) = sample(slopesY, x, y)

    private fun tick(damping: Float): Float {
        for (row in 1 until rows - 1) {
            var k = row * columns + 1
            for (column in 1 until columns - 1) {
                val around =
                    heights[k - 1] + heights[k + 1] + heights[k - columns] + heights[k + columns]
                speeds[k] = (speeds[k] + .3f * (around - 4f * heights[k])) * damping
                k++
            }
        }
        var highest = 0f
        for (k in heights.indices) {
            heights[k] = (heights[k] + speeds[k]) * .994f
            highest = max(highest, abs(heights[k]))
        }
        return highest
    }

    private fun slope() {
        for (row in 1 until rows - 1) {
            var k = row * columns + 1
            for (column in 1 until columns - 1) {
                slopesX[k] =
                    ((heights[k + 1] - heights[k - 1]) * .5f).coerceIn(
                        -SteepestSlope,
                        SteepestSlope,
                    )
                slopesY[k] =
                    ((heights[k + columns] - heights[k - columns]) * .5f).coerceIn(
                        -SteepestSlope,
                        SteepestSlope,
                    )
                k++
            }
        }
    }

    inline fun sample(values: FloatArray, x: Float, y: Float): Float {
        val gridX = (x / WaterCell + 1.5f).coerceIn(0f, columns - 1.01f)
        val gridY = (y / WaterCell + 1.5f).coerceIn(0f, rows - 1.01f)
        val column = gridX.toInt()
        val row = gridY.toInt()
        val u = gridX - column
        val v = gridY - row
        val k = row * columns + column
        val top = values[k] + (values[k + 1] - values[k]) * u
        val bottom = values[k + columns] + (values[k + columns + 1] - values[k + columns]) * u
        return top + (bottom - top) * v
    }
}
