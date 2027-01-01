package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import co.touchlab.kermit.Logger
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private val ribbedEffect: RuntimeEffect? by lazy {
    try {
        RuntimeEffect.makeForShader(RibbedGlassSource)
    } catch (e: RuntimeException) {
        Logger.withTag("PixelShader").w(e) { "The ribbed glass didn't compile" }
        null
    }
}

internal actual fun compileRibbedGlass(): RibbedGlass? = ribbedEffect?.let {
    SkslRibbedGlass(RuntimeShaderBuilder(it))
}

private class SkslRibbedGlass(private val builder: RuntimeShaderBuilder) : RibbedGlass {
    override fun effect(pane: GlassPane, look: GlassLook): RenderEffect {
        uniformsOf(pane, look) { name, values -> builder.uniform(name, values) }
        return ImageFilter.makeRuntimeShader(builder, "content", null).asComposeRenderEffect()
    }
}
