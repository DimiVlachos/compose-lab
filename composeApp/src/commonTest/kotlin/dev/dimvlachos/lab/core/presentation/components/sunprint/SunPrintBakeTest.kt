package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SunPrintBakeTest {
    @Test
    fun theNoiseTileWraps() {
        val noise = bakeNoise()
        for (i in 0..255) {
            val v = (i + .5f) / 256f
            for (c in 0..2) {
                assertEquals(noise.at(0f, v, c), noise.at(1f, v, c), .002f)
                assertEquals(noise.at(v, 0f, c), noise.at(v, -1f, c), .002f)
            }
            // No step in the soft fields where they come round again; the third is grain.
            for (c in 0..1) {
                assertTrue(abs(noise.at(-.5f / 256f, v, c) - noise.at(.5f / 256f, v, c)) < .25f)
            }
        }
    }

    @Test
    fun thePaperIsLitByWhatIsLaidOnIt() {
        val maps = bakeMaps(200f, 240f, testBlocks(), bakeNoise())
        val colour = FloatArray(4)

        maps.lightA.sample(20f, 20f, colour)
        assertEquals(1f, colour[0], "open paper gets all the light there is")
        maps.lightB.sample(108f, 130f, colour)
        assertTrue(colour[2] < .6f, "film stops light: ${colour[2]}")
        maps.print.sample(20f, 120f, colour)
        assertEquals(1f, colour[0], "no words there")
        assertEquals(1f, colour[1], "coated")
        maps.print.sample(1f, 1f, colour)
        assertEquals(0f, colour[1], "bare margin")
    }

    @Test
    fun eachMessagesZoneHoldsItAndNoOther() {
        val zones = zonesOf(testBlocks(), 200f, 240f)

        fun holds(i: Int, x: Float, y: Float) =
            x > zones[i * 4] && x < zones[i * 4 + 2] && y > zones[i * 4 + 1] && y < zones[i * 4 + 3]

        assertTrue(holds(4, 108f, 130f))
        assertTrue(holds(5, 70f, 182f))
        for (i in listOf(3, 4, 5).map { it - 1 }) {
            for (other in listOf(3, 4, 5).map { it - 1 }) {
                if (i == other) continue
                val apart =
                    zones[i * 4 + 2] <= zones[other * 4] ||
                        zones[other * 4 + 2] <= zones[i * 4] ||
                        zones[i * 4 + 3] <= zones[other * 4 + 1] ||
                        zones[other * 4 + 3] <= zones[i * 4 + 1]
                assertTrue(apart, "zones $i and $other overlap")
            }
        }
        assertEquals(0f, zones[0] + zones[1] + zones[2] + zones[3], "no message, no zone")
    }

    @Test
    fun theFinishedPrintIsThePapersColourAtEveryPixel() {
        val noise = bakeNoise()
        val maps = bakeMaps(200f, 240f, testBlocks(), noise)
        for (left in listOf(1f, .4f)) {
            val covers = FloatArray(PaperLook.Zones) { 1f }.also { it[4] = left }
            val look =
                PaperLook(200f, 240f).also {
                    it.sun = .8f
                    it.front = frontAt(1f, 240f)
                    it.dry = 1f
                    it.moving = left < 1f
                    covers.copyInto(it.covers)
                }

            val picture = bakeFinished(maps, look.sun, covers, noise)

            val out = FloatArray(4)
            var worst = 0
            for (at in picture.pixels.indices) {
                paperAt(
                    (at % picture.width + .5f) / PrintPerUnit,
                    (at / picture.width + .5f) / PrintPerUnit,
                    look,
                    maps,
                    noise,
                    out,
                )
                val expected = argb(out[0], out[1], out[2], 1f)
                for (shift in listOf(0, 8, 16, 24)) {
                    val off = (picture.pixels[at] shr shift and 255) - (expected shr shift and 255)
                    worst = maxOf(worst, abs(off))
                }
            }
            assertTrue(worst <= 1, "cover $left: $worst of 255 off")
        }
    }

    @Test
    fun aPrintIsKeptForItsOwnMapsOnly() {
        val state = testState().apply { printed() }
        val noise = bakeNoise()
        val first = bakeMaps(200f, 240f, testBlocks(), noise)
        val second = bakeMaps(200f, 240f, testBlocks(), noise)

        assertEquals(state.printKey(first), state.printKey(first))
        assertNotEquals(state.printKey(first), state.printKey(second))
    }
}
