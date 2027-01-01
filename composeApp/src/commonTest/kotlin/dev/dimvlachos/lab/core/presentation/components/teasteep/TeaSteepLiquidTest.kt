package dev.dimvlachos.lab.core.presentation.components.teasteep

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Width = 411f
private const val Height = 811f
private const val Frame = 1f / 60f

private class Pour(width: Float = Width, height: Float = Height) {
    val state = TeaSteepState().apply { size(width, height) }
    val place = checkNotNull(state.place)
    val liquid = TeaSteepLiquid(width, height, place.anchor)
    val input = TeaInput()

    fun frame(): Boolean {
        state.step(Frame)
        return state.take(input).also { if (it) liquid.step(input) }
    }

    fun grab() = state.down(place.anchor + state.sway, place.rest + state.depth + 44f, 1L)

    fun drag(distance: Float) = state.move(place.anchor, place.rest + 44f + distance, 1L)

    fun pull(distance: Float, frames: Int) {
        assertTrue(grab())
        for (i in 1..frames) {
            drag(distance * i / frames)
            frame()
        }
    }

    fun rest() {
        var left = 1200
        do frame() while (!state.settled && left-- > 0)
        assertTrue(state.settled)
    }

    fun tintAt(x: Float, y: Float): Float =
        liquid.tint[
                (y / place.height * liquid.rows).toInt() * liquid.columns +
                    (x / place.width * liquid.columns).toInt()]
}

private fun assertSound(values: FloatArray, from: Float, to: Float, what: String) {
    for (i in values.indices) {
        assertTrue(values[i] >= from && values[i] <= to, "$what is ${values[i]} at $i")
    }
}

class TeaSteepLiquidTest {
    @Test
    fun endsAtTheNewStrengthEverywhereFromAnyStart() {
        val random = Random(4)
        for (mode in TeaMode.entries) {
            repeat(3) {
                val liquid = TeaSteepLiquid(Width, Height, Width - 74f)
                val strength = random.nextInt(TeaSteps + 1).toFloat() / TeaSteps
                for (i in liquid.tint.indices) {
                    liquid.tint[i] = random.nextFloat()
                    liquid.steeped[i] = random.nextFloat()
                    liquid.cleared[i] = random.nextFloat()
                    liquid.flowX[i] = random.nextFloat() * 1800f - 900f
                    liquid.flowY[i] = random.nextFloat() * 1800f - 900f
                }
                val input = TeaInput()
                input.dt = Frame
                input.strength = strength
                input.mode = mode
                var quiet = 0f
                while (quiet < 6.5f) {
                    quiet += Frame
                    input.time = quiet
                    input.quiet = smooth(2.4f, 4.2f, quiet)
                    liquid.step(input)
                }

                assertSound(liquid.tint, strength - .002f, strength + .002f, "$mode tint")
            }
        }
    }

    @Test
    fun theLastOfTheSwirlsIsGoneWhenTheTeaIsStill() {
        val pour = Pour()
        pour.pull(400f, 40)
        assertTrue(pour.liquid.strands.max() > .5f)
        pour.state.release(1L)
        pour.rest()

        assertEquals(1f, pour.state.strength)
        assertSound(pour.liquid.tint, .998f, 1.002f, "tint")
        assertSound(pour.liquid.strands, 0f, .002f, "strand")
    }

    @Test
    fun aMinuteOfRandomPullsLeavesNoBadNumbers() {
        val random = Random(31)
        val pour = Pour()
        var held = false
        var most = 0f
        repeat(60 * 60) {
            if (random.nextInt(12) == 0) {
                if (held) pour.state.release(1L) else if (pour.grab()) Unit
                held = pour.state.held
            }
            if (!held && random.nextInt(40) == 0) pour.state.squeezeLemon()
            if (held) pour.drag(random.nextFloat() * 900f - 200f)
            pour.frame()
            most = max(most, pour.liquid.strands.max())
        }
        val liquid = pour.liquid

        assertTrue(most > .5f, "no tea was made")
        assertSound(liquid.flowX, -2000f, 2000f, "flow across")
        assertSound(liquid.flowY, -2000f, 2000f, "flow down")
        assertSound(liquid.tint, 0f, 1f, "tint")
        assertSound(liquid.steeped, 0f, 1f, "steeped")
        assertSound(liquid.cleared, 0f, 1f, "cleared")
        assertSound(liquid.strands, 0f, 2.6f, "strand")
    }

