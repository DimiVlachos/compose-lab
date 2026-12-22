package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingPigments
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.Font

internal const val LETTER_FRAMES = 21

private const val CELL_BASELINE = 70f

@Composable
internal fun noteFont(): FontFamily =
    FontFamily(Font(Res.font.instrument_sans_medium, FontWeight.Medium))

internal data class LetterTarget(val x: Float, val baseline: Float, val cap: Float)

internal data class LetterFlight(
    val char: Char,
    val q: Float,
    val t: Float,
    val alpha: Float,
    val cap: Float,
    val x: Float,
    val baseline: Float,
    val visible: Float = 1f,
)

internal fun wordsOf(line: String): List<Int> {
    var word = 0
    return buildList {
        for (c in line) if (c == ' ') word++ else add(word)
    }
}

internal fun letterLeaves(lines: List<PlaqueLine>, sheet: Size): List<FloatArray> {
    val nx = cos(PEEL_ANGLE)
    val ny = sin(PEEL_ANGLE)
    val full = sheet.width * nx + sheet.height * ny - CURL_REACH
    val leaves = MutableList(lines.size) { FloatArray(0) }
    var previous = -1f
    for (line in lines.indices.reversed()) {
        val box = lines[line].box
        val at = (1 - (box.right * nx + box.center.y * ny) / full - .02f).coerceIn(.03f, .32f)
        val go = max(at, previous + .045f)
        previous = go
        val words = wordsOf(lines[line].text)
        leaves[line] = FloatArray(words.size) { go + words[it] * .003f + (it + 1) * .0004f }
    }
    return leaves
}

internal fun flight(
    letter: PlaqueChar,
    leave: Float,
    target: LetterTarget,
    p: Float,
): LetterFlight? {
    val q = ((p - leave) / LETTER_FLIGHT).coerceIn(0f, 1f)
    if (q <= 0f) return null
    val t = quint(q)
    val side = quint(q.pow(.8f))
    val arc = sin(PI.toFloat() * t)
    val from = letter.box.center.x
    return LetterFlight(
        char = letter.char,
        q = q,
        t = t,
        alpha = letterAlpha(q),
        cap = letter.capHeight + (target.cap - letter.capHeight) * t,
        x = from + (target.x - from) * side,
        baseline = letter.baseline + (target.baseline - letter.baseline) * t - arc * 6f,
    )
}

// A flying letter comes in a little ahead of its slip: any slower, and in the dark the slip hides
// the charcoal before the letter has taken its place.
internal fun letterAlpha(q: Float): Float = smooth(0f, .08f, q)

internal class LetterLook(val ink: Color, val backing: Color, val backingAlpha: Float)

internal fun paperColor(colors: CharcoalRubbingColors): Color =
    CharcoalRubbingPigments.Paper.let {
        Color(
            red = it.red * colors.paperShade,
            green = it.green * colors.paperShade,
            blue = it.blue * colors.paperShade,
        )
    }

// Ink and slip go by where the letter is, not by time: coal on a slip of the sheet's paper over the
// photo, the note's ink on a patch of its page outside it.
internal fun letterLook(inPhoto: Boolean, q: Float, colors: CharcoalRubbingColors): LetterLook =
    if (inPhoto) {
        LetterLook(
            CharcoalRubbingPigments.Charcoal,
            paperColor(colors),
            .96f * smooth(0f, .1f, q),
        )
    } else {
        LetterLook(colors.ink, colors.page, .94f * (1 - smooth(.97f, 1f, q)))
    }

internal fun rowTargets(
    measurer: TextMeasurer,
    layout: TextLayoutResult,
    origin: Offset,
    cap: Float,
): List<LetterTarget> {
    val input = layout.layoutInput
    val text = input.text.text
    val glyphs = text.toSet().toList()
    // Each glyph's own advance, not its box in the row: kerning with the next letter narrows the
    // box without moving the glyph. A glyph to a line gives them all in one layout.
    val alone =
        measurer.measure(
            text = glyphs.joinToString("\n"),
            style = input.style,
            density = input.density,
            layoutDirection = input.layoutDirection,
        )
    val advances = glyphs.indices.associate { glyphs[it] to alone.getLineRight(it) }
    return text.indices
        .filter { text[it] != ' ' }
        .map {
            val baseline = layout.getLineBaseline(layout.getLineForOffset(it))
            LetterTarget(
                origin.x + layout.getBoundingBox(it).left + advances.getValue(text[it]) / 2,
                origin.y + baseline,
                cap,
            )
        }
}

internal class CharcoalRubbingAtlas(val image: ImageBitmap, private val rows: Map<Char, Int>) {
    fun row(char: Char): Int = rows.getValue(char)
}

internal fun bakeAtlas(
    chars: Set<Char>,
    measurer: TextMeasurer,
    plaque: FontFamily,
    note: FontFamily,
): CharcoalRubbingAtlas = prepareAtlas(chars, measurer, plaque, note)()

