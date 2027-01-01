package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader

// A picture that repeats, sampled smoothly: Compose's ImageShader takes the nearest pixel on Skia.
internal expect fun butterTile(image: ImageBitmap): Shader
