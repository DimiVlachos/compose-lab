package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap

// The bitmap pixel a vertex looks at is its texture coordinate times perUnit, plus move.
internal class MeshTexture(
    val image: ImageBitmap,
    val perUnitX: Float,
    val perUnitY: Float,
    val moveX: Float,
    val moveY: Float,
    val repeatsDown: Boolean = false,
)

// Compose's own drawVertices takes boxed points, and on Skia its image shader samples the nearest
// pixel, so both halves go to the platform. through's alpha is multiplied into the texture. With
// adds the texture is laid on as light.
internal expect class MeshBatch(
    texture: MeshTexture,
    through: MeshTexture?,
    adds: Boolean = false,
) {
    fun draw(
        canvas: Canvas,
        positions: FloatArray,
        texCoords: FloatArray,
        indices: ShortArray,
        alpha: Float = 1f,
    )
}

// A unit of the texture coordinates is perUnit bitmap pixels, and their 0 lies origin pixels in
// from the top left.
internal fun MeshBatch(image: ImageBitmap, perUnit: Float, origin: Float): MeshBatch =
    MeshBatch(MeshTexture(image, perUnit, perUnit, origin, origin), through = null)
