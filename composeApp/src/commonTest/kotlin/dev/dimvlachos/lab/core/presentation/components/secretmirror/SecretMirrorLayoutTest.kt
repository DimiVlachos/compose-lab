package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecretMirrorLayoutTest {
    private val tall = listOf(427 to 844, 412 to 780, 402 to 760, 360 to 690, 360 to 640)
    private val wide = listOf(780 to 270, 780 to 250)
    private val tablets = listOf(1280 to 800, 800 to 1280)

    private fun each(check: (MirrorLayout, Float, Float, String) -> Unit) {
        for ((w, h) in tall + wide) {
            check(mirrorLayout(w.toFloat(), h.toFloat()), w.toFloat(), h.toFloat(), "${w}x$h")
        }
    }

    @Test
    fun ringsAreLargeEnoughAndInsideTheCard() = each { layout, width, height, at ->
        val r = layout.r
        assertTrue(r >= 40f, "$at: R $r")
        assertEquals(3, layout.rings.size)
        assertTrue(layout.card.right <= width - 14f + .01f && layout.card.bottom <= height, at)
        for (ring in layout.rings) {
            for (point in inkOutline) {
                val x = ring.x + point.x * r
                val y = ring.y + point.y * .62f * r
                assertTrue(x > layout.card.left && x < layout.card.right, "$at: ink at x $x")
                assertTrue(y > layout.card.top && y < layout.card.bottom, "$at: ink at y $y")
            }
            assertTrue(ring.y - .62f * r >= layout.card.top, "$at: ring above the card")
        }
    }

    @Test
    fun ringsAreClearOfEachOther() = each { layout, _, _, at ->
        val r = layout.r
        for (a in layout.rings) for (b in layout.rings) {
            if (a == b) continue
            val apart = Offset((b.x - a.x) / r, (b.y - a.y) / (.62f * r))
            for (point in inkOutline) {
                val toFoot = hypot(point.x - apart.x, point.y - apart.y)
                assertTrue(toFoot >= 1.07f, "$at: ink under the next mirror")
                for (other in inkOutline) {
                    val gap = hypot(point.x - other.x - apart.x, point.y - other.y - apart.y)
                    assertTrue(gap >= .1f, "$at: rings touch")
                }
            }
        }
    }

    @Test
    fun theMirrorStaysUnderTheHeaderOnEveryRing() = each { layout, _, _, at ->
        for (ring in layout.rings) {
            val top = ring.y - (1.13f + .62f) * layout.r
            assertTrue(top >= layout.headerBottom, "$at: mirror top $top")
        }
    }

    @Test
    fun theParkedMirrorsLidClearsTheTopOfTheStage() {
        for ((w, h) in tall + wide + tablets) {
            val layout = mirrorLayout(w.toFloat(), h.toFloat())
            // Parked it is .4 of its size.
            val top = layout.park.y - (1.13f + .62f) * .4f * layout.r
            assertTrue(top >= 4f, "${w}x$h: lid top $top")
        }
    }

    @Test
    fun noDragStartsNearASideEdge() = each { layout, width, _, at ->
        for (ring in layout.rings) {
            assertTrue(ring.x - layout.r >= 40f && ring.x + layout.r <= width - 40f, at)
        }
        // The parked mirror is .4 of its size, grabbed with 10 to spare.
        val reach = .4f * layout.r + 10f
        assertTrue(layout.park.x - reach >= 40f && layout.park.x + reach <= width - 40f, at)
    }

    @Test
    fun theTallScreenZigzagsUnderTheHeader() {
        val layout = mirrorLayout(427f, 844f)
        assertFalse(layout.wide)
        assertTrue(layout.showActions)
        assertEquals(73f, layout.r)
        assertEquals(66f, layout.headerBottom)
        assertEquals(14f, layout.card.left)
        assertEquals(76f, layout.card.top)
        assertEquals(399f, layout.card.width)
        assertEquals(Offset(389f, 38f), layout.eye)
        assertEquals(Offset(325f, 56f), layout.park)
        assertEquals(layout.rings[0].x, layout.rings[2].x)
        assertTrue(layout.rings[1].x > layout.rings[0].x)
    }

    @Test
    fun theShortPhoneKeepsTheRowOfActions() {
        val layout = mirrorLayout(360f, 640f)
        assertTrue(layout.showActions)
        // The row is 48 high, 12 under the card, above the tab bar's 80.
        assertTrue(layout.card.bottom + 12f + 48f <= 640f - 80f, "card to ${layout.card.bottom}")
    }

    @Test
    fun theWideScreenSetsTheRingsSideBySide() {
        for ((w, h) in wide) {
            val layout = mirrorLayout(w.toFloat(), h.toFloat())
            assertTrue(layout.wide)
            assertFalse(layout.showActions)
            assertEquals(52f, layout.card.top)
            assertEquals(h - 8f, layout.card.bottom)
            assertEquals(1, layout.rings.map { it.y }.distinct().size)
            assertEquals(layout.card.center.x, layout.rings[1].x, .01f)
            val left = layout.rings[1].x - layout.rings[0].x
            assertEquals(left, layout.rings[2].x - layout.rings[1].x, .01f)
        }
    }

    @Test
    fun aTabletWideStageKeepsTheLargestMirror() {
        val layout = mirrorLayout(1280f, 800f)
        assertEquals(84f, layout.r)
        assertTrue(abs(layout.rings[1].x - 640f) < .01f)
    }

    @Test
    fun theRowsAreThirdsOfTheCard() {
        val layout = mirrorLayout(427f, 844f)
        assertEquals(layout.card.height / 3f, layout.rowHeight)
        assertEquals(92f / layout.r, layout.textScale)
        assertEquals(1.5f, mirrorLayout(360f, 640f).textScale)
    }
}
