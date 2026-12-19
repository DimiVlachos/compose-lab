package dev.dimvlachos.lab.core.presentation.components.smoke

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint

// The platform canvas takes a count, so a batch's array can be longer than what is in it.
internal actual fun drawPointBatch(canvas: Canvas, points: FloatArray, count: Int, paint: Paint) {
    canvas.nativeCanvas.drawPoints(points, 0, count * 2, paint.nativePaint)
}

// The row's sampled drawing is done with once its pixels are read: its memory goes back at once.
internal actual fun releaseBitmap(bitmap: ImageBitmap) {
    bitmap.asAndroidBitmap().recycle()
}
