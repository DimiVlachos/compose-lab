package dev.dimvlachos.lab.core.presentation.components.puffernylon

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Frame = 1f / 60f

class PufferPlayerStateTest {
    private val pattern = pufferPattern(411f, 891f)
    private val sounds = mutableListOf<PufferSound>()
    private val state = PufferPlayerState().also { it.sound = sounds::add }

    private fun run(seconds: Float): Boolean {
        var moving = false
        repeat(max(1, (seconds / Frame).roundToInt())) { moving = state.advance(Frame, pattern) }
        return moving
    }

    private fun x(control: PufferControl) = pattern.bounds(control).center.x

    private fun y(control: PufferControl) = pattern.bounds(control).center.y

    private fun down(control: PufferControl, pointer: Long = 1) =
        state.down(pointer, x(control), y(control), pattern)

    private fun up(control: PufferControl, pointer: Long = 1) =
        state.up(pointer, x(control), y(control), pattern)

    private fun tap(control: PufferControl) {
        down(control)
        run(.06f)
        up(control)
    }

    private fun volumeAt(chambers: Float) =
        pattern.coverWidth + pattern.sideWidth + pattern.volumeStep * chambers

    private val volumeY
        get() = y(PufferControl.Volume)

    private fun pressure(chamber: Int) = state.air.pressure[chamber]

    @Test
    fun opensPausedAtOneElevenAtHalfVolume() {
        assertFalse(state.playing)
        assertEquals(71f, state.position)
        assertEquals(222, state.length)
        assertEquals(.5f, state.volume)
        assertEquals(0, state.song)
        assertFalse(state.liked)
        assertNull(state.news)
        assertFalse(run(1f), "nothing moves while it is paused and untouched")
        assertEquals(71f, state.position)
    }

    @Test
    fun aTapPlaysAndTheIconBecomesTwoBars() {
        tap(PufferControl.Play)
        assertTrue(state.playing)
        assertEquals(PufferNews.Playing(0), state.news)
        assertEquals(listOf(PufferSound.Press, PufferSound.Refill, PufferSound.Rustle), sounds)
        run(.75f)
        assertEquals(1f, state.iconAt, .001f)
        run(2f)
        assertEquals(73.7f, state.position, .1f)
    }

    @Test
    fun aTapMidwayTurnsTheIconBack() {
        tap(PufferControl.Play)
        run(.3f)
        down(PufferControl.Play)
        run(.06f)
        val mid = state.iconAt
        up(PufferControl.Play)
        run(.04f)
        assertTrue(mid > .1f && mid < 1f, "$mid")
        assertTrue(state.iconAt < mid)
        assertFalse(state.playing)
        assertEquals(PufferNews.Paused, state.news)
        run(1.2f)
        assertEquals(0f, state.iconAt)
    }

    @Test
    fun aDragFillsTheVolumeRowAndEmptiesIt() {
        state.down(1, volumeAt(4f), volumeY, pattern)
        for (i in 1..5) {
            run(.016f)
            state.move(1, volumeAt(4f + .8f * i), volumeY, pattern)
        }
        run(.9f)
        assertEquals(1f, state.volume, .001f)
        assertTrue(pressure(PufferChamberId.Volume + 7) > .8f)
        for (i in 1..5) {
            run(.016f)
            state.move(1, volumeAt(8f - 1.2f * i), volumeY, pattern)
        }
        run(.9f)
        state.up(1, volumeAt(2f), volumeY, pattern)
        assertEquals(.25f, state.volume, .01f)
        assertTrue(pressure(PufferChamberId.Volume + 7) < .25f)
        assertTrue(pressure(PufferChamberId.Volume) > .9f)
        assertEquals(PufferNews.Volume(25), state.news)
    }

    @Test
    fun theSongPositionFollowsTheFingerAtOnce() {
        state.down(1, 150f, pattern.seekY, pattern)
        state.move(1, pattern.seekStart, pattern.seekY, pattern)
        assertEquals(0f, state.position)
        state.move(1, pattern.width, pattern.seekY, pattern)
        assertEquals(221f, state.position)
        state.move(1, pattern.seekStart, pattern.seekY, pattern)
        state.up(1, pattern.seekStart, pattern.seekY, pattern)
        assertEquals(PufferNews.Position(0), state.news)
    }

    @Test
    fun theSongStandsStillUnderTheFingerOnTheLine() {
        tap(PufferControl.Play)
        state.down(1, 150f, pattern.seekY, pattern)
        val at = state.position
        run(2f)
        assertEquals(at, state.position)
    }

    @Test
    fun aSkipChangesTheSongAndPreviousGoesBack() {
        tap(PufferControl.Next)
        assertEquals(1, state.song)
        assertEquals(251, state.length)
        assertEquals(PufferNews.Song(1), state.news)
        assertTrue(PufferSound.Wave in sounds)
        run(1.6f)
        assertEquals(0f, state.position)
        tap(PufferControl.Previous)
        assertEquals(0, state.song)
        assertEquals(PufferNews.Song(0), state.news)
    }

