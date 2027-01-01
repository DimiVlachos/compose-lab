package dev.dimvlachos.lab.core.presentation.components.waterglass

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Travel = 250f
private const val Frame = 1f / 120f

private class Rig(reduced: Boolean = false) {
    val events = mutableListOf<WaterGlassEvent>()
    val state = WaterGlassState {
        events += it
    }
        .also {
            it.travel = Travel
            it.reducedMotion = reduced
        }
    var time = 0L
    var x = 0f
    var jump = 0f
    var steepest = 0f
    val tilts = mutableListOf<Float>()

    val sent: List<Int>
        get() = events.filterIsInstance<WaterGlassEvent.Sent>().map { it.side }

    val rings: Int
        get() = events.count { it == WaterGlassEvent.Sound(WaterGlassSound.Set) }

    fun run(seconds: Float) {
        repeat((seconds / Frame).roundToInt()) {
            val before = state.q
            state.step(Frame)
            jump = max(jump, abs(state.q - before))
            steepest = max(steepest, abs(state.tilt))
            tilts += state.tilt
            time += 8
        }
    }

    fun down(at: Float = state.q) {
        x = 100f + at * Travel
        state.down(1L, x, time)
    }

    // [across] is in the glass's travel: 1 is from one side to the other.
    fun slide(across: Float, seconds: Float, samples: Int) {
        val from = x
        // The slop is not travel.
        val far = across * Travel + if (across > 0f) 5f else -5f
        for (i in 1..samples) {
            run(seconds / samples)
            x = from + far * i / samples
            state.move(1L, x, time)
        }
    }

    fun up() = state.up(1L, time)

    fun tap() {
        down()
        run(.08f)
        up()
    }
}

class WaterGlassStateTest {
    @Test
    fun aSlideCarriesTheGlassAcross() {
        val rig = Rig()
        rig.down()
        rig.slide(1f, 1.2f, 60)
        assertTrue(rig.state.q > .9f, "${rig.state.q}")
        rig.up()
        rig.run(3.5f)

        assertEquals(1f, rig.state.q)
        assertEquals(1, rig.state.side)
        assertEquals(listOf(1), rig.sent)
    }

    @Test
    fun aGlassCarriedToAnEndAndPutDownThereRingsOnce() {
        for (side in 0..1) {
            val rig = Rig()
            rig.down()
            rig.slide(if (side == 1) 1f else .5f, 1f, 40)
            if (side == 0) {
                rig.x = 105f
                rig.state.move(1L, rig.x, rig.time)
            }
            rig.run(.5f)
            assertEquals(side.toFloat(), rig.state.q, "standing before the release")
            rig.up()
            rig.run(3.5f)

            assertEquals(1, rig.rings, "put down at $side")
        }
    }

    @Test
    fun aPressThatNeverMovedRingsNothingOfItsOwn() {
        val resting = Rig()
        resting.down()
        resting.run(.2f)
        resting.state.cancel()
        resting.run(3.5f)
        assertEquals(0, resting.rings)

        val tapped = Rig()
        tapped.tap()
        tapped.run(3.5f)
        assertEquals(1, tapped.rings)
    }

    @Test
    fun aSlowReleaseGoesToTheNearerSide() {
        for ((across, side) in listOf(.4f to 0, .6f to 1)) {
            val rig = Rig()
            rig.down()
            rig.slide(across, 1.5f, 60)
            rig.run(.3f)
            rig.up()
            rig.run(3.5f)

            assertEquals(side, rig.state.side, "$across")
            assertEquals(side.toFloat(), rig.state.q, "$across")
        }
    }

    @Test
    fun theSideIsDecidedAtTheRelease() {
        val rig = Rig()
        rig.down()
        rig.slide(.6f, 1f, 40)
        assertEquals(0, rig.state.side)
        assertEquals(emptyList(), rig.sent)
        rig.run(.2f)
        rig.up()

        assertEquals(1, rig.state.side)
        assertEquals(listOf(1), rig.sent)
        assertTrue(rig.state.q < .7f, "not there yet: ${rig.state.q}")
    }

    @Test
    fun aFlickDecidesByItsSpeed() {
        val rig = Rig()
        rig.down()
        rig.slide(.25f, .1f, 8)
        rig.up()
        rig.run(3.5f)

        assertEquals(1f, rig.state.q)
    }

    @Test
    fun speedOlderThanNinetyMillisecondsCountsAsNone() {
        val rig = Rig()
        rig.down()
        rig.slide(.25f, .1f, 8)
        rig.run(.2f)
        rig.up()
        rig.run(3.5f)

        assertEquals(0f, rig.state.q)
    }

    @Test
    fun fiveSparseSamplesCarryItAcross() {
        val rig = Rig()
        rig.down()
        rig.slide(1f, .125f, 5)
        rig.run(.06f)
        rig.up()
        rig.run(3.5f)

        assertEquals(1f, rig.state.q)
    }

    @Test
    fun aTapMakesTheWholeTripAndRingsAsItStands() {
        val rig = Rig()
        rig.tap()
        rig.run(.85f)
        assertTrue(rig.state.q >= .97f, "${rig.state.q}")
        assertTrue(rig.state.q < 1f)
        rig.run(.75f)

        assertEquals(1f, rig.state.q)
        assertEquals(
            listOf(
                WaterGlassEvent.Sound(WaterGlassSound.Touch),
                WaterGlassEvent.Sent(1),
                WaterGlassEvent.Sound(WaterGlassSound.Set),
            ),
            rig.events,
        )
        assertTrue(rig.jump <= .021f, "${rig.jump}")
    }

