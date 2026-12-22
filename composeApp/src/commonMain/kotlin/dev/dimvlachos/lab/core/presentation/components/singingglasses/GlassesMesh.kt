package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val OvalSteps = 64

// Closer together at the ends of a flat oval, where it turns most.
internal val OvalCos = FloatArray(OvalSteps) { cos(ovalAngle(it)) }
internal val OvalSin = FloatArray(OvalSteps) { sin(ovalAngle(it)) }

private fun ovalAngle(step: Int): Float {
    val a = step * TAU / OvalSteps
    return atan2(sqrt(GlassDepth) * sin(a), cos(a))
}

internal fun interface Tint {
    fun at(y: Float): Int
}

private class Plain : Tint {
    var argb = 0

    override fun at(y: Float): Int = argb
}

internal class FlowTint(private val top: Float, private val bottom: Float, colours: List<Color>) :
    Tint {
    private val stops = IntArray(colours.size) { colours[it].toArgb() }

    override fun at(y: Float): Int {
        val along = clamp01((y - top) / (bottom - top)) * (stops.size - 1)
        val k = min(along.toInt(), stops.size - 2)
        val t = along - k
        fun channel(shift: Int): Int {
            val a = (stops[k] ushr shift) and 255
            val b = (stops[k + 1] ushr shift) and 255
            return (a + (b - a) * t).roundToInt() shl shift
        }
        return channel(24) or channel(16) or channel(8) or channel(0)
    }
}

// Android's OpenGL renderer draws a path that changes at every frame into a mask in memory and
// uploads it each time. Triangles skip that, but have no anti-aliasing: here every edge is a strip
// a pixel wide over which the colour fades out.
internal class InkMesh {
    // The size of a screen pixel, in the units of the points.
    var pixel = 1f

    var positions = FloatArray(4096)
        private set

    var colours = IntArray(2048)
        private set

    var indices = ShortArray(12288)
        private set

    var vertices = 0
        private set

    var corners = 0
        private set

    private var points = 0
    private val xs = FloatArray(MaxPoints)
    private val ys = FloatArray(MaxPoints)
    private val nx = FloatArray(MaxPoints)
    private val ny = FloatArray(MaxPoints)
    private val half = FloatArray(MaxPoints)
    private val plain = Plain()

    fun point(x: Float, y: Float) {
        xs[points] = x
        ys[points] = y
        points++
    }

    fun point(x: Float, y: Float, nx: Float, ny: Float, half: Float) {
        this.nx[points] = nx
        this.ny[points] = ny
        this.half[points] = half
        point(x, y)
    }

    fun band(colour: Color) = band(plain.also { it.argb = colour.toArgb() })

    fun band(tint: Tint) {
        val last = points - 1
        for (k in 0..last) {
            if (k > 0) narrow(k, tint)
            val inner = if (k == 0) 1 else k - 1
            val dx = xs[inner] - xs[k]
            val dy = ys[inner] - ys[k]
            val d = hypot(dx, dy)
            // Half a pixel in and half a pixel out, so that a blunt end fades too.
            val step = if ((k == 0 || k == last) && half[k] > 0f) min(pixel / d, 1f) / 2 else 0f
            if (k == 0 && step > 0f) {
                across(xs[k] - dx * step, ys[k] - dy * step, nx[k], ny[k], half[k], tint, 0f)
            }
            across(xs[k] + dx * step, ys[k] + dy * step, nx[k], ny[k], half[k], tint)
            if (k > 0 || step > 0f) join(vertices - 8, vertices - 4)
            if (k == last && step > 0f) {
                across(xs[k] - dx * step, ys[k] - dy * step, nx[k], ny[k], half[k], tint, 0f)
                join(vertices - 8, vertices - 4)
            }
        }
        points = 0
    }

    // Where a band thins past a pixel, its fade changes from softening its edges to fainting it.
    private fun narrow(k: Int, tint: Tint) {
        val from = half[k - 1] - pixel / 2
        val to = half[k] - pixel / 2
        if (from * to >= 0) return
        val t = from / (from - to)
        across(
            lerp(xs[k - 1], xs[k], t),
            lerp(ys[k - 1], ys[k], t),
            lerp(nx[k - 1], nx[k], t),
            lerp(ny[k - 1], ny[k], t),
            pixel / 2,
            tint,
        )
        join(vertices - 8, vertices - 4)
    }

