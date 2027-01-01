package dev.dimvlachos.lab.bedsheetdemo.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.bedsheet.SheetFormScope
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.bedsheet_fewer
import dev.dimvlachos.lab.resources.bedsheet_form_title
import dev.dimvlachos.lab.resources.bedsheet_guests
import dev.dimvlachos.lab.resources.bedsheet_long_weekend
import dev.dimvlachos.lab.resources.bedsheet_long_weekend_days
import dev.dimvlachos.lab.resources.bedsheet_long_weekend_short
import dev.dimvlachos.lab.resources.bedsheet_more
import dev.dimvlachos.lab.resources.bedsheet_note
import dev.dimvlachos.lab.resources.bedsheet_rate
import dev.dimvlachos.lab.resources.bedsheet_reserve_for
import dev.dimvlachos.lab.resources.bedsheet_reserved
import dev.dimvlachos.lab.resources.bedsheet_reserved_cancel
import dev.dimvlachos.lab.resources.bedsheet_reserved_for
import dev.dimvlachos.lab.resources.bedsheet_stays
import dev.dimvlachos.lab.resources.bedsheet_week
import dev.dimvlachos.lab.resources.bedsheet_week_days
import dev.dimvlachos.lab.resources.bedsheet_week_short
import dev.dimvlachos.lab.resources.bedsheet_weekend
import dev.dimvlachos.lab.resources.bedsheet_weekend_days
import dev.dimvlachos.lab.resources.bedsheet_weekend_short
import kotlin.math.max
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal data class Booking(val stay: Int = 1, val guests: Int = 2, val reserved: Boolean = false) {
    fun stay(next: Int): Booking =
        if (next == stay && !reserved) this else copy(stay = next, reserved = false)

    fun guests(by: Int): Booking {
        val next = (guests + by).coerceIn(Guests)
        return if (next == guests) this else copy(guests = next, reserved = false)
    }

    fun reserve(): Booking = copy(reserved = !reserved)

    companion object {
        val Guests = 1..3
    }
}

// Kept apart, so that a change tells only those who read what changed.
@Stable
internal class BookingState {
    private val first = Booking()

    var stay by mutableIntStateOf(first.stay)
        private set

    var guests by mutableIntStateOf(first.guests)
        private set

    var reserved by mutableStateOf(first.reserved)
        private set

    var now: Booking
        get() = Booking(stay, guests, reserved)
        set(next) {
            stay = next.stay
            guests = next.guests
            reserved = next.reserved
        }
}

internal class Stay(
    val name: StringResource,
    val days: StringResource,
    val short: StringResource,
    val price: String,
)

internal val Stays =
    listOf(
        Stay(
            Res.string.bedsheet_weekend,
            Res.string.bedsheet_weekend_days,
            Res.string.bedsheet_weekend_short,
            "$372",
        ),
        Stay(
            Res.string.bedsheet_long_weekend,
            Res.string.bedsheet_long_weekend_days,
            Res.string.bedsheet_long_weekend_short,
            "$558",
        ),
        Stay(
            Res.string.bedsheet_week,
            Res.string.bedsheet_week_days,
            Res.string.bedsheet_week_short,
            "$1,204",
        ),
    )

internal class RoomFonts(val sans: FontFamily, val serif: FontFamily)

private class Type(val fonts: RoomFonts, val ink: Color, val soft: Color) {
    fun sans(size: Int, weight: FontWeight = FontWeight.Medium, color: Color = ink) =
        TextStyle(
            color = color,
            fontSize = size.sp,
            fontFamily = fonts.sans,
            fontWeight = weight,
        )
}

@Composable
internal fun SheetFormScope.ReserveForm(
    booking: BookingState,
    change: ((Booking) -> Booking) -> Unit,
    fonts: RoomFonts,
    wide: Boolean,
    spread: Float,
) {
    val type = remember(fonts, colors) { Type(fonts, colors.ink, colors.soft) }
    Column(Modifier.fillMaxWidth()) {
        Header(booking, type)
        val rest = Modifier.weight(1f, fill = false).scrolling().fillMaxWidth()
        if (wide) {
            Row(rest.padding(bottom = 8.dp)) {
                Column(Modifier.weight(1f)) { StayRows(booking, change, type, 48f) }
                Column(Modifier.weight(1f)) {
                    Guests(booking, change, type, 48f)
                    Spacer(Modifier.height(4.dp))
                    Reserve(booking, change, type)
                    Note(type, top = 22f, foot = 8f)
                }
            }
        } else {
            Column(rest) {
                Spacer(Modifier.height((12f + spread * 4f).dp))
                Guests(booking, change, type, 54f)
                Spacer(Modifier.height((6f + spread * 6f).dp))
                StayRows(booking, change, type, 60f + spread * 4f)
                Spacer(Modifier.height((16f + spread * 6f).dp))
                Reserve(booking, change, type)
                Note(type, top = 28f, foot = 22f)
            }
        }
    }
}

@Composable
private fun SheetFormScope.Header(booking: BookingState, type: Type) {
    val rate = stringResource(Res.string.bedsheet_rate)
    val reserved = stringResource(Res.string.bedsheet_reserved)
    val style = type.sans(14, FontWeight.Bold)
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 22.dp)) {
        // One line, shrunk for large text: the stitches under it are woven at a set height.
        BasicText(
            stringResource(Res.string.bedsheet_form_title),
            Modifier.weight(1f).padding(end = 8.dp).paddingFromBaseline(top = 35.dp),
            style = TextStyle(color = type.ink, fontFamily = type.fonts.serif),
            maxLines = 1,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = 9.5.sp,
                    maxFontSize = 19.sp,
                    stepSize = .5.sp,
                ),
        )
        Changing(
            { if (booking.reserved) reserved else rate },
            Modifier.paddingFromBaseline(top = 34.5.dp),
        ) {
            BasicText(it, style = style)
        }
    }
}

