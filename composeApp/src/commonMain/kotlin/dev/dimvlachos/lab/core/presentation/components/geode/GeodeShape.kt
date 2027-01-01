package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val Roundness = 2.35f
private const val PlaneCount = 8
private const val FullTurn = 6.2831855f

// In stone units, half a stone wide. center is x to the right and y down from the hinge line,
// planes holds 8 cuts as (nx, ny, d) around it, and focus moves the photo behind the flat top.
internal class GeodeCrystal(
    val center: Offset,
    val size: Size,
    val planes: FloatArray,
    val top: Float,
    val tilt: Offset,
    val random: Float,
    val half: Int,
    val focus: Float,
) {
    // Negative inside the outline.
    fun reach(face: Offset): Float {
        val x = face.x - center.x
        val y = face.y - center.y
        var most = -Float.MAX_VALUE
        for (i in 0 until PlaneCount) {
            most = maxOf(most, x * planes[3 * i] + y * planes[3 * i + 1] - planes[3 * i + 2])
        }
        return most
    }
}

internal class GeodeSpark(val at: Offset, val facing: Offset, val size: Float)

// x runs across the stone, y into a half from its cut face at 0, and z from the middle towards
// the viewer of the closed stone.
internal object GeodeShape {
    const val Height = .67f
    const val Depth = .74f

    val crystals: List<GeodeCrystal>
        get() = Crystals

    val sparks: List<GeodeSpark>
        get() = Sparks

    // 1 on the surface.
    fun rho(x: Float, y: Float, z: Float): Float {
        val norm =
            (abs(x).pow(Roundness) + abs(y / Height).pow(Roundness) + abs(z / Depth).pow(Roundness))
                .pow(1f / Roundness)
        val wobble =
            1f +
                .034f * sin(2.1f * x + 1.3f + z * 1.3f) +
                .026f * sin(3.3f * z - 1.9f * x + .6f) +
                .02f * sin(4.2f * y + 2.4f * x)
        return norm * wobble
    }

    // Each point is (x, z).
    fun outline(points: Int): List<Offset> =
        List(points) {
            val angle = FullTurn * it / points
            val x = cos(angle)
            val z = sin(angle) * Depth
            var reach = 1f
            repeat(12) { reach /= rho(x * reach, 0f, z * reach) }
            Offset(x * reach, z * reach)
        }

    // An octahedral map with its pole towards the viewer, y negative on the upper half.
    fun skinAt(x: Float, y: Float, z: Float): Offset {
        val nx = x
        val ny = y / Height
        val nz = z / Depth
        val sum = abs(nx) + abs(ny) + abs(nz)
        var across = nx / sum
        var down = ny / sum
        if (nz < 0f) {
            val folded = (1f - abs(down)) * if (across < 0f) -1f else 1f
            down = (1f - abs(across)) * if (down < 0f) -1f else 1f
            across = folded
        }
        return Offset(across * .5f + .5f, down * .5f + .5f)
    }
}

