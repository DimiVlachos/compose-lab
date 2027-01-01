package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.SamplingMode

internal actual fun butterTile(image: ImageBitmap): Shader =
    Image.makeFromBitmap(image.asSkiaBitmap())
        .makeShader(FilterTileMode.REPEAT, FilterTileMode.REPEAT, SamplingMode.LINEAR)
        .asComposeShader()
