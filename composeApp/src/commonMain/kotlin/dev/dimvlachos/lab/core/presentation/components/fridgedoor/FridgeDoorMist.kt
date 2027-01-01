package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TileSize = 256

internal const val MistColumns = 10
private const val MistRows = 16
private const val Points = (MistColumns + 1) * (MistRows + 1)

internal class MistMesh {
    val positions = FloatArray(Points * 2)
    val texels = FloatArray(Points * 2)
    val colours = IntArray(Points)
    private val seen = ShortArray(indices.size)

    // Most of a sheet is clear, and a clear triangle still costs the GPU every pixel it covers.
    fun draw(canvas: Canvas, paint: Paint) {
        var count = 0
        for (k in indices.indices step 3) {
            val a = indices[k]
            val b = indices[k + 1]
            val c = indices[k + 2]
            if ((colours[a.toInt()] or colours[b.toInt()] or colours[c.toInt()]) ushr 24 == 0) {
                continue
            }
            seen[count++] = a
            seen[count++] = b
            seen[count++] = c
        }
        if (count > 0) {
            drawTriangles(canvas, positions, texels, colours, Points, seen, count, paint)
        }
    }
}

internal class FridgeDoorMistShape(width: Float, private val height: Float) {
    // The mist's own unit, so that it keeps its shape on a wide stage.
    private val unit = min(width, .52f * height)
    val curtain = MistMesh()
    val pool = MistMesh()

    fun shape(gap: Float, amount: Float, time: Float, fall: Float, tint: Int) {
        val x = gap / unit
        val foot = height / unit

        lay(curtain, x - .55f, 0f, x + .5f, foot) { i, sx, sy ->
            val y = sy / foot
            val across = swayAcross(sx, sy, time)
            val off = sx - x + .035f - across * .05f * y
            val wide = .035f + .15f * y * y
            val body =
                exp(-off * off / (wide * wide)) *
                    smooth(-.05f, .45f, y) *
                    smooth(fall * 1.3f + .05f, fall * 1.3f - .35f, y)
            curtain.point(
                i,
                u = sx - x + .3f + across * .05f + time * .004f,
                v = sy * .5f + swayDown(sx, sy, time) * .03f - time * .115f,
                alpha = 1f - exp(-1.55f * 3f * amount * body),
                tint = tint,
            )
        }

        lay(pool, 0f, foot - .5f, x + .7f, foot) { i, sx, sy ->
            val across = swayAcross(sx, sy, time)
            val down = swayDown(sx, sy, time)
            val top = foot - .10f - .26f * amount - .09f * (down + .3f)
            val body =
                smooth(top, foot + .02f, sy) *
                    smooth(x + .05f + .42f * amount, x - .12f, sx + across * .12f) *
                    smooth(.5f, 1.1f, fall)
            pool.point(
                i,
                u = sx * .62f + across * .05f + .4f - time * .04f,
                v = sy * .85f + down * .04f - time * .018f,
                alpha = 1f - exp(-1.55f * 4f * amount * body),
                tint = tint,
            )
        }
    }

    private inline fun lay(
        mesh: MistMesh,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        point: (i: Int, x: Float, y: Float) -> Unit,
    ) {
        var i = 0
        for (row in 0..MistRows) {
            val y = lerp(top, bottom, row / MistRows.toFloat())
            for (column in 0..MistColumns) {
                val x = lerp(left, right, column / MistColumns.toFloat())
                mesh.positions[2 * i] = x * unit
                mesh.positions[2 * i + 1] = y * unit
                point(i, x, y)
                i++
            }
        }
    }

    // A texel's centre is half a pixel in.
    private fun MistMesh.point(i: Int, u: Float, v: Float, alpha: Float, tint: Int) {
        texels[2 * i] = u * TileSize + .5f
        texels[2 * i + 1] = v * TileSize + .5f
        colours[i] = ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or tint
    }

    private fun swayAcross(x: Float, y: Float, time: Float): Float =
        sin(y * 5.1f + time * .9f) * .5f + sin(y * 9.7f - time * .6f + x * 4f) * .3f

    private fun swayDown(x: Float, y: Float, time: Float): Float =
        sin(x * 6.3f - time * .7f) * .5f + sin(x * 3.1f + y * 5f + time * .5f) * .3f
}

