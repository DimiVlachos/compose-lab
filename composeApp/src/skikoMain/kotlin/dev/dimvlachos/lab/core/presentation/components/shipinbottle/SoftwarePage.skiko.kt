package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import androidx.compose.ui.graphics.ImageBitmap

// Skia's layer snapshots are raster bitmaps already.
internal actual fun ImageBitmap.drawableInSoftware(): ImageBitmap = this
