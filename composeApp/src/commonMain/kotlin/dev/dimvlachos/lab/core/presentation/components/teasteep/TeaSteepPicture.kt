// Inline for the same reason as in the liquid: it is called for every pixel.
@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val TintSteps = 1024
internal const val MostTint = 5f

private const val TintsPerStrength = TintSteps / MostTint
private const val PageCell = 3f
private const val StrandTint = .95f

private const val RingWidths = 2.5f
private const val RingSteps = 1024
private const val RingStepsPerWidth = RingSteps / RingWidths

private val RingWave =
    FloatArray(RingSteps + 1) {
        val z = it / RingStepsPerWidth
        exp(-z * z) * cos(z * 2.2f)
    }

// In dark the picture is laid on twice, multiplying and then adding the red it took away, which
// together are the prototype's hard light: so both themes hold how much light gets through.
private fun tintOf(strength: Float, dark: Boolean): Int {
    val red: Float
    val green: Float
    val blue: Float
    if (dark) {
        red = exp(-.105f * strength * (1f + .22f * strength))
        green = exp(-.125f * strength)
        blue = exp(-.66f * strength)
    } else {
        red = exp(-(.012f * strength + .030f * strength * strength))
        green = exp(-(.225f * strength + .020f * strength * strength))
        blue = exp(-.60f * strength)
    }
    return (255 shl 24) or
        ((red * 255f).roundToInt() shl 16) or
        ((green * 255f).roundToInt() shl 8) or
        (blue * 255f).roundToInt()
}

private fun tints(dark: Boolean) = IntArray(TintSteps) { tintOf(it / TintsPerStrength, dark) }

private val LightTints by lazy { tints(dark = false) }
private val DarkTints by lazy { tints(dark = true) }

internal fun teaTint(strength: Float, dark: Boolean): Int {
    val step = (strength * TintsPerStrength + .5f).toInt().coerceIn(0, TintSteps - 1)
    return tintOf(step / TintsPerStrength, dark)
}

private inline fun rippled(tint: Float, wave: Float): Float =
    max(tint * (1f - .75f * wave) + .10f * max(-wave, 0f) + .05f * max(wave, 0f), 0f)

internal class TeaSteepPicture(private val liquid: TeaSteepLiquid) {
    private val pageSurface =
        PixelSurface(
            max(1, (liquid.width / PageCell).roundToInt()),
            max(1, (liquid.height / PageCell).roundToInt()),
        )
    private val columnSurface = PixelSurface(liquid.strandColumns, liquid.strandRows)

    private val pageAcross =
        TeaSamples(pageSurface.width, 0f, liquid.width, liquid.columns, liquid.width)
    private val pageDown =
        TeaSamples(pageSurface.height, 0f, liquid.height, liquid.rows, liquid.height)
    private val columnWidth = liquid.width - liquid.left
    private val columnAcross =
        TeaSamples(columnSurface.width, liquid.left, columnWidth, liquid.columns, liquid.width)
    private val columnDown =
        TeaSamples(columnSurface.height, 0f, liquid.height, liquid.rows, liquid.height)

    private val rowTint = FloatArray(liquid.columns)
    private val rowWave = FloatArray(max(pageSurface.width, columnSurface.width))

    private var rings = 0
    private val ringX = FloatArray(TeaMaxRings)
    private val ringY = FloatArray(TeaMaxRings)
    private val ringRadius = FloatArray(TeaMaxRings)
    private val ringWidth = FloatArray(TeaMaxRings)
    private val innerWidth = FloatArray(TeaMaxRings)
    private val ringPower = FloatArray(TeaMaxRings)

    private var paintedFrom = 0
    private var paintedTo = 0
    private var paintedDark = false

    lateinit var page: ImageBitmap
        private set

    var column: ImageBitmap? = null
        private set

    val columnLeft: Float
        get() = liquid.left

    var columnTop = 0f
        private set

    var columnBottom = 0f
        private set

    var dark = false
        private set

    fun paint(input: TeaInput) {
        val tints = if (input.dark) DarkTints else LightTints
        paintedDark = input.dark
        spreadRings(input)
        for (row in 0 until pageSurface.height) pageRow(row, tints)
        if (liquid.lastStrand < 0) {
            paintedFrom = 0
            paintedTo = 0
        } else {
            paintedFrom = max(0, liquid.firstStrand - 4)
            paintedTo = min(columnSurface.height, liquid.lastStrand + 5)
        }
        for (row in paintedFrom until paintedTo) columnRow(row, tints)
    }

