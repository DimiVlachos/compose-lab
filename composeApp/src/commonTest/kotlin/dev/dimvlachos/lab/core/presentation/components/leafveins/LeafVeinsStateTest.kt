package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Frame = 1f / 120f

private object Bands : LeafHits {
    override fun vein(x: Float, y: Float): Int =
        if (x in 0f..200f && y >= 0f && y < 600f) (y / 100f).toInt() else -1

    override fun onButton(x: Float, y: Float): Boolean = y > 700f
}

private val Tops = floatArrayOf(200f, 500f, 800f, 1100f, 1400f, 1700f)

private fun page() =
    LeafPage(
        height = 800f,
        maxScroll = 1500f,
        sectionTops = Tops,
        sectionBottoms = FloatArray(Tops.size) { Tops[it] + 280f },
        sectionLines = intArrayOf(10, 10, 10, 10, 10, 10),
    )

private class Stage(reducedMotion: Boolean = false, ready: Boolean = true) {
    val events = mutableListOf<LeafVeinsEvent>()
    val state =
        LeafVeinsState(reducedMotion).also {
            it.hits = Bands
            it.page = page()
            it.onEvent = { event -> events += event }
            it.ready = ready
        }

    fun run(seconds: Float) {
        repeat((seconds / Frame).toInt()) { state.step(Frame) }
    }

    fun rest() = run(6f)

    fun runUntil(p: Float) {
        while (state.p < p) state.step(Frame)
    }

    fun pinchDown(apart: Float) {
        state.down(1, Offset(100f, 300f - apart / 2))
        state.down(2, Offset(100f, 300f + apart / 2))
    }

    fun pinchTo(apart: Float) {
        state.move(1, Offset(100f, 300f - apart / 2))
        state.move(2, Offset(100f, 300f + apart / 2))
    }

    fun pinchUp() {
        state.up(1)
        state.up(2)
    }

    fun pinchHeld(p: Float) {
        val from = state.p
        val start = if (p >= from) 300f else 100f
        val apart = start / 2.7f.pow(p - from)
        pinchDown(start)
        pinchTo(if (p >= from) apart - 8f else apart + 8f)
        run(1f)
    }

    fun openLeaf() {
        state.toggle()
        rest()
        events.clear()
    }

    fun tap(at: Offset) {
        state.down(1, at)
        state.up(1)
    }
}

private fun assertNear(expected: Float, actual: Float, within: Float = .005f) =
    assertTrue(abs(expected - actual) <= within, "expected $expected, was $actual")

class LeafVeinsStateTest {
    @Test
    fun pinchingInAndOutGoesByTheRatioOfTheFingersDistance() {
        val stage = Stage()

        stage.pinchHeld(.5f)
        assertNear(.5f, stage.state.p)

        stage.pinchTo(300f / 2.7f - 8f)
        stage.run(1f)
        assertNear(1f, stage.state.p)
        stage.pinchUp()
        stage.rest()

        stage.pinchDown(100f)
        stage.pinchTo(270f + 8f)
        stage.run(1f)
        assertNear(0f, stage.state.p)
    }

    @Test
    fun thePinchStartsAfterTheSlopWhichIsTakenOff() {
        val stage = Stage()
        stage.pinchDown(300f)

        stage.pinchTo(292f)
        stage.run(.5f)
        assertEquals(0f, stage.state.p)

        stage.pinchTo(291.5f)
        stage.run(.5f)
        assertTrue(stage.state.p > 0f && stage.state.p < .005f, "was ${stage.state.p}")
    }

    @Test
    fun fingersStartingCloseStartWithoutAJump() {
        val stage = Stage()
        stage.pinchDown(30f)

        stage.pinchTo(21.5f)
        stage.run(1f)

        assertTrue(stage.state.p < .02f, "was ${stage.state.p}")
    }

    @Test
    fun lettingGoSlowlyOpensPastThreeTenthsAndClosesBelow() {
        for ((held, end) in listOf(.29f to 0f, .31f to 1f)) {
            val stage = Stage()
            stage.pinchHeld(held)
            stage.pinchUp()
            stage.rest()
            assertEquals(end, stage.state.p, "from the page at $held")
        }
        for ((held, end) in listOf(.71f to 0f, .73f to 1f)) {
            val stage = Stage()
            stage.openLeaf()
            stage.pinchHeld(held)
            stage.pinchUp()
            stage.rest()
            assertEquals(end, stage.state.p, "from the leaf at $held")
        }
    }

