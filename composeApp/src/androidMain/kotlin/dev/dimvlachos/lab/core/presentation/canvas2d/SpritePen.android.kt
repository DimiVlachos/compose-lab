package dev.dimvlachos.lab.core.presentation.canvas2d

import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.nativeCanvas

internal actual class SpritePen actual constructor(sprite: ImageBitmap, adds: Boolean) {
    private val paint =
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader =
                BitmapShader(
                    sprite.asAndroidBitmap(),
                    Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP,
                )
            if (adds) blendMode = BlendMode.PLUS
        }

    actual fun draw(
        canvas: Canvas,
        corners: FloatArray,
        inSprite: FloatArray,
        colors: IntArray,
        order: ShortArray,
        quads: Int,
        tint: ColorFilter?,
    ) {
        paint.colorFilter = tint?.asAndroidColorFilter()
        canvas.nativeCanvas.drawVertices(
            android.graphics.Canvas.VertexMode.TRIANGLES,
            quads * CornersPerQuad * 2,
            corners,
            0,
            inSprite,
            0,
            colors,
            0,
            order,
            0,
            quads * IndicesPerQuad,
            paint,
        )
    }
}
