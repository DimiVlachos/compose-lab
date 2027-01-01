package dev.dimvlachos.lab.sinkplugdemo.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.components.sinkplug.smooth
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.sinkplug_none
import dev.dimvlachos.lab.sinkplugdemo.PaintColor
import dev.dimvlachos.lab.sinkplugdemo.PaintColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private const val Side = 16f
private const val Gap = 12f
private const val Top = 4f
private const val Below = 28f
private const val Swatch = 74f
private const val TextPad = 7f
private const val TextSide = 10f
private const val NameLine = 18
private const val CodeLine = 16
private const val FadeSeconds = .24f
private const val Stiffness = 15f
private const val Stagger = .028f
private const val LongestStep = 1f / 120f
private const val LongestFrame = .05f
private const val GrainPixels = 96
private const val GrainSize = 48f

private const val Lit = .34f
private const val LightEnds = .55f
private const val Dimmed = .14f

@Composable
internal fun PaintResults(
    matching: State<List<Int>>,
    colors: SinkPlugColors,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    foot: Density.() -> Int = { 0 },
) {
    val grain = remember { grain() }
    val named = nameStyle(colors)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    BoxWithConstraints(modifier.testTag("cards")) {
        val cardWidth = max((maxWidth.value - 2 * Side - Gap) / 2f, 0f)
        val density = LocalDensity.current
        val nameLines =
            remember(cardWidth, density, named, measurer) {
                val room = with(density) { max(cardWidth - 2 * TextSide, 0f).dp.roundToPx() }
                val cut =
                    PaintColors.all.any {
                        measurer
                            .measure(it.name, named, constraints = Constraints(maxWidth = room))
                            .lineCount > 1
                    }
                if (cut) 2 else 1
            }
        val textHeight = with(density) { NameLine.sp.toDp() * nameLines + CodeLine.sp.toDp() }
        val cardHeight = Swatch + 2 * TextPad + textHeight.value
        val pitch = cardHeight + Gap
        val motion =
            remember(cardWidth, pitch) {
                CardMotion(PaintColors.all.size).apply {
                    aim(
                        Snapshot.withoutReadObservation { matching.value },
                        cardWidth,
                        pitch,
                        atOnce = true,
                    )
                }
            }
        LaunchedEffect(motion, reducedMotion) {
            snapshotFlow { matching.value }
                .collectLatest { found ->
                    motion.aim(found, cardWidth, pitch, atOnce = reducedMotion)
                    var last = withFrameNanos { it }
                    var moving = !reducedMotion
                    while (moving) {
                        withFrameNanos {
                            moving = motion.step(min((it - last) / 1e9f, LongestFrame))
                            last = it
                        }
                    }
                }
        }
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Layout(
                contents =
                    listOf(
                        {
                            PaintColors.all.forEachIndexed { i, paint ->
                                PaintCard(
                                    paint,
                                    colors,
                                    named,
                                    nameLines,
                                    grain,
                                    Modifier.graphicsLayer {
                                            motion.moved
                                            val shown = smooth(0f, 1f, motion.alpha[i])
                                            translationX = motion.x[i].dp.toPx()
                                            translationY = motion.y[i].dp.toPx()
                                            alpha = shown
                                            scaleX = .9f + .1f * shown
                                            scaleY = scaleX
                                            // The shadow reaches past the card's bounds.
                                            compositingStrategy = CompositingStrategy.ModulateAlpha
                                        }
                                        .size(cardWidth.dp, cardHeight.dp),
                                )
                            }
                        },
                        { NoneFound(matching, colors, reducedMotion) },
                    ),
                modifier = Modifier.fillMaxWidth(),
            ) { (cards, nones), constraints ->
                val width = constraints.maxWidth
                val laid = cards.map { it.measure(Constraints()) }
                val none = nones.first().measure(Constraints(maxWidth = width))
                // Only this height follows the search: the cards are laid out once, whichever show.
                val rows = ceil(matching.value.size / 2f)
                val shown =
                    if (rows == 0f) none.height + Below.dp.roundToPx()
                    else (rows * pitch + Below).dp.roundToPx()
                layout(width, shown + foot()) {
                    for (card in laid) card.place(0, 0)
                    none.place(0, 0)
                }
            }
        }
    }
}

