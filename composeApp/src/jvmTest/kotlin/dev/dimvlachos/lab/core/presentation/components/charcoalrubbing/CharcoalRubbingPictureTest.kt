package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingPigments as Pigments
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val SheetSize = Size(338f, 293f)
private const val ART = 2f
private const val PIXELS = 3.5f
private const val MARGIN = 24f

// The sheet was first drawn through slanted clips, which is slow on a GPU but plainly right. That
// drawing is kept here as the picture the outlines have to give.
@OptIn(ExperimentalTestApi::class)
class CharcoalRubbingPictureTest {
    private lateinit var measurer: TextMeasurer
    private lateinit var plaque: FontFamily
    private lateinit var note: FontFamily

    private fun withFonts(check: () -> Unit) = runComposeUiTest {
        setContent {
            measurer = rememberTextMeasurer()
            plaque = plaqueFont()
            note = noteFont()
        }
        waitForIdle()
        check()
    }

    private fun relief(): CharcoalRubbingRelief {
        val texts =
            listOf("WREN MILL BRIDGE", "LAID BY HAND, 1887", "IT HAS OUTLASTED", "ELEVEN FLOODS")
        return CharcoalRubbingRelief(bakePlaque(texts, measurer, plaque, SheetSize, ART)).also {
            it.restore(texts.indices.toList())
        }
    }

