package dev.dimvlachos.lab.core.presentation.components.bedsheet

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val Cell = 8f

// Cells past the stage on every side, so that no end of the grid is ever seen.
private const val Margin = 5

private const val MostCells = 160
private const val SubRows = 4

private const val Soft = 14.3f
private const val High = 69f

// How dark the parts are. The prototype's blur keeps only .82 of what it blurs at each pass, and
// its shadow is as pale as that makes it.
private const val TightShare = .228f
private const val SoftShare = .108f
private const val HighShare = .189f

// Drawn on a still grid by the share of each place that is covered: however the cloth folds
// nothing is drawn twice.
internal class BedsheetShadow(private val cloth: BedsheetCloth) {
    private val cell = max(Cell, max(cloth.place.width, cloth.place.height) / MostCells)
    private val columns = ceil(cloth.place.width / cell).toInt() + 2 * Margin + 1
    private val rows = ceil(cloth.place.height / cell).toInt() + 2 * Margin + 1

    val vertices = columns * rows
    val positions = FloatArray(vertices * 2)
    val shade = FloatArray(vertices)
    val indices = ShortArray((columns - 1) * (rows - 1) * 6)

    var version = 0
        private set

    var drawn = 0
        private set

    private val castX = FloatArray(cloth.count)
    private val castY = FloatArray(cloth.count)
    private val height = FloatArray(cloth.count)
    private val cover = FloatArray(vertices)
    private val covered = FloatArray(vertices)
    private val spread = FloatArray(vertices)
    private val spreadHigh = FloatArray(vertices)
    private val between = FloatArray(vertices)

    private val kernel: FloatArray

    init {
        val sigma = Soft / cell
        val reach = ceil(2.2f * sigma).toInt()
        val weights =
            FloatArray(2 * reach + 1) {
                val off = (it - reach) / sigma
                exp(-off * off / 2f)
            }
        val sum = weights.sum()
        kernel = FloatArray(weights.size) { weights[it] / sum }
    }

    fun cast(density: Float) {
        for (i in 0 until cloth.count) {
            val h = max(0f, cloth.z[i] - cloth.fold[i])
            height[i] = h
            castX[i] = (cloth.x[i] + CastX * (h + 1.5f)) / cell + Margin + .5f
            castY[i] = (cloth.y[i] + CastY * (h + 1.5f)) / cell + Margin + .5f
        }
        cover.fill(0f)
        covered.fill(0f)
        val wide = cloth.columns
        for (r in 0 until cloth.rows - 1) {
            for (c in 0 until wide - 1) {
                val i = r * wide + c
                fill(i, i + 1, i + wide)
                fill(i + 1, i + wide + 1, i + wide)
            }
        }
        for (i in 0 until vertices) {
            if (cover[i] <= 1f) continue
            covered[i] /= cover[i]
            cover[i] = 1f
        }
        blur(cover, spread)
        blur(covered, spreadHigh)
        shade(density)
        version++
    }

    private fun fill(a: Int, b: Int, c: Int) {
        val ax = castX[a]
        val ay = castY[a]
        val bx = castX[b]
        val by = castY[b]
        val cx = castX[c]
        val cy = castY[c]
        val high = (height[a] + height[b] + height[c]) / 3f
        val first = max(0, ceil(min(ay, min(by, cy)) * SubRows - .5f).toInt())
        val last = min(rows * SubRows - 1, floor(max(ay, max(by, cy)) * SubRows - .5f).toInt())
        for (sub in first..last) {
            val y = (sub + .5f) / SubRows
            var from = Float.MAX_VALUE
            var to = -Float.MAX_VALUE
            // Half open, so that two triangles that share an edge never both miss or take it.
            if ((ay <= y) != (by <= y)) {
                val x = ax + (y - ay) * (bx - ax) / (by - ay)
                from = min(from, x)
                to = max(to, x)
            }
            if ((by <= y) != (cy <= y)) {
                val x = bx + (y - by) * (cx - bx) / (cy - by)
                from = min(from, x)
                to = max(to, x)
            }
            if ((cy <= y) != (ay <= y)) {
                val x = cx + (y - cy) * (ax - cx) / (ay - cy)
                from = min(from, x)
                to = max(to, x)
            }
            from = max(from, 0f)
            to = min(to, columns - .001f)
            if (to <= from) continue
            val row = sub / SubRows * columns
            for (column in from.toInt()..to.toInt()) {
                val share = (min(to, column + 1f) - max(from, column.toFloat())) / SubRows
                cover[row + column] += share
                covered[row + column] += share * high
            }
        }
    }

    private fun blur(from: FloatArray, to: FloatArray) {
        val reach = kernel.size / 2
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                var sum = 0f
                for (k in kernel.indices) {
                    sum += kernel[k] * from[r * columns + (c + k - reach).coerceIn(0, columns - 1)]
                }
                between[r * columns + c] = sum
            }
        }
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                var sum = 0f
                for (k in kernel.indices) {
                    sum += kernel[k] * between[(r + k - reach).coerceIn(0, rows - 1) * columns + c]
                }
                to[r * columns + c] = sum
            }
        }
    }

    private fun shade(density: Float) {
        for (i in 0 until vertices) {
            val soft = spread[i]
            val high = (spreadHigh[i] / max(soft, .02f) / High).coerceIn(0f, 1f)
            val low = TightShare * cover[i] + SoftShare * soft
            val dark = low + (HighShare * soft - low) * high
            shade[i] = if (dark < 1f / 255f) 0f else dark
            positions[2 * i] = (i % columns - Margin) * cell * density
            positions[2 * i + 1] = (i / columns - Margin) * cell * density
        }
        var k = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until columns - 1) {
                val i = r * columns + c
                val below = i + columns
                if (shade[i] + shade[i + 1] + shade[below] + shade[below + 1] == 0f) continue
                indices[k++] = i.toShort()
                indices[k++] = (i + 1).toShort()
                indices[k++] = (below + 1).toShort()
                indices[k++] = i.toShort()
                indices[k++] = (below + 1).toShort()
                indices[k++] = below.toShort()
            }
        }
        drawn = k
    }
}
