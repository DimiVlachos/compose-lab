package dev.dimvlachos.lab.core.presentation.components.peppersghost

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val Frame = 1f / 60

private const val Still = .532f

class PeppersGhostStateTest {
    private val events = mutableListOf<GhostEvent>()

    private fun PeppersGhostState.run(seconds: Float, each: () -> Unit = {}) {
        repeat((seconds / Frame).toInt()) {
            advance(Frame) { events += it }
            each()
        }
    }

    private fun PeppersGhostState.settle() = run(6f)

    // A finger carried to [p] at a steady pace, then held there before it lets go.
    private fun PeppersGhostState.liftTo(p: Float, release: Boolean = true) {
        assertTrue(holdLift())
        val start = this.p
        for (i in 1..30) {
            dragLift(start + (p - start) * i / 30, millis = i * 16L)
            advance(Frame) { events += it }
        }
        run(.5f)
        if (release) releaseLift(millis = 2000)
    }

    @Test
    fun aSmallLiftFallsBack() {
        val state = PeppersGhostState()
        state.liftTo(.2f)
        state.settle()

        assertEquals(0f, state.p)
        assertTrue(state.idle)
    }

    @Test
    fun aLiftUpToPastHalfwaySettlesAtTheStillGhost() {
        for (p in listOf(.25f, .4f, .56f)) {
            val state = PeppersGhostState()
            state.liftTo(p)
            state.settle()
            assertEquals(Still, state.p, 1e-5f, "from $p")
        }
    }

    @Test
    fun aLampLeftPartWayStaysAndNearTheTopGoesAllTheWay() {
        for (p in listOf(.6f, .72f, .89f)) {
            val state = PeppersGhostState()
            state.liftTo(p)
            state.settle()
            assertEquals(p, state.p, 1e-3f, "from $p")
        }
        val state = PeppersGhostState()
        state.liftTo(.92f)
        state.settle()
        assertEquals(1f, state.p)
    }

    @Test
    fun aFlickGoesAllTheWay() {
        val state = PeppersGhostState()
        assertTrue(state.holdLift())
        state.dragLift(.1f, millis = 30)
        state.dragLift(.2f, millis = 60)
        state.releaseLift(millis = 70)
        state.settle()
        assertEquals(1f, state.p)

        assertTrue(state.holdLift())
        state.dragLift(.9f, millis = 130)
        state.dragLift(.8f, millis = 160)
        state.releaseLift(millis = 170)
        state.settle()
        assertEquals(0f, state.p)
    }

    @Test
    fun aFingerThatRestedIsNoFlick() {
        val state = PeppersGhostState()
        assertTrue(state.holdLift())
        state.dragLift(.1f, millis = 30)
        state.dragLift(.2f, millis = 60)
        state.releaseLift(millis = 400)
        state.settle()

        assertEquals(0f, state.p)
    }

    @Test
    fun aFingerCatchesItPartWayWithNoJump() {
        val state = PeppersGhostState()
        state.toggle()
        state.run(.6f)
        val caught = state.p
        assertTrue(caught > .05f && caught < .9f, "$caught")

        assertTrue(state.holdLift())
        state.run(1f)

        assertEquals(caught, state.p)
        assertTrue(state.idle, "held still")
    }

    @Test
    fun aTapOnThePillLiftsItAllTheWayAndAnotherPutsItBack() {
        val state = PeppersGhostState()
        assertTrue(state.holdLift())
        state.tapLift()
        state.settle()
        assertEquals(1f, state.p)

        assertTrue(state.holdLift())
        state.tapLift()
        state.run(.4f)
        // Tapped again on the way, it turns round.
        assertTrue(state.holdLift())
        state.tapLift()
        state.settle()
        assertEquals(1f, state.p)
    }

    @Test
    fun aCancelledLiftSettlesAsAReleaseWould() {
        val state = PeppersGhostState()
        state.liftTo(.45f, release = false)
        state.cancelDrag()
        state.settle()

        assertEquals(Still, state.p, 1e-5f)
    }

    @Test
    fun theGlassFollowsHalfTheAngleWithinItsSlack() {
        val state = PeppersGhostState()
        var leaned = 0f
        fun check() {
            val half = phiOf(state.p) / 2
            assertTrue(state.glass >= half - .16f - 1e-5f, "${state.glass} under $half")
            assertTrue(state.glass <= half + .10f + 1e-5f, "${state.glass} over $half")
            leaned = maxOf(leaned, abs(state.glass - half))
        }
        state.toggle()
        state.run(3f, ::check)
        state.toggle()
        state.run(1f, ::check)
        assertTrue(state.holdLift())
        state.dragLift(1f, millis = 16)
        state.run(1f, ::check)
        state.dragLift(0f, millis = 1100)
        state.run(1f, ::check)

        assertTrue(leaned > .02f, "it lags: $leaned")
        assertEquals(phiOf(state.p) / 2, state.glass)
    }

