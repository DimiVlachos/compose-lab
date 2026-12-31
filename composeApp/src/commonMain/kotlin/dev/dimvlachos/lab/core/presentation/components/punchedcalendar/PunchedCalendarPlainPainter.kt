package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.components.perspective.Homography
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarFixedColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val Pi = PI.toFloat()
private const val Degrees = 180f / Pi
private const val Stops = 12

// Draws in dp; `pixel` is a screen pixel's size in dp.
internal class PlainPainter {
    private val at = Projected()
    private val plane = FloatArray(9)
    private val matrix = Matrix()
    private val quad = Path()
    private val holes = Path()

    fun DrawScope.draw(
        stage: CalendarStage,
        scene: PageScene,
        art: PlainArt?,
        colors: PunchedCalendarColors,
        pixel: Float,
    ) {
        drawLamp(stage, scene, art, colors)
        art?.let {
            drawDots(it.dots, scene.dots, false, stage.dotRadius, colors.paper, colors.dark)
        }
        for (i in scene.page.size - 1 downTo 0) {
            drawPanel(stage, scene, scene.page[i], art, colors, pixel)
        }
        drawHeader(stage, scene, art, colors)
        drawRing(stage, scene, colors)
        if (art == null) return
        drawLights(stage, scene, art, colors)
        drawDots(art.dots, scene.dots, true, stage.dotRadius, colors.paper, colors.dark)
        drawTool(art.tool, scene)
    }

    private fun screenY(stage: CalendarStage, panel: FoldPanel, t: Float): Float {
        stage.project(
            stage.cx,
            panel.y + panel.dy * t,
            panel.z + panel.dz * t,
            panel.peek,
            at,
        )
        return at.y
    }

    private fun DrawScope.drawLamp(
        stage: CalendarStage,
        scene: PageScene,
        art: PlainArt?,
        colors: PunchedCalendarColors,
    ) {
        val corner = Offset(stage.lampLeft - LampSpread, stage.lampTop - LampSpread)
        if (art == null) {
            drawRoundRect(
                if (colors.dark) PunchedCalendarFixedColors.boxDark
                else PunchedCalendarFixedColors.boxLight,
                Offset(stage.lampLeft, stage.lampTop),
                Size(stage.lampRight - stage.lampLeft, stage.lampBottom - stage.lampTop),
                CornerRadius(13f),
            )
            return
        }
        val lit = scene.lamp.coerceIn(0f, 1f)
        withTransform({ translate(corner.x, corner.y) }) {
            // Fully lit, the dim picture is hidden this far inside the box, clear of its corners.
            if (lit < 1) {
                drawImage(art.lampDim)
            } else {
                val inset = LampSpread + 5
                clipRect(
                    inset,
                    inset,
                    art.lampDim.width - inset,
                    art.lampDim.height - inset,
                    ClipOp.Difference,
                ) {
                    drawImage(art.lampDim)
                }
            }
            drawImage(art.lampLit, alpha = lit)
        }

        val page = scene.page
        val under =
            max(screenY(stage, page[page.size - 1], 1f), screenY(stage, page[page.size - 2], 1f))
        val reach = 5 + 13 * smooth(0f, .6f, scene.f)
        val strength = .12f + .16f * smooth(0f, .5f, scene.f)
        val top = under - 6
        val bottom = min(under + reach * 4, stage.lampBottom - 1)
        if (bottom <= top) return
        val brown = PunchedCalendarFixedColors.ledgeShade
        drawRect(
            Brush.verticalGradient(
                0f to brown.copy(alpha = strength * 1.3f),
                .25f to brown.copy(alpha = strength * .55f),
                1f to brown.copy(alpha = 0f),
                startY = top,
                endY = under + reach * 4,
            ),
            Offset(stage.pageLeft, top),
            Size(stage.pageWidth, bottom - top),
        )
    }

    // The four corners of the paper between two rows of [panel], given as shares of its length.
    private fun outline(stage: CalendarStage, panel: FoldPanel, from: Float, to: Float) {
        quad.rewind()
        fun corner(x: Float, t: Float, first: Boolean) {
            stage.project(
                x,
                panel.y + panel.dy * t,
                panel.z + panel.dz * t,
                panel.peek,
                at,
            )
            if (first) quad.moveTo(at.x, at.y) else quad.lineTo(at.x, at.y)
        }
        val right = stage.pageLeft + stage.pageWidth
        corner(stage.pageLeft, from, true)
        corner(right, from, false)
        corner(right, to, false)
        corner(stage.pageLeft, to, false)
        quad.close()
    }