    @Test
    fun previousAfterFourSecondsGoesBackToTheStart() {
        tap(PufferControl.Previous)
        assertEquals(0, state.song)
        assertEquals(PufferNews.BackToStart, state.news)
        run(1.5f)
        assertEquals(0f, state.position)
        tap(PufferControl.Previous)
        assertEquals(2, state.song)
    }

    @Test
    fun theDownHasRefilledAfterwards() {
        tap(PufferControl.Play)
        tap(PufferControl.Play)
        tap(PufferControl.Next)
        tap(PufferControl.Previous)
        assertFalse(run(6f))
        assertTrue(state.fingers.settled)
        assertEquals(1f, pressure(PufferChamberId.Play), .03f)
        assertEquals(state.nameAt.roundToInt().toFloat(), state.nameAt)
    }

    @Test
    fun twoQuickSkipsSlideTheNamesWithoutAJump() {
        var last = state.nameAt
        var step = 0f
        var now = 0f
        tap(PufferControl.Next)
        repeat(120) { i ->
            if (i == 12) tap(PufferControl.Next)
            state.advance(Frame, pattern)
            now = state.nameAt
            if (i != 12) step = max(step, abs(now - last))
            assertTrue(now >= last - .0001f, "the strip never turns back")
            last = now
        }
        assertEquals(2f, now, .001f)
        assertEquals(2, state.song)
        assertTrue(step < .14f, "largest step $step")
    }

    @Test
    fun aSecondSkipKeepsTheStripsSpeed() {
        tap(PufferControl.Next)
        run(.2f)
        val one = state.nameAt
        state.advance(Frame, pattern)
        val two = state.nameAt
        state.activate(PufferControl.Next, pattern)
        state.advance(Frame, pattern)
        val three = state.nameAt
        assertTrue(three - two >= (two - one) * .9f, "${two - one} then ${three - two}")
    }

    @Test
    fun aSkipAndStraightBackReturnsTheSameName() {
        tap(PufferControl.Next)
        run(.2f)
        tap(PufferControl.Previous)
        run(2f)
        assertEquals(0, state.song)
        assertEquals(0f, state.nameAt, .001f)
    }

    @Test
    fun eachSongKeepsItsOwnLike() {
        tap(PufferControl.Like)
        assertTrue(state.liked)
        assertEquals(PufferNews.Liked, state.news)
        tap(PufferControl.Next)
        assertFalse(state.liked)
        run(1f)
        tap(PufferControl.Previous)
        assertTrue(state.liked)
        tap(PufferControl.Like)
        assertFalse(state.liked)
        assertEquals(PufferNews.LikeRemoved, state.news)
        run(1f)
        assertEquals(0f, state.heart, .01f)
    }

    @Test
    fun theSongEndsByItselfAndTheNextStarts() {
        tap(PufferControl.Play)
        run(150f)
        assertEquals(0, state.song)
        run(1.5f)
        assertEquals(1, state.song)
        assertTrue(state.playing)
        assertEquals(PufferNews.Song(1), state.news)
    }

    @Test
    fun aCancelledPressDoesNothingAndVolumeKeepsItsValue() {
        down(PufferControl.Play)
        run(.2f)
        state.cancel()
        assertFalse(state.playing)
        assertFalse(state.held)
        assertEquals(PufferSound.Refill, sounds.last())
        state.down(1, volumeAt(6f), volumeY, pattern)
        state.cancel()
        assertEquals(.75f, state.volume, .001f)
        assertFalse(run(6f))
        assertTrue(state.fingers.settled)
    }

    @Test
    fun aFingerThatSlidesOffPressesNothing() {
        down(PufferControl.Play)
        state.move(1, x(PufferControl.Next), y(PufferControl.Next), pattern)
        up(PufferControl.Next)
        assertFalse(state.playing)
        assertEquals(0, state.song)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        assertTrue(down(PufferControl.Play, pointer = 1))
        assertFalse(down(PufferControl.Next, pointer = 2))
        up(PufferControl.Next, pointer = 2)
        assertEquals(0, state.song)
        state.move(2, volumeAt(8f), volumeY, pattern)
        assertTrue(state.held)
        up(PufferControl.Play, pointer = 1)
        assertTrue(state.playing)
    }

    @Test
    fun aPressOnTheCoverDentsItAndDoesNothing() {
        assertTrue(state.down(1, 100f, 200f, pattern))
        run(.3f)
        assertTrue(state.fingers.press.any { it > .9f })
        state.up(1, 100f, 200f, pattern)
        assertNull(state.news)
    }

    @Test
    fun theVolumeButtonsStepByAnEighth() {
        tap(PufferControl.VolumeUp)
        assertEquals(.625f, state.volume)
        assertEquals(PufferNews.Volume(63), state.news)
        repeat(8) { tap(PufferControl.VolumeDown) }
        assertEquals(0f, state.volume)
    }