    @Test
    fun nothingJumpsFromOneStepToTheNext() {
        val state = PeppersGhostState()
        var last = 0f
        fun check() {
            assertTrue(abs(state.p - last) < .02f, "$last to ${state.p}")
            last = state.p
        }
        state.toggle()
        state.run(1f, ::check)
        state.toggle()
        state.run(4f, ::check)
        assertEquals(0f, state.p)
    }

    @Test
    fun aLongFrameIsSteppedInSmallPiecesAndCutOff() {
        val one = PeppersGhostState().apply { toggle() }
        val many = PeppersGhostState().apply { toggle() }
        one.advance(.1f) {}
        repeat(12) { many.advance(1f / 120) {} }
        assertEquals(many.p, one.p, 1e-5f)

        val stalled = PeppersGhostState().apply { toggle() }
        val capped = PeppersGhostState().apply { toggle() }
        stalled.advance(30f) {}
        capped.advance(.15f) {}
        assertEquals(capped.p, stalled.p)
    }

    @Test
    fun theStagesSayWhatHappenedOnce() {
        val state = PeppersGhostState()
        state.liftTo(.4f)
        state.settle()
        assertEquals(GhostStage.Ghost, state.stage)
        assertEquals(listOf(GhostEvent.Stood), events)

        events.clear()
        state.goTo(1f)
        state.settle()
        assertEquals(GhostStage.Lit, state.stage)
        assertEquals(listOf(GhostEvent.Lit), events)

        events.clear()
        state.toggle()
        state.settle()
        assertEquals(GhostStage.Photo, state.stage)
        assertEquals(listOf(GhostEvent.Unstood, GhostEvent.Flat), events)
    }

    @Test
    fun aGhostLoweredAgainSaysSo() {
        val state = PeppersGhostState()
        state.liftTo(.6f)
        state.settle()
        events.clear()
        state.liftTo(.3f, release = false)

        assertEquals(listOf(GhostEvent.Unstood), events)
    }

    @Test
    fun theChairStaysOnItsFloorAndComesHomeWithThePhoto() {
        val state = PeppersGhostState()
        state.toggle()
        state.settle()
        assertTrue(state.holdChair())
        assertFalse(state.holdLift(), "a second finger is left out")
        state.dragChair(boundChair(9f, 9f))
        state.run(1f)
        assertEquals(ChairPlace(.56f, FarZ), state.place)
        assertEquals(ChairSpot.Back, state.releaseChair())
        assertTrue(state.idle)

        repeat(40) { state.nudge(-.08f, -.12f) }
        state.run(1f)
        assertEquals(boundChair(-9f, 0f), state.place)

        state.toggle()
        state.settle()
        assertEquals(ChairPlace.Home, state.place)
    }

    @Test
    fun theChairSaysRoughlyWhereItWasPut() {
        val state = PeppersGhostState()
        state.toggle()
        state.settle()
        for ((z, spot) in
            listOf(4f to ChairSpot.Back, 2.7f to ChairSpot.Close, 3f to ChairSpot.Room)) {
            assertTrue(state.holdChair())
            state.dragChair(ChairPlace(0f, z))
            assertEquals(spot, state.releaseChair())
        }
    }

    @Test
    fun aSlidingChairReportsItsSpeed() {
        val state = PeppersGhostState()
        state.toggle()
        state.settle()
        state.nudge(.08f, 0f)
        state.advance(Frame) {}
        assertTrue(state.slideSpeed > .02f)
        state.run(1f)
        assertEquals(0f, state.slideSpeed)
    }

    @Test
    fun tapsDuringAWipeHurryItAndOnlyTheLastIsBrushedNext() {
        val state = PeppersGhostState()
        state.pick(Velvet.Rust)
        state.run(.4f)
        val half = state.wipe
        assertTrue(half > .3f && half < .7f, "$half")

        state.pick(Velvet.Midnight)
        state.pick(Velvet.Oat)
        assertEquals(Velvet.Oat, state.velvet)
        assertEquals(Velvet.Rust, state.scene().to)
        state.run(.2f)
        assertEquals(Velvet.Rust, state.scene().from)
        assertEquals(Velvet.Oat, state.scene().to)

        state.settle()
        assertEquals(1f, state.wipe)
        assertTrue(state.idle)
    }

    @Test
    fun aWipeWaitsForItsSpritesAndTheNameDoesNot() {
        val state = PeppersGhostState()
        state.readyVelvets = setOf(Velvet.Moss)
        state.pick(Velvet.Rust)
        state.run(1f)
        assertEquals(Velvet.Rust, state.velvet)
        assertEquals(0f, state.wipe)
        assertTrue(state.idle, "nothing to do until they are ready")

        state.readyVelvets = setOf(Velvet.Moss, Velvet.Rust)
        assertFalse(state.idle)
        state.settle()
        assertEquals(1f, state.wipe)
    }

    @Test
    fun aLiftBeforeThePicturesMovesNothingAndThenEasesToTheFinger() {
        val state = PeppersGhostState()
        state.pictured = false
        state.liftTo(.4f, release = false)
        assertEquals(0f, state.p)

        state.pictured = true
        state.advance(Frame) {}
        assertTrue(state.p > 0f && state.p < .4f, "${state.p}")
        state.run(.5f)
        assertEquals(.4f, state.p, 1e-4f)
    }

