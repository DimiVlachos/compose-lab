package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloudSteamScenesTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun theRngIsThePrototypesParkMiller() {
        val r = CloudSteamScenes.parkMiller(1)
        assertEquals(16807.0 / 2147483647.0, r(), 1e-12)
        assertEquals(282475249.0 / 2147483647.0, r(), 1e-12)
    }

    @Test
    fun aSceneIsTheSamePaintingEveryTime() {
        for (kind in CloudSteamScenes.Kinds.indices) {
            val a = CloudSteamScenes.painted(kind, seed = kind + 1, size = 96f, scale = 1f)
            val b = CloudSteamScenes.painted(kind, seed = kind + 1, size = 96f, scale = 1f)
            assertContentEquals(a, b, CloudSteamScenes.Kinds[kind])
            assertTrue(a.any { it != 0 }, CloudSteamScenes.Kinds[kind])
        }
    }

    @Test
    fun everyPaintedPhotoGivesThreeSteamColours() {
        for (cell in 0 until 24) {
            val kind = CloudSteamScenes.Order[cell]
            val pixels = CloudSteamScenes.painted(kind, seed = cell + 1, size = 96f, scale = 1f)
            assertEquals(3, CloudSteamScenes.pickColors(pixels, 96).size)
        }
    }

    // Painted scenes rasterize a little differently on each platform, which can tip a photo with
    // few hues into the fallback, so the hue spread is checked on fixed pixels.
    @Test
    fun aManyHuedPhotoGivesThreeSteamColoursFarApartInHue() {
        val px = 96
        val patches = intArrayOf(0xD8452E, 0x3FA34D, 0x3B6FD1, 0x808080)
        val pixels = IntArray(px * px) { 0xFF shl 24 or patches[(it % px) * patches.size / px] }
        val cols = CloudSteamScenes.pickColors(pixels, px)
        assertEquals(3, cols.size)
        for (i in 0 until 3) for (j in i + 1 until 3) {
            val d = abs(hue(cols[i]) - hue(cols[j]))
            assertTrue(min(d, 360f - d) > 35f, "${hue(cols[i])} and ${hue(cols[j])}")
        }
    }

    @Test
    fun aOneFamilyPhotoStillGivesThreeSteamColours() {
        val px = 96
        val patches = intArrayOf(0xC8642E, 0xB8562A, 0xD9783A)
        val pixels = IntArray(px * px) { 0xFF shl 24 or patches[(it % px) * patches.size / px] }
        assertEquals(3, CloudSteamScenes.pickColors(pixels, px).size)
    }

    private fun hue(rgb: Int): Float {
        val r = (rgb shr 16 and 255) / 255f
        val g = (rgb shr 8 and 255) / 255f
        val b = (rgb and 255) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        if (d < .02f) return 0f
        var h =
            when (mx) {
                r -> ((g - b) / d) % 6f
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            } * 60f
        if (h < 0f) h += 360f
        return h
    }
}
