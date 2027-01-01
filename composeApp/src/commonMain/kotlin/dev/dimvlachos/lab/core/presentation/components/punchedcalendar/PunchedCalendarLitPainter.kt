package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin

internal class PageArt(
    val ink: ImageBitmap,
    val inkScale: Float,
    val tool: ImageBitmap,
    val dots: ImageBitmap,
)

private val NoInk: ImageBitmap by lazy { imageBitmapOf(intArrayOf(0xFF000000.toInt()), 1, 1) }

private const val Pi = PI.toFloat()
private const val Spread = 43f
private const val Samples = 8

@Composable
internal fun rememberLitPainter(): LitPainter? {
    val pane = rememberPixelShader(PaneShader)
    val sheet = rememberPixelShader(SheetShader)
    val glow = rememberPixelShader(GlowShader)
    return remember(pane, sheet, glow) {
        if (pane != null && sheet != null && glow != null) LitPainter(pane, sheet, glow) else null
    }
}

// Draws in dp; `pixel` is a screen pixel's size in dp.
internal class LitPainter(
    private val pane: PixelShader,
    private val sheet: PixelShader,
    private val glow: PixelShader,
) {
    private val at = Projected()
    private val marks = FloatArray(5)
    private val holes = FloatArray(January2027.Days * 4)
    private val lights = FloatArray(January2027.Cells * 4)
    private val beams = FloatArray(January2027.Cells * 4)

    fun DrawScope.draw(
        stage: CalendarStage,
        scene: PageScene,
        art: PageArt?,
        colors: PunchedCalendarColors,
        pixel: Float,
    ) {
        drawPane(stage, scene, colors)
        art?.let {
            drawDots(it.dots, scene.dots, false, stage.dotRadius, colors.paper, colors.dark)
        }
        setSheet(stage, scene, art, colors, pixel)
        for (i in scene.page.size - 1 downTo 0) drawPanel(stage, scene, scene.page[i], pixel)
        drawHeader(stage, pixel)
        if (scene.lights.count > 0) drawGlow(stage, scene, colors)
        art?.let {
            drawDots(it.dots, scene.dots, true, stage.dotRadius, colors.paper, colors.dark)
            drawTool(it.tool, scene)
        }
    }

    private fun PixelShader.setLamp(
        stage: CalendarStage,
        scene: PageScene,
        colors: PunchedCalendarColors,
    ) {
        set(
            "uLamp",
            stage.lampLeft,
            stage.lampTop,
            stage.lampRight - stage.lampLeft,
            stage.lampBottom - stage.lampTop,
        )
        set("uHot", scene.lamp)
        set("uDark", if (colors.dark) 1f else 0f)
        set("uNoise", PaperFibresImage, smooth = true)
    }

    // The screen y of a panel's bottom edge.
    private fun foot(stage: CalendarStage, panel: FoldPanel): Float {
        stage.project(stage.cx, panel.y + panel.dy, panel.z + panel.dz, panel.peek, at)
        return at.y
    }

    private fun DrawScope.drawPane(
        stage: CalendarStage,
        scene: PageScene,
        colors: PunchedCalendarColors,
    ) {
        val page = scene.page
        val under = max(foot(stage, page[page.size - 1]), foot(stage, page[page.size - 2]))
        pane.setLamp(stage, scene, colors)
        pane.color("uBack", colors.background)
        pane.set("uLedge", stage.ledge - 3)
        pane.set(
            "uShade",
            under,
            .12f + .16f * smooth(0f, .5f, scene.f),
            5 + 13 * smooth(0f, .6f, scene.f),
        )
        drawRect(
            ShaderBrush(pane.shader()),
            Offset(stage.lampLeft - Spread, stage.lampTop - Spread),
            Size(
                stage.lampRight - stage.lampLeft + 2 * Spread,
                stage.lampBottom - stage.lampTop + 2 * Spread,
            ),
        )
    }

    private fun setSheet(
        stage: CalendarStage,
        scene: PageScene,
        art: PageArt?,
        colors: PunchedCalendarColors,
        pixel: Float,
    ) {
        sheet.setLamp(stage, scene, colors)
        sheet.set("uPage", stage.pageLeft, stage.y0, stage.pageWidth, stage.week)
        sheet.set("uCam", stage.cx, stage.cy, CameraDistance, pixel)
        sheet.set("uInk", art?.ink ?: NoInk, smooth = true)
        sheet.set("uInkAt", art?.inkScale ?: 1f, stage.header)
        sheet.set("uPrintShown", if (art == null) 0f else scene.printShown)
        sheet.color("uPaper", colors.paper)
        sheet.color("uPrint", colors.print)
        sheet.color("uFaint", colors.faint)
        sheet.color("uRed", colors.red)
        sheet.set("uPhi", Pi * scene.f)
        sheet.set("uStacked", smooth(.82f, 1f, scene.f))
        sheet.set("uCrease", scene.ironed)
        scene.marks.copyInto(marks)
        sheet.set("uMarks", marks)
        sheet.set("uPress", scene.toolX, scene.toolY, 21f, scene.toolShown * scene.toolDown)
        sheet.set("uRub", scene.rubX, scene.rubShown)
        val ring = stage.dateRing(scene.ringWeek, scene.ringDay)
        sheet.set("uRing", ring.x, ring.y, ring.radius, scene.ringDrawn)
    }

    private fun PixelShader.color(name: String, color: Color) =
        set(name, color.red, color.green, color.blue)

    private fun setStrip(stage: CalendarStage, scene: PageScene, week: Int) {
        for (day in 0 until January2027.Days) {
            val hole = scene.holes[CalendarCell(week, day).index]
            holes[day * 4] = hole?.v ?: 0f
            holes[day * 4 + 1] = hole?.open ?: 0f
            holes[day * 4 + 2] = hole?.fill ?: 0f
            holes[day * 4 + 3] = hole?.seam ?: 0f
        }
        sheet.set("uCells", stage.cellWidth, stage.holeRadius, week.toFloat())
        sheet.set("uHole", holes)
    }

    private fun DrawScope.drawPanel(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        pixel: Float,
    ) {
        val sinA = sin(panel.angle)
        val cosA = cos(panel.angle)

        fun edge(t: Float): Float {
            val bent = panel.bow * 4 * t * (1 - t)
            stage.project(
                stage.cx,
                panel.y + panel.dy * t - sinA * bent,
                panel.z + panel.dz * t + cosA * bent,
                panel.peek,
                at,
            )
            return at.y
        }

        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        var nearest = Float.MAX_VALUE
        for (i in 0..Samples) {
            val y = edge(i / Samples.toFloat())
            top = min(top, y)
            bottom = max(bottom, y)
            nearest = min(nearest, at.w)
        }
        top = floor((top - 2 * pixel) / pixel) * pixel
        bottom = ceil((bottom + 2 * pixel) / pixel) * pixel
        val left = stage.cx + (stage.pageLeft - stage.cx) / nearest - 2 * pixel
        val right = stage.cx + (stage.pageLeft + stage.pageWidth - stage.cx) / nearest + 2 * pixel

        val u = if (panel.foldIndex > 1 && panel.foldIndex % 2 == 0) panel.index - 2 else -1
        if (u >= 0) {
            val above = scene.page[u]
            sheet.set(
                "uOcc",
                foot(stage, above),
                max(0f, panel.z + panel.dz * .3f - above.z - above.dz) * smooth(.4f, .55f, scene.f),
            )
        } else {
            sheet.set("uOcc", 0f, 0f)
        }
        sheet.set("uAt", panel.y, panel.z, panel.dy, panel.dz)
        sheet.set("uLean", sinA, cosA, panel.peek, panel.bow)
        sheet.set("uSpan", panel.from, panel.to, panel.foldIndex.toFloat(), panel.length)
        sheet.set("uAngle", panel.angle)
        sheet.set("uHeader", 0f)

        // A strip to each week, as a shader takes only one week's holes at a time.
        val first = floor(panel.from).toInt()
        val weeks = ceil(panel.to).toInt() - first
        val downward = edge(1f) >= edge(0f)
        var from = top
        for (strip in 0 until weeks) {
            val week = if (downward) first + strip else first + weeks - 1 - strip
            val to =
                if (strip == weeks - 1) bottom
                else {
                    val row = if (downward) week + 1 else week
                    val y = edge((row - panel.from) / (panel.to - panel.from))
                    (round(y / pixel) * pixel).coerceIn(from, bottom)
                }
            if (to > from) {
                setStrip(stage, scene, week)
                drawRect(
                    ShaderBrush(sheet.shader()),
                    Offset(left, from),
                    Size(right - left, to - from),
                )
            }
            from = to
        }
    }

    private fun DrawScope.drawHeader(stage: CalendarStage, pixel: Float) {
        sheet.set("uAt", stage.top, 0f, stage.header, 0f)
        sheet.set("uLean", 0f, 1f, 0f, 0f)
        sheet.set("uSpan", 0f, 0f, -1f, stage.header)
        sheet.set("uAngle", 0f)
        sheet.set("uHeader", 1f)
        sheet.set("uOcc", 0f, 0f)
        drawRect(
            ShaderBrush(sheet.shader()),
            Offset(stage.pageLeft - pixel, stage.top - pixel),
            Size(stage.pageWidth + 2 * pixel, stage.header + 2 * pixel),
        )
    }

    private fun DrawScope.drawGlow(
        stage: CalendarStage,
        scene: PageScene,
        colors: PunchedCalendarColors,
    ) {
        val count = scene.lights.count
        val reach = stage.week * (1.5f + 1.3f * sin(Pi * scene.f))
        for (i in 0 until count) {
            val light = scene.lights[i]
            lights[i * 4] = light.x
            lights[i * 4 + 1] = light.y
            lights[i * 4 + 2] = light.radius
            lights[i * 4 + 3] = light.strength
            beams[i * 4] = light.dx
            beams[i * 4 + 1] = light.dy
            beams[i * 4 + 2] = reach
            beams[i * 4 + 3] = .35f + .65f * light.squash
        }
        glow.set("uLight", lights)
        glow.set("uBeam", beams)
        glow.set("uCount", count.toFloat())
        glow.set("uDark", if (colors.dark) 1f else 0f)
        // The sine of π is a hair under zero as a float, and a power of that is not a number.
        glow.set("uGain", .22f + 1.25f * max(0f, sin(Pi * scene.f)).pow(.8f))
        glow.set("uCalm", .55f + .45f * scene.lamp)
        glow.set("uLow", stage.ledge)
        val corner = Offset(stage.lampLeft - Spread, stage.top - 40)
        val area = Size(stage.lampRight - stage.lampLeft + 2 * Spread, stage.ledge - stage.top + 90)
        glow.set("uOver", 0f)
        drawRect(ShaderBrush(glow.shader()), corner, area)
        // Only in the dark is the light ever brighter than its alpha.
        if (colors.dark) {
            glow.set("uOver", 1f)
            drawRect(ShaderBrush(glow.shader()), corner, area, blendMode = BlendMode.Plus)
        }
    }
}
