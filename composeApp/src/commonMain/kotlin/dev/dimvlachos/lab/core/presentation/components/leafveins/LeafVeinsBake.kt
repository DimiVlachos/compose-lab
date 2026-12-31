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
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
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

internal class LeafBake(
    val venation: Venation,
    val box: LeafBox,
    val mesh: LeafCellMesh,
    val maps: LeafMaps?,
    val laceMask: ImageBitmap?,
)

// Too slow for a frame: call it off the main thread, with [check] throwing when nobody waits.
internal fun bakeLeaf(
    shape: LeafVeinsShape,
    shaders: Boolean = true,
    check: () -> Unit = {},
): LeafBake {
    val venation = growLeafVeins(shape, check)
    val box = leafBox(shape)
    val mesh = meshLeafCells(shape, venation.cells)
    check()
    return LeafBake(
        venation = venation,
        box = box,
        mesh = mesh,
        maps = if (shaders) paintLeafMaps(shape, venation, check) else null,
        laceMask = if (shaders) null else paintLaceMask(shape, venation, box, check),
    )
}

internal class LeafCellMesh(
    val vertices: Int,
    val corners: FloatArray,
    val cell: IntArray,
    val indices: ShortArray,
)

// Further from its cell's centre than this, in cells, a corner belongs to the frame around the
// points.
private const val Farthest = 14f

// Corners past the outline are pulled onto it, so the mesh needs no clip.
internal fun meshLeafCells(shape: LeafVeinsShape, cells: LeafCells): LeafCellMesh {
    val vertices = cells.starts[cells.count]
    val corners = FloatArray(vertices * LeafCorner)
    val cell = IntArray(vertices)
    var triangles = 0
    for (i in 0 until cells.count) triangles += cells.starts[i + 1] - cells.starts[i] - 2
    val indices = ShortArray(triangles * 3)
    val corner = FloatArray(LeafCorner)
    var next = 0
    for (i in 0 until cells.count) {
        val from = cells.starts[i]
        val to = cells.starts[i + 1]
        val cx = cells.centres[2 * i]
        val cy = cells.centres[2 * i + 1]
        for (k in from until to) {
            var x = cells.corners[2 * k]
            var y = cells.corners[2 * k + 1]
            val far = hypot(x - cx, y - cy)
            if (far > Farthest) {
                x = cx + (x - cx) * Farthest / far
                y = cy + (y - cy) * Farthest / far
            }
            val v = (y - shape.top).coerceIn(0f, shape.length)
            val middle = shape.mx(v)
            val edge = max(0f, shape.hw(v))
            shape.cornerAt(middle + (x - middle).coerceIn(-edge, edge), shape.top + v, corner)
            corner.copyInto(corners, k * LeafCorner)
            cell[k] = i
        }
        for (k in from + 1 until to - 1) {
            indices[next++] = from.toShort()
            indices[next++] = k.toShort()
            indices[next++] = (k + 1).toShort()
        }
    }
    return LeafCellMesh(vertices, corners, cell, indices)
}

internal class LeafCellFinder(private val cells: LeafCells) {
    private var left = Float.MAX_VALUE
    private var top = Float.MAX_VALUE
    private val across: Int
    private val down: Int
    private val starts: IntArray
    private val members = IntArray(cells.count)

    init {
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (i in 0 until cells.count) {
            left = min(left, cells.centres[2 * i])
            right = max(right, cells.centres[2 * i])
            top = min(top, cells.centres[2 * i + 1])
            bottom = max(bottom, cells.centres[2 * i + 1])
        }
        across = ((right - left) / Square).toInt() + 1
        down = ((bottom - top) / Square).toInt() + 1
        starts = IntArray(across * down + 1)
        for (i in 0 until cells.count) starts[square(i) + 1]++
        for (s in 1 until starts.size) starts[s] += starts[s - 1]
        val filled = starts.copyOf()
        for (i in 0 until cells.count) members[filled[square(i)]++] = i
    }

    private fun square(i: Int): Int =
        ((cells.centres[2 * i + 1] - top) / Square).toInt() * across +
            ((cells.centres[2 * i] - left) / Square).toInt()

    fun at(x: Float, y: Float): Int {
        val column = floor((x - left) / Square).toInt().coerceIn(0, across - 1)
        val row = floor((y - top) / Square).toInt().coerceIn(0, down - 1)
        var found = 0
        var least = Float.MAX_VALUE
        var ring = 0
        while (ring < max(across, down) && (ring < 2 || least > (ring - 1) * Square)) {
            for (r in max(0, row - ring)..min(down - 1, row + ring)) {
                for (c in max(0, column - ring)..min(across - 1, column + ring)) {
                    if (max(abs(r - row), abs(c - column)) != ring) continue
                    for (at in starts[r * across + c] until starts[r * across + c + 1]) {
                        val i = members[at]
                        val d = hypot(cells.centres[2 * i] - x, cells.centres[2 * i + 1] - y)
                        if (d < least) {
                            least = d
                            found = i
                        }
                    }
                }
            }
            ring++
        }
        return found
    }

