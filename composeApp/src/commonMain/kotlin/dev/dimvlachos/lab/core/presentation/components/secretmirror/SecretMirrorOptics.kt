package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

// The prototype's numbers, in its units: 1 px = 1 dp. The page is seen at Squash of its depth and
// heights rise up the screen. The mirror is ground into flats 4 degrees wide, and a point `h` above
// the page on the flat facing θ reflects the page at base + h·n(2θ).
internal object MirrorOptics {
    const val Squash = .62f
    const val HalfWidth = .86f
    const val BlockTop = -.43f
    const val BlockBottom = .34f
    const val Height = 1.13f
    const val InkTop = BlockTop - .06f
    const val InkBottom = BlockBottom + .05f
    const val InkFlats = 17
    const val BodyFlats = 22
    val FlatAngle = (4.0 * PI / 180.0).toFloat()
    val InkSpread = (InkFlats + .5f) * FlatAngle
}

internal class MirrorFlat(val index: Int) {
    private val turn = index * MirrorOptics.FlatAngle
    private val from = (index - .5f) * MirrorOptics.FlatAngle
    private val to = (index + .5f) * MirrorOptics.FlatAngle
    val u0 = sin(from)
    val u1 = sin(to)
    private val c0 = cos(from)
    private val slope = (cos(to) - c0) / (u1 - u0)
    private val nx = sin(2 * turn)
    private val ny = cos(2 * turn)

    // The flat is a chord of the cylinder, so its depth is a straight line in u.
    fun depth(u: Float): Float = c0 + slope * (u - u0)

    // Where on the page, from the mirror's foot, the point u radii across and y above or below the
    // foot looks.
    fun toPage(u: Float, y: Float, r: Float): Offset {
        val d = r * depth(u)
        val h = d - y / MirrorOptics.Squash
        return Offset(r * u + h * nx, MirrorOptics.Squash * (d + h * ny))
    }

    // The inverse of toPage: u as x, in radii, and the height on screen as y.
    fun toMirror(page: Offset, r: Float): Offset {
        val across = page.x
        val deep = page.y / MirrorOptics.Squash - r * (c0 - slope * u0)
        val det = r * (ny - slope * nx)
        val u = (across * ny - nx * deep) / det
        val h = (r * deep - r * slope * across) / det
        return Offset(u, MirrorOptics.Squash * (r * depth(u) - h))
    }
}

internal fun flatAt(u: Float): Int = floor(asin(u) / MirrorOptics.FlatAngle + .5f).toInt()

internal fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun ringDistance(mirror: Offset, ring: Offset): Float =
    hypot(mirror.x - ring.x, (mirror.y - ring.y) / MirrorOptics.Squash)

internal fun nearestRing(mirror: Offset, rings: List<Offset>): Int =
    rings.indices.minBy { ringDistance(mirror, rings[it]) }

// Focus assist. Unaided, the balance only comes together in the last few dp, so near a ring each
// flat looks up the page from a place between the ring and the mirror. 0 is the ring's own lookup,
// 1 the mirror's; the middle flats come into focus first.
internal fun focusWeight(index: Int, distance: Float, r: Float): Float {
    val from = r * (.08f + .16f * (1f - min(1f, abs(index) / 14f)))
    return smoothstep(from, from + .24f * r, distance)
}

internal fun lookupBase(index: Int, mirror: Offset, ring: Offset, r: Float): Offset {
    val k = focusWeight(index, ringDistance(mirror, ring), r)
    return ring * (1f - k) + mirror * k
}

// In radii from the ring's foot, with depth on the page not foreshortened.
internal val inkOutline: List<Offset> = buildList {
    for (i in -MirrorOptics.InkFlats..MirrorOptics.InkFlats) {
        val turn = i * MirrorOptics.FlatAngle
        for (k in 0..7) {
            val y = MirrorOptics.InkTop + (MirrorOptics.InkBottom - MirrorOptics.InkTop) * k / 7f
            val h = cos(turn) - y / MirrorOptics.Squash
            if (h >= 0f) {
                add(Offset(sin(turn) + h * sin(2 * turn), cos(turn) + h * cos(2 * turn)))
            }
        }
    }
}

internal val inkHalfWidth: Float = inkOutline.maxOf { it.x } + .03f
internal val inkDepth: Float = inkOutline.maxOf { it.y } + .03f

// dx and dy are in radii between the two feet, depth not foreshortened.
internal fun ringsClear(dx: Float, dy: Float): Boolean {
    for (a in inkOutline) {
        if (hypot(a.x - dx, a.y - dy) < 1.07f) return false
        for (b in inkOutline) if (hypot(a.x - b.x - dx, a.y - b.y - dy) < .1f) return false
    }
    return true
}
