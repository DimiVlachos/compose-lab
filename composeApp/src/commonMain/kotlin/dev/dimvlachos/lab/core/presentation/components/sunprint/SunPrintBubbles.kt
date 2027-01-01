package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal const val ArtPerUnit = 3f
private const val ShadowPerUnit = 1.5f

private val ShadowBlurs = floatArrayOf(2f, 5f, 11f)

private const val Film = 84f
private const val Rim = 120f
private const val Corner = 19f
private const val Tail = 6f

internal class Letters(
    val layout: TextLayoutResult,
    val width: Float,
    val height: Float,
    val date: Boolean,
)

internal fun lineRoom(width: Float): Float = min(258f, width * .725f) - 28f

// The measurer must have density 1 and the reader's font scale, so that it measures in dp.
internal fun TextMeasurer.letters(text: String, style: TextStyle, room: Float): Letters {
    val layout =
        measure(
            text,
            style.copy(
                lineHeightStyle =
                    LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            ),
            constraints = Constraints(maxWidth = room.toInt()),
        )
    var widest = 0f
    for (line in 0 until layout.lineCount) {
        widest = max(widest, layout.getLineRight(line) - layout.getLineLeft(line))
    }
    return Letters(layout, ceil(widest) + 28f, layout.size.height + 18f, date = false)
}

internal fun TextMeasurer.dateLetters(text: String, style: TextStyle): Letters {
    val layout = measure(text, style, softWrap = false)
    return Letters(layout, layout.size.width + 10f, max(22f, layout.size.height + 6f), date = true)
}

// [width] by [height] in its own units, with [ArtPad] round it.
internal class MessageArt(
    val width: Float,
    val height: Float,
    val perUnit: Float,
    val colour: ImageBitmap,
    val stencil: Stencil?,
    val shadows: List<ImageBitmap>,
    val gloss: ImageBitmap?,
)

private fun drawn(
    width: Float,
    height: Float,
    perUnit: Float,
    draw: DrawScope.() -> Unit,
): ImageBitmap {
    val wide = ceil((width + 2 * ArtPad) * perUnit).toInt()
    val high = ceil((height + 2 * ArtPad) * perUnit).toInt()
    val image = ImageBitmap(wide, high)
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(image),
        Size(wide.toFloat(), high.toFloat()),
    ) {
        withTransform(
            {
                scale(perUnit, perUnit, Offset.Zero)
                translate(ArtPad, ArtPad)
            },
        ) {
            draw()
        }
    }
    image.freeze()
    return image
}

private fun ImageBitmap.pixelArray(): IntArray = IntArray(width * height).also { readPixels(it) }

private fun bubblePath(width: Float, height: Float, mine: Boolean, inset: Float): Path {
    val round = CornerRadius(Corner - inset)
    val tail = CornerRadius(Tail - inset)
    return Path().apply {
        addRoundRect(
            RoundRect(
                Rect(inset, inset, width - inset, height - inset),
                topLeft = round,
                topRight = round,
                bottomRight = if (mine) tail else round,
                bottomLeft = if (mine) round else tail,
            ),
        )
    }
}

private fun DrawScope.words(letters: Letters, color: Color) {
    val at =
        if (letters.date) {
            Offset(
                (letters.width - letters.layout.size.width) / 2f,
                (letters.height - letters.layout.size.height) / 2f,
            )
        } else {
            Offset(14f, 9f)
        }
    drawText(letters.layout, color, at)
}

internal fun dateArt(letters: Letters, colors: SunPrintColors): MessageArt =
    MessageArt(
        letters.width,
        letters.height,
        ArtPerUnit,
        drawn(letters.width, letters.height, ArtPerUnit) { words(letters, colors.date) },
        stencil = null,
        shadows = emptyList(),
        gloss = null,
    )

internal fun bubbleArt(letters: Letters, mine: Boolean, colors: SunPrintColors): MessageArt =
    paintBubble(letters, mine, colors).finish()

