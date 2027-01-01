package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal val lightTone =
    ButterTone(
        ground = floatArrayOf(.984f, .98f, .969f),
        ink = floatArrayOf(.129f, .106f, .082f),
        warm = false,
    )

internal val meltSteps = (0..20).map { it * .05f }

internal val trip = (0..9).map { it / 9f }

internal val seeds = listOf(0, 1, 7)

// No triangle faces the other way than the sheet they make up. Where a caller allows some, the
// drawing being ported folds slivers of that size by itself.
internal fun assertNotTurnedOver(
    positions: FloatArray,
    indices: ShortArray,
    what: String,
    slack: Float = .01f,
) {
    var total = 0f
    var worst = 0f
    var best = 0f
    for (i in indices.indices step 3) {
        val a = indices[i] * 2
        val b = indices[i + 1] * 2
        val c = indices[i + 2] * 2
        val area =
            ((positions[b] - positions[a]) * (positions[c + 1] - positions[a + 1]) -
                (positions[c] - positions[a]) * (positions[b + 1] - positions[a + 1])) / 2
        total += area
        worst = min(worst, area)
        best = max(best, area)
    }
    val against = if (total >= 0) -worst else best
    assertTrue(against <= slack, "$what: a triangle of $against dp2 is turned over")
}

class ButterMeshTest {
    @Test
    fun atRestTheCornersCoverTheRowAndNoMore() {
        val mesh = ButterMesh()
        mesh.set(posed(), butterNoise, lightTone)

        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (i in 0 until ButterColumns * ButterRings) {
            left = min(left, mesh.positions[i * 2])
            right = max(right, mesh.positions[i * 2])
            top = min(top, mesh.positions[i * 2 + 1])
            bottom = max(bottom, mesh.positions[i * 2 + 1])
        }
        assertEquals(8f, left, .5f)
        assertEquals(352f, right, .5f)
        assertEquals(130f, top, .5f)
        assertEquals(192f, bottom, .5f)
    }

    @Test
    fun atRestEveryCornerIsTheGroundsColour() {
        val mesh = ButterMesh()
        mesh.set(posed(), butterNoise, lightTone)

        for (i in ButterColumns until ButterColumns * ButterRings) {
            assertEquals(0xFBFAF7, mesh.base[i] and 0xFFFFFF, "corner $i")
        }
    }

    @Test
    fun noTriangleOfThePatTurnsOver() {
        val mesh = ButterMesh()
        for (row in seeds) {
            for (m in meltSteps) {
                mesh.set(posed(f = 1f, m = m, row = row), butterNoise, lightTone)
                assertNotTurnedOver(mesh.positions, ButterMesh.All, "melt $m, row $row", 3.6f)
            }
            for (f in trip) {
                mesh.set(posed(f = f, dx = -130f * (1 - f), row = row), butterNoise, lightTone)
                assertNotTurnedOver(mesh.positions, ButterMesh.All, "trip $f, row $row", 2.1f)
            }
        }
    }

    @Test
    fun thePicturesLieOnTheNameAtRest() {
        val mesh = ButterMesh()
        val shape = posed()
        mesh.set(shape, butterNoise, lightTone)

        for (i in ButterColumns * 5 until ButterColumns * ButterRings) {
            val x = mesh.positions[i * 2]
            val y = mesh.positions[i * 2 + 1]
            val u = (x - (shape.cx - 86f - 80f)) * 2
            val v = (y - (shape.cy - 10f - 18f)) * 2
            assertTrue(abs(mesh.inkUv[i * 2] - u) < .02f, "${mesh.inkUv[i * 2]} at $u")
            assertTrue(abs(mesh.inkUv[i * 2 + 1] - v) < .02f, "${mesh.inkUv[i * 2 + 1]} at $v")
        }
    }

    @Test
    fun theCornersAreWrittenIntoTheSameArrays() {
        val mesh = ButterMesh()
        mesh.set(posed(f = 1f), butterNoise, lightTone)
        val positions = mesh.positions
        val colours = mesh.base

        mesh.set(posed(f = 1f, m = .5f), butterNoise, lightTone)

        assertSame(positions, mesh.positions)
        assertSame(colours, mesh.base)
    }

    @Test
    fun noTriangleOfTheShadeTurnsOver() {
        val shade = ButterShade()
        for (row in seeds) {
            for (m in meltSteps) {
                val shape = posed(f = 1f, m = m, row = row)
                if (!shape.live) continue
                shade.set(shape)
                assertShade(shade, "melt $m, row $row", contact = 2.4f, glow = 16.5f)
            }
            for (f in trip) {
                shade.set(posed(f = f, row = row))
                assertShade(shade, "trip $f, row $row", contact = .01f, glow = .75f)
            }
        }
    }

    private fun assertShade(shade: ButterShade, what: String, contact: Float, glow: Float) {
        if (shade.shadowShows) {
            assertNotTurnedOver(shade.shadow, ButterShade.Rings, "shadow, $what")
            assertNotTurnedOver(shade.core, ButterShade.Fan, "shadow's middle, $what")
        }
        if (shade.onPanShows) {
            assertNotTurnedOver(shade.contact, ButterShade.Rings, "contact, $what", contact)
            assertNotTurnedOver(shade.glow, ButterShade.Rings, "glow, $what", glow)
        }
    }
}
