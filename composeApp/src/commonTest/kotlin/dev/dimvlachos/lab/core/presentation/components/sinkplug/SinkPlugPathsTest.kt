package dev.dimvlachos.lab.core.presentation.components.sinkplug

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Geometry = SinkPlugGeometry(380f)

// How far the farthest corner of the basin is from the drain.
private val Reach = hypot(Geometry.drainX, Geometry.drainY)

class SinkPlugPathsTest {
    @Test
    fun aLetterGoesFromItsHomeIntoTheDrain() {
        val point = PathPoint()

        Geometry.letterPath(40f, 30f, 0f, point)
        assertEquals(40f, point.x)
        assertEquals(30f, point.y)
        assertEquals(1f, point.scale)

        Geometry.letterPath(40f, 30f, 1f, point)
        assertEquals(Geometry.drainX, point.x, .1f)
        assertEquals(Geometry.drainY, point.y, .1f)
        assertEquals(0f, point.scale, .01f)
    }

    @Test
    fun aLetterWindsClockwiseAtTheDrain() {
        val point = PathPoint()
        var turned = 0f
        var last: Float? = null
        for (step in 57..95) {
            Geometry.letterPath(40f, 30f, step / 100f, point)
            val angle = atan2(point.y - Geometry.drainY, point.x - Geometry.drainX)
            last?.let {
                var by = angle - it
                if (by < -PI) by += (2 * PI).toFloat()
                assertTrue(by > 0f, "it turned back at $step by $by")
                turned += by
            }
            last = angle
        }
        assertTrue(turned > 6f, "only $turned rad")
    }

    @Test
    fun theFullBasinIsWetToItsCorners() {
        for (width in listOf(300f, 380f, 768f)) {
            val geometry = SinkPlugGeometry(width)

            assertTrue(
                geometry.waterRadius(0f) > hypot(geometry.drainX, geometry.drainY),
                "dry corners at $width",
            )
        }
    }

    @Test
    fun theWaterDrawsInWithoutStepsAndLeavesNothing() {
        var last = Geometry.waterRadius(0f)
        assertTrue(last > Reach)
        for (step in 1..999) {
            val radius = Geometry.waterRadius(step / 1000f)
            assertTrue(radius <= last + .01f, "it spread again at $step")
            assertTrue(last - radius < 2f, "a step of ${last - radius} at $step")
            last = radius
        }
        assertTrue(Geometry.waterRadius(1f) < 0f)
        assertEquals(8.2f, waterInset(0f), .001f)
        assertEquals(12.2f, waterInset(1f), .001f)
    }

    @Test
    fun theChainKeepsItsLength() {
        val chain = SinkPlugChain()
        for ((x, y) in
            listOf(
                Geometry.drainX to Geometry.drainY,
                Geometry.parkX to Geometry.parkY,
                Geometry.drainX - 10f to 10f,
            )) {
            chain.hang(Geometry, x, y)

            var length = 0f
            for (i in 1..ChainSteps) {
                length += hypot(chain.x[i] - chain.x[i - 1], chain.y[i] - chain.y[i - 1])
            }
            assertEquals(ChainLength, length, .2f)
            assertEquals(x, chain.x[0])
            assertEquals(y, chain.y[0])
            assertEquals(Geometry.anchorX, chain.x[ChainSteps])
            assertEquals(Geometry.anchorY, chain.y[ChainSteps])
            for (bead in 0 until ChainBeads) {
                assertTrue(abs(chain.beadX[bead] - Geometry.anchorX) <= ChainLength)
            }
        }
    }

    @Test
    fun stillWaterPacksAsAnOpaqueFlatMapAndAPokeShows() {
        val waves = SinkPlugWaves(380f)
        val map = IntArray(waves.columns * waves.rows)

        waves.pack(map)
        assertTrue(map.all { it == 0xFF808080.toInt() })

        waves.poke(100f, 30f, 4.5f, -.34f)
        repeat(10) { waves.step() }
        waves.pack(map)
        assertTrue(map.all { it ushr 24 == 255 })
        assertTrue(map.any { it != 0xFF808080.toInt() })
        assertTrue(waves.active)

        repeat(2000) { waves.step() }
        assertTrue(!waves.active)
    }
}