private val indices: ShortArray =
    ShortArray(MistColumns * MistRows * 6).also {
        var k = 0
        for (row in 0 until MistRows) {
            for (column in 0 until MistColumns) {
                val a = row * (MistColumns + 1) + column
                val c = a + MistColumns + 1
                for (corner in intArrayOf(a, a + 1, c, a + 1, c + 1, c)) {
                    it[k++] = corner.toShort()
                }
            }
        }
    }

internal fun mistTile(): FloatArray {
    var seed = 97L
    fun next(): Float {
        seed = seed * 16807L % 2147483647L
        return (seed / 2147483647.0).toFloat()
    }
    fun octaves(vararg cells: Int) = cells.map { Lattice(it, FloatArray(it * it) { next() }) }
    val cloud = octaves(4, 8, 16)
    val shiftX = octaves(2, 4)
    val shiftY = octaves(2, 4)
    return FloatArray(TileSize * TileSize) {
        val x = (it % TileSize) / TileSize.toFloat()
        val y = (it / TileSize) / TileSize.toFloat()
        val dx = shiftX.fractal(x, y) - .5f
        val dy = shiftY.fractal(x, y) - .5f
        smooth(.34f, .68f, cloud.fractal(x + dx * .24f, y + dy * .24f))
    }
}

private class Lattice(val cells: Int, private val values: FloatArray) {
    fun at(x: Float, y: Float): Float {
        val left = floor(x).toInt()
        val top = floor(y).toInt()
        val fx = x - left
        val fy = y - top
        val u = fx * fx * (3f - 2f * fx)
        val v = fy * fy * (3f - 2f * fy)
        return lerp(
            lerp(value(left, top), value(left + 1, top), u),
            lerp(value(left, top + 1), value(left + 1, top + 1), u),
            v,
        )
    }

    private fun value(i: Int, j: Int): Float = values[j.mod(cells) * cells + i.mod(cells)]
}

private val OctaveWeights = floatArrayOf(1f, .55f, .25f)

private fun List<Lattice>.fractal(x: Float, y: Float): Float {
    var sum = 0f
    var total = 0f
    forEachIndexed { i, lattice ->
        sum += OctaveWeights[i] * lattice.at(x * lattice.cells, y * lattice.cells)
        total += OctaveWeights[i]
    }
    return sum / total
}

internal fun fridgeMistImage(): ImageBitmap {
    val tile = mistTile()
    val pixels = IntArray(tile.size) { ((tile[it] * 255f).roundToInt() shl 24) or 0xffffff }
    return imageBitmapOf(pixels, TileSize, TileSize)
}

internal suspend fun loadFridgeMist(): ImageBitmap =
    withContext(Dispatchers.Default) { fridgeMistImage().also { it.prepareToDraw() } }

// Blends between the tile's pixels as it repeats: Compose's own ImageShader takes the nearest one
// on Skia, which would show the tile's pixels in the mist.
internal expect fun repeatingShader(tile: ImageBitmap): Shader

internal fun Modifier.fridgeMist(
    colors: FridgeDoorColors,
    pose: FridgeDoorPose,
    tile: () -> ImageBitmap?,
): Modifier = drawWithCache {
    val layout = FridgeDoorLayout(size.width / density, size.height / density)
    val shape = FridgeDoorMistShape(layout.width, layout.height)
    val paint = tile()?.let { Paint().apply { shader = repeatingShader(it) } }
    onDrawWithContent {
        drawContent()
        val amount = pose.mist
        if (paint == null || amount <= 0f) return@onDrawWithContent
        val angle = pose.angle
        val shift = pose.pull * PullShift
        val front = layout.screenX(layout.doorWidth, angle, shift = shift)
        val back = layout.screenX(layout.doorWidth, angle, DoorDepth, shift)
        shape.shape(
            gap = (front + back) / 2f,
            amount = amount,
            time = pose.mistTime,
            fall = pose.fall,
            tint = mistTint(colors.mist, pose.light),
        )
        scale(density, Offset.Zero) {
            drawIntoCanvas { canvas ->
                shape.curtain.draw(canvas, paint)
                shape.pool.draw(canvas, paint)
            }
        }
    }
}

private fun mistTint(colour: Color, light: Float): Int {
    val lit = lerp(.52f, 1f, light) * .97f
    return Color(colour.red * lit, colour.green * lit, colour.blue * lit).toArgb() and 0xffffff
}

private fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
