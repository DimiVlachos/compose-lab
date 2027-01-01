package dev.dimvlachos.lab.core.presentation.components.puffernylon

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Step = 1f / 120f

class PufferAirTest {
    private val pattern = pufferPattern(411f, 891f)
    private val fingers = PufferFingers()
    private val air = PufferAir(volume = .5f)

    private fun run(
        seconds: Float,
        volume: Float = .5f,
        song: Int = 0,
        playing: Boolean = false,
        reduced: Boolean = false,
    ): Boolean {
        var moving = false
        repeat((seconds / Step).toInt()) {
            fingers.advance(Step, reduced)
            moving = air.advance(Step, pattern, fingers, volume, song, playing, reduced)
        }
        return moving
    }

    private fun press(chamber: Int) =
        fingers.touch(
            pattern.centres[chamber * 2],
            pattern.centres[chamber * 2 + 1],
            1f,
            chamber,
        )

    private fun p(chamber: Int) = air.pressure[chamber]

    @Test
    fun atRestOnlyTheTopRowTheLabelAndTheVolumeDifferFromFull() {
        assertEquals(.8f, p(PufferChamberId.Yoke), .001f)
        assertEquals(.85f, p(PufferChamberId.Label), .001f)
        for (i in 0 until 4) assertEquals(1.1f, p(PufferChamberId.Volume + i), .001f)
        for (i in 4 until 8) assertEquals(.13f, p(PufferChamberId.Volume + i), .001f)
        assertEquals(1f, p(PufferChamberId.Play), .001f)
        assertFalse(run(1f), "nothing moves while nothing happens")
    }

    @Test
    fun aHeldPlaySquashesAndItsNeighbourSwells() {
        val near = p(PufferChamberId.Next)
        press(PufferChamberId.Play)
        run(.45f)
        assertTrue(p(PufferChamberId.Play) < .9f, "play ${p(PufferChamberId.Play)}")
        assertTrue(p(PufferChamberId.Next) > near + .03f, "next ${p(PufferChamberId.Next)}")
    }

    @Test
    fun theSwellingFallsWithDistanceAndSettlesAgain() {
        val finger = press(PufferChamberId.Play)
        run(1f)
        val nearer = p(PufferChamberId.Next) - 1f
        val farther = p(PufferChamberId.Sky) - 1f
        assertTrue(nearer > .05f && farther in 0f..nearer / 4, "$nearer, then $farther")
        fingers.lift(finger)
        assertTrue(run(.1f), "still moving after the finger left")
        assertFalse(run(4f))
        assertEquals(1f, p(PufferChamberId.Play), .003f)
        assertEquals(1f, p(PufferChamberId.Next), .003f)
    }

    @Test
    fun theVolumeFillsTheChambersFromTheLeft() {
        run(1f, volume = 1f)
        for (i in 0 until 8) assertEquals(1.1f, p(PufferChamberId.Volume + i), .01f)
        run(1f, volume = 2.5f / 8)
        assertEquals(1.1f, p(PufferChamberId.Volume + 1), .01f)
        assertEquals(.615f, p(PufferChamberId.Volume + 2), .01f)
        assertEquals(.13f, p(PufferChamberId.Volume + 3), .01f)
    }

    @Test
    fun aSongBreathesOnlyWhileItPlays() {
        var low = 2f
        var high = 0f
        repeat(240) {
            run(Step, playing = true)
            if (it > 120) {
                low = minOf(low, p(PufferChamberId.Play))
                high = maxOf(high, p(PufferChamberId.Play))
            }
        }
        assertTrue(high - low > .02f, "$low to $high")
        assertTrue(run(Step, playing = true))
        run(6f)
        assertFalse(run(Step))
        assertEquals(1f, p(PufferChamberId.Play), .003f)
    }

