package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Frame = 1f / 60f

class KnittedRoomStateTest {
    private val sounds = mutableListOf<KnitSound>()
    private val stage = knitLayout(411f, 891f)
    private val state = KnittedRoomState(onSound = { sounds += it }).apply { arrange(stage) }

    private fun run(seconds: Float) {
        var left = seconds
        while (left > 1e-4f) {
            state.step(minOf(left, Frame))
            left -= Frame
        }
    }

    private fun centre(target: KnitTarget): Pair<Float, Float> {
        val rect = stage.target(target)
        return rect.left + rect.width / 2 to rect.top + rect.height / 2
    }

    private fun tap(target: KnitTarget) {
        val (x, y) = centre(target)
        state.press(x, y)
        run(.1f)
        state.release(x, y)
    }

    private fun thumbX(lamps: Float) = (stage.thumbColumn(lamps) + .5f) * stage.stitchWidth

    @Test
    fun aRoomNobodyTouchesIsAtRest() {
        assertTrue(state.idle)
        run(1f)
        assertTrue(state.idle)
    }

    @Test
    fun itComesToRestAfterAChange() {
        tap(KnitTarget.Night)
        assertFalse(state.idle)
        run(12f)
        assertTrue(state.idle)
        val drawn = state.frame
        run(1f)
        assertEquals(drawn, state.frame)
    }

    @Test
    fun fiveSparseMovesDragTheSliderThereAndBack() {
        val y = centre(KnitTarget.Lamps).second
        val from = thumbX(.35f)
        val to = thumbX(.8f)
        val before = checkNotNull(state.stitches).target.copyOf()

        state.press(from, y)
        for (move in 1..5) {
            run(.02f)
            state.move(from + (to - from) * move / 5, y)
        }
        run(Frame)
        assertEquals(80, state.reading.percent)
        for (move in 4 downTo 0) {
            run(.02f)
            state.move(from + (to - from) * move / 5, y)
        }
        state.release(from, y)
        run(8f)

        assertEquals(35, state.reading.percent)
        assertContentEquals(before, checkNotNull(state.stitches).shown)
        assertEquals(null, state.news)
    }

    @Test
    fun aDraggedFingerIsReadOnceInTheNextFrame() {
        val y = centre(KnitTarget.Lamps).second
        state.press(thumbX(.35f), y)
        val before = checkNotNull(state.stitches).target.copyOf()
        sounds.clear()

        for (lamps in listOf(.9f, .2f, .7f)) state.move(thumbX(lamps), y)

        assertEquals(35, state.reading.percent)
        assertContentEquals(before, checkNotNull(state.stitches).target)
        run(Frame)
        assertEquals(70, state.reading.percent)
        assertEquals(listOf(KnitSound.Needles), sounds)
    }

    @Test
    fun aScenesNewsIsNotKeptOnceSomethingElseChanges() {
        tap(KnitTarget.Night)
        tap(KnitTarget.Raise)

        assertEquals(null, state.news)
    }

    @Test
    fun aPressOnTheTrackMovesTheThumbThere() {
        val y = centre(KnitTarget.Lamps).second
        state.press(thumbX(.9f), y)
        assertEquals(90, state.reading.percent)
    }

    @Test
    fun aTapFlipsASwitchAndADragFlipsItBack() {
        tap(KnitTarget.Fireplace)
        assertTrue(state.reading.fireplace)
        assertEquals(null, state.news)
        run(3f)

        val (x, y) = centre(KnitTarget.Fireplace)
        state.press(x, y)
        for (move in 1..5) state.move(x - move * 10f, y)
        state.release(x - 50f, y)

        assertFalse(state.reading.fireplace)
    }

    @Test
    fun aCancelledSwitchGoesBackToWhereItBegan() {
        val (x, y) = centre(KnitTarget.Music)
        state.press(x, y)
        state.move(x - 60f, y)
        run(Frame)
        assertFalse(state.reading.music)

        state.cancel()

        assertTrue(state.reading.music)
    }

    @Test
    fun aCancelledSwitchDragThatEndsAsItBeganIsSilent() {
        for (reach in listOf(12f, 60f)) {
            val (x, y) = centre(KnitTarget.Music)
            state.press(x, y)
            state.move(x - reach, y)
            run(Frame)
            val said = state.news
            sounds.clear()

            state.cancel()

            assertEquals(emptyList(), sounds, "dragged $reach")
            assertEquals(said.takeIf { reach < 30f }, state.news, "dragged $reach")
            run(3f)
        }
    }

    @Test
    fun aCancelledSliderKeepsItsValueAndACancelledPressDoesNothing() {
        val y = centre(KnitTarget.Lamps).second
        state.press(thumbX(.35f), y)
        state.move(thumbX(.6f), y)
        state.cancel()
        assertEquals(60, state.reading.percent)

        val (x, plusY) = centre(KnitTarget.Raise)
        state.press(x, plusY)
        state.cancel()
        assertEquals(68, state.reading.degrees)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        val (x, y) = centre(KnitTarget.Raise)
        assertTrue(state.press(x, y, pointer = 1))
        val (nightX, nightY) = centre(KnitTarget.Night)

        assertFalse(state.press(nightX, nightY, pointer = 2))
        state.move(0f, 0f, pointer = 2)
        state.release(nightX, nightY, pointer = 2)
        state.cancel(pointer = 2)
        state.release(x, y, pointer = 1)

        assertEquals(69, state.reading.degrees)
        assertEquals(KnitScene.Day, state.scene)
    }