// Painting text has to happen on the main thread; [finish] can run off it.
internal class PaintedBubble(
    private val width: Float,
    private val height: Float,
    private val colour: ImageBitmap,
    private val film: ImageBitmap,
    private val words: ImageBitmap,
) {
    fun finish(): MessageArt {
        fun ImageBitmap.levels(): ByteArray {
            val pixels = pixelArray()
            return ByteArray(pixels.size) { pixels[it].toByte() }
        }
        val stencil =
            Stencil(
                film.width,
                film.height,
                ArtPerUnit,
                film.levels(),
                words.levels(),
                fern = null,
            )
        val pixels = colour.pixelArray()
        return MessageArt(
            width,
            height,
            ArtPerUnit,
            colour,
            stencil,
            shadows(pixels, colour.width, colour.height, ArtPerUnit, blurScale = 1f),
            gloss(pixels, colour.width, colour.height),
        )
    }
}

internal fun paintBubble(letters: Letters, mine: Boolean, colors: SunPrintColors): PaintedBubble {
    val w = letters.width
    val h = letters.height
    val colour =
        drawn(w, h, ArtPerUnit) {
            drawPath(bubblePath(w, h, mine, 0f), if (mine) colors.mine else colors.theirs)
            if (!mine) {
                drawPath(bubblePath(w, h, false, .5f), colors.theirsLine, style = Stroke(1f))
            }
            words(letters, if (mine) colors.mineInk else colors.theirsInk)
        }
    // The film is a little darker at its rim, as the prototype adds a stroke of light to its fill.
    fun grey(level: Float) = Color(level / 255f, level / 255f, level / 255f)
    val film =
        drawn(w, h, ArtPerUnit) {
            drawRect(Color.Black, Offset(-ArtPad, -ArtPad), Size(w + 2 * ArtPad, h + 2 * ArtPad))
            drawPath(bubblePath(w, h, mine, 0f), grey(Film), blendMode = BlendMode.Plus)
            drawPath(
                bubblePath(w, h, mine, 1.1f),
                grey(Rim),
                style = Stroke(2.2f),
                blendMode = BlendMode.Plus,
            )
        }
    val words =
        drawn(w, h, ArtPerUnit) {
            drawRect(Color.Black, Offset(-ArtPad, -ArtPad), Size(w + 2 * ArtPad, h + 2 * ArtPad))
            words(letters, Color.White)
        }
    return PaintedBubble(w, h, colour, film, words)
}

internal fun fernArt(colors: SunPrintColors, dark: Boolean): MessageArt =
    timedBake("fern") {
        val (colour, density) = drawFern(colors, dark)
        val pixels = colour.pixelArray()
        MessageArt(
            FernWidth,
            FernHeight,
            FernPerUnit,
            colour,
            Stencil(colour.width, colour.height, FernPerUnit, film = null, words = null, density),
            // A fern's unit is smaller than a dp once it is laid out, so its blur spreads over
            // more.
            shadows(pixels, colour.width, colour.height, FernPerUnit, blurScale = 1.6f),
            gloss = null,
        )
    }

private fun shadows(
    pixels: IntArray,
    wide: Int,
    high: Int,
    perUnit: Float,
    blurScale: Float,
): List<ImageBitmap> {
    val step = perUnit / ShadowPerUnit
    val across = ceil(wide / step).toInt()
    val down = ceil(high / step).toInt()
    val shape = FloatArray(across * down)
    val count = FloatArray(across * down)
    for (y in 0 until high) {
        val row = min(down - 1, (y / step).toInt()) * across
        for (x in 0 until wide) {
            val at = row + min(across - 1, (x / step).toInt())
            shape[at] += (pixels[y * wide + x] ushr 24).toFloat()
            count[at] += 1f
        }
    }
    for (i in shape.indices) shape[i] /= max(1f, count[i]) * 255f
    return ShadowBlurs.map { blur ->
        val radius = max(1, (blur * blurScale * ShadowPerUnit / 2f).toInt())
        var soft = shape
        repeat(3) {
            soft = boxed(boxed(soft, across, down, radius, true), across, down, radius, false)
        }
        imageBitmapOf(
            IntArray(across * down) { argb(0f, .01f, .03f, soft[it]) },
            across,
            down,
        )
    }
}