    // A band thinner than a pixel is as faint as the part of the pixel it covers.
    private fun across(
        x: Float,
        y: Float,
        nx: Float,
        ny: Float,
        half: Float,
        tint: Tint,
        solid: Float = min(1f, 2 * half / pixel),
    ) {
        val core = abs(half - pixel / 2)
        val edge = half + pixel / 2
        vertex(x - nx * edge, y - ny * edge, tint, 0f)
        vertex(x - nx * core, y - ny * core, tint, solid)
        vertex(x + nx * core, y + ny * core, tint, solid)
        vertex(x + nx * edge, y + ny * edge, tint, 0f)
    }

    fun line(width: Float, colour: Color) {
        mitres(closed = false)
        half.fill(width / 2, 0, points)
        band(colour)
    }

    // A line round the points of an oval about (0, 0), then moved to (x, y) and sheared. On its
    // inside it stops at the oval's long axis, or the two halves of a wide line would overlap. A
    // blunt ring has its first corner cut straight, the nearest to a path that is not closed there.
    fun ring(
        x: Float,
        y: Float,
        width: Float,
        colour: Color,
        flat: Float = GlassDepth,
        slope: Float = 0f,
        blunt: Boolean = false,
    ) {
        mitres(closed = true)
        plain.argb = colour.toArgb()
        val solid = min(1f, width / pixel)
        val core = abs(width - pixel) / 2
        val edge = (width + pixel) / 2
        val fade = min(width, pixel)
        val first = vertices
        fun at(px: Float, py: Float, strength: Float) {
            vertex(x + px, y + py + slope * px, plain, strength)
        }
        for (row in 0..points) {
            val k = row % points
            var ox = nx[k]
            var oy = ny[k]
            if (blunt && k == 0) {
                val a = if (row == 0) 0 else points - 1
                val b = if (row == 0) 1 else 0
                val d = hypot(xs[b] - xs[a], ys[b] - ys[a])
                ox = (ys[a] - ys[b]) / d
                oy = (xs[b] - xs[a]) / d
            }
            at(xs[k] - ox * edge, ys[k] - oy * edge, 0f)
            at(xs[k] - ox * core, ys[k] - oy * core, solid)
            val axis = flat * hypot(flat * xs[k], ys[k] / flat)
            val inner = min(core, axis)
            val innermost = min(edge, axis)
            at(xs[k] + nx[k] * inner, ys[k] + ny[k] * inner, solid)
            val faded = solid * clamp01((edge - axis) / fade)
            at(xs[k] + nx[k] * innermost, ys[k] + ny[k] * innermost, faded)
            if (row > 0) join(vertices - 8, vertices - 4)
        }
        if (blunt) {
            val last = vertices - 4
            triangle(first + 2, first + 1, last + 1)
            triangle(first + 1, first, last + 1)
            triangle(first, last, last + 1)
        }
        points = 0
    }

    fun oval(rx: Float, ry: Float) {
        for (k in 0 until OvalSteps) point(rx * OvalCos[k], ry * OvalSin[k])
    }

    fun disc(x: Float, y: Float, rx: Float, ry: Float, colour: Color) {
        plain.argb = colour.toArgb()
        val centre = vertices
        vertex(x, y, plain, 1f)
        for (k in 0 until OvalSteps step 2) {
            val c = OvalCos[k]
            val s = OvalSin[k]
            val d = hypot(ry * c, rx * s)
            val fx = ry * c / d * pixel / 2
            val fy = rx * s / d * pixel / 2
            val inner = vertices
            vertex(x + rx * c - fx, y + ry * s - fy, plain, 1f)
            vertex(x + rx * c + fx, y + ry * s + fy, plain, 0f)
            val next = if (k + 2 < OvalSteps) inner + 2 else centre + 1
            triangle(centre, inner, next)
            triangle(inner, inner + 1, next)
            triangle(inner + 1, next + 1, next)
        }
    }

