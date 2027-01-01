package dev.dimvlachos.lab.core.presentation.components.sinkplug

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val EvenRays = 64
private const val ArcPoints = 8
// Where the waterline can run into the rim: either side of the drain, above it and below.
private const val Meetings = 4

internal const val ShoreRays = EvenRays + 4 * ArcPoints + Meetings

// The water's edge as seen from the drain, for the version drawn without a shader: along each ray,
// the waterline or the basin's inner rim, whichever is nearer.
internal class SinkPlugShore {
    val rays = ShoreRays

    private val angles = FloatArray(rays)
    private val cosines = FloatArray(rays)
    private val sines = FloatArray(rays)
    private val waterline = FloatArray(rays)
    private var width = 0f
    private var drainX = 0f
    private var drainY = 0f
    private var inset = 0f
    private var nominal = 0f
    private var turned = 0f
    private var running = 0f

    fun angle(ray: Int): Float = angles[ray]

    fun cosine(ray: Int): Float = cosines[ray]

    fun sine(ray: Int): Float = sines[ray]

    fun lay(geometry: SinkPlugGeometry, level: Float, spin: Float, whirl: Float) {
        width = geometry.width
        drainX = geometry.drainX
        drainY = geometry.drainY
        inset = waterInset(level)
        nominal = geometry.waterRadius(level)
        turned = spin
        running = abs(whirl)
        aim()
        for (ray in 0 until rays) waterline[ray] =
            waterlineAt(angles[ray], cosines[ray], sines[ray])
    }

    // How far from the drain the water would reach along [angle] if the basin had no rim.
    private fun waterlineAt(angle: Float, cosine: Float, sine: Float): Float {
        if (nominal <= 0f) return 0f
        val x = drainX + cosine * nominal
        val y = drainY + sine * nominal
        val ragged = (noise(x * .10f + 3f, y * .10f + 3f) - .5f) * 9f * smooth(14f, 40f, nominal)
        val swirl =
            sin(angle * 2f + ln(nominal + 1f) * 4f - turned) *
                2.6f *
                running *
                smooth(60f, 20f, nominal)
        return max(nominal + ragged + swirl, 0f)
    }

    // Evenly round the drain, and both ends of each corner's arc with points between: even angles
    // alone are far apart at the basin's far end and would cut those corners off.
    private fun aim() {
        var ray = 0
        while (ray < EvenRays) {
            angles[ray] = (-PI + 2 * PI * ray / EvenRays).toFloat()
            ray++
        }
        val corner = BasinCorner - inset
        for (quarter in 0 until 4) {
            val centreX =
                if (quarter == 0 || quarter == 3) inset + corner else width - inset - corner
            val centreY = if (quarter < 2) inset + corner else BasinHeight - inset - corner
            for (point in 0 until ArcPoints) {
                val turn = (PI + PI / 2 * (quarter + point / (ArcPoints - 1.0))).toFloat()
                angles[ray] =
                    atan2(
                        centreY + corner * sin(turn) - drainY,
                        centreX + corner * cos(turn) - drainX,
                    )
                ray++
            }
        }
        for (end in 0 until Meetings) {
            angles[ray] =
                meeting(
                    end = if (end % 2 == 0) inset + corner else width - inset - corner,
                    row = if (end < 2) inset else BasinHeight - inset,
                )
            ray++
        }
        angles.sort()
        for (i in 0 until rays) {
            cosines[i] = cos(angles[i])
            sines[i] = sin(angles[i])
        }
    }

    // The angle at which the waterline meets the rim's straight edge along [row], between the drain
    // and [end]; an angle already taken where they do not meet.
    private fun meeting(end: Float, row: Float): Float {
        var wet = drainX
        var dry = end
        if (!reaches(wet, row) || reaches(dry, row)) return -PI.toFloat()
        repeat(12) {
            val middle = (wet + dry) / 2f
            if (reaches(middle, row)) wet = middle else dry = middle
        }
        return atan2(row - drainY, wet - drainX)
    }

    private fun reaches(x: Float, y: Float): Boolean {
        val angle = atan2(y - drainY, x - drainX)
        return waterlineAt(angle, cos(angle), sin(angle)) >= hypot(x - drainX, y - drainY)
    }

    fun radius(ray: Int): Float {
        val water = waterline[ray]
        if (water <= 0f) return 0f
        val rim = reach(ray, inset)
        // Where the waterline meets the rim the corner between them is rounded off.
        val meet = max(7f - abs(rim - water), 0f) / 7f
        return max(min(rim, water) - meet * meet * 1.75f, 0f)
    }

    private fun reach(ray: Int, by: Float): Float {
        val dx = cosines[ray]
        val dy = sines[ray]
        val left = by
        val right = width - by
        val top = by
        val bottom = BasinHeight - by
        val corner = max(BasinCorner - by, 0f)
        val sideways =
            when {
                dx > 0f -> (right - drainX) / dx
                dx < 0f -> (left - drainX) / dx
                else -> Float.MAX_VALUE
            }
        val upright =
            when {
                dy > 0f -> (bottom - drainY) / dy
                dy < 0f -> (top - drainY) / dy
                else -> Float.MAX_VALUE
            }
        val straight = min(sideways, upright)
        val x = drainX + dx * straight
        val y = drainY + dy * straight
        val centreX =
            when {
                x < left + corner -> left + corner
                x > right - corner -> right - corner
                else -> return straight
            }
        val centreY =
            when {
                y < top + corner -> top + corner
                y > bottom - corner -> bottom - corner
                else -> return straight
            }
        val ox = drainX - centreX
        val oy = drainY - centreY
        val along = ox * dx + oy * dy
        return -along + sqrt(max(along * along - (ox * ox + oy * oy - corner * corner), 0f))
    }
}
