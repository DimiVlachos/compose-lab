package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Frame = 1f / 90f
private const val Width = 427f
private const val Height = 816f

class PinholeRoomStateTest {
    private val state = PinholeRoomState().apply { stage(Width, Height) }
    private val events = mutableListOf<PinholeEvent>()
    private var millis = 0L

    init {
        state.onEvent = { events += it }
    }

    private fun run(seconds: Float, each: () -> Unit = {}) {
        var left = seconds
        while (left > 1e-4f) {
            state.step(Frame)
            millis += (Frame * 1000).toLong()
            left -= Frame
            each()
        }
    }

    private fun runUntil(seconds: Float = 12f, done: () -> Boolean) {
        var left = seconds
        while (!done() && left > 0f) {
            run(Frame)
            left -= Frame
        }
        assertTrue(done(), "tau ${state.tau} dir ${state.dir} after $seconds s")
    }

    private fun runNeverLighter(seconds: Float) {
        var light = state.light
        run(seconds) {
            assertTrue(state.light <= light, "light rose from $light to ${state.light}")
            light = state.light
        }
    }

    // Slides the cover [dp] to the right in [legs], then lets go after resting.
    private fun drag(dp: Float, legs: Int = 6, rest: Long = 120L): Boolean {
        assertTrue(state.dragStart(0f, millis))
        for (i in 1..legs) {
            run(.02f)
            state.dragTo(dp * i / legs, millis)
        }
        millis += rest
        return state.dragEnd(millis)
    }

    private fun openFully() {
        state.open()
        runUntil { state.tau == PinholeTimeline.End }
    }

    private fun shut() {
        state.close()
        runUntil { state.tau == 0f }
    }

    // A grant and its first frame: an open, live viewfinder.
    private fun openLive() {
        state.access(PinholeAccess.Granted)
        state.open()
        runUntil { state.cameraWanted }
        state.firstFrame()
        runUntil { state.tau == PinholeTimeline.End && state.picture == 1f }
    }

    @Test
    fun itStartsDarkAndShut() {
        assertEquals(0f, state.tau)
        assertEquals(0f, state.cover)
        assertEquals(0f, state.light)
        assertEquals(0f, state.picture)
        assertEquals(1f, state.leak)
        assertFalse(state.isOn)
        assertFalse(state.cameraWanted)
        assertEquals(PinholeWords.Ask, state.words)
        assertTrue(state.settled)
    }

    @Test
    fun anEarlyReleaseStaysShut() {
        assertFalse(drag(20f))
        runUntil { state.tau == 0f && state.dir == 0 }
        run(1f)
        assertEquals(0f, state.cover)
        assertEquals(0f, state.light)
    }

    @Test
    fun lettingGoPastHalfwayOpens() {
        assertTrue(drag(60f))
        assertEquals(1, state.dir)
        runUntil { state.tau == PinholeTimeline.End }
        assertTrue(state.isOn)
        assertTrue(PinholeEvent.Turn in events)
        assertTrue(PinholeEvent.Found in events)
        assertEquals(
            PinholeEvent.Say(PinholeSpoken.On),
            events.filterIsInstance<PinholeEvent.Say>().last(),
        )
    }

    @Test
    fun theCoverExposesNoneSomeOrAllOfTheHole() {
        assertEquals(0f, pinholeExposed(18f, 0f))
        assertEquals(0f, pinholeExposed(4.2f, 20f))
        val some = pinholeExposed(18f, 25f)
        assertTrue(some > .2f && some < .8f, "$some")
        assertTrue(pinholeExposed(18f, 30f) > some)
        assertEquals(1f, pinholeExposed(18f, 43f))
        assertEquals(1f, pinholeExposed(18f, PinholeSizes.Slide))
    }

    @Test
    fun theLightGrowsAndShrinksWithTheDrag() {
        assertTrue(state.dragStart(0f, millis))
        millis += 30
        state.dragTo(33f, millis)
        val far = state.light
        assertTrue(far > .02f && far < .9f, "$far")
        millis += 30
        state.dragTo(2f, millis)
        assertTrue(state.light < far)
    }

