package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private const val CameraDistance = 7f
private const val OpenHinge = 1.4311699f
private const val ClosedTilt = -.15f

// A unit is half a stone's width, in whatever the stone is drawn in.
internal data class GeodeLayout(
    val cell: Rect,
    val area: Rect,
    val restUnit: Float,
    val openUnit: Float,
    val cellRadius: Float,
    val areaRadius: Float,
)

internal fun geodeRestUnit(cell: Size): Float = minOf(cell.width * .315f, cell.height * .43f)

internal fun geodeOpenUnit(areaWidth: Float, dp: Float): Float = (areaWidth - 16f * dp) / 2.2f

// y is up here, unlike the screen's.
internal data class GeodeLight(val x: Float, val y: Float) {
    companion object {
        val Rest = GeodeLight(-.42f, .5f)
    }
}

internal data class GeodePose(
    val open: Float,
    val grow: Float,
    val hinge: Float,
    val unit: Float,
    val center: Offset,
    val tilt: Float,
    val tile: Rect,
    val radius: Float,
) {
    // On the opened page x is from its middle and y down from the hinge line.
    fun toScreen(face: Offset): Offset {
        val depth = abs(face.y)
        val scale = CameraDistance / (CameraDistance - depth * cos(hinge))
        val x = face.x * scale * unit
        val y = sign(face.y) * depth * sin(hinge) * scale * unit
        val c = cos(tilt)
        val s = sin(tilt)
        return Offset(center.x + c * x - s * y, center.y + s * x + c * y)
    }

    fun toFace(screen: Offset): Offset {
        val c = cos(tilt)
        val s = sin(tilt)
        val dx = (screen.x - center.x) / unit
        val dy = (screen.y - center.y) / unit
        val across = c * dx + s * dy
        val down = -s * dx + c * dy
        val away = abs(down)
        val sn = sin(hinge)
        val cs = cos(hinge)
        val below = away * cs + CameraDistance * sn
        val t = CameraDistance * sn / if (below == 0f) 1f else below
        return Offset(
            t * across,
            sign(down) * (CameraDistance * cs + t * (away * sn - CameraDistance * cs)),
        )
    }

    fun crystalAt(screen: Offset, slop: Float): Int {
        val face = toFace(screen)
        var found = -1
        var nearest = slop
        GeodeShape.crystals.forEachIndexed { i, crystal ->
            val reach = crystal.reach(face)
            if (reach < nearest) {
                nearest = reach
                found = i
            }
        }
        return found
    }
}

internal fun smoothStep(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// open passes 1 while the spring overshoots.
internal fun geodePose(open: Float, layout: GeodeLayout, rock: Float = 0f): GeodePose {
    val grow = smoothStep(.03f, 1f, open)
    val swing = 1f - (1f - open.coerceIn(0f, 1f)).pow(1.7f)
    return GeodePose(
        open = open,
        grow = grow,
        hinge = OpenHinge * swing + maxOf(0f, open - 1f) * .1f,
        unit = lerp(layout.restUnit, layout.openUnit, grow),
        center = lerp(layout.cell.center, layout.area.center, grow),
        tilt = lerp(ClosedTilt, 0f, smoothStep(0f, .8f, open)) + rock * (1f - grow),
        tile = lerp(layout.cell, layout.area, grow),
        radius = lerp(layout.cellRadius, layout.areaRadius, grow),
    )
}
