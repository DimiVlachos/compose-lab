package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val ZeroWidthNonJoiner = 0x200C
private const val ZeroWidthJoiner = 0x200D

private val Regional = 0x1F1E6..0x1F1FF

// Scripts whose letters change shape or order with their neighbours, so a word stays whole.
private val Joined =
    listOf(
        0x0600..0x07FF,
        0x0840..0x085F,
        0x08A0..0x0DFF,
        0x0F00..0x109F,
        0x1780..0x18AF,
        0xA840..0xA87F,
        0xFB50..0xFDFF,
        0xFE70..0xFEFC,
        0x10D00..0x10D3F,
        0x1E900..0x1E95F,
    )

private enum class Jamo {
    L,
    V,
    T,
    LV,
    LVT,
}

// commonMain has no grapheme iterator, so the rules are these: a piece takes in surrogate pairs,
// combining marks, variation selectors, skin tones, keycaps, flag tags and whatever a zero-width
// joiner ties on, regional letters pair up, Hangul jamo join, and with [words] a joined script goes
// by the word.
internal fun cutPieces(text: String, words: Boolean = true): List<Piece> {
    val pieces = mutableListOf<Piece>()
    var start = 0
    while (start < text.length) {
        val first = text.codePoint(start)
        var end = start + width(first)
        var last = first
        var pairing = first in Regional
        while (end < text.length) {
            val next = text.codePoint(end)
            val taken =
                when {
                    next == ZeroWidthJoiner -> {
                        end += 1
                        if (end < text.length && !text[end].isWhitespace()) {
                            last = text.codePoint(end)
                            end += width(last)
                        }
                        continue
                    }
                    extends(next) -> true
                    pairing && next in Regional -> true
                    joins(jamo(last), jamo(next)) -> true
                    words && joined(first) && joined(next) -> true
                    else -> false
                }
            if (!taken) break
            if (next in Regional) pairing = false
            if (!extends(next)) last = next
            end += width(next)
        }
        pieces += Piece(text.substring(start, end), start, end)
        start = end
    }
    return pieces
}

private fun String.codePoint(at: Int): Int {
    val high = this[at]
    if (high.isHighSurrogate() && at + 1 < length && this[at + 1].isLowSurrogate()) {
        return 0x10000 + ((high.code - 0xD800) shl 10) + (this[at + 1].code - 0xDC00)
    }
    return high.code
}

private fun width(codePoint: Int): Int = if (codePoint > 0xFFFF) 2 else 1

private fun joined(codePoint: Int): Boolean = Joined.any { codePoint in it }

private fun extends(codePoint: Int): Boolean =
    when (codePoint) {
        ZeroWidthNonJoiner,
        ZeroWidthJoiner,
        0x0E33,
        0x0EB3,
        0xFF9E,
        0xFF9F,
        in 0x1F3FB..0x1F3FF,
        in 0xE0020..0xE007F,
        in 0xE0100..0xE01EF -> true
        else ->
            codePoint <= 0xFFFF &&
                when (codePoint.toChar().category) {
                    CharCategory.NON_SPACING_MARK,
                    CharCategory.COMBINING_SPACING_MARK,
                    CharCategory.ENCLOSING_MARK -> true
                    else -> false
                }
    }

private fun jamo(codePoint: Int): Jamo? =
    when (codePoint) {
        in 0x1100..0x115F,
        in 0xA960..0xA97C -> Jamo.L
        in 0x1160..0x11A7,
        in 0xD7B0..0xD7C6 -> Jamo.V
        in 0x11A8..0x11FF,
        in 0xD7CB..0xD7FB -> Jamo.T
        in 0xAC00..0xD7A3 -> if ((codePoint - 0xAC00) % 28 == 0) Jamo.LV else Jamo.LVT
        else -> null
    }