    private fun reaches(stage: CalendarStage, panel: FoldPanel, hole: PunchedHole): Boolean {
        val reach = stage.holeRadius / stage.week
        val row = hole.cell.week + hole.v
        return row >= panel.from - reach && row <= panel.to + reach
    }

    // The holes that reach into [panel], as it sees them, so that one on a crease is whole.
    private fun findHoles(stage: CalendarStage, scene: PageScene, panel: FoldPanel) {
        holes.rewind()
        val flat = max(.05f, abs(cos(panel.angle)))
        for (hole in scene.holes) {
            if (hole == null || !reaches(stage, panel, hole)) continue
            val row = hole.cell.week + hole.v
            val t = (row - panel.from) / (panel.to - panel.from)
            screenY(stage, panel, t)
            val w = at.w
            val x = stage.cx + (stage.colX(hole.cell.day) - stage.cx) / w
            val radius = stage.holeRadius * hole.openness / w
            if (radius <= .3f) continue
            holes.addOval(Rect(x - radius, at.y - radius * flat, x + radius, at.y + radius * flat))
        }
    }

    private fun DrawScope.drawSlice(
        image: ImageBitmap,
        scale: Float,
        stage: CalendarStage,
        panel: FoldPanel,
        from: Float,
    ) {
        val rows = panel.to - panel.from
        val top =
            floor((stage.header + (panel.from + from * rows) * stage.week) * scale)
                .toInt()
                .coerceIn(0, image.height - 1)
        val bottom =
            ceil((stage.header + panel.to * stage.week) * scale)
                .toInt()
                .coerceIn(top + 1, image.height)
        // The slice's plane, from the pixels it was cut at, so rounding doesn't move the print.
        val first = (top / scale - stage.header) / stage.week
        val start = (first - panel.from) / rows
        val step = 1 / (scale * panel.length)
        Homography.of(
            stage.pageLeft,
            panel.y + panel.dy * start,
            panel.z + panel.dz * start,
            stage.pageWidth / image.width,
            0f,
            0f,
            0f,
            panel.dy * step,
            panel.dz * step,
            stage.cx,
            stage.cy,
            CameraDistance,
            plane,
        )
        Homography.toMatrix(plane, matrix)
        withTransform(
            {
                translate(0f, panel.peek)
                transform(matrix)
            },
        ) {
            drawImage(
                image,
                srcOffset = IntOffset(0, top),
                srcSize = IntSize(image.width, bottom - top),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(image.width, bottom - top),
            )
        }
    }

    private fun DrawScope.drawPanel(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        art: PlainArt?,
        colors: PunchedCalendarColors,
        pixel: Float,
    ) {
        val head = screenY(stage, panel, 0f)
        val foot = screenY(stage, panel, 1f)
        val tall = abs(foot - head)
        if (tall < .4f) return
        // A little past the top edge, under the panel in front, so no light leaks there.
        val from = -min(.25f, .8f * pixel / tall)
        val back = -cos(panel.angle) > 0
        findHoles(stage, scene, panel)
        outline(stage, panel, from, 1f)
        fun DrawScope.face() {
            clipPath(quad) {
                if (art == null) drawPath(quad, colors.paper)
                else {
                    drawSlice(if (back) art.back else art.front, art.scale, stage, panel, from)
                }
                drawShade(stage, scene, panel, colors, head, foot)
                drawFolds(stage, scene, panel, head, foot)
                drawPress(scene)
            }
        }
        if (holes.isEmpty) face() else clipPath(holes, ClipOp.Difference) { face() }
        if (scene.holes.any { it != null && it.open > 0 && reaches(stage, panel, it) }) {
            clipPath(quad) { drawRims(stage, scene, panel, colors) }
        }
    }

