package dev.dimvlachos.lab.core.presentation.components.bedsheet

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BedsheetClothTest {
    @Test
    fun aFlickFillsItWithAir() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        var air = 0f
        var billow = 0f

        finger.flick()
        repeat(60) {
            finger.run(1f / 60)
            air = maxOf(air, sheet.air)
            billow = maxOf(billow, sheet.cloth.billow())
        }

        assertTrue(air > .4f, "air $air")
        assertTrue(billow > 150f, "billow $billow")
    }

    @Test
    fun aSlowDragHasNone() {
        val sheet = sheetAt()
        val finger = Finger(sheet)
        var air = 0f
        var billow = 0f

        finger.down()
        repeat(40) {
            finger.move(finger.y - 9f, 50)
            air = maxOf(air, sheet.air)
            billow = maxOf(billow, sheet.cloth.billow())
        }

        assertEquals(0f, air)
        assertTrue(billow < 40f, "billow $billow")
    }

    @Test
    fun itLandsOpenAndStillWithinThreeSeconds() {
        for (place in listOf(TallPlace, NarrowPlace, WidePlace)) {
            val sheet = sheetAt(place)
            val finger = Finger(sheet)

            sheet.tapHem()
            finger.run(3f)

            assertEquals(SheetEnd.Open, sheet.end)
            assertTrue(!sheet.moving, "still moving at ${place.width}")
            assertEquals(place.open, sheet.hemY)
            assertEquals(0f, sheet.air)
            assertEquals(0f, sheet.cloth.billow())
        }
    }

    @Test
    fun noBadNumbersAfterAMinuteOfRandomThrows() {
        val random = Random(7)
        val sheet = sheetAt()
        val finger = Finger(sheet)

        while (finger.time < 60_000) {
            finger.x = random.nextFloat() * 411f
            finger.down()
            finger.move(random.nextFloat() * 900f - 40f, random.nextInt(16, 400))
            if (random.nextInt(8) == 0) finger.cancel() else finger.up()
            if (random.nextInt(6) == 0) sheet.tapHem()
            finger.run(random.nextFloat() * .8f)

            val cloth = sheet.cloth
            for (i in 0 until cloth.count) {
                val finite = cloth.x[i].isFinite() && cloth.y[i].isFinite() && cloth.z[i].isFinite()
                assertTrue(finite && abs(cloth.y[i]) < 5_000f, "point $i at ${finger.time} ms")
            }
            assertTrue(sheet.air in 0f..1.2f, "air ${sheet.air}")
        }
    }

    @Test
    fun theSameThrowAtSixtyNinetyAndAHundredAndTwentyHertz() {
        fun throwAt(hz: Int): List<Pair<Float, Float>> {
            val sheet = sheetAt()
            val finger = Finger(sheet, hz)
            sheet.tapHem()
            // Every thirtieth of a second is a whole frame at all three rates.
            return List(75) {
                repeat(hz / 30) { sheet.advance(1f / hz) }
                sheet.hemY to sheet.cloth.billow()
            }
        }
        val sixty = throwAt(60)

        for (hz in listOf(90, 120)) {
            throwAt(hz).forEachIndexed { i, (hem, billow) ->
                assertEquals(sixty[i].first, hem, 3f, "hem at $hz Hz, sample $i")
                assertEquals(sixty[i].second, billow, 3f, "billow at $hz Hz, sample $i")
            }
        }
    }
}
