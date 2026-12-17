package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloudSteamScenesTest {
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

    // Mesa, canyon and coast are painted in one warm family, so the prototype's pickCols has no
    // three hues 35° apart in them and takes its fallback.
    @Test
    fun everyManyHuedPhotoGivesThreeSteamColoursFarApartInHue() {
        val oneFamily = setOf("mesa", "canyon", "coast")
        for (cell in 0 until 24) {
            val kind = CloudSteamScenes.Order[cell]
            val pixels = CloudSteamScenes.painted(kind, seed = cell + 1, size = 96f, scale = 1f)
            val cols = CloudSteamScenes.pickColors(pixels, 96)
            assertEquals(3, cols.size)
            if (CloudSteamScenes.Kinds[kind] in oneFamily) continue
            for (i in 0 until 3) for (j in i + 1 until 3) {
                val d = abs(hue(cols[i]) - hue(cols[j]))
                assertTrue(
                    min(d, 360f - d) > 35f,
                    "cell $cell (${CloudSteamScenes.Kinds[kind]}): ${hue(cols[i])} and ${hue(cols[j])}",
                )
            }
        }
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
