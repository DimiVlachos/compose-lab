package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow as TextShadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.ui.PufferLabelColors
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.random.Random

private const val TitleSize = 18f
private const val TitleLeft = 22f
private const val TitleRight = 64f
private const val NameSize = 16f
private const val ArtistSize = 13f
private const val NamePad = 16f
private const val SlideSpan = 1.04f
private const val TimeSize = 12.5f
private const val TimeWidth = 42f
private const val TimeInset = 14f
private const val LongestSong = 251
private const val HeartBox = 46f
private const val HeartRight = 12f
private const val HeartSize = 24f
private val HeartMiddle = Offset(HeartSize / 2, HeartSize / 2)
private const val Heart =
    "M12 20.300C6.800 16.600 3.600 13.400 3.600 9.400 3.600 6.700 5.600 4.800 8 4.800" +
        "c1.700 0 3.100.9 4 2.400.9-1.500 2.300-2.400 4-2.400 2.400 0 4.400 1.900 4.400 4.600 " +
        "0 4-3.200 7.200-8.400 10.900z"
private val Tape = RoundedCornerShape(1.5.dp)
private val WholeLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
private const val SmallGrowth = 1.3f
private const val LabelGrowth = 1.6f
private const val WideLabelGrowth = 1.15f
// What the two names stand in at their own size.
private const val NamesHeight = 37f
private const val WideTopRow = 48f
private const val UprightTopRow = 56f

internal class PufferFonts(val display: FontFamily, val text: FontFamily)

internal class PufferName(val title: String, val artist: String)

// A stage too short for its rows has a smaller top one.
private val PufferPattern.topScale: Float
    get() = min(1f, topRowBottom / if (wide) WideTopRow else UprightTopRow)

internal fun pufferClock(seconds: Int): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

@Composable
internal fun PufferTitle(
    title: String,
    pattern: PufferPattern,
    colors: PufferNylonColors,
    fonts: PufferFonts,
) {
    val density = LocalDensity.current
    val size = with(density) { (TitleSize * min(fontScale, SmallGrowth)).dp.toSp() }
    val smallest = with(density) { 10.dp.toSp() }
    Box(
        Modifier.absoluteOffset(
                (pattern.coverWidth + TitleLeft).dp,
                ((if (pattern.wide) 1f else 6f) * pattern.topScale).dp,
            )
            .size(
                (pattern.width - pattern.coverWidth - TitleLeft - TitleRight).dp,
                (44 * pattern.topScale).dp,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            title,
            Modifier.semantics {
                heading()
                traversalIndex = 0f
            },
            style =
                TextStyle(
                    color = colors.print,
                    fontFamily = fonts.display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = size,
                    lineHeight = 1.22.em,
                    letterSpacing = .005.em,
                ),
            softWrap = false,
            maxLines = 1,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = smallest,
                    maxFontSize = size,
                    stepSize = .25.sp,
                ),
        )
    }
}

private fun nameStyle(density: Density, fonts: PufferFonts, scale: Float): TextStyle =
    TextStyle(
        fontFamily = fonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = with(density) { (NameSize * scale).dp.toSp() },
        lineHeight = 1.25.em,
        lineHeightStyle = WholeLine,
    )

private fun artistStyle(density: Density, fonts: PufferFonts, scale: Float): TextStyle =
    TextStyle(
        fontFamily = fonts.text,
        fontWeight = FontWeight.Medium,
        fontSize = with(density) { (ArtistSize * scale).dp.toSp() },
        lineHeight = 1.31.em,
        lineHeightStyle = WholeLine,
    )