    @Test
    fun theLightNeverFlashesAlongTheTimeline() {
        var previous = pinholeLight(0f, pinholeCover(0f, 0f), 0f)
        var most = 0f
        var tau = .02f
        while (tau <= PinholeTimeline.End) {
            val light = pinholeImageBrightness(tau, pinholeLight(tau, pinholeCover(tau, 0f), 0f))
            most = max(most, abs(light - previous))
            previous = light
            tau += .02f
        }
        assertTrue(most < .09f, "$most per 20 ms")
    }

    @Test
    fun aThumbClosesTheRoomWithTheCoverStillAside() {
        openFully()
        assertTrue(state.thumbDown(millis))
        assertEquals(-1, state.dir)
        runUntil { state.tau == 0f && state.thumbShade > .98f }
        assertTrue(state.light < .02f, "${state.light}")
        assertTrue(state.cover > .95f, "${state.cover}")
        assertEquals(
            PinholeEvent.Say(PinholeSpoken.Covered),
            events.filterIsInstance<PinholeEvent.Say>().last(),
        )
        assertFalse(PinholeEvent.Shut in events)
    }

    @Test
    fun liftingTheThumbReopensFaster() {
        openFully()
        state.thumbDown(millis)
        runUntil { state.tau == 0f }
        assertTrue(state.thumbUp(millis))
        assertEquals(1, state.dir)
        assertEquals(1.5f, state.rate)
        runUntil { state.light > .4f }
    }

    @Test
    fun aShortPressTurnsItOff() {
        openFully()
        state.thumbDown(millis)
        run(.1f)
        assertFalse(state.thumbUp(millis))
        assertEquals(-1, state.dir)
        runUntil { state.tau == 0f && state.dir == 0 }
        run(1f)
        assertEquals(0f, state.cover)
        assertEquals(0f, state.light)
        assertTrue(PinholeEvent.Shut in events)
    }

    @Test
    fun turningRoundMidMoveIsSmooth() {
        state.open()
        runUntil { state.tau > 3.6f }
        var previous = state.velocity
        var most = 0f
        val watch = {
            most = max(most, abs(state.velocity - previous))
            previous = state.velocity
        }
        state.close()
        run(.4f, watch)
        state.open()
        run(1f, watch)
        assertTrue(most < .4f, "$most per frame")
        assertEquals(1, state.dir)
    }

    @Test
    fun aTapElsewhereHurriesIt() {
        state.open()
        run(.5f)
        state.hurry()
        assertEquals(3f, state.rate)
        runUntil(3f) { state.tau == PinholeTimeline.End }
    }

    @Test
    fun aCancelledThumbKeepsOpening() {
        openFully()
        state.thumbDown(millis)
        run(.1f)
        assertTrue(state.thumbUp(millis, cancelled = true))
        assertEquals(1, state.dir)
        runUntil { state.tau == PinholeTimeline.End }
    }

    @Test
    fun aThumbCancelledOnceTheRoomIsDarkLeavesItShut() {
        openLive()
        state.thumbDown(millis)
        runUntil { state.tau == 0f }
        assertFalse(state.thumbUp(millis, cancelled = true))
        runNeverLighter(3f)
        assertEquals(0f, state.tau)
        assertEquals(0f, state.cover)
        assertEquals(0f, state.thumbShade)
        assertFalse(state.cameraWanted)
        assertEquals(
            PinholeEvent.Say(PinholeSpoken.Off),
            events.filterIsInstance<PinholeEvent.Say>().last(),
        )
    }

    private fun said(words: PinholeSpoken) = events.count { it == PinholeEvent.Say(words) }

    @Test
    fun aSecondRefusalIsSaidAgain() {
        state.refused()
        run(1f)
        state.refused()
        run(1f)
        assertEquals(2, said(PinholeSpoken.Refused))
        state.access(PinholeAccess.Blocked)
        run(1f)
        for (i in 1..2) {
            val before = said(PinholeSpoken.Blocked)
            state.toggle()
            run(2f)
            assertEquals(before + 1, said(PinholeSpoken.Blocked), "try $i")
        }
    }

