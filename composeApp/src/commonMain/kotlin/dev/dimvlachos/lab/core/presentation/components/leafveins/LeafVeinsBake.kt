package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val LaceScale = 2.5f
internal const val ToneScale = 1.5f
internal const val GoldScale = .25f

private const val Opaque = 255 shl 24

internal class LeafBox(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun pixelsAcross(scale: Float): Int = ceil(width * scale).toInt()

    fun pixelsDown(scale: Float): Int = ceil(height * scale).toInt()
}

internal fun leafBox(shape: LeafVeinsShape): LeafBox =
    LeafBox(
        x = shape.cx - shape.half - 10f,
        y = shape.top - 10f,
        width = 2f * shape.half + 20f,
        height = shape.length + 20f,
    )

// The leaf as the shader reads it, all opaque. Lace: fine veins (red), main veins (green), the
// swell between side veins (blue). Tone: tone, wash time, how far across. Sap: the time the green
// takes from each side vein.
internal class LeafMaps(
    val box: LeafBox,
    val lace: ImageBitmap,
    val tone: ImageBitmap,
    val sapA: ImageBitmap,
    val sapB: ImageBitmap,
)

internal class LeafBake(val venation: Venation, val maps: LeafMaps)

// Too slow for a frame: call it off the main thread, with [check] throwing when nobody waits.
internal fun bakeLeaf(shape: LeafVeinsShape, check: () -> Unit = {}): LeafBake {
    val venation = growLeafVeins(shape, check)
    return LeafBake(venation, paintLeafMaps(shape, venation, check))
}

internal fun paintLeafMaps(
    shape: LeafVeinsShape,
    venation: Venation,
    check: () -> Unit = {},
): LeafMaps {
    check()
    val box = leafBox(shape)
    val cells = venation.cells
    val width = box.pixelsAcross(ToneScale)
    val height = box.pixelsDown(ToneScale)
    val tone = IntArray(width * height) { Opaque }
    val sapA = IntArray(width * height) { Opaque }
    val sapB = IntArray(width * height) { Opaque }
    for (cell in 0 until cells.count) {
        val shade = rgb(cells.tone[cell], cells.washes[cell], cells.across[cell])
        val at = cell * LeafSections
        val first = rgb(cells.sap[at], cells.sap[at + 1], cells.sap[at + 2])
        val second = rgb(cells.sap[at + 3], cells.sap[at + 4], cells.sap[at + 5])
        eachPixel(cells, cell, box, ToneScale, width, height) {
            tone[it] = shade
            sapA[it] = first
            sapB[it] = second
        }
    }
    check()
    val lace = paintLace(shape, venation, box, check)
    check()
    return LeafMaps(
        box = box,
        lace = lace,
        tone = imageBitmapOf(tone, width, height),
        sapA = imageBitmapOf(sapA, width, height),
        sapB = imageBitmapOf(sapB, width, height),
    )
}

// How far each section has been read, as the warmer colour of its cells.
internal fun paintLeafGold(
    box: LeafBox,
    venation: Venation,
    read: FloatArray,
): ImageBitmap {
    val cells = venation.cells
    val width = box.pixelsAcross(GoldScale)
    val height = box.pixelsDown(GoldScale)
    val gold = IntArray(width * height) { Opaque }
    for (cell in 0 until cells.count) {
        val section = cells.section[cell]
        val value =
            if (section < 0) {
                1f
            } else {
                val done = read[section]
                val lean = (if (done >= 1f) .2f else 0f) - if (done <= 0f) .2f else 0f
                smooth(-.14f, .14f, done - cells.depth[cell] + lean)
            }
        val colour = rgb(value, 0f, 0f)
        eachPixel(cells, cell, box, GoldScale, width, height) { gold[it] = colour }
    }
    return imageBitmapOf(gold, width, height)
}

private fun byteOf(value: Float): Int = (value.coerceIn(0f, 1f) * 255f).roundToInt()

private fun rgb(red: Float, green: Float, blue: Float): Int =
    Opaque or (byteOf(red) shl 16) or (byteOf(green) shl 8) or byteOf(blue)

// A cell is convex, so each row of it is one run between two crossings.
private inline fun eachPixel(
    cells: LeafCells,
    cell: Int,
    box: LeafBox,
    scale: Float,
    width: Int,
    height: Int,
    paint: (Int) -> Unit,
) {
    val from = cells.starts[cell]
    val to = cells.starts[cell + 1]
    val corners = cells.corners
    var low = Float.MAX_VALUE
    var high = -Float.MAX_VALUE
    for (i in from until to) {
        val y = (corners[2 * i + 1] - box.y) * scale
        low = min(low, y)
        high = max(high, y)
    }
    val first = max(0, ceil(low - .501f).toInt())
    val last = min(height - 1, floor(high - .499f).toInt())
    for (row in first..last) {
        val y = (row + .5f) / scale + box.y
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var j = to - 1
        for (i in from until to) {
            val x0 = corners[2 * j]
            val y0 = corners[2 * j + 1]
            val x1 = corners[2 * i]
            val y1 = corners[2 * i + 1]
            j = i
            if (y < min(y0, y1) || y > max(y0, y1) || y0 == y1) continue
            val x = x0 + (x1 - x0) * ((y - y0) / (y1 - y0))
            left = min(left, x)
            right = max(right, x)
        }
        if (left > right) continue
        val start = max(0, ceil((left - box.x) * scale - .501f).toInt())
        val end = min(width - 1, floor((right - box.x) * scale - .499f).toInt())
        for (column in start..end) paint(row * width + column)
    }
}

