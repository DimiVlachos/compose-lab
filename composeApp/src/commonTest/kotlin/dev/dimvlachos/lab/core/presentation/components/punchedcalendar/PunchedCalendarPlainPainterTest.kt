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
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PunchedCalendarPlainPainterTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val stage = Small

    private fun withArt(check: (PlainArt) -> Unit) = withPrint { measurer, fonts ->
        check(bakePlainArt(stage, 1f, measurer, fonts, PrintedWords, BluePaper))
    }

    private fun PlainArt.picture(scene: PageScene): IntArray = rendered {
        with(PlainPainter()) { draw(stage, scene, this@picture, BluePaper, 1f) }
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
            val pixels = art.picture(scene)
            for (week in 0 until January2027.Weeks) {
                val pixel = pixels.at(stage.colX(3), stage.y0 + (week + .5f) * stage.week)
                if (week == 2) assertTrue(isLamp(pixel), "$set: no hole")
                else assertTrue(isPaper(pixel), "$set: a hole in week $week: ${red(pixel)}")
            }
        }
    }

    @Test
    fun anOldWeeklyHoleOnATwoWeekCreaseStaysWhole() = withArt { art ->
        val at = Projected()
        for (f in listOf(0f, .3f, .6f)) {
            val scene = pose(stage, f, FoldSet.TwoWeeksFirst)
            scene.punchOpen(stage, 1, 3)
            val pixels = art.picture(scene)
            for (side in listOf(-.35f, .35f)) {
                val row = 1.5f + side * stage.holeRadius / stage.week
                scene.page.onPaper(stage.colX(3), row, at)
                assertTrue(isLamp(pixels.at(at.x, at.y)), "f $f, side $side")
            }
        }
    }

    @Test
    fun aDarkPanelDoesNotDarkenTheLampInItsHole() = withArt { art ->
        val clear = imageBitmapOf(intArrayOf(0), 1, 1)
        // With no sprites, what shows in a hole is the lamp's picture alone.
        val bare =
            PlainArt(
                art.front,
                art.back,
                art.scale,
                art.lampDim,
                art.lampLit,
                clear,
                clear,
                clear,
                art.tool,
                art.dots,
            )
        val at = Projected()
        fun paperBeside(scene: PageScene, pixels: IntArray): Int {
            scene.page.onPaper(stage.colX(5), 1.5f, at)
            return blue(pixels.at(at.x, at.y))
        }
        val flat = pose(stage, 0f)
        val folded = pose(stage, .5f)
        folded.punchOpen(stage, 1, 3)
        val pixels = bare.picture(folded)
        assertTrue(
            paperBeside(folded, pixels) < paperBeside(flat, bare.picture(flat)) * 3 / 4,
            "the panel is dark",
        )
        folded.page.onPaper(stage.colX(3), 1.5f, at)
        val shown = pixels.at(at.x, at.y)
        val lamp = IntArray(art.lampDim.width * art.lampDim.height)
        art.lampDim.readPixels(lamp)
        val x = (at.x.toInt() + .5f - (stage.lampLeft - LampSpread)).toInt()
        val y = (at.y.toInt() + .5f - (stage.lampTop - LampSpread)).roundToInt()
        val behind = lamp[y * art.lampDim.width + x]
        for (channel in listOf(::red, ::green, ::blue)) {
            assertTrue(abs(channel(shown) - channel(behind)) <= 5, "${channel(shown)}")
        }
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

    private class Clips(private val real: Canvas) : Canvas by real {
        var holes = 0
        var paper = 0

        override fun clipPath(path: Path, clipOp: ClipOp) {
            if (clipOp == ClipOp.Difference) holes++ else paper++
            real.clipPath(path, clipOp)
        }
    }

    private fun PlainArt.clips(scene: PageScene): Clips {
        val clips = Clips(Canvas(ImageBitmap(SurfaceWidth, SurfaceHeight)))
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            clips,
            Size(SurfaceWidth.toFloat(), SurfaceHeight.toFloat()),
        ) {
            with(PlainPainter()) { draw(stage, scene, this@clips, BluePaper, 1f) }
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
