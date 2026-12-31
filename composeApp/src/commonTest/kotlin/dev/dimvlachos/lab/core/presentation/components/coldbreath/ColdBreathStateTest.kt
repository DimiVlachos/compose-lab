package dev.dimvlachos.lab.core.presentation.components.coldbreath

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Frame = 1f / 60f
private const val Pull = 200f

private class Heard(val state: ColdBreathState) {
    val sounds = ArrayList<ColdBreathSound>()
    val murmurs = ArrayList<Pair<Syllable, Float>>()
    var puffs = 0
    var seeks = 0

    init {
        state.onSound = { sound ->
            sounds += sound
            if (sound is ColdBreathSound.Murmur) murmurs += sound.syllable to state.position
        }
        state.onPuff = { _, _, _ -> puffs++ }
        state.onSeek = { seeks++ }
    }
}

private fun ColdBreathState.run(seconds: Float) {
    repeat((seconds / Frame).toInt()) { step(Frame) }
}

// A finger that has just got past the slop, pulling down: what it does from [start] on is counted.
private class Finger(val state: ColdBreathState) {
    var time = 0L
    private var y = 100f
    private val start: Float

    init {
        state.pointerDown(200f, y, id = 1, millis = time, fullPull = Pull)
        move(7f)
        start = y
    }

    fun move(by: Float, millis: Long = 100) {
        time += millis
        y += by
        state.pointerMove(y, id = 1, millis = time)
    }

    // To this part of a full pull below where the slop ended.
    fun pullTo(part: Float, millis: Long = 100) {
        move(start - 2f + part * Pull - y, millis)
    }

    fun lift(after: Long = 0, cancelled: Boolean = false) {
        state.pointerUp(200f, id = 1, millis = time + after, cancelled = cancelled)
    }
}

class ColdBreathStateTest {
    @Test
    fun aNewFilmIsPausedAtTheEndOfTheFirstLineWarmAndSilent() {
        val state = ColdBreathState()
        val heard = Heard(state)

        state.run(2f)

        assertEquals(3.44f, state.position, .001f)
        assertEquals(0f, state.cold)
        assertFalse(state.playing)
        assertFalse(state.captionsOn)
        assertTrue(state.settled)
        assertEquals(0, heard.sounds.size)
        assertEquals(0, heard.puffs)
    }

    @Test
    fun aMoveInsideTheSlopIsNotAPull() {
        val state = ColdBreathState()
        state.pointerDown(200f, 100f, id = 1, millis = 0, fullPull = Pull)

        state.pointerMove(106f, id = 1, millis = 20)
        state.run(.5f)

        assertEquals(0f, state.cold)
    }

    @Test
    fun theColdFollowsTheFingerWithAShortLag() {
        val state = ColdBreathState()
        val finger = Finger(state)

        finger.pullTo(.5f)
        state.step(Frame)
        val first = state.cold
        state.run(1f)

        assertEquals(.5f * .2835f, first, .03f)
        assertEquals(.5f, state.cold, .001f)
        assertEquals(3.44f, state.position, .001f)
    }

    @Test
    fun turningBackPastAnEndAnswersAtOnce() {
        val state = ColdBreathState()
        val finger = Finger(state)

        finger.pullTo(1.6f)
        finger.move(-.1f * Pull)
        state.run(1f)

        assertEquals(.9f, state.cold, .001f)
    }

    @Test
    fun aFingerCatchingAMovingColdDoesNotMakeItJump() {
        val state = ColdBreathState()
        state.toggleCaptions()
        state.run(.6f)
        val caught = state.cold
        assertTrue(caught > .2f && caught < .9f, "$caught")

        val finger = Finger(state)
        state.run(1f)

        assertEquals(caught + 2f / Pull, state.cold, .002f)
        finger.lift(after = 500)
    }

    @Test
    fun aSlowReleaseGoesToTheHalfItIsIn() {
        for ((part, end) in listOf(.4f to 0f, .6f to 1f)) {
            val state = ColdBreathState()
            val finger = Finger(state)
            finger.pullTo(part, millis = 600)
            state.run(.6f)

            finger.lift(after = 300)
            state.run(6f)

            assertEquals(end, state.cold, "from $part")
            assertEquals(end == 1f, state.captionsOn)
        }
    }

    @Test
    fun aFlickGoesItsOwnWay() {
        val down = ColdBreathState()
        Finger(down).apply { pullTo(.3f, millis = 30) }.lift()
        down.run(6f)
        assertEquals(1f, down.cold)

        val up = ColdBreathState(captions = true)
        val finger = Finger(up)
        finger.move(-.3f * Pull, millis = 30)
        finger.lift()
        up.run(6f)
        assertEquals(0f, up.cold)
    }

    @Test
    fun aCancelledGestureSettlesAsOneAtRest() {
        val state = ColdBreathState()
        val finger = Finger(state)
        finger.pullTo(.3f, millis = 30)

        finger.lift(cancelled = true)
        state.run(6f)

        assertEquals(0f, state.cold)
    }

    @Test
    fun ccMidwayTurnsTheColdRoundWithoutAJump() {
        val state = ColdBreathState()
        state.toggleCaptions()
        state.run(.6f)
        val midway = state.cold

        state.toggleCaptions()
        var last = midway
        var most = 0f
        repeat(360) {
            state.step(Frame)
            most = maxOf(most, abs(state.cold - last))
            last = state.cold
        }

        assertTrue(midway > .2f && midway < .9f, "$midway")
        assertTrue(most < .03f, "$most")
        assertEquals(0f, state.cold)
        assertFalse(state.captionsOn)
    }

