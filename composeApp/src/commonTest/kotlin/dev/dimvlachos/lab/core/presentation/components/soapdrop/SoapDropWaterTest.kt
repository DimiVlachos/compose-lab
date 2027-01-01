package dev.dimvlachos.lab.core.presentation.components.soapdrop

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SoapDropWaterTest {

    @Test
    fun `a splash leans the water away from its centre and then settles and sleeps`() {
        val water = SoapWater(width = 360f, height = 602f)

        water.splat(180f, 300f, radius = 17f, amount = .6f)
        water.advance(1f / 120f, hidden = false)

        assertTrue(water.moving)
        assertTrue(water.slopeX(170f, 300f) > 0f)
        assertTrue(water.slopeX(190f, 300f) < 0f)
        assertTrue(water.slopeY(180f, 290f) > 0f)
        assertTrue(water.slopeY(180f, 310f) < 0f)

        repeat(600) { water.advance(1f / 60f, hidden = false) }

        assertFalse(water.moving)
        assertTrue(water.heights.all { it == 0f })
        assertEquals(0f, water.slopeX(170f, 300f))
    }

    @Test
    fun `a frame advanced in substeps slopes the water as one advanced whole`() {
        val whole = SoapWater(width = 120f, height = 200f)
        val cut = SoapWater(width = 120f, height = 200f)
        whole.splat(60f, 100f, radius = 9f, amount = -.9f)
        cut.splat(60f, 100f, radius = 9f, amount = -.9f)

        whole.advance(1f / 60f, hidden = false)
        for (left in 5 downTo 0) cut.advance(1f / 360f, hidden = false, after = left / 360f)

        assertContentEquals(whole.slopesX, cut.slopesX)
        assertContentEquals(whole.slopesY, cut.slopesY)
        assertTrue(cut.slopesX.any { it != 0f })
    }

    @Test
    fun `a splash far outside the stage is ignored`() {
        val water = SoapWater(width = 360f, height = 602f)

        water.splat(-60f, 300f, radius = 17f, amount = .6f)

        assertFalse(water.moving)
    }

    @Test
    fun `the water moves the same however the time is cut into frames`() {
        val slow = SoapWater(width = 120f, height = 200f)
        val fast = SoapWater(width = 120f, height = 200f)
        slow.splat(60f, 100f, radius = 9f, amount = -.9f)
        fast.splat(60f, 100f, radius = 9f, amount = -.9f)

        repeat(30) { slow.advance(1f / 60f, hidden = true) }
        repeat(60) { fast.advance(1f / 120f, hidden = true) }

        assertContentEquals(slow.heights, fast.heights)
    }
}
