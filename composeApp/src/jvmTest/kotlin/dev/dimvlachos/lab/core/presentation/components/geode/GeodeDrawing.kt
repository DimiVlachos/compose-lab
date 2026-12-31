package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.test.assertNotNull
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

// The prototype's means were taken at 1.5 px for one of its units.
internal const val Dpr = 1.5f
internal const val Wide = 641
internal const val Tall = 1266

// Premultiplied ARGB, as the surface holds it, on a surface that starts clear.
internal fun rendered(draw: DrawScope.() -> Unit): IntArray {
    val image = ImageBitmap(Wide, Tall)
    CanvasDrawScope()
        .draw(
            Density(Dpr),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(Wide.toFloat(), Tall.toFloat()),
            draw,
        )
    val info = ImageInfo(Wide, Tall, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    val bytes = assertNotNull(image.asSkiaBitmap().readPixels(info, Wide * 4, 0, 0))
    return IntArray(Wide * Tall) {
        var pixel = 0
        for (b in 3 downTo 0) pixel = pixel shl 8 or (bytes[4 * it + b].toInt() and 255)
        pixel
    }
}

internal fun solid(
    red: Int,
    green: Int,
    blue: Int,
    width: Int = 1,
    height: Int = 1,
): ImageBitmap =
    imageBitmapOf(
        IntArray(width * height) { (255 shl 24) or (red shl 16) or (green shl 8) or blue },
        width,
        height,
    )

internal fun flatMaps(sand: ImageBitmap): GeodeMaps {
    val normal = solid(128, 128, 255)
    val height = solid(255, 255, 0)
    val agate = solid(230, 230, 230)
    val skin = solid(128, 128, 128)
    return GeodeMaps(
        normal,
        normal,
        height,
        height,
        solid(0, 0, 0),
        agate,
        agate,
        skin,
        skin,
        sand,
    )
}

internal fun photosOf(image: ImageBitmap) = GeodePhotos(image, image)
