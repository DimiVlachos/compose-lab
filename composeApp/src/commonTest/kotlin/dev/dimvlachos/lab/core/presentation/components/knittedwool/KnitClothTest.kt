package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

private const val Frame = 1f / 60f

private fun KnitCloth.run(seconds: Float, reduced: Boolean = false) {
    repeat((seconds / Frame).toInt()) { step(Frame, reduced) }
}

private fun KnitCloth.pullLeft(reduced: Boolean = false) {
    press(255f, 200f, soft = 1f)
    for (move in 1..5) {
        drag(255f - move * 14f, 200f)
        run(.025f, reduced)
    }
    run(.15f, reduced)
}

class KnitClothTest {
    private val out = FloatArray(3)

    @Test
    fun theWoolStretchesAfterTheFingerAndDents() {
        val cloth = KnitCloth(411f, 891f)
        assertTrue(cloth.calm)

        cloth.pullLeft()
        cloth.at(185f, 200f, out)

        assertTrue(out[0] < -4f, "pulled ${out[0]}")
        assertTrue(out[2] < -3f, "dented ${out[2]}")
        assertTrue(!cloth.calm)
    }

    @Test
    fun itRecoversToNothing() {
        val cloth = KnitCloth(411f, 891f)
        cloth.pullLeft()

        cloth.release()
        cloth.run(.3f)
        cloth.at(185f, 200f, out)
        assertTrue(abs(out[0]) > .5f, "the wool came back at once: ${out[0]}")
        cloth.run(9f)

        assertTrue(cloth.calm)
        for (x in 0..400 step 25) {
            for (y in 0..880 step 40) {
                cloth.at(x.toFloat(), y.toFloat(), out)
                assertTrue(out[0] == 0f && out[1] == 0f && out[2] == 0f)
            }
        }
    }

    @Test
    fun aLongPullDragsItsAnchorAlong() {
        val cloth = KnitCloth(411f, 891f)
        cloth.press(100f, 400f, soft = 1f)
        cloth.drag(390f, 400f)
        cloth.run(.6f)

        var most = 0f
        for (x in 0..400 step 5) {
            cloth.at(x.toFloat(), 400f, out)
            most = maxOf(most, out[0])
        }
        assertTrue(most < 54f * .42f * 1.5f, "pulled $most")
    }

    @Test
    fun aControlGivesLessThanPlainWool() {
        fun pulled(soft: Float): Float {
            val cloth = KnitCloth(411f, 891f)
            cloth.press(255f, 200f, soft)
            cloth.drag(185f, 200f)
            cloth.run(.4f)
            cloth.at(185f, 200f, out)
            return out[0]
        }

        assertTrue(pulled(1f) < pulled(.55f) && pulled(.55f) < pulled(.25f))
    }

    @Test
    fun withReducedMotionItOnlyDentsUnderTheFinger() {
        val cloth = KnitCloth(411f, 891f)
        cloth.pullLeft(reduced = true)
        cloth.run(.3f, reduced = true)
        cloth.at(187f, 200f, out)

        assertTrue(abs(out[0]) < 2f, "pulled ${out[0]}")
        assertTrue(out[2] < -3f, "dented ${out[2]}")
    }

    @Test
    fun aStitchStartingLiftsTheWool() {
        val cloth = KnitCloth(411f, 891f)
        cloth.bump(99f, 99f, .5f)
        cloth.step(Frame, false)
        cloth.at(99f, 99f, out)

        assertTrue(out[2] > .2f, "lifted ${out[2]}")
        assertTrue(!cloth.calm)
        cloth.run(2f)
        assertTrue(cloth.calm)
    }
}