    @Test
    fun aTapOnAMovingGlassTurnsItRound() {
        val rig = Rig()
        rig.tap()
        rig.run(.35f)
        val caught = rig.state.q
        assertTrue(caught > .2f && caught < .9f, "$caught")
        rig.tap()
        assertEquals(0, rig.state.side)
        rig.run(3.5f)

        assertEquals(0f, rig.state.q)
        assertTrue(rig.jump <= .021f, "${rig.jump}")
    }

    @Test
    fun aCaughtGlassGoesOnFromWhereItIs() {
        val rig = Rig()
        rig.tap()
        rig.run(.35f)
        val caught = rig.state.q
        rig.down()
        rig.run(.5f)
        assertTrue(abs(rig.state.q - caught) < .1f, "from $caught to ${rig.state.q}")
        val held = rig.state.q
        rig.run(.5f)
        assertEquals(held, rig.state.q, "it stands under the finger")

        rig.slide(-.3f, 1f, 40)
        assertTrue(abs(rig.state.q - (held - .3f)) < .02f, "${rig.state.q}")
        rig.run(.2f)
        rig.up()
        rig.run(3.5f)
        assertEquals(0f, rig.state.q)
        assertTrue(rig.jump <= .021f, "${rig.jump}")
    }

    @Test
    fun aCancelledDragGoesToTheNearerSide() {
        for ((across, side) in listOf(.3f to 0, .7f to 1)) {
            val rig = Rig()
            rig.down()
            rig.slide(across, 1f, 40)
            rig.state.cancel()
            rig.run(3.5f)

            assertEquals(side.toFloat(), rig.state.q, "$across")
        }
    }

    @Test
    fun aCancelledPressThatNeverMovedGoesWhereItWasGoing() {
        val rig = Rig()
        rig.tap()
        rig.run(.2f)
        rig.down()
        rig.state.cancel()
        rig.run(3.5f)

        assertEquals(1f, rig.state.q)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        val rig = Rig()
        rig.down()
        rig.slide(.3f, .5f, 20)

        assertFalse(rig.state.down(2L, 100f, rig.time))
        rig.state.move(2L, 400f, rig.time)
        rig.state.up(2L, rig.time)
        rig.run(.3f)

        assertTrue(rig.state.held)
        assertTrue(abs(rig.state.q - .3f) < .02f, "${rig.state.q}")
    }

    @Test
    fun pastAnEndItGivesLikeARubberBand() {
        val rig = Rig()
        rig.down()
        rig.slide(2f, 1f, 40)
        rig.run(.3f)
        assertTrue(rig.state.q > 1.03f && rig.state.q <= 1.05f, "${rig.state.q}")
        rig.up()
        rig.run(3.5f)
        assertEquals(1f, rig.state.q)
    }

    @Test
    fun theWaterSloshesAndEasesIntoItsSteepestTilt() {
        val rig = Rig()
        rig.down()
        rig.slide(1f, .08f, 5)
        rig.up()
        rig.run(3f)

        assertTrue(rig.steepest > .1f, "${rig.steepest}")
        assertTrue(rig.steepest < .15f, "${rig.steepest}")
        val flat = rig.tilts.zipWithNext().count { (a, b) -> abs(a) > .1f && a == b }
        assertEquals(0, flat, "the water stood still at its limit")
    }

    @Test
    fun allIsStillAndAsleepAfterATap() {
        val rig = Rig()
        rig.tap()
        assertTrue(rig.state.moving)
        rig.run(.4f)
        assertTrue(rig.state.tilt != 0f && rig.state.ripple > 0f)
        rig.run(3.1f)

        assertFalse(rig.state.moving)
        assertEquals(1f, rig.state.q)
        assertEquals(0f, rig.state.tilt)
        assertEquals(0f, rig.state.ripple)
        assertEquals(0f, rig.state.phase)
        assertEquals(0f, rig.state.speed)
    }

    @Test
    fun aRestingGlassSleeps() {
        val rig = Rig()
        assertFalse(rig.state.moving)
        rig.down()
        rig.run(.5f)
        assertFalse(rig.state.moving)
        assertEquals(0f, rig.state.q)
    }

    @Test
    fun withReducedMotionATapSwapsInOneStep() {
        val rig = Rig(reduced = true)
        rig.tap()

        assertEquals(1f, rig.state.q)
        rig.run(.5f)
        assertEquals(0f, rig.state.tilt)
        assertEquals(0f, rig.state.ripple)
    }

    @Test
    fun withReducedMotionADragFollowsTheFinger() {
        val rig = Rig(reduced = true)
        rig.down()
        rig.slide(.4f, .5f, 10)
        rig.run(Frame)

        assertTrue(abs(rig.state.q - .4f) < .001f, "${rig.state.q}")
        assertEquals(0f, rig.state.tilt)
        assertEquals(0f, rig.state.ripple)
    }

    @Test
    fun aPauseStandsItWhereItWasGoing() {
        val rig = Rig()
        rig.tap()
        rig.run(.3f)
        rig.state.rest()

        assertEquals(1f, rig.state.q)
        assertEquals(0f, rig.state.tilt)
        assertEquals(0f, rig.state.ripple)
        assertFalse(rig.state.moving)
    }
}
