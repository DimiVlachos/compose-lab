package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import org.jetbrains.compose.resources.Font

@Composable
internal fun rememberWaterGlassFont(): FontFamily {
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    return remember(medium, bold) { FontFamily(medium, bold) }
}

internal data class Place(val city: String, val airport: String)

// A letter or an arrow of the row. Side 0 reads from the first place to the second, side 1 back.
// [x] is from the row's left edge and [top] from the stage's, in dp. An arrow has no [text].
internal class RowPiece(
    val side: Int,
    val x: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val text: TextLayoutResult?,
    val small: Boolean,
)

// The pieces painted into [sheet], each in its cell, and the first side's again into [water], which
// is what the water shows.
internal class GlassRow(
    val pieces: List<RowPiece>,
    val sheet: ImageBitmap,
    val cells: List<IntRect>,
    val water: ImageBitmap,
)

// Room around each cell's ink: two clear pixels, and two for a glyph that overhangs.
internal const val CellPadding = 4
private const val SheetWidth = 1024

// The water's copy has this many pixels to a dp, and this many clear ones at its edges.
internal const val WaterScale = 1.5f
internal const val WaterMargin = 2

private const val SmallFontLimit = 1.3f

internal fun layoutRow(
    plan: GlassPlan,
    from: Place,
    to: Place,
    measurer: TextMeasurer,
    density: Density,
    names: TextStyle,
    airports: TextStyle,
): List<RowPiece> {
    val dp = density.density
    fun measure(text: String, style: TextStyle) =
        measurer.measure(text, style, softWrap = false, maxLines = 1)
    fun TextStyle.sized(size: Float) =
        copy(
            // Through toSp, so the row's sizes don't grow with the phone's font size.
            fontSize = with(density) { size.dp.toSp() },
            lineHeight = 1.3.em,
            lineHeightStyle =
                LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    fun width(text: String, style: TextStyle) = measure(text, style).size.width / dp
    fun fitted(text: String, style: TextStyle, limit: Float): String {
        if (width(text, style) <= limit + .5f) return text
        var count = text.length - 1
        while (count > 1 && width(text.take(count).trimEnd() + "…", style) > limit) count--
        return text.take(count).trimEnd() + "…"
    }

    val natural = names.sized(plan.nameSize)
    val fit = rowFit(plan, width(from.city, natural), width(to.city, natural))
    val name = names.sized(plan.nameSize * fit.scale)
    // The airports grow with the font size only so far, there being no room below them.
    val airport = airports.sized(plan.smallSize * min(density.fontScale, SmallFontLimit))
    val cities =
        listOf(fitted(from.city, name, fit.leftWidth), fitted(to.city, name, fit.rightWidth))
    val codes =
        listOf(
            fitted(from.airport, airport, plan.rowWidth / 2 - 4),
            fitted(to.airport, airport, plan.rowWidth / 2 - 4),
        )

    val pieces = mutableListOf<RowPiece>()
    fun word(side: Int, text: String, x: Float, line: Float, style: TextStyle, small: Boolean) {
        val whole = measure(text, style)
        for (i in text.indices) {
            if (text[i] == ' ') continue
            val box = whole.getBoundingBox(i)
            val letter = measure(text[i].toString(), style)
            val height = letter.size.height / dp
            pieces +=
                RowPiece(
                    side,
                    x + box.left / dp,
                    line - height / 2,
                    box.width / dp,
                    height,
                    letter,
                    small,
                )
        }
    }
    for (side in 0..1) {
        val left = cities[side]
        val right = cities[1 - side]
        val leftWidth = width(left, name)
        val rightWidth = width(right, name)
        word(side, left, 0f, plan.nameLine, name, small = false)
        word(side, right, plan.rowWidth - rightWidth, plan.nameLine, name, small = false)
        word(side, codes[side], 1f, plan.smallLine, airport, small = true)
        val farCode = codes[1 - side]
        val farX = plan.rowWidth - width(farCode, airport) - 1
        word(side, farCode, farX, plan.smallLine, airport, small = true)
        val reach = arrowHead(plan) + arrowStroke(plan) / 2
        pieces +=
            RowPiece(
                side,
                plan.arrowLeft(leftWidth, rightWidth),
                plan.nameLine + 1 - reach,
                plan.arrowWidth,
                2 * reach,
                text = null,
                small = false,
            )
    }
    return pieces
}

private fun arrowHead(plan: GlassPlan) = plan.arrowWidth * .2f

private fun arrowStroke(plan: GlassPlan) = 2.6f * plan.scale

private fun DrawScope.arrow(
    plan: GlassPlan,
    left: Float,
    middle: Float,
    color: Color,
    dp: Float,
) {
    val end = left + (plan.arrowWidth - 1) * dp
    val head = arrowHead(plan) * dp
    val path =
        Path().apply {
            moveTo(left + dp, middle)
            lineTo(end, middle)
            moveTo(end - head, middle - head)
            lineTo(end, middle)
            lineTo(end - head, middle + head)
        }
    drawPath(
        path,
        color,
        style = Stroke(arrowStroke(plan) * dp, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

internal fun paintRow(
    pieces: List<RowPiece>,
    plan: GlassPlan,
    density: Density,
    ink: Color,
    muted: Color,
): GlassRow {
    val dp = density.density
    var x = 0
    var y = 0
    var shelf = 0
    var widest = 1
    val cells = pieces.map { piece ->
        val width = (piece.text?.size?.width ?: ceil(piece.width * dp).toInt()) + 2 * CellPadding
        val height = (piece.text?.size?.height ?: ceil(piece.height * dp).toInt()) + 2 * CellPadding
        if (x + width > SheetWidth && x > 0) {
            x = 0
            y += shelf
            shelf = 0
        }
        val cell = IntRect(x, y, x + width, y + height)
        x += width
        shelf = max(shelf, height)
        widest = max(widest, x)
        cell
    }

    val sheet =
        painted(widest, y + shelf, density) {
            pieces.forEachIndexed { i, piece ->
                val left = cells[i].left + CellPadding.toFloat()
                val top = cells[i].top + CellPadding.toFloat()
                if (piece.text == null) {
                    arrow(plan, left, top + piece.height * dp / 2, ink, dp)
                } else {
                    drawText(
                        piece.text,
                        color = if (piece.small) muted else ink,
                        topLeft = Offset(left, top),
                    )
                }
            }
        }

    val waterWidth = ceil(plan.rowWidth * WaterScale).toInt() + 2 * WaterMargin
    val waterHeight = ceil(plan.sheetHeight * WaterScale).toInt() + 2 * WaterMargin
    val water =
        painted(waterWidth, waterHeight, density) {
            withTransform(
                {
                    translate(WaterMargin.toFloat(), WaterMargin.toFloat())
                    scale(WaterScale / dp, WaterScale / dp, Offset.Zero)
                    translate(0f, -plan.sheetTop * dp)
                },
            ) {
                for (piece in pieces) {
                    if (piece.side != 0) continue
                    if (piece.text == null) {
                        val middle = (piece.top + piece.height / 2 + .5f) * dp
                        arrow(plan, piece.x * dp, middle, Color.White, dp)
                    } else {
                        drawText(
                            piece.text,
                            color = Color.White,
                            topLeft = Offset(piece.x * dp, piece.top * dp),
                        )
                    }
                }
            }
            clearEdges(WaterMargin.toFloat())
        }
    return GlassRow(pieces, sheet, cells, water)
}

private fun DrawScope.clearEdges(margin: Float) {
    val across = Size(size.width, margin)
    val down = Size(margin, size.height)
    for (at in listOf(0f, size.height - margin)) {
        drawRect(Color.Transparent, Offset(0f, at), across, blendMode = BlendMode.Clear)
    }
    for (at in listOf(0f, size.width - margin)) {
        drawRect(Color.Transparent, Offset(at, 0f), down, blendMode = BlendMode.Clear)
    }
}

private fun painted(
    width: Int,
    height: Int,
    density: Density,
    draw: DrawScope.() -> Unit,
): ImageBitmap {
    val image = ImageBitmap(width, height)
    val size = Size(width.toFloat(), height.toFloat())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), size, draw)
    image.freeze()
    return image
}
