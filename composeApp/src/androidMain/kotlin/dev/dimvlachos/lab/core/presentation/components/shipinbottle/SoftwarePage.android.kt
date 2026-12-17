package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun ImageBitmap.drawableInSoftware(): ImageBitmap {
    val bitmap = asAndroidBitmap()
    if (bitmap.config != Bitmap.Config.HARDWARE) return this
    return bitmap.copy(Bitmap.Config.ARGB_8888, false).asImageBitmap()
}
