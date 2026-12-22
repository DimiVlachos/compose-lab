package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap

// Compose's own drawVertices takes boxed points, and on Skia its image shader samples the nearest
// pixel, so both halves go to the platform. A unit of the texture coordinates is perUnit bitmap
// pixels, and their 0 lies origin pixels in from the top left.
internal expect class MeshBatch(image: ImageBitmap, perUnit: Float, origin: Float) {
    fun draw(canvas: Canvas, positions: FloatArray, texCoords: FloatArray, indices: ShortArray)
}