    @Test
    fun notNowWhileRefusedForGoodKeepsTheSettingsWords() {
        state.access(PinholeAccess.Blocked)
        run(1f)
        state.refused()
        run(1f)
        assertEquals(PinholeWords.Settings, state.words)
        assertEquals(PinholeWords.Settings, state.otherWords)
        assertEquals(0, said(PinholeSpoken.Refused))
        assertEquals(PinholeEvent.Say(PinholeSpoken.Blocked), events.last())
    }

    @Test
    fun notNowPutsOutTheLastLightAndChangesTheWords() {
        state.refused()
        run(2f)
        assertEquals(0f, state.leak)
        assertEquals(1f, state.deniedText)
        assertEquals(PinholeWords.Refused, state.words)
        assertEquals(PinholeEvent.Say(PinholeSpoken.Refused), events.last())
        state.open()
        run(2.5f)
        assertEquals(1f, state.leak)
        assertEquals(0f, state.deniedText)
        assertEquals(PinholeWords.Ask, state.words)
    }

    @Test
    fun whileTheSystemAsksTheCoverIsHeldAjarAndThenLetsGoSmoothly() {
        state.access(PinholeAccess.Askable)
        assertTrue(state.open())
        run(3f)
        assertEquals(PinholeGate.Ajar, state.gate)
        assertEquals(.3f, state.tau, 1e-3f)
        assertEquals(0f, state.picture)
        assertFalse(state.isOn)
        assertFalse(state.cameraWanted)
        state.access(PinholeAccess.Granted)
        var previous = state.velocity
        var most = 0f
        run(3f) {
            most = max(most, abs(state.velocity - previous))
            previous = state.velocity
        }
        assertTrue(most < .4f, "$most per frame")
        assertEquals(PinholeGate.FirstFrame, state.gate)
        assertEquals(.75f, state.tau, 1e-3f)
        assertEquals(0f, state.picture)
    }

    @Test
    fun theHoleWaitsForTheFirstFrameAndThenLetsGoSmoothly() {
        state.access(PinholeAccess.Granted)
        state.open()
        var most = 0f
        run(2f) { most = max(most, state.tau) }
        assertTrue(most <= .751f, "$most")
        assertEquals(.75f, state.tau, 1e-3f)
        state.firstFrame()
        assertEquals(PinholeGate.Free, state.gate)
        var previous = state.velocity
        var step = 0f
        run(1f) {
            step = max(step, abs(state.velocity - previous))
            previous = state.velocity
        }
        assertTrue(step < .4f, "$step per frame")
        assertTrue(state.tau > 1f)
    }

    @Test
    fun aDragPassesAjarAndEasesBackOnLifting() {
        state.access(PinholeAccess.Askable)
        assertTrue(state.dragStart(0f, millis))
        for (i in 1..8) {
            run(.02f)
            state.dragTo(84f * i / 8, millis)
        }
        assertTrue(state.tau > .9f)
        assertEquals(0f, state.picture)
        millis += 120
        val lifted = state.tau
        assertTrue(state.dragEnd(millis))
        assertEquals(lifted, state.tau)
        var previous = state.tau
        var jump = 0f
        run(3f) {
            jump = max(jump, abs(state.tau - previous))
            previous = state.tau
        }
        assertTrue(jump < .05f, "$jump")
        assertEquals(.3f, state.tau, 1e-3f)
    }

    @Test
    fun theDrawnStreetNeverWantsTheCamera() {
        state.open()
        run(8f) { assertFalse(state.cameraWanted) }
        assertEquals(PinholeSource.Street, state.source)
        state.close()
        run(3f) { assertFalse(state.cameraWanted) }
    }