@Composable
private fun NoneFound(
    matching: State<List<Int>>,
    colors: SinkPlugColors,
    reducedMotion: Boolean,
) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(matching, reducedMotion) {
        snapshotFlow { matching.value.isEmpty() }
            .collectLatest {
                shown.animateTo(if (it) 1f else 0f, tween(if (reducedMotion) 0 else 200))
            }
    }
    BasicText(
        stringResource(Res.string.sinkplug_none),
        Modifier.graphicsLayer { alpha = shown.value }
            .semantics { if (matching.value.isNotEmpty()) hideFromAccessibility() }
            .padding(start = 20.dp, end = 20.dp, top = 22.dp),
        style =
            TextStyle(
                color = colors.muted,
                fontFamily = FontFamily(Font(Res.font.instrument_sans_medium, FontWeight.Medium)),
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
            ),
    )
}

@Composable
private fun nameStyle(colors: SinkPlugColors): TextStyle =
    TextStyle(
        color = colors.ink,
        fontFamily = FontFamily(Font(Res.font.instrument_sans_bold, FontWeight.Bold)),
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = NameLine.sp,
    )

@Composable
private fun PaintCard(
    paint: PaintColor,
    colors: SinkPlugColors,
    named: TextStyle,
    nameLines: Int,
    grain: IntArray,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(7.dp)
    val specks = remember(paint.swatch, grain) { specks(grain, paint.swatch) }
    val medium = FontFamily(Font(Res.font.instrument_sans_medium, FontWeight.Medium))
    Column(
        modifier
            .dropShadow(shape, Shadow(1.dp, colors.cardShadowNear, offset = DpOffset(0.dp, 1.dp)))
            .dropShadow(
                shape,
                Shadow(12.dp, colors.cardShadowFar, (-4).dp, DpOffset(0.dp, 5.dp)),
            )
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.cardLine, shape),
    ) {
        Box(Modifier.fillMaxWidth().height(Swatch.dp).paintSample(paint.swatch, specks))
        BasicText(
            paint.name,
            Modifier.padding(start = TextSide.dp, end = TextSide.dp, top = TextPad.dp),
            style = named,
            overflow = TextOverflow.Ellipsis,
            maxLines = nameLines,
        )
        BasicText(
            "HP ${paint.code}",
            Modifier.padding(horizontal = TextSide.dp),
            style =
                TextStyle(
                    color = colors.muted,
                    fontFamily = medium,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = CodeLine.sp,
                ),
            maxLines = 1,
        )
    }
}

// The prototype's light and grain lie on in soft light, which takes a colour towards these two.
// Worked out per swatch they need no blend mode, which would read back what is under it.
private fun Color.softlyLit(): Color = channels {
    if (it <= .25f) ((16f * it - 12f) * it + 4f) * it else sqrt(it)
}

private fun Color.softlyDimmed(): Color = channels { it * it }

private inline fun Color.channels(change: (Float) -> Float): Color =
    Color(change(red), change(green), change(blue))

private fun Color.towards(other: Color, share: Float): Color =
    Color(
        red + (other.red - red) * share,
        green + (other.green - green) * share,
        blue + (other.blue - blue) * share,
    )

