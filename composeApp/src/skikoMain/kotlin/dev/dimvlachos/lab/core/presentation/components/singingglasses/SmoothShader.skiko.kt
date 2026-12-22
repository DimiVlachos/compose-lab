package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.SamplingMode

internal actual fun smoothShader(image: ImageBitmap): Shader =
    Image.makeFromBitmap(image.asSkiaBitmap())
        .makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR)
        .asComposeShader()
