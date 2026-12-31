package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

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

// The side faces' width around a crystal's flat front, in stone units.
internal const val GeodeBevel = .034f

private const val LiftSides = 8
private const val PhotoCorner = 14f

// Where a lifted photo ends up, in px like area.
internal fun geodeLiftRect(area: Rect, dp: Float): Rect {
    val height = minOf(area.height - 92f * dp, (area.width - 40f * dp) * 1.25f)
    val width = height * .8f
    val center = Offset(area.center.x, area.top + (area.height - 56f * dp) / 2f)
    return Rect(Offset(center.x - width / 2f, center.y - height / 2f), Size(width, height))
}

// The corners of what eight cuts (nx, ny, d) leave, as x and y in turn.
internal fun geodeCutPolygon(planes: FloatArray, grow: Float = 0f): List<Offset> {
    var corners =
        listOf(Offset(-1e4f, -1e4f), Offset(1e4f, -1e4f), Offset(1e4f, 1e4f), Offset(-1e4f, 1e4f))
    for (i in 0 until planes.size / 3) {
        val nx = planes[3 * i]
        val ny = planes[3 * i + 1]
        val d = planes[3 * i + 2] + grow
        val kept = ArrayList<Offset>(corners.size + 1)
        for (at in corners.indices) {
            val a = corners[at]
            val b = corners[(at + 1) % corners.size]
            val here = a.x * nx + a.y * ny - d
            val there = b.x * nx + b.y * ny - d
            if (here <= 0f) kept += a
            if (here * there < 0f) kept += a + (b - a) * (here / (here - there))
        }
        corners = kept
    }
    return corners
}

// A crystal on its way out, in px: u is 0 in the stone and 1 as the flat photo. Its cuts slide from
// its own outline to the photo's sides and corners while it turns to face the viewer.
internal class GeodeLiftPose(
    val index: Int,
    val u: Float,
    val center: Offset,
    // Eight cuts as (nx, ny, d) around the centre.
    val planes: FloatArray,
    // The box the photo is drawn in, and how far down it the picture sits.
    val size: Size,
    val focus: Float,
    val bevel: Float,
    // The outline is squashed by squash along axis, the tilt it still has.
    val axis: Offset,
    val squash: Float,
    // The fold across the front: the line's normal and how far along it lies.
    val ridge: Offset,
    val ridgeAt: Float,
    val shadow: Float,
    // How many px one stone unit of the crystal's picture takes.
    val pictureScale: Float,
    val dp: Float,
) {
    val crystal: GeodeCrystal
        get() = GeodeShape.crystals[index]

    // From the outline, negative inside, of a point taken from the centre before the squash. With
    // inset at the bevel it is measured from the flat front instead.
    fun distance(x: Float, y: Float, inset: Float = 0f): Float {
        var first = -Float.MAX_VALUE
        var second = -Float.MAX_VALUE
        for (i in 0 until LiftSides) {
            val value = x * planes[3 * i] + y * planes[3 * i + 1] - planes[3 * i + 2]
            if (value > first) {
                second = first
                first = value
            } else {
                second = maxOf(second, value)
            }
        }
        val soft = (2f + 7f * u.coerceIn(0f, 1f)) * dp
        var from =
            first + maxOf(0f, 1f - abs(first - second) / soft) * soft * .25f * u.coerceIn(0f, 1f)
        val corner = PhotoCorner * dp
        val outX = abs(x) - size.width / 2f + corner
        val outY = abs(y) - size.height / 2f + corner
        val box = hypot(maxOf(outX, 0f), maxOf(outY, 0f)) + minOf(maxOf(outX, outY), 0f) - corner
        from = lerp(from, box, smoothStep(.55f, 1f, u))
        return from - bevel + inset
    }

    // Where a point before the squash lands on screen.
    fun toScreen(x: Float, y: Float): Offset {
        val along = (x * axis.x + y * axis.y) * (squash - 1f)
        return Offset(center.x + x + axis.x * along, center.y + y + axis.y * along)
    }

    // Points round the outline, before the squash, as x and y in turn.
    fun outline(into: FloatArray, inset: Float = 0f) {
        val count = into.size / 2
        for (i in 0 until count) {
            val angle = i * (2f * PI.toFloat() / count)
            val x = cos(angle)
            val y = sin(angle)
            var near = 0f
            var far = size.width + size.height
            repeat(14) {
                val middle = (near + far) / 2f
                if (distance(x * middle, y * middle, inset) < 0f) near = middle else far = middle
            }
            into[2 * i] = x * near
            into[2 * i + 1] = y * near
        }
    }
}

