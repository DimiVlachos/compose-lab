package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val W = 316f
private const val H = 360f
private const val STEP = 1f / 120f

private class FakePage : CharcoalRubbingPage {
    var dabs = 0
    var dark = emptyList<Int>()
    var taken: List<Int>? = null
    var edited = emptyList<Int>()
    var landed = false
    var cleans = 0
    var frozen: List<Int>? = null

    override fun dab(x: Float, y: Float, directionX: Float, directionY: Float, press: Float) {
        dabs++
    }

    override fun darkLines(): List<Int> = dark

    override fun clean() {
        cleans++
        dark = emptyList()
    }

    override fun freeze(offFlat: Boolean, taken: List<Int>) {
        frozen = taken.takeIf { offFlat }
    }

    override fun take(lines: List<Int>): FloatArray {
        taken = lines
        return leaves(lines)
    }

    override fun land() {
        landed = true
    }

    override fun unland(): CharcoalRubbingReturn {
        landed = false
        val back = taken.orEmpty() - edited.toSet()
        dark = back
        return CharcoalRubbingReturn(back, leaves(back), edited.size, edited)
    }

    override fun drop() {
        taken = null
    }

    override fun hasText(): Boolean = landed || edited.isNotEmpty()

    override fun reset() {
        taken = null
        landed = false
        clean()
    }

    private fun leaves(lines: List<Int>) = FloatArray(lines.size * 3) { .03f + it * .02f }
}

private class Sheet(reducedMotion: Boolean = false) {
    val page = FakePage()
    val heard = mutableListOf<RubbingEvent>()
    val state = CharcoalRubbingState(lineCount = 4, page = page)
    var time = 0L

    init {
        state.reducedMotion = reducedMotion
        state.onEvent = { heard += it }
        state.layout(W, H, List(4) { Rect(60f, 80f + it * 60f, 250f, 120f + it * 60f) })
    }

    fun run(seconds: Float) {
        repeat((seconds / STEP).toInt()) { state.advance(STEP) }
    }

    fun pull(from: Float, to: Float, x: Float = W / 2) {
        assertTrue(state.press(x, from, 1, time))
        for (i in 1..20) {
            time += 16
            state.drag(x, from + (to - from) * i / 20, 1, time)
        }
        time += 200
        state.release(1, time)
    }

    fun drape() {
        state.drape()
        run(4f)
        assertEquals(RubbingMode.Draped, state.mode)
    }

    fun read(vararg lines: Int) {
        page.dark = lines.toList()
        state.press(40f, 40f, 9, time)
        state.drag(80f, 40f, 9, time + 16)
        state.release(9, time + 32)
        run(1f)
    }

    fun lift() {
        state.lift()
        run(5f)
    }
}

class CharcoalRubbingStateTest {
    @Test
    fun theCharcoalIsFrozenOffTheFlatAndLetGoWhenItLiesFlatAgain() {
        val s = Sheet()
        s.drape()
        s.read(0)
        assertNull(s.page.frozen)
        s.lift()
        assertEquals(listOf(0), s.page.frozen)
        s.state.drape()
        s.run(5f)
        assertNull(s.page.frozen)
        s.state.putAway()
        s.run(.2f)
        assertEquals(emptyList(), s.page.frozen)
    }

    @Test
    fun theFingerTravelsTheSheetsHeightDownAndTheCornerMostlyUp() {
        val s = Sheet()
        s.state.press(W / 2, 8f, 1, 0)
        s.state.drag(W / 2, 8f + H / 4, 1, 16)
        assertEquals(.25f, s.state.u, 1e-4f)

        val corner = Sheet()
        corner.drape()
        val x = W - 60f
        val y = H - 24f
        corner.state.press(x, y, 1, 0)
        corner.state.drag(x - 100f, y, 1, 16)
        assertEquals(100f * .42f / (H * .92f), corner.state.p, 1e-4f)
        corner.state.drag(x, y - 100f, 1, 32)
        assertEquals(100f * .88f / (H * .92f), corner.state.p, 1e-4f)
    }

    @Test
    fun aShortPullRollsBackAndALongerOneLaysTheSheet() {
        val short = Sheet()
        short.pull(from = 8f, to = 8f + H * .2f)
        short.run(4f)
        assertEquals(RubbingMode.Idle, short.state.mode)
        assertEquals(0f, short.state.u)

        val long = Sheet()
        long.pull(from = 8f, to = 8f + H * .6f)
        long.run(4f)
        assertEquals(RubbingMode.Draped, long.state.mode)
        assertEquals(1f, long.state.u)
    }

    @Test
    fun theSpringMovesInSmallStepsAndNeverOvershoots() {
        val s = Sheet()
        fun watch(value: () -> Float, target: Float) {
            var last = value()
            repeat(720) {
                s.state.advance(STEP)
                val now = value()
                assertTrue(abs(now - last) < .045f, "moved ${abs(now - last)} in one step")
                assertTrue(now in 0f..1f, "overshot to $now")
                last = now
            }
            assertEquals(target, last)
        }
        s.state.drape()
        watch({ s.state.u }, 1f)
        s.read(0)
        s.state.lift()
        watch({ s.state.p }, 1f)
        s.state.act()
        watch({ s.state.p }, 0f)
        s.state.putAway()
        watch({ s.state.u }, 0f)
    }

