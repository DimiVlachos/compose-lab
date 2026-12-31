package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaColorFilter
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.VertexMode

internal actual class SpritePen actual constructor(sprite: ImageBitmap, adds: Boolean) {
    private val paint =
        Paint().apply {
            shader =
                sprite
                    .asSkiaBitmap()
                    .makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR)
            if (adds) blendMode = BlendMode.PLUS
        }

    // Skia takes no count, and draws the empty triangles past the last quad as nothing.
    actual fun draw(
        canvas: Canvas,
        corners: FloatArray,
        inSprite: FloatArray,
        colors: IntArray,
        order: ShortArray,
        quads: Int,
        tint: ColorFilter?,
    ) {
        paint.colorFilter = tint?.asSkiaColorFilter()
        canvas.skiaCanvas.drawVertices(
            VertexMode.TRIANGLES,
            corners,
            colors,
            inSprite,
            order,
            BlendMode.MODULATE,
            paint,
        )
    }
}
