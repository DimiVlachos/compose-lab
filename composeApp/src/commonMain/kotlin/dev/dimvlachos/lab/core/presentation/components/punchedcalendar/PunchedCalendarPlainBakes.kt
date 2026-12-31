package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val LampSpread = 30f

internal class PlainArt(
    val front: ImageBitmap,
    val back: ImageBitmap,
    val scale: Float,
    val lampDim: ImageBitmap,
    val lampLit: ImageBitmap,
    val halo: ImageBitmap,
    val core: ImageBitmap,
    val shaft: ImageBitmap,
    val tool: ImageBitmap,
    val dots: ImageBitmap,
) {
    val faces = PageFaces(front, back)
}

internal class PageFaces(val front: ImageBitmap, val back: ImageBitmap) {
    val frontShader = smoothImageShader(front)
    val backShader = smoothImageShader(back)
}

// [down] is how far down its week each cell's hole is cut into [faces], NaN where there is none.
internal class CutPages(private val down: FloatArray, val faces: PageFaces) {
    fun cuts(hole: PunchedHole): Boolean = down[hole.cell.index] == hole.v

    // False once any hole cut into the paper is no longer wholly open.
    fun fits(holes: Array<PunchedHole?>): Boolean =
        down.indices.all { index ->
            down[index].isNaN() ||
                holes[index].let { it != null && it.openness >= 1 && it.v == down[index] }
        }
}

// Opening, skipped and healing holes are on their way to another shape, so they aren't baked.
private val PunchedHole.settled: Boolean
    get() = openness >= 1 && !skipped && !healing

internal fun settledHoles(holes: Array<PunchedHole?>): FloatArray =
    FloatArray(holes.size) { index -> holes[index]?.takeIf { it.settled }?.v ?: Float.NaN }

// Tells one set of settled holes from another without building it on every frame.
internal fun settledKey(holes: Array<PunchedHole?>): Long {
    var key = 0L
    for (hole in holes) {
        if (hole == null || !hole.settled) continue
        key = (key * 31 + hole.cell.index + 1) * 31 + hole.v.toRawBits()
    }
    return key
}

internal fun bakeCutPages(stage: CalendarStage, art: PlainArt, down: FloatArray): CutPages =
    CutPages(
        down,
        PageFaces(
            cutPage(stage, art.front, art.scale, down),
            cutPage(stage, art.back, art.scale, down),
        ),
    )

private fun cutPage(
    stage: CalendarStage,
    page: ImageBitmap,
    scale: Float,
    down: FloatArray,
): ImageBitmap {
    val bitmap = ImageBitmap(page.width, page.height)
    val across = page.width / stage.pageWidth
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(page.width.toFloat(), page.height.toFloat()),
    ) {
        drawImage(page)
        for (index in down.indices) {
            if (down[index].isNaN()) continue
            val cell = CalendarCell.of(index)
            val x = (stage.colX(cell.day) - stage.pageLeft) * across
            val y = (stage.header + (cell.week + down[index]) * stage.week) * scale
            val wide = stage.holeRadius * across
            val tall = stage.holeRadius * scale
            drawOval(
                Color.Black,
                Offset(x - wide, y - tall),
                Size(2 * wide, 2 * tall),
                blendMode = BlendMode.Clear,
            )
        }
    }
    bitmap.freeze()
    bitmap.prepareToDraw()
    return bitmap
}

// The paper's fibre at ([x], [y]) dp on the page, as the sheet shader shades it.
private fun fibre(x: Float, y: Float): Float {
    fun noise(u: Float, v: Float): Float {
        val left = floor(u - .5f)
        val top = floor(v - .5f)
        val across = u - .5f - left
        val down = v - .5f - top
        fun at(dx: Int, dy: Int) =
            (PaperFibres[
                ((top.toInt() + dy) and 255) * NoiseSize + ((left.toInt() + dx) and 255)] and 255) /
                255f
        return lerp(lerp(at(0, 0), at(1, 0), across), lerp(at(0, 1), at(1, 1), across), down)
    }
    val fine = NoiseSize / 150f
    val coarse = NoiseSize / 61f
    return (noise(x * fine, y * fine) - noise(x * fine, (y + 1) * fine)) * .30f +
        (noise(x * coarse + .4f * NoiseSize, y * coarse + .4f * NoiseSize) - .5f) * .035f
}

