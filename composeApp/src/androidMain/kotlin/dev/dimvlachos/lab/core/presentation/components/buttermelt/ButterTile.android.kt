package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.TileMode

internal actual fun butterTile(image: ImageBitmap): Shader =
    ImageShader(image, TileMode.Repeated, TileMode.Repeated)
