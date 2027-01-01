package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The prototype's sizes: its px are dp here.
internal const val MaxAngle = 64f
internal const val RevealStrip = 7f
internal const val DoorDepth = 24f

// The eye that sees the door stands near the left side, so the gap shows early.
private const val EyeAcross = .12f
private const val EyeAway = 3.05f

// The room's own camera, which the pictures were traced with: 900 in front of the door's plane.
private const val RoomEyeAcross = .36f
private const val RoomEyeDown = .43f
private const val RoomEyeAway = 900f
private const val JarDepth = 66f
private const val BackDepth = 250f
private const val RoomOverlap = 14f
private const val RoomSide = 8f

private const val JarInset = 47f
private const val JarHalfWidth = 28f
private const val BladeWidth = 12f

private val ShelfClearances = floatArrayOf(52f, 50f, 58f, 44f, 46f)
private val WideShelfClearances = floatArrayOf(58f, 46f)

/**
 * The fridge on a stage of [width] x [height] dp: its shelves, its jars, and where the traced
 * picture of the inside is cut so that it stretches to the stage. A wide stage has two shelves,
 * three jars over two.
 */
internal class FridgeDoorLayout(val width: Float, val height: Float) {
    val wide = isWideStage(width.dp, height.dp)
    val doorWidth = width - RevealStrip
    val jarScale: Float
    val shelves: FloatArray
    val column: Float
    val cutsX: FloatArray
    val cutsY: FloatArray

    init {
        if (wide) {
            val row = (height - 50f) / 2f
            jarScale = ((row - 34f) / 62f).coerceIn(.9f, 1f)
            shelves = floatArrayOf(row + 12f, row * 2f + 12f)
            column = (screenX(doorWidth, MaxAngle, DoorDepth) - 18f) / 3f
        } else {
            val top = (height * .165f).coerceIn(96f, 128f)
            val row = (height - 42f - top) / 5f
            jarScale = (row / 88f).coerceIn(1f, 1.3f)
            shelves = FloatArray(5) { top + row * (it + 1) }
            column = 0f
        }
        cutsX = cutsAcross()
        cutsY = cutsDown()
    }

    fun screenX(radius: Float, angle: Float, depth: Float = 0f, shift: Float = 0f): Float {
        val turn = angle * (PI.toFloat() / 180f)
        val sin = sin(turn)
        val cos = cos(turn)
        val eye = width * EyeAcross
        val away = width * EyeAway
        val x = width + shift - radius * cos - depth * sin
        val nearer = radius * sin - depth * cos
        return eye + (x - eye) * away / (away - nearer)
    }

    fun shelfOf(item: Int): Float = shelves[if (wide) item / 3 else item]

    fun jarX(item: Int): Float =
        if (wide) JarInset + column * (item % 3) else JarInset * (1f + (jarScale - 1f) * .8f)

    private fun roomX(x: Float, depth: Float): Float {
        val eye = width * RoomEyeAcross
        return eye + (x - eye) * RoomEyeAway / (depth + RoomEyeAway)
    }

    private fun roomY(y: Float, depth: Float): Float {
        val eye = height * RoomEyeDown
        return eye + (y - eye) * RoomEyeAway / (depth + RoomEyeAway)
    }

    // The lamp strip and the jars keep their proportions; the walls between them stretch.
    private fun cutsAcross(): FloatArray {
        val cuts = mutableListOf(0f, BladeWidth)
        val half = JarHalfWidth * jarScale
        for (item in 0 until if (wide) 3 else 1) {
            val centre = roomX(jarX(item), JarDepth)
            cuts += max(BladeWidth + .5f, centre - half)
            cuts += centre + half
        }
        cuts += roomX(width + RoomSide, BackDepth)
        cuts += width
        return cuts.toFloatArray()
    }

    private fun cutsDown(): FloatArray {
        val cuts = mutableListOf(0f, roomY(-RoomOverlap, BackDepth))
        val clearances = if (wide) WideShelfClearances else ShelfClearances
        shelves.forEachIndexed { i, shelf ->
            val foot = min(roomY(shelf, JarDepth), shelf)
            cuts += foot - clearances[i] * jarScale * RoomEyeAway / (JarDepth + RoomEyeAway) - 1f
            cuts += foot - 2f * jarScale
            cuts += shelf + 6f
        }
        cuts += if (wide) roomY(height + RoomOverlap, BackDepth) else height - 1f
        cuts += height
        return cuts.toFloatArray()
    }
}
