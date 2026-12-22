package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.VertexMode

internal actual class MeshBatch
actual constructor(
    image: ImageBitmap,
    perUnit: Float,
    origin: Float,
) {
    private val paint =
        Paint().apply {
            val scale = 1f / perUnit
            shader =
                image
                    .asSkiaBitmap()
                    .makeShader(
                        FilterTileMode.CLAMP,
                        FilterTileMode.CLAMP,
                        SamplingMode.LINEAR,
                        Matrix33(
                            scale,
                            0f,
                            -origin * scale,
                            0f,
                            scale,
                            -origin * scale,
                            0f,
                            0f,
                            1f,
                        ),
                    )
        }

    actual fun draw(
        canvas: Canvas,
        positions: FloatArray,
        texCoords: FloatArray,
        indices: ShortArray,
    ) {
        canvas.skiaCanvas.drawVertices(
            VertexMode.TRIANGLES,
            positions,
            colors = null,
            texCoords = texCoords,
            indices = indices,
            blendMode = BlendMode.MODULATE,
            paint = paint,
        )
    }
}
