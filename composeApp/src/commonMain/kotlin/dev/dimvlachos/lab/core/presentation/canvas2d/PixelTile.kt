package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.ImageBitmap

// For something drawn every frame but repainted only now and then. Draw what commit returns: it may
// or may not be the bitmap returned before.
internal expect class PixelTile(width: Int, height: Int) {
    val width: Int
    val height: Int
    val pixels: IntArray

    fun commit(): ImageBitmap
}
