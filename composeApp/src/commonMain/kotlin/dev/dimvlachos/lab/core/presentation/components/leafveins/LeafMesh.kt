package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint

// Without a shader the paint has to be opaque white, as the vertex colours multiply it.
internal expect fun drawLeafMesh(
    canvas: Canvas,
    positions: FloatArray,
    texCoords: FloatArray?,
    colours: IntArray,
    vertices: Int,
    indices: ShortArray,
    corners: Int,
    paint: Paint,
)