// One side's print alone, on clear: text has to be measured on the main thread.
private fun printSide(
    stage: CalendarStage,
    scale: Float,
    measurer: TextMeasurer,
    fonts: PunchedCalendarFonts,
    text: PageText,
    colors: PunchedCalendarColors,
    back: Boolean,
): ImageBitmap {
    val width = (stage.pageWidth * scale).roundToInt()
    val height = ((stage.header + January2027.Weeks * stage.week) * scale).roundToInt()
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(scale, 1f),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(width.toFloat(), height.toFloat()),
    ) {
        val alpha = if (back) .1f else 1f
        drawPagePrint(
            stage,
            scale,
            measurer,
            fonts,
            text,
            colors.print.copy(alpha = alpha),
            colors.faint.copy(alpha = alpha),
            PlainOtherMonthAlpha,
        )
    }
    return bitmap
}

private fun pageSide(
    stage: CalendarStage,
    scale: Float,
    print: ImageBitmap,
    colors: PunchedCalendarColors,
    back: Boolean,
): ImageBitmap {
    val width = print.width
    val height = print.height
    val paper = colors.paper
    val red = paper.red * if (back) .955f else 1f
    val green = paper.green * if (back) .965f else 1f
    val blue = paper.blue * if (back) .985f else 1f
    val pixels = IntArray(width * height)
    for (row in 0 until height) {
        val y = row / scale - stage.header
        for (column in 0 until width) {
            val shade = 1 + fibre(column / scale, y)
            pixels[row * width + column] = argb(1f, red * shade, green * shade, blue * shade)
        }
    }
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(scale, 1f),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(width.toFloat(), height.toFloat()),
    ) {
        drawImage(imageBitmapOf(pixels, width, height))
        drawImage(print)
    }
    bitmap.freeze()
    return bitmap
}

private class Rgb(val r: Float, val g: Float, val b: Float)

private fun mix(a: Rgb, b: Rgb, t: Float) =
    Rgb(lerp(a.r, b.r, t), lerp(a.g, b.g, t), lerp(a.b, b.b, t))

// Follows PaneShader, so a change there belongs here too.
internal fun bakePlainLamp(
    stage: CalendarStage,
    colors: PunchedCalendarColors,
    hot: Float,
): ImageBitmap {
    val boxWidth = stage.lampRight - stage.lampLeft
    val boxHeight = stage.lampBottom - stage.lampTop
    val width = (boxWidth + 2 * LampSpread).roundToInt()
    val height = (boxHeight + 2 * LampSpread).roundToInt()
    val dark = colors.dark
    val dimEdge = if (dark) Rgb(.270f, .140f, .072f) else Rgb(.880f, .585f, .335f)
    val dimCentre = if (dark) Rgb(.740f, .450f, .200f) else Rgb(.990f, .850f, .610f)
    val litEdge = if (dark) Rgb(.93f, .56f, .22f) else Rgb(1f, .735f, .34f)
    val litCentre = if (dark) Rgb(1f, .86f, .56f) else Rgb(1f, .945f, .74f)
    val wood = if (dark) Rgb(.23f, .13f, .08f) else Rgb(.72f, .42f, .20f)
    val halo = if (dark) Rgb(1f, .55f, .2f) else Rgb(1f, .66f, .28f)
    val ledge = stage.ledge - 3 - stage.lampTop
    val pixels = IntArray(width * height)
    for (row in 0 until height) {
        val y = row + .5f - LampSpread
        for (column in 0 until width) {
            val x = column + .5f - LampSpread
            val qx = abs(x - boxWidth / 2) - boxWidth / 2 + 13
            val qy = abs(y - boxHeight / 2) - boxHeight / 2 + 13
            val d = hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - 13
            val inside = 1 - smooth(-.6f, .6f, d)
            val dx = (x / boxWidth - .5f) * 1.2f
            val dy = (y / boxHeight - .46f) * 1.05f
            val g = exp(-(dx * dx + dy * dy) * 3.4f)
            var color = mix(mix(dimEdge, dimCentre, g), mix(litEdge, litCentre, g), hot)
            val u = ((x + stage.lampLeft) * NoiseSize / 230).toInt() and 255
            val v = ((y + stage.lampTop) * NoiseSize / 230).toInt() and 255
            val grain =
                ((PaperFibres[v * NoiseSize + u] and 255) / 255f - .5f) * lerp(.10f, .05f, hot)
            val edge = 1 - .20f * smooth(-9f, 0f, d) * (1 - hot * .6f)
            color =
                Rgb(
                    (color.r + grain) * edge,
                    (color.g + grain) * edge,
                    (color.b + grain) * edge,
                )
            val below = 1.15f - .5f * smooth(ledge, ledge + 7, y)
            color =
                mix(
                    color,
                    Rgb(wood.r * below, wood.g * below, wood.b * below),
                    smooth(ledge - 1, ledge + 1, y) * .75f,
                )
            val lip = exp(-abs(y - ledge) * 1.4f) * (1 - if (dark) .6f else 0f)
            color = Rgb(color.r + .25f * lip, color.g + .16f * lip, color.b + .07f * lip)
            val glow = exp(-max(d, 0f) / 9) * (.16f + .20f * hot)
            val outer = glow * (1 - inside)
            val alpha = inside + outer
            if (alpha <= 0) continue
            pixels[row * width + column] =
                argb(
                    alpha,
                    (color.r * inside + halo.r * outer) / alpha,
                    (color.g * inside + halo.g * outer) / alpha,
                    (color.b * inside + halo.b * outer) / alpha,
                )
        }
    }
    return imageBitmapOf(pixels, width, height)
}