    private companion object {
        const val Square = 8f
    }
}

// White, so that each cell can take its own text away. [atlas] has to be finished.
internal fun paintLeafTextMask(
    shape: LeafVeinsShape,
    box: LeafBox,
    atlas: LeafAtlas,
): ImageBitmap {
    val image = ImageBitmap(box.pixelsAcross(LaceScale), box.pixelsDown(LaceScale))
    val canvas = Canvas(image)
    val paint = atlas.paint()
    val half = atlas.paint(half = true)
    val corner = FloatArray(LeafCorner)
    shape.page.lines.forEachIndexed { index, line ->
        if (line.kind != LeafKind.Body || line.section < 0) return@forEachIndexed
        val band = LeafBand(stationsOf(line), 2)
        for (station in 0 until band.stations) {
            for (side in 0..1) {
                val a = station / (band.stations - 1f)
                shape.lineCorner(index, a, side.toFloat(), corner)
                val at = 2 * (station * 2 + side)
                band.positions[at] = (corner[2] - box.x) * LaceScale
                band.positions[at + 1] = (corner[3] - box.y) * LaceScale
            }
        }
        val small = atlas.halved(index, band)
        band.colours.fill(-1)
        band.draw(canvas, if (small) half else paint, atlas.texCoords(index, small))
    }
    image.freeze()
    image.prepareToDraw()
    return image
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
    val maps =
        LeafMaps(
            box = box,
            lace = lace,
            tone = imageBitmapOf(tone, width, height),
            sapA = imageBitmapOf(sapA, width, height),
            sapB = imageBitmapOf(sapB, width, height),
        )
    // Readied for the GPU on the bake's thread, or the first frame that draws them waits for it.
    for (map in listOf(maps.lace, maps.tone, maps.sapA, maps.sapB)) map.prepareToDraw()
    return maps
}

internal fun goldOf(cells: LeafCells, cell: Int, read: FloatArray): Float {
    val section = cells.section[cell]
    if (section < 0) return 1f
    val done = read[section]
    val lean = (if (done >= 1f) .2f else 0f) - if (done <= 0f) .2f else 0f
    return smooth(-.14f, .14f, done - cells.depth[cell] + lean)
}

internal fun paintLeafGold(
    box: LeafBox,
    venation: Venation,
    read: FloatArray,
): ImageBitmap = LeafGold(box, venation.cells).paint(read, FloatArray(venation.cells.count))

// The coarse map of how gold the leaf is, and each cell's gold read back off it, so that its soft
// edges are the cells' too. Which pixels a cell paints and reads never changes, so a new share
// read costs one pass over each.
internal class LeafGold(box: LeafBox, private val cells: LeafCells) {
    private val width = box.pixelsAcross(GoldScale)
    private val height = box.pixelsDown(GoldScale)
    private val owner = IntArray(width * height) { -1 }
    private val colours = IntArray(width * height)
    private val byCell = IntArray(cells.count)
    // Cell i reads the pixels from starts[i] until starts[i + 1], each by its weight.
    private val starts = IntArray(cells.count + 1)
    private var pixels = IntArray(cells.count * 8)
    private var weights = FloatArray(cells.count * 8)
    private var size = 0

    init {
        for (cell in 0 until cells.count) {
            eachPixel(cells, cell, box, GoldScale, width, height) { owner[it] = cell }
            val from = size
            var whole = 0f
            fun take(column: Int, row: Int, weight: Float) {
                val pixel = row * width + column
                for (i in from until size) {
                    if (pixels[i] == pixel) {
                        weights[i] += weight
                        return
                    }
                }
                if (size == pixels.size) {
                    pixels = pixels.copyOf(size * 2)
                    weights = weights.copyOf(size * 2)
                }
                pixels[size] = pixel
                weights[size++] = weight
            }
            // Between the four pixels around the place.
            fun sample(x: Float, y: Float, area: Float) {
                val u = ((x - box.x) * GoldScale - .5f).coerceIn(0f, width - 1f)
                val v = ((y - box.y) * GoldScale - .5f).coerceIn(0f, height - 1f)
                val left = u.toInt()
                val top = v.toInt()
                val right = min(left + 1, width - 1)
                val bottom = min(top + 1, height - 1)
                whole += area
                take(left, top, area * (1f - (u - left)) * (1f - (v - top)))
                take(right, top, area * (u - left) * (1f - (v - top)))
                take(left, bottom, area * (1f - (u - left)) * (v - top))
                take(right, bottom, area * (u - left) * (v - top))
            }
            eachPlace(cells, cell) { x, y, area -> sample(x, y, area) }
            if (whole <= 0f) sample(cells.centres[2 * cell], cells.centres[2 * cell + 1], 1f)
            for (i in from until size) weights[i] /= whole
            starts[cell + 1] = size
        }
    }

