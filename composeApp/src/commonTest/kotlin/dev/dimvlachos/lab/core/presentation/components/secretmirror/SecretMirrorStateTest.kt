package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Frame = 1f / 60f

class SecretMirrorStateTest {
    private val layout = mirrorLayout(427f, 844f)
    private val r = layout.r
    private var time = 0L

    private fun state(hidden: Boolean = true, at: MirrorLayout = layout) =
        SecretMirrorState(hidden).apply {
            layout(at)
            ready = true
        }

    private fun SecretMirrorState.run(seconds: Float = Frame) {
        repeat((seconds / Frame).toInt().coerceAtLeast(1)) { step(Frame) }
    }

    private fun SecretMirrorState.settle() {
        var frames = 0
        while (moving && frames++ < 1200) step(Frame)
        assertFalse(moving, "still moving after 20 s")
    }

    // Takes the mirror by its foot, so the finger and the foot ask for the same place.
    private fun SecretMirrorState.grab(pointer: Long = 1) {
        val foot = pose().foot
        assertTrue(down(foot.x, foot.y, pointer, time), "nothing to grab at $foot")
    }

    private fun SecretMirrorState.drag(to: Offset, pointer: Long = 1, after: Long = 40) {
        time += after
        move(to.x, to.y, pointer, time)
    }

    private fun SecretMirrorState.release(at: Offset, pointer: Long = 1, after: Long = 200) {
        time += after
        up(at.x, at.y, pointer, time)
    }

    private fun SecretMirrorState.tap(at: Offset) {
        down(at.x, at.y, 1, time)
        release(at, after = 80)
    }

    private fun SecretMirrorState.standOn(ring: Int) {
        sendTo(ring)
        settle()
    }

    @Test
    fun itStartsHiddenWithTheMirrorParked() {
        val state = state()
        assertTrue(state.hidden)
        assertEquals(1f, state.progress)
        assertEquals(MirrorPlace.Parked, state.place)
        assertEquals(layout.park, state.mirror)
        assertNull(state.reading)
        assertFalse(state.moving)
    }

    @Test
    fun itStartsShownForAWatchOrARecording() {
        val state = state(hidden = false)
        assertFalse(state.hidden)
        assertEquals(0f, state.progress)
        assertEquals(0f, state.pose().scale)
        assertFalse(state.moving)
    }

    @Test
    fun itHidesAndShowsFully() {
        val state = state(hidden = false)
        state.toggle()
        assertTrue(state.hidden, "private from the tap")
        state.settle()
        assertEquals(1f, state.progress)
        assertEquals(layout.park, state.mirror)
        assertTrue(state.pose().scale > 0f)
        state.toggle()
        assertFalse(state.hidden)
        state.settle()
        assertEquals(0f, state.progress)
        assertEquals(0f, state.pose().scale)
    }

    @Test
    fun reversingHalfWayTurnsRoundWithoutAJump() {
        val state = state(hidden = false)
        state.toggle()
        var before = 0f
        while (state.progress < .5f) {
            before = state.progress
            state.step(Frame)
        }
        val speed = state.progress - before
        state.toggle()
        val at = state.progress
        state.step(Frame)
        assertEquals(speed, state.progress - at, .002f, "the speed jumped")
        var last = state.progress
        var steps = 0
        while (state.moving && steps++ < 600) {
            state.step(Frame)
            assertTrue(abs(state.progress - last) <= .62f * Frame + 1e-4f, "a jump")
            last = state.progress
        }
        assertEquals(0f, state.progress)
    }

    @Test
    fun aHideAskedForBeforeTheBakesWaitsForThem() {
        val state =
            SecretMirrorState(hidden = false).apply {
                layout(this@SecretMirrorStateTest.layout)
            }
        state.toggle()
        assertTrue(state.hidden)
        assertFalse(state.moving)
        state.run(1f)
        assertEquals(0f, state.progress)
        state.ready = true
        assertTrue(state.moving)
        state.settle()
        assertEquals(1f, state.progress)
    }