    @Test
    fun theSpokenStopsGoUpAndDownThroughTheLight() {
        val state = PeppersGhostState()
        for (stop in listOf(Still, .72f, .86f, 1f, 1f)) {
            state.stepLight(up = true)
            state.settle()
            assertEquals(stop, state.p, 1e-5f)
        }
        for (stop in listOf(.86f, .72f, Still, 0f, 0f)) {
            state.stepLight(up = false)
            state.settle()
            assertEquals(stop, state.p, 1e-5f)
        }
        // Stepped twice before it has moved, it goes two stops.
        state.stepLight(up = true)
        state.stepLight(up = true)
        state.settle()
        assertEquals(.72f, state.p, 1e-5f)
    }

    @Test
    fun aBackGestureLowersThePhotoWithItAndACancelPutsItBack() {
        val state = PeppersGhostState()
        assertFalse(state.lifted)
        state.toggle()
        state.settle()
        assertTrue(state.lifted)

        state.backProgress(.5f)
        state.run(1f)
        assertEquals(.5f, state.p, 1e-4f)
        state.backProgress(1f)
        state.run(1f)
        assertTrue(state.lifted, "still the gesture's to finish")
        state.backCancelled()
        state.settle()
        assertEquals(1f, state.p)

        state.backProgress(.4f)
        state.backCompleted()
        state.settle()
        assertEquals(0f, state.p)
        assertFalse(state.lifted)
    }

    @Test
    fun backDuringARiseStartsFromWhereThePhotoIs() {
        val state = PeppersGhostState()
        state.toggle()
        while (state.p < .2f) state.run(Frame)
        val caught = state.p

        state.backProgress(.02f)
        repeat(60) {
            state.run(Frame)
            assertTrue(state.p <= caught + 1e-4f, "shot up from $caught to ${state.p}")
        }
        assertEquals(caught * .98f, state.p, 1e-4f)

        state.backCancelled()
        state.settle()
        assertEquals(1f, state.p, "it goes on where it was heading")
    }

    @Test
    fun backDuringAFallStartsFromWhereThePhotoIs() {
        val state = PeppersGhostState()
        state.toggle()
        state.settle()
        state.toggle()
        while (state.p > .8f) state.run(Frame)
        val caught = state.p

        state.backProgress(.02f)
        state.run(Frame)
        assertTrue(state.p > caught * .97f, "snapped from $caught to ${state.p}")
        state.run(1f)
        assertEquals(caught * .98f, state.p, 1e-4f)

        state.backCancelled()
        state.settle()
        assertEquals(0f, state.p, "it goes on where it was heading")
    }

    @Test
    fun theChairIsNotHeldUntilTheLampHasMadeItSolid() {
        val state = PeppersGhostState()
        assertFalse(state.holdChair(), "a photo")
        state.stepLight(up = true)
        state.settle()
        assertFalse(state.holdChair(), "a ghost")
        state.goTo(.72f)
        state.settle()
        assertTrue(state.holdChair())
    }

    @Test
    fun backWithNoProgressSwingsThePhotoDown() {
        val state = PeppersGhostState()
        state.toggle()
        state.settle()
        state.backCompleted()
        state.run(.3f)
        assertTrue(state.p > 0f && state.p < 1f, "${state.p}")
        state.settle()
        assertEquals(0f, state.p)
    }

    @Test
    fun withReducedMotionEachChangeLandsAtOnce() {
        val state = PeppersGhostState()
        state.reducedMotion = true
        state.toggle()
        assertEquals(1f, state.p)
        assertEquals(phiOf(1f) / 2, state.glass)
        state.advance(Frame) { events += it }
        assertEquals(listOf(GhostEvent.Lit), events)

        state.pick(Velvet.Rust)
        assertEquals(1f, state.wipe)
        state.nudge(.08f, .12f)
        assertEquals(ChairPlace(.08f, HomeZ + .12f), state.place)
        assertTrue(state.idle)

        // A finger still drags it directly.
        assertTrue(state.holdLift())
        state.dragLift(.4f, millis = 16)
        assertEquals(.4f, state.p)
        assertEquals(phiOf(.4f) / 2, state.glass)
    }

    @Test
    fun itIsIdleAtRestAndOnlyThen() {
        val state = PeppersGhostState()
        assertTrue(state.idle)
        state.toggle()
        assertFalse(state.idle)
        state.settle()
        assertTrue(state.idle)
        state.nudge(.08f, 0f)
        assertFalse(state.idle)
        state.settle()
        state.pick(Velvet.Oat)
        assertFalse(state.idle)
        state.settle()
        assertTrue(state.idle)
    }

    @Test
    fun pickingAVelvetLeavesTheSceneAloneUntilTheBrushMoves() {
        val state = PeppersGhostState()
        for (velvet in listOf(Velvet.Rust, Velvet.Oat)) {
            val before = state.scene()
            state.pick(velvet)
            assertEquals(before, state.scene())
            state.advance(.1f) {}
            assertNotEquals(before, state.scene())
            repeat(20) { state.advance(.1f) {} }
        }
    }
}
