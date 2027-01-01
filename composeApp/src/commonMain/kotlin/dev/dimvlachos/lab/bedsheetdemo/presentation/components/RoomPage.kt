package dev.dimvlachos.lab.bedsheetdemo.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.bedsheet_about
import dev.dimvlachos.lab.resources.bedsheet_bed
import dev.dimvlachos.lab.resources.bedsheet_bed_value
import dev.dimvlachos.lab.resources.bedsheet_breakfast
import dev.dimvlachos.lab.resources.bedsheet_breakfast_value
import dev.dimvlachos.lab.resources.bedsheet_check_in
import dev.dimvlachos.lab.resources.bedsheet_check_in_value
import dev.dimvlachos.lab.resources.bedsheet_parking
import dev.dimvlachos.lab.resources.bedsheet_parking_value
import dev.dimvlachos.lab.resources.bedsheet_photo
import dev.dimvlachos.lab.resources.bedsheet_rating
import dev.dimvlachos.lab.resources.bedsheet_rating_from
import dev.dimvlachos.lab.resources.bedsheet_room
import dev.dimvlachos.lab.resources.bedsheet_save
import dev.dimvlachos.lab.resources.bedsheet_where
import org.jetbrains.compose.resources.stringResource

private const val Below = 130f
private const val Peek = 90f
private const val FactHeight = 43f
private const val Heart =
    "M12 19.5S4.5 15 4.5 9.6A4.1 4.1 0 0 1 12 7.4a4.1 4.1 0 0 1 7.5 2.2C19.5 15 12 19.5 12 19.5z"

@Composable
internal fun RoomPage(
    room: BedsheetRoom,
    colors: BedsheetColors,
    fonts: RoomFonts,
    dark: Boolean,
    wide: Boolean,
    foot: Dp,
) {
    // The lines are told from the page's top, which is the stage's.
    var origin by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot().y },
    ) {
        val photo = (maxHeight.value * .4f).coerceIn(220f, 330f)
        val height = if (wide) 0f else photo
        val left = maxHeight.value - foot.value - height - 18f - Below - Peek
        val facts = (0 until 4).count { left > (it + 1) * FactHeight + 6f }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Photo(room, dark, Modifier.weight(1f).fillMaxHeight())
                Copy(room, colors, fonts, facts, origin, Modifier.weight(1f).padding(top = 40.dp))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Photo(room, dark, Modifier.fillMaxWidth().height(photo.dp))
                Copy(room, colors, fonts, facts, origin, Modifier.padding(top = 18.dp))
            }
        }
        SaveButton(
            room.saved,
            colors,
            Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp),
        ) {
            room.saved = it
        }
    }
}

