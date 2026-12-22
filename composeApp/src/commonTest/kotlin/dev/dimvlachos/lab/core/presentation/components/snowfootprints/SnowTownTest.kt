package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal val testNames =
    SnowTownNames(
        streets = listOf("MAPLE ST", "ELM ST", "MILL RD", "COURT ST", "LIBRARY LN"),
        green = "Town Green",
    )

class SnowTownTest {
    // Phones, a short phone, a landscape stage (900 wide leaves a 600 x 270 map) and a tablet.
    private val stages =
        listOf(411f to 731f, 427f to 844f, 360f to 640f, 900f to 270f, 800f to 1200f)

    private fun eachTown(check: (SnowTown, String) -> Unit) {
        for ((w, h) in stages) check(snowTown(w, h, testNames), "${w}x$h")
    }

    private fun SnowTown.onStage(p: Offset) = Offset(p.x - SnowMapMargin, p.y - SnowMapMargin)

    private fun SnowTown.inVisibleMap(p: Offset) =
        p.x > 14f && p.x < areaWidth - 14f && p.y > top + 12f && p.y < bottom

    @Test
    fun aWideStageGivesTheMapWhatTheColumnLeaves() {
        val town = snowTown(900f, 270f, testNames)

        assertTrue(town.wide)
        assertEquals(600f, town.areaWidth)
        assertEquals(12f, town.top)
        assertEquals(258f, town.bottom)
        assertEquals(712, town.mapWidth)
        assertEquals(382, town.mapHeight)
    }

    @Test
    fun aPortraitStageHasTheHeaderAboveAndTheCardBelow() {
        val town = snowTown(427f, 844f, testNames)

        assertEquals(58f, town.top)
        assertEquals(702f, town.bottom)
        assertEquals(Offset(351f, 666f), town.brushHome)
    }

    @Test
    fun theTrailsEndYouAndTheRestingBrushAreInTheVisibleMap() = eachTown { town, stage ->
        val end = town.trail.at(town.trail.length)

        assertTrue(town.inVisibleMap(town.onStage(Offset(end.x, end.y))), "$stage end")
        assertTrue(town.inVisibleMap(town.onStage(town.you)), "$stage you")
        assertTrue(town.inVisibleMap(town.brushHome), "$stage brush")
    }

    @Test
    fun neighbouringPrintsStayApart() = eachTown { town, stage ->
        val count = ((town.trail.length - 10f) / town.stride).toInt() + 1
        val prints = List(count) { town.printAt(it) }

        for (i in 1 until count) {
            val gap = hypot(prints[i].x - prints[i - 1].x, prints[i].y - prints[i - 1].y)
            assertTrue(gap > town.halfBoot * 1.1f, "$stage print $i: $gap")
            assertEquals(-prints[i - 1].side, prints[i].side)
        }
    }

    @Test
    fun nothingStandsUnderTheRestingBrush() = eachTown { town, stage ->
        val x = town.brushHome.x + SnowMapMargin
        val y = town.brushHome.y + SnowMapMargin

        for (q in town.houses) {
            assertTrue(abs(q.x - x) > 30f + q.h / 2 || abs(q.y - y) > 34f + q.h / 2, "$stage house")
        }
        for (q in town.trees) {
            assertTrue(abs(q.x - x) > 30f + q.r || abs(q.y - y) > 34f + q.r, "$stage tree")
        }
        for (q in town.labels) {
            val w = if (q.vertical) 8f else 40f
            val h = if (q.vertical) 44f else 8f
            assertTrue(abs(q.x - x) > 30f + w || abs(q.y - y) > 34f + h, "$stage ${q.text}")
        }
    }

    @Test
    fun noHouseStandsOnAStreetOrAName() = eachTown { town, stage ->
        assertTrue(town.houses.isNotEmpty())
        for (q in town.houses) {
            for (s in town.streets) {
                val nx = s.b.x - s.a.x
                val ny = s.b.y - s.a.y
                val d = abs((q.x - s.a.x) * ny - (q.y - s.a.y) * nx) / hypot(nx, ny)
                assertTrue(d > 15f + q.h / 2, "$stage house on ${s.name}: $d")
            }
            for (l in town.labels) {
                val w = if (l.vertical) 11f else 42f
                val h = if (l.vertical) 46f else 11f
                assertTrue(abs(q.x - l.x) > w || abs(q.y - l.y) > h, "$stage house on ${l.text}")
            }
        }
    }

    @Test
    fun atEveryPanTheBrushStaysOnScreenAndClearOfTheCard() = eachTown { town, stage ->
        // The card's top edge in portrait; in a wide stage the card is beside the map.
        val lowest = if (town.wide) town.height else town.height - 130f
        val rightmost = town.areaWidth
        for (dx in listOf(-40f, 0f, 40f)) {
            for (dy in listOf(-40f, 0f, 40f)) {
                val x = town.brushHome.x + dx
                val y = town.brushHome.y + dy
                assertTrue(x > 0f && x < rightmost, "$stage pan $dx,$dy: x $x")
                assertTrue(y > 0f && y < lowest, "$stage pan $dx,$dy: y $y")
            }
        }
    }

    @Test
    fun theSameStageLaysOutTheSameTown() {
        val a = snowTown(427f, 844f, testNames)
        val b = snowTown(427f, 844f, testNames)

        assertEquals(a.houses.map { it.x to it.y }, b.houses.map { it.x to it.y })
        assertEquals(a.trees.map { it.x to it.y }, b.trees.map { it.x to it.y })
        assertEquals(a.trail.length, b.trail.length)
    }

    @Test
    fun theTownIsThePrototypes() {
        val town = snowTown(427f, 844f, testNames)

        // Counts from the prototype's own town() and plan(), with the native top and brush spot.
        assertEquals(PrototypeHouses, town.houses.size)
        assertEquals(PrototypeTrees, town.trees.size)
        assertEquals(PrototypeTrail, town.trail.length, .5f)
    }

    private companion object {
        const val PrototypeHouses = 90
        const val PrototypeTrees = 78
        const val PrototypeTrail = 1134.36f
    }
}
