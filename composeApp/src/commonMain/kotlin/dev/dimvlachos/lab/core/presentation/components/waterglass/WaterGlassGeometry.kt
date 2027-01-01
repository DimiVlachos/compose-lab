package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

// The prototype's phone has a status bar of this height, which the demo's stage does not.
private const val StatusBar = 34f
private const val RimAboveFoot = 3.77f
private const val LightBelowFoot = 1.32f
private const val SmallestRadius = 24f
private const val SmallestName = .6f

internal class GlassPlan(
    val radius: Float,
    val height: Float,
    val foot: Float,
    val first: Float,
    val travel: Float,
    val rowFrom: Float,
    val rowTo: Float,
    val rowWidth: Float,
    val scale: Float,
    val cardTop: Float,
) {
    val width: Float
        get() = 2 * first + travel

    val top: Float
        get() = foot - height

    val nameSize: Float
        get() = 25 * scale * (rowWidth / (236 * scale)).coerceIn(.9f, 1.04f)

    val smallSize: Float
        get() = 13 * min(scale, 1.1f)

    val arrowWidth: Float
        get() = 34 * scale

    // The middle of the names' line, and of the airports' below it.
    val nameLine: Float
        get() = foot - height * .47f

    val smallLine: Float
        get() = nameLine + nameSize * .5f + 14 * scale

    // The part of the screen that holds the row, which the water looks at.
    val sheetTop: Float
        get() = nameLine - 26 * scale

    val sheetHeight: Float
        get() = 76 * scale

    fun glassAt(q: Float): Float = first + travel * q

    fun rowAt(q: Float): Float = lerp(rowFrom, rowTo, q)

    // From the row's left edge, centred between names [left] and [right] wide.
    fun arrowLeft(left: Float, right: Float): Float = (left + rowWidth - right) / 2 - arrowWidth / 2

    // Where the water looks, so that it holds the mirror of the row.
    fun aim(q: Float): Float = 2 * (rowAt(q) + rowWidth / 2) - glassAt(q)

    // A letter closes to nothing at the rim: mirrored on the water's side, readable on the other.
    fun opened(side: Int, centre: Float, across: Float, q: Float): Float {
        val rim = radius * .95f
        val d = if (side == 1) glassAt(q) - rim - centre else centre - glassAt(q) - rim
        return smooth(0f, across / 2 + 9, d)
    }

    fun onGlass(x: Float, y: Float, q: Float): Boolean {
        if (y <= top - 14 || y >= foot + 18) return false
        val middle = glassAt(q)
        val reach = radius + 14
        val left = if (q < .001f) 0f else middle - reach
        val right = if (q > .999f) width else middle + reach
        return x >= left && x <= right
    }

    fun restingBox(side: Int): Rect =
        if (side == 0) Rect(0f, top - 14, first + radius, foot + 18)
        else Rect(first + travel - radius, top - 14, width, foot + 18)
}

internal class RowFit(val scale: Float, val leftWidth: Float, val rightWidth: Float)

internal fun glassPlan(width: Float, height: Float): GlassPlan {
    val k = widthScale(width)
    val tall = ((height + StatusBar - 588) / 256).coerceIn(0f, 1f)
    val radius = 38 * k
    val foot = 92 + 10 * tall + radius * 3.5f - StatusBar
    val cardTop = round(foot + StatusBar + 54 * k + 8 * tall) - StatusBar
    return plan(width, radius, foot, k, cardTop)
}

// A wide stage's pane fits the glass and its light into its height, under the title.
internal fun wideGlassPlan(width: Float, height: Float, titleFoot: Float): GlassPlan {
    val k = widthScale(width)
    val fits = (height - titleFoot - 6) / (RimAboveFoot + LightBelowFoot)
    val radius = max(SmallestRadius, min(38 * k, fits))
    return plan(width, radius, titleFoot + 6 + RimAboveFoot * radius, k, height)
}

private fun widthScale(width: Float) = (width / 360).coerceIn(.94f, 1.2f)

private fun plan(width: Float, radius: Float, foot: Float, k: Float, cardTop: Float): GlassPlan {
    val first = max(56f, 18 + radius)
    val rowFrom = first + radius + 12
    return GlassPlan(
        radius = radius,
        height = radius * 3.5f,
        foot = foot,
        first = first,
        travel = width - 2 * first,
        rowFrom = rowFrom,
        rowTo = 18f,
        rowWidth = width - 18 - rowFrom,
        scale = k,
        cardTop = cardTop,
    )
}

// The two names, [left] and [right] wide at full size, share one size.
internal fun rowFit(plan: GlassPlan, left: Float, right: Float): RowFit {
    val gap = 8 * plan.scale
    val room = plan.rowWidth - plan.arrowWidth - 2 * gap
    val scale = (room / (left + right)).coerceIn(SmallestName, 1f)
    var a = left * scale
    var b = right * scale
    if (a + b > room) {
        val half = room / 2
        when {
            a <= half -> b = room - a
            b <= half -> a = room - b
            else -> {
                a = half
                b = half
            }
        }
    }
    return RowFit(scale, a, b)
}

// Each text rolls over by one line on its own part of the glass's way.
internal fun rollProgress(q: Float, delay: Float): Float =
    smooth(0f, 1f, (q.coerceIn(0f, 1f) * 1.42f - delay) / .42f)

// Where [dp] lands in pixels: whole ones while the glass is at an end, so that the letters are
// crisp.
internal fun snapped(dp: Float, density: Float, q: Float): Float {
    val pixel = dp * density
    return if (abs(q - .5f) == .5f) round(pixel) else pixel
}
