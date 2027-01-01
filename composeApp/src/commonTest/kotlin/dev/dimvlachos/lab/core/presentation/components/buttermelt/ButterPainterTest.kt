package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Width = 320f
private const val Height = 320f

private val words = ButterWords("Recipes", List(11) { "$it saved" }, "Undo", "Deleted", "Paused")

private val art by lazy { bakeButterArt() }

private class Shot(val pixels: IntArray, val width: Int, val height: Int)

private class Stage(
    measurer: TextMeasurer,
    fonts: ButterFonts,
    val density: Float,
    val colors: ButterMeltColors,
    baked: Boolean = true,
) {
    val layout = ButterLayout(Width, Height, density, wide = false)
    val state = ButterMeltState(butterRecipes()).also { it.arrange(layout) }
    private val texts =
        butterTexts(measurer, Density(density), layout, butterRecipes(), words, colors, fonts)
    private val rows = HashMap<Int, ButterRowArt>()
    val kit =
        ButterKit(colors, texts, if (baked) art else null, pan = null) { row ->
            rows.getOrPut(row.index) {
                butterFinishRow(butterShootRow(texts.rows[row.index], layout, colors))
            }
        }
    val painter = ButterPainter()

    fun drag() {
        val y = state.rowTop(state.rows[1]) + layout.rowHeight / 2
        state.down(200f, y, 0)
        state.move(188f, y, 16)
    }

    fun shot(): Shot {
        val width = (Width * density).roundToInt()
        val height = (Height * density).roundToInt()
        val image = ImageBitmap(width, height)
        val scope = CanvasDrawScope()
        scope.draw(
            Density(density),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(width.toFloat(), height.toFloat()),
        ) {
            with(painter) { draw(state, kit) }
        }
        return Shot(
            IntArray(width * height).also { image.readPixels(it, 0, 0, width, height) },
            width,
            height,
        )
    }
}

private fun apart(a: Int, b: Int): Int =
    max(
        abs((a shr 16 and 255) - (b shr 16 and 255)),
        max(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))),
    )

private fun luminance(colour: Int): Float {
    fun linear(channel: Int): Float {
        val v = channel / 255f
        return if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f)
    }
    return .2126f * linear(colour shr 16 and 255) +
        .7152f * linear(colour shr 8 and 255) +
        .0722f * linear(colour and 255)
}

// Yellow pixels anywhere but on Undo, whose own writing is yellow.
private fun yellow(shot: Shot, stage: Stage): Int {
    val d = stage.density
    val state = stage.state
    return shot.pixels.indices.count {
        val x = it % shot.width / d - state.undoLeft
        val y = it / shot.width / d - state.undoTop
        val colour = shot.pixels[it]
        (colour shr 16 and 255) - (colour and 255) > 60 &&
            !(state.undoShows && x in 0f..UndoWidth && y in 0f..UndoHeight)
    }
}

private fun inked(shot: Shot): Int = shot.pixels.count { apart(it, shot.pixels[0]) > 60 }

private fun contrast(shot: Shot, stage: Stage): Float {
    val body = stage.state.bodies.single()
    val name = checkNotNull(stage.kit.rowArt(body.row)).name
    val shape = ButterShape()
    shape.set(
        body,
        stage.layout,
        stage.state.rowTop(body.row),
        stage.state.panY,
        0f,
        0f,
        name,
        false,
    )
    val d = stage.density
    val halfWide = name.width * shape.inkScaleX / 2
    val halfHigh = 9 * shape.inkScaleY * cos(shape.th)
    val cx = shape.cx + shape.inkX
    val cy = shape.cy - shape.inkY * cos(shape.th)
    val found = mutableListOf<Float>()
    val top = ((cy - halfHigh) * d).toInt()
    val bottom = ((cy + halfHigh) * d).toInt()
    val left = max(0, ((cx - halfWide) * d).toInt())
    val right = min(shot.width - 1, ((cx + halfWide) * d).toInt())
    for (y in top..bottom) for (x in left..right) found +=
        luminance(shot.pixels[y * shot.width + x])
    found.sort()
    val ground = found[found.size / 2]
    val darkest = found[found.size * 3 / 100]
    val lightest = found[found.size * 97 / 100]
    return max((lightest + .05f) / (ground + .05f), (ground + .05f) / (darkest + .05f))
}