internal const val HaloSize = 176
internal const val CoreSize = 96
internal const val ShaftWidth = 44
internal const val ShaftHeight = 256

private fun sprite(width: Int, height: Int, pixel: (x: Float, y: Float) -> Int): ImageBitmap =
    imageBitmapOf(
        IntArray(width * height) { pixel(it % width + .5f, it / width + .5f) },
        width,
        height,
    )

// 16 pixels to the hole's radius, which the painter scales by.
internal fun bakeHalo(dark: Boolean): ImageBitmap =
    sprite(HaloSize, HaloSize) { x, y ->
        val half = HaloSize / 2f
        val r2 = ((x - half) * (x - half) + (y - half) * (y - half)) / 256
        val glow = 1 - exp(-(exp(-r2 * .30f) * .42f + .30f / (1 + r2 * .9f) * exp(-r2 * .05f)))
        argb(
            glow * if (dark) .6f else .66f,
            1f,
            if (dark) .60f else .735f,
            if (dark) .24f else .30f,
        )
    }

// 32 pixels to the hole's radius, which the painter scales by.
internal fun bakeCore(dark: Boolean): ImageBitmap =
    sprite(CoreSize, CoreSize) { x, y ->
        val half = CoreSize / 2f
        val rr = hypot(x - half, y - half) / 32
        val body = 1 - smooth(.30f, 1.02f, rr)
        val rim = smooth(.80f, 1.02f, rr) * exp(-max(rr * rr - 1, 0f) * 1.1f)
        val bright = body * if (dark) .94f else .8f
        val edge = if (dark) 0f else rim * .55f * (1 - smooth(1.2f, 1.48f, rr))
        val alpha = bright + edge * (1 - bright)
        if (alpha <= 0) 0
        else {
            val under = edge * (1 - bright)
            argb(
                alpha,
                (1f * bright + .96f * under) / alpha,
                ((if (dark) .9f else .955f) * bright + .55f * under) / alpha,
                ((if (dark) .68f else .8f) * bright + .13f * under) / alpha,
            )
        }
    }

// The hole it falls from is 24 pixels below the top, which the painter places it by.
internal fun bakeShaft(dark: Boolean): ImageBitmap =
    sprite(ShaftWidth, ShaftHeight) { x, y ->
        val along = (y - 24) / 232 * 2.6f
        val wide = (.60f + .42f * max(along, 0f)) / (.60f + .42f * 2.6f) * 14
        val across = x - ShaftWidth / 2f
        val alpha =
            smooth(-.10f, .18f, along) *
                exp(-max(along, 0f) * 1.7f) *
                exp(-across * across / (wide * wide)) *
                (1 - smooth(2.0f, 2.6f, along))
        argb(alpha, 1f, if (dark) .60f else .735f, if (dark) .24f else .30f)
    }

// Text is measured here, so only this part of the bake runs on the main thread.
internal class PlainPages(val front: ImageBitmap, val back: ImageBitmap, val scale: Float)

internal fun bakePlainPages(
    stage: CalendarStage,
    density: Float,
    measurer: TextMeasurer,
    fonts: PunchedCalendarFonts,
    text: PageText,
    colors: PunchedCalendarColors,
): PlainPages {
    val scale = min(density, MaxPrintScale)
    return PlainPages(
        front = printSide(stage, scale, measurer, fonts, text, colors, back = false),
        back = printSide(stage, scale, measurer, fonts, text, colors, back = true),
        scale = scale,
    )
}

internal fun bakePlainArt(
    stage: CalendarStage,
    density: Float,
    pages: PlainPages,
    colors: PunchedCalendarColors,
): PlainArt =
    PlainArt(
        front = pageSide(stage, pages.scale, pages.front, colors, back = false),
        back = pageSide(stage, pages.scale, pages.back, colors, back = true),
        scale = pages.scale,
        lampDim = bakePlainLamp(stage, colors, 0f),
        lampLit = bakePlainLamp(stage, colors, 1f),
        halo = bakeHalo(colors.dark),
        core = bakeCore(colors.dark),
        shaft = bakeShaft(colors.dark),
        tool = bakeTool(density),
        dots = bakeDotSheet(),
    )