    @Test
    fun theCameraIsWantedFromTheFirstLightUntilShortlyAfterDark() {
        state.access(PinholeAccess.Granted)
        assertTrue(state.dragStart(0f, millis))
        assertEquals(PinholeSource.Live, state.source)
        assertFalse(state.cameraWanted)
        millis += 30
        state.dragTo(60f, millis)
        assertTrue(state.cameraWanted)
        millis += 120
        state.dragEnd(millis)
        state.firstFrame()
        run(8f) { assertTrue(state.cameraWanted) }
        state.close()
        runUntil { state.tau == 0f }
        run(.25f) { assertTrue(state.cameraWanted) }
        run(.1f)
        assertFalse(state.cameraWanted)
        assertFalse(state.pictureReady)
    }

    @Test
    fun aThumbLiftedJustAfterDarkKeepsTheCamera() {
        openLive()
        state.thumbDown(millis)
        runUntil { state.tau == 0f }
        run(.2f) { assertTrue(state.cameraWanted) }
        state.thumbUp(millis)
        run(1f) { assertTrue(state.cameraWanted) }
        assertEquals(PinholeSource.Live, state.source)
        assertEquals(1f, state.picture)
        assertEquals(PinholeGate.Free, state.gate)
    }

    @Test
    fun aRoomCoveredForLongerWaitsForAFrameAgain() {
        openLive()
        state.thumbDown(millis)
        runUntil { state.tau == 0f }
        run(1f)
        assertFalse(state.cameraWanted)
        state.thumbUp(millis)
        run(2f)
        assertTrue(state.cameraWanted)
        assertEquals(.75f, state.tau, 1e-3f)
        assertEquals(0f, state.picture)
    }

    @Test
    fun backOnScreenAClosingFinishesWithoutTheCamera() {
        openLive()
        state.close()
        run(.5f)
        assertTrue(state.tau > 0f)
        state.resumed()
        assertFalse(state.cameraWanted)
        run(4f) { assertFalse(state.cameraWanted) }
        assertEquals(0f, state.tau)
        assertEquals(0f, state.picture)
        state.open()
        run(1f)
        assertTrue(state.cameraWanted)
    }

    @Test
    fun backOnScreenJustAfterDarkTheCameraIsNotStartedAgain() {
        openLive()
        state.close()
        runUntil { state.tau == 0f }
        assertTrue(state.cameraWanted)
        state.resumed()
        assertFalse(state.cameraWanted)
    }

    @Test
    fun backOnScreenWithTheHoleOpenOrOpeningTheCameraIsStillWanted() {
        openLive()
        state.resumed()
        assertTrue(state.cameraWanted)
        shut()
        run(1f)
        state.open()
        run(.5f)
        state.resumed()
        assertTrue(state.cameraWanted)
    }

    @Test
    fun aPictureThatHasDroppedOutIsNotSaidToBeOn() {
        state.access(PinholeAccess.Granted)
        state.open()
        runUntil { state.cameraWanted }
        state.firstFrame()
        run(1f)
        state.dropout(true)
        runUntil { state.tau == PinholeTimeline.End }
        assertEquals(0, said(PinholeSpoken.On))
        state.dropout(false)
        assertEquals(1, said(PinholeSpoken.On))
    }

    @Test
    fun aDropoutAfterTheCameraWasSaidToBeOnDoesNotSayItAgain() {
        openLive()
        state.dropout(true)
        run(1f)
        state.dropout(false)
        run(1f)
        assertEquals(1, said(PinholeSpoken.On))
    }

    @Test
    fun aPictureOnShowKeepsItsSource() {
        openFully()
        assertEquals(PinholeSource.Street, state.source)
        state.access(PinholeAccess.Granted)
        state.open()
        run(1f)
        state.thumbDown(millis)
        run(.2f)
        state.thumbUp(millis)
        run(1f)
        assertEquals(PinholeSource.Street, state.source)
        assertFalse(state.cameraWanted)
        shut()
        state.open()
        assertEquals(PinholeSource.Live, state.source)
    }