    @Test
    fun theTintStaysBetweenTheOldStrengthAndTheNew() {
        val pour = Pour()
        pour.state.changeWarmth(12)
        pour.rest()
        val old = pour.state.strength
        assertTrue(abs(pour.tintAt(100f, 400f) - old) < .002f)

        pour.pull(240f, 30)
        pour.state.release(1L)
        var low = old
        var high = old
        repeat(600) {
            pour.frame()
            low = min(low, pour.liquid.tint.min())
            high = max(high, pour.liquid.tint.max())
        }

        assertTrue(pour.state.strength > old + .4f)
        assertTrue(low > old - .003f, "down to $low from $old")
        assertTrue(high < pour.state.strength + .003f, "up to $high")
    }

    @Test
    fun theWarmthSpreadsOutFromTheBag() {
        val pour = Pour()
        pour.pull(300f, 40)
        repeat(20) { pour.frame() }

        val atBag = pour.tintAt(pour.place.anchor, pour.place.rest + 300f)
        assertTrue(atBag > pour.state.strength * .8f, "$atBag at the bag")
        assertTrue(pour.tintAt(20f, 790f) < .05f)
    }

    @Test
    fun theTintClearsFirstWhereTheLemonLands() {
        val pour = Pour()
        pour.state.changeWarmth(TeaSteps)
        pour.rest()
        pour.state.squeezeLemon()
        var left = 200
        while (pour.state.warmth > 0 && left-- > 0) pour.frame()
        assertEquals(0, pour.state.warmth)
        repeat(20) { pour.frame() }

        assertTrue(pour.tintAt(.40f * Width, .46f * Height) < .3f)
        assertTrue(pour.tintAt(Width - 10f, 10f) > .9f)
    }

    @Test
    fun theRowsWithStrandsHoldEveryStrand() {
        val pour = Pour()
        pour.pull(300f, 40)
        repeat(30) {
            pour.frame()
            val liquid = pour.liquid
            assertTrue(liquid.firstStrand <= liquid.lastStrand)
            for (row in 0 until liquid.strandRows) {
                if (row in liquid.firstStrand..liquid.lastStrand) continue
                for (column in 0 until liquid.strandColumns) {
                    assertTrue(liquid.strands[row * liquid.strandColumns + column] <= .002f)
                }
            }
        }
    }

    @Test
    fun aWipeStartsFromOneEvenStrength() {
        val pour = Pour()
        pour.pull(300f, 40)
        assertTrue(pour.liquid.strands.max() > 0f)
        pour.input.wipe = true
        pour.input.strength = .25f
        pour.input.emit = 0f
        pour.input.hitCount = 0
        pour.liquid.step(pour.input)

        assertSound(pour.liquid.tint, .249f, .251f, "tint")
        assertEquals(0f, pour.liquid.strands.max())
    }

    @Test
    fun smallAndWideStagesTakeAPullToo() {
        for ((width, height) in listOf(640f to 270f, 360f to 664f, 90f to 130f, 8f to 8f)) {
            val pour = Pour(width, height)
            pour.grab()
            repeat(60) {
                pour.drag(it * 8f)
                pour.frame()
            }
            pour.state.release(1L)
            pour.rest()
            val strength = pour.state.strength

            assertTrue(strength > 0f)
            assertSound(pour.liquid.tint, strength - .002f, strength + .002f, "tint")
        }
    }

    @Test
    fun aLandedDropPushesTheTeaAway() {
        val liquid = TeaSteepLiquid(Width, Height, Width - 74f)
        val input = TeaInput()
        input.dt = Frame
        input.hitCount = 1
        input.hitX[0] = 200f
        input.hitY[0] = 400f
        input.hitLemon[0] = true
        repeat(3) { liquid.step(input) }
        var out = 0f
        for (row in 0 until liquid.rows) {
            for (column in 0 until liquid.columns) {
                val x = (column + .5f) * Width / liquid.columns - 200f
                val y = (row + .5f) * Height / liquid.rows - 400f
                val at = row * liquid.columns + column
                if (hypot(x, y) < 40f) out += x * liquid.flowX[at] + y * liquid.flowY[at]
            }
        }

        assertTrue(out > 0f)
        assertTrue(liquid.cleared.max() > .5f)
    }
}
