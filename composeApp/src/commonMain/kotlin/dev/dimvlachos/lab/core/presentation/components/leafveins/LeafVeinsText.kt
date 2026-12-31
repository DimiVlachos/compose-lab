package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.newsreader_medium
import dev.dimvlachos.lab.resources.newsreader_regular
import dev.dimvlachos.lab.resources.newsreader_semibold
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.Font

internal class LeafSection(val heading: String, val paragraphs: List<String>)

internal class LeafArticle(
    val kicker: String,
    val title: List<String>,
    val dek: String,
    val byline: String,
    val minutes: Int,
    val sections: List<LeafSection>,
) {
    init {
        require(sections.size == LeafSections) { "A leaf has $LeafSections sections" }
    }
}

internal class LeafFonts(val serif: FontFamily, val sans: FontFamily)

@Composable
internal fun leafFonts(): LeafFonts =
    LeafFonts(
        serif =
            FontFamily(
                Font(Res.font.newsreader_regular, FontWeight.Normal),
                Font(Res.font.newsreader_medium, FontWeight.Medium),
                Font(Res.font.newsreader_semibold, FontWeight.SemiBold),
            ),
        sans =
            FontFamily(
                Font(Res.font.instrument_sans_medium, FontWeight.Medium),
                Font(Res.font.instrument_sans_bold, FontWeight.Bold),
            ),
    )

internal enum class LeafKind {
    Body,
    Heading,
    Small,
    Title,
}

internal enum class LeafInk {
    Text,
    Soft,
    Accent,
}

// In dp, [baseline] from the line's own top.
internal class LeafLine(
    val text: String,
    val kind: LeafKind,
    val section: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val baseline: Float,
    val ink: LeafInk,
    val startsParagraph: Boolean,
    val block: Int,
    val row: Int,
)

internal class LeafBlock(val layout: TextLayoutResult, val x: Float, val y: Float)

internal class LeafPageText(
    val width: Float,
    val margin: Float,
    val length: Float,
    val lines: List<LeafLine>,
    val blocks: List<LeafBlock>,
    val rules: FloatArray,
    val sectionTops: FloatArray,
    val sectionBottoms: FloatArray,
    val headingSize: Float,
    val titleSize: Float,
)

private const val Margin = 20f
private const val TitleSize = 43f

// A line bends on the leaf, so its strip is cut into pieces about this long, in dp.
private const val Piece = 34f

private const val SharpestAtlas = 3f
private const val AtlasEdge = 4096
private const val AtlasBytes = 30_000_000f
private const val AtlasGap = 2

internal fun stationsOf(line: LeafLine): Int =
    when (line.kind) {
        LeafKind.Heading -> 13
        LeafKind.Small -> 2
        else -> max(2, (line.width / Piece).roundToInt()) + 1
    }

private class LeafPacking(
    val scale: Float,
    val width: Int,
    val height: Int,
    val lefts: IntArray,
    val tops: IntArray,
)

// At a smaller [scale] until it all fits in one texture.
private fun pack(lines: List<LeafLine>, scale: Float): LeafPacking {
    val widest = lines.maxOf { it.width } + 2 * LeafStripPad
    val column = ceil(widest * scale).toInt() + AtlasGap
    val heights = IntArray(max(1, AtlasEdge / column))
    val lefts = IntArray(lines.size)
    val tops = IntArray(lines.size)
    var used = 0
    lines.forEachIndexed { i, line ->
        var shortest = 0
        for (c in heights.indices) if (heights[c] < heights[shortest]) shortest = c
        lefts[i] = shortest * column
        tops[i] = heights[shortest]
        heights[shortest] += ceil(line.height * 1.16f * scale).toInt() + AtlasGap
        used = max(used, shortest + 1)
    }
    val width = used * column
    val height = heights.max()
    return if (width <= AtlasEdge && height <= AtlasEdge && width * 4f * height <= AtlasBytes) {
        LeafPacking(scale, width, height, lefts, tops)
    } else {
        pack(lines, scale * .95f)
    }
}