@Composable
internal fun PufferLabel(
    state: PufferPlayerState,
    pattern: PufferPattern,
    names: List<PufferName>,
    paint: PufferNylonColors,
    colors: PufferLabelColors,
    fonts: PufferFonts,
    frame: IntState,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val label = pattern.label
    val scale =
        remember(measurer, names, fonts, density, label.size, pattern.wide) {
            val most = if (pattern.wide) WideLabelGrowth else LabelGrowth
            val wanted = minOf(density.fontScale, most, (label.height - 1) / NamesHeight)
            val name = nameStyle(density, fonts, wanted)
            val artist = artistStyle(density, fonts, wanted)
            val widest = names.maxOf {
                maxOf(
                    measurer.measure(it.title, name, softWrap = false).size.width,
                    measurer.measure(it.artist, artist, softWrap = false).size.width,
                )
            }
            val room = (label.width - 2 * NamePad - 1) * density.density
            wanted * (room / widest).coerceIn(0f, 1f)
        }
    val name = nameStyle(density, fonts, scale)
    val artist = artistStyle(density, fonts, scale)
    Box(
        Modifier.absoluteOffset(label.left.dp, label.top.dp)
            .size(label.width.dp, label.height.dp)
            .graphicsLayer {
                frame.intValue
                val near = pattern.fingersOnLabel(state.fingers)
                val air = state.air.pressure[PufferChamberId.Label] - .85f
                translationY = (near * 1.2f - air * 3f).dp.toPx()
                val swell = 1f - near * .012f + air * .05f
                scaleX = swell
                scaleY = swell
            }
            .dropShadow(
                Tape,
                Shadow(
                    2.5.dp,
                    colors.shadow,
                    offset = DpOffset(1.dp, 1.5.dp),
                    alpha = colors.shadowNear,
                ),
            )
            .dropShadow(
                Tape,
                Shadow(
                    9.dp,
                    colors.shadow,
                    offset = DpOffset(2.dp, 5.dp),
                    alpha = colors.shadowFar,
                ),
            )
            .clip(Tape)
            .woven(paint, colors),
    ) {
        names.forEachIndexed { song, words ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = NamePad.dp).graphicsLayer {
                    var away = (song - state.nameAt).mod(names.size.toFloat())
                    if (away > names.size / 2f) away -= names.size
                    translationX = away * SlideSpan * size.width
                    alpha = if (abs(away) < 1f) 1f else 0f
                },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    words.title,
                    Modifier.semantics { hideFromAccessibility() },
                    style = name,
                    softWrap = false,
                    maxLines = 1,
                    color = { paint.tapeInk },
                )
                BasicText(
                    words.artist,
                    Modifier.semantics { hideFromAccessibility() },
                    style = artist,
                    softWrap = false,
                    maxLines = 1,
                    color = { paint.tapeMuted },
                )
            }
        }
    }
}

internal fun PufferPattern.fingersOnLabel(fingers: PufferFingers): Float {
    var near = 0f
    for (f in 0 until FingerSlots) {
        if (fingers.x[f] > coverWidth && fingers.y[f] > labelTop && fingers.y[f] < seekTop) {
            near += fingers.weight[f]
        }
    }
    return near
}

private fun Modifier.woven(paint: PufferNylonColors, colors: PufferLabelColors): Modifier =
    drawWithCache {
        val width = size.width / density
        val height = size.height / density
        val random = Random(width.toInt())
        val warp = FloatArray(ceil(width / 1.5f).toInt()) { .02f + .025f * random.nextFloat() }
        val shade = PufferLabelColors.Shade
        val sheen =
            Brush.verticalGradient(
                0f to PufferLabelColors.Sheen.copy(alpha = .35f),
                .35f to PufferLabelColors.Sheen.copy(alpha = .12f),
                .75f to shade.copy(alpha = .03f),
                1f to shade.copy(alpha = .18f),
                startY = 0f,
                endY = height,
            )
        val ends =
            listOf(0f to 16f, width to width - 16f).map { (from, to) ->
                Brush.horizontalGradient(
                    0f to shade.copy(alpha = .10f),
                    .22f to shade.copy(alpha = .30f),
                    .36f to shade.copy(alpha = .10f),
                    1f to shade.copy(alpha = 0f),
                    startX = from,
                    endX = to,
                )
            }
        onDrawBehind {
            scale(density, density, pivot = Offset.Zero) {
                drawRect(paint.tape, size = Size(width, height))
                var y = 1f
                while (y < height) {
                    drawRect(PufferLabelColors.Grain, Offset(0f, y), Size(width, .5f), .05f)
                    y += 2f
                }
                for (i in warp.indices) {
                    drawRect(
                        PufferLabelColors.Grain,
                        Offset(i * 1.5f, 0f),
                        Size(.6f, height),
                        warp[i],
                    )
                }
                drawRect(PufferLabelColors.Line, Offset(0f, 2.2f), Size(width, 1f), .55f)
                drawRect(PufferLabelColors.Line, Offset(0f, height - 3.2f), Size(width, 1f), .55f)
                drawRect(sheen, size = Size(width, height))
                for (end in ends.indices) {
                    val left = if (end == 0) 0f else width - 16f
                    drawRect(ends[end], Offset(left, 0f), Size(16f, height))
                    val x = if (end == 0) 2.8f else width - 4.2f
                    var at = 4f
                    while (at < height - 5f) {
                        drawRect(colors.stitch, Offset(x, at), Size(1.4f, 3.8f))
                        at += 5.4f
                    }
                }
            }
        }
    }

