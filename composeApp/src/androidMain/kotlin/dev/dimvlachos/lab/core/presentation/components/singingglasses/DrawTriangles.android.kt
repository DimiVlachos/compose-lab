package dev.dimvlachos.lab.core.presentation.components.singingglasses

import android.graphics.Canvas.VertexMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint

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
    // The platform's count is of coordinates, two to a vertex.
    canvas.nativeCanvas.drawVertices(
        VertexMode.TRIANGLES,
        vertices * 2,
        positions,
        0,
        texCoords,
        0,
        colours,
        0,
        indices,
        0,
        corners,
        paint.nativePaint,
    )
}
