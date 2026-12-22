package dev.dimvlachos.lab.core.presentation.components.secretmirror

import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.ComposeShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt

internal actual class MeshBatch
actual constructor(
    texture: MeshTexture,
    through: MeshTexture?,
    adds: Boolean,
) {
    private val paint =
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader =
                if (through == null) texture.shader()
                else ComposeShader(texture.shader(), through.shader(), PorterDuff.Mode.DST_IN)
            if (adds) blendMode = BlendMode.PLUS
        }

    actual fun draw(
        canvas: Canvas,
        positions: FloatArray,
        texCoords: FloatArray,
        indices: ShortArray,
        alpha: Float,
    ) {
        paint.alpha = (alpha * 255f).roundToInt()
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

private fun MeshTexture.shader(): BitmapShader =
    BitmapShader(
            image.asAndroidBitmap(),
            Shader.TileMode.CLAMP,
            if (repeatsDown) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP,
        )
        .apply {
            setLocalMatrix(
                Matrix().apply {
                    setScale(1f / perUnitX, 1f / perUnitY)
                    preTranslate(-moveX, -moveY)
                },
            )
        }
