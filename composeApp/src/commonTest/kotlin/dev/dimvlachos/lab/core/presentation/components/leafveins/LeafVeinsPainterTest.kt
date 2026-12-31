package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.lerp as mixColours
import androidx.compose.ui.graphics.luminance
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val Width = 320
private const val Height = 560

private val Read = floatArrayOf(1f, 1f, .3f, 0f, 0f, 0f)
private val Themes = listOf(LeafVeinsColors.Light to false, LeafVeinsColors.Dark to true)

private class Point(val x: Float, val y: Float)

private fun inside(x: Float, y: Float, ring: List<Point>): Boolean {
    var inside = false
    var j = ring.lastIndex
    for (i in ring.indices) {
        val a = ring[i]
        val b = ring[j]
        if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) {
            inside = !inside
        }
        j = i
    }
    return inside
}

private fun toEdge(x: Float, y: Float, ring: List<Point>): Float {
    var least = Float.MAX_VALUE
    var j = ring.lastIndex
    for (i in ring.indices) {
        val a = ring[j]
        val b = ring[i]
        j = i
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = dx * dx + dy * dy
        val t =
            if (length == 0f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / length).coerceIn(0f, 1f)
        least = min(least, hypot(x - a.x - t * dx, y - a.y - t * dy))
    }
    return least
}

private fun shift(still: IntArray, moved: IntArray, at: List<Pair<Int, Int>>): Pair<Float, Float> {
    fun match(dx: Int, dy: Int): Float {
        var both = 0f
        var own = 0f
        for ((x, y) in at) {
            val there = (still[y * Width + x] ushr 24).toFloat()
            val column = (x + dx).coerceIn(0, Width - 1)
            val row = (y + dy).coerceIn(0, Height - 1)
            val here = (moved[row * Width + column] ushr 24).toFloat()
            both += there * here
            own += here * here
        }
        return if (own == 0f) 0f else both / sqrt(own)
    }
    val here = match(0, 0)
    fun peak(before: Float, after: Float): Float =
        when {
            before > here && before >= after -> -1f
            after > here -> 1f
            else -> {
                val bend = before - 2f * here + after
                if (bend == 0f) 0f else .5f * (before - after) / bend
            }
        }
    return peak(match(-1, 0), match(1, 0)) to peak(match(0, -1), match(0, 1))
}

private fun toLine(x: Float, y: Float, line: List<Point>): Float {
    var least = Float.MAX_VALUE
    for (i in 1 until line.size) {
        val a = line[i - 1]
        val b = line[i]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = dx * dx + dy * dy
        val t =
            if (length == 0f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / length).coerceIn(0f, 1f)
        least = min(least, hypot(x - a.x - t * dx, y - a.y - t * dy))
    }
    return least
}

private fun pixelsIn(ring: List<Point>, margin: Float): List<Pair<Int, Int>> {
    val left = max(0, floor(ring.minOf { it.x }).toInt())
    val right = min(Width - 1, ceil(ring.maxOf { it.x }).toInt())
    val top = max(0, floor(ring.minOf { it.y }).toInt())
    val bottom = min(Height - 1, ceil(ring.maxOf { it.y }).toInt())
    val found = mutableListOf<Pair<Int, Int>>()
    for (y in top..bottom) {
        for (x in left..right) {
            val px = x + .5f
            val py = y + .5f
            if (inside(px, py, ring) && (margin <= 0f || toEdge(px, py, ring) >= margin)) {
                found += x to y
            }
        }
    }
    return found
}

private fun IntArray.meanColour(at: List<Pair<Int, Int>>): FloatArray {
    val sum = FloatArray(3)
    for ((x, y) in at) {
        val pixel = this[y * Width + x]
        sum[0] += (pixel shr 16 and 255).toFloat()
        sum[1] += (pixel shr 8 and 255).toFloat()
        sum[2] += (pixel and 255).toFloat()
    }
    for (i in 0..2) sum[i] /= at.size
    return sum
}