    private fun DrawScope.drawShade(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        colors: PunchedCalendarColors,
        head: Float,
        foot: Float,
    ) {
        val phi = Pi * scene.f
        val stacked = smooth(.82f, 1f, scene.f)
        val down = sin(panel.angle)
        val away = -cos(panel.angle)
        val side = if (away > 0) -1f else 1f
        val lean = max(0f, -down * side * .6f - away * side * .8f) / .8f
        val base = lerp(.5f, 1f, min(lean, 1f)) + max(0f, lean - 1) * .32f
        val turning = sin(phi) * smooth(0f, .3f, phi)
        var shadowY = 0f
        var shadowDepth = 0f
        if (panel.foldIndex > 1 && panel.foldIndex % 2 == 0) {
            val above = scene.page[panel.index - 2]
            shadowY = screenY(stage, above, 1f)
            shadowDepth =
                max(0f, panel.z + panel.dz * .3f - above.z - above.dz) * smooth(.4f, .55f, scene.f)
        }
        val stops =
            Array(Stops + 1) { i ->
                val t = i / Stops.toFloat()
                val y = screenY(stage, panel, t)
                var light = base
                if (panel.foldIndex >= 0) {
                    val near = (if (panel.foldIndex % 2 == 1) 1 - t else t) * panel.length
                    light *= 1 - .34f * turning * exp(-near / (stage.week * .3f))
                }
                if (panel.foldIndex >= 1) {
                    if (shadowDepth > 0 && y - shadowY > -1) {
                        light *=
                            1 -
                                .46f *
                                    (shadowDepth / 10).coerceIn(0f, 1f) *
                                    exp(-max(y - shadowY, 0f) / (3 + shadowDepth * .3f))
                    }
                    light *= 1 - .07f * stacked * panel.foldIndex
                }
                val color =
                    if (light < 1) Color.Black.copy(alpha = (1 - light).coerceIn(0f, 1f))
                    else {
                        val gain = if (colors.dark) .25f else 1.6f
                        Color.White.copy(alpha = ((light - 1) * gain).coerceIn(0f, 1f))
                    }
                ((y - head) / (foot - head)).coerceIn(0f, 1f) to color
            }
        drawRect(
            Brush.linearGradient(*stops, start = Offset(0f, head), end = Offset(0f, foot)),
            Offset(0f, min(head, foot) - 2),
            Size(size.width / density, abs(foot - head) + 4),
        )
    }

