package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

private const val Width = 320
private const val Height = 560

// Every ink as bright as it can be, so that any sum that can pass 1 does.
private val White =
    Color.White.let {
        LeafVeinsColors(
            paper = it,
            edge = it,
            glow = it,
            text = it,
            soft = it,
            accent = it,
            rule = it,
            leafLight = it,
            leafDeep = it,
            leafGold = it,
            tint = it,
            vein = it,
            skeleton = it,
            skeletonGold = it,
            label = it,
            highlight = it,
            pill = it,
            onPill = it,
        )
    }

// How far the strongest of red, green and blue passes alpha in the premultiplied pixels, which is
// what Android would cut off a shader's colour.
private fun excess(draw: (Canvas) -> Unit): Int {
    val image = ImageBitmap(Width, Height)
    draw(Canvas(image))
    val bytes =
        assertNotNull(
            image
                .asSkiaBitmap()
                .readPixels(
                    ImageInfo(Width, Height, ColorType.BGRA_8888, ColorAlphaType.PREMUL),
                    Width * 4,
                ),
        )
    var most = 0
    for (at in bytes.indices step 4) {
        val alpha = bytes[at + 3].toInt() and 255
        for (channel in 0..2) most = maxOf(most, (bytes[at + channel].toInt() and 255) - alpha)
    }
    return most
}

class LeafVeinsPremultipliedTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun noPartOfTheLeafIsBrighterThanItsAlpha() {
        val shape = leafShapes(listOf(LeafSize(Width.toFloat(), Height.toFloat()))).single()
        val bake = bakeLeaf(shape, shaders = false)
        val atlas =
            LeafAtlas(shape.page, 1f).apply {
                raster()
                finish()
            }
        val textMask = paintLeafTextMask(shape, bake.box, atlas)
        val painters =
            listOf(
                "shader" to
                    LeafVeinsPainter(
                        shape,
                        bakeLeaf(shape),
                        atlas,
                        textMask,
                        assertNotNull(compilePixelShader(LeafVeinsShaderSource)),
                        density = 1f,
                    ),
                "simple" to
                    LeafVeinsPainter(shape, bake, atlas, textMask, shader = null, density = 1f),
            )
        val sap = FloatArray(LeafSections).also { it[3] = .4f }
        for ((version, painter) in painters) {
            for ((theme, colours) in
                listOf(
                    "light" to LeafVeinsColors.Light,
                    "dark" to LeafVeinsColors.Dark,
                    "white" to White,
                )) {
                for (p in listOf(.3f, .6f, .7f, .78f, 1f)) {
                    for (read in listOf(.5f, 1f)) {
                        painter.pose(
                            LeafFrame(p, sap, -1, FloatArray(LeafSections) { read }, scroll = 0f),
                            colours,
                            dark = theme == "dark",
                        )
                        val layers =
                            listOf<Pair<String, (Canvas) -> Unit>>(
                                "shadow" to painter::drawShadow,
                                "blade" to painter::drawBlade,
                                "veins" to painter::drawVeins,
                                "text" to
                                    {
                                        painter.drawText(it, Width.toFloat(), Height.toFloat())
                                    },
                            )
                        for ((layer, draw) in layers) {
                            val over = excess(draw)
                            assertTrue(
                                over == 0,
                                "the $version $layer passes alpha by $over at p $p, $theme, " +
                                    "read $read",
                            )
                        }
                    }
                }
            }
        }
    }
}
