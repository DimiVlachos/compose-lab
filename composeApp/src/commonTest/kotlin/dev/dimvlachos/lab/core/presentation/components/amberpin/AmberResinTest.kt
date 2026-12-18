package dev.dimvlachos.lab.core.presentation.components.amberpin

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class AmberResinTest {
    // Carol's message with the resin's margin round it, 300 dp down a 360 dp wide chat, and the
    // pinned bar's 50 × 36 dp cabochon at its top left.
    private val slab = Rect(14f, 300f, 14f + 282f, 300f + 118f)
    private val bezel = Rect(12f, 11f, 62f, 47f)

    private fun inside(r: Rect, x: Float, y: Float): Boolean {
        val dx = (x - r.center.x) / (r.width / 2)
        val dy = (y - r.center.y) / (r.height / 2)
        return dx * dx + dy * dy <= 1f
    }

    @Test
    fun theCutStartsRoundTheWholeSlabSoNothingVanishes() {
        val cut = cutOval(0f, slab, bezel)
        assertTrue(inside(cut, slab.left, slab.top), "$cut")
        assertTrue(inside(cut, slab.right, slab.top), "$cut")
        assertTrue(inside(cut, slab.left, slab.bottom), "$cut")
        assertTrue(inside(cut, slab.right, slab.bottom), "$cut")
    }

    @Test
    fun theCutClosesInWithNoStepAndEndsAsTheBezel() {
        // The lift's 1365 ms at 60 frames a second.
        val frames = 82
        val cuts = (0..frames).map { cutOval(it / frames.toFloat(), slab, bezel) }
        val w0 = cuts.first().width
        val h0 = cuts.first().height
        for ((a, b) in cuts.zipWithNext()) {
            assertTrue(abs(b.width - a.width) / w0 < .04f, "$a → $b")
            assertTrue(abs(b.height - a.height) / h0 < .04f, "$a → $b")
        }
        val end = cuts.last()
        assertTrue(abs(end.center.x - bezel.center.x) < .5f, "$end")
        assertTrue(abs(end.center.y - bezel.center.y) < .5f, "$end")
        assertTrue(end.width < bezel.width && end.height < bezel.height, "$end")
    }

    @Test
    fun theFrontStartsAsATongueDownTheMiddle() {
        val w = slab.width
        val h = slab.height
        assertTrue(frontY(w / 2, 0f, w, h) < 0f, "nothing is covered before the pour")
        val middle = frontY(w / 2, .5f, w, h)
        val edge = frontY(4f, .5f, w, h)
        val other = frontY(w - 4f, .5f, w, h)
        assertTrue(middle > 0f, "the tongue has started down: $middle")
        assertTrue(middle > edge + 20f && middle > other + 20f, "$edge $middle $other")
        assertTrue(frontY(4f, 1f, w, h) >= h, "at the end the front is past the foot")
        assertTrue(frontY(w / 2, 1f, w, h) >= h)
    }

    @Test
    fun theMeltDrainsFromTheTopEdgesFirst() {
        val w = slab.width
        val h = slab.height
        assertTrue(meltY(w / 2, 0f, w, h) < 0f)
        assertTrue(meltY(4f, .5f, w, h) > meltY(w / 2, .5f, w, h))
        assertTrue(meltY(w / 2, 1f, w, h) >= h)
    }
}