    // The crease lines, and the lit edge of each layer once stacked.
    private fun DrawScope.drawFolds(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        head: Float,
        foot: Float,
    ) {
        val stacked = smooth(.82f, 1f, scene.f)
        val width = size.width / density
        fun line(color: Color, y: Float, tall: Float) =
            drawRect(color, Offset(0f, y), Size(width, tall))
        if (stacked > 0) {
            line(Color.White.copy(alpha = .35f * stacked), foot - 1.2f, 1.2f)
            line(Color.Black.copy(alpha = .13f * stacked), foot - 3.4f, 1.6f)
        } else if (scene.ironed < .99f && panel.to < January2027.Weeks) {
            drawLine(
                Color.Black.copy(alpha = .11f * (1 - scene.ironed)),
                Offset(stage.pageLeft, foot),
                Offset(stage.pageLeft + stage.pageWidth, foot),
                1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f, 2.5f)),
            )
        }
        if (stacked <= 0 && scene.ironed > .01f) {
            val alpha = scene.ironed * (1 - stacked) * .8f
            line(Color.Black.copy(alpha = .17f * alpha), foot - .7f, 1f)
            line(Color.White.copy(alpha = .25f * alpha), head + .5f, 1f)
        }
    }

    private fun DrawScope.drawPress(scene: PageScene) {
        val press = scene.toolShown * scene.toolDown
        if (press <= 0) return
        val centre = Offset(scene.toolX, scene.toolY)
        val shadow = Color.Black.copy(alpha = .4f * press)
        drawCircle(
            Brush.radialGradient(
                8f / 46 to shadow,
                1f to Color.Transparent,
                center = centre,
                radius = 46f,
            ),
            46f,
            centre,
        )
    }

    private fun DrawScope.drawRims(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        colors: PunchedCalendarColors,
    ) {
        val cut =
            if (colors.dark) PunchedCalendarFixedColors.cutDark
            else PunchedCalendarFixedColors.cutLight
        val flat = max(.05f, abs(cos(panel.angle)))
        for (hole in scene.holes) {
            if (hole == null || hole.open <= 0 || !reaches(stage, panel, hole)) continue
            val row = hole.cell.week + hole.v
            screenY(stage, panel, (row - panel.from) / (panel.to - panel.from))
            val x = stage.cx + (stage.colX(hole.cell.day) - stage.cx) / at.w
            val radius = stage.holeRadius * hole.open / at.w - .4f
            if (radius <= 0) continue
            val alpha =
                if (hole.fill > 0) .35f * hole.seam + .5f * hole.seam * scene.lamp
                else .4f + .5f * scene.lamp
            drawOval(
                cut.copy(alpha = alpha.coerceIn(0f, 1f)),
                Offset(x - radius, at.y - radius * flat),
                Size(2 * radius, 2 * radius * flat),
                style = Stroke(1.1f),
            )
        }
    }

    private fun DrawScope.drawHeader(
        stage: CalendarStage,
        scene: PageScene,
        art: PlainArt?,
        colors: PunchedCalendarColors,
    ) {
        val corner = Offset(stage.pageLeft, stage.top)
        val area = Size(stage.pageWidth, stage.header)
        if (art == null) {
            drawRect(colors.paper, corner, area)
        } else {
            withTransform({
                translate(corner.x, corner.y)
                scale(1 / art.scale, 1 / art.scale, Offset.Zero)
            }) {
                val size = IntSize(art.front.width, (stage.header * art.scale).roundToInt())
                drawImage(art.front, srcSize = size, dstSize = size)
            }
        }
        val turning = sin(Pi * scene.f) * smooth(0f, .3f, Pi * scene.f)
        if (turning <= 0) return
        fun dim(t: Float) =
            Color.Black.copy(alpha = .10f * turning * exp(-(1 - t) * area.height / 6))
        drawRect(
            Brush.verticalGradient(
                .5f to dim(.5f),
                .75f to dim(.75f),
                .875f to dim(.875f),
                1f to dim(1f),
                startY = corner.y,
                endY = corner.y + area.height,
            ),
            corner,
            area,
        )
    }

    private fun DrawScope.drawRing(
        stage: CalendarStage,
        scene: PageScene,
        colors: PunchedCalendarColors,
    ) {
        if (scene.ringDrawn <= .01f) return
        val ring = stage.dateRing(scene.ringWeek, scene.ringDay)
        val row = ring.y / stage.week
        val panel = scene.page.panelAt(row)
        val facing = cos(panel.angle)
        // Folded, the ring is under the stack unless its week is on top of it.
        val top = if (scene.foldSet.everyOther) 2.5f else 1f
        if (facing <= 0 || (scene.f >= .9f && row >= top)) return
        screenY(stage, panel, (row - panel.from) / (panel.to - panel.from))
        val x = stage.cx + (stage.pageLeft + ring.x - stage.cx) / at.w
        val wide = ring.radius / at.w
        val tall = ring.radius * .92f * facing / at.w
        drawArc(
            colors.red,
            -2.5f * Degrees,
            360f * scene.ringDrawn,
            useCenter = false,
            topLeft = Offset(x - wide, at.y - tall),
            size = Size(2 * wide, 2 * tall),
            style = Stroke(1.6f),
        )
    }

    private fun DrawScope.drawLights(
        stage: CalendarStage,
        scene: PageScene,
        art: PlainArt,
        colors: PunchedCalendarColors,
    ) {
        val lights = scene.lights
        if (lights.count == 0) return
        val phi = Pi * scene.f
        val length = stage.week * (1.5f + 1.3f * sin(phi)) * 2.6f
        // The sine of π is a hair under zero as a float, and a power of that is not a number.
        val gain = .22f + 1.25f * max(0f, sin(phi)).pow(.8f)
        clipRect(0f, 0f, size.width / density, stage.ledge - 2) {
            for (i in 0 until lights.count) {
                val light = lights[i]
                val alpha =
                    light.strength *
                        (1 - exp(-gain * (.35f + .65f * light.squash))) *
                        if (colors.dark) .46f else .6f
                val wide = light.radius * (.6f + .42f * 2.6f) * ShaftWidth / 14
                withTransform(
                    {
                        translate(light.x, light.y)
                        rotate(atan2(light.dy, light.dx) * Degrees - 90, Offset.Zero)
                    },
                ) {
                    drawSprite(
                        art.shaft,
                        -wide / 2,
                        -length * 24 / 232,
                        wide,
                        length * ShaftHeight / 232,
                        alpha.coerceIn(0f, 1f),
                    )
                }
            }
        }
        for (i in 0 until lights.count) {
            val light = lights[i]
            val reach = HaloSize / 32f * light.radius
            val alpha = light.strength.coerceIn(0f, 1f) * (.55f + .45f * scene.lamp)
            drawSprite(art.halo, light.x - reach, light.y - reach, 2 * reach, 2 * reach, alpha)
        }
        for (i in 0 until lights.count) {
            val light = lights[i]
            val wide = 1.5f * light.radius
            val tall = wide * max(.16f, light.squash)
            drawSprite(
                art.core,
                light.x - wide,
                light.y - tall,
                2 * wide,
                2 * tall,
                light.strength.coerceIn(0f, 1f),
            )
        }
    }

    private fun DrawScope.drawSprite(
        image: ImageBitmap,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        alpha: Float,
    ) {
        withTransform(
            {
                translate(left, top)
                scale(width / image.width, height / image.height, Offset.Zero)
            },
        ) {
            drawImage(image, alpha = alpha)
        }
    }
}
