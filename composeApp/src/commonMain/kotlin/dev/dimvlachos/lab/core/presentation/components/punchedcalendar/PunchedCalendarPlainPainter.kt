package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositeShader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val Pi = PI.toFloat()
private const val Degrees = 180f / Pi
private const val Stops = 12
private const val PressReach = 46f
private const val PressHeart = 8f
private const val Dash = 4.5f
private const val Gap = 2.5f
// A Bezier's handle for a quarter of a circle.
private const val Quarter = .5523f
// A masked rect runs this far past its slice, so that only the panel's clip softens its edges.
private const val Bleed = 4f
// The pixels of a panel along its edges, which its clip only partly covers.
private const val Fringe = 2

// A hole as one panel shows it: the paper's (u, v) from its centre lands at
// (x + u * across + v * lean, y + v * down).
private class Seen {
    var x = 0f
    var y = 0f
    var across = 1f
    var lean = 0f
    var down = 1f
}

// Draws in dp; `pixel` is a screen pixel's size in dp.
internal class PlainPainter {
    private val at = Projected()
    private val plane = FloatArray(9)
    private val matrix = Matrix()
    private val quad = Path()
    private val holes = Path()
    private val seen = Seen()
    private val shade = MutableList(Stops + 1) { Color.Black }
    private val places = MutableList(Stops + 1) { 0f }
    private val gaps = FloatArray(2 * January2027.Cells)
    private val dashes = PathEffect.dashPathEffect(floatArrayOf(Dash, Gap))
    private val rimStroke = Stroke(1.1f)