private fun joins(before: Jamo?, after: Jamo?): Boolean =
    when (before) {
        Jamo.L -> after == Jamo.L || after == Jamo.V || after == Jamo.LV || after == Jamo.LVT
        Jamo.LV,
        Jamo.V -> after == Jamo.V || after == Jamo.T
        Jamo.LVT,
        Jamo.T -> after == Jamo.T
        null -> false
    }

internal class PiecePlace(val piece: Piece, val left: Float, val right: Float) {
    val centre
        get() = (left + right) / 2f
}

internal fun placePieces(
    pieces: List<Piece>,
    layout: TextLayoutResult,
    density: Float,
): List<PiecePlace> = pieces.map { piece ->
    var left = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    for (i in piece.start until piece.end) {
        val box = layout.getBoundingBox(i)
        left = min(left, box.left)
        right = max(right, box.right)
    }
    val mirrored = layout.getBidiRunDirection(piece.start) == ResolvedTextDirection.Rtl
    val placed = if (mirrored) Piece(piece.text, piece.start, piece.end, rtl = true) else piece
    PiecePlace(placed, left / density, right / density)
}

internal fun SinkPlugState.follow(
    layout: TextLayoutResult,
    density: Float,
    quiet: Boolean = false,
): List<PiecePlace> {
    val places = placePieces(cutPieces(layout.layoutInput.text.text), layout, density)
    sync(
        places.map { it.piece },
        FloatArray(places.size) { places[it].centre },
        quiet,
        wide = FloatArray(places.size) { places[it].right - places[it].left },
    )
    return places
}

internal class LineSpan(val left: Float, val right: Float)

internal fun composingLine(
    places: List<PiecePlace>,
    composition: TextRange?,
    textStart: Float,
    textWidth: Float,
    scroll: Float,
): LineSpan? {
    if (composition == null || composition.collapsed) return null
    var left = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    for (place in places) {
        if (place.piece.start >= composition.max || place.piece.end <= composition.min) continue
        left = min(left, place.left)
        right = max(right, place.right)
    }
    val from = max(textStart, textStart + left - scroll)
    val to = min(textStart + textWidth, textStart + right - scroll)
    return if (from < to) LineSpan(from, to) else null
}

// Each middle is where a line of Latin letters has its own, so that a piece sits on the field's
// baseline whatever font it falls back to. The shadow is soft enough for one pixel to the dp.
internal class PieceSprite(
    val ink: ImageBitmap,
    val inkWidth: Float,
    val inkMiddle: Float,
    val shadow: ImageBitmap,
    val shadowMiddle: Float,
)

private const val Margin = 14f
private const val Kept = 96

// The prototype's two blurs of a letter, as boxes run three times over.
private const val NearBlur = 2
private const val FarBlur = 5

