@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan

internal const val BodyColumns = 12
internal const val BodyRows = 32
private const val TableColumns = 24
private const val TableRows = 10
private const val CardCorner = 26f

// How far past its sides and foot the strip's wall runs on, in dp.
internal data class WallOverrun(val left: Float = 0f, val right: Float = 0f, val foot: Float = 0f)

// A grid of textured triangles, [columns] by [rows] quads.
private class Mesh(val columns: Int, val rows: Int) {
    val count = (columns + 1) * (rows + 1)
    val positions = FloatArray(count * 2)
    val texels = FloatArray(count * 2)
    val colours = IntArray(count) { -1 }
    val indices = ShortArray(columns * rows * 6)
    var corners = 0

    fun quads(wanted: (first: Int) -> Boolean = { true }) {
        corners = 0
        for (j in 0 until rows) {
            for (i in 0 until columns) {
                val a = j * (columns + 1) + i
                if (!wanted(a)) continue
                for (n in
                    intArrayOf(a, a + 1, a + columns + 2, a, a + columns + 2, a + columns + 1)) {
                    indices[corners++] = n.toShort()
                }
            }
        }
    }

    // Inline: Android 12 with JIT only can leave small functions interpreted for a whole process.
    inline fun set(vertex: Int, x: Float, y: Float) {
        positions[vertex * 2] = x
        positions[vertex * 2 + 1] = y
    }

    inline fun texel(vertex: Int, x: Float, y: Float) {
        texels[vertex * 2] = x
        texels[vertex * 2 + 1] = y
    }

    fun DrawScope.draw(paint: Paint) {
        drawIntoCanvas {
            drawTriangles(it, positions, texels, colours, count, indices, corners, paint)
        }
    }
}