// The half-size copy keeps small rows from shimmering. [raster] belongs on the main thread: the
// layouts share the page's text paint.
internal class LeafAtlas(private val page: LeafPageText, private val density: Float) {
    private val packing = pack(page.lines, min(density, SharpestAtlas))
    val scale = packing.scale
    val image = ImageBitmap(packing.width, packing.height)
    private var half: ImageBitmap? = null
    private var next = 0
    private val fullCoords = List(page.lines.size) { coords(it, 1f) }
    private val halfCoords = List(page.lines.size) { coords(it, .5f) }

    val done: Boolean
        get() = half != null

    fun raster(most: Int = Int.MAX_VALUE): Boolean {
        if (next == page.lines.size) return true
        val canvas = Canvas(image)
        val to = next + min(most, page.lines.size - next)
        while (next < to) paintLine(canvas, next++)
        return next == page.lines.size
    }

    // The half-size copy, and both readied for the GPU. It paints no letters, so unlike [raster]
    // it may run off the main thread.
    fun finish() {
        val small = ImageBitmap((image.width + 1) / 2, (image.height + 1) / 2)
        Canvas(small)
            .drawImageRect(
                image,
                IntOffset.Zero,
                IntSize(image.width, image.height),
                IntOffset.Zero,
                IntSize(small.width, small.height),
                Paint().also { it.filterQuality = FilterQuality.Medium },
            )
        for (done in listOf(image, small)) {
            done.freeze()
            done.prepareToDraw()
        }
        half = small
    }

    private fun paintLine(canvas: Canvas, index: Int) {
        val line = page.lines[index]
        val block = page.blocks[line.block]
        val width = (line.width + 2 * LeafStripPad) * scale
        val height = line.height * 1.16f * scale
        // In a paragraph the lines above and below would reach into the strip's edges.
        val edge = if (block.layout.lineCount > 1) line.height * .08f * scale else 0f
        canvas.save()
        canvas.translate(packing.lefts[index].toFloat(), packing.tops[index].toFloat())
        canvas.clipRect(Rect(Offset(0f, edge), Size(width, height - 2 * edge)))
        canvas.scale(scale / density, scale / density)
        canvas.translate(
            -(line.x - LeafStripPad - block.x) * density,
            -(line.y - line.height * .08f - block.y) * density,
        )
        block.layout.multiParagraph.paint(canvas, Color.White)
        canvas.restore()
    }

    fun paint(half: Boolean = false): Paint =
        Paint().also {
            it.color = Color.White
            it.shader = smoothImageShader(if (half) this.half!! else image)
        }

    fun halved(index: Int, band: LeafBand): Boolean {
        val at = 4 * (band.stations / 2)
        val height =
            hypot(
                band.positions[at + 2] - band.positions[at],
                band.positions[at + 3] - band.positions[at + 1],
            )
        return height < page.lines[index].height * 1.16f * scale * .5f
    }

    fun texCoords(index: Int, half: Boolean): FloatArray =
        (if (half) halfCoords else fullCoords)[index]

    private fun coords(index: Int, shrink: Float): FloatArray {
        val line = page.lines[index]
        val stations = stationsOf(line)
        val width = (line.width + 2 * LeafStripPad) * scale
        val height = line.height * 1.16f * scale
        return FloatArray(stations * 4) {
            val station = it / 4
            val value =
                if (it % 2 == 0) packing.lefts[index] + width * station / (stations - 1)
                else packing.tops[index] + height * (it % 4 / 2)
            value * shrink
        }
    }
}

