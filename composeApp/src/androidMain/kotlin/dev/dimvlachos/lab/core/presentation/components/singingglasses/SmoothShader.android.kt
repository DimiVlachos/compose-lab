package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.TileMode

internal actual fun smoothShader(image: ImageBitmap): Shader =
    ImageShader(image, TileMode.Clamp, TileMode.Clamp)
