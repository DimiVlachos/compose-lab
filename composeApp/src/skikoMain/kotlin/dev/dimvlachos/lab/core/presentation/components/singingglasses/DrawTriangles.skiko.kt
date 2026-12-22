package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.skiaPaint
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.VertexMode

// Skia's call has no counts, so what lies past them in the arrays is cut off first.
internal actual fun drawTriangles(
    canvas: Canvas,
    positions: FloatArray,
    texCoords: FloatArray?,
    colours: IntArray,
    vertices: Int,
    indices: ShortArray,
    corners: Int,
    paint: Paint,
) {
    canvas.skiaCanvas.drawVertices(
        VertexMode.TRIANGLES,
        positions.first(vertices * 2),
        colours.first(vertices),
        texCoords?.first(vertices * 2),
        indices.first(corners),
        BlendMode.MODULATE,
        paint.skiaPaint,
    )
}

private fun FloatArray.first(count: Int) = if (size == count) this else copyOf(count)

private fun IntArray.first(count: Int) = if (size == count) this else copyOf(count)

private fun ShortArray.first(count: Int) = if (size == count) this else copyOf(count)
