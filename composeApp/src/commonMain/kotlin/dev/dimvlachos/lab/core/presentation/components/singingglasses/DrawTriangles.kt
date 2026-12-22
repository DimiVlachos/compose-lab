package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint

// Compose's own Vertices takes boxed points and colours, too much garbage for every frame.
internal expect fun drawTriangles(
    canvas: Canvas,
    positions: FloatArray,
    texCoords: FloatArray?,
    colours: IntArray,
    vertices: Int,
    indices: ShortArray,
    corners: Int,
    paint: Paint,
)
