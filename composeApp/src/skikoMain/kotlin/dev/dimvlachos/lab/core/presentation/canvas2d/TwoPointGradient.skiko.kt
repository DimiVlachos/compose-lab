package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient

internal actual fun twoPointConicalShader(
    x0: Float,
    y0: Float,
    r0: Float,
    x1: Float,
    y1: Float,
    r1: Float,
    colors: List<Color>,
    offsets: List<Float>,
): Shader =
    org.jetbrains.skia.Shader.makeTwoPointConicalGradient(
            x0,
            y0,
            r0,
            x1,
            y1,
            r1,
            Gradient(
                Gradient.Colors(
                    Array(colors.size) { Color4f(colors[it].toArgb()) },
                    offsets.toFloatArray(),
                    FilterTileMode.CLAMP,
                ),
                Gradient.Interpolation(),
            ),
        )
        .asComposeShader()
