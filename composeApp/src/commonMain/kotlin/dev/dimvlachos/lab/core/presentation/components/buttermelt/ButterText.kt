package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.components.singingglasses.smoothShader
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.newsreader_semibold
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.jetbrains.compose.resources.Font

private const val LargestUndoScale = 1.3f

internal class ButterFonts(val serif: FontFamily, val sans: FontFamily)

@Composable
internal fun rememberButterFonts(): ButterFonts {
    val serif = Font(Res.font.newsreader_semibold, FontWeight.SemiBold)
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    return remember(serif, medium, bold) {
        ButterFonts(FontFamily(serif), FontFamily(medium, bold))
    }
}

internal class ButterWords(
    val title: String,
    val saved: List<String>,
    val undo: String,
    val deleted: String,
    val paused: String,
)

internal class ButterRowText(
    val name: TextLayoutResult,
    val from: TextLayoutResult,
    val time: TextLayoutResult,
)

internal class ButterPlaces(layout: ButterLayout, text: ButterRowText) {
    private val d = layout.density
    val width = (layout.rowWidth * d).roundToInt()
    val height = (layout.rowHeight * d).roundToInt()
    val inset = (14 * d).roundToInt()
    val line = max(1, d.roundToInt())
    val nameX = inset
    val nameY = (9 * d).roundToInt()
    val fromX = inset
    val fromY = nameY + text.name.size.height
    val timeX = width - inset - text.time.size.width
    val timeY = nameY + (text.name.size.height - text.time.size.height) / 2 + d.roundToInt()
}

internal class ButterTexts(
    val title: TextLayoutResult,
    val counts: List<TextLayoutResult>,
    val rows: List<ButterRowText>,
    val undo: TextLayoutResult,
    val deleted: TextLayoutResult,
    val paused: TextLayoutResult,
)

private val Centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

internal fun butterRowHeight(density: Density): Float =
    with(density) { max(62f, 9 + 24.sp.toDp().value + 18.sp.toDp().value + 11) }

internal fun butterHeadTop(wide: Boolean): Float = if (wide) 4f else 8f

internal fun butterListTop(density: Density, wide: Boolean): Float =
    with(density) { butterHeadTop(wide) + 50.sp.toDp().value + 10 }

internal fun butterTexts(
    measurer: TextMeasurer,
    density: Density,
    layout: ButterLayout,
    recipes: List<Recipe>,
    words: ButterWords,
    colors: ButterMeltColors,
    fonts: ButterFonts,
): ButterTexts {
    val d = layout.density
    val inset = (14 * d).roundToInt()
    val rowWidth = (layout.rowWidth * d).roundToInt()
    fun style(size: Int, lineHeight: Int, family: FontFamily, weight: FontWeight) =
        TextStyle(
            fontSize = size.sp,
            lineHeight = lineHeight.sp,
            fontFamily = family,
            fontWeight = weight,
            lineHeightStyle = Centred,
        )
    fun measure(text: String, style: TextStyle, widest: Int? = null, at: Density = density) =
        measurer.measure(
            text,
            style,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            softWrap = false,
            constraints =
                if (widest == null) Constraints() else Constraints(maxWidth = max(0, widest)),
            density = at,
        )
    val name =
        style(18, 24, fonts.serif, FontWeight.SemiBold)
            .copy(letterSpacing = (-.005).em, color = colors.ink)
    val from = style(13, 18, fonts.sans, FontWeight.Medium).copy(color = colors.muted)
    val time = style(13, 22, fonts.sans, FontWeight.Medium).copy(color = colors.muted)
    val title =
        style(29, 50, fonts.serif, FontWeight.SemiBold)
            .copy(letterSpacing = (-.02).em, color = colors.ink)
    // Undo's words stop growing where they would leave their button.
    val held = Density(density.density, min(density.fontScale, LargestUndoScale))
    val undo = style(18, 24, fonts.sans, FontWeight.Bold).copy(color = ButterMeltColors.Undo)
    val caption =
        style(12, 16, fonts.sans, FontWeight.Medium).copy(color = ButterMeltColors.Caption)
    val room =
        (layout.listWidth * d).roundToInt() - 2 * (22 * d).roundToInt() - (12 * d).roundToInt()
    var shrink = 1f
    var heading = measure(words.title, title)
    var counts = words.saved.map { measure(it, from) }
    var used = heading.size.width + counts.maxOf { it.size.width }
    while (used > room && room > 0) {
        shrink *= min(.98f, room.toFloat() / used)
        heading = measure(words.title, title.copy(fontSize = title.fontSize * shrink))
        counts = words.saved.map { measure(it, from.copy(fontSize = from.fontSize * shrink)) }
        used = heading.size.width + counts.maxOf { it.size.width }
    }
    return ButterTexts(
        heading,
        counts,
        recipes.map {
            val timed = measure(it.time, time)
            val nameRoom = rowWidth - 2 * inset - timed.size.width - (12 * d).roundToInt()
            ButterRowText(
                measure(it.name, name, nameRoom),
                measure(it.from, from, rowWidth - 2 * inset),
                timed,
            )
        },
        measure(words.undo, undo, at = held),
        measure(words.deleted, caption, at = held),
        measure(words.paused, caption, at = held),
    )
}