    @Test
    fun lettingGoWhileMovingCarriesPastTheThreshold() {
        val stage = Stage()
        stage.pinchDown(300f)
        stage.pinchTo(300f / 2.7f.pow(.25f) - 8f)
        stage.run(.08f)
        assertTrue(stage.state.p < .3f)

        stage.pinchUp()
        stage.rest()

        assertEquals(1f, stage.state.p)
    }

    @Test
    fun nothingJumpsWhileItSettlesEvenAfterAFastPinch() {
        val stage = Stage()
        stage.pinchDown(300f)
        stage.pinchTo(40f)
        stage.run(.03f)
        val released = stage.state.p
        stage.pinchUp()
        var largest = 0f
        repeat(600) {
            val before = stage.state.p
            stage.state.step(Frame)
            largest = max(largest, abs(stage.state.p - before))
        }

        assertTrue(released < .6f, "was $released")
        assertTrue(largest <= .02f, "a step of $largest")
        assertEquals(1f, stage.state.p)
    }

    @Test
    fun aFingerCatchesItMidwayAndItGoesOnFromThere() {
        val stage = Stage()
        stage.state.toggle()
        stage.run(.6f)
        val caught = stage.state.p
        assertTrue(caught > .05f && caught < .95f, "was $caught")

        stage.pinchDown(200f)
        stage.run(.5f)

        assertNear(caught, stage.state.p, .001f)
    }

    @Test
    fun aDragFromTheMiddleGoesOnFromTheSameValue() {
        val stage = Stage()
        stage.state.toggle()
        stage.run(.6f)
        stage.state.down(1, Offset(100f, 300f))
        val caught = stage.state.p

        stage.state.move(1, Offset(100f, 310f))
        stage.run(1f)

        assertNear(caught - 10f / 270f, stage.state.p)
    }

    @Test
    fun aSecondFingerEndsAScrollTheFirstLiftEndsThePinchAndAThirdIsIgnored() {
        val stage = Stage()
        assertFalse(stage.state.down(1, Offset(100f, 250f)))
        assertEquals(LeafGrip.None, stage.state.grip)

        assertTrue(stage.state.down(2, Offset(100f, 350f)))
        assertEquals(LeafGrip.Pinch, stage.state.grip)

        stage.state.down(3, Offset(150f, 300f))
        stage.state.move(3, Offset(150f, 30f))
        stage.run(.5f)
        assertEquals(0f, stage.state.p)

        stage.state.up(1)
        assertEquals(LeafGrip.None, stage.state.grip)
        assertTrue(stage.state.claims, "the finger left down stays claimed")
        stage.state.move(2, Offset(100f, 40f))
        stage.rest()
        assertEquals(0f, stage.state.p)

        stage.state.up(2)
        stage.state.up(3)
        assertFalse(stage.state.claims)
    }

    @Test
    fun twoFingersMovingTogetherDoNothing() {
        val stage = Stage()
        stage.pinchDown(200f)

        stage.state.move(1, Offset(100f, 100f))
        stage.state.move(2, Offset(100f, 300f))
        stage.run(.5f)
        stage.pinchUp()
        stage.rest()

        assertEquals(0f, stage.state.p)
        assertEquals(emptyList(), stage.events)
    }

    @Test
    fun theButtonOpensByTapAndByDraggingUpAndDown() {
        val stage = Stage()

        stage.tap(Offset(100f, 750f))
        stage.rest()
        assertEquals(1f, stage.state.p)

        stage.state.down(1, Offset(100f, 750f))
        stage.state.move(1, Offset(100f, 750f + 95f))
        stage.run(1f)
        assertNear(0f, stage.state.p)
        stage.state.up(1)
        stage.rest()

        stage.state.down(1, Offset(100f, 750f))
        stage.state.move(1, Offset(100f, 750f - 135f))
        stage.run(1f)
        assertNear(.5f, stage.state.p)
        stage.state.move(1, Offset(100f, 750f - 270f))
        stage.run(1f)
        stage.state.up(1)
        stage.rest()
        assertEquals(1f, stage.state.p)
    }

