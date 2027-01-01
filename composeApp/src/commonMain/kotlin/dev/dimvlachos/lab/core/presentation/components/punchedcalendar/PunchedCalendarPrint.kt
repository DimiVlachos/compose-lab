package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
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
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.twoPointConicalShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarFixedColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.bricolage_grotesque_bold
import dev.dimvlachos.lab.resources.bricolage_grotesque_semibold
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.Font

internal class PunchedCalendarFonts(val display: FontFamily, val body: FontFamily)

@Composable
internal fun punchedCalendarFonts(): PunchedCalendarFonts {
    val semibold = Font(Res.font.bricolage_grotesque_semibold, FontWeight.SemiBold)
    val bold = Font(Res.font.bricolage_grotesque_bold, FontWeight.Bold)
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val heavy = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    return remember(semibold, bold, medium, heavy) {
        PunchedCalendarFonts(FontFamily(semibold, bold), FontFamily(medium, heavy))
    }
}

internal const val OtherMonthAlpha = .75f

// The plain page's paper is not lit, and needs a little more to reach the same contrast.
internal const val PlainOtherMonthAlpha = .78f

// The print shows no more detail than this.
internal const val MaxPrintScale = 2.5f

@Immutable internal data class PageText(val month: String, val year: String, val days: List<String>)

internal val CalendarStage.dateBaseline: Float
    get() = (week * .30f).coerceIn(14f, 19f)

private val CalendarStage.dateSize: Float
    get() = (week * .25f).coerceIn(11.5f, 14f)

internal class DateRing(val x: Float, val y: Float, val radius: Float)

internal fun CalendarStage.dateRing(week: Int, day: Int): DateRing {
    val two = January2027.dayOfMonth(CalendarCell(week, day)) > 9
    return DateRing(
        PagePad + day * cellWidth + if (two) 13f else 9.5f,
        week * this.week + dateBaseline - 4.6f,
        if (two) 11f else 9.5f,
    )
}

// An opaque coverage map, red for ink and green for faint, so both platforms read it alike.
internal fun bakePageInk(
    stage: CalendarStage,
    scale: Float,
    measurer: TextMeasurer,
    fonts: PunchedCalendarFonts,
    text: PageText,
): ImageBitmap {
    val width = (stage.pageWidth * scale).roundToInt()
    val height = ((stage.header + January2027.Weeks * stage.week) * scale).roundToInt()
    val bitmap = ImageBitmap(width, height)
    val density = Density(scale, 1f)
    CanvasDrawScope().draw(
        density,
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(width.toFloat(), height.toFloat()),
    ) {
        drawRect(Color.Black)
        drawPagePrint(stage, scale, measurer, fonts, text, Color.Red, Color.Green)
    }
    bitmap.freeze()
    return bitmap
}

internal fun DrawScope.drawPagePrint(
    stage: CalendarStage,
    scale: Float,
    measurer: TextMeasurer,
    fonts: PunchedCalendarFonts,
    text: PageText,
    ink: Color,
    faint: Color,
    otherMonths: Float = OtherMonthAlpha,
) {
    val density = Density(scale, 1f)

    fun measure(
        words: String,
        font: FontFamily,
        weight: FontWeight,
        size: Float,
        spacing: Float = 0f,
    ): TextLayoutResult =
        measurer.measure(
            text = words,
            style =
                TextStyle(
                    fontFamily = font,
                    fontWeight = weight,
                    fontSize = size.sp,
                    letterSpacing = spacing.sp,
                ),
            softWrap = false,
            density = density,
            layoutDirection = LayoutDirection.Ltr,
        )

    fun put(layout: TextLayoutResult, x: Float, baseline: Float, color: Color, alpha: Float = 1f) {
        drawText(
            layout,
            color = color,
            topLeft = Offset(x * scale, baseline * scale - layout.firstBaseline),
            alpha = alpha,
        )
    }

    // The short header of a wide stage has to keep the month's descenders off the day names.
    val title = stage.header - if (stage.wide) 18f else 24f
    val titleSize = if (stage.wide) 18f else 21f
    val month = measure(text.month, fonts.display, FontWeight.Bold, titleSize, -.3f)
    put(month, PagePad + 7, title, ink)
    val year = measure(text.year, fonts.display, FontWeight.SemiBold, titleSize)
    put(year, PagePad + 14 + month.size.width / scale, title, faint)

    for (day in 0 until January2027.Days) {
        val name = measure(text.days[day], fonts.body, FontWeight.Bold, 11f)
        put(
            name,
            PagePad + day * stage.cellWidth + 6,
            stage.header - if (stage.wide) 4f else 5f,
            faint,
        )
    }
    for (index in 0 until January2027.Cells) {
        val cell = CalendarCell.of(index)
        val own = January2027.inMonth(cell)
        val number =
            measure(
                January2027.dayOfMonth(cell).toString(),
                fonts.display,
                FontWeight.SemiBold,
                stage.dateSize,
            )
        put(
            number,
            PagePad + cell.day * stage.cellWidth + 6,
            stage.header + cell.week * stage.week + stage.dateBaseline,
            if (own) ink else faint,
            if (own) 1f else otherMonths,
        )
    }
}

