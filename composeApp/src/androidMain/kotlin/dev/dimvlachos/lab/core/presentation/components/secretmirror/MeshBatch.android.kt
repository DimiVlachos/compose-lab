package dev.dimvlachos.lab.core.presentation.components.secretmirror

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas

internal actual class MeshBatch
actual constructor(
    image: ImageBitmap,
    perUnit: Float,
    origin: Float,
) {
    private val paint =
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader =
                BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    .apply {
                        setLocalMatrix(
                            Matrix().apply {
                                setScale(1f / perUnit, 1f / perUnit)
                                preTranslate(-origin, -origin)
                            },
                        )
                    }
        }

    actual fun draw(
        canvas: Canvas,
        positions: FloatArray,
        texCoords: FloatArray,
        indices: ShortArray,
    ) {
        // The vertex count is of the values in the array, two a vertex.
        canvas.nativeCanvas.drawVertices(
            android.graphics.Canvas.VertexMode.TRIANGLES,
            positions.size,
            positions,
            0,
            texCoords,
            0,
            null,
            0,
            indices,
            0,
            indices.size,
            paint,
        )
    }
}