    @Test
    fun aLongStallDoesNotThrowTheSpring() {
        val state = state()
        state.sendTo(2)
        repeat(40) {
            state.step(5f)
            assertTrue(state.mirror.y <= layout.rings[2].y + 1f, "overshot to ${state.mirror}")
        }
        assertEquals(layout.rings[2], state.mirror)
    }

    @Test
    fun theFingerIsNeverMoreThanABitAheadOfTheMirror() {
        val state = state()
        state.standOn(0)
        state.grab()
        var largest = 0f
        for (ring in layout.rings) {
            for (dx in -60..60 step 3) for (dy in -40..60 step 3) {
                val finger = ring + Offset(dx.toFloat(), dy.toFloat())
                val inside =
                    finger.y <= layout.card.bottom - r * .62f * .7f &&
                        finger.x >= layout.card.left + r * .8f &&
                        finger.x <= layout.card.right - r * .8f
                if (!inside || finger.y < layout.rings[0].y - 12f) continue
                state.drag(finger)
                val gap = hypot(state.mirror.x - finger.x, state.mirror.y - finger.y)
                largest = maxOf(largest, gap)
            }
        }
        assertTrue(largest <= .14f * r, "gap $largest")
        assertTrue(largest > .1f * r, "no pull at all: $largest")
    }

    @Test
    fun aDropByTheRingSettlesOnIt() {
        val offsets = listOf(Offset(0f, 60f), Offset(0f, 40f), Offset(50f, 25f), Offset(-50f, 25f))
        for (ring in 0..2) for (off in offsets) {
            val state = state()
            state.grab()
            val finger = layout.rings[ring] + off
            state.drag(finger)
            state.release(finger)
            assertEquals(MirrorPlace.OnRing(ring), state.place, "ring $ring at $off")
            state.settle()
            assertEquals(layout.rings[ring], state.mirror)
            assertEquals(ring, state.reading)
        }
    }

    @Test
    fun noSpotOnTheCardLeavesTheMirrorBetweenRings() {
        val state = state()
        var x = layout.card.left + r
        while (x < layout.card.right - r) {
            var y = layout.card.top + 18f
            while (y < layout.card.bottom - 40f) {
                state.reset()
                state.grab()
                state.drag(Offset(x, y))
                state.cancel(1)
                assertTrue(state.place is MirrorPlace.OnRing, "at $x $y: ${state.place}")
                y += 40f
            }
            x += 24f
        }
    }

    @Test
    fun aFlickUpPutsItAway() {
        val state = state()
        val events = mutableListOf<MirrorEvent>()
        state.standOn(1)
        state.onEvent = events::add
        state.grab()
        val foot = layout.rings[1]
        state.drag(foot - Offset(0f, 40f), after = 20)
        state.drag(foot - Offset(0f, 90f), after = 20)
        state.release(foot - Offset(0f, 90f), after = 10)
        assertEquals(MirrorPlace.Parked, state.place)
        assertNull(state.reading)
        assertEquals(MirrorEvent.PutAway, events.last())
        state.settle()
        assertEquals(layout.park, state.mirror)
    }

    @Test
    fun aDropOnTheHeaderPutsItAway() {
        val state = state()
        state.standOn(0)
        state.grab()
        val header = Offset(200f, 30f)
        state.drag(header)
        state.release(header)
        assertEquals(MirrorPlace.Parked, state.place)
    }

    @Test
    fun onAWideTabletADropByTheParkGoesHomeAndOneOnTheCardToARing() {
        val tablet = mirrorLayout(1280f, 800f)
        val state = state(at = tablet)
        for (off in listOf(Offset(-30f, 0f), Offset(-30f, 8f))) {
            state.grab()
            val finger = tablet.park + off
            state.drag(finger)
            state.release(finger)
            assertEquals(MirrorPlace.Parked, state.place, "at $off from the park")
            state.settle()
        }
        state.grab()
        val high = Offset(tablet.rings[2].x, tablet.card.top + 28f)
        state.drag(high)
        state.release(high)
        assertEquals(MirrorPlace.OnRing(2), state.place)
    }

