package dev.dimvlachos.lab.core.presentation.shader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader

/**
 * A shader written in the common subset of AGSL and SkSL. Set, take [shader], draw, then set again,
 * and never keep a [Shader] across a [set]: Android has one live shader and reads its values as it
 * draws, while Skia copies them in [shader]. Android can't draw it into an [ImageBitmap]: its
 * software canvases throw.
 *
 * Set an image again after its pixels change (`commit()`). It arrives premultiplied, so a data map
 * must be opaque. Freeze one that won't change again, or Skia copies it each time it is set. Smooth
 * reads at a translucent image's edges differ between Android and Skia: give clear pixels their
 * neighbour's colour.
 */
internal interface PixelShader {
    fun set(name: String, x: Float)

    fun set(name: String, x: Float, y: Float)

    fun set(name: String, x: Float, y: Float, z: Float)

    fun set(name: String, x: Float, y: Float, z: Float, w: Float)

    fun set(name: String, values: FloatArray)

    fun set(name: String, image: ImageBitmap, smooth: Boolean = true)

    fun shader(): Shader
}

/** Null where shaders can't run (Android before 13) or [source] doesn't compile. */
internal expect fun compilePixelShader(source: String): PixelShader?

/**
 * False turns shaders off. The JVM draws them on the CPU, so whole-flow UI tests and demo tours
 * provide false, and tests with shaders on draw a few frames on a small surface.
 */
internal val LocalPixelShaders = staticCompositionLocalOf { true }

@Composable
internal fun rememberPixelShader(source: String): PixelShader? {
    val enabled = LocalPixelShaders.current
    return remember(source, enabled) { if (enabled) compilePixelShader(source) else null }
}