@Composable
internal fun PufferPrint(
    state: PufferPlayerState,
    pattern: PufferPattern,
    colors: PufferNylonColors,
    fonts: PufferFonts,
) {
    val screen = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val scale = min(screen.fontScale, SmallGrowth)
    val style =
        with(screen) {
            TextStyle(
                color = colors.print,
                fontFamily = fonts.text,
                fontWeight = FontWeight.Bold,
                fontSize = (TimeSize * scale).dp.toSp(),
                fontFeatureSettings = "tnum",
                shadow =
                    TextShadow(
                        color = PufferLabelColors.Dusk.copy(alpha = .75f),
                        blurRadius = 3.dp.toPx(),
                    ),
            )
        }
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val heart = PathParser().parsePathString(Heart).toPath()
            val outline = Stroke(1.9f, join = StrokeJoin.Round)
            val times = arrayOfNulls<TextLayoutResult>(LongestSong + 1)
            fun time(seconds: Int): TextLayoutResult =
                times[seconds]
                    ?: measurer.measure(pufferClock(seconds), style, softWrap = false).also {
                        times[seconds] = it
                    }
            val dusk =
                Brush.radialGradient(
                    0f to PufferLabelColors.Dusk.copy(alpha = .5f),
                    .45f to PufferLabelColors.Dusk.copy(alpha = .42f),
                    1f to PufferLabelColors.Dusk.copy(alpha = 0f),
                    center = Offset.Zero,
                    radius = 18f,
                )
            val timeWidth = TimeWidth * scale
            val left = pattern.coverWidth + TimeInset + timeWidth / 2
            val right = pattern.width - TimeInset - timeWidth / 2
            val heartScale = pattern.topScale
            onDrawBehind {
                scale(density, density, pivot = Offset.Zero) {
                    for (end in 0..1) {
                        translate(if (end == 0) left else right, pattern.seekY) {
                            scale((timeWidth / 2 + 12f) / 18f, 1f, pivot = Offset.Zero) {
                                drawCircle(dusk, 18f, Offset.Zero)
                            }
                        }
                    }
                    translate(
                        pattern.width - HeartRight - (HeartBox + HeartSize) / 2,
                        (if (pattern.wide) 0f else 5f * heartScale) +
                            (HeartBox * heartScale - HeartSize) / 2,
                    ) {
                        scale(heartScale, heartScale, pivot = HeartMiddle) {
                            scale(state.heart, state.heart, pivot = Offset(12f, 12.5f)) {
                                drawPath(heart, colors.print)
                            }
                            drawPath(heart, colors.print, style = outline)
                        }
                    }
                }
                val elapsed = time(state.position.toInt().coerceIn(0, LongestSong))
                val length = time(state.length)
                for (end in 0..1) {
                    val text = if (end == 0) elapsed else length
                    val x = if (end == 0) left else right
                    drawText(
                        text,
                        topLeft =
                            Offset(
                                x * density - text.size.width / 2f,
                                pattern.seekY * density - text.size.height / 2f,
                            ),
                    )
                }
            }
        },
    )
}