internal class SinkPlugSprites(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
    private val density: Density,
    private val lip: Color,
    private val shade: Float,
    private val rim: Color,
) {
    private data class Key(val text: String, val rtl: Boolean)

    private class Drawn(val image: ImageBitmap, val middle: Float)

    private val kept = LinkedHashMap<Key, PieceSprite>()
    private val flatDensity = Density(1f, density.fontScale)
    private val inkBaseline = baseline(density)
    private val flatBaseline = baseline(flatDensity)

    // How far under the middle of the field its text's baseline lies, in dp.
    val baseline: Float
        get() = inkBaseline / density.density

    fun of(piece: Piece): PieceSprite {
        val key = Key(piece.text, piece.rtl)
        return kept[key]
            ?: picture(key).also {
                if (kept.size >= Kept) kept.remove(kept.keys.first())
                kept[key] = it
            }
    }

    fun has(piece: Piece): Boolean = Key(piece.text, piece.rtl) in kept

    fun letGo(state: SinkPlugState) {
        val outgrown = state.outgrown
        if (outgrown.isEmpty()) return
        state.everyLetter { letter ->
            outgrown.removeAll { it.text == letter.piece.text && it.rtl == letter.piece.rtl }
        }
        for (piece in outgrown) kept.remove(Key(piece.text, piece.rtl))
        outgrown.clear()
    }

    private fun laid(text: String, style: TextStyle, density: Density): TextLayoutResult =
        measurer.measure(text, style, softWrap = false, maxLines = 1, density = density)

    private fun baseline(density: Density): Float {
        val line = laid("x", style, density)
        return line.firstBaseline - line.size.height / 2f
    }

    private fun picture(key: Key): PieceSprite {
        val scale = density.density
        val way = if (key.rtl) TextDirection.Rtl else TextDirection.Ltr
        val facing = style.copy(textDirection = way)
        val lipped = facing.copy(shadow = Shadow(lip, Offset(0f, .8f * scale), 0f))
        val ink = drawn(key.text, lipped, density, inkBaseline)
        ink.image.freeze()
        ink.image.prepareToDraw()
        val flat = drawn(key.text, facing, flatDensity, flatBaseline)
        val shadow = shadowOf(flat.image)
        shadow.prepareToDraw()
        return PieceSprite(ink.image, ink.image.width / scale, ink.middle, shadow, flat.middle)
    }

    private fun drawn(
        text: String,
        style: TextStyle,
        density: Density,
        baseline: Float,
    ): Drawn {
        val layout = laid(text, style, density)
        val margin = ceil(Margin * density.density).toInt()
        val image = ImageBitmap(layout.size.width + 2 * margin, layout.size.height + 2 * margin)
        val canvas = Canvas(image)
        canvas.translate(margin.toFloat(), margin.toFloat())
        TextPainter.paint(canvas, layout)
        return Drawn(image, margin + layout.firstBaseline - baseline)
    }

    private fun shadowOf(letter: ImageBitmap): ImageBitmap {
        val width = letter.width
        val height = letter.height
        val pixels = IntArray(width * height)
        letter.readPixels(pixels)
        val alpha = FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
        val near = blurred(alpha, width, height, NearBlur)
        val far = blurred(alpha, width, height, FarBlur)
        val light = rim.toArgb() and 0xFFFFFF
        for (i in pixels.indices) {
            val dent = near[i] + .55f * far[i] * (1f - near[i])
            val dark = smooth(.30f, .85f, dent) * shade
            val bright = smooth(.03f, .17f, dent) * (1f - smooth(.20f, .42f, dent)) * rim.alpha
            val both = bright + dark * (1f - bright)
            pixels[i] =
                if (both <= 0f) {
                    0
                } else {
                    val share = bright / both
                    val red = ((light shr 16 and 255) * share).roundToInt()
                    val green = ((light shr 8 and 255) * share).roundToInt()
                    val blue = ((light and 255) * share).roundToInt()
                    ((both * 255f).roundToInt() shl 24) or (red shl 16) or (green shl 8) or blue
                }
        }
        return imageBitmapOf(pixels, width, height)
    }

    private fun blurred(source: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
        var from = source.copyOf()
        var to = FloatArray(source.size)
        repeat(3) {
            boxPass(from, to, lines = height, length = width, step = 1, stride = width, radius)
            boxPass(to, from, lines = width, length = height, step = width, stride = 1, radius)
        }
        return from
    }

    private fun boxPass(
        from: FloatArray,
        to: FloatArray,
        lines: Int,
        length: Int,
        step: Int,
        stride: Int,
        radius: Int,
    ) {
        val share = 1f / (2 * radius + 1)
        for (line in 0 until lines) {
            val start = line * stride
            var sum = 0f
            for (i in 0..min(radius, length - 1)) sum += from[start + i * step]
            for (i in 0 until length) {
                to[start + i * step] = sum * share
                if (i + radius + 1 < length) sum += from[start + (i + radius + 1) * step]
                if (i - radius >= 0) sum -= from[start + (i - radius) * step]
            }
        }
    }
}
