package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shader

// Android's shader follows the paint's filtering, which Compose turns on.
internal actual fun smoothImageShader(image: ImageBitmap): Shader = ImageShader(image)
