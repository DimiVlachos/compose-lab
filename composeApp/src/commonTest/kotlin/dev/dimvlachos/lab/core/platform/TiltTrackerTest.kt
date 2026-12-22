package dev.dimvlachos.lab.core.platform

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TiltTrackerTest {
    private fun radians(degrees: Float) = degrees * PI.toFloat() / 180

    // What a listener is left holding after the screen turns at `rate` for `seconds`.
    private fun TiltTracker.turn(rate: Float, seconds: Float, hz: Int, before: Float = 0f): Float {
        var told = before
        val step = 1f / hz
        repeat((seconds * hz).roundToInt()) { turned(rate, step)?.let { told = it } }
        return told
    }

    @Test
    fun aSixteenDegreeTurnIsFullTilt() {
        val tracker = TiltTracker()
        val told = assertNotNull(tracker.turned(radians(16f) / .001f, .001f))
        assertEquals(1f, told, .002f)
    }

    @Test
    fun aLargerTurnIsNoMoreThanFull() {
        assertEquals(1f, TiltTracker().turned(radians(40f) / .001f, .001f))
        assertEquals(-1f, TiltTracker().turned(-radians(40f) / .001f, .001f))
    }

    @Test
    fun heldStillItFallsToOneOverEInTwoPointOneSeconds() {
        val tracker = TiltTracker()
        val start = assertNotNull(tracker.turned(radians(12f) / .001f, .001f))
        val after = tracker.turn(0f, 2.1f, 100, before = start)
        assertEquals(start * exp(-1f), after, .016f)
        assertEquals(0f, tracker.turn(0f, 20f, 100, before = after), .016f)
    }

    @Test
    fun aChangeUnderTheThresholdIsNotTold() {
        val tracker = TiltTracker()
        // .01 of full tilt, then as much again.
        assertNull(tracker.turned(radians(.16f) / .001f, .001f))
        assertNotNull(tracker.turned(radians(.16f) / .001f, .001f))
        assertNull(tracker.turned(radians(.16f) / .001f, .001f))
    }

    @Test
    fun fiftyAndTwoHundredSamplesASecondAgree() {
        val slow = TiltTracker().turn(radians(8f), 1f, 50)
        val fast = TiltTracker().turn(radians(8f), 1f, 200)
        assertTrue(slow > .35f, "slow $slow")
        assertEquals(slow, fast, .016f)
    }

    @Test
    fun eachDisplayRotationReadsItsOwnDeviceAxis() {
        assertEquals(2f, turnAboutScreenUp(x = 1f, y = 2f, quarterTurns = 0))
        assertEquals(1f, turnAboutScreenUp(x = 1f, y = 2f, quarterTurns = 1))
        assertEquals(-2f, turnAboutScreenUp(x = 1f, y = 2f, quarterTurns = 2))
        assertEquals(-1f, turnAboutScreenUp(x = 1f, y = 2f, quarterTurns = 3))
    }

    @Test
    fun aFlipFromOneLandscapeToTheOtherMidRunChangesTheSign() {
        val tracker = TiltTracker()
        val rate = radians(10f)
        var told = 0f
        repeat(30) {
            tracker.turned(turnAboutScreenUp(rate, 0f, 1), .01f)?.let { told = it }
        }
        val before = told
        assertTrue(before > .15f, "before $before")
        repeat(80) {
            tracker.turned(turnAboutScreenUp(rate, 0f, 3), .01f)?.let { told = it }
        }
        assertTrue(told < -.15f, "after $told")
    }
}
