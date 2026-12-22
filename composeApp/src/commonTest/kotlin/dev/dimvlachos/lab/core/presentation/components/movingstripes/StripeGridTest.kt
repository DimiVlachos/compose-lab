package dev.dimvlachos.lab.core.presentation.components.movingstripes

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StripeGridTest {
    private val densities = listOf(1f, 2f, 2.53125f, 2.625f, 3f, 3.5f, 4f)

    private fun grid(density: Float) =
        StripeGrid((411 * density).roundToInt(), (823 * density).roundToInt(), density)

    @Test
    fun aStageHeightThatLeavesThePictureAsTallMakesTheSameGrid() {
        val tall = StripeGrid(widthPx = 1281, stageHeightPx = 2277, density = 3f)
        val shorter = StripeGrid(widthPx = 1281, stageHeightPx = 2200, density = 3f)
        assertEquals(tall.ph, shorter.ph)
        assertEquals(tall, shorter)
        assertEquals(tall.hashCode(), shorter.hashCode())
    }

    @Test
    fun anotherPictureHeightMakesAnotherGrid() {
        assertNotEquals(
            StripeGrid(widthPx = 1281, stageHeightPx = 2277, density = 3f),
            StripeGrid(widthPx = 1281, stageHeightPx = 1500, density = 3f),
        )
    }

    @Test
    fun aStripIsAWholeNumberOfDevicePixels() {
        for (d in densities) {
            val g = grid(d)
            assertTrue(g.slit >= 1 && g.gear >= 4, "at $d: slit ${g.slit}, gear ${g.gear}")
            assertEquals(d / g.q, g.s, "at $d")
            assertEquals(g.slit * g.gear * g.q, g.momentPx, "at $d")
        }
    }

    @Test
    fun aStripIsThreePixelsOnDenseScreensAndTwoOnTheClips() {
        assertEquals(3, grid(3.5f).let { it.slit * it.q })
        assertEquals(3, grid(4f).let { it.slit * it.q })
        assertEquals(2, grid(2.53125f).let { it.slit * it.q })
        assertEquals(2, grid(3f).let { it.slit * it.q })
    }

    @Test
    fun theStopsAreWholeMomentsApart() {
        for (d in densities) {
            val g = grid(d)
            assertEquals(0, g.home % g.momentPx, "home at $d")
            assertEquals(0, (g.home - g.end) % g.momentPx, "end at $d")
            assertTrue(g.home < g.widthPx && g.end < 0, "at $d: ${g.end}..${g.home}")
        }
    }

    @Test
    fun theClearShareIsOneInFour() {
        for (d in densities) {
            val g = grid(d)
            val rows = g.moments * g.slit
            var clear = 0
            for (x in 0 until g.gear * rows) for (y in 0 until rows) {
                if (g.strip(x, y) == 0) clear++
            }
            assertEquals(g.gear * rows * rows, clear * g.moments, "at $d")
        }
    }

    @Test
    fun movingByOneMomentAdvancesEveryPixelsStripByOne() {
        for (d in densities) {
            val g = grid(d)
            val moment = g.momentPx / g.q
            for (x in -2 * moment..2 * moment) for (y in 0 until 3 * g.moments * g.slit) {
                assertEquals((g.strip(x, y) + 1) % g.moments, g.strip(x + moment, y), "at $d")
                assertEquals((g.moments - g.strip(x, y)) % g.moments, g.momentAt(x, y))
            }
        }
    }
}
