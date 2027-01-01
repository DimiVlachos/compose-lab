package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.SamplingMode

internal actual fun repeatingShader(tile: ImageBitmap): Shader =
    tile
        .asSkiaBitmap()
        .makeShader(FilterTileMode.REPEAT, FilterTileMode.REPEAT, SamplingMode.LINEAR, null)
        .asComposeShader()
