package dev.dimvlachos.lab.core.presentation.components.bedsheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BedsheetStateTest {
    private val place = TallPlace

    @Test
    fun itStartsShutAndStill() {
        val sheet = sheetAt()

        assertEquals(SheetEnd.Shut, sheet.end)
        assertFalse(sheet.moving)
        assertFalse(sheet.awake)
        assertEquals(place.shut, sheet.hemSeen)
    }

    @Test
    fun theHemStaysUnderTheFinger() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        finger.down()
        val off = finger.y - sheet.hemSeen

        for (target in listOf(-120f, -240f, -330f, -150f)) {
            finger.move(place.shut + 30f + target, 500)
            finger.run(.25f)

            // The slop is taken from the first move.
            val wanted = finger.y - off + 5f
            assertEquals(wanted, sheet.hemSeen, 4f, "at $target")
        }
    }

    @Test
    fun aMoveWithinTheSlopIsATap() {
        val sheet = sheetAt()
        val finger = Finger(sheet)

        finger.down()
        finger.move(finger.y - 5f, 30)

        assertEquals(SheetRelease.Tap, finger.up())
        assertFalse(sheet.moving)
    }

    @Test
    fun aMoveBeyondTheSlopIsADrag() {
        val sheet = sheetAt()
        val finger = Finger(sheet)

        finger.down()
        finger.move(finger.y - 6f, 30)

        assertTrue(sheet.dragging)
        assertEquals(SheetRelease.Drag, finger.up())
    }

    @Test
    fun aReleaseOverThreeHundredAndFiftyGoesThatWay() {
        val up = sheetAt()
        Finger(up).apply {
            down()
            move(y - 60f, 100)
            up()
        }
        val down = sheetAt()
        Finger(down).apply {
            down.tapHem()
            run(3f)
            down()
            move(y + 60f, 100)
            up()
        }

        assertEquals(SheetEnd.Open, up.end)
        assertEquals(SheetEnd.Shut, down.end)
    }

    @Test
    fun aSlowerReleaseGoesToTheNearerEnd() {
        val half = (place.open + place.shut) / 2
        for ((travel, end) in
            listOf(
                place.shut - half - 20f to SheetEnd.Shut,
                place.shut - half + 20f to SheetEnd.Open,
            )) {
            val sheet = sheetAt()
            val finger = Finger(sheet)
            finger.down()
            finger.move(finger.y - travel - 5f, 1500)
            // At rest before letting go, so the speed is none.
            finger.run(.2f)
            finger.up()

            assertEquals(end, sheet.end, "after $travel dp")
        }
    }

    @Test
    fun fiveMovesAreEnoughToThrowIt() {
        val sheet = sheetAt()

        var time = 0L
        val y = place.shut + 30f
        sheet.down(226f, y, time)
        for (i in 1..5) {
            time += 24
            sheet.advance(.024f)
            sheet.move(226f, y - 34f * i, time)
        }
        sheet.up(time)
        var air = 0f
        repeat(30) {
            sheet.advance(1f / 60)
            air = maxOf(air, sheet.air)
        }

        assertEquals(SheetEnd.Open, sheet.end)
        assertTrue(air > .4f, "air $air")
    }

    @Test
    fun itCanBeCaughtInTheAirAndSentBack() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        sheet.tapHem()
        finger.run(.25f)
        val air = sheet.air
        val hem = sheet.hemSeen

        finger.down()
        finger.move(finger.y + 12f, 30)

        assertTrue(sheet.dragging)
        assertEquals(air, sheet.air, .25f)
        assertEquals(hem, sheet.hemSeen, 60f)
        finger.move(finger.y + 300f, 150)
        finger.up()
        finger.run(3f)
        assertEquals(SheetEnd.Shut, sheet.end)
        assertEquals(place.shut, sheet.hemY)
        assertFalse(sheet.moving)
    }

    @Test
    fun flickedTwiceItStillLands() {
        val sheet = sheetAt()
        val finger = Finger(sheet)

        finger.flick()
        finger.run(.3f)
        finger.flick()
        finger.run(3f)

        assertEquals(SheetEnd.Open, sheet.end)
        assertEquals(place.open, sheet.hemY)
        assertFalse(sheet.moving)
    }

    @Test
    fun aCancelledDragReturnsWhereItCameFrom() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        finger.down()
        finger.move(place.open + 30f, 600)

        finger.cancel()
        finger.run(3f)

        assertEquals(SheetEnd.Shut, sheet.end)
        assertEquals(place.shut, sheet.hemY)
    }

    @Test
    fun pastTheOpenPositionItGivesLessAndLess() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        finger.down()

        finger.move(finger.y - (place.shut - place.open) - 400f, 900)
        finger.run(.3f)

        val over = place.open - sheet.hemSeen
        assertTrue(over in 30f..46f, "$over over the top")
    }

    @Test
    fun theBackGesturePullsItDownByAtMostThirtyInAHundred() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        sheet.tapHem()
        finger.run(3f)
        val way = place.shut - place.open

        sheet.back(.5f)
        finger.run(.4f)
        assertEquals(place.open + way * .15f, sheet.hemSeen, 2f)
        sheet.back(1f)
        finger.run(.4f)
        assertEquals(place.open + way * .3f, sheet.hemSeen, 2f)
        assertEquals(SheetEnd.Open, sheet.end)

        sheet.cancelBack()
        finger.run(3f)
        assertEquals(SheetEnd.Open, sheet.end)
        assertEquals(place.open, sheet.hemY)

        sheet.back(.4f)
        sheet.completeBack()
        finger.run(3f)
        assertEquals(SheetEnd.Shut, sheet.end)
        assertEquals(place.shut, sheet.hemY)
    }

    @Test
    fun theBackGestureDoesNothingToAShutSheet() {
        val sheet = sheetAt()

        sheet.back(1f)

        assertFalse(sheet.moving)
    }

    @Test
    fun withReducedMotionItOpensInOneStepAndFollowsADragFlat() {
        val sheet = sheetAt(reducedMotion = true)

        sheet.tapHem()

        assertEquals(SheetEnd.Open, sheet.end)
        assertEquals(place.open, sheet.hemY)
        assertFalse(sheet.moving)

        val finger = Finger(sheet)
        finger.down()
        finger.move(finger.y + 105f, 200)
        assertEquals(place.open + 100f, sheet.hemY, .01f)
        assertEquals(0f, sheet.cloth.billow())
    }

    @Test
    fun aStepOpensItWithoutTheThrow() {
        val sheet = sheetAt()

        sheet.step(SheetEnd.Open)

        assertEquals(SheetEnd.Open, sheet.end)
        assertEquals(place.open, sheet.hemY)
        assertFalse(sheet.moving)
    }

    @Test
    fun aNewSizeLaysItStillAtTheSameEnd() {
        val sheet = sheetAt()
        sheet.tapHem()
        sheet.advance(.05f)

        sheet.place(NarrowPlace)

        assertEquals(SheetEnd.Open, sheet.end)
        assertEquals(NarrowPlace.open, sheet.hemY)
        assertFalse(sheet.moving)
    }

    @Test
    fun lyingDownItStopsAtItsEnd() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        finger.down()
        finger.move(finger.y - 200f, 100)

        sheet.lieDown()

        assertFalse(sheet.moving)
        assertFalse(sheet.awake)
        assertFalse(sheet.dragging)
        assertEquals(place.shut, sheet.hemY)
    }

    @Test
    fun theBandSlidesToTheChosenRowAndThenAllIsQuiet() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        sheet.bandTo(240f)
        assertEquals(240f, sheet.band)
        assertFalse(sheet.awake)

        sheet.bandTo(304f)

        assertTrue(sheet.awake)
        assertFalse(sheet.moving)
        finger.run(.05f)
        assertTrue(sheet.band in 260f..290f, "band ${sheet.band}")
        finger.run(1f)
        assertEquals(304f, sheet.band)
        assertFalse(sheet.awake)
    }

    @Test
    fun aPressDentsTheClothUntilItIsLetGo() {
        val sheet = sheetAt()
        val finger = Finger(sheet)

        sheet.press(100f, 200f)
        finger.run(.5f)

        assertEquals(1f, sheet.dent, .01f)
        assertFalse(sheet.awake)
        sheet.release()
        finger.run(1f)
        assertEquals(0f, sheet.dent)
        assertFalse(sheet.awake)
    }
}
