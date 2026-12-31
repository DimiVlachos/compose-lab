package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.ui.VanishingGlassOil
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// level is the oil's height, 0 to 1 of the photo's from the foot; sub is how far a shadow has gone.
internal interface GlassScene {
    val level: Float
    val swell: Float
    val time: Float
    val tint: Float

    fun colour(i: Int): Float

    fun sub(i: Int): Float

    fun gone(i: Int): Float
}

// A full photo is a clean photo: the oil's colour fades away as it nears the top.
internal fun oilTint(level: Float): Float = 1f - smoothstep(.72f, .995f, level)

// A figure's shadow goes as the oil climbs it.
internal fun shadowGone(box: Rect, level: Float, gone: Float): Float =
    max(gone, smoothstep(box.bottom + .01f, box.top, 1f - level))

// Each object's own parts of the photo. They do not overlap, and their edges are the same in the
// photo and the clean one, so no seam shows.
internal val GlassRects =
    listOf(
        listOf(GlassArea(656, 400, 900, 743), GlassArea(450, 743, 900, 900)),
        listOf(GlassArea(0, 400, 656, 738), GlassArea(300, 738, 656, 743)),
        listOf(
            GlassArea(0, 738, 300, 743),
            GlassArea(0, 743, 450, 900),
            GlassArea(0, 900, 900, 1200),
        ),
    )

private const val Points = 96
private const val Fills = 5
private const val RibbonDepth = 15f
private const val Width = PhotoWidth.toFloat()
private const val Height = PhotoHeight.toFloat()

// The soft edge of the glass at the oil line, in photo pixels from the line.
private const val FadeFrom = -2.4f
private const val FadeTo = 13.2f

internal class VanishingGlassPainter(private val images: VanishingGlassImages) {
    // Lets a test check that no path is taller than its band.
    var onBandPath: ((bounds: Rect, top: Float, floor: Float) -> Unit)? = null

    private val lineX = FloatArray(Points + 1) { it * Width / Points }
    private val line = FloatArray(Points + 1)

    private val picture = paint()
    private val multiply = paint(BlendMode.Multiply)
    private val plus = paint(BlendMode.Plus)
    private val atop = paint(BlendMode.SrcAtop)
    private val rubOut = paint(BlendMode.DstOut)
    private val under = paint(BlendMode.DstOver)
    private val cut = paint(BlendMode.DstIn)
    private val clear = paint(BlendMode.Clear)
    private val layer = Paint()
    private val layerUnder = paint(BlendMode.DstOver)
    private val fade = Paint().apply { blendMode = BlendMode.DstOut }
    private val oil = Paint().apply { blendMode = BlendMode.Multiply }
    private val ribbon = Paint()
    private val stroke = Paint().apply { style = PaintingStyle.Stroke }

    private val shape = Path()
    private var oilTop = Float.NaN

    // Set by band().
    private var first = 0
    private var last = 0
    private var bandTop = 0f
    private var bandFloor = 0f
    private var scaleY = 1f

    fun lineY(x: Float): Float {
        val at = (x / Width * Points).coerceIn(0f, Points.toFloat())
        val i = min(at.toInt(), Points - 1)
        return line[i] + (line[i + 1] - line[i]) * (at - i)
    }

