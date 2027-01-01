package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.TileMode

// Android's shader follows the paint's filtering, which Compose turns on.
internal actual fun repeatingShader(tile: ImageBitmap): Shader =
    ImageShader(tile, TileMode.Repeated, TileMode.Repeated)