private val Crystals =
    listOf(
        GeodeCrystal(
            center = Offset(-0.47508f, -0.93905f),
            size = Size(0.54806f, 0.68508f),
            planes =
                floatArrayOf(
                    -0.87763f,
                    -0.47934f,
                    0.15868f,
                    -0.27157f,
                    -0.96242f,
                    0.19034f,
                    0.99813f,
                    -0.06116f,
                    0.2305f,
                    0.27319f,
                    0.96196f,
                    0.18386f,
                    -0.59919f,
                    0.80061f,
                    0.345f,
                    -0.59919f,
                    0.80061f,
                    0.345f,
                    -0.59919f,
                    0.80061f,
                    0.345f,
                    -0.99996f,
                    0.00911f,
                    0.23944f,
                ),
            top = 0.56266f,
            tilt = Offset(0.21353f, 0.14453f),
            random = 0.65477f,
            half = 0,
            focus = 0.08622f,
        ),
        GeodeCrystal(
            center = Offset(0.09995f, -0.98731f),
            size = Size(0.73034f, 0.91293f),
            planes =
                floatArrayOf(
                    0.0884f,
                    -0.99609f,
                    0.25952f,
                    0.85308f,
                    -0.52178f,
                    0.39505f,
                    0.85308f,
                    -0.52178f,
                    0.39505f,
                    0.85308f,
                    -0.52178f,
                    0.39505f,
                    0.92702f,
                    0.375f,
                    0.21548f,
                    0.22886f,
                    0.97346f,
                    0.25944f,
                    -0.62165f,
                    0.78329f,
                    0.28749f,
                    -0.98565f,
                    0.16882f,
                    0.27257f,
                ),
            top = 0.64794f,
            tilt = Offset(0.12519f, -0.02273f),
            random = 0.98643f,
            half = 0,
            focus = 0.0f,
        ),
        GeodeCrystal(
            center = Offset(0.5028f, -0.81638f),
            size = Size(0.58411f, 0.73014f),
            planes =
                floatArrayOf(
                    -0.9172f,
                    -0.39842f,
                    0.14275f,
                    0.61265f,
                    -0.79036f,
                    0.24909f,
                    0.96436f,
                    -0.26459f,
                    0.16998f,
                    0.98129f,
                    0.19252f,
                    0.2015f,
                    0.36896f,
                    0.92945f,
                    0.35119f,
                    0.36896f,
                    0.92945f,
                    0.35119f,
                    0.36896f,
                    0.92945f,
                    0.35119f,
                    -0.58209f,
                    0.81312f,
                    0.18281f,
                ),
            top = 0.61172f,
            tilt = Offset(-0.02506f, -0.31609f),
            random = 0.02964f,
            half = 0,
            focus = 0.01923f,
        ),
        GeodeCrystal(
            center = Offset(-0.33861f, -0.49111f),
            size = Size(0.73192f, 0.9149f),
            planes =
                floatArrayOf(
                    -0.91796f,
                    -0.39668f,
                    0.33786f,
                    -0.91796f,
                    -0.39668f,
                    0.33786f,
                    -0.28737f,
                    -0.95782f,
                    0.19486f,
                    0.55353f,
                    -0.83283f,
                    0.30171f,
                    0.98936f,
                    0.14547f,
                    0.30231f,
                    0.02994f,
                    0.99955f,
                    0.25367f,
                    -0.56519f,
                    0.82496f,
                    0.19079f,
                    -0.89448f,
                    0.4471f,
                    0.24529f,
                ),
            top = 0.71232f,
            tilt = Offset(-0.18907f, -0.09751f),
            random = 0.85485f,
            half = 0,
            focus = -0.06f,
        ),
        GeodeCrystal(
            center = Offset(0.30176f, -0.46314f),
            size = Size(0.60894f, 0.76118f),
            planes =
                floatArrayOf(
                    -0.99925f,
                    -0.03868f,
                    0.25961f,
                    -0.25855f,
                    -0.966f,
                    0.22156f,
                    0.62696f,
                    -0.77905f,
                    0.13384f,
                    0.7862f,
                    0.61797f,
                    0.23751f,
                    -0.02374f,
                    0.99972f,
                    0.21178f,
                    -0.72883f,
                    0.68469f,
                    0.33184f,
                    -0.72883f,
                    0.68469f,
                    0.33184f,
                    -0.72883f,
                    0.68469f,
                    0.33184f,
                ),
            top = 0.78694f,
            tilt = Offset(0.16501f, -0.25903f),
            random = 0.5941f,
            half = 0,
            focus = 0.1f,
        ),
        GeodeCrystal(
            center = Offset(-0.49047f, 0.8703f),
            size = Size(0.56205f, 0.70256f),
            planes =
                floatArrayOf(
                    -0.88421f,
                    -0.4671f,
                    0.28143f,
                    0.53894f,
                    -0.84235f,
                    0.18097f,
                    0.97762f,
                    0.2104f,
                    0.20378f,
                    0.50541f,
                    0.86288f,
                    0.33721f,
                    0.50541f,
                    0.86288f,
                    0.33721f,
                    -0.29465f,
                    0.9556f,
                    0.2573f,
                    -0.80222f,
                    0.59703f,
                    0.16181f,
                    -0.99538f,
                    0.09603f,
                    0.20566f,
                ),
            top = 0.50306f,
            tilt = Offset(0.12702f, 0.04262f),
            random = 0.48995f,
            half = 1,
            focus = 0.01923f,
        ),
        GeodeCrystal(
            center = Offset(0.02206f, 0.98075f),
            size = Size(0.71702f, 0.89627f),
            planes =
                floatArrayOf(
                    -0.96011f,
                    -0.27961f,
                    0.24474f,
                    -0.37019f,
                    -0.92895f,
                    0.23014f,
                    0.45846f,
                    -0.88871f,
                    0.2673f,
                    0.94906f,
                    -0.31509f,
                    0.22999f,
                    0.83383f,
                    0.55202f,
                    0.39126f,
                    0.83383f,
                    0.55202f,
                    0.39126f,
                    0.0806f,
                    0.99675f,
                    0.2581f,
                    -0.26987f,
                    0.9629f,
                    0.30056f,
                ),
            top = 0.67879f,
            tilt = Offset(-0.06939f, -0.13992f),
            random = 0.3438f,
            half = 1,
            focus = 0.16991f,
        ),
        GeodeCrystal(
            center = Offset(0.51504f, 0.86984f),
            size = Size(0.57725f, 0.72156f),
            planes =
                floatArrayOf(
                    -0.50631f,
                    -0.86235f,
                    0.20045f,
                    0.36198f,
                    -0.93219f,
                    0.35123f,
                    0.36198f,
                    -0.93219f,
                    0.35123f,
                    0.9556f,
                    -0.29468f,
                    0.24047f,
                    0.8968f,
                    0.44243f,
                    0.14427f,
                    0.64038f,
                    0.76806f,
                    0.18764f,
                    0.31877f,
                    0.94783f,
                    0.26956f,
                    -0.97098f,
                    0.23917f,
                    0.18528f,
                ),
            top = 0.59489f,
            tilt = Offset(0.0161f, 0.30746f),
            random = 0.96097f,
            half = 1,
            focus = -0.01923f,
        ),
        GeodeCrystal(
            center = Offset(-0.30483f, 0.47663f),
            size = Size(0.72056f, 0.9007f),
            planes =
                floatArrayOf(
                    -0.92121f,
                    -0.38907f,
                    0.28677f,
                    -0.23163f,
                    -0.9728f,
                    0.17438f,
                    0.6161f,
                    -0.78767f,
                    0.3925f,
                    0.6161f,
                    -0.78767f,
                    0.3925f,
                    0.6161f,
                    -0.78767f,
                    0.3925f,
                    0.99996f,
                    -0.00948f,
                    0.32008f,
                    0.46709f,
                    0.88421f,
                    0.27426f,
                    -0.4765f,
                    0.87917f,
                    0.17424f,
                ),
            top = 0.60378f,
            tilt = Offset(-0.25968f, -0.08995f),
            random = 0.06268f,
            half = 1,
            focus = 0.18924f,
        ),
        GeodeCrystal(
            center = Offset(0.36743f, 0.45578f),
            size = Size(0.61744f, 0.7718f),
            planes =
                floatArrayOf(
                    -0.99995f,
                    -0.01001f,
                    0.27015f,
                    -0.58341f,
                    -0.81218f,
                    0.35015f,
                    -0.58341f,
                    -0.81218f,
                    0.35015f,
                    0.30976f,
                    -0.95082f,
                    0.14881f,
                    0.58008f,
                    -0.81456f,
                    0.15912f,
                    0.97408f,
                    -0.22622f,
                    0.25387f,
                    0.4212f,
                    0.90697f,
                    0.15834f,
                    -0.52531f,
                    0.85091f,
                    0.28561f,
                ),
            top = 0.64104f,
            tilt = Offset(-0.12518f, -0.00437f),
            random = 0.55202f,
            half = 1,
            focus = 0.12f,
        ),
    )

