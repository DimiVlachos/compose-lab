package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun alpha(colour: Int) = colour ushr 24

class ButterPoolTest {
    @Test
    fun noTriangleOfThePoolTurnsOver() {
        val pool = ButterPool()
        for (row in seeds) {
            for (m in meltSteps.drop(1)) {
                pool.set(posed(f = 1f, m = m, row = row), butterNoise)
                assertNotTurnedOver(pool.positions, ButterPool.Sheet, "melt $m, row $row")
                val rim = "rim, melt $m, row $row"
                assertNotTurnedOver(pool.rimPositions, ButterPool.Rim, rim, 3.4f)
            }
        }
    }

    // A ray's end is seen where it lies outside the pat's foot; under it the march may well jump.
    private fun seen(pool: ButterPool, shape: ButterShape, ray: Int): Boolean {
        val end = (4 * 120 + ray) * 2
        val x = pool.rimPositions[end] - shape.cx - shape.slide
        val y = (shape.cy - pool.rimPositions[end + 1]) / shape.cosTh
        return shape.box(x, y) > .5f
    }

    @Test
    fun theOutlineGrowsWithoutJumps() {
        val pool = ButterPool()
        val shape = ButterShape()
        for (row in seeds) {
            var before: FloatArray? = null
            var wasSeen = BooleanArray(0)
            var m = 0f
            var time = 0f
            while (m < 1f) {
                pool.set(posed(f = 1f, m = m, row = row, time = time, shape = shape), butterNoise)
                val isSeen = BooleanArray(pool.radius.size) { seen(pool, shape, it) }
                before?.let {
                    for (i in it.indices) {
                        if (!isSeen[i] && !wasSeen[i]) continue
                        val moved = abs(pool.radius[i] - it[i])
                        assertTrue(moved < 2f, "ray $i moved $moved at $m, row $row")
                    }
                }
                before = pool.radius.copyOf()
                wasSeen = isSeen
                m += 1f / (5.75f * 120f)
                time += 1f / 120f
            }
        }
    }

    @Test
    fun nothingIsLeftOnceTheFilmHasGone() {
        val pool = ButterPool()
        pool.set(posed(f = 1f, m = 1f, thin = 1f), butterNoise)

        assertTrue(pool.hot.all { alpha(it) == 0 })
        assertTrue(pool.gloss.all { alpha(it) == 0 })
        assertTrue(pool.glints.all { alpha(it) == 0 })
        assertTrue(pool.rim.all { alpha(it) == 0 })
        assertEquals(0, pool.bubbles)
    }

    @Test
    fun bubblesRiseWhileItIsHotAndNotWithReducedMotion() {
        val pool = ButterPool()
        pool.set(posed(f = 1f, m = .6f), butterNoise)
        assertTrue(pool.bubbles > 10, "${pool.bubbles}")

        pool.set(posed(f = 1f, m = .6f, cool = 1f), butterNoise)
        assertEquals(0, pool.bubbles)

        pool.set(posed(f = 1f, m = .6f, reduced = true), butterNoise)
        assertEquals(0, pool.bubbles)
    }

    @Test
    fun thePoolIsWrittenIntoTheSameArrays() {
        val pool = ButterPool()
        pool.set(posed(f = 1f, m = .2f), butterNoise)
        val positions = pool.positions
        val colours = pool.hot
        val bubbles = pool.bubblePositions

        pool.set(posed(f = 1f, m = .8f), butterNoise)

        assertSame(positions, pool.positions)
        assertSame(colours, pool.hot)
        assertSame(bubbles, pool.bubblePositions)
    }
}