    // Offsets that keep a line's width round its corners, a unit long where it runs straight.
    private fun mitres(closed: Boolean) {
        for (k in 0 until points) {
            val before = if (k > 0) k - 1 else if (closed) points - 1 else 0
            val after = if (k < points - 1) k + 1 else if (closed) 0 else k
            var ax = ys[before] - ys[k]
            var ay = xs[k] - xs[before]
            var bx = ys[k] - ys[after]
            var by = xs[after] - xs[k]
            val a = hypot(ax, ay)
            val b = hypot(bx, by)
            if (a > 0) {
                ax /= a
                ay /= a
            }
            if (b > 0) {
                bx /= b
                by /= b
            }
            if (a == 0f) {
                ax = bx
                ay = by
            }
            if (b == 0f) {
                bx = ax
                by = ay
            }
            val turn = max(.25f, 1 + ax * bx + ay * by)
            nx[k] = (ax + bx) / turn
            ny[k] = (ay + by) / turn
        }
    }

    private fun join(a: Int, b: Int) {
        for (k in 0 until 3) {
            triangle(a + k, a + k + 1, b + k)
            triangle(a + k + 1, b + k + 1, b + k)
        }
    }

    private fun vertex(x: Float, y: Float, tint: Tint, strength: Float) {
        if (vertices == colours.size) {
            positions = positions.copyOf(positions.size * 2)
            colours = colours.copyOf(colours.size * 2)
        }
        positions[2 * vertices] = x
        positions[2 * vertices + 1] = y
        val argb = tint.at(y)
        val alpha = ((argb ushr 24) * strength).roundToInt()
        colours[vertices] = (argb and 0xFFFFFF) or (alpha shl 24)
        vertices++
    }

    private fun triangle(a: Int, b: Int, c: Int) {
        if (corners + 3 > indices.size) indices = indices.copyOf(indices.size * 2)
        indices[corners] = a.toShort()
        indices[corners + 1] = b.toShort()
        indices[corners + 2] = c.toShort()
        corners += 3
    }

    fun draw(canvas: Canvas, paint: Paint) {
        if (corners > 0) {
            drawTriangles(canvas, positions, null, colours, vertices, indices, corners, paint)
        }
        clear()
    }

    fun clear() {
        vertices = 0
        corners = 0
        points = 0
    }

    private companion object {
        const val MaxPoints = 65
    }
}

// The full glass from the front edge of its water down, the edge faded over a pixel.
internal class WaterMesh(private val columns: Int) {
    private val xs = FloatArray(columns)
    private val ys = FloatArray(columns)
    val positions = FloatArray(columns * 6)
    private val texCoords = FloatArray(columns * 6)
    private val colours = IntArray(columns * 3) { if (it % 3 == 0) 0x00FFFFFF else -1 }
    val indices = ShortArray((columns - 1) * 12)

    init {
        var at = 0
        for (k in 0 until columns - 1) {
            for (row in 0..1) {
                val a = 3 * k + row
                for (corner in intArrayOf(a, a + 1, a + 3, a + 1, a + 4, a + 3)) {
                    indices[at++] = corner.toShort()
                }
            }
        }
    }

    fun top(column: Int, x: Float, y: Float) {
        xs[column] = x
        ys[column] = y
    }

    // The columns stay upright, so that they never cross where the edge turns.
    fun shape(foot: Float, pixel: Float) {
        for (k in 0 until columns) {
            val a = max(0, k - 1)
            val b = min(columns - 1, k + 1)
            val steep = (ys[b] - ys[a]) / (xs[b] - xs[a])
            val fade = pixel / 2 * min(3f, sqrt(1 + steep * steep))
            for (row in 0..2) positions[6 * k + 2 * row] = xs[k]
            positions[6 * k + 1] = ys[k] - fade
            positions[6 * k + 3] = ys[k] + fade
            positions[6 * k + 5] = foot
        }
    }

    // The image's pixel (0, 0) is at (left, top), and a unit is so many of its pixels.
    fun draw(canvas: Canvas, paint: Paint, left: Float, top: Float, unitX: Float, unitY: Float) {
        for (k in 0 until columns * 3) {
            texCoords[2 * k] = (positions[2 * k] - left) * unitX
            texCoords[2 * k + 1] = (positions[2 * k + 1] - top) * unitY
        }
        drawTriangles(
            canvas,
            positions,
            texCoords,
            colours,
            columns * 3,
            indices,
            indices.size,
            paint,
        )
    }
}
