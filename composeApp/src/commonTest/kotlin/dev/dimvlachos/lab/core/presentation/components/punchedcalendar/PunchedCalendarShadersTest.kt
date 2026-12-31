package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import kotlin.math.floor
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PunchedCalendarShadersTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val stage = Small

    private fun lit(): LitPainter =
        LitPainter(
            assertNotNull(compilePixelShader(PaneShader), "the lamp compiles"),
            assertNotNull(compilePixelShader(SheetShader), "the sheet compiles"),
            assertNotNull(compilePixelShader(GlowShader), "the glow compiles"),
        )

    private fun LitPainter.picture(
        scene: PageScene,
        colors: PunchedCalendarColors = BluePaper,
        art: PageArt? = null,
    ): IntArray = rendered { draw(stage, scene, art, colors, 1f) }

    private fun isLamp(pixel: Int) = red(pixel) > 100

    private fun isPaper(pixel: Int) = red(pixel) < 60 && blue(pixel) > 60

    // Whether the geometry says there is paper at this point.
    private fun covered(scene: PageScene, x: Float, y: Float): Boolean {
        if (y >= stage.top && y <= stage.y0) return true
        val hit = PaperHit()
        return (0 until scene.page.size).any { scene.page.sight(scene.page[it], x, y, hit) }
    }

    @Test
    fun theThreeShadersCompile() {
        lit()
    }

    @Test
    fun thePaperEndsWhereTheGeometrySaysAndNoLampLeaksAtACrease() {
        val painter = lit()
        for (set in FoldSet.entries) {
            val poses = if (set == FoldSet.Weekly) (1..40).map { it / 40f } else listOf(.3f, .62f)
            for (f in poses) {
                val scene = pose(stage, f, set)
                val pixels = painter.picture(scene)
                var x = stage.pageLeft + 9
                while (x < stage.pageLeft + stage.pageWidth - 9) {
                    val px = floor(x) + .5f
                    for (row in stage.top.toInt() + 2 until SurfaceHeight) {
                        val py = row + .5f
                        val pixel = pixels.at(px, py)
                        // A pixel the paper's edge only crosses is part lamp, as it should be.
                        if (covered(scene, px, py - .5f) && covered(scene, px, py + .5f)) {
                            assertTrue(!isLamp(pixel), "lamp through $set f $f at $px $py")
                        } else if (
                            !covered(scene, px, py - 1.3f) && !covered(scene, px, py + 1.3f)
                        ) {
                            assertTrue(!isPaper(pixel), "paper past $set f $f at $px $py")
                        }
                    }
                    x += 23
                }
            }
        }
    }

    @Test
    fun thePrintStaysPutAsThePageStartsAndEndsItsFold() = withPrint { measurer, fonts ->
        val painter = lit()
        val ink = bakePageInk(stage, 1f, measurer, fonts, PrintedWords)
        val art = PageArt(ink, 1f, bakeTool(1f), bakeDotSheet())
        fun inked(f: Float): Set<Int> {
            val pixels = painter.picture(pose(stage, f), WhitePaper, art)
            return pixels.indices
                .filter {
                    val y = it / SurfaceWidth
                    val x = it % SurfaceWidth
                    y > stage.top + 2 &&
                        y < stage.y0 + stage.week - 3 &&
                        x > stage.pageLeft + 2 &&
                        x < stage.pageLeft + stage.pageWidth - 2 &&
                        red(pixels[it]) < 70
                }
                .toSet()
        }
        val flat = inked(0f)
        assertTrue(flat.size > 200, "the print is there: ${flat.size}")
        fun near(pixel: Int, set: Set<Int>) =
            (-1..1).any { dy -> (-1..1).any { pixel + dy * SurfaceWidth + it in set } }
        for (f in listOf(1e-5f, 1e-3f, 1 - 1e-3f, 1f)) {
            val now = inked(f)
            val lost = flat.count { !near(it, now) }
            val added = now.count { !near(it, flat) }
            assertTrue(lost <= flat.size / 100 && added <= flat.size / 100, "f $f: $lost, $added")
        }
    }

    @Test
    fun aHoleShowsTheLampAndOnlyInItsOwnWeek() {
        val painter = lit()
        for (set in FoldSet.entries) {
            val scene = pose(stage, 0f, set)
            scene.punchOpen(stage, 2, 3)
            val pixels = painter.picture(scene)
            for (week in 0 until January2027.Weeks) {
                val pixel = pixels.at(stage.colX(3), stage.y0 + (week + .5f) * stage.week)
                if (week == 2) assertTrue(isLamp(pixel), "$set: no hole")
                else assertTrue(isPaper(pixel), "$set: a hole in week $week")
            }
        }
    }

    @Test
    fun theNextPanelShowsThroughAHoleWhileThePageFolds() {
        val painter = lit()
        val hit = PaperHit()
        val at = Projected()
        val found =
            (19 downTo 10)
                .map { pose(stage, it / 20f) }
                .first { scene ->
                    scene.page.onPaper(stage.colX(3), .5f, at)
                    scene.page.sight(scene.page[1], at.x, at.y, hit) && hit.edge > stage.holeRadius
                }
        found.punchOpen(stage, 0, 3)
        found.page.onPaper(stage.colX(3), .5f, at)
        val pixel = painter.picture(found).at(at.x, at.y)
        assertTrue(isPaper(pixel), "f ${found.f}: ${red(pixel)} ${blue(pixel)}")
    }

    @Test
    fun anOldWeeklyHoleOnATwoWeekCreaseStaysWhole() {
        val painter = lit()
        val at = Projected()
        for (f in listOf(0f, .3f, .6f)) {
            val scene = pose(stage, f, FoldSet.TwoWeeksFirst)
            scene.punchOpen(stage, 1, 3)
            val pixels = painter.picture(scene)
            for (side in listOf(-.35f, .35f)) {
                val row = 1.5f + side * stage.holeRadius / stage.week
                scene.page.onPaper(stage.colX(3), row, at)
                assertTrue(isLamp(pixels.at(at.x, at.y)), "f $f, side $side")
            }
        }
    }

    @Test
    fun theFlatFirstWeekOfTwoWeekFoldsKeepsItsPrintAndHoles() = withPrint { measurer, fonts ->
        val painter = lit()
        val ink = bakePageInk(stage, 1f, measurer, fonts, PrintedWords)
        val art = PageArt(ink, 1f, bakeTool(1f), bakeDotSheet())
        fun week(f: Float): IntArray {
            val scene = pose(stage, f, FoldSet.TwoWeeksSecond)
            scene.punchOpen(stage, 0, 3)
            val pixels = painter.picture(scene, WhitePaper, art)
            return IntArray(SurfaceWidth) { x ->
                (stage.y0.toInt() + 4 until (stage.y0 + stage.week).toInt() - 4).count {
                    red(pixels[it * SurfaceWidth + x]) < 70
                }
            }
        }
        val open = week(0f)
        val folded = week(.5f)
        assertTrue(open.sum() > 60, "there is print: ${open.sum()}")
        assertTrue(open.indices.sumOf { kotlin.math.abs(open[it] - folded[it]) } < open.sum() / 10)
        val scene = pose(stage, .5f, FoldSet.TwoWeeksSecond)
        scene.punchOpen(stage, 0, 3)
        val pixel = painter.picture(scene).at(stage.colX(3), stage.y0 + .5f * stage.week)
        assertTrue(isLamp(pixel), "the hole")
    }

    @Test
    fun allFortyTwoLightsRenderWithoutBlowingOut() {
        val painter = lit()
        for (colors in listOf(PunchedCalendarColors.Light, PunchedCalendarColors.Dark)) {
            val scene = pose(stage, 0f)
            for (index in 0 until January2027.Cells) {
                val cell = CalendarCell.of(index)
                scene.punchOpen(stage, cell.week, cell.day)
            }
            scene.lamp = 1f
            assertTrue(scene.lights.count == January2027.Cells, "lights ${scene.lights.count}")
            val pixels = painter.picture(scene, colors)
            for (y in stage.top.toInt() + 1 until stage.ledge.toInt() - 1) {
                for (x in
                    stage.pageLeft.toInt() + 1 until
                        (stage.pageLeft + stage.pageWidth).toInt() - 1) {
                    val pixel = pixels[y * SurfaceWidth + x]
                    assertTrue(
                        pixel and 0xFFFFFF != 0 && pixel and 0xFFFFFF != 0xFFFFFF,
                        "${colors.dark} at $x $y: ${pixel.toUInt().toString(16)}",
                    )
                }
            }
        }
    }

    @Test
    fun theGlowStaysByItsHoleAllTheWayThroughTheFold() {
        val painter = lit()
        for (f in listOf(0f, .5f, 1f)) {
            val bare = painter.picture(pose(stage, f))
            val scene = pose(stage, f)
            // Every layer, or the stack would hide the light.
            for (week in 0 until January2027.Weeks) scene.punchOpen(stage, week, 3)
            assertTrue(scene.lights.count > 0, "f $f: nothing is lit")
            val punched = painter.picture(scene)
            val far = (stage.pageLeft + 12).toInt()
            for (y in stage.top.toInt() until stage.ledge.toInt()) {
                val was = bare[y * SurfaceWidth + far]
                val now = punched[y * SurfaceWidth + far]
                assertTrue(kotlin.math.abs(red(was) - red(now)) <= 3, "f $f at $y: ${red(now)}")
            }
        }
    }
}
