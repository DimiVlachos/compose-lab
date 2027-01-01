package dev.dimvlachos.lab.waterglassdemo.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassState
import dev.dimvlachos.lab.core.presentation.components.waterglass.rollProgress
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.waterglass_continue
import dev.dimvlachos.lab.resources.waterglass_date
import dev.dimvlachos.lab.resources.waterglass_fare
import dev.dimvlachos.lab.resources.waterglass_held
import dev.dimvlachos.lab.resources.waterglass_held_said
import dev.dimvlachos.lab.resources.waterglass_who
import dev.dimvlachos.lab.waterglassdemo.Booking
import dev.dimvlachos.lab.waterglassdemo.Fare
import dev.dimvlachos.lab.waterglassdemo.Fares
import kotlin.math.max
import org.jetbrains.compose.resources.stringResource

private const val DepartsAt = .05f
private const val FlightAt = .18f
private const val ArrivesAt = .34f
private const val ButtonAt = .55f
private const val PriceAt = .95f
private const val DotMillis = 220

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FareCard(
    glass: WaterGlassState,
    booking: Booking,
    colors: WaterGlassColors,
    font: FontFamily,
    rowHeight: Dp,
    shape: Shape,
    bottom: WindowInsets,
    onTouch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = remember(font, colors) { CardType(font, colors) }
    var dateHigh by remember { mutableIntStateOf(0) }
    var firstHigh by remember { mutableIntStateOf(0) }
    var secondHigh by remember { mutableIntStateOf(0) }
    var dateScrolls by remember { mutableStateOf(false) }
    val date: @Composable () -> Unit = {
        FlowRow(
            Modifier.fillMaxWidth()
                .onSizeChanged { dateHigh = it.height }
                .padding(start = 20.dp, end = 20.dp, top = 9.dp)
                .heightIn(min = 30.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(stringResource(Res.string.waterglass_date), style = type.date)
            BasicText(stringResource(Res.string.waterglass_who), style = type.who)
        }
    }
    Column(
        modifier
            .clip(shape)
            .background(colors.card)
            .drawWithContent {
                drawContent()
                drawRect(colors.edge, size = Size(size.width, 1.dp.toPx()))
            }
            .windowInsetsPadding(bottom),
    ) {
        // The date and the fares share this height wherever the date is, so moving it changes
        // neither this nor the choice.
        Column(
            Modifier.weight(1f).layout { measurable, constraints ->
                val underDate = constraints.maxHeight - dateHigh - 1.dp.roundToPx()
                dateScrolls = underDate < firstHigh + secondHigh
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
        ) {
            if (!dateScrolls) date()
            Column(
                Modifier.weight(1f)
                    .padding(top = if (dateScrolls) 0.dp else 1.dp)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                if (dateScrolls) {
                    date()
                    Spacer(Modifier.height(1.dp))
                }
                for (i in Fares.all[0].indices) {
                    val measured =
                        when (i) {
                            0 -> Modifier.onSizeChanged { firstHigh = it.height }
                            1 -> Modifier.onSizeChanged { secondHigh = it.height }
                            else -> Modifier
                        }
                    FareRow(i, glass, booking, colors, type, rowHeight, onTouch, measured)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ContinueButton(glass, booking, colors, type, onTouch)
        Spacer(Modifier.height(24.dp))
    }
}

private class CardType(private val font: FontFamily, colors: WaterGlassColors) {
    private fun style(size: Float, weight: FontWeight, color: Color) =
        TextStyle(fontFamily = font, fontSize = size.sp, fontWeight = weight, color = color)

    val date = style(14f, FontWeight.Bold, colors.ink)
    val who = style(13f, FontWeight.Medium, colors.muted)
    val time = style(15.5f, FontWeight.Bold, colors.ink).copy(letterSpacing = (-.01f).em)
    val dash = time.copy(color = colors.muted)
    val flight = style(12.5f, FontWeight.Medium, colors.muted)
    val price = style(17f, FontWeight.Bold, colors.ink).copy(fontFeatureSettings = "tnum")
    val button = style(16f, FontWeight.Bold, colors.buttonInk)
    val buttonPrice = button.copy(fontFeatureSettings = "tnum")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FareRow(
    index: Int,
    glass: WaterGlassState,
    booking: Booking,
    colors: WaterGlassColors,
    type: CardType,
    height: Dp,
    onTouch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val there = Fares.all[0][index]
    val back = Fares.all[1][index]
    val saidThere = spoken(there)
    val saidBack = spoken(back)
    val picked = booking.pick == index
    val dot = animateFloatAsState(if (picked) 1f else 0f, tween(DotMillis))
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .drawBehind {
                val side = 20.dp.toPx()
                drawRect(
                    colors.hair,
                    Offset(side, 0f),
                    Size(size.width - 2 * side, 1.dp.toPx()),
                )
            }
            .selectable(selected = picked, role = Role.RadioButton) {
                onTouch()
                booking.pick(index)
            }
            .semantics(mergeDescendants = true) {
                contentDescription = if (glass.side == 0) saidThere else saidBack
            }
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(18.dp).drawBehind {
                val line = (if (picked) 1.8f else 1.6f).dp.toPx()
                drawCircle(
                    if (picked) colors.accent else colors.muted,
                    radius = (size.minDimension - line) / 2,
                    style = Stroke(line),
                )
                val radius = (size.minDimension / 2 - 4.5f.dp.toPx()) * dot.value
                if (radius > 0f) drawCircle(colors.accent, radius)
            },
        )
        FlowRow(
            Modifier.weight(1f).padding(start = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                FlowRow {
                    Roll(
                        there.departs,
                        back.departs,
                        type.time,
                        colors.card,
                        { rollProgress(glass.q, DepartsAt) },
                        Modifier.padding(end = 4.dp).widthIn(min = 69.dp),
                    )
                    // Drawn, so that the row is read by its description alone.
                    Roll(
                        "–",
                        "–",
                        type.dash,
                        colors.card,
                        { 0f },
                        Modifier.padding(end = 4.dp).widthIn(min = 11.dp),
                    )
                    Roll(
                        there.arrives,
                        back.arrives,
                        type.time,
                        colors.card,
                        { rollProgress(glass.q, ArrivesAt) },
                    )
                }
                Roll(
                    there.flight,
                    back.flight,
                    type.flight,
                    colors.card,
                    { rollProgress(glass.q, FlightAt) },
                )
            }
            Roll(
                "$${there.price}",
                "$${back.price}",
                type.price,
                colors.card,
                { rollProgress(glass.q, PriceAt) },
                Modifier.widthIn(min = 60.dp),
                end = true,
            )
        }
    }
}

@Composable
private fun spoken(fare: Fare): String =
    stringResource(
        Res.string.waterglass_fare,
        fare.departs,
        fare.arrives,
        fare.flight.substringAfter(", "),
        "$${fare.price}",
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContinueButton(
    glass: WaterGlassState,
    booking: Booking,
    colors: WaterGlassColors,
    type: CardType,
    onTouch: () -> Unit,
) {
    val held = booking.held
    val label =
        stringResource(if (held) Res.string.waterglass_held else Res.string.waterglass_continue)
    Box {
        FlowRow(
            Modifier.fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.button)
                .clickable(role = Role.Button) {
                    onTouch()
                    booking.toggleHold()
                }
                .semantics(mergeDescendants = true) {
                    val price = Fares.all[glass.side][booking.pick].price
                    contentDescription = "$label $$price"
                }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(label, style = type.button)
            Roll(
                "$${Fares.all[0][booking.pick].price}",
                "$${Fares.all[1][booking.pick].price}",
                type.buttonPrice,
                colors.button,
                { rollProgress(glass.q, ButtonAt) },
                Modifier.widthIn(min = 42.dp),
            )
        }
        val said = stringResource(Res.string.waterglass_held_said)
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                text = AnnotatedString(if (held) said else "")
            },
        )
    }
}

// Laid out once for both ways, so that rolling only draws again.
@Composable
private fun Roll(
    there: String,
    back: String,
    style: TextStyle,
    behind: Color,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    end: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val lines = remember(there, back, style, measurer) { Lines(there, back, style, measurer) }
    Spacer(
        modifier
            .layout { measurable, constraints ->
                lines.measure(constraints.maxWidth)
                val width = lines.width.coerceIn(constraints.minWidth, constraints.maxWidth)
                val placeable = measurable.measure(Constraints.fixed(width, lines.height))
                layout(width, lines.height) { placeable.place(0, 0) }
            }
            .drawBehind { lines.run { draw(progress(), behind, end) } },
    )
}

private class Lines(
    private val there: String,
    private val back: String,
    private val style: TextStyle,
    private val measurer: TextMeasurer,
) {
    private var room = -1
    private lateinit var first: TextLayoutResult
    private lateinit var second: TextLayoutResult
    private var fade: Pair<Brush, Brush>? = null
    private var faded = Color.Unspecified

    var width = 0
        private set

    var height = 0
        private set

    fun measure(room: Int) {
        if (room == this.room) return
        this.room = room
        val limit = Constraints(maxWidth = room)
        first = measurer.measure(there, style, constraints = limit)
        second = measurer.measure(back, style, constraints = limit)
        width = max(first.size.width, second.size.width)
        height = max(first.size.height, second.size.height)
        fade = null
    }

    fun DrawScope.draw(progress: Float, behind: Color, end: Boolean) {
        val right = end != (layoutDirection == LayoutDirection.Rtl)
        fun line(text: TextLayoutResult, y: Float) =
            drawText(text, topLeft = Offset(if (right) size.width - text.size.width else 0f, y))
        if (progress <= 0f) return line(first, 0f)
        if (progress >= 1f) return line(second, 0f)
        val high = size.height
        clipRect {
            line(first, -high * progress)
            line(second, high - high * progress)
        }
        // Strips of the colour behind, where a mask would cost a layer for every line.
        val edge = high * .15f
        val (top, foot) =
            fade?.takeIf { faded == behind }
                ?: run {
                    val clear = behind.copy(alpha = 0f)
                    (Brush.verticalGradient(listOf(behind, clear), 0f, edge) to
                            Brush.verticalGradient(listOf(clear, behind), high - edge, high))
                        .also {
                            fade = it
                            faded = behind
                        }
                }
        drawRect(top, size = Size(size.width, edge))
        drawRect(foot, Offset(0f, high - edge), Size(size.width, edge))
    }
}
