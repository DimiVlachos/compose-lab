package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val SheetSize = Size(338f, 293f)

private fun SheetPose.rolled(): Float =
    SheetSize.width * cos(phi) + SheetSize.height * sin(phi) - edge

@OptIn(ExperimentalTestApi::class)
class CharcoalRubbingSheetTest {
    @Test
    fun thePoseIsContinuousFromPullToLiftAndEndsAsARoll() {
        val draped = sheetPose(u = 1f, p = 0f, curl = 0f, sheet = SheetSize)
        val nearly = sheetPose(u = .9999f, p = 0f, curl = 0f, sheet = SheetSize)
        assertEquals(0f, draped.rolled(), .1f)
        assertEquals(0f, nearly.rolled(), .1f)

        var last = sheetPose(0f, 0f, 0f, SheetSize)
        for (i in 1..199) {
            val now = sheetPose(i / 200f, 0f, 0f, SheetSize)
            assertTrue(abs(now.edge - last.edge) < 2f && now.phi == last.phi)
            last = now
        }
        last = draped
        for (i in 1..200) {
            val now = sheetPose(1f, 0f, i / 200f, SheetSize)
            assertTrue(abs(now.edge - last.edge) < 1f, "curling jumps at $i")
            last = now
        }
        for (i in 1..400) {
            val now = sheetPose(1f, i / 400f, 1f, SheetSize)
            assertTrue(abs(now.edge - last.edge) < 3f, "edge jumps at p ${i / 400f}")
            assertTrue(abs(now.radius - last.radius) < .2f)
            assertTrue(abs(now.phi - last.phi) < .02f)
            last = now
        }
        assertEquals(0f, last.edge, .001f)
        assertEquals(PI.toFloat() / 2, last.phi, .001f)
        assertEquals(7.5f, last.radius, .001f)
        assertTrue(sheetStrips(last, SheetSize).any { it.rear })
    }

    @Test
    fun theCornerAlwaysMovesTowardsTheFingerAsTheSheetPeels() {
        var last = sheetPose(1f, 0f, 1f, SheetSize).edge
        for (i in 1..200) {
            val edge = sheetPose(1f, i / 200f, 1f, SheetSize).edge
            assertTrue(edge < last, "the roll goes back at p ${i / 200f}")
            last = edge
        }
    }

    @Test
    fun theStripsFollowOneAnotherWithoutAGap() {
        for (p in listOf(0f, .05f, .3f, .6f, .95f, 1f)) {
            val pose = sheetPose(1f, p, 1f, SheetSize)
            val strips = sheetStrips(pose, SheetSize)
            assertTrue(strips.isNotEmpty(), "p $p")
            assertEquals(pose.edge, strips.first().s0, .001f)
            assertEquals(pose.edge, strips.first().x0, .001f)
            assertTrue(strips.count { !it.rear } <= 6 && strips.count { it.rear } <= 14)
            for (i in 1 until strips.size) {
                assertEquals(strips[i - 1].s1, strips[i].s0, .001f)
                assertEquals(strips[i - 1].x1, strips[i].x0, .001f)
            }
            for (strip in strips) assertTrue(strip.shade in 0f..0.6f)
        }
    }

    @Test
    fun aCutKeepsWhatLiesBetweenItsLinesAndNothingElse() {
        val area = Rect(Offset.Zero, SheetSize)
        for (phi in listOf(PEEL_ANGLE, 1.2f, PI.toFloat() / 2)) {
            val nx = cos(phi)
            val ny = sin(phi)
            val far = SheetSize.width * nx + SheetSize.height * ny
            for (from in listOf(-10f, 0f, 20f, 180f, far - 30f)) {
                val to = from + 24f
                val corners = cutAcross(area, phi, from, to)
                assertTrue(corners.size in 3..6, "phi $phi from $from: $corners")
                for (corner in corners) {
                    assertTrue(corner.x in -.001f..SheetSize.width + .001f, "$corner")
                    assertTrue(corner.y in -.001f..SheetSize.height + .001f, "$corner")
                    assertTrue(corner.x * nx + corner.y * ny in from - .001f..to + .001f, "$corner")
                }
                var inside = 0
                val step = .5f
                for (j in 0 until (SheetSize.height / step).toInt()) {
                    for (i in 0 until (SheetSize.width / step).toInt()) {
                        val s = (i + .5f) * step * nx + (j + .5f) * step * ny
                        if (s in from..to) inside++
                    }
                }
                assertEquals(inside * step * step, corners.area(), 12f, "phi $phi from $from")
            }
        }
    }

