package dev.dimvlachos.lab.core.presentation.shader

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import co.touchlab.kermit.Logger

internal actual fun compilePixelShader(source: String): PixelShader? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return try {
        AgslPixelShader(RuntimeShader(source))
    } catch (e: RuntimeException) {
        Logger.withTag("PixelShader").w(e) { "A shader didn't compile" }
        null
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslPixelShader(private val runtime: RuntimeShader) : PixelShader {
    private val copies = HashMap<String, StillCopy>()

    override fun set(name: String, x: Float) = runtime.setFloatUniform(name, x)

    override fun set(name: String, x: Float, y: Float) = runtime.setFloatUniform(name, x, y)

    override fun set(name: String, x: Float, y: Float, z: Float) =
        runtime.setFloatUniform(name, x, y, z)

    override fun set(name: String, x: Float, y: Float, z: Float, w: Float) =
        runtime.setFloatUniform(name, x, y, z, w)

    override fun set(name: String, values: FloatArray) = runtime.setFloatUniform(name, values)

    override fun set(name: String, image: ImageBitmap, smooth: Boolean) {
        val bitmap = still(name, image.asAndroidBitmap())
        val input = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        input.filterMode =
            if (smooth) BitmapShader.FILTER_MODE_LINEAR else BitmapShader.FILTER_MODE_NEAREST
        // Unlike setInputShader, leaves the colours unconverted, as data maps need.
        runtime.setInputBuffer(name, input)
    }

    override fun shader(): Shader = runtime

    // The render thread reads the pixels later, when a mutable bitmap may have new ones.
    private fun still(name: String, bitmap: Bitmap): Bitmap {
        if (!bitmap.isMutable) return bitmap
        val last = copies[name]
        if (last?.source === bitmap && last.generation == bitmap.generationId) return last.copy
        val copy = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
        copies[name] = StillCopy(bitmap, bitmap.generationId, copy)
        return copy
    }
}

private class StillCopy(val source: Bitmap, val generation: Int, val copy: Bitmap)