    // A new bitmap each time, as a shader keeps the one it was given. Writes each cell's [gold].
    fun paint(read: FloatArray, gold: FloatArray): ImageBitmap {
        for (cell in 0 until cells.count) byCell[cell] = byteOf(goldOf(cells, cell, read))
        for (i in owner.indices) {
            val cell = owner[i]
            colours[i] = Opaque or ((if (cell < 0) 0 else byCell[cell]) shl 16)
        }
        for (cell in 0 until cells.count) {
            var sum = 0f
            for (i in starts[cell] until starts[cell + 1]) {
                sum += weights[i] * (colours[pixels[i]] shr 16 and 255)
            }
            gold[cell] = sum / 255f
        }
        return imageBitmapOf(colours, width, height)
    }
}

// Three places in each of the cell's triangles, each leaning towards one of its corners and
// carrying the triangle's area.
internal inline fun eachPlace(
    cells: LeafCells,
    cell: Int,
    place: (x: Float, y: Float, area: Float) -> Unit,
) {
    val from = cells.starts[cell]
    val to = cells.starts[cell + 1]
    val cx = cells.centres[2 * cell]
    val cy = cells.centres[2 * cell + 1]
    var last = to - 1
    for (i in from until to) {
        val ax = cells.corners[2 * last]
        val ay = cells.corners[2 * last + 1]
        val bx = cells.corners[2 * i]
        val by = cells.corners[2 * i + 1]
        last = i
        val area = abs((ax - cx) * (by - cy) - (bx - cx) * (ay - cy))
        place((4f * cx + ax + bx) / 6f, (4f * cy + ay + by) / 6f, area)
        place((cx + 4f * ax + bx) / 6f, (cy + 4f * ay + by) / 6f, area)
        place((cx + ax + 4f * bx) / 6f, (cy + ay + 4f * by) / 6f, area)
    }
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
    val pixels = drawLaceLines(shape, venation, box, check)
    paintSwell(shape, box, pixels, width, height, check)
    return imageBitmapOf(pixels, width, height)
}

private fun paintLaceMask(
    shape: LeafVeinsShape,
    venation: Venation,
    box: LeafBox,
    check: () -> Unit,
): ImageBitmap {
    check()
    val pixels = drawLaceLines(shape, venation, box, check)
    for (i in pixels.indices) {
        // The two lines over one another, as strong as the shader makes them on a bare cell.
        val fine = (pixels[i] shr 16 and 255) / 255f * .8f
        val main = (pixels[i] shr 8 and 255) / 255f * .88f
        pixels[i] = (byteOf(1f - (1f - fine) * (1f - main)) shl 24) or 0xFFFFFF
    }
    return imageBitmapOf(pixels, box.pixelsAcross(LaceScale), box.pixelsDown(LaceScale)).also {
        it.prepareToDraw()
    }
}

private fun drawLaceLines(
    shape: LeafVeinsShape,
    venation: Venation,
    box: LeafBox,
    check: () -> Unit,
): IntArray {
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
    val binOf = IntArray(lace.count) { (lace.widths[it] * 12f).roundToInt() }
    var widest = 0
    for (bin in binOf) widest = max(widest, bin)
    val inBin = IntArray(widest + 1)
    val bins = IntArray(widest + 1)
    var used = 0
    for (bin in binOf) if (inBin[bin]++ == 0) bins[used++] = bin
    for (b in 0 until used) {
        val bin = bins[b]
        val points = FloatArray(inBin[bin] * 4)
        var filled = 0
        for (edge in 0 until lace.count) {
            if (binOf[edge] != bin) continue
            lace.ends.copyInto(points, filled, edge * 4, edge * 4 + 4)
            filled += 4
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

    return IntArray(width * height).also { image.readPixels(it) }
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
    val sides = sideRows(shape)
    for (row in 0 until height) {
        if (row % 128 == 0) check()
        val v = (row + .5f) / LaceScale + box.y - shape.top
        val middle = shape.mx(v)
        for (column in 0 until width) {
            val dx = (column + .5f) / LaceScale + box.x - middle
            val t = v - shape.sweep(min(abs(dx), shape.half))
            val swell = swellAt(sides[if (dx < 0f) 0 else 1], shape.length, t)
            val at = row * width + column
            pixels[at] = (pixels[at] and 0xFF.inv()) or Opaque or byteOf(.5f + .5f * swell)
        }
    }
}

internal fun sideRows(shape: LeafVeinsShape): Array<FloatArray> =
    Array(2) { q -> shape.veins.filterIndexed { i, _ -> i % 2 == q }.map { it.t }.toFloatArray() }

internal fun swellAt(rows: FloatArray, length: Float, t: Float): Float {
    var above = -40f
    var below = length
    for (vein in rows) {
        if (t >= vein) {
            above = vein
        } else {
            below = vein
            break
        }
    }
    val u = ((t - above) / (below - above)).coerceIn(0f, 1f)
    return cos(PI.toFloat() * u) * smooth(0f, .05f, u)
}
