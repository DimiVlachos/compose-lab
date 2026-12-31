package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import kotlin.math.max
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

// Android caps a shader's colour at its alpha and Skia doesn't, so no picture drawn here shows it.
class PunchedCalendarPremultipliedTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val stage = Small
    private var drawing = ""

    private val over = mutableMapOf<String, Int>()

    private inner class Named(private val name: String, private val real: PixelShader) :
        PixelShader by real {
        override fun shader(): Shader {
            drawing = name
            return real.shader()
        }
    }

    // Each shader's rectangle is drawn once more on a clear surface, and read back as stored.
    private inner class Alone(private val real: Canvas, private val theme: String) :
        Canvas by real {
        override fun drawRect(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            paint: Paint,
        ) {
            if (paint.shader != null) {
                val clear = ImageBitmap(SurfaceWidth, SurfaceHeight)
                Canvas(clear).drawRect(left, top, right, bottom, paint)
                val info =
                    ImageInfo(
                        SurfaceWidth,
                        SurfaceHeight,
                        ColorType.BGRA_8888,
                        ColorAlphaType.PREMUL,
                    )
                val bytes = clear.asSkiaBitmap().readPixels(info, SurfaceWidth * 4, 0, 0)!!
                var worst = 0
                for (i in bytes.indices step 4) {
                    val alpha = bytes[i + 3].toInt() and 255
                    for (channel in 0..2) {
                        worst = max(worst, (bytes[i + channel].toInt() and 255) - alpha)
                    }
                }
                val name = "$drawing $theme"
                over[name] = max(over[name] ?: 0, worst)
            }
            real.drawRect(left, top, right, bottom, paint)
        }
    }

    @Test
    fun noShaderReturnsAColourAboveItsAlpha() = withPrint { measurer, fonts ->
        val painter =
            LitPainter(
                Named("lamp", compilePixelShader(PaneShader)!!),
                Named("sheet", compilePixelShader(SheetShader)!!),
                Named("glow", compilePixelShader(GlowShader)!!),
            )
        val ink = bakePageInk(stage, 1f, measurer, fonts, PrintedWords)
        val art = PageArt(ink, 1f, bakeTool(1f), bakeDotSheet())
        for (colors in listOf(PunchedCalendarColors.Light, PunchedCalendarColors.Dark)) {
            val theme = if (colors.dark) "dark" else "light"
            for (set in listOf(FoldSet.Weekly, FoldSet.TwoWeeksSecond)) {
                for (f in listOf(0f, .35f, .5f, .8f, 1f)) {
                    val scene = pose(stage, f, set)
                    scene.lamp = 1f
                    scene.ringDrawn = 1f
                    scene.ironed = .8f
                    for (week in 0 until January2027.Weeks) scene.punchOpen(stage, week, Tuesday)
                    val surface = Canvas(ImageBitmap(SurfaceWidth, SurfaceHeight))
                    CanvasDrawScope().draw(
                        Density(1f),
                        LayoutDirection.Ltr,
                        Alone(surface, theme),
                        Size(SurfaceWidth.toFloat(), SurfaceHeight.toFloat()),
                    ) {
                        with(painter) { draw(stage, scene, art, colors, 1f) }
                    }
                }
            }
        }
        assertEquals(6, over.size, "every shader in both themes: $over")
        assertEquals(emptyMap(), over.filterValues { it > 0 })
    }
}
