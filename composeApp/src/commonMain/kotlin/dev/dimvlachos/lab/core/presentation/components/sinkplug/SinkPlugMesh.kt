package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.graphics.Canvas
import dev.dimvlachos.lab.core.presentation.canvas2d.CornersPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.IndicesPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// The rings of the water's body and of its edge, as depths inside the water's edge, inmost first.
internal val WaterRings = floatArrayOf(11f, 5f, .8f, 0f)
internal val EdgeRings = floatArrayOf(4f, 2f, .6f, 0f)

internal class SinkPlugMesh(private val depths: FloatArray, private val holed: Boolean = true) {
    private val rays = ShoreRays
    val rings = depths.size + if (holed) 2 else 0
    val quads = rays * (rings - 1)

    // The pen reads four corners to the quad, however few are shared.
    val corners = FloatArray(quads * CornersPerQuad * 2)
    val inSprite = FloatArray(corners.size)
    val colors = IntArray(quads * CornersPerQuad)
    private val order = ShortArray(quads * IndicesPerQuad)
    private val depth = FloatArray(rays * rings)
    private val open = FloatArray(rays * rings)

    init {
        var at = 0
        for (ray in 0 until rays) {
            val next = (ray + 1) % rays
            for (ring in 0 until rings - 1) {
                val a = ray * rings + ring
                val b = next * rings + ring
                order[at++] = a.toShort()
                order[at++] = (a + 1).toShort()
                order[at++] = (b + 1).toShort()
                order[at++] = a.toShort()
                order[at++] = (b + 1).toShort()
                order[at++] = b.toShort()
            }
        }
    }

    fun lay(geometry: SinkPlugGeometry, shore: SinkPlugShore, level: Float, whirl: Float) {
        val running = max(whirl, 0f)
        val closed = 5.6f * running - (1f - running) * 3f
        val from = closed - 1.2f
        val to = closed + .6f
        val inset = waterInset(level)
        for (ray in 0 until rays) {
            val edge = shore.radius(ray)
            val hole = if (holed) min(max(to, 0f), edge) else 0f
            val dx = shore.cosine(ray)
            val dy = shore.sine(ray)
            for (ring in 0 until rings) {
                val vertex = ray * rings + ring
                var nominal = depths[0]
                val radius: Float
                if (holed && ring < 2) {
                    radius = if (ring == 0) min(max(from, 0f), hole) else hole
                    place(vertex, geometry.drainX + dx * radius, geometry.drainY + dy * radius)
                } else {
                    nominal = depths[ring - (rings - depths.size)]
                    // In from the edge towards the drain, then inside the rim drawn in as far: a
                    // step along a ray that grazes the rim is hardly a step away from it.
                    val back = max(edge - nominal, hole)
                    var x = geometry.drainX + dx * back
                    var y = geometry.drainY + dy * back
                    if (edge > 0f && nominal > 0f) {
                        val by = inset + nominal
                        val corner = max(BasinCorner - by, 0f)
                        val cx = x.coerceIn(by + corner, geometry.width - by - corner)
                        val cy = y.coerceIn(by + corner, BasinHeight - by - corner)
                        val off = hypot(x - cx, y - cy)
                        if (off > corner) {
                            x = cx + (x - cx) * corner / off
                            y = cy + (y - cy) * corner / off
                        }
                    }
                    // Drawn in, a ragged edge can put a point behind the last ray's, and the
                    // fold would add the light there twice.
                    if (ray > 0 && nominal > 0f && behind(vertex - rings, x, y, geometry)) {
                        x = corners[(vertex - rings) * 2]
                        y = corners[(vertex - rings) * 2 + 1]
                    }
                    radius = hypot(x - geometry.drainX, y - geometry.drainY)
                    place(vertex, x, y)
                }
                depth[vertex] = min(nominal, edge - radius)
                open[vertex] = if (holed) smooth(from, to, radius) else 1f
            }
        }
    }

    // Whether the place lies anticlockwise of [vertex], seen from the drain.
    private fun behind(vertex: Int, x: Float, y: Float, geometry: SinkPlugGeometry): Boolean =
        (corners[vertex * 2] - geometry.drainX) * (y - geometry.drainY) <
            (corners[vertex * 2 + 1] - geometry.drainY) * (x - geometry.drainX)

    private fun place(vertex: Int, x: Float, y: Float) {
        corners[vertex * 2] = x
        corners[vertex * 2 + 1] = y
    }

    inline fun tint(colorAt: (ring: Int, depth: Float) -> Int) {
        for (vertex in 0 until vertices) {
            val color = colorAt(vertex % rings, depthAt(vertex))
            val alpha = ((color ushr 24) * openAt(vertex) + .5f).toInt()
            colors[vertex] = (alpha shl 24) or (color and 0xFFFFFF)
        }
    }

    // Lays a picture on the mesh: its pixel for a place in the field is the place moved by [x] and
    // [y] dp, [scale] pixels to the dp.
    fun lie(x: Float, y: Float, scale: Float) {
        for (vertex in 0 until vertices) {
            inSprite[vertex * 2] = (corners[vertex * 2] + x) * scale
            inSprite[vertex * 2 + 1] = (corners[vertex * 2 + 1] + y) * scale
        }
    }

    fun draw(canvas: Canvas, pen: SpritePen) {
        pen.draw(canvas, corners, inSprite, colors, order, quads, null)
    }

    val vertices
        get() = rays * rings

    fun depthAt(vertex: Int): Float = depth[vertex]

    fun openAt(vertex: Int): Float = open[vertex]
}