private fun Modifier.paintSample(swatch: Color, specks: ImageBitmap): Modifier = drawWithCache {
    val dx = .4226f
    val dy = .9063f
    val half = Offset(dx, dy) * ((size.width * dx + size.height * dy) / 2f)
    val middle = Offset(size.width / 2f, size.height / 2f)
    val light =
        Brush.linearGradient(
            0f to swatch.towards(swatch.softlyLit(), Lit),
            LightEnds to swatch,
            1f to swatch.towards(swatch.softlyDimmed(), Dimmed),
            start = middle - half,
            end = middle + half,
        )
    val tile = GrainSize.dp.toPx().roundToInt()
    onDrawBehind {
        drawRect(light)
        // The last row and column of tiles reach past the sample.
        clipRect {
            for (y in 0 until size.height.toInt() step tile) {
                for (x in 0 until size.width.toInt() step tile) {
                    // Smoothed to the screen's density the grain would lose a third of its
                    // strength.
                    drawImage(
                        specks,
                        dstOffset = IntOffset(x, y),
                        dstSize = IntSize(tile, tile),
                        filterQuality = FilterQuality.None,
                    )
                }
            }
        }
    }
}

private fun grain(): IntArray {
    val random = Random(7)
    return IntArray(GrainPixels * GrainPixels) {
        ((random.nextFloat() - .5f) * 92f).roundToInt()
    }
}

private fun specks(grain: IntArray, swatch: Color): ImageBitmap {
    val light = swatch.softlyLit().toArgb() and 0xFFFFFF
    val dark = swatch.softlyDimmed().toArgb() and 0xFFFFFF
    val pixels =
        IntArray(grain.size) {
            (abs(grain[it]) shl 24) or if (grain[it] > 0) light else dark
        }
    return imageBitmapOf(pixels, GrainPixels, GrainPixels).also { it.prepareToDraw() }
}

@Stable
internal class CardMotion(count: Int) {
    val x = FloatArray(count)
    val y = FloatArray(count)
    val alpha = FloatArray(count)
    private val speedX = FloatArray(count)
    private val speedY = FloatArray(count)
    private val toX = FloatArray(count)
    private val toY = FloatArray(count)
    private val wait = FloatArray(count)
    private val on = BooleanArray(count)

    var moved by mutableIntStateOf(0)
        private set

    fun aim(found: List<Int>, cardWidth: Float, pitch: Float, atOnce: Boolean) {
        var n = 0
        for (i in on.indices) {
            val was = on[i]
            on[i] = i in found
            if (on[i]) {
                toX[i] = Side + (n % 2) * (cardWidth + Gap)
                toY[i] = Top + (n / 2) * pitch
                if (!was && alpha[i] <= 0f) settle(i)
                wait[i] = if (was) 0f else min(n, 9) * Stagger
                n++
            }
            if (atOnce) {
                alpha[i] = if (on[i]) 1f else 0f
                wait[i] = 0f
                settle(i)
            }
        }
        Snapshot.withoutReadObservation { moved++ }
    }

    private fun settle(i: Int) {
        x[i] = toX[i]
        y[i] = toY[i]
        speedX[i] = 0f
        speedY[i] = 0f
    }

    fun step(seconds: Float): Boolean {
        var left = seconds
        var moving = true
        while (left > 0f && moving) {
            val h = min(left, LongestStep)
            left -= h
            moving = false
            for (i in on.indices) if (advance(i, h)) moving = true
        }
        moved++
        return moving
    }

    private fun advance(i: Int, h: Float): Boolean {
        if (wait[i] > 0f) {
            wait[i] -= h
            return true
        }
        val end = if (on[i]) 1f else 0f
        alpha[i] = (alpha[i] + (if (on[i]) h else -h) / FadeSeconds).coerceIn(0f, 1f)
        speedX[i] += (Stiffness * Stiffness * (toX[i] - x[i]) - 2 * Stiffness * speedX[i]) * h
        speedY[i] += (Stiffness * Stiffness * (toY[i] - y[i]) - 2 * Stiffness * speedY[i]) * h
        x[i] += speedX[i] * h
        y[i] += speedY[i] * h
        val near = abs(toX[i] - x[i]) + abs(toY[i] - y[i]) < .05f
        if (near && abs(speedX[i]) + abs(speedY[i]) < 1f) settle(i)
        return alpha[i] != end || x[i] != toX[i] || y[i] != toY[i]
    }
}