// Draws the strip above the card, back to front: wall, light, row, glass, ink in the water. It is
// made for one size and one theme; [art] is null until their first bake lands.
internal class WaterGlassPainter(
    private val plan: GlassPlan,
    private val stageWidth: Float,
    private val density: Float,
    private val colors: WaterGlassColors,
    private val art: GlassArt?,
    private val row: GlassRow?,
    private val overrun: WallOverrun = WallOverrun(),
) {
    // The pictures may be for the size before this one, shown scaled until the new ones land.
    private val bottom = (plan.cardTop + max(CardCorner, overrun.foot)) * density

    private val wall: Brush =
        // Mirrored past the strip: a clamped column would draw its noise out into lines.
        art?.let { ShaderBrush(ImageShader(it.wall, TileMode.Mirror, TileMode.Repeated)) }
            ?: Brush.horizontalGradient(
                colorStops =
                    Array(17) {
                        val (red, green, blue) = wallColour(colors, it / 16f)
                        it / 16f to Color(red, green, blue)
                    },
                startX = 0f,
                endX = stageWidth * density,
            )

    private val shadow =
        Brush.verticalGradient(
            0f to colors.cast.copy(alpha = 0f),
            .5f to colors.cast.copy(alpha = colors.cast.alpha / 2),
            1f to colors.cast,
            startY = (plan.cardTop - 10) * density,
            endY = (plan.cardTop + 18) * density,
        )

    private val table = Mesh(TableColumns, TableRows)
    private val body = Mesh(BodyColumns, BodyRows)
    private val ink = art?.let { Mesh(it.map.columns - 1, it.map.rows - 1) }
    private val letters = row?.let { Mesh(1, 2 * it.pieces.size - 1) }

    private val tablePaint = art?.let { textured(smoothImageShader(it.table)) }
    private val leftPaint = art?.let { textured(smoothImageShader(it.left)) }
    private val rightPaint = art?.let { textured(smoothImageShader(it.right)) }
    private val inkPaint = row?.let { textured(smoothImageShader(it.water)) }
    private val sheetPaint = row?.let { textured(smoothImageShader(it.sheet)) }

    init {
        table.quads()
        body.quads()
        if (art != null) {
            for (j in 0..TableRows) {
                for (i in 0..TableColumns) {
                    table.texel(
                        j * (TableColumns + 1) + i,
                        i.toFloat() / TableColumns * art.table.width,
                        j.toFloat() / TableRows * art.table.height,
                    )
                }
            }
            for (j in 0..BodyRows) {
                for (i in 0..BodyColumns) {
                    body.texel(
                        j * (BodyColumns + 1) + i,
                        i.toFloat() / BodyColumns * art.left.width,
                        j.toFloat() / BodyRows * art.left.height,
                    )
                }
            }
            val map = art.map
            map.ink.copyInto(ink!!.colours)
            // A quad is drawn only where all its corners find the wall, and not where two of them
            // look at far apart places on it.
            ink.quads { a ->
                val below = a + map.columns
                intArrayOf(a, a + 1, below, below + 1).all { map.ink[it] != 0 } &&
                    abs(map.sees[a * 2] - map.sees[a * 2 + 2]) <= art.plan.radius * 1.2f
            }
        }
        if (row != null) layLetters(row, letters!!)
    }

    // A quad of its own for each piece, in a strip of which every other quad is left out.
    private fun layLetters(row: GlassRow, mesh: Mesh) {
        row.cells.forEachIndexed { i, cell ->
            val at = i * 4
            mesh.texel(at, cell.left.toFloat(), cell.top.toFloat())
            mesh.texel(at + 1, cell.right.toFloat(), cell.top.toFloat())
            mesh.texel(at + 2, cell.left.toFloat(), cell.bottom.toFloat())
            mesh.texel(at + 3, cell.right.toFloat(), cell.bottom.toFloat())
        }
        mesh.quads { a -> a % 4 == 0 }
    }

    private fun textured(source: Shader) = Paint().apply { shader = source }

    fun DrawScope.paint(q: Float, tilt: Float, ripple: Float, phase: Float, reveal: Float) {
        drawWall()
        drawTable(q, tilt, ripple, phase, reveal)
        drawRow(q)
        drawGlass(q, tilt, ripple, phase, reveal)
        drawInk(q, reveal)
    }

    fun DrawScope.drawWall() {
        val across = stageWidth * density
        // The old size's picture is the only one to show until the new one lands.
        val stretch =
            art?.wall?.width?.takeIf { it != ceil(across).toInt() }?.let { across / it } ?: 1f
        scale(stretch, 1f, Offset.Zero) {
            val past = (overrun.left + overrun.right) * density
            drawRect(
                wall,
                Offset(-overrun.left * density / stretch, 0f),
                Size((across + past) / stretch, bottom),
            )
        }
    }

    fun DrawScope.drawShadow() {
        drawRect(
            shadow,
            Offset(0f, (plan.cardTop - 10) * density),
            Size(stageWidth * density, 28 * density),
        )
    }

    fun DrawScope.drawTable(q: Float, tilt: Float, ripple: Float, phase: Float, reveal: Float) {
        val art = art ?: return
        val paint = tablePaint ?: return
        val radius = plan.radius
        val middle = plan.glassAt(q)
        // In radii of the size it was baked for, so that it scales to this one.
        val wide = art.table.width / TableScale.toFloat() / art.plan.radius
        val deep = art.table.height / TableScale.toFloat() / art.plan.radius
        val dx = sin(SunAzimuth)
        val dy = -cos(SunAzimuth)
        val cot = 1 / tan(SunElevation)
        val foot = plan.foot
        for (j in 0..TableRows) {
            val fy = (TableRise - deep * j / TableRows) / SinLift
            for (i in 0..TableColumns) {
                val fx = TableLeft + wide * i / TableColumns
                var x = fx
                var y = fy
                if (tilt != 0f || ripple != 0f) {
                    val along = fx * dx + fy * dy
                    val off = -fx * dy + fy * dx
                    val far = bell((along - 3.5f) / 1.3f) * bell(off / 1.2f)
                    val near = bell(along - 1.9f) * bell(off)
                    val bend =
                        tilt * off * cot * far +
                            ripple * .9f * sin(off * 9 - phase) * (near + far * .6f)
                    val swell = tilt * .5f * near
                    x = fx + dx * bend - dy * swell
                    y = fy + dy * bend + dx * swell
                }
                table.set(
                    j * (TableColumns + 1) + i,
                    (middle + x * radius) * density,
                    (foot - y * radius * SinLift) * density,
                )
            }
        }
        paint.alpha = reveal
        with(table) { draw(paint) }
    }

    private inline fun bell(x: Float) = exp(-x * x)

    fun DrawScope.drawRow(q: Float) {
        val row = row ?: return
        val mesh = letters ?: return
        val from = plan.rowAt(q)
        for (i in row.pieces.indices) {
            val piece = row.pieces[i]
            val cell = row.cells[i]
            val open = plan.opened(piece.side, from + piece.x + piece.width / 2, piece.width, q)
            val at = i * 4
            if (open < .012f) {
                for (corner in 0 until 4) mesh.set(at + corner, 0f, 0f)
                continue
            }
            val left = snapped(from + piece.x, density, q)
            val top = snapped(piece.top, density, 0f) - CellPadding
            val centre = left + piece.width * density / 2
            val x0 = lerp(centre, left - CellPadding, open)
            val x1 = lerp(centre, left - CellPadding + cell.width, open)
            mesh.set(at, x0, top)
            mesh.set(at + 1, x1, top)
            mesh.set(at + 2, x0, top + cell.height)
            mesh.set(at + 3, x1, top + cell.height)
        }
        with(mesh) { draw(sheetPaint!!) }
    }

    fun glassMesh(q: Float, tilt: Float, ripple: Float, phase: Float): FloatArray {
        layGlass(q, tilt, ripple, phase)
        return body.positions.copyOf()
    }

    private fun layGlass(q: Float, tilt: Float, ripple: Float, phase: Float) {
        val art = art ?: return
        val radius = art.plan.radius
        val wide = art.left.width / (art.scale * radius)
        val high = art.left.height / (art.scale * radius)
        val line = WaterLine * CosLift
        val middle = plan.glassAt(q)
        val size = plan.radius
        val foot = plan.foot
        for (j in 0..BodyRows) {
            val y = PictureTop - high * j / BodyRows
            val near =
                if (y > line) smooth(line + .62f, line + .22f, y)
                else smooth(line - .75f, line - .22f, y)
            for (i in 0..BodyColumns) {
                val x = wide * (i.toFloat() / BodyColumns - .5f)
                val slosh = tilt * x + ripple * .08f * sin(abs(x) * 13 - phase)
                body.set(
                    j * (BodyColumns + 1) + i,
                    (middle + x * size) * density,
                    (foot - (y + slosh * near * CosLift) * size) * density,
                )
            }
        }
    }

    fun DrawScope.drawGlass(q: Float, tilt: Float, ripple: Float, phase: Float, reveal: Float) {
        val left = leftPaint ?: return
        val right = rightPaint ?: return
        layGlass(q, tilt, ripple, phase)
        left.alpha = reveal
        with(body) { draw(left) }
        // The picture of the glass standing on the right comes in as it gets there.
        val here = smooth(0f, 1f, plan.glassAt(q) / stageWidth)
        val first = smooth(0f, 1f, plan.first / stageWidth)
        val last = smooth(0f, 1f, (plan.first + plan.travel) / stageWidth)
        val share = ((here - first) / (last - first)).coerceIn(0f, 1f)
        if (share > 0f) {
            right.alpha = share * reveal
            with(body) { draw(right) }
        }
    }

    fun DrawScope.drawInk(q: Float, reveal: Float) {
        val art = art ?: return
        val mesh = ink ?: return
        val paint = inkPaint ?: return
        val map = art.map
        val middle = plan.glassAt(q)
        val aim = plan.aim(q)
        val from = plan.rowAt(q)
        val scaled = plan.radius / art.plan.radius
        val foot = plan.foot
        val sheetTop = plan.sheetTop
        val at = map.at
        val sees = map.sees
        for (n in 0 until mesh.count) {
            mesh.set(
                n,
                (middle + at[n * 2] * scaled) * density,
                (foot - at[n * 2 + 1] * scaled) * density,
            )
            val across = aim + sees[n * 2] * scaled
            val down = foot - sees[n * 2 + 1] * scaled
            mesh.texel(
                n,
                WaterMargin + (across - from) * WaterScale,
                WaterMargin + (down - sheetTop) * WaterScale,
            )
        }
        paint.alpha = reveal
        with(mesh) { draw(paint) }
    }
}