    @Test
    fun aTapOnARingSendsItAndATapOnItPutsItAway() {
        val state = state()
        state.tap(layout.rings[2])
        assertEquals(MirrorPlace.OnRing(2), state.place)
        state.settle()
        assertEquals(2, state.reading)
        state.tap(state.pose().foot - Offset(0f, r / 2f))
        assertEquals(MirrorPlace.Parked, state.place)
        assertNull(state.reading)
    }

    @Test
    fun aTapOnTheParkedMirrorOnlyGlints() {
        val state = state()
        state.tap(state.pose().foot)
        assertEquals(MirrorPlace.Parked, state.place)
        state.run(.3f)
        assertTrue(state.glint < 9f)
        state.settle()
        assertEquals(9f, state.glint)
    }

    @Test
    fun aTapOnTheEyeTogglesAndOneThatStraysDoesNot() {
        val state = state()
        state.down(layout.eye.x, layout.eye.y, 1, time)
        state.release(layout.eye + Offset(0f, 20f))
        assertTrue(state.hidden)
        state.tap(layout.eye)
        assertFalse(state.hidden)
    }

    @Test
    fun aCancelledDragStillComesToRest() {
        val state = state()
        state.standOn(0)
        state.grab()
        state.drag(layout.rings[0] + Offset(40f, 30f))
        state.cancel(1)
        state.settle()
        assertEquals(layout.rings[0], state.mirror)
        assertEquals(0, state.reading)
    }

    @Test
    fun aCancelledTouchOnTheParkedMirrorSaysNothing() {
        val state = state()
        val events = mutableListOf<MirrorEvent>()
        state.onEvent = events::add
        state.grab()
        state.cancel(1)
        state.settle()
        assertEquals(MirrorPlace.Parked, state.place)
        assertEquals(emptyList(), events)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        val state = state()
        state.grab()
        state.drag(layout.rings[1])
        val at = state.mirror
        assertFalse(state.down(layout.eye.x, layout.eye.y, 2, time))
        state.drag(layout.rings[0], pointer = 2)
        assertEquals(at, state.mirror)
        state.release(layout.eye, pointer = 2)
        state.cancel(2)
        assertTrue(state.dragging)
    }

    @Test
    fun showingDropsADrag() {
        val state = state()
        state.grab()
        state.drag(layout.rings[1])
        assertEquals(1, state.reading)
        state.toggle()
        assertFalse(state.dragging)
        assertNull(state.reading)
        assertEquals(MirrorPlace.Parked, state.place)
        val at = state.mirror
        state.drag(layout.rings[0])
        assertEquals(at, state.mirror)
        state.settle()
        assertEquals(0f, state.progress)
        assertEquals(layout.park, state.mirror)
    }

    @Test
    fun nothingCanBeGrabbedOrSentWhileTheListIsShown() {
        val state = state(hidden = false)
        state.sendTo(1)
        assertEquals(MirrorPlace.Parked, state.place)
        assertFalse(state.down(layout.rings[1].x, layout.rings[1].y, 1, time))
        state.toggle()
        state.settle()
        state.toggle()
        state.run()
        assertFalse(state.down(state.mirror.x, state.mirror.y, 1, time))
    }

    @Test
    fun aBalanceIsReadOnlyWhileTheMirrorStandsOnItsRing() {
        val state = state()
        state.sendTo(1)
        assertNull(state.reading, "not yet there")
        state.settle()
        assertEquals(1, state.reading)
        state.grab()
        assertEquals(1, state.reading)
        state.drag((layout.rings[1] + layout.rings[2]) / 2f)
        assertNull(state.reading, "between rings")
        state.drag(layout.rings[2])
        assertEquals(2, state.reading)
        state.drag(layout.rings[2] + Offset(40f, 0f))
        assertNull(state.reading, "slid off")
        state.drag(layout.rings[2])
        state.release(layout.rings[2])
        state.settle()
        assertEquals(2, state.reading)
        state.putAway()
        assertNull(state.reading)
    }

    @Test
    fun sendingItOnClearsTheReadingAtOnceAndSkipsTheRingsItPasses() {
        val wide = mirrorLayout(780f, 270f)
        val state = state(at = wide)
        state.standOn(0)
        state.sendTo(2)
        assertNull(state.reading)
        val seen = mutableSetOf<Int?>()
        var frames = 0
        while (state.moving && frames++ < 600) {
            state.step(Frame)
            seen += state.reading
        }
        assertEquals(setOf(null, 2), seen)
    }

