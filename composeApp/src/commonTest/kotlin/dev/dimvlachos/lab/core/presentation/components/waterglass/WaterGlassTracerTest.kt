package dev.dimvlachos.lab.core.presentation.components.waterglass

import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

// What X/tool/mesh-mock.js, the plan's own copy of the prototype's tracer, gives for these rays.
private class Expected(
    val x: Float,
    val y: Float,
    val reflected: List<Float>,
    val through: List<Float>,
    val direction: List<Float>,
    val onWall: List<Float>,
)

private val Mock =
    listOf(
        Expected(
            .3f,
            1.5f,
            listOf(.013267f, .014508f, .014935f),
            listOf(.817543f, .906656f, .916755f),
            listOf(-.168370f, -.165127f, .971794f),
            listOf(-.521350f, 1.736954f),
        ),
        Expected(
            -.6f,
            1f,
            listOf(.014192f, .015519f, .015976f),
            listOf(.832186f, .911106f, .919165f),
            listOf(.401509f, -.159250f, .901903f),
            listOf(1.416909f, 1.193185f),
        ),
        Expected(
            .92f,
            2f,
            listOf(.192247f, .210227f, .216415f),
            listOf(.412935f, .445519f, .448107f),
            listOf(-.903672f, -.129180f, .408275f),
            listOf(-8.269171f, 1.628086f),
        ),
        Expected(
            .4f,
            3.2f,
            listOf(.176773f, .186317f, .190886f),
            listOf(.901675f, .914057f, .912189f),
            listOf(.023302f, -.199137f, .979695f),
            listOf(.520201f, 3.206124f),
        ),
        Expected(
            .1f,
            .12f,
            listOf(.013207f, .014442f, .014868f),
            listOf(.733160f, .867699f, .846045f),
            listOf(-.079813f, -.135474f, .987561f),
            listOf(-.265160f, .496419f),
        ),
    )

class WaterGlassTracerTest {
    private val tracer = Tracer()

    private fun eye(x: Float, y: Float) = EyeRay().also { tracer.eye(x, y, it) }

    private fun reflected(ray: EyeRay, colors: WaterGlassColors = WaterGlassColors.Light) =
        FloatArray(3).also { Room(colors).reflected(ray, false, it) }

    @Test
    fun itGivesTheMocksNumbers() {
        for (expected in Mock) {
            val ray = eye(expected.x, expected.y)
            val where = "${expected.x}, ${expected.y}"

            assertTrue(ray.hit, where)
            assertFalse(ray.floor, where)
            assertNear(expected.reflected, reflected(ray).toList(), "$where reflected")
            assertNear(expected.through, ray.through.toList(), "$where through")
            assertNear(expected.direction, listOf(ray.dx, ray.dy, ray.dz), "$where direction")
            assertNear(expected.onWall, listOf(ray.wallX, ray.wallY), "$where wall")
        }
    }

    @Test
    fun aRayCanLandOnTheTable() {
        val ray = eye(-.55f, .25f)

        assertTrue(ray.hit && ray.floor)
        assertNear(listOf(-.581276f, -.319397f), listOf(ray.floorX, ray.floorZ), "floor")
        assertNear(listOf(.880445f, .928612f, .921222f), ray.through.toList(), "through")
    }

    @Test
    fun aRayBesideTheGlassMissesIt() {
        assertFalse(eye(1.2f, 1f).hit)
    }

    @Test
    fun aRayThroughTheMiddleOfTheWaterComesOutMirrored() {
        val right = eye(.3f, 1.5f)
        val left = eye(-.3f, 1.5f)

        assertTrue(right.wallX < -.3f, "${right.wallX}")
        assertTrue(left.wallX > .3f, "${left.wallX}")
    }

    @Test
    fun theLeftHalfIsTheRightHalfMirrored() {
        for ((x, y) in listOf(.2f to .5f, .55f to 1.8f, .9f to 2.9f, .98f to 3.4f, .55f to .25f)) {
            val one = eye(x, y)
            val other = eye(-x, y)
            val where = "$x, $y"
            val room = Room(WaterGlassColors.Dark)
            val mirrored = FloatArray(3).also { room.reflected(one, true, it) }
            val traced = FloatArray(3).also { room.reflected(other, false, it) }

            assertEquals(one.hit, other.hit, where)
            assertEquals(one.floor, other.floor, where)
            assertNear(mirrored.toList(), traced.toList(), where)
            assertNear(one.through.toList(), other.through.toList(), where)
            assertNear(listOf(-one.dx, one.dy, one.dz), listOf(other.dx, other.dy, other.dz), where)
            if (!one.floor) assertNear(listOf(-one.wallX), listOf(other.wallX), where)
        }
    }

    @Test
    fun theTableLightIsPlainAwayFromTheGlassAndShadedBehindIt() = runTest {
        val light = traceTableLight(coroutineContext)
        val out = FloatArray(3)

        var sum = 0f
        var count = 0
        var x = -1.4f
        while (x < -1.1f) {
            var z = -5f
            while (z < -2f) {
                light.at(x, z, out)
                sum += out[1]
                count++
                z += .1f
            }
            x += .05f
        }
        assertTrue(abs(sum / count - 1) < .02f, "${sum / count}")

        var darkest = 1f
        var brightest = 1f
        var z = -4f
        while (z < 0f) {
            var across = 0f
            while (across < 3f) {
                light.at(across, z, out)
                darkest = minOf(darkest, out[1])
                brightest = maxOf(brightest, out[1])
                across += .05f
            }
            z += .05f
        }
        assertTrue(darkest < .7f, "the shadow: $darkest")
        assertTrue(brightest > 1.3f, "the light it gathers: $brightest")
    }

    private fun assertNear(expected: List<Float>, actual: List<Float>, what: String) {
        assertEquals(expected.size, actual.size, what)
        for (i in expected.indices) {
            assertTrue(
                abs(expected[i] - actual[i]) < 1e-3f,
                "$what: expected $expected, was $actual",
            )
        }
    }
}