private class LeafTypesetter(
    private val measurer: TextMeasurer,
    private val density: Density,
    val column: Float,
) {
    val lines = mutableListOf<LeafLine>()
    val blocks = mutableListOf<LeafBlock>()
    var y = 0f

    fun measure(text: String, style: TextStyle, wrap: Boolean = true): TextLayoutResult =
        measurer.measure(
            text,
            style,
            softWrap = wrap,
            constraints =
                if (wrap) Constraints(maxWidth = floor(column * density.density).toInt())
                else Constraints(),
        )

    fun add(
        text: String,
        style: TextStyle,
        kind: LeafKind,
        section: Int = -1,
        ink: LeafInk = LeafInk.Text,
        startsParagraph: Boolean = false,
    ) {
        val layout = measure(text, style, wrap = kind != LeafKind.Title)
        val scale = density.density
        for (row in 0 until layout.lineCount) {
            val top = layout.getLineTop(row)
            val start = layout.getLineStart(row)
            val end = layout.getLineEnd(row, visibleEnd = true)
            lines +=
                LeafLine(
                    text = text.substring(start, end),
                    kind = kind,
                    section = section,
                    x = Margin + layout.getLineLeft(row) / scale,
                    y = y + top / scale,
                    width = (layout.getLineRight(row) - layout.getLineLeft(row)) / scale,
                    height = (layout.getLineBottom(row) - top) / scale,
                    baseline = (layout.getLineBaseline(row) - top) / scale,
                    ink = ink,
                    startsParagraph = startsParagraph && row == 0,
                    block = blocks.size,
                    row = row,
                )
        }
        blocks += LeafBlock(layout, Margin, y)
        y += layout.size.height / scale
    }
}

private fun style(family: FontFamily, weight: FontWeight, size: Float, line: Float) =
    TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        lineHeightStyle =
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        lineBreak = LineBreak.Simple,
        textDirection = TextDirection.Ltr,
    )

internal fun layLeafPage(
    article: LeafArticle,
    measurer: TextMeasurer,
    fonts: LeafFonts,
    density: Density,
    width: Float,
    wide: Boolean,
): LeafPageText {
    val page = LeafTypesetter(measurer, density, width - 2 * Margin)
    page.y = if (wide) 16f else 74f
    page.add(
        article.kicker,
        style(fonts.sans, FontWeight.Bold, 13f, 20f),
        LeafKind.Small,
        ink = LeafInk.Accent,
    )
    page.y += 10f

    val widest =
        article.title.maxOf {
            page
                .measure(it, style(fonts.serif, FontWeight.Medium, TitleSize, TitleSize), false)
                .size
                .width
        }
    val titleSize = min(TitleSize, TitleSize * page.column * density.density / widest)
    val titleStyle = style(fonts.serif, FontWeight.Medium, titleSize, titleSize * 1.04f)
    for (line in article.title) page.add(line, titleStyle, LeafKind.Title)
    page.y += 14f

    page.add(
        article.dek,
        style(fonts.serif, FontWeight.Normal, 20f, 27f),
        LeafKind.Body,
        ink = LeafInk.Soft,
    )
    page.y += 14f
    page.add(
        article.byline,
        style(fonts.sans, FontWeight.Medium, 13f, 20f),
        LeafKind.Small,
        ink = LeafInk.Soft,
    )
    page.y += 18f

    val heading = style(fonts.serif, FontWeight.SemiBold, 24f, 32f)
    val body = style(fonts.serif, FontWeight.Normal, 17.5f, 27f)
    val rules = FloatArray(LeafSections)
    val tops = FloatArray(LeafSections)
    val bottoms = FloatArray(LeafSections)
    article.sections.forEachIndexed { index, section ->
        tops[index] = page.y
        page.add(section.heading, heading, LeafKind.Heading, index)
        rules[index] = page.y + 5f
        page.y += 17f
        section.paragraphs.forEachIndexed { paragraph, text ->
            page.add(text, body, LeafKind.Body, index, startsParagraph = paragraph > 0)
            page.y += 13f
        }
        bottoms[index] = page.y
        page.y += 22f
    }

    return LeafPageText(
        width = width,
        margin = Margin,
        length = page.y + 70f,
        lines = page.lines,
        blocks = page.blocks,
        rules = rules,
        sectionTops = tops,
        sectionBottoms = bottoms,
        headingSize = with(density) { 24f.sp.toPx() } / density.density,
        titleSize = with(density) { titleSize.sp.toPx() } / density.density,
    )
}
