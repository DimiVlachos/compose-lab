package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.newsreader_medium
import dev.dimvlachos.lab.resources.newsreader_regular
import dev.dimvlachos.lab.resources.newsreader_semibold
import kotlin.math.floor
import kotlin.math.min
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
