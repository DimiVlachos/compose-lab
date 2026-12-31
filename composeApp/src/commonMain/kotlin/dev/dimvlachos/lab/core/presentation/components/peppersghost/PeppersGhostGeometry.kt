package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// World in metres. The eye is 1.2 m up, looking level into the room; the floor is y = 0 and z runs
// away from the eye. The hero is measured in dp.
internal const val EyeHeight = 1.2f
internal const val HomeZ = 2.9f
internal const val NearZ = 2.66f
internal const val FarZ = 4.12f

// The first part of the stroke tilts the glass, the rest raises the lamp.
internal const val TiltShare = .52f

// The part of the chair's plane the three chair pictures hold.
internal const val SpriteLeft = -.62f
internal const val SpriteRight = .62f
internal const val SpriteBottom = -.17f
internal const val SpriteTop = .97f

// The chair's outline within the sprite, from its alpha.
private const val ChairLeft = -.4934f
private const val ChairRight = .4766f
private const val ChairTop = .8938f

// How far the room pictures reach around the horizon, in focal lengths.
internal const val RoomReachSide = .45f
internal const val RoomReachUp = .45f
internal const val RoomReachDown = 1132f / 1121f - RoomReachUp

internal const val HeaderHeight = 48f
internal const val SheetOverlap = 20f
internal const val PillRest = 52f

private const val FootTall = 104f
private const val ShortFocal = 574f

internal data class ChairPlace(val x: Float, val z: Float) {
    companion object {
        val Home = ChairPlace(0f, HomeZ)
    }
}

/** Where a ray from the eye meets a hinged plane: across it, down it, and how far along the ray. */
internal data class HingeHit(val x: Float, val down: Float, val reach: Float)

