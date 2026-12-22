package dev.dimvlachos.lab.core.presentation.components.stereocard

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StereoOpticsTest {
    private val geometry = StereoGeometry.of(427f, 800f)

    // The dock's sky, its family, and its branch in front.
    private val far = 0f
    private val middle = 6.6f
    private val near = 12.5f

    private fun gap(disparity: Float, u: Float) =
        layerGap(disparity, u, geometry.s, geometry.u, geometry.pw)

    private fun sweep(step: Float) =
        generateSequence(0f) { it + step }.takeWhile { it < geometry.u }

    @Test
    fun slidingOnlyEverNarrowsTheGap() {
        for (disparity in listOf(far, 1.2f, 3.4f, middle, 9.4f, near)) {
            var last = Float.MAX_VALUE
            for (u in sweep(.5f)) {
                val gap = gap(disparity, u)
                assertTrue(gap <= last + 1e-4f, "disparity $disparity widens at $u")
                assertTrue(gap >= 0f, "disparity $disparity goes negative at $u")
                last = gap
            }
        }
    }

    @Test
    fun farLayersMeetBeforeMiddleOnesAndNearOnesLast() {
        fun meet(disparity: Float) =
            sweep(.1f).firstOrNull { gap(disparity, it) < 1f } ?: geometry.u

        assertTrue(meet(far) < meet(middle), "${meet(far)} !< ${meet(middle)}")
        assertTrue(meet(middle) < meet(near), "${meet(middle)} !< ${meet(near)}")
    }

    @Test
    fun everyGapIsClosedAtTheLock() {
        for (disparity in listOf(far, middle, near)) assertEquals(0f, gap(disparity, geometry.u))
        assertEquals(0f, separation(geometry.u, geometry.s))
        assertEquals(0f, baseline(geometry.u, geometry.s, geometry.u))
    }

    @Test
    fun thePrintsStartAsShot() {
        assertEquals(geometry.s, separation(0f, geometry.s))
        assertEquals(1f, baseline(0f, geometry.s, geometry.u))
    }

    @Test
    fun softMaxBendsWithoutAStepAtEitherEnd() {
        for (x in listOf(-12f, 12f)) {
            assertTrue(abs(softMax0(x - 1e-3f) - softMax0(x + 1e-3f)) < .01f, "step at $x")
        }
        assertEquals(0f, softMax0(-12f))
        assertEquals(12f, softMax0(12f))
        assertEquals(3f, softMax0(0f))
    }

    @Test
    fun aGroundPlanesDisparityRunsEvenlyDownThePicture() {
        val (a, b) = groundPlane(d0 = 3.4f, y0 = 60f, d1 = 11f, y1 = 116f)

        assertEquals(3.4f, layerDisparity(a, b, 60f), 1e-4f)
        assertEquals(7.2f, layerDisparity(a, b, 88f), 1e-4f)
        assertEquals(11f, layerDisparity(a, b, 116f), 1e-4f)
    }
}