// Off-main text layout isn't known to be safe on skiko, so the glyphs are laid out and rasterised
// on the caller's thread; what this returns belongs on a background one.
internal fun prepareAtlas(
    chars: Set<Char>,
    measurer: TextMeasurer,
    plaque: FontFamily,
    note: FontFamily,
): () -> CharcoalRubbingAtlas {
    val ordered = chars.toList()
    val from = GlyphRaster(measurer, plaque, FontWeight.Bold)
    val to = GlyphRaster(measurer, note, FontWeight.Medium)
    val glyphs = ordered.map { from.of(it) to to.of(it) }
    return { morphs(ordered, glyphs.map { (a, b) -> signedDistance(a) to signedDistance(b) }) }
}

private fun morphs(
    ordered: List<Char>,
    fields: List<Pair<FloatArray, FloatArray>>,
): CharcoalRubbingAtlas {
    val cell = LETTER_CELL
    val width = cell * LETTER_FRAMES
    val height = cell * ordered.size
    val pixels = IntArray(width * height)
    val grain = valueNoise(cell, cell, 3.1f, 61)
    fields.forEachIndexed { row, (a, b) ->
        for (frame in 0 until LETTER_FRAMES) {
            val t = frame / (LETTER_FRAMES - 1f)
            val rough = (1 - t) * (1 - t)
            for (y in 0 until cell) {
                for (x in 0 until cell) {
                    val i = y * cell + x
                    val v = a[i] + (b[i] - a[i]) * t + (grain[i] - .5f) * 3 * rough
                    val speckle = smooth(.12f, .5f, grain[i]) * .9f + .06f
                    val alpha = (v / 2.2f + .5f).coerceIn(0f, 1f) * (1 + (speckle - 1) * rough)
                    pixels[(row * cell + y) * width + frame * cell + x] =
                        0x00FFFFFF or ((alpha * 255).roundToInt() shl 24)
                }
            }
        }
    }
    return CharcoalRubbingAtlas(
        imageBitmapOf(pixels, width, height),
        ordered.withIndex().associate { it.value to it.index },
    )
}

private class GlyphRaster(
    private val measurer: TextMeasurer,
    private val font: FontFamily,
    private val weight: FontWeight,
) {
    private val size = LETTER_CAP / capRatio(measurer, font, weight)

    fun of(char: Char): IntArray {
        val cell = LETTER_CELL
        val one = Density(1f, 1f)
        val layout =
            measurer.measure(
                text = char.toString(),
                style = TextStyle(fontFamily = font, fontWeight = weight, fontSize = size.sp),
                density = one,
                layoutDirection = LayoutDirection.Ltr,
            )
        val bitmap = ImageBitmap(cell, cell)
        CanvasDrawScope().draw(
            one,
            LayoutDirection.Ltr,
            Canvas(bitmap),
            Size(cell.toFloat(), cell.toFloat()),
        ) {
            drawText(
                layout,
                color = Color.White,
                topLeft =
                    Offset(
                        cell / 2f - layout.getLineRight(0) / 2,
                        CELL_BASELINE - layout.firstBaseline,
                    ),
            )
        }
        return IntArray(cell * cell).also { bitmap.readPixels(it) }
    }
}

private fun signedDistance(pixels: IntArray): FloatArray {
    val cell = LETTER_CELL
    val ink = BooleanArray(cell * cell) { (pixels[it] ushr 24) > 127 }
    val outside = distanceToInk(ink, cell, cell)
    val inside = distanceToInk(BooleanArray(cell * cell) { !ink[it] }, cell, cell)
    return FloatArray(cell * cell) {
        inside[it] - outside[it] + ((pixels[it] ushr 24) / 255f - .5f) * .6f
    }
}

internal val LetterFlight.cell: Rect
    get() = glyphCell(x, baseline, cap)

private fun glyphCell(x: Float, baseline: Float, cap: Float): Rect {
    val scale = cap / LETTER_CAP
    val size = LETTER_CELL * scale
    return Rect(Offset(x - size / 2, baseline - CELL_BASELINE * scale), Size(size, size))
}

internal fun DrawScope.drawGlyph(
    atlas: CharcoalRubbingAtlas,
    char: Char,
    frame: Int,
    x: Float,
    baseline: Float,
    cap: Float,
    color: Color,
    alpha: Float,
) {
    val scale = cap / LETTER_CAP
    val cell = glyphCell(x, baseline, cap)
    withTransform(
        {
            translate(cell.left, cell.top)
            scale(scale, scale, Offset.Zero)
        },
    ) {
        drawImage(
            atlas.image,
            srcOffset = IntOffset(frame * LETTER_CELL, atlas.row(char) * LETTER_CELL),
            srcSize = IntSize(LETTER_CELL, LETTER_CELL),
            dstSize = IntSize(LETTER_CELL, LETTER_CELL),
            alpha = alpha,
            colorFilter = ColorFilter.tint(color),
            filterQuality = FilterQuality.Medium,
        )
    }
}

private fun quint(q: Float) = q * q * q * (q * (6 * q - 15) + 10)
