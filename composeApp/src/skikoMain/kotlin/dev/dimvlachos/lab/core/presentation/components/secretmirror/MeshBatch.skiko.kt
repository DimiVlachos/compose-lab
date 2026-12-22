package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.skiaCanvas
import kotlin.math.roundToInt
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.VertexMode

internal actual class MeshBatch
actual constructor(
    texture: MeshTexture,
    through: MeshTexture?,
    adds: Boolean,
) {
    private val paint =
        Paint().apply {
            shader =
                if (through == null) texture.shader()
                else Shader.makeBlend(BlendMode.DST_IN, texture.shader(), through.shader())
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

private fun MeshTexture.shader(): Shader =
    image
        .asSkiaBitmap()
        .makeShader(
            FilterTileMode.CLAMP,
            if (repeatsDown) FilterTileMode.REPEAT else FilterTileMode.CLAMP,
            SamplingMode.LINEAR,
            Matrix33(
                1f / perUnitX,
                0f,
                -moveX / perUnitX,
                0f,
                1f / perUnitY,
                -moveY / perUnitY,
                0f,
                0f,
                1f,
            ),
        )