    private fun picture(height: Float, draw: DrawScope.() -> Unit): IntArray {
        val width = ((SheetSize.width + 2 * MARGIN) * PIXELS).roundToInt()
        val bitmap = ImageBitmap(width, ((height + 2 * MARGIN) * PIXELS).roundToInt())
        val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size) {
            drawRect(CharcoalRubbingColors.Light.page)
            withTransform(
                {
                    scale(PIXELS, PIXELS, Offset.Zero)
                    translate(MARGIN, MARGIN)
                },
            ) {
                draw()
            }
        }
        return IntArray(bitmap.width * bitmap.height).also { bitmap.readPixels(it) }
    }

    // Where a pixel lies from the sheet's middle: along the roll's normal, then along the roll.
    private fun place(pixel: Int, pose: SheetPose): Offset {
        val width = ((SheetSize.width + 2 * MARGIN) * PIXELS).roundToInt()
        val x = (pixel % width + .5f) / PIXELS - MARGIN - SheetSize.width / 2
        val y = (pixel / width + .5f) / PIXELS - MARGIN - SheetSize.height / 2
        val nx = cos(pose.phi)
        val ny = sin(pose.phi)
        return Offset(x * nx + y * ny, y * nx - x * ny)
    }

    private fun fold(pose: SheetPose): Float =
        pose.edge - SheetSize.width / 2 * cos(pose.phi) - SheetSize.height / 2 * sin(pose.phi)

    private class Difference(val largest: Int, val mean: Float, val seen: Float)

    private fun difference(
        a: IntArray,
        b: IntArray,
        counts: (Int) -> Boolean = { true },
    ): Difference {
        var largest = 0
        var sum = 0L
        var seen = 0
        for (i in a.indices) {
            var most = 0
            for (shift in listOf(0, 8, 16)) {
                val off = abs((a[i] shr shift and 255) - (b[i] shr shift and 255))
                sum += off
                most = max(most, off)
            }
            largest = max(largest, most)
            if (most > 8 && counts(i)) seen++
        }
        return Difference(largest, sum / (3f * a.size), seen / a.size.toFloat())
    }

    @Test
    fun theSheetLooksAsItDidWhenItsStripsWereClipped() = withFonts {
        val relief = relief()
        val all = relief.lines.indices.toList()
        val (kept, taken) = relief.split(all)
        val paper = bakeSheetPaper(relief, CharcoalRubbingColors.Light)
        val warm = SheetFill(bakeSprite(Pigments.Warm))
        val photo = bakePhoto(relief)
        val leaving = LeavingWords(relief.lines, SheetSize, all)
        val split = SheetCharcoal(kept, taken)
        val still = SheetCharcoal(relief.still())
        val live = SheetCharcoal(relief.commit(), live = true)
        fun compare(u: Float, p: Float, charcoal: SheetCharcoal) {
            val pose = sheetPose(u, p, 1f, SheetSize)
            val leaves = leaving.takeIf { charcoal === split }
            val now =
                picture(SheetSize.height) {
                    drawBaked(photo, ART)
                    drawRubbingSheet(
                        pose,
                        SheetSize,
                        p,
                        ART,
                        relief.lines,
                        { 1f },
                        charcoal,
                        leaves,
                        paper,
                        warm,
                    )
                }
            val before =
                picture(SheetSize.height) {
                    drawBaked(photo, ART)
                    drawClippedRubbing(
                        pose,
                        SheetSize,
                        p,
                        ART,
                        relief.lines,
                        { 1f },
                        charcoal,
                        leaves,
                        paper,
                        warm.image,
                    )
                }
            // The clipped drawing has a light rim along the roll on Skia, which is not wanted back.
            val rim = fold(pose) + pose.radius
            val off = difference(now, before) { abs(place(it, pose).x - rim) > 1f }
            val at = "u $u, p $p: largest ${off.largest}, mean ${off.mean}, seen ${off.seen}"
            assertTrue(off.largest <= 80 && off.mean < .1f && off.seen < .0005f, at)
        }
        compare(1f, 0f, live)
        compare(.5f, 0f, still)
        for (p in listOf(.02f, .1f, .2f, .3f, .45f, .6f, .8f, .95f, 1f)) compare(1f, p, split)
    }

    @Test
    fun theRollDarkensRightUpToItsEdge() = withFonts {
        val relief = relief()
        val plain = imageBitmapOf(IntArray(4) { -1 }, 2, 2)
        val paper = CharcoalRubbingPaper(plain, plain, plain, plain)
        for (p in listOf(.1f, .3f, .6f, .8f)) {
            val pose = sheetPose(1f, p, 1f, SheetSize)
            val pixels =
                picture(SheetSize.height) {
                    drawRect(Color.Black, Offset(-MARGIN, -MARGIN), SheetSize * 2f)
                    drawRubbingSheet(
                        pose,
                        SheetSize,
                        p,
                        ART,
                        relief.lines,
                        { 0f },
                        null,
                        null,
                        paper,
                        SheetFill(plain),
                    )
                }
            val from = fold(pose) + pose.radius * .5f
            val bins = List((pose.radius * .5f / .25f).toInt() + 4) { mutableListOf<Int>() }
            for (i in pixels.indices) {
                val at = place(i, pose)
                val bin = (at.x - from) / .25f
                if (abs(at.y) < 15f && bin >= 0 && bin < bins.size) {
                    bins[bin.toInt()] += pixels[i] and 255
                }
            }
            val light = bins.map { it.average() }
            for (i in 1 until light.size) {
                assertTrue(light[i] <= light[i - 1] + 2, "p $p lightens at $i: $light")
            }
        }
    }

    @Test
    fun wordsInTheAirLookAsTheyDidWhenEachWasDrawnTwice() = withFonts {
        val lines = relief().lines
        val leaves = letterLeaves(lines, SheetSize)
        val atlas =
            bakeAtlas(lines.flatMap { it.chars }.map { it.char }.toSet(), measurer, plaque, note)
        val photo = photoRect(SheetSize)
        val colors = CharcoalRubbingColors.Light
        val slip = bakeSprite(paperColor(colors))
        val patch = bakeSprite(colors.page)
        for (p in listOf(.1f, .2f, .3f, .4f, .5f, .6f, .75f, .9f)) {
            val words = lines.flatMapIndexed { row, line ->
                val word = wordsOf(line.text)
                line.chars.indices
                    .groupBy { word[it] }
                    .values
                    .map { letters ->
                        letters.mapNotNull { i ->
                            val target =
                                LetterTarget(12f + 10f * (i + word[i]), 330f + 24f * row, 11f)
                            flight(line.chars[i], leaves[row][i], target, p)
                        }
                    }
                    .filter { it.isNotEmpty() }
            }
            val now = picture(440f) { drawFlyingWords(words, atlas, photo, slip, patch, colors) }
            val before = picture(440f) { drawWordsTwice(words, atlas, photo, slip, patch, colors) }
            assertTrue(words.isNotEmpty(), "p $p")
            assertEquals(0, difference(now, before).largest, "p $p")
        }
    }
}