    @Test
    fun aFingerThatSlidesOffAButtonPressesNothing() {
        val (x, y) = centre(KnitTarget.Night)
        state.press(x, y)
        state.move(x - 35f, y)
        state.release(x - 35f, y)
        assertEquals(KnitScene.Day, state.scene)

        val plus = stage.target(KnitTarget.Raise)
        state.press(plus.left + plus.width / 2, plus.top + 1f)
        state.release(plus.left + plus.width / 2, plus.top - 13f)
        assertEquals(68, state.reading.degrees)
    }

    @Test
    fun holdingPlusRepeatsAndStopsAtTheLimitWithoutASound() {
        val (x, y) = centre(KnitTarget.Raise)
        state.press(x, y)
        run(.45f)
        assertEquals(68, state.reading.degrees)
        run(.05f)
        assertEquals(69, state.reading.degrees)
        run(.3f)
        assertEquals(70, state.reading.degrees)
        run(6f)
        assertEquals(80, state.reading.degrees)
        sounds.clear()
        run(2f)
        assertEquals(emptyList(), sounds)

        state.release(x, y)

        assertEquals(80, state.reading.degrees)
    }

    @Test
    fun holdingStopsOnceTheFingerHasMoved() {
        val (x, y) = centre(KnitTarget.Lower)
        state.press(x, y)
        run(.5f)
        assertEquals(67, state.reading.degrees)
        state.move(x + 10f, y)
        run(2f)
        state.release(x + 10f, y)

        assertEquals(67, state.reading.degrees)
    }

    @Test
    fun eachSceneKeepsItsOwnSettings() {
        tap(KnitTarget.Raise)
        tap(KnitTarget.Evening)
        assertEquals(RoomReading(71, 60, music = true, fireplace = true), state.reading)
        tap(KnitTarget.Night)
        assertEquals(RoomReading(64, 10, music = false, fireplace = false), state.reading)
        assertEquals(KnitNews(KnitScene.Night, 64, 10), state.news)
        tap(KnitTarget.Day)
        assertEquals(RoomReading(69, 35, music = true, fireplace = false), state.reading)
    }

    @Test
    fun aPressAndAChangeAreHeard() {
        tap(KnitTarget.Raise)
        assertEquals(listOf(KnitSound.Press, KnitSound.Needles), sounds)
        run(2f)
        sounds.clear()
        tap(KnitTarget.Night)
        assertEquals(listOf(KnitSound.Press, KnitSound.Wave), sounds)
    }

    @Test
    fun aResetKnitsTheRoomBackToHowItOpens() {
        val opening = state.reading
        tap(KnitTarget.Night)
        tap(KnitTarget.Raise)
        tap(KnitTarget.Music)
        run(8f)
        val (x, y) = centre(KnitTarget.Lower)
        state.press(x, y, 3)

        state.reset()

        assertEquals(KnitScene.Day, state.scene)
        assertEquals(opening, state.reading)
        assertNull(state.news)
        assertTrue(state.press(x, y, 4), "the press was let go")
        state.cancel(4)
        run(8f)
        assertTrue(state.idle)
        state.choose(KnitScene.Night)
        assertEquals(64, state.reading.degrees, "Night's own heating is back too")
    }

    @Test
    fun aNewSizeEndsThePressAndKeepsTheSettings() {
        tap(KnitTarget.Raise)
        val (x, y) = centre(KnitTarget.Music)
        state.press(x, y)
        state.move(x - 60f, y)

        val wide = knitLayout(891f, 371f)
        state.arrange(wide)
        state.release(x, y)
        run(3f)

        assertEquals(69, state.reading.degrees)
        assertTrue(state.reading.music)
        assertEquals(wide.columns * wide.rows, checkNotNull(state.stitches).target.size)
        assertTrue(state.idle)
    }

    @Test
    fun theSpringsLandOnWhatWasChosen() {
        tap(KnitTarget.Night)
        run(.2f)
        assertTrue(state.patchPosition > 0f && state.patchPosition < 2f)
        run(3f)
        assertEquals(2f, state.patchPosition)
        assertEquals(.1f, state.thumbPosition)
        assertEquals(0f, state.knobPosition(0))
    }

    @Test
    fun theLightLeansWithADragAndComesBack() {
        val card = stage.cards[0]
        val x = (card.column + 2) * stage.stitchWidth
        val y = (card.row + 5) * stage.stitchHeight
        state.press(x, y)
        state.move(x + 200f, y)
        run(1f)
        assertTrue(state.lightShiftX > .1f && state.lightShiftX <= .34f)
        state.release(x + 200f, y)
        run(3f)
        assertTrue(state.lightShiftX < .002f)
    }
}
