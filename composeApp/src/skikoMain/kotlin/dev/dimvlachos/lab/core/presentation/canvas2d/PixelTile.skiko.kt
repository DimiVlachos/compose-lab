package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.ImageBitmap

internal actual class PixelTile actual constructor(actual val width: Int, actual val height: Int) {
    actual val pixels = IntArray(width * height)

    // A new frozen image each time: Skia copies a changeable bitmap every time it is drawn, and a
    // tile is drawn far more often than it is repainted.
    actual fun commit(): ImageBitmap = imageBitmapOf(pixels, width, height)
}
