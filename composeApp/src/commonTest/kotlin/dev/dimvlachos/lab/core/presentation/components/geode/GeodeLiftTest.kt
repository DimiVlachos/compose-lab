package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Open = geodePose(1f, ReferenceLayout)
private val Photo = geodeLiftRect(ReferenceLayout.area, 1f)
private const val Points = 64

class GeodeLiftTest {
    private fun lift(index: Int, u: Float) = geodeLift(Open, index, u, Photo, 1f)

    // Where the outline lands on screen.
    private fun GeodeLiftPose.onScreen(): List<Offset> {
        val points = FloatArray(Points * 2)
        outline(points)
        return List(Points) { toScreen(points[2 * it], points[2 * it + 1]) }
    }

    @Test
    fun itStartsAsTheCrystal() {
        for (index in 0 until 10) {
            val lift = lift(index, 0f)
            val crystal = GeodeShape.crystals[index]
            val points = FloatArray(Points * 2)
            lift.outline(points)

            assertTrue((lift.center - Open.toScreen(crystal.center)).getDistance() < .01f)
            for (i in 0 until Points) {
                val face = crystal.center + Offset(points[2 * i], points[2 * i + 1]) / Open.unit

                // The flat front's cuts and the width of the sides around it.
                assertEquals(GeodeBevel, crystal.reach(face), .002f, "crystal $index, point $i")
            }
        }
    }

    @Test
    fun itEndsAsThePhotosRoundedRectangle() {
        for (index in 0 until 10) {
            val lift = lift(index, 1f)

            assertTrue((lift.center - Photo.center).getDistance() < .01f)
            assertEquals(Photo.width, lift.size.width, .01f)
            assertEquals(Photo.height, lift.size.height, .01f)
            assertEquals(1f, lift.squash, .0001f)
            for (point in lift.onScreen()) {
                val x = abs(point.x - Photo.center.x) - Photo.width / 2 + 14f
                val y = abs(point.y - Photo.center.y) - Photo.height / 2 + 14f
                val out = hypot(max(x, 0f), max(y, 0f)) + min(max(x, y), 0f) - 14f

                assertTrue(abs(out) < .1f, "crystal $index: $point is $out off")
            }
        }
    }

    @Test
    fun theOutlineChangesInSmallSteps() {
        for (index in 0 until 10) {
            var before = lift(index, 0f).onScreen()
            for (step in 1..102) {
                val now = lift(index, step / 100f).onScreen()
                for (i in 0 until Points) {
                    val moved = (now[i] - before[i]).getDistance()

                    assertTrue(moved < 12f, "crystal $index at u ${step / 100f}: $moved dp")
                }
                before = now
            }
        }
    }

    @Test
    fun theFullPhotoTakesOverByThreeTenths() {
        assertEquals(0f, geodeFullShare(0f))
        assertEquals(1f, geodeFullShare(.3f))
        assertEquals(1f, geodeFullShare(1f))
        for (step in 1..30) {
            assertTrue(geodeFullShare(step / 100f) >= geodeFullShare((step - 1) / 100f))
        }
    }
}