internal const val NoiseSize = 256

internal val PaperFibres: IntArray by lazy {
    val n = NoiseSize
    val height = FloatArray(n * n)
    var seed = 7L
    fun random(): Float {
        seed = seed * 16807 % 2147483647
        return seed / 2147483647f
    }
    repeat(2600) {
        var x = random() * n
        var y = random() * n
        var turn = random() * 6.28f
        val length = 6 + random() * 22
        val weight = (random() - .5f) * .9f
        var step = 0
        while (step < length) {
            height[(y.toInt() and 255) * n + (x.toInt() and 255)] +=
                weight * sin(step / length * 3.14f)
            turn += (random() - .5f) * .3f
            x += cos(turn)
            y += sin(turn)
            step++
        }
    }
    IntArray(n * n) {
        val v = (128 + height[it] * 52 + (random() - .5f) * 26).roundToInt().coerceIn(0, 255)
        (255 shl 24) or (v shl 16) or (v shl 8) or v
    }
}

// Shaders can't repeat it, so it has a pixel of its other side round it.
internal val PaperFibresImage: ImageBitmap by lazy {
    val n = NoiseSize
    val side = n + 2
    val pixels =
        IntArray(side * side) {
            PaperFibres[(it / side + n - 1) % n * n + (it % side + n - 1) % n]
        }
    imageBitmapOf(pixels, side, side)
}

internal const val ToolSize = 92f
private const val Degrees = (180 / PI).toFloat()

private val Collar =
    listOf(
        0xFF8A6428,
        0xFFF3D998,
        0xFFB98A3F,
        0xFF7A551F,
        0xFFC99B4E,
        0xFFFAE7B4,
        0xFFA37431,
        0xFF6D4B1B,
        0xFF8A6428,
    )
private val Knob =
    listOf(
        0xFFA77A34,
        0xFFFFEFC4,
        0xFFCFA157,
        0xFF8B6326,
        0xFFD8AE66,
        0xFFFFF3CF,
        0xFFB8873D,
        0xFF7D581F,
        0xFFA77A34,
    )

internal fun bakeTool(density: Float): ImageBitmap {
    val side = (ToolSize * density).roundToInt()
    val bitmap = ImageBitmap(side, side)
    CanvasDrawScope().draw(
        Density(density),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(side.toFloat(), side.toFloat()),
    ) {
        scale(density, density, Offset.Zero) { drawBrass() }
    }
    bitmap.freeze()
    return bitmap
}

private fun DrawScope.drawBrass() {
    val c = ToolSize / 2
    val centre = Offset(c, c)

    fun cone(radius: Float, colors: List<Long>, turn: Float) {
        rotateRad(turn, centre) {
            val stops = Array(colors.size) { it / (colors.size - 1f) to Color(colors[it]) }
            drawCircle(Brush.sweepGradient(*stops, center = centre), radius, centre)
        }
    }

    cone(36f, Collar, -2.2f)
    drawCircle(PunchedCalendarFixedColors.punchEdge, 35.6f, centre, style = Stroke(1f))
    var r = 33f
    while (r > 27) {
        val alpha = if (r % 3 != 0f) .16f else .3f
        drawCircle(
            PunchedCalendarFixedColors.punchGroove.copy(alpha = alpha),
            r,
            centre,
            style = Stroke(.6f),
        )
        r -= 1.5f
    }
    val shadow = PunchedCalendarFixedColors.punchShadow
    drawCircle(
        Brush.radialGradient(
            20f / 29 to shadow,
            1f to shadow.copy(alpha = 0f),
            center = Offset(c, c + 2),
            radius = 29f,
        ),
        29f,
        centre,
    )
    cone(23f, Knob, -1.9f)
    for (i in 0 until 60) {
        val turn = i / 60f * 6.283f
        val color =
            if (i % 2 == 1) PunchedCalendarFixedColors.knurlDark
            else PunchedCalendarFixedColors.knurlLight
        drawLine(
            color,
            Offset(c + cos(turn) * 20.5f, c + sin(turn) * 20.5f),
            Offset(c + cos(turn) * 23, c + sin(turn) * 23),
            .9f,
        )
    }
    drawCircle(
        ShaderBrush(
            twoPointConicalShader(
                c - 6,
                c - 8,
                1f,
                c,
                c,
                20f,
                listOf(
                    PunchedCalendarFixedColors.domeLight,
                    PunchedCalendarFixedColors.domeMiddle,
                    PunchedCalendarFixedColors.domeRim,
                ),
                listOf(0f, .35f, 1f),
            ),
        ),
        19f,
        centre,
    )
}

private const val DotCell = 72
private const val Papers = 8
private const val Shadow = Papers
private const val Rim = Papers + 1
private const val DotReach = 1.1f
private const val ShadowGrow = 1.28f
// The sprite holds a paper's light at this much less, so its bright fibres aren't clipped.
private const val Headroom = 1.08f

