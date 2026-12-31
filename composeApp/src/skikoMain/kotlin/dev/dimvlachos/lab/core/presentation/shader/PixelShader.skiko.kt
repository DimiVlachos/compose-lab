package dev.dimvlachos.lab.core.presentation.shader

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import co.touchlab.kermit.Logger
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode

internal actual fun compilePixelShader(source: String): PixelShader? =
    try {
        SkslPixelShader(RuntimeShaderBuilder(RuntimeEffect.makeForShader(source)))
    } catch (e: RuntimeException) {
        Logger.withTag("PixelShader").w(e) { "A shader didn't compile" }
        null
    }

private class SkslPixelShader(private val builder: RuntimeShaderBuilder) : PixelShader {
    override fun set(name: String, x: Float) = builder.uniform(name, x)

    override fun set(name: String, x: Float, y: Float) = builder.uniform(name, x, y)

    override fun set(name: String, x: Float, y: Float, z: Float) = builder.uniform(name, x, y, z)

    override fun set(name: String, x: Float, y: Float, z: Float, w: Float) =
        builder.uniform(name, x, y, z, w)

    override fun set(name: String, values: FloatArray) = builder.uniform(name, values)

    // Never cached by the bitmap's identity: the image shader holds a copy of its pixels.
    override fun set(name: String, image: ImageBitmap, smooth: Boolean) =
        builder.child(
            name,
            image
                .asSkiaBitmap()
                .makeShader(
                    FilterTileMode.CLAMP,
                    FilterTileMode.CLAMP,
                    if (smooth) SamplingMode.LINEAR else SamplingMode.DEFAULT,
                    null,
                ),
        )

    override fun shader(): Shader = builder.makeShader().asComposeShader()
}