internal class ButterRowArt(
    val name: ButterName,
    ink: ImageBitmap,
    soft: ImageBitmap,
    dent: ImageBitmap,
    small: ImageBitmap,
) {
    val ink: Shader = smoothShader(ink)
    val soft: Shader = smoothShader(soft)
    val dent: Shader = smoothShader(dent)
    val small: Shader = smoothShader(small)
}

// What has to be drawn on the main thread: the rest of the work can be done anywhere.
internal class ButterRowShot(
    val name: ButterName,
    val namePixels: IntArray,
    val small: ImageBitmap,
    val density: Float,
)

private fun drawn(width: Int, height: Int, draw: CanvasDrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    val scope = CanvasDrawScope()
    scope.draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(width.toFloat(), height.toFloat()),
    ) {
        scope.draw()
    }
    return bitmap
}

internal fun butterShootRow(
    text: ButterRowText,
    layout: ButterLayout,
    colors: ButterMeltColors,
): ButterRowShot {
    val d = layout.density
    val places = ButterPlaces(layout, text)
    val padX = (10 * d).roundToInt()
    val padY = (6 * d).roundToInt()
    val width = max(1, text.name.size.width + 2 * padX)
    val height = text.name.size.height + 2 * padY
    val named =
        drawn(width, height) {
            drawText(text.name, topLeft = Offset(padX.toFloat(), padY.toFloat()))
        }
    val pixels = IntArray(width * height)
    named.readPixels(pixels, 0, 0, width, height)
    val small =
        drawn(places.width, places.height) {
            drawText(
                text.from,
                topLeft = Offset(places.fromX.toFloat(), places.fromY.toFloat()),
            )
            drawText(
                text.time,
                topLeft = Offset(places.timeX.toFloat(), places.timeY.toFloat()),
            )
            drawRect(
                colors.line,
                Offset(places.inset.toFloat(), 0f),
                Size((places.width - 2 * places.inset).toFloat(), places.line.toFloat()),
            )
        }
    small.freeze()
    val name =
        ButterName(
            width = max(1, text.name.size.width) / d,
            centreX = (places.nameX - padX + width / 2f) / d - layout.rowWidth / 2,
            centreY = layout.rowHeight / 2 - (places.nameY - padY + height / 2f) / d,
            pictureWidth = width / d,
            pictureHeight = height / d,
            inkWidth = width,
            inkHeight = height,
            smallWidth = places.width,
            smallHeight = places.height,
        )
    return ButterRowShot(name, pixels, small, d)
}

internal fun butterFinishRow(shot: ButterRowShot): ButterRowArt {
    val width = shot.name.inkWidth
    val height = shot.name.inkHeight
    val alpha = FloatArray(width * height) { (shot.namePixels[it] ushr 24).toFloat() }
    // The prototype's blur and dent were drawn for three pixels to the dp.
    val radius = max(1, (2 * shot.density / 3).roundToInt())
    val soft = blurred(blurred(alpha, width, height, radius), width, height, radius)
    // Sent to the screen ahead, so the first frame that shows them waits for nothing.
    fun sent(pixels: IntArray) = imageBitmapOf(pixels, width, height).also { it.prepareToDraw() }
    shot.small.prepareToDraw()
    return ButterRowArt(
        shot.name,
        sent(mask(alpha)),
        sent(mask(soft)),
        sent(dented(soft, width, height, max(1, (shot.density * 2 / 3).roundToInt()))),
        shot.small,
    )
}

private fun mask(alpha: FloatArray) =
    IntArray(alpha.size) { (alpha[it].toInt() shl 24) or 0xFFFFFF }

private fun blurred(from: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
    var source = from
    for (pass in 0 until 2) {
        val step = if (pass == 0) 1 else width
        val out = FloatArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                val at = if (pass == 0) x else y
                val limit = if (pass == 0) width else height
                var sum = 0f
                for (k in -radius..radius) {
                    if (at + k >= 0 && at + k < limit) sum += source[i + k * step]
                }
                out[i] = sum / (2 * radius + 1)
            }
        }
        source = out
    }
    return source
}

private fun dented(soft: FloatArray, width: Int, height: Int, step: Int): IntArray {
    fun depth(x: Int, y: Int) =
        soft[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)] / 255
    val length = sqrt(190f * 190 + 165f * 165 + 150f * 150)
    val lx = -190 / length
    val ly = 165 / length
    val lz = 150 / length
    fun lambert(value: Float): Float {
        val d = ((value + .28f) / 1.28f).coerceIn(0f, 1f)
        return d * (d * .35f + .65f)
    }
    val flat = lambert(lz)
    return IntArray(width * height) {
        val x = it % width
        val y = it / width
        var nx = (depth(x + step, y) - depth(x - step, y)) * 2.1f
        var ny = (depth(x, y - step) - depth(x, y + step)) * 2.1f
        val norm = sqrt(nx * nx + ny * ny + 1)
        nx /= norm
        ny /= norm
        val lit = lambert(nx * lx + ny * ly + lz / norm) / flat * (1 - depth(x, y) * .5f)
        butterOver(if (lit < 1) -(1 - lit.pow(.5f)) else (lit.pow(.5f) - 1) * 1.1f)
    }
}