    fun commit() {
        dark = paintedDark
        page = pageSurface.commit()
        if (paintedTo <= paintedFrom) {
            column = null
            return
        }
        column = columnSurface.commit()
        val perRow = liquid.height / columnSurface.height
        // Enlarged smoothly, a shown row takes some of the next one, which has to be painted too.
        columnTop = (paintedFrom + 1) * perRow
        columnBottom = (paintedTo - 1) * perRow
    }

    private fun spreadRings(input: TeaInput) {
        rings = 0
        for (i in 0 until input.ringCount) {
            val age = input.ringAge[i]
            val power = exp(-age * 2.6f) * smooth(0f, .08f, age)
            if (power <= .004f) continue
            ringX[rings] = input.ringX[i]
            ringY[rings] = input.ringY[i]
            ringRadius[rings] = input.ringReach[i] * (1f - exp(-age * 1.9f))
            ringWidth[rings] = 5f + 10f * age
            innerWidth[rings] = 4f + 8f * age
            ringPower[rings] = power
            rings++
        }
    }

    private fun pageRow(row: Int, tints: IntArray) {
        val width = pageSurface.width
        val pixels = pageSurface.pixels
        val rowTint = rowTint
        val cellAt = pageAcross.at
        val cellPart = pageAcross.part
        sampleRow(liquid.tint, liquid.columns, pageDown.at[row], pageDown.part[row], rowTint)
        val y = (row + .5f) * liquid.height / pageSurface.height
        val waved = waveRow(y, 0f, liquid.width / width, width)
        val wave = rowWave
        val from = row * width
        for (i in 0 until width) {
            val cell = cellAt[i]
            var tint = rowTint[cell] + (rowTint[cell + 1] - rowTint[cell]) * cellPart[i]
            if (waved) tint = rippled(tint, wave[i])
            val step = (tint * TintsPerStrength + .5f).toInt()
            pixels[from + i] = tints[if (step < TintSteps) step else TintSteps - 1]
        }
    }

    private fun columnRow(row: Int, tints: IntArray) {
        val width = columnSurface.width
        val pixels = columnSurface.pixels
        val strands = liquid.strands
        val rowTint = rowTint
        val cellAt = columnAcross.at
        val cellPart = columnAcross.part
        sampleRow(liquid.tint, liquid.columns, columnDown.at[row], columnDown.part[row], rowTint)
        val y = (row + .5f) * liquid.height / columnSurface.height
        val waved = waveRow(y, liquid.left, columnWidth / width, width)
        val wave = rowWave
        val from = row * width
        for (i in 0 until width) {
            val cell = cellAt[i]
            var tint =
                rowTint[cell] +
                    (rowTint[cell + 1] - rowTint[cell]) * cellPart[i] +
                    strands[from + i] * StrandTint
            if (waved) tint = rippled(tint, wave[i])
            val step = (tint * TintsPerStrength + .5f).toInt()
            pixels[from + i] = tints[if (step < TintSteps) step else TintSteps - 1]
        }
    }

    private fun waveRow(y: Float, left: Float, perPixel: Float, width: Int): Boolean {
        var waved = false
        for (ring in 0 until rings) {
            val off = y - ringY[ring]
            val far = ringRadius[ring] + RingWidths * ringWidth[ring]
            if (abs(off) >= far) continue
            if (!waved) rowWave.fill(0f, 0, width)
            waved = true
            val half = sqrt(far * far - off * off)
            val first = max(0, ((ringX[ring] - half - left) / perPixel).toInt())
            val last = min(width - 1, ((ringX[ring] + half - left) / perPixel).toInt())
            addRing(ring, off, first, last, left + .5f * perPixel - ringX[ring], perPixel)
        }
        return waved
    }

    private fun addRing(
        ring: Int,
        off: Float,
        first: Int,
        last: Int,
        start: Float,
        perPixel: Float,
    ) {
        val waves = RingWave
        val into = rowWave
        val radius = ringRadius[ring]
        val inner = radius * .62f
        val scale = RingStepsPerWidth / ringWidth[ring]
        val innerScale = RingStepsPerWidth / innerWidth[ring]
        val power = ringPower[ring]
        val offSquared = off * off
        for (i in first..last) {
            val across = start + i * perPixel
            val length = sqrt(across * across + offSquared)
            val step = (abs(length - radius) * scale).toInt()
            val innerStep = (abs(length - inner) * innerScale).toInt()
            var wave = 0f
            if (step < RingSteps) wave = waves[step]
            if (innerStep < RingSteps) wave += .6f * waves[innerStep]
            into[i] += wave * power
        }
    }
}