    @Test
    fun aScreenReaderPressDentsTheChamberAndActs() {
        state.activate(PufferControl.Next, pattern)
        assertEquals(1, state.song)
        assertTrue(state.fingers.down.any { it })
        run(.2f)
        assertFalse(state.fingers.down.any { it })
        assertFalse(state.held)
        assertTrue(PufferSound.Refill !in sounds)
    }

    @Test
    fun keysAndSlidersSetVolumeAndPosition() {
        state.turnVolume(.8125f)
        assertEquals(.8125f, state.volume)
        assertEquals(PufferNews.Volume(81), state.news)
        state.turnVolume(3f)
        assertEquals(1f, state.volume)
        state.seekTo(500f)
        assertEquals(221f, state.position)
        state.seekTo(-5f)
        assertEquals(0f, state.position)
    }

    @Test
    fun reducedMotionChangesIconNameAndColoursInPlace() {
        state.reducedMotion = true
        tap(PufferControl.Play)
        assertEquals(1f, state.iconAt)
        tap(PufferControl.Next)
        assertEquals(1f, state.nameAt)
        assertEquals(1f, state.air.share(PufferChamberId.Sky, 1))
    }

    @Test
    fun itReportsIdleOnlyOnceEverythingHasComeToRest() {
        tap(PufferControl.Play)
        assertTrue(run(5f), "a playing song keeps it awake")
        tap(PufferControl.Play)
        assertTrue(run(.5f))
        assertFalse(run(8f))
    }

    @Test
    fun resetTurnsItBackToHowItOpens() {
        tap(PufferControl.Like)
        tap(PufferControl.Play)
        tap(PufferControl.Next)
        run(2f)
        state.turnVolume(1f)
        down(PufferControl.Previous)
        sounds.clear()

        state.reset()

        assertFalse(state.held)
        assertFalse(state.playing)
        assertEquals(0, state.song)
        assertEquals(71f, state.position)
        assertEquals(.5f, state.volume)
        assertNull(state.news)
        assertEquals(emptyList(), sounds)
        run(8f)
        assertFalse(state.liked)
        assertEquals(0f, state.iconAt)
        assertEquals(0f, state.nameAt % 3f)
        assertEquals(1f, state.air.share(PufferChamberId.Sky, 0))
        assertFalse(run(.1f))
    }

    @Test
    fun whatReachesItFromOutsideStirsIt() {
        fun stirs(what: String, act: () -> Unit) {
            val before = state.stirred
            act()
            assertTrue(state.stirred > before, what)
        }
        stirs("down") { down(PufferControl.Play) }
        stirs("move") { state.move(1, 10f, 10f, pattern) }
        stirs("up") { up(PufferControl.Play) }
        down(PufferControl.Play)
        stirs("cancel") { state.cancel() }
        stirs("activate") { state.activate(PufferControl.Like, pattern) }
        stirs("volume") { state.turnVolume(1f) }
        stirs("seek") { state.seekTo(3f) }
        stirs("reset") { state.reset() }

        val still = state.stirred
        state.move(9, 10f, 10f, pattern)
        state.up(9, 10f, 10f, pattern)
        state.cancel()
        run(1f)
        assertEquals(still, state.stirred)
    }

    @Test
    fun theThreadGlidesBackToAPosition() {
        tap(PufferControl.Play)
        run(3f)
        tap(PufferControl.Play)
        val from = state.position
        val before = state.stirred
        state.glideBack(71f)
        assertTrue(state.stirred > before)
        assertEquals(from, state.position)
        assertTrue(run(.1f))
        assertTrue(state.position > 71f && state.position < from, "${state.position}")
        run(2f)
        assertEquals(71f, state.position)
    }

    @Test
    fun itNamesTheControlAFingerHolds() {
        assertNull(state.holding)
        down(PufferControl.Next)
        assertEquals(PufferControl.Next, state.holding)
        up(PufferControl.Next)
        assertNull(state.holding)
    }

    @Test
    fun theTimeIsToldInStepsWhileASongPlaysAndAtOnceWhenItIsMoved() {
        assertEquals(71, state.toldSecond)
        tap(PufferControl.Play)
        run(14f)
        assertEquals(71, state.toldSecond)
        run(1.2f)
        assertEquals(86, state.toldSecond)
        run(5f)
        state.seekTo(100f)
        assertEquals(100, state.toldSecond)
        run(6f)
        assertEquals(100, state.toldSecond)
        tap(PufferControl.Play)
        assertEquals(state.position.toInt(), state.toldSecond)
        assertTrue(state.toldSecond in 105..107)

        tap(PufferControl.Play)
        run(5f)
        tap(PufferControl.Next)
        assertEquals(0, state.toldSecond, "a new song, though its thread still glides back")
        run(10f)
        assertEquals(0, state.toldSecond)
        down(PufferControl.Seek)
        assertEquals(state.position.toInt(), state.toldSecond)
        state.cancel()
        state.reset()
        assertEquals(71, state.toldSecond)
    }
}
