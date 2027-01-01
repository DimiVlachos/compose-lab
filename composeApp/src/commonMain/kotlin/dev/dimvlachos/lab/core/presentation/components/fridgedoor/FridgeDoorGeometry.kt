package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.components.perspective.Homography
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The prototype's sizes: its px are dp here.
internal const val MaxAngle = 64f
internal const val RevealStrip = 7f
internal const val DoorDepth = 24f

// The eye that sees the door stands near the left side, so the gap shows early.
private const val EyeAcross = .12f
private const val EyeDown = .46f
private const val EyeAway = 3.05f

// The room's own camera, which the pictures were traced with: 900 in front of the door's plane.
private const val RoomEyeAcross = .36f
private const val RoomEyeDown = .43f
private const val RoomEyeAway = 900f
private const val JarDepth = 66f
private const val BackDepth = 250f
private const val RoomOverlap = 14f
private const val RoomSide = 8f

private const val EdgeInset = .4f

// Further than the door ever swings, so a finger past the stop still finds its angle.
private const val SearchAngle = 73f
private const val NearestRadius = 20f

private const val JarInset = 47f
private const val ItemInset = 8f
private const val ItemClearOfDoor = 4f
private const val LastItem = 4
private const val BarHeight = 52f
private const val TitleHeight = 71f
private const val PageFoot = 26f
private const val Foot = 42f
private const val WideFoot = 38f
private const val RowHeight = 60f
private const val PhotoGap = 4f
private const val WidePhotoFoot = 8f
private const val JarHalfWidth = 28f
private const val BladeWidth = 12f

private val ShelfClearances = floatArrayOf(52f, 50f, 58f, 44f, 46f)
private val WideShelfClearances = floatArrayOf(58f, 46f)

private val MarkHeights = floatArrayOf(19f, 24f, 19f, 18f, 21f)

internal class FridgeDoorLayout(val width: Float, val height: Float, bottomInset: Float = 0f) {
    val wide = isWideStage(width.dp, height.dp)
    val doorWidth = width - RevealStrip
    val eyeAcross = width * EyeAcross
    val jarScale: Float
    val shelves: FloatArray
    val column: Float
    val cutsX: FloatArray
    val cutsY: FloatArray
    val top: Float
    val rowHeight: Float
    val homeRows: Int
    val photoHeight: Float

    init {
        if (wide) {
            val row = (height - 12f - max(WideFoot, bottomInset)) / 2f
            top = 12f
            rowHeight = row
            homeRows = Int.MAX_VALUE
            photoHeight = max(0f, height - BarHeight - TitleHeight - WidePhotoFoot - bottomInset)
            jarScale = ((row - 34f) / 62f).coerceIn(.9f, 1f)
            shelves = floatArrayOf(row + 12f, row * 2f + 12f)
            column = (screenX(doorWidth, MaxAngle, DoorDepth) - 18f) / 3f
        } else {
            top = (height * .165f).coerceIn(96f, 128f)
            val row = (height - max(Foot, bottomInset) - top) / 5f
            rowHeight = row
            val room = height - BarHeight - TitleHeight - max(PageFoot, bottomInset)
            homeRows = floor((room - width * .5f) / RowHeight).toInt().coerceIn(3, 5)
            photoHeight = max(0f, min(room - homeRows * RowHeight - PhotoGap, width * .82f))
            jarScale = (row / 88f).coerceIn(1f, 1.3f)
            shelves = FloatArray(5) { top + row * (it + 1) }
            column = 0f
        }
        cutsX = cutsAcross()
        cutsY = cutsDown()
    }

    fun screenX(radius: Float, angle: Float, depth: Float = 0f, shift: Float = 0f): Float {
        val sin = sin(radians(angle))
        val cos = cos(radians(angle))
        val away = width * EyeAway
        val x = width + shift - radius * cos - depth * sin
        val nearer = radius * sin - depth * cos
        return eyeAcross + (x - eyeAcross) * away / (away - nearer)
    }

    fun angleFor(radius: Float, x: Float): Float {
        var low = 0f
        var high = SearchAngle
        repeat(22) {
            val middle = (low + high) / 2f
            if (screenX(radius, middle) < x) low = middle else high = middle
        }
        return (low + high) / 2f
    }

    fun radiusAt(x: Float, angle: Float): Float {
        var low = NearestRadius
        var high = doorWidth
        repeat(20) {
            val middle = (low + high) / 2f
            if (screenX(middle, angle) > x) low = middle else high = middle
        }
        return (low + high) / 2f
    }

    fun pageProjection(angle: Float, shift: Float, density: Float, out: FloatArray): FloatArray {
        val sin = sin(radians(angle))
        val cos = cos(radians(angle))
        return seen(
            x = width + shift - width * cos,
            z = -width * sin,
            ux = cos,
            uz = sin,
            density = density,
            out = out,
        )
    }

    fun edgeProjection(angle: Float, shift: Float, density: Float, out: FloatArray): FloatArray {
        val sin = sin(radians(angle))
        val cos = cos(radians(angle))
        val radius = doorWidth - EdgeInset
        return seen(
            x = width + shift - radius * cos,
            z = -radius * sin,
            ux = -sin,
            uz = cos,
            density = density,
            out = out,
        )
    }

    private fun seen(
        x: Float,
        z: Float,
        ux: Float,
        uz: Float,
        density: Float,
        out: FloatArray,
    ): FloatArray =
        Homography.of(
            ox = x * density,
            oy = 0f,
            oz = z * density,
            ux = ux,
            uy = 0f,
            uz = uz,
            vx = 0f,
            vy = 1f,
            vz = 0f,
            cx = eyeAcross * density,
            cy = height * EyeDown * density,
            perspective = width * EyeAway * density,
            out = out,
        )

    private fun radians(degrees: Float): Float = degrees * (PI.toFloat() / 180f)

    fun shelfOf(item: Int): Float = shelves[if (wide) item / 3 else item]

    fun jarX(item: Int): Float =
        if (wide) JarInset + column * (item % 3) else JarInset * (1f + (jarScale - 1f) * .8f)

    fun itemLeft(item: Int): Float =
        if (wide) markX(item) - JarHalfWidth * jarScale - ItemClearOfDoor else ItemInset

    fun itemWidth(item: Int): Float {
        val beside = wide && item % 3 < 2 && item < LastItem
        val end =
            if (beside) itemLeft(item + 1)
            else screenX(doorWidth, MaxAngle, DoorDepth) - ItemClearOfDoor
        return end - itemLeft(item)
    }

    fun markX(item: Int): Float = roomX(jarX(item), JarDepth)

    fun markY(item: Int): Float = roomY(shelfOf(item) - MarkHeights[item] * jarScale, JarDepth)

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
