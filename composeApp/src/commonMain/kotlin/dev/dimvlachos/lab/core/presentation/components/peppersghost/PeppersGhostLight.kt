package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.graphics.Color
import dev.dimvlachos.lab.core.presentation.ui.PeppersGhostSwatches
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

// Linear light: the cloth, and the sheen on its pile.
internal enum class Velvet(
    val cloth: FloatArray,
    val sheen: FloatArray,
    val swatch: List<Color>,
    val ghostGain: Float = 1f,
) {
    Moss(
        floatArrayOf(.016f, .058f, .030f),
        floatArrayOf(.080f, .205f, .105f),
        PeppersGhostSwatches.Moss,
    ),
    Rust(
        floatArrayOf(.150f, .028f, .011f),
        floatArrayOf(.400f, .115f, .050f),
        PeppersGhostSwatches.Rust,
    ),
    Midnight(
        floatArrayOf(.010f, .021f, .064f),
        floatArrayOf(.052f, .092f, .220f),
        PeppersGhostSwatches.Midnight,
    ),
    Oat(
        floatArrayOf(.360f, .275f, .170f),
        floatArrayOf(.420f, .360f, .260f),
        PeppersGhostSwatches.Oat,
        // A pale cloth reflects more, and would hide the room behind it.
        ghostGain = .48f,
    ),
}

internal val Wood = floatArrayOf(.17f, .075f, .034f)
internal val WoodGlint = floatArrayOf(1f, .9f, .75f)

// Linear light, two stops each.
internal val BackdropLight =
    arrayOf(floatArrayOf(.475f, .445f, .385f), floatArrayOf(.44f, .405f, .345f))
internal val BackdropDark =
    arrayOf(floatArrayOf(.040f, .041f, .036f), floatArrayOf(.034f, .034f, .030f))

internal const val BackdropInDark = .012f

internal fun tone(light: Float): Float {
    val x = light * 1.45f
    val filmic = (x * (2.51f * x + .03f)) / (x * (2.43f * x + .59f) + .14f)
    return filmic.coerceIn(0f, 1f).pow(1 / 2.2f)
}

internal fun decodedLight(raw: Float): Float = raw * raw * 2

// Premultiplied, like what it is given.
internal fun studioLight(
    velvet: FloatArray,
    pile: FloatArray,
    diffuse: Float,
    gloss: Float,
    wood: Float,
    channel: Int,
): Float =
    mix(
        velvet[channel] * diffuse + pile[channel] * gloss,
        Wood[channel] * diffuse * 1.15f + WoodGlint[channel] * gloss,
        wood,
    )

private val LampColour = floatArrayOf(1f, .80f, .58f)
private val FloorLampColour = floatArrayOf(1f, .56f, .24f)
private val WindowColour = floatArrayOf(.24f, .36f, .66f)
private val NightColour = floatArrayOf(.075f, .06f, .055f)

internal class RoomLight(place: ChairPlace, light: Float) {
    // The raised lamp alone gives the pile its shine.
    val lamp: FloatArray

    val front: FloatArray

    val floorLamp: FloatArray

    init {
        val toLamp = hypot(place.x + .62f, place.z - 1.95f)
        val reach = 1.9f * 3.9f / (3 + toLamp * toLamp)
        val toFloorLamp = hypot(place.x + .90f, place.z - 4.42f)
        val glow = 1.05f / (.45f + toFloorLamp * toFloorLamp * .62f)
        lamp = FloatArray(3) { LampColour[it] * light * reach * .84f }
        front = FloatArray(3) { lamp[it] + NightColour[it] }
        floorLamp = FloatArray(3) { FloorLampColour[it] * glow }
    }

    val window: FloatArray
        get() = WindowLight

    fun on(
        velvet: FloatArray,
        pile: FloatArray,
        lampDiffuse: Float,
        lampGloss: Float,
        side: Float,
        dusk: Float,
        wood: Float,
        channel: Int,
    ): Float {
        val diffuse =
            front[channel] * lampDiffuse +
                floorLamp[channel] * side * .8f +
                window[channel] * dusk * .6f
        val gloss =
            front[channel] * lampGloss +
                floorLamp[channel] * side * .55f +
                window[channel] * dusk * .5f
        return mix(
            velvet[channel] * diffuse + pile[channel] * gloss,
            Wood[channel] * diffuse * 1.2f + lamp[channel] * lampGloss,
            wood,
        )
    }