internal fun bakeDotSheet(): ImageBitmap {
    val count = Papers + 2
    val pixels = IntArray(DotCell * count * DotCell)
    val soft = 2 * DotReach / DotCell
    val floor = exp(-DotReach * DotReach * 3.2f)
    for (cell in 0 until count) {
        val key = cell * .37f
        for (y in 0 until DotCell) {
            for (x in 0 until DotCell) {
                val cx = (x + .5f) / DotCell * 2 * DotReach - DotReach
                val cy = (y + .5f) / DotCell * 2 * DotReach - DotReach
                val away = hypot(cx, cy)
                val cover = 1 - smooth(1 - soft, 1 + soft, away)
                pixels[y * DotCell * count + cell * DotCell + x] =
                    when (cell) {
                        Shadow -> argb(max(0f, exp(-away * away * 3.2f) - floor), .16f, .07f, .02f)
                        Rim -> argb(cover * smooth(.90f, 1f, away) * .5f, 1f, .74f, .42f)
                        else -> {
                            val u = ((cx * .09f + key) * NoiseSize).toInt() and 255
                            val v = ((cy * .09f + key) * NoiseSize).toInt() and 255
                            val grain = (PaperFibres[v * NoiseSize + u] and 255) / 255f - .5f
                            val tone =
                                (1 +
                                    (cx * sin(key * 9) + cy * cos(key * 9)) * .07f +
                                    grain * .30f) / Headroom
                            argb(cover, tone, tone, tone)
                        }
                    }
            }
        }
    }
    return imageBitmapOf(pixels, DotCell * count, DotCell)
}

internal fun argb(a: Float, r: Float, g: Float, b: Float): Int {
    fun channel(x: Float) = (x.coerceIn(0f, 1f) * 255).roundToInt()
    return (channel(a) shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

private fun DrawScope.drawDotCell(
    sheet: ImageBitmap,
    cell: Int,
    x: Float,
    y: Float,
    halfWidth: Float,
    halfHeight: Float,
    turn: Float,
    alpha: Float,
    tint: ColorFilter?,
) {
    val scaleX = halfWidth * DotReach * 2 / DotCell
    val scaleY = halfHeight * DotReach * 2 / DotCell
    withTransform(
        {
            translate(x, y)
            rotate(turn * Degrees, Offset.Zero)
            scale(scaleX, scaleY, Offset.Zero)
        },
    ) {
        drawImage(
            sheet,
            srcOffset = IntOffset(cell * DotCell, 0),
            srcSize = IntSize(DotCell, DotCell),
            dstOffset = IntOffset(-DotCell / 2, -DotCell / 2),
            dstSize = IntSize(DotCell, DotCell),
            alpha = alpha,
            colorFilter = tint,
        )
    }
}

internal fun DrawScope.drawDots(
    sheet: ImageBitmap,
    dots: List<PaperDot>,
    front: Boolean,
    radius: Float,
    paper: Color,
    dark: Boolean,
) {
    val rim = ColorFilter.tint(Color.White.scaled(if (dark) .75f else .95f), BlendMode.Modulate)
    // Lying dots share one colour, so its filter is made once.
    var tinted = Color.Unspecified
    var tint: ColorFilter? = null
    for (dot in dots) {
        if (dot.place == DotPlace.In || dot.front != front) continue
        val face = cos(dot.flip)
        val r = radius * dot.size
        val tall = r * max(.12f, abs(face))
        val light =
            if (dark) (if (front) 1.75f else 1.35f) - .3f * (1 - abs(face))
            else 1.02f - .22f * (1 - abs(face))
        val shade = r * ShadowGrow
        drawDotCell(
            sheet,
            Shadow,
            dot.x,
            dot.y + if (front) 7f else 2.5f,
            shade,
            shade,
            0f,
            if (front) .34f else .4f,
            null,
        )
        val color = paper.scaled(light * Headroom)
        if (color != tinted) {
            tinted = color
            tint = ColorFilter.tint(color, BlendMode.Modulate)
        }
        drawDotCell(sheet, dot.id % Papers, dot.x, dot.y, r, tall, dot.turn, 1f, tint)
        drawDotCell(sheet, Rim, dot.x, dot.y, r, tall, dot.turn, 1f, rim)
    }
}

internal fun Color.scaled(by: Float): Color =
    Color(min(red * by, 1f), min(green * by, 1f), min(blue * by, 1f), alpha)

internal fun DrawScope.drawTool(tool: ImageBitmap, scene: PageScene) {
    if (scene.toolShown <= 0f) return
    val grow = lerp(1.1f, .92f, scene.toolDown) * lerp(1.05f, 1f, scene.toolShown)
    val side = ToolSize * grow
    withTransform(
        {
            translate(scene.toolX, scene.toolY - 9 * (1 - scene.toolDown))
            scale(side / tool.width, side / tool.height, Offset.Zero)
        },
    ) {
        drawImage(
            tool,
            dstOffset = IntOffset(-tool.width / 2, -tool.height / 2),
            dstSize = IntSize(tool.width, tool.height),
            alpha = scene.toolShown.coerceIn(0f, 1f),
        )
    }
}
