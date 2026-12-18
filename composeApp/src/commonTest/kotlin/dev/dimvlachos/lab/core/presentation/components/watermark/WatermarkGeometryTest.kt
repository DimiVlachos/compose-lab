package dev.dimvlachos.lab.core.presentation.components.watermark

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WatermarkGeometryTest {
    // The prototype's phone: a 360 by 690 screen, the bubble 221 by 98 at the right of the chat.
    private fun geometry() = WatermarkGeometry().apply { layout(360f, 690f, 221f, 98f, 127f, 420f) }

    @Test
    fun theSheetIsTheBubbleWithAPalmOfPaperUnderIt() {
        val g = geometry()
        assertEquals(98f + 137f, g.sheetH)
        assertEquals(minOf((360f - 34f) / 221f, 690f * .62f / 235f, 1.5f), g.lift)
    }

    @Test
    fun atRestTheSheetIsTheBubbleInItsSlot() {
        val g = geometry()
        val p = SheetPose()
        g.pose(0f, 0f, 0f, p)
        assertEquals(1f, p.k)
        assertEquals(127f + 221f / 2, p.cx)
        assertEquals(420f + 98f / 2, p.cy)
        assertEquals(98f, p.hv)
        assertEquals(0f, p.paper)
        for (i in 0..3) assertEquals(WatermarkGeometry.BubbleCorners[i], g.corner(i, p.paper))
    }

    @Test
    fun heldUpTheSheetIsCentredInTheWindowLight() {
        val g = geometry()
        val p = SheetPose()
        g.pose(1f, 0f, 0f, p)
        assertEquals(180f, p.cx)
        assertEquals(g.sheetH, p.hv)
        assertEquals(g.lift, p.k)
        assertEquals(1f, p.paper)
        assertEquals(1f, p.light)
        for (i in 0..3) assertEquals(WatermarkGeometry.SheetCorner, g.corner(i, p.paper))
        val top = p.cy - p.hv * p.k / 2
        val bottom = p.cy + p.hv * p.k / 2
        assertTrue(top > 40f && bottom < 690f - 20f, "$top to $bottom")
    }

    // The whole lift at the state's own 1/120 s steps: the outline's height and corners grow in one
    // eased motion, with no step that jumps.
    @Test
    fun theOutlineMorphsFromTheBubbleToTheSheetWithNoJump() {
        val s = WatermarkState()
        s.layout(360f, 690f, 221f, 98f, 127f, 420f)
        s.show()
        val g = s.geometry
        val p = SheetPose()
        var lastH = 98f
        var lastR = FloatArray(4) { WatermarkGeometry.BubbleCorners[it] }
        var maxH = 0f
        var maxR = 0f
        var steps = 0
        while (s.t < 1f && steps < 1000) {
            s.step(1f / 120f)
            steps++
            g.pose(s.t, 0f, 0f, p)
            maxH = maxOf(maxH, abs(p.hv - lastH) / (g.sheetH - 98f))
            lastH = p.hv
            for (i in 0..3) {
                val r = g.corner(i, p.paper)
                val span = abs(WatermarkGeometry.SheetCorner - WatermarkGeometry.BubbleCorners[i])
                maxR = maxOf(maxR, abs(r - lastR[i]) / span)
                lastR[i] = r
            }
        }
        assertEquals(1f, s.t)
        assertEquals(g.sheetH, lastH)
        // Not 3 %: the prototype grows the height over .12 to .7 of the lift and turns
        // the corners over .17 to .5, so at the softened 1.5 s their largest 1/120 s steps are
        // 3.95 % and 5.9 % of their spans.
        assertTrue(maxH <= .04f, "height step $maxH of its span")
        assertTrue(maxR <= .06f, "corner step $maxR of its span")
    }

    // A relayout while the sheet is up re-reads the bubble's slot, so lowering lands on the real
    // bubble.
    @Test
    fun theSlotIsReadAgainOnEveryLayout() {
        val s = WatermarkState()
        s.layout(360f, 690f, 221f, 98f, 127f, 420f)
        s.show()
        repeat(240) { s.step(1f / 120f) }
        assertEquals(1f, s.t)
        s.layout(360f, 650f, 221f, 98f, 127f, 380f)
        assertEquals(380f, s.geometry.slotY)
        s.hide()
        repeat(240) { s.step(1f / 120f) }
        assertEquals(0f, s.t)
        val p = SheetPose()
        s.geometry.pose(0f, 0f, 0f, p)
        assertEquals(380f + 49f, p.cy)
    }
}
