package dev.dimvlachos.lab.core.presentation.components.movingstripes

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MovingStripesStateTest {
    private val events = mutableListOf<MovingStripesEvent>()
    private val state =
        MovingStripesState().apply {
            layout(StripeGrid(widthPx = 1281, stageHeightPx = 2277, density = 3f))
            onEvent = { events += it }
        }
    private val home = state.home
    private val moment = state.momentDp
    private val width = 427f
    private val gx = home + 15f
    private var now = 0L

    private fun run(ms: Int) {
        repeat(ms * 120 / 1000) { state.step(Step) }
        now += ms
    }

    private fun untilRest(limitMs: Int = 14_000) {
        var waited = 0
        while (!state.settled && waited < limitMs) {
            state.step(Step)
            waited += 8
        }
        now += waited
        assertTrue(state.settled, "still ${state.mode} at ${state.x}")
    }

    private fun down(x: Float) = state.pointerDown(x, now)

    private fun move(x: Float) = state.pointerMove(x, now)

    private fun up(cancel: Boolean = false) = state.pointerUp(now, cancel)

    private fun tap(x: Float) {
        down(x)
        run(50)
        up()
    }

    private fun wholeMoments(x: Float) = (home - x) / moment

    private fun assertOnAMoment() {
        val moments = wholeMoments(state.x)
        assertEquals(moments.roundToInt().toFloat(), moments, 0.01f)
    }

    @Test
    fun theSheetStartsAtHome() {
        assertEquals(home, state.x)
        assertTrue(state.settled)
        assertEquals(0, state.moment)
    }

    @Test
    fun theSheetFollowsTheFingerExactlyAndRunsBack() {
        down(gx)
        for (i in 1..5) {
            run(30)
            move(gx - i * 40)
        }
        assertEquals(home - 200, state.x, 0.01f)
        for (i in 4 downTo 2) {
            run(30)
            move(gx - i * 40)
        }
        assertEquals(home - 80, state.x, 0.01f)
    }

    @Test
    fun lettingGoBetweenMomentsEasesOntoTheNearest() {
        down(gx)
        run(30)
        move(gx - 80)
        run(140)
        up()
        var fastest = 0f
        while (!state.settled) {
            val before = state.x
            state.step(Step)
            fastest = max(fastest, abs(state.x - before) / Step)
        }
        assertOnAMoment()
        assertTrue(abs(state.x - (home - 80)) <= moment / 2 + 0.1f, "moved to ${state.x}")
        assertTrue(fastest < 40f, "$fastest dp/s")
        assertEquals(MovingStripesEvent.Paused, events.last())
    }

    @Test
    fun aFlickHandsOverItsSpeedAndGlidesWithoutAJerk() {
        val from = width * 0.8f
        down(from)
        for (i in 1..4) {
            run(16)
            move(from - i * 14)
        }
        up()
        val released = state.x
        assertTrue(state.v < -200f, "${state.v} dp/s")
        assertEquals(SheetMode.Coast, state.mode)
        // From step to step, as the prototype measures it: the brake's cap on a hard flick bites
        // in the very first one.
        var speed = Float.NaN
        var jerk = 0f
        var steps = 0
        while (!state.settled) {
            val before = state.x
            state.step(Step)
            val next = (state.x - before) / Step
            if (!speed.isNaN()) jerk = max(jerk, abs(next - speed))
            speed = next
            steps++
        }
        assertTrue(steps > 100)
        assertTrue(jerk < 40f, "$jerk dp/s in one step")
        assertTrue(released - state.x > moment * state.moments, "glided ${released - state.x}")
        assertOnAMoment()
    }

    @Test
    fun aMoveLongBeforeTheReleaseGivesNoSpeed() {
        val from = width * 0.8f
        down(from)
        run(16)
        move(from - 60)
        run(100)
        up()
        assertEquals(SheetMode.Spring, state.mode)
    }

    @Test
    fun theButtonsReachBothStopsExactly() {
        state.toggle()
        assertEquals(MovingStripesEvent.Playing, events.last())
        untilRest()
        assertEquals(state.end, state.x)
        state.slideOff()
        assertEquals(MovingStripesEvent.SlidingOff, events.last())
        untilRest()
        assertEquals(home, state.x)
        assertEquals(MovingStripesEvent.Off, events.last())
    }

    @Test
    fun fromTheFarStopPreviewRunsBack() {
        state.toggle()
        untilRest()
        state.toggle()
        run(1_000)
        assertTrue(state.x > state.end + 60)
    }

    @Test
    fun aTapPlaysAndATapWhileItMovesCatchesIt() {
        tap(width * 0.4f)
        assertEquals(SheetMode.Auto, state.mode)
        while (state.x > home - 150) state.step(Step)
        tap(width * 0.4f)
        val caught = state.x
        untilRest()
        assertOnAMoment()
        assertTrue(abs(state.x - caught) <= moment / 2 + 0.1f)
    }

    @Test
    fun aPressHeldTooLongIsNoTap() {
        down(width * 0.4f)
        run(500)
        up()
        untilRest()
        assertEquals(home, state.x)
    }

    @Test
    fun arrowsMoveExactlyOneMoment() {
        state.stepMoment(1)
        untilRest()
        assertEquals(home - moment, state.x, 0.06f)
        state.stepMoment(-1)
        untilRest()
        assertEquals(home, state.x, 0.06f)
    }

    @Test
    fun aSliderValueLandsOnThatMoment() {
        state.seek(5)
        untilRest()
        assertEquals(home - 5 * moment, state.x, 0.06f)
        assertEquals(5, state.moment)
        state.seek(10_000)
        untilRest()
        assertEquals(state.end, state.x, 0.06f)
        assertEquals(state.stops, state.moment)
    }

    @Test
    fun pastHomeItResistsAndSpringsBack() {
        down(gx)
        run(30)
        move(gx + 60)
        assertTrue(state.x - home > 5f && state.x - home < 20f, "${state.x - home}")
        run(120)
        up()
        untilRest()
        assertEquals(home, state.x)
    }

    @Test
    fun aCancelledTouchLeavesNothingStuck() {
        down(gx)
        run(20)
        move(gx - 120)
        up(cancel = true)
        assertFalse(state.pressed)
        assertEquals(0f, state.v)
        untilRest()
        assertOnAMoment()
    }

    @Test
    fun aSecondFingerIsIgnored() {
        down(gx)
        move(gx - 50)
        state.pointerDown(10f, now)
        assertEquals(home - 50, state.x, 0.01f)
        move(gx - 60)
        assertEquals(home - 60, state.x, 0.01f)
    }

    @Test
    fun aFingerHeldStillEasesToTheNearestMomentAndDragsOnFromThere() {
        down(gx)
        run(30)
        move(gx - 80)
        run(2_000)
        val nearest = home - (80 / moment).roundToInt() * moment
        assertEquals(nearest, state.x, 0.1f)
        assertTrue(state.pressed)
        val rested = state.x
        move(gx - 85)
        assertEquals(rested - 5, state.x, 0.01f)
    }

    @Test
    fun theStillFingersSheetWaitsForTheDwell() {
        down(gx)
        move(gx - 80)
        run(150)
        assertEquals(home - 80, state.x, 0.01f)
        run(100)
        assertTrue(state.x != home - 80)
    }

    @Test
    fun aFingerMovingAtTenDpASecondNeverSettles() {
        down(gx)
        move(gx - 80)
        for (i in 1..240) {
            move(gx - 80 - 10f * i * Step)
            state.step(Step)
            assertEquals(home - 80 - 10f * i * Step, state.x, 0.01f)
        }
    }

    @Test
    fun aFingerSlowerThanThatCountsAsStill() {
        down(gx)
        move(gx - 80)
        for (i in 1..240) {
            move(gx - 80 - 8f * i * Step)
            state.step(Step)
        }
        val dragged = home - 80 - 8f * 2
        assertTrue(abs(state.x - dragged) > 3f, "${state.x} is still under the finger")
    }

    @Test
    fun aCrossingOfHalfAStrideThumpsOnlyOnceTheSheetCoversEnough() {
        down(gx)
        run(30)
        move(gx - 50)
        run(16)
        assertEquals(0, events.count { it == MovingStripesEvent.Paw })
        move(gx - 200)
        run(16)
        assertEquals(1, events.count { it == MovingStripesEvent.Paw })
    }

    @Test
    fun theSheetsSpeedCountsTheFingersOwnPull() {
        down(gx)
        run(30)
        move(gx - 8)
        state.step(Step)
        assertEquals(8 / Step, state.speed, 1f)
        state.step(Step)
        assertEquals(0f, state.speed, 1f)
    }

    @Test
    fun aResizeMidDragEndsItOnAWholeMoment() {
        down(gx)
        run(30)
        move(gx - 100)
        state.layout(StripeGrid(widthPx = 2277, stageHeightPx = 1281, density = 3f))
        assertFalse(state.pressed)
        val moments = (state.home - state.x) / state.momentDp
        assertEquals(moments.roundToInt().toFloat(), moments, 0.01f)
        assertTrue(moments > 0f)
    }

    @Test
    fun aStageHeightThatLeavesThePictureAsTallKeepsTheDrag() {
        down(gx)
        run(30)
        move(gx - 100)
        state.layout(StripeGrid(widthPx = 1281, stageHeightPx = 2200, density = 3f))
        assertTrue(state.pressed)
        assertEquals(home - 100, state.x, 0.01f)
    }

    @Test
    fun reducedMotionJumpsToAWholeMoment() {
        state.reducedMotion = true
        state.toggle()
        assertTrue(state.settled)
        assertOnAMoment()
        assertTrue(state.x < 10f)
        assertEquals(MovingStripesEvent.PreviewStill, events.last())
        state.slideOff()
        assertEquals(home, state.x)
        assertEquals(MovingStripesEvent.Off, events.last())
        state.stepMoment(1)
        assertTrue(state.settled)
        assertEquals(home - moment, state.x, 0.01f)
    }

    @Test
    fun reducedMotionReleasesAndHoldsWithoutAGlide() {
        state.reducedMotion = true
        down(gx)
        run(16)
        move(gx - 80)
        run(16)
        move(gx - 130)
        up()
        assertTrue(state.settled)
        assertOnAMoment()
        down(gx)
        move(gx - 31)
        run(200)
        assertOnAMoment()
        assertTrue(state.pressed)
    }

    private companion object {
        const val Step = 1f / 120f
    }
}
