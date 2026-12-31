package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.ui.geometry.Rect
import kotlin.math.hypot

internal enum class GlassObject {
    PasserBy,
    Umbrella,
    TrashCan,
}

// Which object a change to the photo at u, v (0 to 1) belongs to: the passer-by and the umbrella
// share the upper part, the passer-by's legs and the can the lower one.
internal fun ownerOf(u: Float, v: Float): GlassObject {
    val high = v < .6185f && !(u < .25f && v > .6145f)
    return when {
        high -> if (u > .730f) GlassObject.PasserBy else GlassObject.Umbrella
        u > .5f && v < .75f -> GlassObject.PasserBy
        else -> GlassObject.TrashCan
    }
}

internal const val OutlinePoints = 110

// In the photo's own 0 to 1: points and outline are u, v, u, v, ..., the outline clockwise.
internal class ObjectShape(val box: Rect, val points: FloatArray, val outline: FloatArray)

// The shape of a figure from where it covers the photo, a quarter of its size each way.
internal fun shapeOf(mask: BooleanArray): ObjectShape {
    var left = 1f
    var top = 1f
    var right = 0f
    var bottom = 0f
    val points = mutableListOf<Float>()
    for (y in 0 until MaskHeight) {
        for (x in 0 until MaskWidth) {
            if (!mask[y * MaskWidth + x]) continue
            val u = (x + .5f) / MaskWidth
            val v = (y + .5f) / MaskHeight
            left = minOf(left, u)
            top = minOf(top, v)
            right = maxOf(right, u)
            bottom = maxOf(bottom, v)
            if ((x + y) % 2 == 0) {
                points += u
                points += v
            }
        }
    }
    return ObjectShape(
        Rect(left, top, right, bottom),
        points.toFloatArray(),
        resample(outlineOf(mask), OutlinePoints),
    )
}

// Follows the edge of the biggest piece of the mask, clockwise, and softens it twice.
private fun outlineOf(mask: BooleanArray): FloatArray {
    fun at(x: Int, y: Int) =
        x >= 0 && y >= 0 && x < MaskWidth && y < MaskHeight && mask[y * MaskWidth + x]
    val seen = BooleanArray(mask.size)
    val queue = IntArray(mask.size)
    var best = 0
    var startX = 0
    var startY = 0
    for (k in mask.indices) {
        if (!mask[k] || seen[k]) continue
        var head = 0
        var tail = 0
        queue[tail++] = k
        seen[k] = true
        while (head < tail) {
            val a = queue[head++]
            for (step in Steps) {
                val x = a % MaskWidth + step[0]
                val y = a / MaskWidth + step[1]
                if (at(x, y) && !seen[y * MaskWidth + x]) {
                    seen[y * MaskWidth + x] = true
                    queue[tail++] = y * MaskWidth + x
                }
            }
        }
        if (tail > best) {
            best = tail
            startX = k % MaskWidth
            startY = k / MaskWidth
        }
    }
    var traced = mutableListOf<Float>()
    var x = startX
    var y = startY
    var from = 6
    for (n in 0 until 4000) {
        traced += (x + .5f) / MaskWidth
        traced += (y + .5f) / MaskHeight
        val next =
            (0 until 8)
                .map { (from + it) % 8 }
                .firstOrNull { at(x + Steps[it][0], y + Steps[it][1]) } ?: break
        x += Steps[next][0]
        y += Steps[next][1]
        from = (next + 6) % 8
        if (x == startX && y == startY && n > 8) break
    }
    var out = traced.toFloatArray()
    repeat(2) {
        val old = out
        val size = old.size / 2
        out =
            FloatArray(old.size) { i ->
                val before = old[(i - 2 + old.size) % old.size]
                val after = old[(i + 2) % old.size]
                (before + 2 * old[i] + after) / 4
            }
    }
    return out
}

// Around the compass from east, clockwise on the screen.
private val Steps =
    arrayOf(
        intArrayOf(1, 0),
        intArrayOf(1, 1),
        intArrayOf(0, 1),
        intArrayOf(-1, 1),
        intArrayOf(-1, 0),
        intArrayOf(-1, -1),
        intArrayOf(0, -1),
        intArrayOf(1, -1),
    )

// How far apart two points of the photo are, in its height: the photo is three wide to four tall.
private fun distance(du: Float, dv: Float): Float = hypot(du * .75f, dv)

