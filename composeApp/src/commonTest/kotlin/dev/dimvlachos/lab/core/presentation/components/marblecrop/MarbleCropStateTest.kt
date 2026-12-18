package dev.dimvlachos.lab.core.presentation.components.marblecrop

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarbleCropStateTest {
    // A 360 by 760 dp phone with a 460 dp stage under a 76 dp bar: the photo is 268 by 335.
    private fun crop(reduced: Boolean = false) =
        MarbleCropState(Random(3)).apply {
            reducedMotion = reduced
            layout(360f, 760f, DpBox(0f, 76f, 360f, 460f))
        }

    private fun MarbleCropState.run(seconds: Float) {
        var left = seconds
        while (left > 0f) {
            step(H)
            left -= H
        }
    }

    private fun MarbleCropState.settle() {
        var n = 0
        while ((anim != null || !crop.same(visible)) && n < 2000) {
            step(H)
            n++
        }
    }

    private fun MarbleCropState.drag(chisel: Chisel, dx: Float, dy: Float) {
        val h = handle(chisel)
        assertTrue(pressStart(h.x, h.y))
        for (i in 1..5) {
            run(.06f)
            pressMove(h.x + dx * i / 5, h.y + dy * i / 5)
        }
        run(.12f)
        pressEnd()
        settle()
    }

    @Test
    fun itOpensWholeWithNothingToUndo() {
        val s = crop()
        assertTrue(s.crop.isFull)
        assertEquals(3024 to 3780, MarbleCropState.pixels(s.crop))
        assertFalse(s.canUndo)
        assertFalse(s.canReset)
        assertEquals(268f, s.photo.w)
        assertEquals(335f, s.photo.h)
    }

    @Test
    fun theSpringChaseNeverPassesTheTargetAndOnlyMovesInward() {
        val s = crop()
        val h = s.handle(Chisel.B)
        s.pressStart(h.x, h.y)
        s.run(.04f)
        s.pressMove(h.x, h.y - s.photo.h * .1f)
        val speeds = mutableListOf<Float>()
        var last = s.visible.b
        repeat(120) {
            s.step(H)
            val b = s.visible.b
            assertTrue(b <= last + 1e-6f, "the bottom edge moved back out: $last -> $b")
            assertTrue(b >= s.crop.b - 1e-6f, "the edge passed the target: $b < ${s.crop.b}")
            speeds += (last - b) * s.photo.h / H
            last = b
        }
        val first = speeds.first { it > .5f }
        val peak = speeds.max()
        assertTrue(first < peak * .4f, "the edge leapt off at $first of $peak px/s")
        assertTrue(
            peak <= MarbleCropState.TopSpeed + 1f,
            "faster than the stone's top speed: $peak",
        )
        s.pressEnd()
    }

    @Test
    fun aChiselNeverPutsStoneBack() {
        val s = crop()
        s.drag(Chisel.R, -s.photo.w * .2f, 0f)
        val carved = s.crop
        s.drag(Chisel.R, 60f, 0f)
        assertTrue(s.crop.same(carved))
        assertEquals(1, s.history.size)
    }

    @Test
    fun aCornerCarvesTwoEdges() {
        val s = crop()
        s.drag(Chisel.TR, -s.photo.w * .12f, s.photo.h * .08f)
        assertTrue(s.crop.r < .9f && s.crop.t > .06f)
        assertEquals(0f, s.crop.l)
        assertEquals(1f, s.crop.b)
    }

    @Test
    fun theCropStopsAtItsMinimum() {
        val s = crop()
        s.drag(Chisel.L, s.photo.w * 2f, 0f)
        assertTrue(abs(s.crop.r - s.crop.l - MarbleCropState.Min) < .002f, "${s.crop}")
        s.drag(Chisel.B, 0f, -s.photo.h * 2f)
        assertTrue(abs(s.crop.b - s.crop.t - MarbleCropState.Min) < .002f, "${s.crop}")
    }

    @Test
    fun theHermiteStartsAtTheEdgesSpeedAndEndsAtRest() {
        val from = CropRect(.1f, 0f, 1f, .8f)
        val to = CropRect.Full
        val a = CropAnim(from, to, 1.25f, floatArrayOf(0f, 0f, .3f, -.2f))
        assertEquals(.3f, a.velocity(MarbleSide.B, 0f), 1e-5f)
        assertEquals(-.2f, a.velocity(MarbleSide.L, 0f), 1e-5f)
        for (side in MarbleSide.entries) {
            assertEquals(from[side], a.position(side, 0f), 1e-5f)
            assertEquals(to[side], a.position(side, 1f), 1e-5f)
            assertEquals(0f, a.velocity(side, 1f), 1e-5f)
        }
    }

    @Test
    fun aSecondTapKeepsTheEdgesSpeed() {
        val s = crop()
        s.drag(Chisel.R, -s.photo.w * .2f, 0f)
        s.reset()
        while (s.anim!!.t < s.anim!!.duration * .45f) s.step(H)
        val before = s.velocity(MarbleSide.R) * s.photo.w
        val inAir = s.chips.count { it.phase == ChipPhase.Back && it.visible && it.alpha > .05f }
        s.undo()
        val fusing = s.chips.count { it.phase == ChipPhase.Fuse }
        s.step(H)
        val after = s.velocity(MarbleSide.R) * s.photo.w
        assertTrue(abs(before) > 20f, "$before")
        assertTrue(abs(after - before) < abs(before) * .15f, "$before -> $after px/s")
        assertTrue(inAir == 0 || fusing >= inAir, "$inAir in the air, $fusing fusing")
    }

    @Test
    fun returningChipsFuseOnlyAfterTheEdgePassesThem() {
        val s = crop()
        s.drag(Chisel.B, 0f, -s.photo.h * .3f)
        s.run(4f)
        s.reset()
        var early = 0
        var fused = 0
        while (s.anim != null) {
            s.step(H)
            val a = s.anim ?: break
            for (k in s.chips) {
                if (k.phase != ChipPhase.Fuse) continue
                fused++
                if (a.t < k.edgeTime) early++
            }
        }
        assertTrue(fused > 0)
        assertEquals(0, early)
        assertTrue(s.crop.isFull && s.visible.isFull)
    }

    @Test
    fun aCarveBreaksChipsThatFallOrFadeAway() {
        val s = crop()
        s.drag(Chisel.B, 0f, -s.photo.h * .25f)
        assertTrue(s.chipsMade > 20, "${s.chipsMade}")
        s.run(5f)
        assertTrue(s.chips.isEmpty() && s.dust.isEmpty())
        assertFalse(s.busy)
    }

    @Test
    fun aspectRectsFitEachRatio() {
        val s = crop()
        val p = s.photo
        for (a in listOf(Aspect.Square, Aspect.ThreeTwo, Aspect.SixteenNine)) {
            val r = s.aspectRect(a)
            val w = (r.r - r.l) * p.w
            val h = (r.b - r.t) * p.h
            assertEquals(a.ratio, w / h, .01f, "$a")
            assertTrue(r.l >= 0f && r.t >= 0f && r.r <= 1f && r.b <= 1f, "$a $r")
        }
        val square = s.aspectRect(Aspect.Square)
        assertEquals(0f, square.l)
        assertEquals(1f, square.r)
        assertEquals(.47f, (square.t + square.b) / 2, 1e-4f)
        assertTrue(s.aspectRect(Aspect.Original).isFull)
    }

    @Test
    fun anAspectWalksTheChiselsInAndLightsItsChip() {
        val s = crop()
        assertTrue(s.isLit(Aspect.Original))
        s.aspect(Aspect.Square)
        s.settle()
        assertTrue(s.crop.same(s.aspectRect(Aspect.Square)))
        assertTrue(s.isLit(Aspect.Square))
        assertFalse(s.isLit(Aspect.Original))
        s.reset()
        s.settle()
        s.undo()
        s.settle()
        assertTrue(s.isLit(Aspect.Square), "Undo back to Square lights Square")
    }

    @Test
    fun undoAndResetWalkTheHistory() {
        val s = crop()
        s.drag(Chisel.B, 0f, -s.photo.h * .25f)
        val carved = s.crop
        assertEquals(1, s.history.size)
        assertTrue(abs(carved.b - .75f) < .02f, "$carved")
        s.reset()
        s.settle()
        assertTrue(s.crop.isFull && s.visible.isFull)
        assertFalse(s.canReset)
        assertTrue(s.canUndo)
        s.undo()
        s.settle()
        assertTrue(s.crop.same(carved))
        s.undo()
        s.settle()
        assertTrue(s.crop.isFull)
        assertFalse(s.canUndo)
        s.undo()
        s.reset()
        assertNull(s.anim)
    }

    @Test
    fun aSecondPointerIsIgnoredWhileAChiselIsHeld() {
        val s = crop()
        val b = s.handle(Chisel.B)
        val r = s.handle(Chisel.R)
        assertTrue(s.pressStart(b.x, b.y))
        assertFalse(s.pressStart(r.x, r.y))
        assertEquals(Chisel.B, s.held)
        s.pressMove(b.x, b.y - 20f)
        s.pressEnd()
        s.settle()
        assertEquals(1, s.history.size)
        assertEquals(1f, s.crop.r)
    }

    @Test
    fun aRealFingerTakesAChiselFromTheScript() {
        val s = crop()
        val b = s.handle(Chisel.B)
        val r = s.handle(Chisel.R)
        assertTrue(s.pressStart(b.x, b.y, scripted = true))
        s.pressMove(b.x, b.y - 30f)
        assertTrue(s.pressStart(r.x, r.y))
        assertEquals(Chisel.R, s.held)
        assertEquals(1, s.history.size)
        s.pressEnd()
    }

    @Test
    fun grabbingAChiselMidAnimationStopsIt() {
        val s = crop()
        s.drag(Chisel.B, 0f, -s.photo.h * .2f)
        s.reset()
        while (s.anim!!.t < s.anim!!.duration * .4f) s.step(H)
        val h = s.handle(Chisel.B)
        assertTrue(s.pressStart(h.x, h.y))
        assertNull(s.anim)
        assertTrue(s.crop.same(s.visible))
        assertTrue(s.chips.none { it.phase == ChipPhase.Back })
        s.pressMove(h.x, h.y - 30f)
        s.pressEnd()
        s.settle()
        assertTrue(s.crop.b < 1f && !s.crop.isFull)
    }

    @Test
    fun theHeldChiselLiftsSoftly() {
        val s = crop()
        val h = s.handle(Chisel.B)
        s.pressStart(h.x, h.y)
        s.step(H)
        val first = s.lift(Chisel.B)
        assertTrue(first > 0f && first < .6f, "$first")
        s.run(1f)
        assertEquals(1f, s.lift(Chisel.B))
        s.pressEnd()
        s.run(1f)
        assertEquals(0f, s.lift(Chisel.B))
    }

    @Test
    fun doneAgainMidPolishKeepsTheGlowGoing() {
        val s = crop()
        val events = mutableListOf<MarbleEvent>()
        s.onEvent = { events += it }
        s.done()
        s.run(.8f)
        val sheen = s.sheen
        s.done()
        assertTrue(s.sheen >= sheen)
        assertEquals(1, events.count { it == MarbleEvent.Polish })
        assertEquals(2, events.count { it is MarbleEvent.Saved })
        s.run(2f)
        assertTrue(s.sheen < 0f)
    }

    @Test
    fun aNewLayoutClearsTheChips() {
        val s = crop()
        val h = s.handle(Chisel.B)
        s.pressStart(h.x, h.y)
        s.pressMove(h.x, h.y - 60f)
        s.run(.3f)
        assertTrue(s.chips.isNotEmpty())
        s.layout(412f, 900f, DpBox(0f, 76f, 412f, 560f))
        assertTrue(s.chips.isEmpty() && s.dust.isEmpty())
        s.pressEnd()
    }

    @Test
    fun reducedMotionJumpsWithNoChipsOrSheen() {
        val s = crop(reduced = true)
        s.drag(Chisel.B, 0f, -s.photo.h * .25f)
        assertEquals(0, s.chipsMade)
        s.reset()
        s.step(H)
        assertTrue(s.visible.isFull)
        assertTrue(s.chips.isEmpty())
        s.done()
        assertTrue(s.sheen < 0f)
    }

    @Test
    fun eachCutIsAnnounced() {
        val s = crop()
        val events = mutableListOf<MarbleEvent>()
        s.onEvent = { events += it }
        s.drag(Chisel.B, 0f, -s.photo.h * .25f)
        val cut = events.filterIsInstance<MarbleEvent.Cropped>().single().to
        assertEquals(3024 to 2835, MarbleCropState.pixels(cut))
        s.undo()
        assertTrue(events.last() is MarbleEvent.Undone)
        s.settle()
        s.aspect(Aspect.Square)
        assertTrue(events.last() is MarbleEvent.Cropped)
        s.reset()
        assertEquals(MarbleEvent.Reset, events.last())
        assertTrue(events.any { it is MarbleEvent.Strike })
    }

    @Test
    fun theStoneMovesAtThePrototypesPaceSoftened() {
        assertEquals(1.05f * 1.3f, MarbleCropState.UndoSeconds, 1e-4f)
        assertEquals(1.25f * 1.3f, MarbleCropState.ResetSeconds, 1e-4f)
        assertEquals(1.4f * 1.3f, MarbleCropState.AspectSeconds, 1e-4f)
        assertEquals(1.9f * 1.3f, MarbleCropState.SheenSeconds, 1e-4f)
        assertEquals(17f / 1.3f, MarbleCropState.W0, 1e-4f)
        assertEquals(760f / 1.3f, MarbleCropState.TopSpeed, 1e-2f)
    }

    @Test
    fun eachRunBreaksItsOwnChips() {
        val runs =
            List(2) {
                MarbleCropState().let { s ->
                    s.layout(360f, 760f, DpBox(0f, 76f, 360f, 460f))
                    val h = s.handle(Chisel.B)
                    s.pressStart(h.x, h.y)
                    s.pressMove(h.x, h.y - 60f)
                    s.run(.3f)
                    s.chips.map { it.points.toList() }
                }
            }
        assertTrue(runs[0].isNotEmpty())
        assertNotEquals(runs[0], runs[1])
    }

    @Test
    fun aTinyStageNeverMakesANegativeBlock() {
        val s = MarbleCropState(Random(3))
        s.layout(56f, 56f, DpBox(0f, 46f, 56f, 0f))
        for (box in listOf(s.photo, s.slab)) assertTrue(box.w >= 0f && box.h >= 0f, "$box")
        s.aspect(Aspect.Square)
        s.run(3f)
        for (side in MarbleSide.entries) assertFalse(s.visible(side).isNaN(), "${s.visible}")
    }

    @Test
    fun aWideStageCentresTheBlockInItsOwnArea() {
        val s = MarbleCropState(Random(3))
        s.layout(800f, 360f, DpBox(0f, 46f, 480f, 314f))
        assertEquals(240f, s.photo.x + s.photo.w / 2, 1f)
        assertEquals(203f, s.photo.y + s.photo.h / 2, 1f)
        assertTrue(s.slab.x >= 0f && s.slab.x + s.slab.w <= 480f, "${s.slab}")
        assertTrue(s.slab.y >= 46f && s.slab.y + s.slab.h <= 360f, "${s.slab}")
    }

    @Test
    fun aResetAfterADeepCarveKeepsTheChipsWithinTheirCap() {
        val s = crop()
        s.drag(Chisel.TL, s.photo.w * .3f, s.photo.h * .3f)
        s.drag(Chisel.BR, -s.photo.w * .3f, -s.photo.h * .3f)
        s.reset()
        var most = s.chips.size
        while (s.anim != null) {
            s.step(H)
            most = maxOf(most, s.chips.size)
        }
        assertTrue(most <= MarbleCropState.MaxChips, "$most chips")
    }

    private companion object {
        const val H = 1f / 120f
    }
}