    @Test
    fun aMirrorOnARingIsReadOnlyOnceItCanBeSeen() {
        val state = state(hidden = false)
        state.toggle()
        state.sendTo(0)
        while (state.progress < .8f) {
            state.step(Frame)
            assertNull(state.reading)
        }
        state.settle()
        assertEquals(0, state.reading)
    }

    @Test
    fun reducedMotionTakesOneStep() {
        val state = state(hidden = false).apply { reducedMotion = true }
        state.toggle()
        assertEquals(1f, state.progress)
        state.sendTo(1)
        assertEquals(layout.rings[1], state.mirror)
        assertEquals(1, state.reading)
        state.toggle()
        assertEquals(0f, state.progress)
        assertEquals(layout.park, state.mirror)
        assertFalse(state.moving)
        assertEquals(9f, state.glint)
    }

    @Test
    fun itSleepsAtRest() {
        val state = state()
        assertFalse(state.moving)
        state.standOn(2)
        assertFalse(state.moving)
        state.grab()
        state.drag(layout.rings[1])
        state.run(2f)
        assertFalse(state.moving, "a held mirror needs no frames")
    }

    @Test
    fun aKeptStateIsHiddenAgainOnANormalOpen() {
        val state = state(hidden = false)
        state.toggle()
        state.settle()
        state.standOn(1)
        state.toggle()
        state.settle()
        state.reset()
        assertTrue(state.hidden)
        assertEquals(1f, state.progress)
        assertEquals(MirrorPlace.Parked, state.place)
        assertEquals(layout.park, state.mirror)
        assertNull(state.reading)
        assertFalse(state.moving)
    }

    @Test
    fun leavingSnapsTheMirrorBesideTheEyeAndKeepsTheList() {
        val state = state()
        state.standOn(1)
        state.grab()
        state.leave()
        assertTrue(state.hidden)
        assertFalse(state.dragging)
        assertEquals(MirrorPlace.Parked, state.place)
        assertEquals(layout.park, state.mirror)
        assertNull(state.reading)
        assertFalse(state.moving)

        val shown = state(hidden = false)
        shown.leave()
        assertFalse(shown.hidden)
        assertEquals(0f, shown.progress)
    }

    @Test
    fun aNewSizeKeepsAMirrorOnItsRing() {
        val state = state()
        state.standOn(2)
        val wide = mirrorLayout(780f, 270f)
        state.layout(wide)
        assertEquals(wide.rings[2], state.mirror)
        assertEquals(2, state.reading)
        state.grab()
        state.drag(wide.rings[1])
        state.layout(layout)
        assertFalse(state.dragging)
        assertEquals(MirrorPlace.Parked, state.place)
        state.settle()
        assertEquals(layout.park, state.mirror)
    }

    @Test
    fun theMirrorComesOutOfTheEyeAndGrowsOnTheWayDown() {
        val state = state(hidden = false)
        state.toggle()
        while (state.progress < .32f) state.step(Frame)
        val pose = state.pose()
        assertTrue(hypot(pose.foot.x - layout.eye.x, pose.foot.y - layout.eye.y) < 2f)
        assertTrue(pose.scale < .02f)
        state.settle()
        assertEquals(.4f, state.pose().scale)
        state.standOn(0)
        assertEquals(1f, state.pose().scale)
    }

    @Test
    fun itsSoundsAndNoticesComeAsItHappens() {
        val state = state(hidden = false)
        val events = mutableListOf<MirrorEvent>()
        state.onEvent = events::add
        state.toggle()
        state.settle()
        state.grab()
        state.drag(layout.rings[0])
        state.release(layout.rings[0])
        state.settle()
        state.toggle()
        state.settle()
        assertEquals(
            listOf(
                MirrorEvent.Hidden,
                MirrorEvent.Grabbed,
                MirrorEvent.Near,
                MirrorEvent.SetDown,
                MirrorEvent.Shown,
            ),
            events,
        )
    }
}
