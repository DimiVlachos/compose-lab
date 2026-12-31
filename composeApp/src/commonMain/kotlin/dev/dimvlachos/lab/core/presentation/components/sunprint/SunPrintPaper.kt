package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader

internal class SunPrintPaperPainter(private val shader: PixelShader, noise: NoiseTile) {
    private val tile: ImageBitmap = imageBitmapOf(noise.pixels, NoiseSize + 2, NoiseSize + 2)
    private var given: LightMaps? = null
    private val stops = FloatArray(6)
    private val zones = FloatArray(PaperLook.Zones * 4)

    init {
        shader.set("noise", tile)
    }

    fun DrawScope.paper(look: PaperLook, maps: LightMaps) {
        if (given !== maps) {
            given = maps
            shader.set("lightA", maps.lightAImage)
            shader.set("lightB", maps.lightBImage)
            shader.set("print", maps.printImage)
            maps.zones.copyInto(zones)
            shader.set("zones", zones)
        }
        stopWeights(look.sun, stops)
        shader.set("size", look.width, look.height)
        shader.set("sun", look.sun)
        shader.set("lit", look.lit)
        shader.set("stopsA", stops[0], stops[1], stops[2])
        shader.set("stopsB", stops[3], stops[4], stops[5])
        shader.set("lay", look.lay)
        shader.set("awake", if (look.awake) 1f else 0f)
        shader.set("front", look.front)
        shader.set("dry", look.dry)
        shader.set("card", look.card)
        shader.set("dark", if (look.dark) 1f else 0f)
        shader.set("time", look.time)
        shader.set("sunX", look.sunX)
        shader.set("sunOn", look.sunOn)
        shader.set("moving", if (look.moving) 1f else 0f)
        shader.set("cover", look.covers)
        drawRect(
            ShaderBrush(shader.shader()),
            topLeft = Offset(-PaperMargin, -PaperMargin),
            size = Size(look.width + 2 * PaperMargin, look.height + 2 * PaperMargin),
        )
    }
}
