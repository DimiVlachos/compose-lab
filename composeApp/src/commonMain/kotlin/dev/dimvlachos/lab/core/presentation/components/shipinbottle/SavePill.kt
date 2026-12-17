package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.ease
import dev.dimvlachos.lab.core.presentation.ui.ShipBottleColors

// Save offline in the top bar. Its fill, colours and icon (the arrow's chevron bending into a tick
// while the shaft and base shrink away) ride the article's return; its width eases to each label.
@Composable
internal fun SavePill(
    state: ShipBottleState,
    geometry: ShipBottleGeometry,
    text: ShipBottleText,
    colors: ShipBottleColors,
    reducedMotion: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    state.version
    val saved = state.saved
    val saving = state.goal > 0f
    val label = if (saved) text.offline else if (saving) text.saving else text.save
    val action = if (saved) text.savedAction else if (saving) text.savingAction else text.save
    val morph = {
        state.frame
        ease(geometry.chipAlpha(state.t))
    }
    val ink = {
        val f = morph()
        lerp(colors.accent, colors.paper, f)
    }
    Row(
        modifier
            .heightIn(min = 36.dp)
            .then(if (reducedMotion) Modifier else Modifier.animateContentSize(WidthEase))
            .drawBehind {
                val f = morph()
                val r = CornerRadius(size.height / 2f)
                if (f > 0f) drawRoundRect(colors.accent, cornerRadius = r, alpha = f)
                val w = 1.5.dp.toPx()
                drawRoundRect(
                    colors.accent,
                    Offset(w / 2f, w / 2f),
                    Size(size.width - w, size.height - w),
                    CornerRadius(size.height / 2f - w / 2f),
                    alpha = .45f + .55f * f,
                    style = Stroke(w),
                )
            }
            // A text pill: no ripple.
            .clickable(interactionSource = null, indication = null, role = Role.Button) { onTap() }
            .semantics {
                contentDescription = action
                stateDescription = label
                toggleableState = if (saved) ToggleableState.On else ToggleableState.Off
            }
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(15.dp)) {
            val f = morph()
            val c = ink()
            fun l(a: Float, b: Float) = a + (b - a) * f
            val stroke = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            scale(size.width / 24f, size.height / 24f, Offset.Zero) {
                val v =
                    Path().apply {
                        moveTo(l(7f, 5f), l(10.5f, 12.5f))
                        lineTo(l(12f, 9.5f), l(15.5f, 17f))
                        lineTo(l(17f, 19f), l(10.5f, 7.5f))
                    }
                drawPath(v, c, style = stroke)
                if (f < 1f) {
                    drawLine(
                        c,
                        Offset(12f, l(4f, 15f)),
                        Offset(12f, 15f),
                        2f,
                        StrokeCap.Round,
                        alpha = 1f - f,
                    )
                    drawLine(
                        c,
                        Offset(l(5f, 12f), 20f),
                        Offset(l(19f, 12f), 20f),
                        2f,
                        StrokeCap.Round,
                        alpha = 1f - f,
                    )
                }
            }
        }
        BasicText(
            label,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val WidthEase =
    tween<androidx.compose.ui.unit.IntSize>(420, easing = CubicBezierEasing(.4f, 0f, .2f, 1f))