private fun boxed(
    source: FloatArray,
    wide: Int,
    high: Int,
    radius: Int,
    rows: Boolean,
): FloatArray {
    val out = FloatArray(source.size)
    val lines = if (rows) high else wide
    val length = if (rows) wide else high
    val step = if (rows) 1 else wide
    val size = 2 * radius + 1
    for (line in 0 until lines) {
        val start = if (rows) line * wide else line
        var sum = 0f
        for (i in 0..min(radius, length - 1)) sum += source[start + i * step]
        for (i in 0 until length) {
            out[start + i * step] = sum / size
            if (i + radius + 1 < length) sum += source[start + (i + radius + 1) * step]
            if (i - radius >= 0) sum -= source[start + (i - radius) * step]
        }
    }
    return out
}

private fun gloss(pixels: IntArray, wide: Int, high: Int): ImageBitmap {
    val out =
        IntArray(pixels.size) {
            val y = (it / wide + .5f) / ArtPerUnit
            val d = (y - ArtPad - 1.5f) / 1.5f
            argb(1f, 1f, 1f, (pixels[it] ushr 24) / 255f * exp(-d * d) * .16f)
        }
    return imageBitmapOf(out, wide, high)
}

private fun DrawScope.placed(
    art: MessageArt,
    x: Float,
    y: Float,
    scale: Float,
    rotation: Float,
    perUnit: Float,
    reveal: Float,
    draw: DrawScope.() -> Unit,
) {
    withTransform(
        {
            translate(x, y)
            rotate(rotation * 180f / PI.toFloat(), Offset.Zero)
            scale(scale, scale, Offset.Zero)
            translate(-art.width / 2f - ArtPad, -art.height / 2f - ArtPad)
        },
    ) {
        if (reveal >= 1f) {
            withTransform({ scale(1f / perUnit, 1f / perUnit, Offset.Zero) }) { draw() }
            return@withTransform
        }
        val high = art.height + 2 * ArtPad
        val box = Rect(0f, 0f, art.width + 2 * ArtPad, high)
        drawIntoCanvas { it.saveLayer(box, Paint()) }
        withTransform({ scale(1f / perUnit, 1f / perUnit, Offset.Zero) }) { draw() }
        val edge = (reveal * 1.14f - .02f) * high
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Black, Color.Transparent),
                startY = edge - .10f * high,
                endY = edge,
            ),
            size = box.size,
            blendMode = BlendMode.DstIn,
        )
        drawIntoCanvas { it.restore() }
    }
}

internal fun DrawScope.message(
    art: MessageArt,
    x: Float,
    y: Float,
    scale: Float,
    rotation: Float,
    film: Float = 0f,
    warm: Float = 0f,
    reveal: Float = 1f,
) {
    if (reveal <= 0f) return
    val heat = 1f + .03f * warm * film
    val tint =
        if (heat > 1f) {
            ColorFilter.colorMatrix(
                ColorMatrix().apply { setToScale(heat, heat, 1f, 1f) },
            )
        } else {
            null
        }
    placed(art, x, y, scale, rotation, art.perUnit, reveal) {
        drawImage(art.colour, alpha = 1f - .06f * film, colorFilter = tint)
        val gloss = art.gloss
        if (gloss != null && film > 0f) {
            drawImage(gloss, alpha = film, blendMode = BlendMode.Plus)
        }
    }
}

internal fun DrawScope.messageShadow(
    art: MessageArt,
    x: Float,
    y: Float,
    scale: Float,
    rotation: Float,
    strength: Float,
    height: Float = 0f,
    reveal: Float = 1f,
) {
    if (art.shadows.isEmpty() || reveal <= 0f || strength <= 0f) return
    val level = height.coerceIn(0f, 1f) * (art.shadows.size - 1)
    val below = min(floor(level).toInt(), art.shadows.size - 2)
    val f = level - below
    placed(art, x, y, scale, rotation, ShadowPerUnit, reveal) {
        if (f < 1f) drawImage(art.shadows[below], alpha = (strength * (1f - f)).coerceAtMost(1f))
        if (f > 0f) drawImage(art.shadows[below + 1], alpha = (strength * f).coerceAtMost(1f))
    }
}
