package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The prototype's page at 427 × 844, in its own units: the layout the reference means were taken
// in.
internal val ReferenceLayout =
    GeodeLayout(
        cell = Rect(Offset(219.5f, 326f), Size(191.5f, 178f)),
        area = Rect(Offset(8f, 104f), Size(411f, 660f)),
        restUnit = geodeRestUnit(Size(191.5f, 178f)),
        openUnit = geodeOpenUnit(areaWidth = 411f, dp = 1f),
        cellRadius = 14f,
        areaRadius = 24f,
    )

private fun assertClose(expected: Float, actual: Float, within: Float, what: String) =
    assertTrue(abs(expected - actual) <= within, "$what is $actual, not $expected")

class GeodePoseTest {
    @Test
    fun aPointOfTheFaceComesBackFromTheScreen() {
        for (step in 2..10) {
            val pose = geodePose(step / 10f, ReferenceLayout)
            for (x in -4..4) {
                for (y in -7..7) {
                    val face = Offset(x * .25f, y * .2f)
                    val back = pose.toFace(pose.toScreen(face))

                    assertClose(face.x, back.x, .001f, "x at o ${pose.open}")
                    assertClose(face.y, back.y, .001f, "y at o ${pose.open}")
                }
            }
        }
    }

    @Test
    fun thePoseNeverJumps() {
        var last = geodePose(0f, ReferenceLayout)
        for (step in 1..1100) {
            val pose = geodePose(step / 1000f, ReferenceLayout)

            assertTrue(abs(pose.grow - last.grow) < .01f, "grow at ${pose.open}")
            assertTrue(abs(pose.hinge - last.hinge) < .01f, "hinge at ${pose.open}")
            assertTrue(abs(pose.tilt - last.tilt) < .002f, "tilt at ${pose.open}")
            assertTrue(abs(pose.unit - last.unit) < 1f, "unit at ${pose.open}")
            assertTrue((pose.center - last.center).getDistance() < 2f, "centre at ${pose.open}")
            assertTrue(abs(pose.tile.left - last.tile.left) < 3f, "tile at ${pose.open}")
            assertTrue(abs(pose.tile.height - last.tile.height) < 8f, "tile at ${pose.open}")
            assertTrue(abs(pose.radius - last.radius) < .2f, "radius at ${pose.open}")
            last = pose
        }
    }

    @Test
    fun theTileStartsAsTheCellAndEndsAsTheArea() {
        val closed = geodePose(0f, ReferenceLayout)
        val open = geodePose(1f, ReferenceLayout)

        assertEquals(ReferenceLayout.cell, closed.tile)
        assertEquals(ReferenceLayout.area, open.tile)
        assertEquals(14f, closed.radius)
        assertEquals(24f, open.radius)
    }

    @Test
    fun thePoseIsThePrototypes() {
        class Expected(
            val o: Float,
            val tile: FloatArray,
            val center: Offset,
            val unit: Float,
            val tilt: Float,
            val hinge: Float,
            val grow: Float,
        )
        val expected =
            listOf(
                Expected(
                    0f,
                    floatArrayOf(219.5f, 326f, 191.5f, 178f),
                    Offset(315.25f, 415f),
                    60.3225f,
                    -.15f,
                    0f,
                    0f,
                ),
                Expected(
                    .12f,
                    floatArrayOf(214.3756f, 320.6212f, 196.81823f, 189.6783f),
                    Offset(312.78472f, 415.46035f),
                    63.21113f,
                    -.14089f,
                    .27954f,
                    .02423f,
                ),
                Expected(
                    .45f,
                    floatArrayOf(134.88174f, 237.18083f, 279.31895f, 370.84162f),
                    Offset(274.54121f, 422.60164f),
                    108.02198f,
                    -.06101f,
                    .9132f,
                    .40009f,
                ),
                Expected(
                    1f,
                    floatArrayOf(8f, 104f, 411f, 660f),
                    Offset(213.5f, 434f),
                    179.54545f,
                    0f,
                    1.43117f,
                    1f,
                ),
            )
        for (it in expected) {
            val pose = geodePose(it.o, ReferenceLayout)

            assertClose(it.tile[0], pose.tile.left, .01f, "left at ${it.o}")
            assertClose(it.tile[1], pose.tile.top, .01f, "top at ${it.o}")
            assertClose(it.tile[2], pose.tile.width, .01f, "width at ${it.o}")
            assertClose(it.tile[3], pose.tile.height, .01f, "height at ${it.o}")
            assertClose(it.center.x, pose.center.x, .01f, "centre x at ${it.o}")
            assertClose(it.center.y, pose.center.y, .01f, "centre y at ${it.o}")
            assertClose(it.unit, pose.unit, .01f, "unit at ${it.o}")
            assertClose(it.tilt, pose.tilt, .0001f, "tilt at ${it.o}")
            assertClose(it.hinge, pose.hinge, .0001f, "hinge at ${it.o}")
            assertClose(it.grow, pose.grow, .0001f, "grow at ${it.o}")
        }
    }

    @Test
    fun rockingTiltsOnlyAClosedStone() {
        assertClose(-.05f, geodePose(0f, ReferenceLayout, rock = .1f).tilt, .0001f, "closed")
        assertClose(0f, geodePose(1f, ReferenceLayout, rock = .1f).tilt, .0001f, "open")
    }

    @Test
    fun theMiddleOfEachCrystalHitsThatCrystal() {
        val slop = 6f / geodePose(1f, ReferenceLayout).unit
        for (step in listOf(4, 7, 10)) {
            val pose = geodePose(step / 10f, ReferenceLayout)

            GeodeShape.crystals.forEachIndexed { i, crystal ->
                assertEquals(i, pose.crystalAt(pose.toScreen(crystal.center), slop), "o $step")
            }
        }
    }

    @Test
    fun aTouchCountsWithinItsSlopOfACrystalAndNotBeyond() {
        val pose = geodePose(1f, ReferenceLayout)
        val crystal = GeodeShape.crystals[1]
        var y = crystal.center.y
        while (crystal.reach(Offset(crystal.center.x, y)) < 0f) y -= .001f
        val outside = pose.toScreen(Offset(crystal.center.x, y - .03f))

        assertEquals(1, pose.crystalAt(outside, slop = .05f))
        assertEquals(-1, pose.crystalAt(outside, slop = .01f))
        assertEquals(-1, pose.crystalAt(pose.toScreen(Offset.Zero), slop = .03f), "the hinge")
    }

    @Test
    fun theOutlineLiesOnTheStone() {
        val outline = GeodeShape.outline(points = 64)

        assertEquals(64, outline.size)
        for (rim in outline) assertClose(1f, GeodeShape.rho(rim.x, 0f, rim.y), .001f, "rho")
        assertTrue(outline.maxOf { hypot(it.x, it.y) } in .9f..1.1f)
    }

    @Test
    fun theStoneHasTenCrystalsFiveInEachHalf() {
        assertEquals(10, GeodeShape.crystals.size)
        assertEquals(5, GeodeShape.crystals.count { it.half == 0 && it.center.y < 0f })
        assertEquals(5, GeodeShape.crystals.count { it.half == 1 && it.center.y > 0f })
        assertTrue(GeodeShape.crystals.all { it.planes.size == 24 })
        assertEquals(44, GeodeShape.sparks.size)
    }
}
