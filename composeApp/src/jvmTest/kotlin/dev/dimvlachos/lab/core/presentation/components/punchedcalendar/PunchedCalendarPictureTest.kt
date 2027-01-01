package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// Writes the shader page in the poses of the reference screenshots, to be compared by eye.
class PunchedCalendarPictureTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val stage = CalendarStage(427f, 816f)

    @Test
    fun theReferencePosesAreWritten() = withPrint { measurer, fonts ->
        val painter =
            LitPainter(
                compilePixelShader(PaneShader)!!,
                compilePixelShader(SheetShader)!!,
                compilePixelShader(GlowShader)!!,
            )
        val ink = bakePageInk(stage, 2f, measurer, fonts, PrintedWords)
        val art = PageArt(ink, 2f, bakeTool(2f), bakeDotSheet())
        val folder = File("build/punched-calendar").apply { mkdirs() }

        for (colors in listOf(PunchedCalendarColors.Light, PunchedCalendarColors.Dark)) {
            val theme = if (colors.dark) "dark" else "light"
            for ((name, scene) in scenes()) {
                val bitmap = ImageBitmap(854, 1688)
                CanvasDrawScope().draw(
                    Density(1f),
                    LayoutDirection.Ltr,
                    Canvas(bitmap),
                    Size(854f, 1688f),
                ) {
                    drawRect(colors.background)
                    drawContext.transform.scale(2f, 2f, Offset.Zero)
                    drawContext.transform.translate(0f, 28f)
                    with(painter) { draw(stage, scene, art, colors, .5f) }
                }
                val file = File(folder, "$name-$theme.png")
                assertTrue(ImageIO.write(bitmap.toAwtImage(), "png", file))
            }
        }
    }

    private fun scenes(): List<Pair<String, PageScene>> {
        fun scene(f: Float, punched: Boolean, set: FoldSet = FoldSet.Weekly): PageScene {
            val scene = pose(stage, f, set)
            scene.lamp = 1 - smooth(.05f, .95f, f)
            scene.ringDrawn = 1f
            if (punched) {
                for (week in 0 until January2027.Weeks) scene.punchOpen(stage, week, 2)
            }
            return scene
        }
        val rest = scene(0f, false)
        val half = scene(.5f, false)
        half.ironed = .8f
        val halfPunched = scene(.5f, true)
        halfPunched.ironed = .8f
        val lit = scene(0f, true)
        lit.ironed = .8f
        val stacked = scene(1f, false)
        val punched = scene(1f, true)
        for (week in 0 until January2027.Weeks) {
            val dot = PaperDot(week)
            dot.place = DotPlace.Tray
            dot.front = true
            dot.x = stage.colX(2) - 45 + week * 19f
            dot.y = stage.ledge - 4 - stage.dotRadius
            punched.dots += dot
        }
        val pressing = scene(1f, false)
        pressing.toolX = stage.colX(2)
        pressing.toolY = stage.toolY(FoldSet.Weekly, stage.y0 + stage.week / 2)
        pressing.toolShown = 1f
        pressing.toolDown = 1f
        return listOf(
            "rest" to rest,
            "half-folded" to half,
            "half-folded-punched" to halfPunched,
            "lit" to lit,
            "folded" to stacked,
            "punched" to punched,
            "pressing" to pressing,
        )
    }
}
