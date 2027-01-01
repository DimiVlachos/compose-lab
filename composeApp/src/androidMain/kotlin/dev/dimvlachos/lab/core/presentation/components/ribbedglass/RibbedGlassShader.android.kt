package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import co.touchlab.kermit.Logger

internal actual fun compileRibbedGlass(): RibbedGlass? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return try {
        AgslRibbedGlass(RuntimeShader(RibbedGlassSource))
    } catch (e: RuntimeException) {
        Logger.withTag("PixelShader").w(e) { "The ribbed glass didn't compile" }
        null
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslRibbedGlass(private val shader: RuntimeShader) : RibbedGlass {
    override fun effect(pane: GlassPane, look: GlassLook): RenderEffect {
        uniformsOf(pane, look) { name, values -> shader.setFloatUniform(name, values) }
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
            .asComposeRenderEffect()
    }
}