    @Test
    fun withoutAFrameInFourSecondsTheStreetEasesIn() {
        state.access(PinholeAccess.Granted)
        state.open()
        run(3.8f)
        assertEquals(PinholeSource.Live, state.source)
        assertEquals(.75f, state.tau, 1e-3f)
        assertFalse(state.cameraFailed)
        var previous = state.picture
        var most = 0f
        run(1f) {
            most = max(most, state.picture - previous)
            previous = state.picture
        }
        assertEquals(PinholeSource.Street, state.source)
        assertTrue(state.cameraFailed)
        assertFalse(state.cameraWanted)
        assertEquals(1f, state.picture)
        assertTrue(most * (.02f / Frame) < .15f, "$most per frame")
        runUntil { state.tau == PinholeTimeline.End }
        assertEquals(PinholeWords.Ask, state.words)
    }

    @Test
    fun aShutRoomIsSettled() {
        openFully()
        shut()
        run(2f)
        assertTrue(state.settled)
    }

    @Test
    fun itStaysAwakeWhileTheCameraIsWantedInTheDarkOrAwaited() {
        state.access(PinholeAccess.Granted)
        state.open()
        run(2f) { assertFalse(state.settled) }
        state.firstFrame()
        runUntil { state.tau == PinholeTimeline.End && state.picture == 1f }
        run(.5f)
        assertTrue(state.settled, "a live viewfinder moves at the camera's pace")
        state.close()
        runUntil { state.tau == 0f }
        while (state.cameraWanted) {
            assertFalse(state.settled)
            run(Frame)
        }
        run(2f)
        assertTrue(state.settled)
    }

    @Test
    fun everyCallFromOutsideWakesTheLoop() {
        fun wakes(name: String, call: () -> Unit) {
            val before = state.wake
            call()
            assertTrue(state.wake > before, name)
        }
        wakes("stage") { state.stage(400f, 800f) }
        wakes("access") { state.access(PinholeAccess.Granted) }
        wakes("open") { state.open() }
        wakes("close") { state.close() }
        wakes("toggle") { state.toggle() }
        wakes("hurry") { state.hurry() }
        run(.2f)
        wakes("first frame") { state.firstFrame() }
        wakes("dropout") { state.dropout(true) }
        wakes("refused") { state.refused() }
        runUntil { state.tau == 0f }
        wakes("drag start") { state.dragStart(0f, millis) }
        wakes("drag") { state.dragTo(40f, millis + 30) }
        wakes("drag end") { state.dragEnd(millis + 200) }
        openFully()
        wakes("thumb down") { state.thumbDown(millis) }
        wakes("thumb up") { state.thumbUp(millis + 500) }
        wakes("tour stopped") { state.tourStopped() }
        wakes("failure") { state.fail() }
    }

    @Test
    fun aFailureShutsTheRoomIgnoresPressesUntilDarkAndLeavesTheStreet() {
        openLive()
        state.fail()
        assertEquals(PinholeWords.Stopped, state.words)
        assertEquals(PinholeEvent.Say(PinholeSpoken.Stopped), events.last())
        assertFalse(state.cameraWanted)
        assertEquals(-1, state.dir)
        run(.2f)
        assertFalse(state.open())
        state.toggle()
        state.hurry()
        state.refused()
        assertFalse(state.thumbDown(millis))
        assertFalse(state.dragStart(0f, millis))
        assertEquals(-1, state.dir)
        assertEquals(PinholeWords.Stopped, state.words)
        runUntil(4f) { state.tau == 0f }
        run(1f)
        assertEquals(1f, state.leak)
        assertTrue(state.open())
        assertEquals(PinholeSource.Street, state.source)
        assertEquals(PinholeWords.Ask, state.words)
        run(1f) { assertFalse(state.cameraWanted) }
    }

    @Test
    fun aFailureWhileTheThumbIsDownDropsThatPress() {
        openLive()
        state.thumbDown(millis)
        run(.4f)
        state.fail()
        runUntil { state.tau == 0f }
        assertFalse(state.thumbUp(millis))
        run(1f)
        assertEquals(0f, state.tau)
        assertEquals(0f, state.cover)
    }

