package dev.dimvlachos.lab.core.presentation.components.watermark

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatermarkStateTest {
    private val h = 1f / 120f

    // The prototype's phone, 360 by 690, with the 221 by 98 bubble at the right of the chat.
    private fun message(): Pair<WatermarkState, MutableList<WatermarkEvent>> {
        val s = WatermarkState()
        val heard = mutableListOf<WatermarkEvent>()
        s.onEvent = { heard += it }
        s.layout(360f, 690f, 221f, 98f, 127f, 420f)
        return s to heard
    }

    private val bx = 127f + 110f
    private val by = 420f + 50f

    private fun WatermarkState.run(seconds: Float) {
        var t = 0f
        while (t < seconds - 1e-6f) {
            step(h)
            t += h
        }
    }

    private fun WatermarkState.runUntil(limit: Float = 5f, done: WatermarkState.() -> Boolean) {
        var t = 0f
        while (!done() && t < limit) {
            step(h)
            t += h
        }
    }

    @Test
    fun aHoldOfMoreThan380MsLiftsIt() {
        val (s, heard) = message()
        s.pressStart(bx, by)
        s.run(.37f)
        assertEquals(0f, s.t)
        s.run(.03f)
        assertTrue(s.lifted)
        assertEquals(WatermarkEvent.Pick, heard.single())
        s.run(.3f)
        assertTrue(s.t >= .13f, "${s.t}")
        assertEquals(1f, s.target)
    }

    // A press that has moved past the slop is a scroll or a swipe, and a hold after it lifts
    // nothing.
    @Test
    fun aHoldAfterTheFingerHasMovedDoesNotLiftIt() {
        val (s, heard) = message()
        s.pressStart(bx, by)
        s.pressMove(bx, by + 30f)
        s.run(.65f)
        assertEquals(0f, s.t)
        assertFalse(s.lifted)
        s.pressEnd()
        s.pressStart(bx, by)
        s.pressMove(bx - 30f, by + 4f)
        s.run(.65f)
        s.pressEnd()
        assertEquals(0f, s.t)
        assertTrue(heard.isEmpty())
        assertFalse(s.hint, "a swipe is no tap")
    }

    @Test
    fun aQuickTapOnlyShowsTheHint() {
        val (s, _) = message()
        s.pressStart(bx, by)
        s.run(.1f)
        s.pressEnd()
        assertTrue(s.hint)
        s.run(.5f)
        assertEquals(0f, s.t)
        assertEquals(0f, s.target)
    }

    // Lifting is by holding only: an upward flick is the chat's scroll, and lifts nothing.
    @Test
    fun anUpwardFlickLiftsNothing() {
        val (s, heard) = message()
        s.pressStart(bx, by)
        s.pressMove(bx, by - 16f)
        assertFalse(s.lifted)
        s.pressMove(bx, by - 34f)
        s.run(.65f)
        s.pressEnd()
        assertEquals(0f, s.t)
        assertEquals(0f, s.target)
        assertTrue(heard.isEmpty())
        assertFalse(s.hint)
    }

    @Test
    fun aShortLiftAfterTheHoldSettlesBack() {
        val (s, _) = message()
        s.pressStart(bx, by)
        s.run(.4f)
        assertTrue(s.lifted)
        s.pressMove(bx, by - 34f)
        s.run(.05f)
        s.pressEnd()
        assertEquals(0f, s.target)
        s.runUntil { t == 0f && !tweening }
        assertEquals(0f, s.t)
    }

    @Test
    fun holdingAndLettingGoWithoutMovingBringsItUp() {
        val (s, heard) = message()
        s.pressStart(bx, by)
        s.run(.4f)
        s.pressEnd()
        assertEquals(1f, s.target)
        s.runUntil { t == 1f }
        assertEquals(1f, s.t)
        s.run(.1f)
        assertEquals(1f, s.target)
        assertEquals(listOf(WatermarkEvent.Pick, WatermarkEvent.Lift, WatermarkEvent.Glow), heard)
        assertTrue(s.veil)
    }

    // Lifted with the finger, 1 dp a step, and let go on the way up: the settle starts at the speed
    // the sheet had, and runs on to the top without turning back.
    @Test
    fun theReleaseStartsAtTheFingersSpeed() {
        val (s, _) = message()
        s.pressStart(bx, by)
        s.run(.4f)
        var y = by
        repeat(100) {
            y -= 1f
            s.pressMove(bx - 4f, y)
            s.step(h)
        }
        val before = s.t
        val v = s.velocity
        assertTrue(v > .3f, "moving up at $v")
        s.pressEnd()
        assertEquals(1f, s.target)
        s.step(h)
        val first = (s.t - before) / h
        assertTrue(abs(first - v) <= .05f * v, "let go at $v, first step at $first")
        var last = s.t
        var steps = 0
        while (s.tweening && steps < 1000) {
            s.step(h)
            assertTrue(s.t >= last, "monotone: ${s.t} after $last")
            last = s.t
            steps++
        }
        assertEquals(1f, s.t)
    }

    // Grabbing the rising sheet catches it where it is, with its speed, and the spring follower
    // brings it to rest by the finger.
    @Test
    fun grabbingTheRisingSheetCatchesItWhereItIs() {
        val (s, _) = message()
        s.show()
        s.runUntil { t > .5f }
        val caught = s.t
        val v = s.velocity
        s.lowerStart(180f, 400f)
        assertFalse(s.tweening)
        assertTrue(abs(s.t - caught) <= .01f)
        assertEquals(v, s.velocity)
        var far = 0f
        repeat(30) {
            s.step(h)
            far = maxOf(far, abs(s.t - caught))
        }
        assertTrue(far < .05f, "it drifts $far past where it was caught")
        s.lowerCancel()
    }

    // Lowered with a tap, and touched half way down: the paper stops where it is, with no jump
    // in place or speed at the touch, then follows the finger up and settles up, the release speed
    // matched.
    @Test
    fun aTouchDuringTheSettleCatchesItAndTheFingerCanLiftItAgain() {
        val (s, heard) = message()
        s.show()
        s.runUntil { t == 1f }
        s.lowerStart(40f, 120f)
        s.lowerEnd()
        assertEquals(0f, s.target)
        s.runUntil { t <= .5f }
        val caught = s.t
        val v = s.velocity
        assertTrue(v < -1f, "settling down at $v")
        s.lowerStart(180f, 400f)
        assertTrue(abs(s.t - caught) <= .01f)
        assertEquals(v, s.velocity)
        // After the touch it moves on from the speed it had, never faster, and comes to rest.
        var lowest = s.t
        var last = s.t
        repeat(36) {
            s.step(h)
            assertTrue(abs(s.t - last) <= abs(v) * h * 1.001f, "a jump of ${s.t - last}")
            last = s.t
            lowest = minOf(lowest, s.t)
        }
        assertTrue(caught - lowest < .05f, "it coasts ${caught - lowest} past where it was caught")
        // Drag it up 120 dp, a little each step.
        var y = 400f
        repeat(60) {
            y -= 2f
            s.lowerMove(y)
            s.step(h)
        }
        assertTrue(s.t > .7f, "${s.t}")
        val before = s.t
        val up = s.velocity
        assertTrue(up > 0f, "moving up at $up")
        s.lowerEnd()
        assertEquals(1f, s.target)
        s.step(h)
        val released = (s.t - before) / h
        assertTrue(abs(released - up) <= .05f * up, "let go at $up, first step at $released")
        s.runUntil { t == 1f }
        assertEquals(1f, s.t)
        assertEquals(WatermarkEvent.Lift, heard.last { it != WatermarkEvent.Glow })
    }

    // Flung down hard and caught at once, the paper still stops close to where the finger landed.
    @Test
    fun aFastSheetCaughtCoastsOnlyALittle() {
        val (s, _) = message()
        s.show()
        s.runUntil { t == 1f }
        s.setTarget(0f, -8f)
        repeat(3) { s.step(h) }
        val caught = s.t
        assertTrue(s.velocity < -5f, "settling down at ${s.velocity}")
        s.lowerStart(180f, 400f)
        var lowest = s.t
        repeat(60) {
            s.step(h)
            lowest = minOf(lowest, s.t)
        }
        assertTrue(caught - lowest < .05f, "it coasts ${caught - lowest} past where it was caught")
        s.lowerCancel()
    }

    @Test
    fun draggingTheSheetDownLowersItWithTheFinger() {
        val (s, heard) = message()
        s.show()
        s.runUntil { t == 1f }
        s.run(.1f)
        s.lowerStart(180f, 300f)
        for (k in 1..4) {
            s.lowerMove(300f + k * 40f)
            s.run(.03f)
        }
        s.run(.2f)
        assertTrue(s.t < .3f, "${s.t}")
        s.lowerEnd()
        assertEquals(0f, s.target)
        s.runUntil { t == 0f }
        s.run(.05f)
        assertEquals(0f, s.target)
        assertEquals(WatermarkEvent.Closed, heard.last())
        assertFalse(s.veil)
    }

    // A finger that lands on the paper as it comes to rest keeps the veil, and with it the
    // gesture: the paper at the bottom under the finger can still be brought back up.
    @Test
    fun theVeilStaysWhileTheFingerIsDownWithThePaperAtTheBottom() {
        val (s, _) = message()
        s.show()
        s.runUntil { t == 1f }
        s.hide()
        s.runUntil { t == 0f && !tweening }
        s.lowerStart(180f, 400f)
        s.run(.1f)
        assertEquals(0f, s.t)
        assertTrue(s.veil)
        var y = 400f
        repeat(30) {
            y -= 4f
            s.lowerMove(y)
            s.step(h)
        }
        assertTrue(s.t > 0f, "${s.t}")
        assertTrue(s.veil)
        s.lowerEnd()
        s.runUntil { t == 0f && !tweening }
        s.step(h)
        assertFalse(s.veil)
    }

    @Test
    fun withReducedMotionItSwitchesAtOnce() {
        val (s, _) = message()
        s.reducedMotion = true
        s.show()
        assertEquals(1f, s.t)
        assertFalse(s.tweening)
        s.step(h)
        assertEquals(0f, s.sway)
        s.hide()
        assertEquals(0f, s.t)
        s.pressStart(bx, by)
        s.run(.4f)
        assertEquals(.14f, s.t)
    }

    @Test
    fun theSwayEasesInOnceItIsUp() {
        val (s, _) = message()
        s.show()
        s.runUntil { t > .97f }
        var last = s.sway
        var elapsed = 0f
        var at06 = 0f
        while (elapsed < 2f) {
            s.step(h)
            elapsed += h
            assertTrue(abs(s.sway - last) <= .05f, "sway stepped ${s.sway - last}")
            last = s.sway
            if (abs(elapsed - .6f) < h / 2) at06 = s.sway
        }
        assertTrue(at06 in .5f..0.75f, "at 0.6 s: $at06")
        assertTrue(s.sway > .9f)
    }

    // Watch with the sheet up lowers it with the normal tween first, never in a frame.
    @Test
    fun replayWithTheSheetUpLowersItFirst() {
        val (s, _) = message()
        s.show()
        s.runUntil { t == 1f }
        assertTrue(s.lowerFirst())
        s.step(h)
        assertTrue(s.t > .95f, "${s.t}")
        assertEquals(0f, s.target)
        s.runUntil { t == 0f }
        assertEquals(0f, s.t)
        assertFalse(s.lowerFirst())
    }

    @Test
    fun withReducedMotionReplayLowersItAtOnce() {
        val (s, _) = message()
        s.reducedMotion = true
        s.show()
        assertEquals(1f, s.t)
        assertTrue(s.lowerFirst())
        assertEquals(0f, s.t)
        assertEquals(0f, s.target)
        assertFalse(s.lowerFirst())
    }

    private fun raised(): Pair<WatermarkState, MutableList<WatermarkEvent>> {
        val (s, heard) = message()
        s.show()
        s.runUntil { t == 1f }
        s.run(.1f)
        return s to heard
    }

    @Test
    fun aBackGestureLowersTheSheetAsItGoes() {
        val (s, _) = raised()
        s.backProgress(.2f)
        s.run(.1f)
        s.backProgress(.5f)
        s.run(.3f)
        assertTrue(abs(s.t - .5f) < .03f, "${s.t}")
        assertTrue(s.veil)
        assertEquals(1f, s.target)
    }

    @Test
    fun aCancelledBackGestureLiftsItAgain() {
        val (s, _) = raised()
        s.backProgress(.5f)
        s.run(.3f)
        assertTrue(s.t < .6f, "${s.t}")
        s.backCancelled()
        assertEquals(1f, s.target)
        s.runUntil { t == 1f && !tweening }
        assertEquals(1f, s.t)
        assertTrue(s.veil)
    }

    @Test
    fun aCompletedBackGestureLowersItAllTheWay() {
        val (s, heard) = raised()
        s.backProgress(.3f)
        s.run(.1f)
        s.backProgress(.6f)
        s.run(.1f)
        s.backCompleted()
        assertEquals(0f, s.target)
        s.runUntil { t == 0f && !tweening }
        s.step(h)
        assertEquals(0f, s.t)
        assertFalse(s.veil)
        assertEquals(WatermarkEvent.Closed, heard.last())
    }

    // Before Android 14 back arrives as a bare completion, with no progress before it.
    @Test
    fun aBareBackCompletionAnimatesTheSheetDown() {
        val (s, _) = raised()
        s.backCompleted()
        assertEquals(0f, s.target)
        s.step(h)
        assertTrue(s.t > .9f, "no snap: ${s.t}")
        var between = 0
        var last = s.t
        while (s.t > 0f && between < 1000) {
            s.step(h)
            assertTrue(s.t <= last, "monotone: ${s.t} after $last")
            last = s.t
            between++
        }
        assertTrue(between > 30, "only $between frames on the way down")
        s.step(h)
        assertEquals(0f, s.t)
        assertFalse(s.veil)
    }

    @Test
    fun backDuringADragIsLeftToTheDrag() {
        val (s, _) = raised()
        s.lowerStart(180f, 300f)
        s.lowerMove(340f)
        s.run(.3f)
        val dragged = s.t
        assertTrue(dragged < .9f, "$dragged")
        s.backProgress(.9f)
        s.run(.3f)
        assertTrue(abs(s.t - dragged) < .01f, "the drag holds it at $dragged, not ${s.t}")
        s.backCompleted()
        s.run(.3f)
        assertTrue(abs(s.t - dragged) < .01f, "the drag holds it at $dragged, not ${s.t}")
        assertEquals(1f, s.target)
        s.lowerEnd()
        s.runUntil { t == 1f && !tweening }
        assertEquals(1f, s.t)
    }

    @Test
    fun backDuringTheUsersOwnLiftIsHeldAndIgnored() {
        val (s, _) = message()
        s.pressStart(bx, by)
        s.run(.37f)
        assertFalse(s.backEnabled)
        s.run(.43f)
        assertTrue(s.lifted)
        assertFalse(s.veil)
        assertTrue(s.backEnabled)
        val held = s.t
        assertTrue(held > 0f, "$held")
        s.backProgress(.8f)
        s.run(.3f)
        assertEquals(held, s.t)
        s.backCompleted()
        s.run(.3f)
        assertEquals(held, s.t)
        assertEquals(1f, s.target)
        assertTrue(s.backEnabled)
    }

    @Test
    fun backIsLeftToTheCatalogWhileTheTourMovesTheSheet() {
        val (s, _) = message()
        s.pressStart(bx, by, scripted = true)
        s.run(.8f)
        assertTrue(s.t > 0f, "${s.t}")
        assertFalse(s.backEnabled)
        s.pressEnd(scripted = true)
        assertTrue(s.backEnabled)
        s.runUntil { t == 1f && !tweening }
        s.lowerStart(180f, 300f, scripted = true)
        assertFalse(s.backEnabled)
        s.lowerMove(420f, scripted = true)
        s.run(.3f)
        assertTrue(s.t in 0f..<1f, "${s.t}")
        assertFalse(s.backEnabled)
        s.lowerEnd(scripted = true)
        assertTrue(s.backEnabled)
        s.runUntil { t == 0f }
        s.step(h)
        assertFalse(s.backEnabled)
    }

    @Test
    fun backHeldAllTheWayThenCompletedLetsTheFrameLoopIdle() {
        val (s, heard) = raised()
        s.backProgress(1f)
        s.run(10f)
        s.backCompleted()
        assertEquals(0f, s.target)
        s.step(h)
        assertEquals(0f, s.t)
        assertFalse(s.veil)
        assertFalse(s.backEnabled)
        assertFalse(s.busy)
        assertEquals(WatermarkEvent.Closed, heard.last())
    }

    @Test
    fun withReducedMotionBackLowersItAllTheWay() {
        val (s, _) = message()
        s.reducedMotion = true
        s.show()
        s.backProgress(.5f)
        s.run(.3f)
        assertTrue(s.t in 0f..<1f, "${s.t}")
        s.backCompleted()
        assertEquals(0f, s.t)
        assertFalse(s.veil)
        assertFalse(s.backEnabled)
        assertFalse(s.busy)
    }

    @Test
    fun theDustMotesOnlyDriftWhileItIsUp() {
        val (s, _) = message()
        val y0 = s.moteY.copyOf()
        s.run(.5f)
        assertTrue(y0.contentEquals(s.moteY))
        s.show()
        s.run(.5f)
        assertFalse(y0.contentEquals(s.moteY))
    }
}
