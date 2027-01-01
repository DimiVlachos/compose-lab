package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val Stages =
    listOf(29f, 50f, 68f).map { week ->
        if (week == 29f) CalendarStage(850f, 256f)
        else (600..1400).map { CalendarStage(411f, it.toFloat()) }.minBy { abs(it.week - week) }
    }

class PunchedCalendarGeometryTest {
    private fun near(expected: Float, actual: Float, within: Float, what: String = "") =
        assertTrue(abs(expected - actual) <= within, "$what expected $expected, was $actual")

    private fun creases(set: FoldSet, stage: CalendarStage = Portrait): List<Float> {
        val page = FoldedPage().fold(stage, 1f, set)
        return listOf(page[0].y) + (0 until page.size).map { page[it].y + page[it].dy }
    }

    @Test
    fun stackedCreasesLandAtTheirHeights() {
        val expected =
            mapOf(
                FoldSet.Weekly to listOf(0f, 1f, 0f, 1f, 0f, 1f, 0f),
                FoldSet.TwoWeeksFirst to listOf(0f, 1.5f, -.5f, 1.5f, 1f),
                FoldSet.TwoWeeksSecond to listOf(0f, 1f, 2.5f, .5f, 2f),
            )
        for ((set, weeks) in expected) {
            val heights = creases(set)
            assertEquals(weeks.size, heights.size)
            for (i in weeks.indices) {
                near(Portrait.y0 + weeks[i] * Portrait.week, heights[i], .01f, "$set $i")
            }
        }
    }

    @Test
    fun theFlatFirstWeekHasNoFoldIndex() {
        val page = FoldedPage().fold(Portrait, .5f, FoldSet.TwoWeeksSecond)

        assertEquals(listOf(-1, 0, 1, 2), (0 until page.size).map { page[it].foldIndex })
        assertEquals(0f, page[0].angle)
        assertEquals(0f, page[0].bow)
        assertEquals(0f, page[1].peek)
        val weekly = FoldedPage().fold(Portrait, .5f, FoldSet.Weekly)
        assertEquals((0..5).toList(), (0 until weekly.size).map { weekly[it].foldIndex })
    }

    @Test
    fun aPressOnThePunchRowGoesThroughItsWeeks() {
        val expected =
            mapOf(
                FoldSet.Weekly to listOf(0, 1, 2, 3, 4, 5),
                FoldSet.TwoWeeksFirst to listOf(0, 2, 4),
                FoldSet.TwoWeeksSecond to listOf(1, 3, 5),
            )
        for (stage in Stages + Portrait) {
            for ((set, weeks) in expected) {
                val hit = mutableListOf<Int>()
                punchThrough(stage, set, stage.middleOfRow(set.punchRow), FoldedPage()) {
                    hit += it.toInt()
                }
                assertEquals(weeks, hit.sorted(), "$set at week ${stage.week}")
            }
        }
    }

    @Test
    fun twoWeekFoldsFollowTheEventsWeek() {
        for (week in 0..5) {
            val expected = if (week % 2 == 1) FoldSet.TwoWeeksSecond else FoldSet.TwoWeeksFirst
            assertEquals(expected, FoldSet.of(everyOther = true, eventWeek = week))
            assertEquals(FoldSet.Weekly, FoldSet.of(everyOther = false, eventWeek = week))
        }
    }

    @Test
    fun solvingPutsTheHeldPaperUnderTheFinger() {
        val page = FoldedPage()
        for (stage in Stages) {
            for (set in FoldSet.entries) {
                for (row in listOf(3f, 4f, set.tailRow)) {
                    var last = Float.MAX_VALUE
                    for (i in 10..100) {
                        val f = i / 100f
                        val y = page.fold(stage, f, set).screenY(row)
                        // The layers' peek lifts the held point by a hair as the stack closes.
                        assertTrue(y <= last + .05f, "not monotonic $set $row $f")
                        last = y
                        val solved = solve(stage, set, y, row, page)
                        near(y, page.fold(stage, solved, set).screenY(row), .5f, "$set $row $f")
                    }
                }
            }
        }
    }