private fun IntArray.middle(at: List<Pair<Int, Int>>): Point? {
    var weight = 0f
    var x = 0f
    var y = 0f
    for ((column, row) in at) {
        val alpha = (this[row * Width + column] ushr 24).toFloat()
        weight += alpha
        x += column * alpha
        y += row * alpha
    }
    return if (weight < 255f) null else Point(x / weight, y / weight)
}

private fun render(background: Color?, draw: (Canvas) -> Unit): IntArray {
    val image = ImageBitmap(Width, Height)
    val canvas = Canvas(image)
    if (background != null) {
        canvas.drawRect(
            0f,
            0f,
            Width.toFloat(),
            Height.toFloat(),
            Paint().also { it.color = background },
        )
    }
    draw(canvas)
    return IntArray(Width * Height).also { image.readPixels(it) }
}

private class PaintBench {
    val shape = leafShapes(listOf(LeafSize(Width.toFloat(), Height.toFloat()))).single()
    val simpleBake = bakeLeaf(shape, shaders = false)
    val atlas =
        LeafAtlas(shape.page, 1f).apply {
            raster()
            finish()
        }
    val textMask = paintLeafTextMask(shape, simpleBake.box, atlas)
    val simple = LeafVeinsPainter(shape, simpleBake, atlas, textMask, shader = null, density = 1f)
    val shaded =
        LeafVeinsPainter(
            shape,
            bakeLeaf(shape),
            atlas,
            textMask,
            assertNotNull(compilePixelShader(LeafVeinsShaderSource)),
            density = 1f,
        )
    val cells = simpleBake.venation.cells
    val mesh = simpleBake.mesh
    val midrib =
        simpleBake.venation.majors.first().points.let { points ->
            List(points.size / 2) { Point(points[2 * it], points[2 * it + 1]) }
        }

    fun LeafVeinsPainter.at(
        p: Float,
        theme: Pair<LeafVeinsColors, Boolean> = Themes.first(),
        sap: FloatArray = FloatArray(LeafSections),
    ): LeafVeinsPainter {
        pose(LeafFrame(p, sap, chosen = -1, read = Read, scroll = 0f), theme.first, theme.second)
        return this
    }

    fun cellRings(p: Float): List<List<Point>> {
        val placed = FloatArray(mesh.vertices * 2)
        shape.placeAll(mesh.corners, zOf(p), 0f, 1f, placed)
        return List(cells.count) { cell ->
            (cells.starts[cell] until cells.starts[cell + 1]).map {
                Point(placed[2 * it], placed[2 * it + 1])
            }
        }
    }

    private val outline =
        listOf(-1f, 1f).map { side ->
            List(201) {
                val v = shape.length * it / 200f
                Point(shape.mx(v) + side * shape.hw(v), shape.top + v)
            }
        }

    fun fromEdge(x: Float, y: Float): Float = outline.minOf { toLine(x, y, it) }

    fun wellInside(cell: Int): Boolean {
        val x = cells.centres[2 * cell]
        val y = cells.centres[2 * cell + 1]
        val v = y - shape.top
        return v > 8f &&
            v < shape.length - 8f &&
            abs(x - shape.mx(v)) < shape.hw(v) &&
            fromEdge(x, y) > 8f
    }

    fun strip(index: Int, p: Float): List<Point> {
        val corner = FloatArray(LeafCorner)
        fun at(a: Float, q: Float): Point {
            shape.lineCorner(index, a, q, corner)
            val placed = shape.place(corner, zOf(p), 0f)
            return Point(placed.x, placed.y)
        }
        val along = (0..12).map { it / 12f }
        return along.map { at(it, 0f) } + along.reversed().map { at(it, 1f) }
    }
}

private val bench by lazy { PaintBench() }

class LeafVeinsPainterTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun theTwoVersionsAgreeOnEveryCell() =
        with(bench) {
            for (theme in Themes) {
                for (p in listOf(.6f, .78f, 1f)) {
                    val paper = theme.first.paper
                    val flat = render(paper) { simple.at(p, theme).drawBlade(it) }
                    val lit = render(paper) { shaded.at(p, theme).drawBlade(it) }
                    val rings = cellRings(p)
                    var worst = 0f
                    var looked = 0
                    var off = 0
                    var gone = 0
                    for (cell in 0 until cells.count) {
                        // The midrib is a line, and the edge a fade, that each version draws in
                        // its own way.
                        val pixels =
                            pixelsIn(rings[cell], margin = .8f).filter { (x, y) ->
                                toLine(x + .5f, y + .5f, midrib) >= 4f &&
                                    fromEdge(x + .5f, y + .5f) >= 3f
                            }
                        if (pixels.isEmpty()) continue
                        val a = flat.meanColour(pixels)
                        val b = lit.meanColour(pixels)
                        val apart = (0..2).maxOf { abs(a[it] - b[it]) }
                        // A cell one version keeps and the other has let go is far further off.
                        if (apart > 45f) gone++
                        if (!wellInside(cell) || pixels.size < 4) continue
                        looked++
                        worst = max(worst, apart)
                        if (apart > 12f) off++
                    }
                    val at = "at p $p, dark ${theme.second}"
                    assertTrue(looked > 1_000, "only $looked cells $at")
                    assertTrue(off == 0, "$off of $looked cells differ, by up to $worst, $at")
                    assertTrue(gone == 0, "$gone cells are there in only one version $at")
                }
            }
        }

    @Test
    fun theShadowGoesWithTheGreen() =
        with(bench) {
            val p = .78f
            val white = render(Color.White) { simple.at(p).drawShadow(it) }
            val finder = LeafCellFinder(cells)
            val corner = FloatArray(LeafCorner)
            fun flesh(i: Int, j: Int): Float {
                shape.sheetCorner(j / 13f - 1f, sheetRow(i / 96f), corner)
                return simple.fleshOf(finder.at(corner[2], corner[3]))
            }
            var bare = 0
            var green = 0
            for (i in 12..84) {
                for (j in 4..22) {
                    val round = (-2..2).flatMap { di -> (-1..1).map { flesh(i + di, j + it) } }
                    val washed = round.all { it == 0f }
                    val whole = round.all { it == 1f }
                    if (!washed && !whole) continue
                    shape.sheetCorner(j / 13f - 1f, sheetRow(i / 96f), corner)
                    corner[2] = shape.cx + (corner[2] - shape.cx) * 1.05f
                    val at = shape.place(corner, zOf(p), 0f)
                    val x = at.x.toInt()
                    val y = (at.y + 9f).toInt()
                    if (x !in 0 until Width || y !in 0 until Height) continue
                    val level = white[y * Width + x] and 255
                    if (washed) {
                        bare++
                        assertTrue(level == 255, "a shadow of ${255 - level} under bare cells")
                    } else {
                        green++
                        assertTrue(level < 240, "no shadow under green cells at $x, $y")
                    }
                }
            }
            assertTrue(bare > 20 && green > 20, "$bare bare and $green green places")
        }

    @Test
    fun theFirstMovedFrameMatchesThePage() =
        with(bench) {
            val page =
                render(null) { canvas ->
                    for (block in shape.page.blocks) {
                        canvas.save()
                        canvas.translate(block.x, block.y)
                        block.layout.multiParagraph.paint(canvas, Color.Black)
                        canvas.restore()
                    }
                }
            val moved = render(null) { simple.at(.0001f).drawText(it, 320f, 560f) }

            var looked = 0
            shape.page.lines.indices.forEach { index ->
                val line = shape.page.lines[index]
                if (line.y + line.height > Height) return@forEach
                val ring = strip(index, 0f)
                val pixels = pixelsIn(ring, margin = 0f)
                val there = assertNotNull(page.middle(pixels), "no ink in \"${line.text}\"")
                val drawn = assertNotNull(moved.middle(pixels), "\"${line.text}\" is not drawn")
                looked++
                // Linux rounds each glyph sideways to a whole pixel, on the page and in the baked
                // strip alike: half a pixel each.
                assertTrue(
                    abs(there.x - drawn.x) <= 1f && abs(there.y - drawn.y) <= .5f,
                    "\"${line.text}\" moved by ${drawn.x - there.x}, ${drawn.y - there.y}",
                )
            }
            assertTrue(looked >= 8, "only $looked lines")
        }

    @Test
    fun theSwitchToTheBakedTextMovesNoRow() =
        with(bench) {
            val p = .62f
            val green = FloatArray(LeafSections) { 1f }
            val strips = render(null) { simple.at(p, sap = green).drawBodyStrips(it) }
            val baked = render(null) { simple.at(p, sap = green).drawBodyMask(it) }

            var looked = 0
            shape.page.lines.indices.forEach { index ->
                val line = shape.page.lines[index]
                if (line.kind != LeafKind.Body || line.section < 0) return@forEach
                val pixels = pixelsIn(strip(index, p), margin = 0f)
                if (strips.middle(pixels) == null) return@forEach
                assertNotNull(baked.middle(pixels), "\"${line.text}\" is not baked")
                looked++
                val (dx, dy) = shift(strips, baked, pixels)
                assertTrue(
                    abs(dx) <= .5f && abs(dy) <= .5f,
                    "\"${line.text}\" moved by $dx, $dy",
                )
            }
            assertTrue(looked > 25, "only $looked rows")
        }

    @Test
    fun headingsReadAtRestAlsoWhileAnotherIsChosen() =
        with(bench) {
            for (theme in Themes) {
                for (pointed in listOf(-1, 0, 3, 5)) {
                    for (painter in listOf(simple, shaded)) {
                        val sap = FloatArray(LeafSections)
                        if (pointed >= 0) sap[pointed] = .4f
                        val under =
                            render(null) {
                                painter.at(1f, theme, sap)
                                painter.drawBackground(it, 320f, 560f)
                                painter.drawBlade(it)
                                painter.drawVeins(it)
                            }
                        val words = render(null) { painter.drawText(it, 320f, 560f) }
                        for (index in shape.page.lines.indices) {
                            val line = shape.page.lines[index]
                            if (line.kind != LeafKind.Heading || line.section == pointed) continue
                            val letters =
                                pixelsIn(strip(index, 1f), margin = 0f).filter { (x, y) ->
                                    words[y * Width + x] ushr 24 > 90
                                }
                            assertTrue(letters.size > 30, "\"${line.text}\" is not drawn")
                            val mean = under.meanColour(letters)
                            val behind = Color(mean[0] / 255f, mean[1] / 255f, mean[2] / 255f)
                            val label =
                                mixColours(
                                    behind,
                                    theme.first.label,
                                    painter.headingAlpha(line.section),
                                )
                            val light = max(label.luminance(), behind.luminance())
                            val dark = min(label.luminance(), behind.luminance())
                            val contrast = (light + .05f) / (dark + .05f)
                            assertTrue(
                                contrast >= 4.5f,
                                "\"${line.text}\" is $contrast:1, dark ${theme.second}, " +
                                    "with section $pointed chosen",
                            )
                        }
                    }
                }
            }
        }

    @Test
    fun aMeshHoldsNoMoreCornersThanItsIndicesReach() {
        val shape = leafShapes(listOf(LeafSize(800f, 1280f))).single()

        val mesh = meshLeafCells(shape, growLeafVeins(shape).cells)

        assertTrue(mesh.vertices <= 65_535, "${mesh.vertices} corners")
    }
}