    @Test
    fun slidingDownVisitsEveryVeinAndOffTheLeafChoosesNone() {
        val stage = Stage()
        stage.openLeaf()

        stage.state.down(1, Offset(100f, 50f))
        assertEquals(0, stage.state.pointed)
        for (k in 1 until LeafSections) {
            stage.state.move(1, Offset(100f, k * 100f + 50f))
            assertEquals(k, stage.state.pointed)
        }
        assertEquals(List<LeafVeinsEvent>(LeafSections) { LeafVeinsEvent.Vein(it) }, stage.events)

        stage.state.move(1, Offset(400f, 550f))
        assertEquals(-1, stage.state.pointed)
        stage.state.up(1)
        stage.rest()

        assertEquals(1f, stage.state.p)
        assertEquals(-1, stage.state.chosen)
    }

    @Test
    fun aTapOnAVeinOpensTheArticleAtItsSection() {
        val stage = Stage()
        stage.openLeaf()

        stage.tap(Offset(100f, 350f))

        assertEquals(3, stage.state.chosen)
        assertEquals(Tops[3] - 64f, stage.state.scrollTarget)
        stage.rest()
        assertEquals(0f, stage.state.p)
        assertEquals(
            listOf(
                LeafVeinsEvent.Vein(3),
                LeafVeinsEvent.Opened(3),
                LeafVeinsEvent.Said(open = false, section = 3),
                LeafVeinsEvent.Landed,
            ),
            stage.events,
        )
        assertTrue(stage.state.sap.all { it == 0f })
    }

    @Test
    fun aSectionNearTheEndOpensAsFarAsThePageScrolls() {
        val stage = Stage()
        stage.openLeaf()

        stage.state.open(5)

        assertEquals(1500f, stage.state.scrollTarget)
    }

    @Test
    fun aTapBesideTheLeafGoesBackToWhereTheArticleWas() {
        val stage = Stage()
        stage.openLeaf()

        stage.tap(Offset(400f, 300f))
        stage.rest()

        assertEquals(0f, stage.state.p)
        assertNull(stage.state.scrollTarget)
        assertEquals(
            listOf<LeafVeinsEvent>(LeafVeinsEvent.Said(open = false, section = -1)),
            stage.events,
        )
    }

    @Test
    fun theSapRunsFromTheChosenVeinAsTheSectionOpens() {
        val stage = Stage()
        stage.openLeaf()

        stage.state.open(2)
        stage.run(.6f)

        assertTrue(stage.state.p > .53f)
        assertTrue(stage.state.sap[2] > .2f, "was ${stage.state.sap[2]}")
        assertEquals(0f, stage.state.sap[0])
    }

    @Test
    fun pinchingInWhileASectionOpensTurnsItBackIntoTheSkeleton() {
        val stage = Stage()
        stage.openLeaf()
        stage.state.open(2)
        stage.run(.6f)
        val caught = stage.state.p

        stage.pinchDown(300f)
        stage.run(.2f)
        assertNear(caught, stage.state.p, .001f)
        stage.pinchTo(60f)
        stage.run(.5f)
        stage.pinchUp()
        stage.rest()

        assertEquals(1f, stage.state.p)
        assertEquals(-1, stage.state.chosen)
        assertTrue(stage.state.sap.all { it == 0f })
        assertFalse(LeafVeinsEvent.Landed in stage.events)
    }

    @Test
    fun aCancelledPointerSettlesByItsOwnRuleAndChoosesNothing() {
        val pinched = Stage()
        pinched.pinchHeld(.6f)
        pinched.state.cancel(1)
        pinched.state.cancel(2)
        pinched.rest()
        assertEquals(1f, pinched.state.p)

        val slid = Stage()
        slid.openLeaf()
        slid.state.down(1, Offset(100f, 250f))
        slid.state.cancel(1)
        slid.rest()
        assertEquals(1f, slid.state.p)
        assertEquals(-1, slid.state.pointed)
        assertEquals(-1, slid.state.chosen)

        val pressed = Stage()
        pressed.state.down(1, Offset(100f, 750f))
        pressed.state.cancel(1)
        pressed.rest()
        assertEquals(0f, pressed.state.p)
    }