private fun stroke(colour: Color, width: Float): Paint =
    Paint().also {
        it.color = colour
        it.style = PaintingStyle.Stroke
        it.strokeWidth = width
        it.strokeCap = StrokeCap.Round
        it.strokeJoin = StrokeJoin.Round
    }

private fun paintLace(
    shape: LeafVeinsShape,
    venation: Venation,
    box: LeafBox,
    check: () -> Unit,
): ImageBitmap {
    val width = box.pixelsAcross(LaceScale)
    val height = box.pixelsDown(LaceScale)
    val image = ImageBitmap(width, height)
    val canvas = Canvas(image)
    canvas.drawRect(
        0f,
        0f,
        width.toFloat(),
        height.toFloat(),
        Paint().also { it.color = Color.Black },
    )
    canvas.scale(LaceScale, LaceScale)
    canvas.translate(-box.x, -box.y)

    val lace = venation.lace
    val bins = (0 until lace.count).groupBy { (lace.widths[it] * 12f).roundToInt() }
    for ((bin, edges) in bins) {
        val points = FloatArray(edges.size * 4)
        edges.forEachIndexed { i, edge ->
            lace.ends.copyInto(points, i * 4, edge * 4, edge * 4 + 4)
        }
        val wide = bin / 12f
        val red = byteOf(.50f + wide * .45f)
        canvas.drawRawPoints(PointMode.Lines, points, stroke(Color(red, 0, 0), wide))
    }
    check()

    // The lace thins out behind each heading, so the words sit in clear light.
    val size = shape.headingSize
    val veil = Color.Black.copy(alpha = .17f)
    for (vein in shape.veins) {
        for (ring in 0 until 6) {
            val path = Path()
            val extent = shape.extent(vein.t)
            for (step in 0..20) {
                val a = -1f + step * .1f
                val arc = shape.arc(vein.mid) + a * (vein.labelWidth / 2f + 1f - ring)
                val at =
                    shape.pt(vein.side, vein.t - size * .62f, shape.dAt(arc).coerceIn(0f, extent))
                if (step == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
            }
            canvas.drawPath(path, stroke(veil, size * 1.42f - ring * 2f))
        }
    }

    // Lighten, so that the margin and the main veins never darken what is under them.
    val margin = stroke(Color(160, 0, 0), .8f).also { it.blendMode = BlendMode.Lighten }
    val outline = Path()
    for (side in intArrayOf(-1, 1)) {
        var y = 0f
        while (y <= shape.length) {
            val x = shape.mx(y) + side * (shape.hw(y) - .5f)
            if (y == 0f) outline.moveTo(x, shape.top + y) else outline.lineTo(x, shape.top + y)
            y += 1.5f
        }
    }
    canvas.drawPath(outline, margin)
    for (major in venation.majors) {
        if (major.section >= 0) continue
        val green = Color(0, if (major.section == -1) 255 else 180, 0)
        val paint = stroke(green, major.from).also { it.blendMode = BlendMode.Lighten }
        val points = major.points
        val count = points.size / 2
        for (i in 1 until count) {
            paint.strokeWidth = lerp(major.from, major.to, (i.toFloat() / count).pow(.7f))
            canvas.drawLine(
                androidx.compose.ui.geometry.Offset(points[2 * i - 2], points[2 * i - 1]),
                androidx.compose.ui.geometry.Offset(points[2 * i], points[2 * i + 1]),
                paint,
            )
        }
    }
    check()

    val pixels = IntArray(width * height)
    image.readPixels(pixels)
    paintSwell(shape, box, pixels, width, height, check)
    return imageBitmapOf(pixels, width, height)
}

// Into the blue: how far down the stretch between two side veins each pixel lies, which the shader
// would otherwise have to search for.
private fun paintSwell(
    shape: LeafVeinsShape,
    box: LeafBox,
    pixels: IntArray,
    width: Int,
    height: Int,
    check: () -> Unit,
) {
    val sides =
        List(2) { q ->
            shape.veins.filterIndexed { i, _ -> i % 2 == q }.map { it.t }.toFloatArray()
        }
    for (row in 0 until height) {
        if (row % 128 == 0) check()
        val v = (row + .5f) / LaceScale + box.y - shape.top
        val middle = shape.mx(v)
        for (column in 0 until width) {
            val dx = (column + .5f) / LaceScale + box.x - middle
            val t = v - shape.sweep(min(abs(dx), shape.half))
            var above = -40f
            var below = shape.length
            for (vein in sides[if (dx < 0f) 0 else 1]) {
                if (t >= vein) {
                    above = vein
                } else {
                    below = vein
                    break
                }
            }
            val u = ((t - above) / (below - above)).coerceIn(0f, 1f)
            val swell = cos(PI.toFloat() * u) * smooth(0f, .05f, u)
            val at = row * width + column
            pixels[at] = (pixels[at] and 0xFF.inv()) or Opaque or byteOf(.5f + .5f * swell)
        }
    }
}