    private companion object {
        val WindowLight = FloatArray(3) { WindowColour[it] * .75f }
    }
}

internal fun wipeWeight(wipe: Float, u: Float, v: Float): Float =
    smoothStep(0f, 1f, (wipe * 1.3f - (u * .8f + (1 - v) * .2f)) / .3f)

internal fun solidAt(solid: Float, height: Float): Float =
    smoothStep(0f, 1f, solid * 1.55f - height * .55f)

internal class ShadowLamp(val x: Float, val y: Float, val z: Float)

internal val StudioShadow = ShadowLamp(-1.9f, 3f, .9f)
internal val RoomShadow = ShadowLamp(-1.15f, 2.05f, 2.05f)

// The four feet, turned as the chair stands.
private val FootX = floatArrayOf(.085909f, .356814f, -.346191f, -.075286f)
private val FootZ = floatArrayOf(.343030f, -.089070f, .072125f, -.359975f)

private const val Discs = 4

// Further than this from the chair's middle there is no foot to see.
private const val FeetReach = .48f

private fun discHeight(i: Int) = .24f + .17f * i

private fun discShift(i: Int): Float = if (i < 2) 0f else if (i == 3) 1.25f else .6f

private fun discRadius(i: Int): Float = if (i < 2) .44f else if (i == 2) .37f else .24f

private fun discSoftness(i: Int): Float = .05f + discHeight(i) * .24f

// Into out[0] the soft contact and the four feet, into out[1] the lamp blocked by the body.
internal fun floorShade(
    x: Float,
    z: Float,
    place: ChairPlace,
    lamp: ShadowLamp,
    out: FloatArray,
) {
    val dx = x - place.x
    val dz = z - place.z
    // Each part is worked out only where it shows: this runs for every texel of a tile.
    val from = dx * dx + dz * dz
    val contact = if (from < .66f * .66f) .92f * (1 - smoothStep(.16f, .66f, sqrt(from))) else 0f
    var feet = 0f
    if (from < FeetReach * FeetReach) {
        for (i in 0 until 4) {
            val ex = dx - FootX[i]
            val ez = dz - FootZ[i]
            val off = (ex * ex + ez * ez) / .0016f
            if (off < 7f) feet = max(feet, exp(-off))
        }
    }
    // The seat drum and the back, as discs held above the floor and seen from the lamp.
    var cast = 0f
    for (i in 0 until Discs) {
        val rise = discHeight(i) / lamp.y
        val shift = discShift(i)
        val qx = mix(x, lamp.x, rise) - place.x + .10f * shift
        val qz = mix(z, lamp.z, rise) - place.z - .17f * shift
        val radius = discRadius(i)
        val soft = discSoftness(i)
        val away = qx * qx + qz * qz
        val outer = radius + soft
        if (away >= outer * outer) continue
        val inner = radius - soft
        val blocked =
            if (away <= inner * inner) 1f else 1 - smoothStep(radius - soft, outer, sqrt(away))
        cast = max(cast, blocked)
    }
    out[0] = max(contact, feet * .85f)
    out[1] = cast
}

// Beyond this floorShade gives nothing to see, so it need not be worked out there.
internal fun shadeReach(place: ChairPlace, lamp: ShadowLamp): Float {
    var reach = .66f
    for (i in 0 until Discs) {
        val rise = discHeight(i) / lamp.y
        val shift = discShift(i)
        val x = (place.x - .10f * shift - lamp.x * rise) / (1 - rise)
        val z = (place.z + .17f * shift - lamp.z * rise) / (1 - rise)
        val radius = (discRadius(i) + discSoftness(i)) / (1 - rise)
        reach = max(reach, hypot(x - place.x, z - place.z) + radius)
    }
    return reach
}