    @Test
    fun aFingerCatchesTheSheetMidwayWithoutAJump() {
        val s = Sheet()
        s.state.drape()
        s.run(.3f)
        val caught = s.state.u
        assertTrue(caught > .05f && caught < .95f, "midway at $caught")

        assertTrue(s.state.press(W / 2, H * caught, 1, 0))
        assertEquals(caught, s.state.u)
        s.run(.5f)
        assertEquals(caught, s.state.u)
        s.state.drag(W / 2, H * caught + H * .1f, 1, 16)
        assertEquals(caught + .1f, s.state.u, .001f)
        assertFalse(s.state.press(W / 2, 100f, 2, 20), "a second finger is ignored")
    }

    @Test
    fun aTapOnAMovingSheetLetsItCarryOn() {
        val s = Sheet()
        s.state.drape()
        s.run(.25f)
        val at = s.state.u
        s.state.press(W / 2, H * at, 1, 0)
        s.state.release(1, 40)
        s.run(4f)
        assertEquals(RubbingMode.Draped, s.state.mode)
    }

    @Test
    fun eachStateHasItsModeStatusAndAction() {
        val s = Sheet()
        fun expect(mode: RubbingMode, status: RubbingStatus, action: RubbingAction) {
            assertEquals(mode, s.state.mode)
            assertEquals(status, s.state.status)
            assertEquals(action, s.state.action)
        }
        expect(RubbingMode.Idle, RubbingStatus.Photo, RubbingAction.CopyText)
        assertFalse(s.state.canPutAway)

        s.state.act()
        assertEquals(RubbingMode.Idle, s.state.mode)
        s.run(.3f)
        assertEquals(RubbingMode.Moving, s.state.mode)
        s.run(4f)
        expect(RubbingMode.Draped, RubbingStatus.RubHint, RubbingAction.RubAll)
        assertTrue(s.state.canPutAway)

        s.state.act()
        expect(RubbingMode.Draped, RubbingStatus.Reading, RubbingAction.Rubbing)
        s.page.dark = listOf(0, 3)
        s.run(4.4f)
        expect(RubbingMode.Draped, RubbingStatus.LinesUp(2, 4), RubbingAction.Lift)
        assertTrue(s.page.dabs > 100)
        assertEquals(1, s.heard.count { it == RubbingEvent.AllRead })
        assertEquals(listOf(0, 3), s.heard.filterIsInstance<RubbingEvent.Read>().map { it.line })

        s.state.act()
        assertEquals(listOf(0, 3), s.page.taken)
        s.run(5f)
        expect(RubbingMode.Copied, RubbingStatus.Copied(2), RubbingAction.Undo)
        assertTrue(s.page.landed)
        assertTrue(s.state.landed)
        assertFalse(s.state.canPutAway)
        assertEquals(1, s.heard.count { it == RubbingEvent.Done })
        assertTrue(RubbingEvent.Copied(2) in s.heard)

        s.state.act()
        assertFalse(s.state.landed)
        assertTrue(RubbingEvent.WordsBack in s.heard)
        s.run(5f)
        expect(RubbingMode.Draped, RubbingStatus.LinesUp(2, 4), RubbingAction.Lift)

        s.read(0, 1, 2, 3)
        expect(RubbingMode.Draped, RubbingStatus.AllUp, RubbingAction.Lift)
    }

    @Test
    fun liftingWithNothingReadPutsTheSheetAwayAndCopiesNothing() {
        val s = Sheet()
        s.drape()
        s.lift()
        assertEquals(RubbingMode.Idle, s.state.mode)
        assertEquals(RubbingStatus.Photo, s.state.status)
        assertTrue(RubbingEvent.NothingCopied in s.heard)
        assertFalse(s.page.landed)
    }

    @Test
    fun anEditedLineStaysAndTheStatusSaysWhy() {
        val s = Sheet()
        s.drape()
        s.read(0, 3)
        s.lift()
        s.page.edited = listOf(3)
        s.state.act()
        s.run(5f)
        assertEquals(RubbingStatus.EditKept(1), s.state.status)
        assertEquals(RubbingAction.Lift, s.state.action)
        assertTrue(RubbingEvent.EditKept(1) in s.heard)
        assertFalse(RubbingEvent.WordsBack in s.heard)
        assertFalse(s.state.isRead(3))
        assertTrue(s.state.isRead(0))

        s.page.edited = emptyList()
        s.lift()
        assertEquals(RubbingStatus.Copied(1), s.state.status)
    }

    @Test
    fun draggingThePhotoDownOnACopiedNoteUndoes() {
        val s = Sheet()
        s.drape()
        s.read(1)
        s.lift()
        s.pull(from = 8f, to = 8f + H * .7f)
        assertFalse(s.page.landed)
        s.run(5f)
        assertEquals(RubbingMode.Draped, s.state.mode)
        assertNull(s.page.taken)
    }