@OptIn(ExperimentalTestApi::class)
class ButterPainterTest {
    private fun withFonts(block: (TextMeasurer, ButterFonts) -> Unit) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            registerComposeGraphics()
            var fonts: ButterFonts? = null
            var measurer: TextMeasurer? = null
            setContent {
                fonts = rememberButterFonts()
                measurer = rememberTextMeasurer()
            }
            waitForIdle()
            block(checkNotNull(measurer), checkNotNull(fonts))
        }

    @Test
    fun theFirstFrameOfADragIsTheRowItself() = withFonts { measurer, fonts ->
        for (colors in listOf(ButterMeltColors.Light, ButterMeltColors.Dark)) {
            for (density in listOf(2f, 2.625f, 3f)) {
                val stage = Stage(measurer, fonts, density, colors)
                val rest = stage.shot()
                assertTrue(inked(rest) > 1000)
                stage.drag()
                assertEquals(ButterPhase.Drag, stage.state.bodies.single().phase)
                assertTrue(stage.state.isHeld(stage.state.rows[1]))

                val dragged = stage.shot()

                var worst = 0
                var off = 0
                for (i in rest.pixels.indices) {
                    val d = apart(rest.pixels[i], dragged.pixels[i])
                    worst = max(worst, d)
                    if (d > 3) off++
                }
                assertTrue(worst <= 3, "$off pixels, worst $worst at $density, ${colors.warm}")
            }
        }
    }

    @Test
    fun theButterThatTakesOverFromTheRowLooksLikeIt() = withFonts { measurer, fonts ->
        for (colors in listOf(ButterMeltColors.Light, ButterMeltColors.Dark)) {
            for ((density, moved) in listOf(2f to 10, 2.625f to 9, 3f to 12)) {
                val stage = Stage(measurer, fonts, density, colors)
                val rest = stage.shot()
                assertTrue(inked(rest) > 1000)
                stage.drag()
                stage.state.bodies.single().dx = -moved / density

                val dragged = stage.shot()

                val row = stage.state.rows[1]
                val top = (stage.state.rowTop(row) * density).roundToInt()
                val bottom = top + (stage.layout.rowHeight * density).roundToInt()
                var worst = 0
                for (y in top + 2 until bottom - 2) {
                    for (x in 0 until rest.width - moved) {
                        val at = y * rest.width + x
                        worst = max(worst, apart(rest.pixels[at + moved], dragged.pixels[at]))
                    }
                }
                assertTrue(worst <= 3, "worst $worst at $density, ${colors.warm}")
            }
        }
    }

    @Test
    fun aRowIsDrawnAsItselfOnlyWithinHalfAPixelOfItsPlace() = withFonts { measurer, fonts ->
        val stage = Stage(measurer, fonts, 3f, ButterMeltColors.Light)
        val rest = stage.shot()
        stage.drag()
        val body = stage.state.bodies.single()
        body.phase = ButterPhase.Back
        val home = stage.state.rowTop(body.row) + stage.layout.rowHeight / 2
        fun off(f: Float): Pair<Float, Int> {
            body.f = f
            assertTrue(butterMatter(body.dx, body.f) < .001f)
            val shot = stage.shot()
            val worst = rest.pixels.indices.maxOf { apart(rest.pixels[it], shot.pixels[it]) }
            return abs(stage.state.centreY(body) - home) * 3 to worst
        }

        val (far, changed) = off(.0009f)
        assertTrue(far >= .5f, "$far px")
        assertTrue(changed > 3, "the row was drawn in its place with its butter $far px off")

        val (near, same) = off(.0001f)
        assertTrue(near < .5f, "$near px")
        assertTrue(same <= 3, "$same")
    }

    @Test
    fun theTitleAndTheCountKeep12dpBetweenThem() = withFonts { measurer, fonts ->
        val layout = ButterLayout(320f, 690f, density = 2f, wide = false)
        for (scale in listOf(1f, 2f)) {
            val texts =
                butterTexts(
                    measurer,
                    Density(2f, scale),
                    layout,
                    butterRecipes(),
                    words,
                    ButterMeltColors.Light,
                    fonts,
                )

            val used = texts.title.size.width + texts.counts.maxOf { it.size.width }

            assertTrue(used <= (320 - 2 * 22 - 12) * 2, "$used px at font scale $scale")
            if (scale == 1f) {
                assertEquals(29.sp, texts.title.layoutInput.style.fontSize)
                assertEquals(13.sp, texts.counts[10].layoutInput.style.fontSize)
            }
        }
    }

    @Test
    fun theListAtRestDrawsAheadWithWhatASwipeUsesAndShowsNothingOfIt() =
        withFonts { measurer, fonts ->
            for (colors in listOf(ButterMeltColors.Light, ButterMeltColors.Dark)) {
                val bare = Stage(measurer, fonts, 2f, colors, baked = false).shot()
                val stage = Stage(measurer, fonts, 2f, colors)
                assertFalse(stage.painter.warmed)

                val rest = stage.shot()

                assertTrue(stage.painter.warmed)
                assertContentEquals(bare.pixels, rest.pixels)
            }
        }

    @Test
    fun theGlintsOnThePoolHaveNoHardEdges() {
        val glint = butterGlintPixels(butterNoise)
        val side = sqrt(glint.size.toFloat()).roundToInt()
        fun alpha(x: Int, y: Int) = glint[(y % side) * side + x % side] ushr 24

        var steepest = 0
        for (y in 0 until side) {
            for (x in 0 until side) {
                val across = abs(alpha(x + 1, y) - alpha(x, y))
                val down = abs(alpha(x, y + 1) - alpha(x, y))
                steepest = max(steepest, max(across, down))
            }
        }

        assertTrue(steepest <= 48, "$steepest of 255 from one texel to the next")
    }

    @Test
    fun theNameStaysReadableOnTheWayToButter() = withFonts { measurer, fonts ->
        val stage = Stage(measurer, fonts, 2.625f, ButterMeltColors.Dark)
        stage.drag()
        val body = stage.state.bodies.single()
        // The eight swipes of the picture the dark colours were chosen on, and the switch between.
        for (swipe in listOf(0f, 15f, 28f, 42f, 52f, 63f, 80f, 105f)) {
            body.dx = -swipe
            val ratio = contrast(stage.shot(), stage)
            assertTrue(ratio >= 4.5f, "$ratio at $swipe dp")
        }
    }

    @Test
    fun thePansEndsKeepTheirShapeAtAnyWidth() {
        val slices = ButterPanSlices()
        for (width in listOf(336f, 356f, 372f)) {
            slices.set(0f, 0f, width + 2 * PanEdge, 1f, 1272, 582)
            val at = slices.positions
            val picture = slices.picture
            assertEquals(0f, at[0])
            assertEquals(width + 2 * PanEdge, at[6], .01f)
            assertEquals(1272f, picture[6], .01f)
            assertEquals((at[2] - at[0]) * 3, picture[2] - picture[0], .01f)
            assertEquals((at[6] - at[4]) * 3, picture[6] - picture[4], .01f)
            assertEquals((at[9] - at[1]) * 3, picture[9] - picture[1], .01f)
        }
    }

    @Test
    fun theRowTurnsYellowOnItsWayToThePan() = withFonts { measurer, fonts ->
        val stage = Stage(measurer, fonts, 2f, ButterMeltColors.Light)
        assertEquals(0, yellow(stage.shot(), stage))
        stage.state.delete(stage.state.rows[1])
        for (frame in 1..315) {
            stage.state.step(1f / 60f)
            if (frame % 45 != 0) continue
            val found = yellow(stage.shot(), stage)
            assertTrue(found > 500, "$found yellow pixels after $frame frames")
        }
    }
}