    @Test
    fun aFailureOrADropoutFadesThePicture() {
        for (fail in listOf(true, false)) {
            val state = PinholeRoomState()
            state.access(PinholeAccess.Granted)
            state.open()
            while (!state.cameraWanted) state.step(Frame)
            state.firstFrame()
            repeat(900) { state.step(Frame) }
            assertEquals(1f, state.picture)
            if (fail) state.fail() else state.dropout(true)
            var previous = state.picture
            var most = 0f
            repeat(60) {
                state.step(.02f)
                most = max(most, previous - state.picture)
                previous = state.picture
            }
            assertEquals(0f, state.picture, "fail $fail")
            assertTrue(most > 0f && most < .09f, "$most per 20 ms")
            if (fail) continue
            assertEquals(PinholeSource.Live, state.source)
            assertTrue(state.cameraWanted)
            assertTrue(state.isOn)
            state.dropout(false)
            previous = state.picture
            repeat(60) {
                state.step(.02f)
                assertTrue(state.picture - previous < .09f)
                previous = state.picture
            }
            assertEquals(1f, state.picture)
        }
    }

    @Test
    fun losingTheGrantTakesThePictureAtOnceAndShutsTheRoom() {
        openLive()
        state.access(PinholeAccess.Askable)
        assertEquals(0f, state.picture)
        assertFalse(state.cameraWanted)
        assertEquals(-1, state.dir)
        runUntil { state.tau == 0f }
    }

    @Test
    fun refusedForGoodTheCoverSpringsShut() {
        state.access(PinholeAccess.Askable)
        state.open()
        run(1f)
        state.access(PinholeAccess.Blocked)
        assertEquals(PinholeWords.Settings, state.words)
        runUntil { state.tau == 0f }
        assertTrue(drag(70f))
        runUntil { state.tau == 0f && state.dir == 0 }
        assertEquals(PinholeWords.Settings, state.words)
        run(2f)
        assertEquals(0f, state.cover)
        assertEquals(0f, state.leak)
        state.access(PinholeAccess.Granted)
        run(1f)
        assertEquals(0f, state.tau)
        assertFalse(state.cameraWanted)
    }

    @Test
    fun grantedFromSettingsTheUsualWordsComeBackAndTheRoomStaysShut() {
        state.access(PinholeAccess.Blocked)
        assertEquals(PinholeWords.Settings, state.words)
        state.access(PinholeAccess.Granted)
        run(2f)
        assertEquals(PinholeWords.Ask, state.words)
        assertEquals(0f, state.tau)
        assertEquals(0f, state.deniedText)
    }

    @Test
    fun aTourStoppedUnderItsThumbEndsShut() {
        openFully()
        state.thumbDown(millis)
        runUntil { state.tau == 0f }
        state.tourStopped()
        runNeverLighter(3f)
        assertEquals(0f, state.tau)
        assertEquals(0f, state.cover)
        assertEquals(0f, state.thumbShade)
        assertFalse(state.thumbUp(millis))
    }

    @Test
    fun aTourStoppedMidMoveLeavesItOpenOrShut() {
        state.dragStart(0f, millis)
        state.dragTo(70f, millis + 100)
        state.tourStopped()
        assertEquals(1, state.dir)
        runUntil { state.tau == PinholeTimeline.End }
        state.thumbDown(millis)
        run(.5f)
        state.tourStopped()
        assertEquals(1, state.dir)
        shut()
        state.dragStart(0f, millis)
        state.dragTo(20f, millis + 100)
        state.tourStopped()
        runUntil { state.tau == 0f && state.dir == 0 }
    }

    @Test
    fun reducedMotionOpensAndShutsAtOnce() {
        state.reducedMotion = true
        assertTrue(state.open())
        assertEquals(PinholeTimeline.End, state.tau)
        assertTrue(state.isOn)
        state.close()
        assertEquals(0f, state.tau)
        assertFalse(state.isOn)
        assertFalse(events.any { it == PinholeEvent.Found || it == PinholeEvent.Shut })
    }

