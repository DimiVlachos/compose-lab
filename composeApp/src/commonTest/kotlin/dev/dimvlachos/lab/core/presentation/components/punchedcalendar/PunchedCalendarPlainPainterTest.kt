package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PunchedCalendarPlainPainterTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val stage = Small

    private fun withArt(check: (PlainArt) -> Unit) = withPrint { measurer, fonts ->
        val pages = bakePlainPages(stage, 1f, measurer, fonts, PrintedWords, BluePaper)
        check(bakePlainArt(stage, 1f, pages, BluePaper))
    }

    private fun PlainArt.cut(scene: PageScene) =
        bakeCutPages(stage, this, settledHoles(scene.holes))

    private fun PlainArt.picture(scene: PageScene, cut: CutPages? = null): IntArray = rendered {
        with(PlainPainter()) { draw(stage, scene, this@picture, BluePaper, 1f, cut) }
    }

    // With the settled holes clipped out of the paper, then with them baked into it.
    private fun PlainArt.bothPictures(scene: PageScene): List<Pair<String, IntArray>> =
        listOf("clipped" to picture(scene), "baked" to picture(scene, cut(scene)))

    // With no sprites, what shows in a hole is the lamp's picture alone.
    private fun PlainArt.bare(
        core: ImageBitmap = imageBitmapOf(intArrayOf(0), 1, 1),
    ): PlainArt {
        val clear = imageBitmapOf(intArrayOf(0), 1, 1)
        return PlainArt(front, back, scale, lampDim, lampLit, clear, core, clear, tool, dots)
    }

    private fun isLamp(pixel: Int) = red(pixel) > 100

    private fun isPaper(pixel: Int) = red(pixel) < 60 && blue(pixel) > 60

    private fun covered(scene: PageScene, x: Float, y: Float): Boolean {
        if (y >= stage.top && y <= stage.y0) return true
        val hit = PaperHit()
        return (0 until scene.page.size).any { scene.page.hit(scene.page[it], x, y, hit) }
    }

    @Test
    fun thePaperEndsWhereTheGeometrySaysAndNoLampLeaksAtACrease() = withArt { art ->
        for (set in FoldSet.entries) {
            val poses = if (set == FoldSet.Weekly) (1..40).map { it / 40f } else listOf(.3f, .62f)
            for (f in poses) {
                val scene = pose(stage, f, set)
                val pixels = art.picture(scene)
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
    fun aHoleShowsTheLampAndOnlyInItsOwnWeek() = withArt { art ->
        for (set in FoldSet.entries) {
            val scene = pose(stage, 0f, set)
            scene.punchOpen(stage, 2, 3)
            for ((path, pixels) in art.bothPictures(scene)) {
                for (week in 0 until January2027.Weeks) {
                    val pixel = pixels.at(stage.colX(3), stage.y0 + (week + .5f) * stage.week)
                    if (week == 2) assertTrue(isLamp(pixel), "$set $path: no hole")
                    else assertTrue(isPaper(pixel), "$set $path: a hole in week $week")
                }
            }
        }
    }

    @Test
    fun anOldWeeklyHoleOnATwoWeekCreaseStaysWhole() = withArt { art ->
        val at = Projected()
        for (f in listOf(0f, .3f, .6f)) {
            val scene = pose(stage, f, FoldSet.TwoWeeksFirst)
            scene.punchOpen(stage, 1, 3)
            for ((path, pixels) in art.bothPictures(scene)) {
                for (side in listOf(-.35f, .35f)) {
                    val row = 1.5f + side * stage.holeRadius / stage.week
                    scene.page.onPaper(stage.colX(3), row, at)
                    assertTrue(isLamp(pixels.at(at.x, at.y)), "$path f $f, side $side")
                }
            }
        }
    }

    @Test
    fun theLightInAHoleAcrossACreaseBendsWithIt() = withArt { art ->
        // A plain disc for the core, its rim on the hole's own.
        val size = 96
        val disc =
            IntArray(size * size) { index ->
                val x = index % size + .5f - size / 2
                val y = index / size + .5f - size / 2
                if (hypot(x, y) <= size / 3f) 0xFF00FF00.toInt() else 0
            }
        val lit = art.bare(core = imageBitmapOf(disc, size, size))
        val at = Projected()
        // Of the creases an old weekly hole can lie on, the one whose lower side is the taller.
        val scene = pose(stage, .6f, FoldSet.TwoWeeksFirst)
        scene.punchOpen(stage, 3, 3)
        for ((path, pixels) in lit.bothPictures(scene)) {
            for (side in listOf(-.75f, .75f)) {
                val row = 3.5f + side * stage.holeRadius / stage.week
                scene.page.onPaper(stage.colX(3), row, at)
                val pixel = pixels.at(at.x, at.y)
                assertTrue(green(pixel) > 200 && red(pixel) < 80, "$path: unlit at side $side")
            }
            scene.page.onPaper(stage.colX(3), 3.5f, at)
            assertTrue(red(pixels.at(at.x, at.y)) < 8, "$path: a seam along the crease")
        }
    }

    @Test
    fun aDarkPanelDoesNotDarkenTheLampInItsHole() = withArt { art ->
        val bare = art.bare()
        val at = Projected()
        fun paperBeside(scene: PageScene, pixels: IntArray): Int {
            scene.page.onPaper(stage.colX(5), 1.5f, at)
            return blue(pixels.at(at.x, at.y))
        }
        val flat = pose(stage, 0f)
        val folded = pose(stage, .5f)
        folded.punchOpen(stage, 1, 3)
        val lamp = IntArray(art.lampDim.width * art.lampDim.height)
        art.lampDim.readPixels(lamp)
        for ((path, pixels) in bare.bothPictures(folded)) {
            assertTrue(
                paperBeside(folded, pixels) < paperBeside(flat, bare.picture(flat)) * 3 / 4,
                "$path: the panel is dark",
            )
            folded.page.onPaper(stage.colX(3), 1.5f, at)
            val shown = pixels.at(at.x, at.y)
            val x = (at.x.toInt() + .5f - (stage.lampLeft - LampSpread)).toInt()
            val y = (at.y.toInt() + .5f - (stage.lampTop - LampSpread)).roundToInt()
            val behind = lamp[y * art.lampDim.width + x]
            for (channel in listOf(::red, ::green, ::blue)) {
                assertTrue(abs(channel(shown) - channel(behind)) <= 5, "$path: ${channel(shown)}")
            }
        }
    }

    @Test
    fun creaseLinesAndThePunchShadowStayOffABakedHole() = withArt { art ->
        val bare = art.bare()
        val at = Projected()
        for (f in listOf(0f, 1f)) {
            // An old weekly hole, which two-week folds crease across its middle.
            val scene = pose(stage, f, FoldSet.TwoWeeksFirst)
            scene.ironed = .8f
            scene.punchOpen(stage, 1, 3)
            scene.page.onPaper(stage.colX(3), 1.5f, at)
            scene.toolShown = 1f
            scene.toolDown = 1f
            scene.toolX = at.x - stage.cellWidth / 2
            scene.toolY = at.y
            val (clipped, baked) = bare.bothPictures(scene).map { it.second }
            val inside = stage.holeRadius - 2
            var seen = 0
            for (index in clipped.indices) {
                val x = index % SurfaceWidth + .5f - at.x
                val y = index / SurfaceWidth + .5f - at.y
                if (hypot(x, y) > inside || !isLamp(clipped[index])) continue
                seen++
                for (channel in listOf(::red, ::green, ::blue)) {
                    val off = abs(channel(clipped[index]) - channel(baked[index]))
                    assertTrue(off <= 3, "f $f at $x $y: $off")
                }
            }
            assertTrue(seen > 20, "f $f: no hole to look in")
        }
    }

    @Test
    fun onlyAHoleThatHasComeToRestIsBaked() {
        val scene = pose(stage, 0f)
        val resting = scene.punchOpen(stage, 0, 3)
        scene.punchOpen(stage, 1, 3).open = .5f
        scene.punchOpen(stage, 2, 3).healing = true
        scene.punchOpen(stage, 3, 3).skipped = true
        scene.punchOpen(stage, 4, 3).fill = 1f
        val baked = settledHoles(scene.holes)
        assertEquals(resting.v, baked[resting.cell.index])
        assertEquals(1, baked.count { !it.isNaN() })

        val key = settledKey(scene.holes)
        resting.healing = true
        assertNotEquals(key, settledKey(scene.holes))
    }

    @Test
    fun aHoleOpenedSinceThePagesWereBakedIsClippedOverThem() = withArt { art ->
        val scene = pose(stage, 0f)
        scene.punchOpen(stage, 1, 3)
        val cut = art.cut(scene)
        scene.punchOpen(stage, 4, 3)
        assertEquals(1, art.clips(scene, cut).holes)
        val pixels = art.picture(scene, cut)
        for (week in listOf(1, 4)) {
            val pixel = pixels.at(stage.colX(3), stage.y0 + (week + .5f) * stage.week)
            assertTrue(isLamp(pixel), "no hole in week $week")
        }
    }

    @Test
    fun pagesBakedWithAHoleSinceFilledAreNotShown() = withArt { art ->
        val scene = pose(stage, 0f)
        scene.punchOpen(stage, 1, 3)
        val filled = scene.punchOpen(stage, 3, 3)
        val stale = art.cut(scene)
        filled.fill = 1f
        scene.refold(stage)
        val pixels = art.picture(scene, stale)
        fun inWeek(week: Int) = pixels.at(stage.colX(3), stage.y0 + (week + .5f) * stage.week)
        assertTrue(isLamp(inWeek(1)), "the hole that stayed is gone")
        assertTrue(isPaper(inWeek(3)), "the filled hole is still cut")
    }

    @Test
    fun settledHolesInTheBakedPagesNeedNoClip() = withArt { art ->
        val scene = pose(stage, .5f)
        for (week in 0 until January2027.Weeks) {
            for (day in 0 until January2027.Days) scene.punchOpen(stage, week, day)
        }
        assertEquals(January2027.Weeks, art.clips(scene).holes)
        assertEquals(0, art.clips(scene, art.cut(scene)).holes)
    }

    @Test
    fun itsEdgesAreWhereTheShadersAre() = withArt { art ->
        val lit =
            LitPainter(
                compilePixelShader(PaneShader)!!,
                compilePixelShader(SheetShader)!!,
                compilePixelShader(GlowShader)!!,
            )
        for (f in listOf(0f, .5f, 1f)) {
            val scene = pose(stage, f)
            val plain = art.picture(scene)
            val shaded = rendered {
                with(lit) { draw(stage, scene, null, BluePaper, 1f) }
            }
            fun near(picture: IntArray, index: Int): Boolean =
                (-1..1).any { dy ->
                    (-1..1).any { dx ->
                        picture.getOrNull(index + dy * SurfaceWidth + dx)?.let(::isPaper) == true
                    }
                }
            for (index in plain.indices) {
                if (isPaper(plain[index])) {
                    assertTrue(near(shaded, index), "f $f: only plain has paper at $index")
                }
                if (isPaper(shaded[index])) {
                    assertTrue(near(plain, index), "f $f: only the shader has paper at $index")
                }
            }
        }
    }

    // Text has to be measured on the main thread; the paper must not be worked out there.
    @Test
    fun onlyThePrintIsBakedWhereTextIsMeasured() = withPrint { measurer, fonts ->
        val pages = bakePlainPages(stage, 1f, measurer, fonts, PrintedWords, BluePaper)
        for (side in listOf(pages.front, pages.back)) {
            val pixels = IntArray(side.width * side.height).also { side.readPixels(it) }
            assertTrue(pixels.last() ushr 24 == 0, "the paper was painted with the print")
            assertTrue(pixels.any { it ushr 24 > 0 }, "there is no print")
        }
        val art = bakePlainArt(stage, 1f, pages, BluePaper)
        for (side in listOf(art.front, art.back)) {
            val pixels = IntArray(side.width * side.height).also { side.readPixels(it) }
            assertTrue(pixels.all { it ushr 24 == 255 }, "a clear spot on the paper")
        }
    }

    private class Clips(private val real: Canvas) : Canvas by real {
        var holes = 0
        var paper = 0

        override fun clipPath(path: Path, clipOp: ClipOp) {
            if (clipOp == ClipOp.Difference) holes++ else paper++
            real.clipPath(path, clipOp)
        }
    }

    private fun PlainArt.clips(scene: PageScene, cut: CutPages? = null): Clips {
        val clips = Clips(Canvas(ImageBitmap(SurfaceWidth, SurfaceHeight)))
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            clips,
            Size(SurfaceWidth.toFloat(), SurfaceHeight.toFloat()),
        ) {
            with(PlainPainter()) { draw(stage, scene, this@clips, BluePaper, 1f, cut) }
        }
        return clips
    }

    @Test
    fun onlyPanelsWithHolesAreClippedForThem() = withArt { art ->
        val bare = art.clips(pose(stage, .5f))
        assertEquals(0, bare.holes)
        assertEquals(January2027.Weeks, bare.paper)

        val scene = pose(stage, .5f)
        scene.punchOpen(stage, 2, 3)
        val punched = art.clips(scene)
        // The hole, and its rim, on the one panel.
        assertEquals(1, punched.holes)
        assertEquals(January2027.Weeks + 1, punched.paper)
    }

    @Test
    fun theLightSpritesEndInNothing() {
        fun assertClearRim(name: String, sprite: ImageBitmap) {
            val pixels = IntArray(sprite.width * sprite.height)
            sprite.readPixels(pixels)
            for (i in pixels.indices) {
                val x = i % sprite.width
                val y = i / sprite.width
                if (x == 0 || y == 0 || x == sprite.width - 1 || y == sprite.height - 1) {
                    assertTrue(pixels[i] ushr 24 == 0, "$name at $x $y: ${pixels[i] ushr 24}")
                }
            }
        }
        for (dark in listOf(false, true)) {
            assertClearRim("halo", bakeHalo(dark))
            assertClearRim("core", bakeCore(dark))
            assertClearRim("shaft", bakeShaft(dark))
        }
    }

    @Test
    fun theSmallPrintAndLabelsCanBeReadInBothThemes() {
        fun contrast(a: Color, b: Color): Float {
            val high = maxOf(a.luminance(), b.luminance())
            val low = minOf(a.luminance(), b.luminance())
            return (high + .05f) / (low + .05f)
        }
        for (colors in listOf(PunchedCalendarColors.Light, PunchedCalendarColors.Dark)) {
            fun reads(name: String, text: Color, on: Color, least: Float) {
                val ratio = contrast(text, on)
                assertTrue(ratio >= least, "${colors.dark} $name: $ratio")
            }
            reads("small print", colors.faint, colors.paper, 4.5f)
            reads("print", colors.print, colors.paper, 4.5f)
            val otherMonth = colors.faint.copy(alpha = PlainOtherMonthAlpha).over(colors.paper)
            reads("other months", otherMonth, colors.paper, 3f)
            reads("muted", colors.muted, colors.background, 4.5f)
            reads("off segment", colors.segmentMuted, colors.segment, 4.5f)
            reads("button", colors.ink, colors.segment, 4.5f)
        }
    }
}

private fun Color.over(under: Color): Color =
    Color(
        red * alpha + under.red * (1 - alpha),
        green * alpha + under.green * (1 - alpha),
        blue * alpha + under.blue * (1 - alpha),
    )