private const val HALF_PI = (PI / 2).toFloat()
private const val SEAM = .35f

private fun eased(t: Float) = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).let { it * it } / 2

private fun DrawScope.drawClippedSheet(
    pose: SheetPose,
    sheet: Size,
    photo: Rect,
    front: DrawScope.(from: Float, to: Float) -> Unit,
    rear: DrawScope.() -> Unit,
) {
    val far = sheet.width + sheet.height
    val c = pose.edge
    val r = pose.radius
    val degrees = pose.phi * 180f / PI.toFloat()
    if (c > .5f) {
        withTransform(
            {
                rotate(degrees, Offset.Zero)
                clipRect(-far, -far, c + SEAM, far)
                rotate(-degrees, Offset.Zero)
            },
        ) {
            drawRect(
                Pigments.EdgeShadow,
                topLeft = Offset(-.6f, 0f),
                size = Size(sheet.width + 1.2f, sheet.height + .8f),
            )
            front(-far, c)
        }
    }
    val rest = sheet.width * cos(pose.phi) + sheet.height * sin(pose.phi) - c
    val top = if (rest > .5f) min(3 * HALF_PI, rest / r) else 0f
    if (top <= 0f) return
    val reach = r * if (top > HALF_PI) 1f else sin(top)
    val low = if (top > HALF_PI) r * sin(top) else 0f
    val lift = (top / 2).coerceIn(0f, 1f)
    val rounded = Path().apply { addRoundRect(RoundRect(photo, CornerRadius(13f, 13f))) }
    clipPath(rounded) {
        withTransform({ rotate(degrees, Offset.Zero) }) {
            band(c + reach - .5f, c + reach + r * 1.5f, .42f * lift, far)
            if (low < 0f) band(c + low + .5f, c + low - r * 1.1f, .24f * lift, far)
        }
    }
    for (strip in sheetStrips(pose, sheet)) {
        val stretch = (strip.x1 - strip.x0) / (strip.s1 - strip.s0)
        if (!(abs(stretch) >= 1e-3f)) continue
        withTransform(
            {
                rotate(degrees, Offset.Zero)
                clipRect(
                    min(strip.x0, strip.x1) - SEAM,
                    -far,
                    max(strip.x0, strip.x1) + SEAM,
                    far,
                )
                translate(strip.x0, 0f)
                scale(stretch, 1f, Offset.Zero)
                translate(-strip.s0, 0f)
                rotate(-degrees, Offset.Zero)
                clipRect(0f, 0f, sheet.width, sheet.height)
            },
        ) {
            if (strip.rear) rear() else front(strip.s0, strip.s1)
            drawRect(Pigments.CurveShade.copy(alpha = strip.shade), size = sheet)
        }
    }
}

private fun DrawScope.band(from: Float, to: Float, alpha: Float, far: Float) {
    drawRect(
        Brush.horizontalGradient(
            colors =
                listOf(
                    Pigments.RollShadow.copy(alpha = alpha),
                    Pigments.RollShadow.copy(alpha = 0f),
                ),
            startX = from,
            endX = to,
        ),
        topLeft = Offset(min(from, to), -far),
        size = Size(abs(to - from), 2 * far),
    )
}