internal fun resample(line: FloatArray, count: Int): FloatArray {
    val size = line.size / 2
    val lengths = FloatArray(size + 1)
    for (i in 1..size) {
        val a = i % size
        val b = i - 1
        lengths[i] =
            lengths[i - 1] + distance(line[2 * a] - line[2 * b], line[2 * a + 1] - line[2 * b + 1])
    }
    val out = FloatArray(count * 2)
    var j = 1
    for (i in 0 until count) {
        val t = lengths[size] * i / count
        while (j < size && lengths[j] < t) j++
        val f = (t - lengths[j - 1]) / maxOf(1e-6f, lengths[j] - lengths[j - 1])
        val a = j - 1
        val b = j % size
        out[2 * i] = lerp(line[2 * a], line[2 * b], f)
        out[2 * i + 1] = lerp(line[2 * a + 1], line[2 * b + 1], f)
    }
    return out
}

// Positive when the line runs clockwise on the screen.
private fun area(line: FloatArray): Float {
    var sum = 0f
    val size = line.size / 2
    for (i in 0 until size) {
        val j = (i + 1) % size
        sum += line[2 * i] * line[2 * j + 1] - line[2 * j] * line[2 * i + 1]
    }
    return sum / 2
}

private fun inside(loop: FloatArray, u: Float, v: Float): Boolean {
    var result = false
    val size = loop.size / 2
    var j = size - 1
    for (i in 0 until size) {
        val x = loop[2 * i]
        val y = loop[2 * i + 1]
        val px = loop[2 * j]
        val py = loop[2 * j + 1]
        if ((y > v) != (py > v) && u < (px - x) * (v - y) / (py - y) + x) result = !result
        j = i
    }
    return result
}

// The loop counts as closed.
internal fun pick(loop: FloatArray, shapes: List<ObjectShape>, open: (Int) -> Boolean): Int? {
    var best: Int? = null
    var share = .5f
    shapes.forEachIndexed { i, shape ->
        if (!open(i)) return@forEachIndexed
        var inside = 0
        val count = shape.points.size / 2
        for (p in 0 until count) {
            if (inside(loop, shape.points[2 * p], shape.points[2 * p + 1])) inside++
        }
        val part = inside.toFloat() / maxOf(1, count)
        if (part >= share) {
            share = part
            best = i
        }
    }
    return best
}

internal fun hit(u: Float, v: Float, shapes: List<ObjectShape>): Int? {
    var best: Int? = null
    var nearest = .032f
    shapes.forEachIndexed { i, shape ->
        for (p in 0 until shape.points.size / 2) {
            val d = distance(shape.points[2 * p] - u, shape.points[2 * p + 1] - v)
            if (d < nearest) {
                nearest = d
                best = i
            }
        }
    }
    return best
}

internal class GlassMorph(
    val from: FloatArray,
    val to: FloatArray,
    val seconds: Float,
    val miss: Boolean,
) {
    var progress = 0f
}

// Onto the object's outline, turned to start at the point nearest the circle's own start.
internal fun morphOnto(loop: FloatArray, outline: FloatArray): GlassMorph {
    val from = clockwise(loop)
    var turn = 0
    var shortest = Float.MAX_VALUE
    for (k in 0 until OutlinePoints step 2) {
        var sum = 0f
        for (i in 0 until OutlinePoints step 5) {
            val j = (i + k) % OutlinePoints
            sum += distance(from[2 * i] - outline[2 * j], from[2 * i + 1] - outline[2 * j + 1])
        }
        if (sum < shortest) {
            shortest = sum
            turn = k
        }
    }
    val to = FloatArray(OutlinePoints * 2) { outline[(it + 2 * turn) % (OutlinePoints * 2)] }
    return GlassMorph(from, to, .75f, miss = false)
}

// A circle around nothing shrinks to a little over half its size as it fades.
internal fun morphAway(loop: FloatArray): GlassMorph {
    val from = clockwise(loop)
    var u = 0f
    var v = 0f
    for (i in 0 until OutlinePoints) {
        u += from[2 * i] / OutlinePoints
        v += from[2 * i + 1] / OutlinePoints
    }
    val to = FloatArray(from.size) { lerp(if (it % 2 == 0) u else v, from[it], .55f) }
    return GlassMorph(from, to, .45f, miss = true)
}

private fun clockwise(loop: FloatArray): FloatArray {
    val size = loop.size / 2
    val three = if (size > 2) loop else FloatArray(6) { loop[it % loop.size] }
    val line = resample(three, OutlinePoints)
    if (area(line) >= 0) return line
    return FloatArray(line.size) { i ->
        val point = OutlinePoints - 1 - i / 2
        line[2 * point + i % 2]
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