private fun wrapAngle(angle: Float): Float = atan2(sin(angle), cos(angle))

internal fun geodeLift(
    pose: GeodePose,
    index: Int,
    u: Float,
    into: Rect,
    dp: Float,
): GeodeLiftPose {
    val crystal = GeodeShape.crystals[index]
    val t = u.coerceIn(0f, 1f)
    val e = smoothStep(0f, 1f, t)
    val halfWidth = into.width / 2f
    val halfHeight = into.height / 2f
    fun sideAngle(i: Int) = i * (PI.toFloat() / 4f) - PI.toFloat()
    fun sideAt(i: Int) =
        when {
            i % 2 != 0 -> (halfWidth + halfHeight) * sqrt(.5f) - 5f * dp
            i % 4 != 0 -> halfHeight
            else -> halfWidth
        }
    val angles = FloatArray(LiftSides) { atan2(crystal.planes[3 * it + 1], crystal.planes[3 * it]) }
    // The turn of the photo's sides against the crystal's cuts that moves them least.
    var shift = 0
    var least = Float.MAX_VALUE
    for (s in 0 until LiftSides) {
        var sum = 0f
        for (i in 0 until LiftSides) {
            val turn = wrapAngle(sideAngle((i + s) % LiftSides) - angles[i])
            sum += turn * turn
        }
        if (sum < least) {
            least = sum
            shift = s
        }
    }
    val planes = FloatArray(LiftSides * 3)
    for (i in 0 until LiftSides) {
        val side = (i + shift) % LiftSides
        val angle = angles[i] + wrapAngle(sideAngle(side) - angles[i]) * e
        planes[3 * i] = cos(angle)
        planes[3 * i + 1] = sin(angle)
        planes[3 * i + 2] = lerp(crystal.planes[3 * i + 2] * pose.unit, sideAt(side), e)
    }
    var reachX = 0f
    var reachY = 0f
    for (corner in geodeCutPolygon(planes)) {
        reachX = maxOf(reachX, abs(corner.x))
        reachY = maxOf(reachY, abs(corner.y))
    }
    val focus = crystal.focus * (1f - e)
    val start = crystal.size.width * pose.unit
    val eased = exp(lerp(ln(start), ln(into.width), e))
    val covering =
        lerp(
            maxOf(reachX, reachY * .8f / (1f - 2f * abs(focus))) * 2f + 3f * dp,
            into.width,
            smoothStep(.7f, 1f, e),
        )
    val width = maxOf(eased, covering)
    val tilt = crystal.tilt
    val tilted = tilt.getDistance().takeIf { it > 0f } ?: 1f
    val arc = sin(PI.toFloat() * t)
    val turn = atan(tilted) * (1f - e) + arc * .42f
    val from = pose.toScreen(crystal.center)
    val here = (pose.toScreen(crystal.center + Offset(.01f, 0f)) - from).getDistance() / .01f
    val fold = crystal.random * 2f * PI.toFloat()
    return GeodeLiftPose(
        index = index,
        u = u,
        center = lerp(from, into.center, e) - Offset(0f, arc * 10f * dp),
        planes = planes,
        size = Size(width, width / .8f),
        focus = focus,
        bevel = lerp(GeodeBevel * pose.unit, 0f, smoothStep(.25f, 1f, t)),
        axis = tilt / tilted,
        squash = cos(turn),
        ridge = Offset(cos(fold), sin(fold)),
        ridgeAt = width * (.16f + .7f * e),
        shadow = (1f + 15f * e) * dp,
        pictureScale = lerp(here, width / crystal.size.width, smoothStep(0f, .3f, t)),
        dp = dp,
    )
}

// How much of the picture on the way out is already the full photo.
internal fun geodeFullShare(u: Float): Float = smoothStep(0f, .3f, u)