    @Test
    fun pullingTheCornerTakesTheReadLinesAndLettingGoEarlyPutsThemBack() {
        val s = Sheet()
        s.drape()
        s.read(2)
        assertTrue(s.state.press(W - 60f, H - 20f, 1, 0))
        assertEquals(listOf(2), s.page.taken)
        s.state.drag(W - 80f, H - 60f, 1, 300)
        assertTrue(s.state.p > 0f)
        s.state.release(1, 900)
        s.run(5f)
        assertEquals(RubbingMode.Draped, s.state.mode)
        assertNull(s.page.taken)
    }

    @Test
    fun putAwayFromDrapedAndFromMidPeel() {
        val draped = Sheet()
        draped.drape()
        draped.read(0)
        val cleans = draped.page.cleans
        draped.state.putAway()
        draped.run(5f)
        assertEquals(RubbingMode.Idle, draped.state.mode)
        assertEquals(cleans + 1, draped.page.cleans)
        assertFalse(draped.state.isRead(0))
        assertTrue(RubbingEvent.PutAway in draped.heard)

        val peeling = Sheet()
        peeling.drape()
        peeling.read(0)
        peeling.state.lift()
        peeling.run(.4f)
        assertTrue(peeling.state.p > 0f && peeling.state.p < 1f)
        peeling.state.putAway()
        peeling.run(8f)
        assertEquals(RubbingMode.Idle, peeling.state.mode)
        assertNull(peeling.page.taken)
        assertFalse(peeling.page.landed)
    }

    @Test
    fun backRollsThePaperUpWithTheGestureAndCancellingEasesItDown() {
        val s = Sheet()
        assertFalse(s.state.takesBack)
        s.drape()
        assertTrue(s.state.takesBack)

        s.state.backProgressed(.4f)
        assertEquals(.6f, s.state.u, .001f)
        s.state.backCancelled()
        s.run(5f)
        assertEquals(RubbingMode.Draped, s.state.mode)

        s.state.backProgressed(.5f)
        s.state.backCompleted()
        s.run(5f)
        assertEquals(RubbingMode.Idle, s.state.mode)
        assertFalse(s.state.takesBack)
    }

    @Test
    fun backIsNotTakenOnceTheWordsHaveLanded() {
        val s = Sheet()
        s.drape()
        s.read(0)
        s.lift()
        assertFalse(s.state.takesBack)
    }

    @Test
    fun aTourStoppedByATouchLetsItsDragSettle() {
        val s = Sheet()
        s.state.press(W / 2, 8f, -1, 0, scripted = true)
        s.state.drag(W / 2, 8f + H * .8f, -1, 16)
        s.state.endScripted()
        s.run(5f)
        assertEquals(RubbingMode.Draped, s.state.mode)
        assertTrue(s.state.press(W / 2, 100f, 1, 0))
    }

    @Test
    fun reducedMotionLandsEachMoveAtOnce() {
        val s = Sheet(reducedMotion = true)
        s.state.drape()
        assertEquals(1f, s.state.u)
        assertEquals(1f, s.state.curl)
        assertEquals(RubbingMode.Draped, s.state.mode)
        s.page.dark = listOf(0)
        s.state.rubAll()
        s.state.advance(STEP * 2)
        assertEquals(RubbingAction.Lift, s.state.action)
        s.state.lift()
        assertEquals(1f, s.state.p)
        assertEquals(RubbingMode.Copied, s.state.mode)
        s.state.act()
        assertEquals(0f, s.state.p)
        s.state.putAway()
        assertEquals(0f, s.state.u)
    }

    @Test
    fun eachLandingLetterTicksOnceAndNoFasterThanEveryFortyMillis() {
        val s = Sheet()
        s.drape()
        s.read(0, 1)
        var last = -1f
        var clock = 0f
        var ticks = 0
        s.state.onEvent = {
            if (it is RubbingEvent.Tick) {
                assertTrue(clock - last >= .039f, "ticks ${clock - last} s apart")
                last = clock
                ticks++
            }
        }
        s.state.lift()
        repeat(600) {
            clock += STEP
            s.state.advance(STEP)
        }
        assertTrue(ticks in 1..6, "$ticks ticks for 6 letters")
    }

    @Test
    fun itIsBusyOnlyWhileSomethingMoves() {
        val s = Sheet()
        assertFalse(s.state.busy)
        s.state.drape()
        assertTrue(s.state.busy)
        s.run(5f)
        assertFalse(s.state.busy)
        s.read(0)
        assertFalse(s.state.busy)
        s.lift()
        assertFalse(s.state.busy)
    }

    @Test
    fun resetForTheTourClearsTheSheet() {
        val s = Sheet()
        s.drape()
        s.read(0)
        s.lift()
        s.state.reset()
        assertEquals(RubbingMode.Idle, s.state.mode)
        assertEquals(RubbingStatus.Photo, s.state.status)
        assertFalse(s.state.isRead(0))
        assertFalse(s.state.landed)
        assertFalse(s.state.busy)
    }
}
