package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader

// Blends between the image's pixels when it is scaled, as `drawImage` does: Compose's own
// `ImageShader` takes the nearest pixel on Skia. Make it once an image is done.
internal expect fun smoothImageShader(image: ImageBitmap): Shader