    @Test
    fun whatIsOnScreenTurnsGoldNoFasterThanItsRateAndNeverEmpties() {
        val stage = Stage()
        stage.state.scroll = 700f

        stage.run(1f)
        assertNear(.45f, stage.state.read[3], .02f)
        stage.rest()
        // The line at .66 of the height is 128 into the fourth section's 280.
        assertNear(128f / 280f, stage.state.read[3], .001f)

        stage.state.scroll = 0f
        stage.rest()
        assertNear(128f / 280f, stage.state.read[3], .001f)
        assertEquals(1f, stage.state.read[0])
    }

    @Test
    fun theReadShareCountsEachSectionByItsLines() {
        val stage = Stage()

        assertEquals(38, stage.state.percent)
        stage.state.scroll = 700f
        stage.rest()

        assertEquals(58, stage.state.percent)
    }

    @Test
    fun theTourAndTheOutlineDoNotCountAsReading() {
        val touring = Stage()
        touring.state.startTour()
        touring.state.scroll = 700f
        touring.rest()
        assertEquals(0f, touring.state.read[3])

        val outline = Stage()
        outline.openLeaf()
        outline.state.scroll = 700f
        outline.rest()
        assertEquals(0f, outline.state.read[3])
    }

    @Test
    fun aTouchStopsTheTourWithNoFingerLeftDownAndSettlesToTheNearerEnd() {
        val stage = Stage()
        stage.state.startTour()
        stage.pinchHeld(.6f)

        stage.state.stopTour()
        stage.rest()

        assertEquals(1f, stage.state.p)
        assertEquals(LeafGrip.None, stage.state.grip)
        assertFalse(stage.state.down(1, Offset(100f, 300f)) && stage.state.grip == LeafGrip.Pinch)
    }

    @Test
    fun aPressOnAHeadingWhileTheLeafOpensStillChoosesItAfterItLands() {
        val stage = Stage()
        stage.state.toggle()
        stage.runUntil(.9f)
        stage.state.down(1, Offset(100f, 350f))

        stage.rest()
        assertEquals(1f, stage.state.p)
        assertEquals(3, stage.state.pointed)
        stage.state.up(1)
        stage.rest()

        assertEquals(0f, stage.state.p)
        assertEquals(Tops[3] - 64f, stage.state.scrollTarget)
        assertTrue(LeafVeinsEvent.Opened(3) in stage.events)
    }

    @Test
    fun aSlideUnderWayKeepsItsSectionWhenTheLeafLands() {
        val stage = Stage()
        stage.state.toggle()
        stage.runUntil(.9f)
        stage.state.down(1, Offset(100f, 250f))
        stage.state.move(1, Offset(100f, 450f))

        stage.rest()
        assertEquals(1f, stage.state.p)
        assertEquals(4, stage.state.pointed)
        stage.state.up(1)
        stage.rest()

        assertTrue(LeafVeinsEvent.Opened(4) in stage.events)
    }

    @Test
    fun aTouchDuringTheTourGoesToTheNearerEndWhereverTheGestureStarted() {
        for (reducedMotion in listOf(false, true)) {
            for (fromLeaf in listOf(false, true)) {
                for ((held, end) in listOf(.35f to 0f, .65f to 1f)) {
                    val stage = Stage(reducedMotion)
                    if (fromLeaf) stage.openLeaf()
                    stage.state.startTour()
                    stage.pinchHeld(held)

                    stage.state.stopTour()
                    stage.rest()

                    val case = "at $held, from the leaf $fromLeaf, reduced $reducedMotion"
                    assertEquals(end, stage.state.p, case)
                }
            }
        }
    }

    @Test
    fun stoppingWhileASectionOpensLandsWithoutASound() {
        val stage = Stage()
        stage.openLeaf()
        stage.state.open(2)
        stage.run(.6f)

        stage.state.halt()

        assertEquals(0f, stage.state.p)
        assertTrue(LeafVeinsEvent.Said(open = false, section = 2) in stage.events)
        assertFalse(LeafVeinsEvent.Landed in stage.events)
    }

    @Test
    fun aScrollUnderTheArticleChangesNothingDrawn() {
        val stage = Stage()
        val drawn = stage.state.picture

        stage.state.scroll = 300f
        stage.run(1f)
        assertEquals(drawn, stage.state.picture)
        stage.state.toggle()
        stage.run(1f)

        assertTrue(stage.state.picture > drawn)
    }