    @Test
    fun aCutThatMissesTheSheetIsEmpty() {
        val area = Rect(Offset.Zero, SheetSize)
        val far = SheetSize.width * cos(PEEL_ANGLE) + SheetSize.height * sin(PEEL_ANGLE)
        assertTrue(cutAcross(area, PEEL_ANGLE, -40f, -1f).isEmpty())
        assertTrue(cutAcross(area, PEEL_ANGLE, far + 1f, far + 40f).isEmpty())
    }

    @Test
    fun neighbouringCutsShareAnEdgeAndTogetherAreTheWholeSheet() {
        val area = Rect(Offset.Zero, SheetSize)
        for (p in listOf(.05f, .3f, .6f, .9f)) {
            val pose = sheetPose(1f, p, 1f, SheetSize)
            val far = SheetSize.width * cos(pose.phi) + SheetSize.height * sin(pose.phi)
            val lines =
                listOf(-1f) + sheetStrips(pose, SheetSize).map { it.s0 }.filter { it < far } + far
            val cuts = lines.zipWithNext { from, to -> cutAcross(area, pose.phi, from, to) }
            for ((i, pair) in cuts.zipWithNext().withIndex()) {
                val (before, after) = pair
                val shared = before.filter { a -> after.any { (it - a).getDistance() < .01f } }
                assertTrue(shared.size >= 2, "p $p, cut $i: $before then $after")
            }
            val whole = SheetSize.width * SheetSize.height
            assertEquals(whole, cuts.map { it.area() }.sum(), whole * 1e-4f, "p $p")
        }
    }

    private fun List<Offset>.area(): Float =
        abs(
            indices
                .map { i ->
                    val a = this[i]
                    val b = this[(i + 1) % size]
                    a.x * b.y - b.x * a.y
                }
                .sum(),
        ) / 2