internal data class GhostLayout(
    val width: Float,
    val height: Float,
    val focal: Float,
    val horizon: Float,
    val wide: Boolean,
) {
    // The eye's distance from the hero, for the photo and the glass.
    val depth: Float
        get() = height * 3.2f

    val pillRests: Boolean
        get() = wide || focal < ShortFocal

    val gripX: Float
        get() = width - 48

    val gripFrom: Float
        get() = height - 60

    val gripTo: Float
        get() = if (wide) 78f else max(112f, .24f * height)

    fun hinge(x: Float, y: Float, angle: Float): HingeHit? {
        val eye = height / 2
        val s = sin(angle)
        val c = cos(angle)
        val dn = (y - eye) * s + depth * c
        if (dn == 0f) return null
        val k = (depth * c - eye * s) / dn
        if (dn < 0 || k <= 0) return null
        val px = width / 2 + (x - width / 2) * k
        val py = eye + (y - eye) * k
        val pz = depth * (1 - k)
        return HingeHit(px, py * c + pz * s, k)
    }

    /** A plane hinged at [angle], (across, down) to the screen: a 3 × 3 projection, row by row. */
    fun hingeHomography(angle: Float): FloatArray {
        val s = sin(angle) / depth
        return floatArrayOf(
            1f,
            -width / 2 * s,
            0f,
            0f,
            cos(angle) - height / 2 * s,
            0f,
            0f,
            -s,
            1f,
        )
    }

    fun metre(z: Float): Float = focal / z

    fun screenOfFloor(x: Float, z: Float): Offset =
        Offset(width / 2 + x * metre(z), horizon + EyeHeight * metre(z))

    fun floorAt(x: Float, y: Float): ChairPlace {
        val z = EyeHeight * focal / (y - horizon)
        return ChairPlace((x - width / 2) * z / focal, z)
    }

    private fun onPlane(
        place: ChairPlace,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Rect {
        val m = metre(place.z)
        return Rect(
            width / 2 + (place.x + left) * m,
            horizon + (EyeHeight - top) * m,
            width / 2 + (place.x + right) * m,
            horizon + (EyeHeight - bottom) * m,
        )
    }

    fun spriteRect(place: ChairPlace): Rect =
        onPlane(place, SpriteLeft, SpriteTop, SpriteRight, SpriteBottom)

    fun chairDrawn(place: ChairPlace): Rect =
        onPlane(place, ChairLeft, ChairTop, ChairRight, SpriteBottom)

    fun chairBox(place: ChairPlace): Rect = onPlane(place, -.5f, .86f, .5f, -.06f)

    fun placeUnder(x: Float, y: Float): ChairPlace {
        val below = max(horizon + 40, y)
        val z = (EyeHeight * focal / (below - horizon)).coerceIn(NearZ, FarZ)
        return boundChair((x - width / 2) * z / focal, z)
    }

    fun glassDepth(theta: Float): Float = height * mix(1f, 1.145f, smoothStep(0f, .785f, theta))

    fun glassHalfWidth(theta: Float): Float =
        (width / 2 - 5) * (1 - glassDepth(theta) * .7071f / depth)
}

private fun tallFocal(width: Float, height: Float): Float =
    min(1.75f * width, 2.9f * (height - FootTall - 52) / .894f)

// A short hero: the chair's top stays 52 dp down, and its feet move down with its size.
private fun shortFocal(height: Float): Float = (height - 52) / .447f

private fun layoutOf(
    width: Float,
    height: Float,
    focal: Float,
    foot: Float,
    wide: Boolean,
): GhostLayout = GhostLayout(width, height, focal, height - foot - EyeHeight * focal / HomeZ, wide)

/** The hero over its sheet, the stage's whole width. */
internal fun tallGhostLayout(width: Float, height: Float): GhostLayout {
    val focal = tallFocal(width, height)
    if (focal >= ShortFocal) return layoutOf(width, height, focal, FootTall, wide = false)
    val small = min(1.75f * width, shortFocal(height))
    return layoutOf(width, height, small, .139f * small, wide = false)
}

/** The hero left of its sheet, no wider than the room picture covers. */
internal fun wideGhostLayout(stageWidth: Float, height: Float): GhostLayout {
    val long = 2.9f * (height - FootTall - 52) / .894f
    val byHeight = if (.139f * long < FootTall) shortFocal(height) else long
    val width = min(.56f * stageWidth, .9f * byHeight)
    val focal = minOf(byHeight, 1.75f * width, 6.08f * (width / 2 - 78))
    return layoutOf(width, height, focal, min(FootTall, .139f * focal), wide = true)
}

/** The least hero the room picture still covers. */
internal fun minHeroHeight(width: Float): Float = .5f * width + 56

internal fun boundChair(x: Float, z: Float): ChairPlace {
    val depth = z.coerceIn(NearZ, FarZ)
    val k = (depth - NearZ) / (FarZ - NearZ)
    return ChairPlace(x.coerceIn(-mix(.29f, .40f, k), mix(.29f, .56f, k)), depth)
}

/** A 3 × 3 projection, row by row, as a 4 × 4 that draws in the plane z = 0. */
internal fun Matrix.setProjection(h: FloatArray) {
    reset()
    this[0, 0] = h[0]
    this[1, 0] = h[1]
    this[3, 0] = h[2]
    this[0, 1] = h[3]
    this[1, 1] = h[4]
    this[3, 1] = h[5]
    this[0, 3] = h[6]
    this[1, 3] = h[7]
    this[3, 3] = h[8]
}

internal fun projectionMatrix(h: FloatArray): Matrix = Matrix().apply { setProjection(h) }

internal fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun smoothStep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** The photo's angle: it swings up to 90° over the first part of the stroke. */
internal fun phiOf(p: Float): Float {
    val t = (p / TiltShare).coerceIn(0f, 1f)
    return (t * .34f + smoothStep(0f, 1f, t) * .66f) * (PI / 2).toFloat()
}

/** How far the lamp is up. */
internal fun lampOf(p: Float): Float = ((p - TiltShare) / (1 - TiltShare)).coerceIn(0f, 1f)

/** Everything one frame of the hero is drawn from. */
internal class GhostScene(
    val phi: Float,
    val theta: Float,
    val psi: Float,
    val light: Float,
    val ghost: Float,
    val solid: Float,
    val backdrop: Float,
    val wipe: Float,
    val from: Velvet,
    val to: Velvet,
    val place: ChairPlace,
)

internal fun ghostScene(
    p: Float,
    glass: Float,
    place: ChairPlace,
    from: Velvet,
    to: Velvet,
    wipe: Float,
): GhostScene {
    val phi = phiOf(p)
    val lamp = lampOf(p)
    // The photo always shows the chair in its own place.
    val back = smoothStep(.12f, TiltShare * .92f, p)
    return GhostScene(
        phi = phi,
        theta = glass,
        // The mirror turns a picture by twice its angle, so it leans while the glass lags.
        psi = 2 * glass - phi,
        light = smoothStep(0f, 1f, lamp) * .75f + lamp * .25f,
        ghost = mix(.62f, .95f, lamp) * mix(from.ghostGain, to.ghostGain, wipe),
        solid = smoothStep(.05f, .84f, lamp),
        backdrop = smoothStep(.06f, .62f, phi / (PI / 2).toFloat()),
        wipe = wipe,
        from = from,
        to = to,
        place = ChairPlace(place.x * back, mix(HomeZ, place.z, back)),
    )
}