    @Test
    fun backBringsItDownOnlyToSevenTenthsAndCompletingItReturnsTheArticle() {
        val stage = Stage()
        stage.openLeaf()

        stage.state.backProgress(.5f)
        stage.run(1f)
        assertNear(.86f, stage.state.p)
        stage.state.backProgress(1f)
        stage.run(1f)
        assertNear(.72f, stage.state.p)

        stage.state.backCompleted()
        stage.rest()
        assertEquals(0f, stage.state.p)
        assertNull(stage.state.scrollTarget)
    }

    @Test
    fun aCancelledBackEasesToWhereItWas() {
        val stage = Stage()
        stage.openLeaf()
        stage.state.backProgress(1f)
        stage.run(.5f)

        stage.state.backCancelled()
        stage.rest()

        assertEquals(1f, stage.state.p)
    }

    @Test
    fun backWithNoProgressGoesStraightToTheArticle() {
        val stage = Stage()
        stage.openLeaf()

        stage.state.backCompleted()
        stage.rest()

        assertEquals(0f, stage.state.p)
    }

    @Test
    fun reducedMotionLandsAtOnce() {
        val stage = Stage(reducedMotion = true)

        stage.state.toggle()
        assertEquals(1f, stage.state.p)
        assertTrue(stage.state.expanded)

        stage.state.open(1)
        assertEquals(0f, stage.state.p)
        assertFalse(stage.state.expanded)
    }

    @Test
    fun itReportsWhenNothingMoves() {
        val stage = Stage()
        stage.run(.1f)
        assertTrue(stage.state.settled)
        val frame = stage.state.frame
        stage.run(.1f)
        assertEquals(frame, stage.state.frame)

        stage.state.toggle()
        assertFalse(stage.state.settled)
        assertTrue(stage.state.frame != frame)
        stage.rest()
        assertTrue(stage.state.settled)

        stage.state.toggle()
        stage.rest()
        stage.state.scroll = 700f
        assertFalse(stage.state.settled)
        stage.rest()
        assertTrue(stage.state.settled)
    }

    @Test
    fun aHeldFingerLetsItRestAndAMoveWakesIt() {
        val stage = Stage()
        stage.pinchHeld(.4f)
        stage.run(2f)
        assertTrue(stage.state.settled)

        stage.pinchTo(100f)

        assertFalse(stage.state.settled)
    }

    @Test
    fun aTapBeforeTheArtIsThereOpensWhenItIs() {
        val stage = Stage(ready = false)

        stage.tap(Offset(100f, 750f))
        stage.rest()
        assertEquals(0f, stage.state.p)

        stage.state.ready = true
        stage.rest()
        assertEquals(1f, stage.state.p)
    }

    @Test
    fun aPinchStartedBeforeTheArtCountsFromWhereTheFingersAreThen() {
        val stage = Stage(ready = false)
        stage.pinchDown(300f)
        stage.pinchTo(200f)
        stage.run(.5f)
        assertEquals(0f, stage.state.p)

        stage.state.ready = true
        stage.pinchTo(200f / 2.7f.pow(.5f) - 8f)
        stage.run(1f)

        assertNear(.5f, stage.state.p)
    }

    @Test
    fun aDragStartedBeforeTheArtCountsFromWhereTheFingerIsThen() {
        val stage = Stage(ready = false)
        stage.state.down(1, Offset(100f, 750f))
        stage.state.move(1, Offset(100f, 650f))
        stage.run(.5f)
        assertEquals(0f, stage.state.p)

        stage.state.ready = true
        stage.state.move(1, Offset(100f, 650f - 135f))
        stage.run(1f)

        assertNear(.5f, stage.state.p)
    }

    @Test
    fun haltingEndsTheGestureAtOneEnd() {
        val stage = Stage()
        stage.pinchHeld(.6f)

        stage.state.halt()

        assertEquals(1f, stage.state.p)
        assertEquals(LeafGrip.None, stage.state.grip)
        assertTrue(stage.state.expanded)
    }

    @Test
    fun haltingLeavesNoRustle() {
        val stage = Stage()
        stage.state.toggle()
        stage.run(.3f)
        assertTrue(stage.state.rustle > 0f)

        stage.state.halt()

        assertEquals(0f, stage.state.rustle)
    }
}
