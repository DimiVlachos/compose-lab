package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SnowFootprintsStateTest {
    private val events = mutableListOf<SnowEvent>()

    private inner class Rig(seed: Int = 7, reduced: Boolean = false) {
        val s = SnowFootprintsState(testNames, random = Random(seed))
        var millis = 0L

        init {
            s.reducedMotion = reduced
            s.onEvent = { events += it }
            s.layout(427f, 844f)
        }

        val town
            get() = s.town!!

        val dt = 1f / 90f

        fun frame() {
            s.advance(dt)
            millis += 11
        }

        fun run(seconds: Float) = repeat((seconds * 90).roundToInt()) { frame() }

        fun runUntil(seconds: Float, done: () -> Boolean): Boolean {
            repeat((seconds * 90).roundToInt()) {
                if (done()) return true
                frame()
            }
            return done()
        }

        fun onScreen(x: Float, y: Float) =
            Offset(x - SnowMapMargin + s.pan.x, y - SnowMapMargin + s.pan.y)

        fun trailAt(fraction: Float): Offset {
            val p = town.trail.at(s.walked * fraction)
            return onScreen(p.x, p.y)
        }

        fun down(p: Offset) = s.down(p.x, p.y, millis)

        fun move(p: Offset) = s.move(p.x, p.y, millis)

        fun up(p: Offset) = s.up(p.x, p.y, millis)

        // From the brush to [from] on the trail and along it to [to], in [moves] moves.
        fun stroke(from: Float, to: Float, moves: Int, lift: Boolean = true) {
            down(s.brush)
            frame()
            for (i in 0..moves) {
                move(trailAt(from + (to - from) * i / moves))
                frame()
            }
            if (lift) up(trailAt(to))
        }

        fun sweptCells() = s.grid!!.amount.count { it > 0f }
    }

    private fun depths(r: Rig) = r.s.prints.map { r.s.depthOf(it) }

    @Test
    fun startsAt34MinutesWithPrintsDeeperTheNewerTheyAre() {
        val r = Rig()
        val d = depths(r)

        assertTrue(r.s.sharing)
        assertEquals(34f, r.s.minutesLeft)
        assertTrue(d.size > 20, "${d.size}")
        for (i in 1 until d.size) assertTrue(d[i] > d[i - 1], "print $i: $d")
        assertTrue(d.first() < .4f * d.last(), "${d.first()} ${d.last()}")
    }

    @Test
    fun aNewPrintPressesInGraduallyWithTheOtherFoot() {
        val r = Rig()
        val count = r.s.prints.size

        assertTrue(r.runUntil(3f) { r.s.prints.size > count })
        val p = r.s.prints.last()
        var last = p.press
        var frames = 0
        while (p.press < 1f && frames < 90) {
            r.frame()
            frames++
            assertTrue(p.press >= last)
            assertTrue(p.press - last < .1f, "${p.press - last}")
            last = p.press
        }

        assertEquals(1f, p.press)
        assertTrue(frames in 34..40, "$frames frames for .42 s")
        assertEquals(-p.side, r.s.prints[r.s.prints.size - 2].side)
        assertTrue(SnowEvent.Crunch in events)
    }

    @Test
    fun snowKeepsFillingAnOldPrint() {
        val r = Rig()
        val p = r.s.prints[5]
        val before = r.s.depthOf(p)

        r.run(1.2f)

        assertTrue(r.s.depthOf(p) < before)
    }

    @Test
    fun aDragOnOpenGroundPansAndAddsNoTime() {
        val r = Rig()
        val from = Offset(213f, 300f)

        r.down(from)
        for (i in 1..5) {
            r.frame()
            r.move(from + Offset(i * 6f, i * 3f))
        }
        val panned = r.s.pan.x
        r.up(from + Offset(30f, 15f))

        assertTrue(panned > 20f, "$panned")
        assertTrue(r.s.minutesLeft <= 34f)
        assertEquals(0, r.sweptCells())
    }

    @Test
    fun aDragOnTheTrailPansToo() {
        val r = Rig()
        val from = r.trailAt(.6f)

        r.down(from)
        for (i in 1..5) {
            r.frame()
            r.move(from + Offset(-i * 8f, 0f))
        }
        r.up(from + Offset(-40f, 0f))
        r.run(.1f)

        assertTrue(r.s.pan.x < -20f, "${r.s.pan.x}")
        assertTrue(r.s.minutesLeft <= 34f)
        assertEquals(0, r.sweptCells())
    }

    @Test
    fun onlyADragThatStartsAtTheBrushSweeps() {
        val far = Rig()
        far.down(far.s.brush + Offset(-37f, 0f))
        far.move(far.trailAt(.6f))
        far.frame()
        assertEquals(0, far.sweptCells())
        assertTrue(far.s.pan != Offset.Zero)

        val near = Rig()
        val brush = near.s.brush
        near.down(brush + Offset(-35f, 0f))
        near.move(near.trailAt(.6f))
        near.move(near.trailAt(.55f))
        near.frame()
        assertTrue(near.sweptCells() > 0)
        assertEquals(Offset.Zero, near.s.pan)
    }

    @Test
    fun thePanSpringsBackInsideItsMargin() {
        val r = Rig()
        val from = Offset(213f, 300f)

        r.down(from)
        r.move(from + Offset(300f, -300f))
        assertTrue(r.s.pan.x > 40f && r.s.pan.x <= SnowMapMargin)
        r.up(from + Offset(300f, -300f))
        r.run(3f)

        assertTrue(abs(r.s.pan.x) <= 40f && abs(r.s.pan.y) <= 40f, "${r.s.pan}")
    }

    private fun Rig.panAndHold(by: Offset): Offset {
        val from = Offset(213f, 300f)
        down(from)
        for (i in 1..5) {
            frame()
            move(from + by * (i / 5f))
        }
        run(.2f)
        return from + by
    }

    @Test
    fun aPanHeldStillBeforeTheFingerLiftsDoesNotGlide() {
        val r = Rig()
        val at = r.panAndHold(Offset(30f, 15f))

        r.up(at)
        val left = r.s.pan
        r.run(1f)

        assertEquals(left, r.s.pan)
    }

    @Test
    fun aHeldFingerThatReportsItsSpotAgainDoesNotGlideEither() {
        val r = Rig()
        val at = r.panAndHold(Offset(30f, 15f))

        r.move(at)
        r.frame()
        r.up(at)
        val left = r.s.pan
        r.run(1f)

        assertEquals(left, r.s.pan)
    }

    @Test
    fun aPanStillMovingAsTheFingerLiftsGlidesOn() {
        val r = Rig()
        val from = Offset(213f, 300f)

        r.down(from)
        for (i in 1..3) {
            r.frame()
            r.move(from + Offset(i * 6f, 0f))
        }
        r.up(from + Offset(18f, 0f))
        val left = r.s.pan.x
        r.run(1f)

        assertTrue(r.s.pan.x > left + 10f, "$left ${r.s.pan.x}")
    }

    @Test
    fun aPanHeldPastTheEdgeStillSpringsBack() {
        val r = Rig()
        val at = r.panAndHold(Offset(300f, -300f))
        assertTrue(r.s.pan.x > 40f)

        r.up(at)
        r.run(3f)

        assertTrue(abs(r.s.pan.x) <= 40f && abs(r.s.pan.y) <= 40f, "${r.s.pan}")
    }

    @Test
    fun theRestingBrushLiesOnTheMapThroughAPan() {
        val r = Rig()
        val home = r.town.brushHome
        val from = Offset(213f, 300f)

        assertEquals(home, r.s.brush)
        r.down(from)
        r.move(from + Offset(30f, 20f))
        assertEquals(home + r.s.pan, r.s.brush)
        r.frame()
        assertEquals(home.x + r.s.pan.x, r.s.brush.x, .01f)
        assertEquals(home.y + r.s.pan.y, r.s.brush.y, .01f)
        r.up(from + Offset(30f, 20f))
        r.run(1f)
        assertEquals(home.x + r.s.pan.x, r.s.brush.x, .01f)
        assertEquals(home.y + r.s.pan.y, r.s.brush.y, .01f)
    }

    @Test
    fun sweepingEarnsMinutesWhileTheFingerIsStillDown() {
        val r = Rig()
        val swept = r.s.prints.filter { it.s > r.s.walked * .62f && it.s < r.s.walked * .82f }
        val far = r.s.prints[3]
        val farAge = far.age
        assertTrue(swept.size > 4)

        var last = r.s.minutesLeft
        var jump = 0f
        r.down(r.s.brush)
        for (i in 0..24) {
            r.move(r.trailAt(.84f - .24f * i / 24))
            repeat(3) {
                r.frame()
                jump = max(jump, abs(r.s.minutesLeft - last))
                last = r.s.minutesLeft
            }
        }

        assertTrue(r.s.minutesLeft > 37f, "${r.s.minutesLeft}")
        r.up(r.trailAt(.6f))
        r.run(1.5f)
        assertTrue(jump < 2f, "$jump")
        assertTrue(swept.all { r.s.depthOf(it) > .75f }, "${swept.map { r.s.depthOf(it) }}")
        assertTrue(far.age > farAge)
        assertTrue(r.s.minutesLeft in 38f..59.9f, "${r.s.minutesLeft}")
        assertTrue(events.any { it is SnowEvent.Swish })
    }

    @Test
    fun theWholeTrailIsWorthTheFullHour() {
        val r = Rig()

        r.s.sweepTrail()
        r.run(4f)

        // Four seconds are 1.3 of the hour's minutes, part of it spent before the last print.
        assertTrue(r.s.minutesLeft in 58.6f..60f, "${r.s.minutesLeft}")
        assertTrue(r.s.prints.all { it.age < 1.8f })
    }

    @Test
    fun aPrintSweptTwiceInOneGesturePaysOnce() {
        val once = Rig()
        once.stroke(.84f, .6f, 24)
        once.run(2f)

        val twice = Rig()
        twice.down(twice.s.brush)
        for (i in 0..24) {
            twice.move(twice.trailAt(.84f - .24f * i / 24))
            twice.frame()
        }
        for (i in 0..24) {
            twice.move(twice.trailAt(.6f + .24f * i / 24))
            twice.frame()
        }
        twice.up(twice.trailAt(.84f))
        twice.run(2f - 25 * twice.dt)

        assertEquals(once.s.minutesLeft, twice.s.minutesLeft, .2f)
    }

    @Test
    fun fiveSparseMovesSweepThePrintsFiftyDo() {
        fun sweptBy(moves: Int): List<Int> {
            val r = Rig()
            r.stroke(.8f, .66f, moves)
            return r.s.prints.filter { it.swept }.map { it.index }
        }

        val sparse = sweptBy(5)

        assertTrue(sparse.size > 3)
        assertEquals(sweptBy(50), sparse)
    }

    @Test
    fun aTapOnTheBrushSweepsTheTrail() {
        val r = Rig()

        r.down(r.s.brush)
        r.run(.1f)
        r.up(r.s.brush)

        assertTrue(r.s.autoSweeping)
        assertTrue(SnowEvent.Said(SnowMessage.Brushing) in events)
        r.run(4f)
        assertFalse(r.s.autoSweeping)
        assertTrue(r.s.minutesLeft > 57f, "${r.s.minutesLeft}")
    }

    @Test
    fun aDragOfTenDpIsNoTap() {
        val r = Rig()
        val at = r.s.brush

        r.down(at)
        r.move(at + Offset(10f, 0f))
        r.frame()
        r.up(at + Offset(10f, 0f))

        assertFalse(r.s.autoSweeping)
    }

    @Test
    fun aSlowPressIsNoTap() {
        val r = Rig()

        r.down(r.s.brush)
        r.run(.6f)
        r.up(r.s.brush)

        assertFalse(r.s.autoSweeping)
    }

    @Test
    fun aCancelledTouchLetsGoAndTheBrushComesHome() {
        val r = Rig()
        r.stroke(.8f, .6f, 10, lift = false)
        r.run(.2f)
        val earned = r.s.minutesLeft

        r.s.cancel(r.millis)
        r.run(3f)

        assertFalse(r.s.held)
        assertFalse(r.s.autoSweeping)
        assertEquals(r.town.brushHome, r.s.brush)
        assertTrue(r.s.minutesLeft > earned - 1.2f)
    }

    @Test
    fun stopAndTurnBackMidwayKeepsThePrints() {
        val r = Rig()
        val count = r.s.prints.size
        var last = r.s.cover
        var jump = 0f
        fun watch(seconds: Float) =
            repeat((seconds * 90).roundToInt()) {
                r.frame()
                jump = max(jump, abs(r.s.cover - last))
                last = r.s.cover
            }

        r.s.stop()
        watch(1.6f)
        val half = r.s.cover
        r.s.shareAgain()
        watch(.05f)

        assertTrue(r.s.sharing)
        assertTrue(r.s.cover <= half + .02f)
        assertEquals(count, r.s.prints.size)
        watch(2f)
        assertEquals(0f, r.s.cover)
        assertTrue(jump < .05f, "$jump")
    }

    @Test
    fun aFullFallLevelsEverythingAndTheLoopSleeps() {
        val r = Rig()
        r.stroke(.8f, .6f, 10)

        r.s.stop()
        assertTrue(SnowEvent.Fall in events)
        assertTrue(SnowEvent.Said(SnowMessage.SharingStopped) in events)
        r.run(3.4f)

        assertEquals(1f, r.s.cover)
        assertTrue(r.s.prints.all { r.s.depthOf(it) == 0f })
        assertTrue(r.s.grid!!.amount.all { it == 0f })
        assertTrue(r.runUntil(9f) { r.s.asleep })
    }

    @Test
    fun shareAgainPressesThePrintsBackInOrder() {
        val r = Rig()
        r.s.stop()
        r.run(3.4f)

        r.s.shareAgain()

        assertTrue(r.s.sharing)
        assertEquals(60f, r.s.minutesLeft)
        assertTrue(r.runUntil(3f) { r.s.prints[4].press > .3f })
        assertTrue(r.s.prints[4].press > r.s.prints[10].press)
        assertEquals(.084f, r.s.prints[11].wait - r.s.prints[10].wait, .001f)
        assertTrue(r.runUntil(8f) { r.s.prints.all { it.press == 1f } })
    }

    @Test
    fun theHourEndingStopsTheSharingByItself() {
        val r = Rig()

        assertTrue(r.runUntil(105f) { !r.s.sharing })

        assertEquals(0f, r.s.minutesLeft)
        assertTrue(SnowEvent.Said(SnowMessage.HourUp) in events)
        r.run(4f)
        assertEquals(1f, r.s.cover)
    }

    @Test
    fun aLoopSleepsOnlyOnceTheSharingHasEnded() {
        val r = Rig()

        r.run(5f)

        assertFalse(r.s.asleep)
    }

    @Test
    fun theSameSeedGivesTheSameRun() {
        fun run(): List<Float> {
            val r = Rig(seed = 3)
            r.stroke(.8f, .6f, 20)
            r.run(.2f)
            return r.s.powder.flatMap { listOf(it.x, it.y, it.alpha) } + r.s.minutesLeft
        }

        val first = run()

        assertTrue(first.size > 1)
        assertEquals(first, run())
    }

    @Test
    fun reducedMotionCoversAtOnceAndFillsTheHourAtOnce() {
        val r = Rig(reduced = true)

        r.s.sweepTrail()
        assertEquals(60f, r.s.minutesLeft)
        assertTrue(SnowEvent.Said(SnowMessage.HourLeft) in events)
        assertEquals(0, r.s.powder.size)
        assertEquals(0f, r.s.snowing)

        r.s.stop()
        assertEquals(1f, r.s.cover)
    }

    @Test
    fun aSizeChangeKeepsTheWalkAndTheAgesAndLetsGo() {
        val r = Rig()
        r.stroke(.8f, .6f, 10, lift = false)
        val fraction = r.s.walked / r.town.trail.length
        val ages = r.s.prints.map { it.age }

        r.s.layout(360f, 640f)

        assertFalse(r.s.held)
        assertEquals(fraction, r.s.walked / r.town.trail.length, .001f)
        for (i in 0 until minOf(ages.size, r.s.prints.size)) assertEquals(
            ages[i],
            r.s.prints[i].age,
        )
    }

    @Test
    fun theWalkStopsShortOfYou() {
        val r = Rig()
        val gap = r.town.trail.length - 6f

        r.run(60f)

        assertTrue(r.s.walked <= gap)
        val end = r.town.trail.at(r.s.walked)
        assertNotNull(end)
        assertTrue(hypot(end.x - r.town.you.x, end.y - r.town.you.y) > 6f)
    }

    @Test
    fun changedCellsAreHandedOverOnce() {
        val r = Rig()
        r.stroke(.8f, .7f, 6)

        var first = 0
        r.s.drainChangedCells { first++ }
        var second = 0
        r.s.drainChangedCells { second++ }

        assertTrue(first > 0)
        assertEquals(0, second)
    }
}
