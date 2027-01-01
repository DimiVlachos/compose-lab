package dev.dimvlachos.lab.teasteepdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaRim
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepHint
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepPainter
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.TeaSteepColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.newsreader_medium
import dev.dimvlachos.lab.resources.newsreader_regular
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.Font

private const val Masthead = "The Long Porch"
private const val Headline = "Fog on Mirror Lake"
private const val Byline = "Nora Whitcomb · 6 min read"
private const val PhotoDescription = "A canoe on a foggy mountain lake at first light"
private const val PageNumber = "1 of 5"

// The longest of the three, so that the foot keeps one height as they take turns.
private const val LongestHint = "Pull the tea down to warm the screen"

private val Story =
    listOf(
        "By the second week of October the lake is warmer than the air above it, and every " +
            "morning it smokes. You hear the paddles before you see the boat. Then a bow slides " +
            "out of the white, and somebody says good morning as if you had met in a hallway.",
        "Walt Brennan has rented canoes here for thirty-one years. He keeps the first hour for " +
            "himself. He says the trick is to go out before you can see the far shore, and to " +
            "stop paddling once you can’t see the near one.",
        "We drifted. A loon called from somewhere to the left, and the sound came back from the " +
            "hills a full second later, a little softer, like a second opinion. Walt poured " +
            "coffee into the lid of his thermos and passed it forward without a word.",
    )

private val Centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

// Room for the tag and for the gap before it.
private val TagRoom = 130.dp

@Composable
internal fun LakeArticle(
    tea: TeaSteepState,
    lake: ImageBitmap?,
    left: Dp = 0.dp,
    right: Dp = 0.dp,
    bottom: Dp = 0.dp,
) {
    val dark = LabTheme.isDark
    val colors = if (dark) TeaSteepColors.Dark else TeaSteepColors.Light
    val painter = remember { TeaSteepPainter() }
    val sans =
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        )
    val serif =
        FontFamily(
            Font(Res.font.newsreader_regular, FontWeight.Normal),
            Font(Res.font.newsreader_medium, FontWeight.Medium),
        )
    val headline =
        TextStyle(
            color = colors.ink,
            fontFamily = serif,
            fontWeight = FontWeight.Medium,
            fontSize = 29.sp,
            lineHeight = 34.sp,
            letterSpacing = (-.018f).em,
            lineHeightStyle = Centred,
        )
    val body =
        TextStyle(
            color = colors.ink,
            fontFamily = serif,
            fontSize = 16.5f.sp,
            lineHeight = 24.sp,
            lineHeightStyle = Centred,
        )
    val small =
        TextStyle(
            color = colors.muted,
            fontFamily = sans,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            lineHeightStyle = Centred,
        )
    val footStyle = small.copy(lineHeight = 22.sp)
    val rim = TeaRim.dp

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val height = maxHeight
        val wide = isWideStage(width, height)
        val half = (width.value * .5f).roundToInt().dp
        val photoHeight =
            if (wide) height - rim else (height.value * .365f).coerceIn(196f, 330f).roundToInt().dp

        Canvas(
            Modifier.offset(if (wide) half else 0.dp, rim)
                .size(if (wide) width - half else width, photoHeight)
                .semantics {
                    contentDescription = PhotoDescription
                    role = Role.Image
                },
        ) {
            if (lake != null) with(painter) { drawTeaLake(lake, dark) }
        }

        BasicText(
            Masthead,
            Modifier.offset(20.dp + left, 8.dp)
                .size(max(0.dp, width - 20.dp - left - right - TagRoom), 44.dp)
                .wrapContentHeight(Alignment.CenterVertically),
            style = TextStyle(color = colors.ink, fontFamily = sans, fontWeight = FontWeight.Bold),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 15.sp),
        )

        val textLeft = 20.dp + left
        val textRight = if (wide) width - half + 16.dp else 20.dp + right
        val textWidth = max(0.dp, width - textLeft - textRight)
        val top = if (wide) rim + 4.dp else rim + photoHeight + 14.dp
        val footBottom = (if (wide) 8.dp else 24.dp) + bottom
        val footGap = if (wide) 4.dp else 10.dp

        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val across = with(density) { textWidth.roundToPx() }
        fun tall(text: String, style: TextStyle, within: Int = across): Int =
            measurer
                .measure(text, style, constraints = Constraints(maxWidth = within.coerceAtLeast(0)))
                .size
                .height

        val numberWidth = measurer.measure(PageNumber, footStyle).size.width
        val hintWidth = across - numberWidth - with(density) { 12.dp.roundToPx() }
        val footHeight =
            with(density) { max(22.dp, tall(LongestHint, footStyle, hintWidth).toDp()) }
        val view =
            with(density) {
                val head =
                    tall(Headline, headline) +
                        2.dp.roundToPx() +
                        tall(Byline, small) +
                        10.dp.roundToPx()
                val line = tall("A", body)
                val room =
                    (height - top - footBottom - footHeight - footGap).roundToPx().coerceAtLeast(0)
                // Cut between two lines, never through one.
                val lines = (room - head) / line
                (if (lines >= 1) head + lines * line else room).toDp()
            }

        Column(
            Modifier.offset(textLeft, top)
                .size(textWidth, view)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicText(Headline, Modifier.semantics { heading() }, headline)
            BasicText(Byline, Modifier.padding(top = 2.dp, bottom = 10.dp), small)
            Story.forEachIndexed { i, paragraph ->
                BasicText(
                    paragraph,
                    style =
                        if (i == 0) body
                        else body.copy(textIndent = TextIndent(firstLine = 1.3.em)),
                )
            }
        }

        Row(
            Modifier.offset(textLeft, height - footBottom - footHeight)
                .width(textWidth)
                .height(footHeight),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TeaSteepHint(tea, Modifier.weight(1f).height(footHeight))
            Box { BasicText(PageNumber, style = footStyle) }
        }
    }
}