    @Test
    fun turningCaptionsHushesColdThenWarm() {
        val state = ColdBreathState()
        val heard = Heard(state)

        state.toggleCaptions()
        state.run(3f)
        state.toggleCaptions()
        state.run(3f)

        assertEquals(listOf(ColdBreathSound.Cooling, ColdBreathSound.Warming), heard.sounds)
    }

    @Test
    fun aTapPlaysAndPausesUnlessItTookOverFromTheTour() {
        val state = ColdBreathState()
        fun tap(mute: Boolean = false, aside: Float = 0f) {
            state.pointerDown(200f, 100f, id = 1, millis = 0, fullPull = Pull, mute = mute)
            state.pointerUp(200f + aside, id = 1, millis = 50)
        }

        tap(mute = true)
        assertFalse(state.playing)
        tap(aside = 20f)
        assertFalse(state.playing)
        tap()
        assertTrue(state.playing)
        tap()
        assertFalse(state.playing)
    }

    @Test
    fun aPullWhilePausedCoolsTheSceneAndShowsTheFirstLine() {
        val state = ColdBreathState()
        val heard = Heard(state)
        val finger = Finger(state)

        finger.pullTo(1f)
        state.run(1f)
        finger.lift(after = 500)
        state.run(3f)

        assertEquals(1f, state.cold)
        assertEquals(3.44f, state.position, .001f)
        assertEquals(listOf<ColdBreathSound>(ColdBreathSound.Cooling), heard.sounds)
        assertEquals(0, heard.puffs)
        val film = ColdBreathFilm(411f, 385f) { text, size -> text.length * size * .52f }
        val pose = WordPose()
        for (word in ColdBreathScript.lines[0].words) {
            assertTrue(film.poseOf(word, state.position, pose), word.text)
        }
    }

    @Test
    fun aSeekMovesTheFilmAndClearsTheAir() {
        val state = ColdBreathState()
        val heard = Heard(state)

        state.seek(12f)
        assertEquals(12f, state.position)
        state.scrubStart(0f)
        state.scrubTo(2f)
        state.run(.5f)
        state.scrubEnd()

        assertEquals(ColdBreathScript.duration - .05f, state.position, .001f)
        assertEquals(3, heard.seeks)
        assertEquals(0, heard.sounds.size)
    }

    @Test
    fun aPlayingFilmGoesRoundAtItsEnd() {
        val state = ColdBreathState(position = ColdBreathScript.duration - .1f)
        state.togglePlay()

        state.run(1f)

        assertTrue(state.position < 1f, "${state.position}")
        assertTrue(state.playing)
    }

    @Test
    fun withMotionReducedCcLandsAtOnceAndNoBreathIsAsked() {
        val state = ColdBreathState()
        state.reducedMotion = true
        val heard = Heard(state)

        state.toggleCaptions()
        assertEquals(1f, state.cold)
        state.togglePlay()
        state.run(5f)

        assertEquals(0, heard.puffs)
        assertEquals(0f, state.figures.nod[0])
        assertEquals(0f, state.figures.nod[1])
        assertTrue(heard.murmurs.isNotEmpty())
    }

    @Test
    fun aWholeLoopMurmursEachSyllableOnceInItsVoiceAndOnTime() {
        val state = ColdBreathState(position = 0f)
        val heard = Heard(state)
        state.togglePlay()

        var last = 0f
        var frames = 0
        while (state.position >= last && frames < 60 * 45) {
            last = state.position
            state.step(Frame)
            frames++
        }

        assertEquals(ColdBreathScript.syllables, heard.murmurs.map { it.first })
        for ((syllable, at) in heard.murmurs) {
            assertTrue(at - syllable.start in 0f..Frame, "${syllable.start} heard at $at")
        }
        assertTrue(heard.puffs > ColdBreathScript.syllables.size)
    }

    @Test
    fun aPausedFilmMurmursNothingAlsoAfterASeek() {
        val state = ColdBreathState(position = 0f)
        val heard = Heard(state)
        state.togglePlay()
        state.run(1.2f)
        state.togglePlay()
        val before = heard.murmurs.size

        state.run(1f)
        state.seek(10f)
        state.run(1f)

        assertTrue(before > 0)
        assertEquals(before, heard.murmurs.size)
        assertTrue(state.settled)
    }

    @Test
    fun leavingTheFilmPausesItAndLetsGoOfTheFinger() {
        val state = ColdBreathState()
        state.togglePlay()
        val finger = Finger(state)
        finger.pullTo(.8f)
        state.run(.5f)

        state.rest()
        state.run(6f)

        assertFalse(state.playing)
        assertEquals(1f, state.cold)
        assertTrue(state.settled)
    }

    @Test
    fun leavingTheFilmMidPullSettlesItWithoutAHush() {
        val state = ColdBreathState()
        val heard = Heard(state)
        Finger(state).pullTo(.8f)
        state.run(.5f)

        state.rest()

        assertTrue(state.captionsOn)
        assertEquals(0, heard.sounds.size)
        state.toggleCaptions()
        assertEquals(listOf<ColdBreathSound>(ColdBreathSound.Warming), heard.sounds)
    }

    @Test
    fun aResetGoesBackToHowTheFilmOpened() {
        val state = ColdBreathState()
        val heard = Heard(state)
        state.toggleCaptions()
        state.togglePlay()
        state.run(3f)

        state.reset()
        state.run(1f)

        assertEquals(3.44f, state.position, .001f)
        assertEquals(0f, state.cold)
        assertFalse(state.playing)
        assertFalse(state.captionsOn)
        assertTrue(state.settled)
        assertEquals(1, heard.seeks)
    }
}