    @Test
    fun aSightLineFindsItsRowOnABentPanel() {
        val page = FoldedPage()
        val hit = PaperHit()
        var points = 0
        for (stage in Stages) {
            for (set in FoldSet.entries) {
                for (step in 0..50) {
                    page.fold(stage, step / 50f, set)
                    for (i in 0 until page.size) {
                        val panel = page[i]
                        for (j in 1..19) {
                            val t = j / 20f
                            val b = panel.bow * 4 * t * (1 - t)
                            val y = panel.y + panel.dy * t - sin(panel.angle) * b
                            val z = panel.z + panel.dz * t + cos(panel.angle) * b
                            val w = (CameraDistance + z) / CameraDistance
                            val sy = stage.cy + (y - stage.cy) / w + panel.peek
                            if (tall(stage, panel) < 1f) continue
                            assertTrue(page.sight(panel, stage.cx, sy, hit), "$set $step $i $t")
                            points++
                            val row = panel.from + (panel.to - panel.from) * t
                            // Where the bend shows the same height twice, the nearer one wins.
                            if (abs(hit.row - row) > 1e-3f) {
                                assertTrue(hit.w <= w, "$set $step $i $t: ${hit.row} for $row")
                            }
                        }
                    }
                }
            }
        }
        assertTrue(points > 30_000, "$points")
    }

    private fun tall(stage: CalendarStage, panel: FoldPanel): Float {
        val w = (CameraDistance + panel.z + panel.dz) / CameraDistance
        val top = stage.cy + (panel.y - stage.cy) / ((CameraDistance + panel.z) / CameraDistance)
        val bottom = stage.cy + (panel.y + panel.dy - stage.cy) / w
        return abs(bottom - top)
    }

    @Test
    fun lightGetsThroughOnlyWhereEveryLayerIsOpen() {
        val page = FoldedPage()
        val lights = Lights()
        for (set in FoldSet.entries) {
            val holes = punched(Portrait, set, Tuesday)
            val count = holes.count { it != null }

            lightsOf(page.fold(Portrait, 1f, set), holes, lights)
            assertEquals(1, lights.count, "$set stacked")
            assertTrue(lights[0].strength > .5f, "${lights[0].strength}")

            lightsOf(page.fold(Portrait, 0f, set), holes, lights)
            assertEquals(count, lights.count, "$set open")
            for (i in 0 until count) near(1f, lights[i].strength, .05f, "$set open")

            val last = assertNotNull(holes.lastOrNull { it != null })
            last.fill = 1f
            last.seam = 0f
            lightsOf(page.fold(Portrait, 1f, set), holes, lights)
            assertEquals(0, lights.count, "$set blocked")
        }
    }

    @Test
    fun nothingOverlaps() {
        for (stage in listOf(Portrait, CalendarStage(360f, 640f), CalendarStage(850f, 270f))) {
            for (scale in listOf(1f, 1.3f)) {
                val at = CalendarStage(stage.width, stage.height, fontScale = scale)
                val text =
                    listOf(
                        at.topBarTop to at.topBarTop + TopBarHeight,
                        at.titleTop to at.titleTop + TitleLine * at.fontScale,
                        at.whenTop to at.whenTop + TextLine * at.fontScale,
                        at.ruleTop to at.ruleTop + TextLine * at.fontScale,
                    )
                val foot =
                    listOf(
                        at.hintTop to at.hintTop + TextLine * at.fontScale,
                        at.footTop + 2 to at.footTop + 46,
                    )
                val page = at.lampTop to at.lampBottom
                val column = if (at.wide) text + foot else text + page + foot
                for (i in 1 until column.size) {
                    assertTrue(
                        column[i].first >= column[i - 1].second - 1.5f,
                        "${at.width}x${at.height} at $scale: $column",
                    )
                }
                assertTrue(column.first().first >= 0f && column.last().second <= at.height)
                assertTrue(page.first >= 0f && page.second <= at.height, "$page")
                assertTrue(at.lampLeft >= 0f && at.lampRight <= at.width)
                if (at.wide) assertTrue(at.lampLeft >= at.textRight, "page over the text")
                assertTrue(at.ledge - at.y0 >= 6 * at.week)
            }
        }
    }

    @Test
    fun theWideStageKeepsItsWeeksTall() {
        val wide = CalendarStage(850f, 270f)

        assertTrue(wide.week >= 29f)
        assertEquals(36f, wide.header)
        assertEquals(26f, wide.ledgeHeight)
        assertTrue(wide.textRight - wide.textLeft >= 270f)
    }

    @Test
    fun aPortraitWeekStaysBetween34And68() {
        assertEquals(68f, CalendarStage(411f, 1400f).week)
        assertEquals(34f, CalendarStage(360f, 420f).week)
    }
}