private val Sparks =
    listOf(
        GeodeSpark(Offset(-0.2296f, -1.00151f), Offset(-0.67936f, -0.6116f), 14.15078f),
        GeodeSpark(Offset(0.59026f, 1.09178f), Offset(0.28237f, -0.87161f), 7.51443f),
        GeodeSpark(Offset(0.39573f, -0.64784f), Offset(0.72718f, -0.31928f), 9.36877f),
        GeodeSpark(Offset(0.7063f, 0.97636f), Offset(0.30322f, 0.41499f), 9.51009f),
        GeodeSpark(Offset(0.10144f, -0.22382f), Offset(0.03189f, -0.49819f), 13.60828f),
        GeodeSpark(Offset(-0.71125f, 0.46544f), Offset(-0.6287f, -0.56086f), 11.68748f),
        GeodeSpark(Offset(0.39392f, -0.60038f), Offset(-0.79786f, 0.40307f), 7.06017f),
        GeodeSpark(Offset(-0.15803f, 0.75639f), Offset(-0.36234f, -0.4238f), 9.90025f),
        GeodeSpark(Offset(0.36565f, -0.59597f), Offset(-0.35732f, -0.75483f), 10.97356f),
        GeodeSpark(Offset(0.628f, 0.38471f), Offset(0.70277f, -0.07734f), 10.10581f),
        GeodeSpark(Offset(-0.55272f, -0.70477f), Offset(-0.62666f, -0.50839f), 11.29674f),
        GeodeSpark(Offset(-0.73235f, 0.83698f), Offset(-0.03939f, 0.41187f), 8.7374f),
        GeodeSpark(Offset(-0.10076f, -0.17057f), Offset(0.63508f, -0.19959f), 13.85093f),
        GeodeSpark(Offset(0.71292f, 0.53318f), Offset(-0.23979f, -0.00886f), 13.42502f),
        GeodeSpark(Offset(-0.4607f, -0.31638f), Offset(0.1202f, 0.56678f), 12.46237f),
        GeodeSpark(Offset(0.37292f, 1.09429f), Offset(-0.3928f, 0.56984f), 9.08646f),
        GeodeSpark(Offset(-0.63448f, -0.98205f), Offset(-0.89595f, 0.53271f), 10.94066f),
        GeodeSpark(Offset(-0.66916f, 0.55725f), Offset(0.79459f, 0.55456f), 11.53662f),
        GeodeSpark(Offset(-0.20808f, -0.98621f), Offset(-0.2137f, -0.73851f), 14.29804f),
        GeodeSpark(Offset(-0.22986f, 1.29386f), Offset(0.20369f, -0.16653f), 11.26935f),
        GeodeSpark(Offset(-0.22236f, -1.08484f), Offset(-0.76323f, -0.86034f), 9.77821f),
        GeodeSpark(Offset(0.2708f, 0.24058f), Offset(-0.28453f, 0.46038f), 8.07107f),
        GeodeSpark(Offset(0.73219f, -0.92879f), Offset(-0.25068f, 0.65737f), 11.12809f),
        GeodeSpark(Offset(-0.12132f, 0.24297f), Offset(-0.24704f, 0.60226f), 14.79809f),
        GeodeSpark(Offset(0.39773f, -0.56284f), Offset(0.68959f, -0.31257f), 14.50403f),
        GeodeSpark(Offset(-0.70818f, 0.78899f), Offset(-0.20225f, -0.73614f), 7.02685f),
        GeodeSpark(Offset(0.41672f, -1.22f), Offset(-0.85187f, -0.25027f), 12.48306f),
        GeodeSpark(Offset(0.29037f, 0.90718f), Offset(0.13463f, 0.16676f), 11.51784f),
        GeodeSpark(Offset(0.43328f, -1.21117f), Offset(-0.11091f, 0.776f), 8.35042f),
        GeodeSpark(Offset(-0.639f, 0.40891f), Offset(-0.34944f, 0.39761f), 7.28135f),
        GeodeSpark(Offset(-0.6842f, -0.57666f), Offset(-0.33634f, -0.7978f), 9.37483f),
        GeodeSpark(Offset(0.79415f, 0.76966f), Offset(-0.59078f, -0.42541f), 9.85439f),
        GeodeSpark(Offset(0.34858f, -0.21792f), Offset(-0.50188f, -0.28028f), 10.61639f),
        GeodeSpark(Offset(0.12781f, 0.17994f), Offset(-0.89255f, 0.12836f), 7.33934f),
        GeodeSpark(Offset(0.54974f, -0.35705f), Offset(0.75242f, -0.83826f), 10.73868f),
        GeodeSpark(Offset(-0.01528f, 0.18127f), Offset(-0.23617f, -0.34818f), 10.89601f),
        GeodeSpark(Offset(0.42224f, -1.16517f), Offset(0.47662f, 0.61841f), 12.55671f),
        GeodeSpark(Offset(0.05205f, 0.48684f), Offset(0.78002f, 0.45996f), 9.27249f),
        GeodeSpark(Offset(-0.69496f, -0.65661f), Offset(0.33827f, -0.83604f), 8.4916f),
        GeodeSpark(Offset(0.25485f, 0.77041f), Offset(-0.14474f, -0.80239f), 10.45639f),
        GeodeSpark(Offset(-0.6944f, -0.47464f), Offset(0.61043f, -0.50777f), 9.48578f),
        GeodeSpark(Offset(0.02947f, 0.25022f), Offset(-0.6071f, 0.67833f), 8.49523f),
        GeodeSpark(Offset(-0.27261f, -1.24065f), Offset(0.03962f, -0.04126f), 8.87652f),
        GeodeSpark(Offset(-0.27922f, 0.74331f), Offset(-0.78069f, -0.83532f), 14.14568f),
    )