    // The lowest each chamber gets during one wave, and when.
    private fun dips(way: Int, vararg chambers: Int): List<Pair<Float, Int>> {
        val lowest = MutableList(chambers.size) { 2f to 0 }
        air.startWave(way, 1f)
        repeat(240) { i ->
            run(Step, song = 1)
            for ((n, chamber) in chambers.withIndex()) {
                if (p(chamber) < lowest[n].first) lowest[n] = p(chamber) to i
            }
        }
        return lowest
    }

    @Test
    fun aSkipSendsADipAcrossTheJacket() {
        val (left, right) = dips(1, PufferChamberId.VolumeDown, PufferChamberId.Next)
        assertTrue(left.first < .9f && right.first < .9f, "${left.first} ${right.first}")
        assertTrue(left.second < right.second, "left at ${left.second}, right at ${right.second}")
        run(2f, song = 1)
        assertEquals(1f, p(PufferChamberId.Next), .003f)
    }

    @Test
    fun theWaveGoesTheOtherWayForThePreviousSong() {
        val (left, right) = dips(-1, PufferChamberId.VolumeDown, PufferChamberId.Next)
        assertTrue(right.second < left.second, "right at ${right.second}, left at ${left.second}")
    }

    @Test
    fun theNewDyeSettlesBehindTheWave() {
        air.startWave(1, 1f)
        run(.55f, song = 1)
        assertTrue(air.share(PufferChamberId.Sky, 1) > 0f, "the wave has passed the left")
        assertEquals(0f, air.share(PufferChamberId.Ring, 1), "it has not reached the sun")
        run(2.5f, song = 1)
        for (chamber in PufferChamberId.Sky until PufferChamberId.Label) {
            assertEquals(1f, air.share(chamber, 1), .001f)
        }
    }

    @Test
    fun twoQuickSkipsHoldAllThreeSongsAndNothingJumps() {
        val before = FloatArray(6 * 3)
        fun read(into: FloatArray) {
            for (c in 0 until 6) for (s in 0 until 3) {
                into[c * 3 + s] = air.share(PufferChamberId.Sky + c, s)
            }
        }
        val now = FloatArray(6 * 3)
        var song = 1
        var step = 0f
        var most = 0
        air.startWave(1, 1f)
        repeat(360) { i ->
            if (i == 84) {
                song = 2
                air.startWave(1, 1f)
            }
            read(before)
            run(Step, song = song)
            read(now)
            for (k in now.indices) step = max(step, abs(now[k] - before[k]))
            for (c in 0 until 6) {
                val sum = now[c * 3] + now[c * 3 + 1] + now[c * 3 + 2]
                assertEquals(1f, sum, .001f, "chamber $c at $i")
                most = max(most, (0 until 3).count { now[c * 3 + it] > .01f })
            }
        }
        assertEquals(3, most)
        // 7 a second over a 120th of one.
        assertTrue(step < .06f, "largest step $step")
        assertEquals(1f, air.share(PufferChamberId.Sky, 2), .001f)
    }

    @Test
    fun reducedMotionHasNoBreathNoWaveAndNoSprings() {
        press(PufferChamberId.Play)
        run(1f, reduced = true)
        assertTrue(p(PufferChamberId.Play) < .81f)
        var low = 2f
        var high = 0f
        repeat(240) {
            run(Step, playing = true, reduced = true)
            low = minOf(low, p(PufferChamberId.Sky))
            high = maxOf(high, p(PufferChamberId.Sky))
        }
        assertEquals(low, high, .0001f)
        air.showSong(1)
        assertEquals(1f, air.share(PufferChamberId.Sky, 1))
        assertEquals(0f, air.share(PufferChamberId.Sky, 0))
    }

    @Test
    fun withoutSpringsAFullChamberNeverBouncesPastFull() {
        var highest = 0f
        repeat(120) {
            run(Step, volume = 1f, reduced = true)
            highest = max(highest, p(PufferChamberId.Volume + 7))
        }
        assertEquals(1.1f, highest, .0001f)
    }
}
