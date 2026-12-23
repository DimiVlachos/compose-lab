package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader

// Compose's ImageShader takes the nearest pixel on Skia, which steps the water's edges where the
// screen is denser than the art.
internal expect fun smoothShader(image: ImageBitmap): Shader
