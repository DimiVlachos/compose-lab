package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.gelasio_regular
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import org.jetbrains.compose.resources.Font

internal class TestForm(val width: Float, val height: Float) {
    private val room = ((height - 588f) / 160f).coerceIn(0f, 1f)
    val sheetWidth = width - 16f
    val guestY = 62f + 12f + room * 4f
    val rowY = guestY + 54f + 6f + room * 6f
    val rowHeight = 60f + room * 4f
    val buttonY = rowY + rowHeight * 3 + 16f + room * 6f
    val noteY = buttonY + 54f + 24f
    val visible = noteY + 26f
    val place = SheetPlace(width, height, 62f, height - visible, height - 90f)
    val button = Rect(18f, buttonY, sheetWidth - 18f, buttonY + 54f)

    fun band(stay: Int) = rowY + (stay + .5f) * rowHeight

    suspend fun linen(colors: BedsheetColors) =
        weaveBedsheetLinen(
            sheetWidth,
            place.length,
            place.cuff,
            button,
            sheetWidth,
            rowHeight,
            colors,
            Dispatchers.Default,
        )
}

internal class TestFonts(val sans: FontFamily, val serif: FontFamily)

@Composable
internal fun testFonts(): TestFonts =
    TestFonts(
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        ),
        FontFamily(Font(Res.font.gelasio_regular)),
    )

private val Stays =
    listOf(
        Triple("Weekend", "Fri, May 14 to Sun, May 16", "$372"),
        Triple("Long weekend", "Fri, May 14 to Mon, May 17", "$558"),
        Triple("Whole week", "Fri, May 14 to Fri, May 21", "$1,204"),
    )

private enum class Align {
    Start,
    Centre,
    End,
}

internal fun DrawScope.drawTestForm(
    measurer: TextMeasurer,
    fonts: TestFonts,
    colors: BedsheetColors,
    form: TestForm,
    stay: Int = 1,
    guests: Int = 2,
    booked: Boolean = false,
) {
    val width = form.sheetWidth
    fun text(
        text: String,
        x: Float,
        baseline: Float,
        size: Float,
        color: Color,
        weight: FontWeight = FontWeight.Medium,
        align: Align = Align.Start,
        family: FontFamily = fonts.sans,
    ) {
        val laid =
            measurer.measure(
                text,
                TextStyle(
                    color = color,
                    fontSize = size.sp,
                    fontFamily = family,
                    fontWeight = weight,
                ),
                density = this,
            )
        val left =
            x * density -
                when (align) {
                    Align.Start -> 0f
                    Align.Centre -> laid.size.width / 2f
                    Align.End -> laid.size.width.toFloat()
                }
        val top = baseline * density - laid.firstBaseline
        drawText(laid, topLeft = Offset(left.roundToInt().toFloat(), top.roundToInt().toFloat()))
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, color: Color) =
        drawLine(
            color,
            Offset(x0 * density, y0 * density),
            Offset(x1 * density, y1 * density),
            1.7f * density,
            StrokeCap.Round,
        )

    val ink = colors.ink
    text("Reserve your stay", 22f, 35f, 19f, ink, FontWeight.Normal, family = fonts.serif)
    val rate = if (booked) "Reserved" else "$186 a night"
    text(rate, width - 22f, 34.5f, 14f, ink, FontWeight.Bold, Align.End)
    val middle = form.guestY + 27f
    text("Guests", 22f, middle + 5f, 15f, ink)
    text("$guests", width - 69f, middle + 5.5f, 16f, ink, FontWeight.Bold, Align.Centre)
    for ((x, plus) in listOf(width - 104f to false, width - 34f to true)) {
        val on = if (plus) guests < 3 else guests > 1
        val color = ink.copy(alpha = if (on) 1f else .35f)
        line(x - 6f, middle, x + 6f, middle, color)
        if (plus) line(x, middle - 6f, x, middle + 6f, color)
    }
    Stays.forEachIndexed { i, (name, days, price) ->
        val y = form.rowY + (i + .5f) * form.rowHeight
        text(name, 22f, y - 3.5f, 16f, ink, FontWeight.Bold)
        text(days, 22f, y + 15.5f, 13f, colors.soft)
        text(price, width - 22f, y + 5.5f, 16f, ink, FontWeight.Bold, Align.End)
    }
    val button = form.button
    drawRoundRect(
        colors.button,
        Offset(button.left * density, button.top * density),
        Size(button.width * density, button.height * density),
        CornerRadius(5f * density),
    )
    drawRoundRect(
        colors.stitch,
        Offset((button.left + 4.5f) * density, (button.top + 4.5f) * density),
        Size((button.width - 9f) * density, (button.height - 9f) * density),
        CornerRadius(3f * density),
        style =
            Stroke(
                1.25f * density,
                pathEffect =
                    PathEffect.dashPathEffect(floatArrayOf(4.6f * density, 3.4f * density)),
            ),
    )
    val days = listOf("May 14 to 16", "May 14 to 17", "May 14 to 21")
    val label = if (booked) "Reserved for ${days[stay]}" else "Reserve for ${Stays[stay].third}"
    text(
        label,
        width / 2,
        button.center.y + 5.5f,
        16f,
        colors.buttonInk,
        FontWeight.Bold,
        Align.Centre,
    )
    text(
        "Free cancellation until May 7",
        width / 2,
        form.noteY + 4f,
        13f,
        colors.soft,
        align = Align.Centre,
    )
}

internal fun picture(
    width: Int,
    height: Int,
    density: Float,
    draw: DrawScope.() -> Unit,
): ImageBitmap {
    val image = ImageBitmap(width, height)
    CanvasDrawScope()
        .draw(
            Density(density),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(width.toFloat(), height.toFloat()),
            draw,
        )
    return image
}