    fun draw(scope: DrawScope, scene: GlassScene) =
        with(scope) {
            scaleY = size.height / Height
            // Photo pixels in one pixel of the prototype's canvas, which is half a dp.
            val pixel = Height / (size.height / density * 2)
            surface(scene)
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.scale(size.width / Width, scaleY)
                canvas.drawImage(images.clean, Offset.Zero, picture)
                for (i in GlassCells.indices) canvas.drawObject(scene, i)
                if (scene.tint > 0f && oilShows(pixel)) canvas.drawOil(scene, pixel)
                canvas.restore()
            }
        }

    // With the oil off, its line and all it draws lie under the photo.
    private fun oilShows(pixel: Float): Boolean = line.min() - RibbonDepth - 2 * pixel < Height

    private fun surface(scene: GlassScene) {
        val time = scene.time
        for (j in 0..Points) {
            val u = j.toFloat() / Points
            val sag =
                scene.swell * (sin(u * 8 + time * 4.1f) * .6f + sin(u * 15 - time * 5.3f) * .4f) +
                    .007f * (exp(-u * 42) + exp(-(1 - u) * 42))
            var level = 1f - scene.level - sag
            val x = min(PhotoWidth - 1, (u * Width).toInt())
            val y = (level * Height).toInt().coerceIn(0, PhotoHeight - 1)
            val i = ownerOf((x + .5f) / Width, (y + .5f) / Height).ordinal
            // The surface rises where it meets glass.
            val rise = coverAt(x + .5f, y + .5f) * scene.colour(i) * (1 - scene.gone(i))
            level -= .01f * rise * (1 - rise * .55f)
            line[j] = level * Height
        }
    }

    private fun coverAt(x: Float, y: Float): Float {
        val mask = images.meniscus
        val gx = (x / (PhotoWidth / MaskWidth) - .5f).coerceIn(0f, MaskWidth - 1f)
        val gy = (y / (PhotoHeight / MaskHeight) - .5f).coerceIn(0f, MaskHeight - 1f)
        val left = min(gx.toInt(), MaskWidth - 2)
        val top = min(gy.toInt(), MaskHeight - 2)
        val fx = gx - left
        val fy = gy - top
        val i = top * MaskWidth + left
        val above = mask[i] * (1 - fx) + mask[i + 1] * fx
        val below = mask[i + MaskWidth] * (1 - fx) + mask[i + MaskWidth + 1] * fx
        return above * (1 - fy) + below * fy
    }

    // The part of the line from [from] to [to], and the whole rows of the screen around it that
    // reach [above] it and [below] it.
    private fun band(from: Float, to: Float, above: Float, below: Float) {
        first = max(0, (from / Width * Points).toInt())
        last = min(Points, ceil(to / Width * Points).toInt())
        var highest = line[first]
        var lowest = line[first]
        for (j in first + 1..last) {
            highest = min(highest, line[j])
            lowest = max(lowest, line[j])
        }
        bandTop = floor((highest + above - 1) * scaleY) / scaleY
        bandFloor = ceil((lowest + below + 1) * scaleY) / scaleY
    }

    // The band's line, moved down by [offset], closed along the band's floor.
    private fun below(offset: Float): Path {
        shape.rewind()
        shape.moveTo(lineX[first], bandFloor)
        for (j in first..last) shape.lineTo(lineX[j], line[j] + offset)
        shape.lineTo(lineX[last], bandFloor)
        shape.close()
        onBandPath?.invoke(shape.getBounds(), bandTop, bandFloor)
        return shape
    }

    private fun Canvas.drawObject(scene: GlassScene, i: Int) {
        val colour = scene.colour(i)
        val left = smoothstep(.15f, 1f, colour)
        val area = GlassAreas[i]
        val strength = (1 - scene.sub(i)) * .42f
        if (colour > 0f && strength > 0f) {
            val at = Offset(area.left.toFloat(), area.top.toFloat())
            drawImage(images.shadows[i], at, multiply.apply { alpha = strength })
            drawImage(images.specks[i], at, plus.apply { alpha = strength })
        }
        if (left < 1f) {
            picture.alpha = 1 - left
            for (rect in GlassRects[i]) {
                save()
                clipRect(rect)
                drawImage(images.photo, Offset.Zero, picture)
                restore()
            }
            picture.alpha = 1f
        }
        if (colour > 0f && scene.gone(i) < 1f) drawFigure(scene, i, colour)
    }

    // One layer a figure, filled from the top picture down and cut to the figure once, at the end:
    // cutting each picture by itself would leave a halo the moment the colour starts to run.
    private fun Canvas.drawFigure(scene: GlassScene, i: Int, colour: Float) {
        val cell = GlassCells[i]
        val box = images.shapes[i].box
        val x = cell.left.toFloat()
        val y = cell.top.toFloat()
        val right = x + cell.width
        val foot = y + cell.height
        val bounds = Rect(x, y, right, foot)
        val edge = ((box.top - .05f) * (1 - colour) + (box.bottom + .05f) * colour) * Height
        val running = colour < 1f
        band(x, right, FadeFrom, FadeTo)
        // The glass of a figure that starts under the band is all rubbed out.
        val sunk = bandFloor <= y
        if (sunk && !running) return

        save()
        clipRect(bounds)
        saveLayer(bounds, layer)
        if (running && edge < foot + PigmentAbove) {
            drawCell(images.photo, cell.left, cell.top, cell, picture)
            atop.alpha = smoothstep(0f, .1f, colour)
            drawAlong(images.pigments[i], x, edge - PigmentAbove, atop)
            val rubbed = edge - DripAbove
            if (rubbed > y - 99) drawRect(x, y - 99, right, rubbed, rubOut)
            drawAlong(images.drips[i], x, rubbed, rubOut)
        }
        val touched = bandTop < foot
        if (running && touched && !sunk) {
            saveLayer(bounds, layerUnder)
            drawCell(images.glass, cell.atlasLeft, 0, cell, picture)
            fadeAtTheLine(cell)
            restore()
        } else if (!sunk) {
            drawCell(images.glass, cell.atlasLeft, 0, cell, under)
            if (touched) fadeAtTheLine(cell)
        }
        if (running) drawCell(images.clean, cell.left, cell.top, cell, under)
        drawImage(images.covers[i], Offset(x, y), cut.apply { alpha = 1 - scene.gone(i) })
        restore()
        restore()
    }

    // Rubs the layer out softly along the line: nested fills whose strengths add up to a smooth
    // fade, and everything below the band.
    private fun Canvas.fadeAtTheLine(cell: GlassCell) {
        val x = cell.left.toFloat()
        val right = x + cell.width
        val foot = (cell.top + cell.height).toFloat()
        band(x, right, FadeFrom, FadeTo)
        var left = 1f
        for (j in 0 until Fills) {
            val want = 1 - smoothstep(0f, 1f, (j + 1f) / Fills)
            fade.alpha = 1 - want / left
            left = want
            drawPath(below(FadeFrom + (FadeTo - FadeFrom) * (j + .5f) / Fills), fade)
        }
        if (bandFloor < foot) drawRect(x, bandFloor, right, foot, clear)
    }

    private fun Canvas.drawCell(
        image: ImageBitmap,
        fromX: Int,
        fromY: Int,
        cell: GlassCell,
        paint: Paint,
    ) {
        val size = IntSize(cell.width, cell.height)
        drawImageRect(
            image,
            IntOffset(fromX, fromY),
            size,
            IntOffset(cell.left, cell.top),
            size,
            paint,
        )
    }

    // A mask half the figure's width, stretched to it and slid down to [top].
    private fun Canvas.drawAlong(mask: ImageBitmap, x: Float, top: Float, paint: Paint) {
        save()
        translate(x, top)
        scale(2f, 1f)
        drawImage(mask, Offset.Zero, paint)
        restore()
    }

    private fun Canvas.drawOil(scene: GlassScene, pixel: Float) {
        val top = (1 - scene.level) * Height
        val tint = scene.tint
        if (top != oilTop) {
            oilTop = top
            oil.shader =
                LinearGradientShader(
                    Offset(0f, top),
                    Offset(0f, top + .6f * Height),
                    listOf(VanishingGlassOil.Top, VanishingGlassOil.Deep),
                )
            ribbon.shader =
                LinearGradientShader(
                    Offset(0f, top - RibbonDepth),
                    Offset(0f, top),
                    listOf(
                        VanishingGlassOil.Ribbon.copy(alpha = .20f),
                        VanishingGlassOil.Ribbon.copy(alpha = .42f),
                    ),
                )
        }
        oil.alpha = tint
        ribbon.alpha = tint

        band(0f, Width, 0f, 0f)
        val floor = bandFloor
        val surface = below(0f)
        drawPath(surface, oil)
        // The light starts at the band's floor: clipping it to the line's many edges costs
        // milliseconds a frame on a slow phone.
        if (floor < Height) {
            drawRect(0f, floor, Width, Height, oil)
            plus.alpha = tint
            save()
            clipRect(0f, floor, Width, Height)
            drawLight(scene.time)
            restore()
        }

        shape.rewind()
        shape.moveTo(lineX[0], line[0] - RibbonDepth)
        for (j in 1..Points) shape.lineTo(lineX[j], line[j] - RibbonDepth)
        for (j in Points downTo 0) shape.lineTo(lineX[j], line[j])
        shape.close()
        drawPath(shape, ribbon)

        drawSurfaceLine(5 * pixel, 6 * pixel, VanishingGlassOil.Shade.copy(alpha = .14f * tint))
        drawSurfaceLine(
            -RibbonDepth,
            1.8f * pixel,
            VanishingGlassOil.Deep.copy(alpha = .42f * tint),
        )
        drawSurfaceLine(0f, 2.4f * pixel, VanishingGlassOil.Glint.copy(alpha = .85f * tint))
    }

    // The light tile, four times over, drifting while the oil moves.
    private fun Canvas.drawLight(time: Float) {
        val dx = (-time * .10f / 13 * Width).mod(Width)
        val dy = (time * .16f / 8 * Height).mod(Height)
        for (column in 0..1) {
            for (row in 0..1) {
                save()
                translate(dx - column * Width, dy - row * Height)
                scale(Width / MaskWidth, Height / MaskHeight)
                drawImage(images.light, Offset.Zero, plus)
                restore()
            }
        }
    }

    private fun Canvas.drawSurfaceLine(offset: Float, width: Float, color: Color) {
        shape.rewind()
        shape.moveTo(lineX[0], line[0] + offset)
        for (j in 1..Points) shape.lineTo(lineX[j], line[j] + offset)
        stroke.strokeWidth = width
        stroke.color = color
        drawPath(shape, stroke)
    }

    private fun Canvas.clipRect(area: GlassArea) =
        clipRect(
            area.left.toFloat(),
            area.top.toFloat(),
            area.right.toFloat(),
            area.bottom.toFloat(),
        )

    // Hard edges: pictures laid edge to edge must meet with no seam.
    private fun paint(mode: BlendMode = BlendMode.SrcOver) =
        Paint().apply {
            blendMode = mode
            isAntiAlias = false
        }
}