    @Test
    fun thePaperIsSolidFromItsFlatPartUpOntoTheRoll() = runComposeUiTest {
        setContent {}
        for (p in listOf(.05f, .2f, .4f)) {
            val pose = sheetPose(1f, p, 1f, SheetSize)
            val bitmap = ImageBitmap(SheetSize.width.toInt(), SheetSize.height.toInt())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), SheetSize) {
                drawSheet(
                    pose = pose,
                    sheet = SheetSize,
                    scale = 1f,
                    photo = photoRect(SheetSize),
                    front = { drawPath(it.path, Color.Red) },
                    rear = { drawPath(it.path, Color.Blue) },
                )
            }
            val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.readPixels(it) }
            val nx = cos(pose.phi)
            val ny = sin(pose.phi)
            val centre = SheetSize.width / 2 * nx + SheetSize.height / 2 * ny
            var t = pose.edge - 30f
            var holes = 0
            while (t < pose.edge + pose.radius * .9f) {
                val x = (SheetSize.width / 2 + nx * (t - centre)).toInt()
                val y = (SheetSize.height / 2 + ny * (t - centre)).toInt()
                if (x in 1 until bitmap.width - 1 && y in 1 until bitmap.height - 1) {
                    if ((pixels[y * bitmap.width + x] ushr 24) < 250) holes++
                }
                t += .5f
            }
            assertEquals(0, holes, "p $p")
        }
    }

    @Test
    fun aLetterCrossingThePhotosEdgeIsDrawnOnASlipInsideAndOnAPatchOutside() = runComposeUiTest {
        var measurer: TextMeasurer? = null
        var plaque: FontFamily? = null
        var note: FontFamily? = null
        setContent {
            measurer = rememberTextMeasurer()
            plaque = plaqueFont()
            note = noteFont()
        }
        waitForIdle()
        val atlas = bakeAtlas(setOf('I'), measurer!!, plaque!!, note!!)
        val photo = Rect(0f, 0f, 100f, 200f)
        fun letter(x: Float) =
            LetterFlight('I', q = .5f, t = .5f, alpha = 1f, cap = 20f, x = x, baseline = 100f)
        val bitmap = ImageBitmap(200, 200)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(200f, 200f)) {
            drawFlyingWords(
                words = listOf(listOf(letter(50f)), listOf(letter(150f))),
                atlas = atlas,
                photo = photo,
                slip = bakeSprite(Color.Red),
                patch = bakeSprite(Color.Blue),
                colors = CharcoalRubbingColors.Light,
            )
        }
        val inside = bitmap.at(35, 90)
        val outside = bitmap.at(135, 90)
        assertTrue(inside.red > .9f && inside.blue < .1f, "in the photo: $inside")
        assertTrue(outside.blue > .9f && outside.red < .1f, "outside it: $outside")
    }

    @Test
    fun aLeavingWordsCharcoalFadesOverTheStartOfItsFlight() = runComposeUiTest {
        var measurer: TextMeasurer? = null
        var font: FontFamily? = null
        setContent {
            measurer = rememberTextMeasurer()
            font = plaqueFont()
        }
        waitForIdle()
        val lines = bakePlaque(listOf("IIII"), measurer!!, font!!, SheetSize, 1f).lines
        val blank = ImageBitmap(SheetSize.width.toInt(), SheetSize.height.toInt())
        val black = ImageBitmap(SheetSize.width.toInt(), SheetSize.height.toInt())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(black), SheetSize) {
            drawRect(Color.Black)
        }
        val leaving = LeavingWords(lines, SheetSize, listOf(0))
        val (word, leave) = leaving.words.single()
        fun charcoal(p: Float): Float {
            val bitmap = ImageBitmap(SheetSize.width.toInt(), SheetSize.height.toInt())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), SheetSize) {
                drawRubbingSheet(
                    pose = sheetPose(1f, 0f, 0f, SheetSize),
                    sheet = SheetSize,
                    p = p,
                    scale = 1f,
                    lines = lines,
                    washes = { 0f },
                    charcoal = SheetCharcoal(blank, black),
                    leaving = leaving,
                    paper = CharcoalRubbingPaper(blank, blank, blank, blank),
                    warm = SheetFill(blank),
                )
            }
            return bitmap.at(word.center.x.toInt(), word.center.y.toInt()).alpha
        }
        assertTrue(charcoal(leave) > .99f)
        val halfway = charcoal(leave + .06f * LETTER_FLIGHT)
        assertTrue(halfway in .4f..0.65f, "halfway through the fade: $halfway")
        assertTrue(charcoal(leave + .13f * LETTER_FLIGHT) < .2f)
    }

    private fun ImageBitmap.at(x: Int, y: Int): Color {
        val pixel = IntArray(1)
        readPixels(pixel, startX = x, startY = y, width = 1, height = 1)
        return Color(pixel[0])
    }

    @Test
    fun aLineSplitsIntoWordsThatCoverItWithoutOverlapping() {
        val chars =
            "AB CD"
                .filterNot { it == ' ' }
                .mapIndexed { i, c ->
                    val left = 10f + i * 10f + if (i > 1) 8f else 0f
                    PlaqueChar(
                        index = i,
                        char = c,
                        box = Rect(left, 10f, left + 9f, 30f),
                        baseline = 26f,
                        capHeight = 14f,
                    )
                }
        val line = PlaqueLine("AB CD", chars)
        val words = wordRects(line)
        assertEquals(2, words.size)
        assertEquals(line.box.left, words[0].left)
        assertEquals(line.box.right, words[1].right)
        assertEquals(words[0].right, words[1].left)
        assertTrue(words[0].right > chars[1].box.right && words[1].left < chars[2].box.left)
    }
}
