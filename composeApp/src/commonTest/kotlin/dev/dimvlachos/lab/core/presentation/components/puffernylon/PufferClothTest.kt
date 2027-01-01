package dev.dimvlachos.lab.core.presentation.components.puffernylon

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Frame = 1f / 90f

class PufferClothTest {
    private val fingers = PufferFingers()
    private val cloth = PufferCloth(411f, 891f)

    private fun run(seconds: Float, reduced: Boolean = false) {
        repeat((seconds / Frame).roundToInt()) {
            fingers.advance(Frame, reduced)
            cloth.advance(Frame, fingers, reduced)
        }
    }

    private fun at(field: FloatArray, x: Float, y: Float): Float =
        field[(y / ClothSpacing).roundToInt() * cloth.columns + (x / ClothSpacing).roundToInt()]

    private fun dent(x: Float = 100f, y: Float = 300f) = at(cloth.dent, x, y)

    private fun crease(x: Float = 100f, y: Float = 300f) = at(cloth.crease, x, y)

    @Test
    fun aDentFollowsTheFingerAtOnceAndCreasesReachFartherThanIt() {
        val finger = fingers.touch(100f, 300f, 1f, 4)
        fingers.weight[finger] = 1f
        fingers.press[finger] = 1f
        cloth.advance(.055f, fingers, false)
        assertEquals(.632f, dent(), .01f)
        run(.4f)
        assertTrue(dent() > .99f)
        assertTrue(crease(130f, 300f) > dent(130f, 300f) + .1f)
        assertTrue(dent(160f, 300f) < .05f)
    }

    @Test
    fun aDentLeavesSoonerThanItsCreases() {
        val finger = fingers.touch(100f, 300f, 1f, 4)
        run(1f)
        fingers.lift(finger)
        // The finger itself lets go within a few frames, so the fields are left to heal.
        run(.4f)
        val dent = dent()
        val crease = crease()
        run(1.25f)
        assertEquals(.135f, dent() / dent, .02f)
        assertEquals(.368f, crease() / crease, .02f)
    }

    @Test
    fun healedClothIsAtRestAndNoLongerWorkedOn() {
        val finger = fingers.touch(100f, 300f, 1f, 4)
        run(1f)
        assertTrue(cloth.creased)
        fingers.lift(finger)
        run(12f)
        assertTrue(cloth.dent.all { it == 0f } && cloth.crease.all { it == 0f })
        assertFalse(cloth.creased)
        assertEquals(0, cloth.cells)
    }

    @Test
    fun onlyTheClothNearAFingerIsWorkedOn() {
        fingers.touch(100f, 300f, 1f, 4)
        run(.5f)
        val cells = cloth.columns * cloth.rows
        assertTrue(cloth.cells in 1..cells / 4, "${cloth.cells} of $cells")
        assertEquals(0f, dent(300f, 700f))
    }

    @Test
    fun aFastSwipeLeavesAnUnbrokenTrail() {
        val finger = fingers.touch(40f, 300f, 1f, 4)
        run(.3f)
        for (i in 1..4) {
            fingers.move(finger, 40f + i * 80f, 300f, 4)
            run(Frame)
        }
        var x = 40f
        while (x <= 360f) {
            assertTrue(crease(x, 300f) > .03f, "at $x: ${crease(x, 300f)}")
            x += 10f
        }
    }

    @Test
    fun aReusedFingerDoesNotSweepFromWhereTheLastOneWas() {
        val first = fingers.touch(40f, 100f, 1f, 4)
        run(.1f)
        fingers.lift(first)
        repeat(2) { fingers.lift(fingers.touch(40f, 100f, 1f, 4)) }
        run(12f)
        fingers.touch(360f, 800f, 1f, 4)
        run(.1f)
        assertEquals(0f, crease(200f, 450f))
    }

    @Test
    fun reducedMotionHealsFast() {
        val finger = fingers.touch(100f, 300f, 1f, 4)
        run(1f, reduced = true)
        fingers.lift(finger)
        run(1.2f, reduced = true)
        assertTrue(crease() < .01f, "${crease()}")
    }

    @Test
    fun aFingersCreasesStandAndFadeAsItsWeightDoes() {
        val finger = fingers.touch(100f, 300f, 1f, 4)
        run(1f)
        assertEquals(1f, fingers.weight[finger], .001f)
        assertFalse(fingers.settled)
        fingers.lift(finger)
        assertEquals(-1, fingers.chamber[finger])
        run(1f / 1.9f)
        assertEquals(.368f, fingers.weight[finger], .01f)
        run(3f)
        assertEquals(0f, fingers.weight[finger])
        assertEquals(0f, fingers.press[finger])
        assertTrue(fingers.settled)
    }

    @Test
    fun aNewFingerNeverTakesTheSlotOfTheOneThatIsDown() {
        val held = fingers.touch(100f, 300f, 1f, 4)
        repeat(5) { fingers.lift(fingers.touch(200f, 300f, .8f, 4)) }
        assertTrue(fingers.down[held])
        assertEquals(100f, fingers.x[held])
    }
}