    @Test
    fun withReducedMotionAThumbShutsTheRoomAtOnceAndLiftingOpensIt() {
        state.reducedMotion = true
        openLive()
        assertTrue(state.thumbDown(millis))
        assertEquals(0f, state.tau)
        assertEquals(1f, state.cover)
        assertEquals(1f, state.thumbShade)
        assertEquals(
            PinholeEvent.Say(PinholeSpoken.Covered),
            events.filterIsInstance<PinholeEvent.Say>().last(),
        )
        run(.5f)
        assertFalse(state.cameraWanted)
        assertTrue(state.settled)
        assertTrue(state.thumbUp(millis))
        assertEquals(.75f, state.tau)
        assertTrue(state.cameraWanted)
        state.firstFrame()
        run(Frame)
        assertEquals(PinholeTimeline.End, state.tau)
    }

    @Test
    fun withReducedMotionAThumbTakenOffADarkRoomLeavesItShutAtOnce() {
        state.reducedMotion = true
        val taken =
            listOf<() -> Unit>(
                { state.thumbUp(millis, cancelled = true) },
                { state.tourStopped() },
            )
        for (take in taken) {
            openFully()
            state.thumbDown(millis)
            take()
            assertEquals(0f, state.thumbShade)
            assertEquals(0f, state.cover)
            assertEquals(0f, state.light)
        }
    }

    @Test
    fun withReducedMotionOnlyATapOrASlidePastHalfwayOpens() {
        state.reducedMotion = true
        assertFalse(drag(30f))
        assertEquals(0f, state.tau)
        assertTrue(state.dragStart(0f, millis))
        state.dragTo(70f, millis + 100)
        state.dragTo(10f, millis + 200)
        assertFalse(state.dragEnd(millis + 300))
        assertEquals(0f, state.tau)
        assertTrue(state.dragStart(0f, millis))
        state.dragTo(70f, millis + 100)
        assertFalse(state.dragEnd(millis + 200, cancelled = true))
        assertEquals(0f, state.tau)
        assertTrue(drag(60f))
        assertEquals(PinholeTimeline.End, state.tau)
        shut()
        assertTrue(state.dragStart(0f, millis))
        assertTrue(state.dragEnd(millis + 100))
        assertEquals(PinholeTimeline.End, state.tau)
    }

    @Test
    fun reducedMotionStillWaitsForTheFirstFrame() {
        state.reducedMotion = true
        state.access(PinholeAccess.Granted)
        state.open()
        assertEquals(.75f, state.tau)
        assertTrue(state.cameraWanted)
        run(.5f)
        state.firstFrame()
        run(Frame)
        assertEquals(PinholeTimeline.End, state.tau)
    }

    @Test
    fun theStreetClockStopsOnlyWithTheCyclistOutOfSight() {
        openFully()
        run(19f - PinholeTimeline.End)
        assertFalse(state.settled)
        runUntil(40f) { state.settled }
        val x = pinholeCyclistX(state.streetTime, Width, Height)
        assertTrue(abs(x) > Width / 2 / (Width / 360f) + 27f, "cyclist at $x")
        val stopped = state.streetTime
        run(2f)
        assertEquals(stopped, state.streetTime)
        state.hurry()
        assertFalse(state.settled)
        run(1f)
        assertTrue(state.streetTime > stopped)
    }

    @Test
    fun onAWideStageTheStreetClockWaitsForTheCyclistToLeaveTheWiderView() {
        val width = 780f
        val height = 270f
        state.stage(width, height)
        openFully()
        runUntil(90f) { state.settled }
        val x = pinholeCyclistX(state.streetTime, width, height)
        assertTrue(abs(x) > width / 2 / (height / 360f) + 27f, "cyclist at $x")
    }

    @Test
    fun theStreetClockEasesToItsStop() {
        openFully()
        var previous = state.streetTime
        var speed = 1f
        var drop = 0f
        run(60f) {
            val now = (state.streetTime - previous) / Frame
            previous = state.streetTime
            drop = max(drop, speed - now)
            speed = now
        }
        assertTrue(state.settled)
        assertTrue(drop < .1f, "$drop of its speed in one frame")
    }
}