    fun DrawScope.draw(
        stage: CalendarStage,
        scene: PageScene,
        art: PlainArt?,
        colors: PunchedCalendarColors,
        pixel: Float,
        cut: CutPages? = null,
    ) {
        val baked = cut?.takeIf { it.fits(scene.holes) }
        drawLamp(stage, scene, art, colors)
        art?.let {
            drawDots(it.dots, scene.dots, false, stage.dotRadius, colors.paper, colors.dark)
        }
        for (i in scene.page.size - 1 downTo 0) {
            drawPanel(stage, scene, scene.page[i], art, baked, colors, pixel)
        }
        drawHeader(stage, scene, art, colors)
        drawRing(stage, scene, colors)
        if (art == null) return
        drawLights(stage, scene, art, colors, pixel)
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

    // To within a fifth of a dp of the true projection, the difference across one small hole.
    private fun see(stage: CalendarStage, panel: FoldPanel, hole: PunchedHole) {
        val row = hole.cell.week + hole.v
        screenY(stage, panel, (row - panel.from) / (panel.to - panel.from))
        val x = stage.cx + (stage.colX(hole.cell.day) - stage.cx) / at.w
        val slope = sin(panel.angle) / CameraDistance
        seen.x = x
        seen.y = at.y
        seen.across = 1 / at.w
        seen.lean = -(x - stage.cx) * slope / at.w
        seen.down = (cos(panel.angle) - (at.y - stage.cy - panel.peek) * slope) / at.w
    }

    private fun addSeen(radius: Float) {
        val s = seen
        fun x(u: Float, v: Float) = s.x + (u * s.across + v * s.lean) * radius
        fun y(v: Float) = s.y + v * s.down * radius
        fun quarter(u: Float, v: Float, toU: Float, toV: Float) =
            holes.cubicTo(
                x(u + toU * Quarter, v + toV * Quarter),
                y(v + toV * Quarter),
                x(toU + u * Quarter, toV + v * Quarter),
                y(toV + v * Quarter),
                x(toU, toV),
                y(toV),
            )
        holes.moveTo(x(1f, 0f), y(0f))
        quarter(1f, 0f, 0f, 1f)
        quarter(0f, 1f, -1f, 0f)
        quarter(-1f, 0f, 0f, -1f)
        quarter(0f, -1f, 1f, 0f)
        holes.close()
    }

    // The holes that reach into [panel] and aren't baked, as it sees them, so that one on a
    // crease is whole.
    private fun findHoles(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        baked: CutPages?,
    ) {
        holes.rewind()
        for (hole in scene.holes) {
            if (hole == null || !reaches(stage, panel, hole)) continue
            if (baked != null && baked.cuts(hole)) continue
            val radius = stage.holeRadius * hole.openness
            if (radius <= .3f) continue
            see(stage, panel, hole)
            addSeen(radius)
        }
    }

    // Where the baked holes cross the screen row [y], as sorted pairs in [gaps].
    private fun findGaps(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        baked: CutPages,
        y: Float,
    ): Int {
        var count = 0
        for (hole in scene.holes) {
            if (hole == null || !baked.cuts(hole) || !reaches(stage, panel, hole)) continue
            see(stage, panel, hole)
            if (abs(seen.down) < 1e-3f) continue
            val v = (y - seen.y) / seen.down
            val radius = stage.holeRadius
            if (abs(v) >= radius) continue
            val half = sqrt(radius * radius - v * v) * seen.across
            val from = seen.x + v * seen.lean - half
            var i = count
            while (i > 0 && gaps[2 * i - 2] > from) {
                gaps[2 * i] = gaps[2 * i - 2]
                gaps[2 * i + 1] = gaps[2 * i - 1]
                i--
            }
            gaps[2 * i] = from
            gaps[2 * i + 1] = from + 2 * half
            count++
        }
        return count
    }

    // Draws a level line in the pieces that miss the baked holes.
    private inline fun pieces(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        baked: CutPages?,
        y: Float,
        left: Float,
        right: Float,
        piece: (from: Float, to: Float) -> Unit,
    ) {
        val count = if (baked == null) 0 else findGaps(stage, scene, panel, baked, y)
        var from = left
        for (i in 0 until count) {
            val to = gaps[2 * i]
            if (to > from) piece(from, min(to, right))
            from = max(from, gaps[2 * i + 1])
        }
        if (right > from) piece(from, right)
    }

    // Runs [draw] in the pixels of the print, laid on [panel] as the camera sees it.
    private inline fun DrawScope.onSlice(
        image: ImageBitmap,
        scale: Float,
        stage: CalendarStage,
        panel: FoldPanel,
        from: Float,
        draw: DrawScope.(top: Int, bottom: Int) -> Unit,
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
                translate(0f, -top.toFloat())
            },
        ) {
            draw(top, bottom)
        }
    }

    // [paint] kept to where the print is, in the print's pixels: a baked hole stays clear of it
    // without a clip. SrcAtop draws the print under it in the same pass.
    private fun DrawScope.drawOnPrint(
        print: Shader,
        paint: Shader,
        image: ImageBitmap,
        top: Int,
        bottom: Int,
        blend: BlendMode = BlendMode.SrcIn,
    ) {
        drawRect(
            ShaderBrush(CompositeShader(print, paint, blend)),
            Offset(-Bleed, top - Bleed),
            Size(image.width + 2 * Bleed, bottom - top + 2 * Bleed),
        )
    }

    // The punch's shadow in the print's pixels, or null where the panel is too edge on for one.
    private fun pressShader(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        scale: Float,
        across: Float,
    ): Shader? {
        if (abs(cos(panel.angle)) < .3f) return null
        val s = scene.toolY - panel.peek - stage.cy
        val t =
            (s * (1 + panel.z / CameraDistance) - (panel.y - stage.cy)) /
                (panel.dy - s * panel.dz / CameraDistance)
        val w = 1 + (panel.z + panel.dz * t) / CameraDistance
        val x = stage.cx + (scene.toolX - stage.cx) * w - stage.pageLeft
        val y = stage.header + lerp(panel.from, panel.to, t) * stage.week
        return RadialGradientShader(
            Offset(x * across, y * scale),
            PressReach * scale,
            listOf(pressShadow(scene), Color.Transparent),
            listOf(PressHeart / PressReach, 1f),
        )
    }

    private fun DrawScope.drawPanel(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        art: PlainArt?,
        baked: CutPages?,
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
        // While the print eases in over the flat paper it starts as, every hole is clipped.
        val cut = if (scene.printShown < 1) null else baked
        val masked =
            cut != null &&
                scene.holes.any { it != null && cut.cuts(it) && reaches(stage, panel, it) }
        val faces = cut?.faces ?: art?.faces
        val image = if (back) faces?.back else faces?.front
        val print = if (back) faces?.backShader else faces?.frontShader
        findHoles(stage, scene, panel, cut)
        outline(stage, panel, from, 1f)
        findShade(stage, scene, panel, colors)
        val inside = if (masked) inside(stage, panel, from, pixel) else Rect.Zero
        fun DrawScope.face() {
            clipPath(quad) {
                val shown = if (art == null) 0f else scene.printShown
                if (shown < 1) drawPath(quad, colors.paper)
                if (art != null && image != null && print != null) {
                    fun DrawScope.slice() {
                        onSlice(image, art.scale, stage, panel, from) { top, bottom ->
                            val size = IntSize(image.width, bottom - top)
                            drawImage(
                                image,
                                srcOffset = IntOffset(0, top),
                                srcSize = size,
                                dstOffset = IntOffset(0, top),
                                dstSize = size,
                                alpha = shown,
                            )
                            if (masked) {
                                val light = lightOn(stage, panel, art.scale)
                                drawOnPrint(print, light, image, top, bottom)
                            }
                        }
                    }
                    if (!masked) {
                        slice()
                    } else {
                        // Well inside the panel the print and its light go down in one pass. The
                        // edges take two, as the other panels do, or they would come out lighter.
                        clipRect(inside.left, inside.top, inside.right, inside.bottom) {
                            onSlice(image, art.scale, stage, panel, from) { top, bottom ->
                                val light = lightOn(stage, panel, art.scale)
                                drawOnPrint(print, light, image, top, bottom, BlendMode.SrcAtop)
                            }
                        }
                        clipRect(
                            inside.left,
                            inside.top,
                            inside.right,
                            inside.bottom,
                            ClipOp.Difference,
                        ) {
                            slice()
                        }
                    }
                }
                if (!masked) drawShade(stage, panel, head, foot)
                drawFolds(stage, scene, panel, cut, head, foot)
                if (!masked) {
                    drawPress(scene)
                } else if (scene.toolShown * scene.toolDown > 0) {
                    // Masked means there is art to have been baked from.
                    val across = image!!.width / stage.pageWidth
                    pressShader(stage, scene, panel, art!!.scale, across)?.let { press ->
                        onSlice(image, art.scale, stage, panel, from) { top, bottom ->
                            drawOnPrint(print!!, press, image, top, bottom)
                        }
                    }
                }
            }
        }
        if (holes.isEmpty) face() else clipPath(holes, ClipOp.Difference) { face() }
        if (scene.holes.any { it != null && it.open > 0 && reaches(stage, panel, it) }) {
            clipPath(quad) { drawRims(stage, scene, panel, colors) }
        }
    }

    private fun lightOn(stage: CalendarStage, panel: FoldPanel, scale: Float): Shader {
        fun row(at: Float) = (stage.header + at * stage.week) * scale
        return LinearGradientShader(
            Offset(0f, row(panel.from)),
            Offset(0f, row(panel.to)),
            shade,
        )
    }

    // The whole pixels inside the panel's outline: a clip along them has no soft edge, so the
    // two sides of it meet without a line.
    private fun inside(stage: CalendarStage, panel: FoldPanel, from: Float, pixel: Float): Rect {
        stage.project(
            stage.pageLeft,
            panel.y + panel.dy * from,
            panel.z + panel.dz * from,
            panel.peek,
            at,
        )
        val headX = at.x
        val headY = at.y
        stage.project(stage.pageLeft, panel.y + panel.dy, panel.z + panel.dz, panel.peek, at)
        // The page is as far to the right of the middle as to the left.
        val inner = max(headX, at.x)
        val left = (ceil(inner / pixel) + Fringe) * pixel
        val right = (floor((2 * stage.cx - inner) / pixel) - Fringe) * pixel
        val top = (ceil(min(headY, at.y) / pixel) + Fringe) * pixel
        val bottom = (floor(max(headY, at.y) / pixel) - Fringe) * pixel
        return Rect(left, top, max(left, right), max(top, bottom))
    }

    private fun DrawScope.drawShade(
        stage: CalendarStage,
        panel: FoldPanel,
        head: Float,
        foot: Float,
    ) {
        for (i in 0..Stops) {
            val y = screenY(stage, panel, i / Stops.toFloat())
            places[i] = ((y - head) / (foot - head)).coerceIn(0f, 1f)
        }
        drawRect(
            ShaderBrush(
                LinearGradientShader(Offset(0f, head), Offset(0f, foot), shade, places),
            ),
            Offset(0f, min(head, foot) - 2),
            Size(size.width / density, abs(foot - head) + 4),
        )
    }

    // Fills [shade] with the panel's light, at even steps from its head to its foot.
    private fun findShade(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        colors: PunchedCalendarColors,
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
        for (i in 0..Stops) {
            val t = i / Stops.toFloat()
            var light = base
            if (panel.foldIndex >= 0) {
                val near = (if (panel.foldIndex % 2 == 1) 1 - t else t) * panel.length
                light *= 1 - .34f * turning * exp(-near / (stage.week * .3f))
            }
            if (panel.foldIndex >= 1) {
                if (shadowDepth > 0) {
                    val y = screenY(stage, panel, t)
                    if (y - shadowY > -1) {
                        light *=
                            1 -
                                .46f *
                                    (shadowDepth / 10).coerceIn(0f, 1f) *
                                    exp(-max(y - shadowY, 0f) / (3 + shadowDepth * .3f))
                    }
                }
                light *= 1 - .07f * stacked * panel.foldIndex
            }
            shade[i] =
                if (light < 1) Color.Black.copy(alpha = (1 - light).coerceIn(0f, 1f))
                else {
                    val gain = if (colors.dark) .25f else 1.6f
                    Color.White.copy(alpha = ((light - 1) * gain).coerceIn(0f, 1f))
                }
        }
    }

    // The crease lines, and the lit edge of each layer once stacked.
    private fun DrawScope.drawFolds(
        stage: CalendarStage,
        scene: PageScene,
        panel: FoldPanel,
        baked: CutPages?,
        head: Float,
        foot: Float,
    ) {
        val stacked = smooth(.82f, 1f, scene.f)
        val width = size.width / density
        fun line(color: Color, y: Float, tall: Float) =
            pieces(stage, scene, panel, baked, y + tall / 2, 0f, width) { from, to ->
                drawRect(color, Offset(from, y), Size(to - from, tall))
            }
        if (stacked > 0) {
            line(Color.White.copy(alpha = .35f * stacked), foot - 1.2f, 1.2f)
            line(Color.Black.copy(alpha = .13f * stacked), foot - 3.4f, 1.6f)
        } else if (scene.ironed < .99f && panel.to < January2027.Weeks) {
            val color = Color.Black.copy(alpha = .11f * (1 - scene.ironed))
            val left = stage.pageLeft
            pieces(stage, scene, panel, baked, foot, left, left + stage.pageWidth) { from, to ->
                drawLine(
                    color,
                    Offset(from, foot),
                    Offset(to, foot),
                    1f,
                    pathEffect =
                        if (from == left) dashes
                        else
                            PathEffect.dashPathEffect(
                                floatArrayOf(Dash, Gap),
                                (from - left) % (Dash + Gap),
                            ),
                )
            }
        }
        if (stacked <= 0 && scene.ironed > .01f) {
            val alpha = scene.ironed * (1 - stacked) * .8f
            line(Color.Black.copy(alpha = .17f * alpha), foot - .7f, 1f)
            line(Color.White.copy(alpha = .25f * alpha), head + .5f, 1f)
        }
    }

    private fun pressShadow(scene: PageScene) =
        Color.Black.copy(alpha = .4f * scene.toolShown * scene.toolDown)

    private fun DrawScope.drawPress(scene: PageScene) {
        if (scene.toolShown * scene.toolDown <= 0) return
        val centre = Offset(scene.toolX, scene.toolY)
        drawCircle(
            Brush.radialGradient(
                PressHeart / PressReach to pressShadow(scene),
                1f to Color.Transparent,
                center = centre,
                radius = PressReach,
            ),
            PressReach,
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
        for (hole in scene.holes) {
            if (hole == null || hole.open <= 0 || !reaches(stage, panel, hole)) continue
            see(stage, panel, hole)
            // The ellipse's axes and turn, from how the panel stretches the paper.
            val xx = seen.across * seen.across + seen.lean * seen.lean
            val xy = seen.lean * seen.down
            val yy = seen.down * seen.down
            val spread = hypot(xx - yy, 2 * xy)
            val long = sqrt((xx + yy + spread) / 2)
            val short = sqrt(max(0f, (xx + yy - spread) / 2))
            val wide = stage.holeRadius * hole.open * long - .4f
            if (wide <= 0) continue
            val tall = wide * max(.05f, short / long)
            val alpha =
                if (hole.fill > 0) .35f * hole.seam + .5f * hole.seam * scene.lamp
                else .4f + .5f * scene.lamp
            val centre = Offset(seen.x, seen.y)
            rotate(atan2(2 * xy, xx - yy) / 2 * Degrees, centre) {
                drawOval(
                    cut.copy(alpha = alpha.coerceIn(0f, 1f)),
                    Offset(seen.x - wide, seen.y - tall),
                    Size(2 * wide, 2 * tall),
                    style = rimStroke,
                )
            }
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
        if (art == null || scene.printShown < 1) drawRect(colors.paper, corner, area)
        if (art != null) {
            withTransform(
                {
                    translate(corner.x, corner.y)
                    scale(1 / art.scale, 1 / art.scale, Offset.Zero)
                },
            ) {
                val size = IntSize(art.front.width, (stage.header * art.scale).roundToInt())
                drawImage(art.front, srcSize = size, dstSize = size, alpha = scene.printShown)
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
        pixel: Float,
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
        for (i in 0 until lights.count) drawCore(stage, scene, art.core, lights[i], pixel)
    }

    // Its bright edge sits on the hole's, so it leans and flattens as the paper does. Across a
    // crease with both sides facing the reader and tilted apart, each side gets its own share.
    private fun DrawScope.drawCore(
        stage: CalendarStage,
        scene: PageScene,
        core: ImageBitmap,
        light: HoleLight,
        pixel: Float,
    ) {
        val hole = light.hole
        val row = hole.cell.week + hole.v
        val reach = stage.holeRadius / stage.week
        val own = scene.page[light.panel]
        val below = row + reach > own.to
        val next =
            when {
                below -> light.panel + 1
                row - reach < own.from -> light.panel - 1
                else -> -1
            }
        val alpha = light.strength.coerceIn(0f, 1f)
        see(stage, own, hole)
        val down = seen.down
        var split = false
        if (next >= 0 && next < scene.page.size && down > 0) {
            see(stage, scene.page[next], hole)
            split = seen.down > 0 && abs(seen.down - down) > .01f
        }
        if (!split) {
            see(stage, own, hole)
            drawSeenCore(stage, core, alpha)
            return
        }
        val right = size.width / density
        val bottom = size.height / density
        // Two clips that meet inside a pixel would leave a faint line there.
        val crease = floor(screenY(stage, own, if (below) 1f else 0f) / pixel + .5f) * pixel
        clipRect(0f, if (below) crease else 0f, right, if (below) bottom else crease) {
            drawSeenCore(stage, core, alpha)
        }
        see(stage, own, hole)
        clipRect(0f, if (below) 0f else crease, right, if (below) crease else bottom) {
            drawSeenCore(stage, core, alpha)
        }
    }

    private fun DrawScope.drawSeenCore(stage: CalendarStage, core: ImageBitmap, alpha: Float) {
        val wide = 1.5f * stage.holeRadius * seen.across
        val down = seen.down / seen.across
        val tall = wide * max(.16f, abs(down))
        matrix.reset()
        if (abs(down) > .16f) matrix[1, 0] = seen.lean / seen.down
        withTransform(
            {
                translate(seen.x, seen.y)
                transform(matrix)
            },
        ) {
            drawSprite(core, -wide, -tall, 2 * wide, 2 * tall, alpha)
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
