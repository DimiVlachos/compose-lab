package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.graphics.asSkiaBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

internal fun skiaPng(picture: SharedPicture): ByteArray {
    val bitmap = imageBitmapOf(picture.pixels, picture.width, picture.height).asSkiaBitmap()
    val image = Image.makeFromBitmap(bitmap)
    try {
        val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("No PNG")
        return data.bytes
    } finally {
        image.close()
        bitmap.close()
    }
}