@Composable
private fun Photo(room: BedsheetRoom, dark: Boolean, modifier: Modifier) {
    val label = stringResource(Res.string.bedsheet_photo)
    val picture = if (dark) room.night else room.day
    Box(modifier.semantics { contentDescription = label }) {
        if (picture != null) {
            Image(
                picture,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Line(
    room: BedsheetRoom,
    id: String,
    origin: Float,
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    var top by remember { mutableFloatStateOf(Float.NaN) }
    var laid: TextLayoutResult? by remember { mutableStateOf(null) }
    var density by remember { mutableFloatStateOf(1f) }
    fun report() {
        val result = laid ?: return
        if (top.isNaN()) return
        val from = top - origin
        room.lines.put(
            id,
            List(result.lineCount) {
                (from + result.getLineTop(it)) / density to
                    (from + result.getLineBottom(it)) / density
            },
        )
    }
    DisposableEffect(id) { onDispose { room.lines.remove(id) } }
    BasicText(
        text,
        modifier.onGloballyPositioned {
            top = it.positionInRoot().y
            report()
        },
        style = style,
        onTextLayout = {
            laid = it
            density = it.layoutInput.density.density
            report()
        },
    )
}

@Composable
private fun Copy(
    room: BedsheetRoom,
    colors: BedsheetColors,
    fonts: RoomFonts,
    facts: Int,
    origin: Float,
    modifier: Modifier,
) {
    fun sans(size: Int, line: Int, color: Color, weight: FontWeight = FontWeight.Medium) =
        TextStyle(
            color = color,
            fontSize = size.sp,
            lineHeight = line.sp,
            fontFamily = fonts.sans,
            fontWeight = weight,
        )
    Column(modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        Line(
            room,
            "title",
            origin,
            AnnotatedString(stringResource(Res.string.bedsheet_room)),
            TextStyle(
                color = colors.pageInk,
                fontSize = 27.sp,
                lineHeight = 34.sp,
                letterSpacing = (-.015f).em,
                fontFamily = fonts.serif,
            ),
            Modifier.semantics { heading() },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Line(
                room,
                "where",
                origin,
                AnnotatedString(stringResource(Res.string.bedsheet_where)),
                sans(14, 20, colors.pageMuted),
                Modifier.weight(1f),
            )
            val rating = stringResource(Res.string.bedsheet_rating)
            val from = stringResource(Res.string.bedsheet_rating_from)
            Line(
                room,
                "rating",
                origin,
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.pageInk, fontWeight = FontWeight.Bold)) {
                        append(rating)
                    }
                    append(" ")
                    append(from)
                },
                sans(14, 20, colors.pageMuted),
            )
        }
        Line(
            room,
            "about",
            origin,
            AnnotatedString(stringResource(Res.string.bedsheet_about)),
            sans(15, 22, colors.pageInk),
            Modifier.padding(top = 13.dp),
        )
        val rows =
            listOf(
                Res.string.bedsheet_bed to Res.string.bedsheet_bed_value,
                Res.string.bedsheet_breakfast to Res.string.bedsheet_breakfast_value,
                Res.string.bedsheet_check_in to Res.string.bedsheet_check_in_value,
                Res.string.bedsheet_parking to Res.string.bedsheet_parking_value,
            )
        if (facts > 0) Box(Modifier.padding(top = 15.dp).fillMaxWidth().rule(colors.rule))
        rows.take(facts).forEachIndexed { i, (name, value) ->
            Row(
                Modifier.fillMaxWidth().rule(colors.rule, foot = true).padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Line(
                    room,
                    "fact$i",
                    origin,
                    AnnotatedString(stringResource(name)),
                    sans(14, 20, colors.pageMuted),
                )
                BasicText(stringResource(value), style = sans(14, 20, colors.pageInk))
            }
        }
    }
}

private fun Modifier.rule(color: Color, foot: Boolean = false): Modifier =
    height(if (foot) Dp.Unspecified else 1.dp).drawBehind {
        val line = 1.dp.toPx()
        drawRect(
            color,
            topLeft = Offset(0f, if (foot) size.height - line else 0f),
            size = Size(size.width, line),
        )
    }

@Composable
private fun SaveButton(
    saved: Boolean,
    colors: BedsheetColors,
    modifier: Modifier,
    onChange: (Boolean) -> Unit,
) {
    val label = stringResource(Res.string.bedsheet_save)
    val heart = remember { PathParser().parsePathString(Heart).toPath() }
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .toggleable(
                value = saved,
                interactionSource = null,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onChange,
            )
            .semantics { contentDescription = label }
            .drawBehind {
                drawCircle(colors.chip, radius = 19.dp.toPx())
                if (focused) {
                    drawCircle(
                        colors.focusRing,
                        radius = 22.dp.toPx(),
                        style = Stroke(2.dp.toPx()),
                    )
                }
                translate(center.x - 10.dp.toPx(), center.y - 10.dp.toPx()) {
                    scale(20.dp.toPx() / 24f, pivot = Offset.Zero) {
                        if (saved) drawPath(heart, colors.pageInk)
                        drawPath(
                            heart,
                            colors.pageInk,
                            style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            },
    )
}