private fun DrawScope.drawPart(
    image: ImageBitmap,
    scale: Float,
    alpha: Float = 1f,
    within: Rect? = null,
) {
    withTransform({ scale(1 / scale, 1 / scale, Offset.Zero) }) {
        if (within == null) {
            drawImage(image, alpha = alpha)
        } else {
            val left = (within.left * scale).roundToInt().coerceIn(0, image.width - 1)
            val top = (within.top * scale).roundToInt().coerceIn(0, image.height - 1)
            val right = (within.right * scale).roundToInt().coerceIn(left + 1, image.width)
            val bottom = (within.bottom * scale).roundToInt().coerceIn(top + 1, image.height)
            val area = IntSize(right - left, bottom - top)
            val at = IntOffset(left, top)
            drawImage(
                image,
                srcOffset = at,
                srcSize = area,
                dstOffset = at,
                dstSize = area,
                alpha = alpha,
            )
        }
    }
}

private fun DrawScope.drawClippedRubbing(
    pose: SheetPose,
    sheet: Size,
    p: Float,
    scale: Float,
    lines: List<PlaqueLine>,
    washes: (line: Int) -> Float,
    charcoal: SheetCharcoal?,
    leaving: LeavingWords?,
    paper: CharcoalRubbingPaper,
    warm: ImageBitmap,
) {
    val nx = cos(pose.phi)
    val ny = sin(pose.phi)
    drawClippedSheet(
        pose = pose,
        sheet = sheet,
        photo = photoRect(sheet),
        front = { from, to ->
            drawPart(paper.front, scale)
            val washed = 1 - smooth(0f, .3f, p)
            for (line in lines.indices) {
                drawSprite(warm, lines[line].box.inflate(9f), eased(washes(line)) * washed)
            }
            if (charcoal == null) return@drawClippedSheet
            drawPart(charcoal.kept, scale)
            val taken = charcoal.taken ?: return@drawClippedSheet
            for ((word, leave) in leaving?.words.orEmpty()) {
                val alpha = 1 - smooth(0f, .12f, (p - leave) / LETTER_FLIGHT)
                val low = word.left * nx + word.top * ny
                val high = word.right * nx + word.bottom * ny
                if (alpha > 0f && high > from && low < to) {
                    drawPart(taken, scale, alpha, within = word)
                }
            }
        },
        rear = {
            drawPart(paper.back, scale)
            if (charcoal != null) drawPart(charcoal.kept, scale, alpha = .2f)
        },
    )
}

private fun DrawScope.drawWordsTwice(
    words: List<List<LetterFlight>>,
    atlas: CharcoalRubbingAtlas,
    photo: Rect,
    slip: ImageBitmap,
    patch: ImageBitmap,
    colors: CharcoalRubbingColors,
) {
    if (words.isEmpty()) return
    val rounded = Path().apply { addRoundRect(RoundRect(photo, CornerRadius(13f, 13f))) }
    for (inPhoto in listOf(true, false)) {
        clipPath(rounded, if (inPhoto) ClipOp.Intersect else ClipOp.Difference) {
            for (word in words) {
                val first = word.first()
                val last = word.last()
                val look = letterLook(inPhoto, first.q, colors)
                val middle = (first.baseline + last.baseline) / 2 - first.cap / 2
                val tall = first.cap + 22f + abs(first.baseline - last.baseline)
                drawSprite(
                    if (inPhoto) slip else patch,
                    Rect(
                        first.x - first.cap - 5f,
                        middle - tall / 2,
                        last.x + last.cap + 5f,
                        middle + tall / 2,
                    ),
                    look.backingAlpha * first.visible,
                )
            }
            for (word in words) {
                for (letter in word) {
                    drawGlyph(
                        atlas = atlas,
                        char = letter.char,
                        frame = (letter.t * (LETTER_FRAMES - 1)).roundToInt(),
                        x = letter.x,
                        baseline = letter.baseline,
                        cap = letter.cap,
                        color = letterLook(inPhoto, letter.q, colors).ink,
                        alpha = letter.alpha * letter.visible,
                    )
                }
            }
        }
    }
}
