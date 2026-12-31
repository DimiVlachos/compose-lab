package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

private const val Scale = 3
private const val Width = 427 * Scale
private const val Height = 601 * Scale

private val Tall = tallGhostLayout(427f, 601f)
private val Theta = phiOf(1f) / 2

// How far a point of the glass's plane lies outside its outline, open at the hinge.
private fun outside(x: Float, down: Float): Float {
    val across = abs(x - Tall.width / 2) - Tall.glassHalfWidth(Theta) + 14
    val below = down - Tall.glassDepth(Theta) + 14
    return hypot(max(across, 0f), max(below, 0f)) + min(max(across, below), 0f) - 14
}

private fun alphas(mesh: Vertices): IntArray {
    val image = ImageBitmap(Width, Height)
    val size = Size(Width.toFloat(), Height.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
        scale(Scale.toFloat(), pivot = Offset.Zero) {
            val paint = Paint().also { it.color = Color.White }
            drawIntoCanvas { it.drawVertices(mesh, BlendMode.Modulate, paint) }
        }
    }
    val pixels = IntArray(Width * Height).also { image.readPixels(it) }
    return IntArray(pixels.size) { pixels[it] ushr 24 }
}

// Every pixel is full well inside the band and empty well outside it, so there is no seam, fold
// or spill. [within] is above zero inside the band, in dp of the glass's plane.
private fun assertFills(mesh: Vertices, full: Int, within: (x: Float, down: Float) -> Float) {
    val alpha = alphas(mesh)
    var inside = 0
    // Below the streaks of the sides' long quads' tops, down to under the glass.
    for (py in Height / 2 until Height) {
        for (px in 0 until Width) {
            val at = Tall.hinge((px + .5f) / Scale, (py + .5f) / Scale, Theta) ?: continue
            val depth = within(at.x, at.down)
            val here = alpha[py * Width + px]
            if (depth > .7f) {
                inside++
                assertTrue(abs(here - full) <= 3, "$here in the band at $px, $py")
            } else if (depth < -.7f) {
                assertTrue(here == 0, "$here outside the band at $px, $py")
            } else {
                assertTrue(here <= full + 3, "$here on the band's edge at $px, $py")
            }
        }
    }
    assertTrue(inside > 3000, "a band of $inside pixels")
}

class PeppersGhostGlassEdgeTest {
    init {
        registerComposeGraphics()
    }

    private val edges = GlassEdges(Tall, Theta, light = 0f, pixel = 1f / Scale)

    @Test
    fun theThicknessFillsWhatLiesUnderTheOutline() {
        val drop = 8 * sin(Theta)
        assertFills(edges.slab, full = (.86f * 255).toInt()) { x, down ->
            min(outside(x, down), -outside(x, down - drop))
        }
    }

    @Test
    fun theGroundEdgeRunsInsideTheOutline() {
        assertFills(edges.line, full = 255) { x, down ->
            val out = outside(x, down)
            min(-.95f - out, out + 3.45f)
        }
    }

    // More edges, and a phone builds a mask for the clip on every frame.
    @Test
    fun theClipHasEightEdgesAlongTheOutline() {
        val points = clipOutline(Tall, Theta)
        assertTrue(points.size <= 8, "${points.size} edges")
        for (i in 0 until points.lastIndex) {
            for (point in listOf(points[i], (points[i] + points[i + 1]) / 2f)) {
                val out = outside(point.x, point.y)
                assertTrue(abs(out) <= .4f, "$out from the outline at $point")
            }
        }
    }
}