@Composable
private fun SheetFormScope.Guests(
    booking: BookingState,
    change: ((Booking) -> Booking) -> Unit,
    type: Type,
    height: Float,
) {
    val number = type.sans(16, FontWeight.Bold).copy(textAlign = TextAlign.Center)
    Row(
        Modifier.fillMaxWidth().heightIn(min = height.dp).padding(start = 22.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(Res.string.bedsheet_guests),
            Modifier.weight(1f),
            style = type.sans(15),
        )
        Step(
            stringResource(Res.string.bedsheet_fewer),
            plus = false,
            enabled = { booking.guests > Booking.Guests.first },
            ink = type.ink,
        ) {
            change { it.guests(-1) }
        }
        Changing({ booking.guests }, Modifier.width(22.dp)) {
            BasicText("$it", Modifier.fillMaxWidth(), style = number)
        }
        Step(
            stringResource(Res.string.bedsheet_more),
            plus = true,
            enabled = { booking.guests < Booking.Guests.last },
            ink = type.ink,
        ) {
            change { it.guests(1) }
        }
    }
}

@Composable
private fun SheetFormScope.Step(
    label: String,
    plus: Boolean,
    enabled: () -> Boolean,
    ink: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(48.dp)
            .control(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label }
            .drawBehind {
                val color = ink.copy(alpha = if (enabled()) 1f else .35f)
                val arm = 6.dp.toPx()
                val width = 1.7.dp.toPx()
                drawLine(
                    color,
                    Offset(center.x - arm, center.y),
                    Offset(center.x + arm, center.y),
                    width,
                    StrokeCap.Round,
                )
                if (plus) {
                    drawLine(
                        color,
                        Offset(center.x, center.y - arm),
                        Offset(center.x, center.y + arm),
                        width,
                        StrokeCap.Round,
                    )
                }
            },
    )
}

@Composable
private fun SheetFormScope.StayRows(
    booking: BookingState,
    change: ((Booking) -> Booking) -> Unit,
    type: Type,
    height: Float,
) {
    val group = stringResource(Res.string.bedsheet_stays)
    Column(Modifier.semantics { contentDescription = group }.selectableGroup()) {
        Stays.forEachIndexed { i, stay ->
            StayRow(stay, { booking.stay == i }, type, height) { change { it.stay(i) } }
        }
    }
}

@Composable
private fun SheetFormScope.StayRow(
    stay: Stay,
    chosen: () -> Boolean,
    type: Type,
    height: Float,
    onClick: () -> Unit,
) {
    val name = stringResource(stay.name)
    val days = stringResource(stay.days)
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = height.dp)
            .band(chosen)
            .control(role = Role.RadioButton, onClick = onClick)
            .semantics {
                selected = chosen()
                contentDescription = "$name, $days, ${stay.price}"
            }
            .padding(horizontal = 22.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(name, style = type.sans(16, FontWeight.Bold))
            BasicText(days, style = type.sans(13, color = type.soft))
        }
        BasicText(stay.price, style = type.sans(16, FontWeight.Bold))
    }
}

@Composable
private fun SheetFormScope.Reserve(
    booking: BookingState,
    change: ((Booking) -> Booking) -> Unit,
    type: Type,
) {
    val offers = Stays.map { stringResource(Res.string.bedsheet_reserve_for, it.price) }
    val done = Stays.map {
        stringResource(Res.string.bedsheet_reserved_for, stringResource(it.short))
    }
    val cancel = Stays.map {
        stringResource(Res.string.bedsheet_reserved_cancel, stringResource(it.short))
    }
    val style = type.sans(16, FontWeight.Bold, colors.buttonInk)
    val patch = colors.button
    val stitch = colors.stitch
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 18.dp)
            .heightIn(min = 54.dp)
            .patch()
            .control { change { it.reserve() } }
            .semantics {
                contentDescription = (if (booking.reserved) cancel else offers)[booking.stay]
            }
            .drawBehind {
                drawRoundRect(patch, cornerRadius = CornerRadius(5.dp.toPx()))
                val inset = 4.5.dp.toPx()
                drawRoundRect(
                    stitch,
                    Offset(inset, inset),
                    Size(size.width - 2 * inset, size.height - 2 * inset),
                    CornerRadius(3.dp.toPx()),
                    style =
                        Stroke(
                            1.25.dp.toPx(),
                            pathEffect =
                                PathEffect.dashPathEffect(
                                    floatArrayOf(4.6.dp.toPx(), 3.4.dp.toPx()),
                                ),
                        ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Changing(
            { (if (booking.reserved) done else offers)[booking.stay] },
            Modifier.asTallAs(offers + done, style),
        ) {
            BasicText(it, style = style)
        }
    }
}

// A label that wraps would make the form taller, and the whole sheet would be laid anew under the
// finger that tapped the button.
@Composable
private fun Modifier.asTallAs(labels: List<String>, style: TextStyle): Modifier {
    val measurer = rememberTextMeasurer()
    return layout { measurable, constraints ->
        val room = Constraints(maxWidth = constraints.maxWidth)
        val tallest = labels.maxOf { measurer.measure(it, style, constraints = room).size.height }
        val placeable = measurable.measure(constraints)
        val height = max(placeable.height, tallest)
        layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
    }
}

@Composable
private fun Note(type: Type, top: Float, foot: Float) {
    BasicText(
        stringResource(Res.string.bedsheet_note),
        Modifier.fillMaxWidth().paddingFromBaseline(top = top.dp, bottom = foot.dp),
        style = type.sans(13, color = type.soft).copy(textAlign = TextAlign.Center),
    )
}
