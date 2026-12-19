package dev.dimvlachos.lab.core.presentation.components.watermark

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkGeometry.Companion.smooth
import dev.dimvlachos.lab.core.presentation.ui.WatermarkColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.gelasio_bold
import dev.dimvlachos.lab.resources.gelasio_regular
import dev.dimvlachos.lab.resources.watermark_back
import dev.dimvlachos.lab.resources.watermark_closed_said
import dev.dimvlachos.lab.resources.watermark_composer
import dev.dimvlachos.lab.resources.watermark_hint
import dev.dimvlachos.lab.resources.watermark_in_1
import dev.dimvlachos.lab.resources.watermark_in_2
import dev.dimvlachos.lab.resources.watermark_in_3
import dev.dimvlachos.lab.resources.watermark_info
import dev.dimvlachos.lab.resources.watermark_info_said
import dev.dimvlachos.lab.resources.watermark_initials
import dev.dimvlachos.lab.resources.watermark_mark_delivered
import dev.dimvlachos.lab.resources.watermark_mark_read
import dev.dimvlachos.lab.resources.watermark_mark_sent
import dev.dimvlachos.lab.resources.watermark_message
import dev.dimvlachos.lab.resources.watermark_name
import dev.dimvlachos.lab.resources.watermark_read
import dev.dimvlachos.lab.resources.watermark_show
import dev.dimvlachos.lab.resources.watermark_status
import dev.dimvlachos.lab.resources.watermark_today
import dev.dimvlachos.lab.resources.watermark_today_at
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal val MessageStyle =
    TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        lineHeightStyle =
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
internal const val PadX = 13f
internal const val PadY = 9f
private val EaseInOut = CubicBezierEasing(.42f, 0f, .58f, 1f)

// Android honours only 200 dp of gesture exclusion per edge, kept from the bottom up, so a
// full-screen exclusion leaves the lifted sheet's own edges to system back.
private const val ExclusionBand = 200f

// Watch composes the demo afresh; the art made for the last run is taken over, so it never flashes.
private object KeptArt {
    var art: WatermarkArt? = null
}

@Composable
internal fun WatermarkMessage(
    state: WatermarkState,
    info: WatermarkInfo,
    colors: WatermarkColors,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = LocalDensity.current
    val message = stringResource(Res.string.watermark_message)
    val infoText =
        stringResource(
            Res.string.watermark_info,
            info.sent,
            info.delivered,
            info.readBy,
            info.readAt,
        )
    val infoSaid =
        stringResource(
            Res.string.watermark_info_said,
            info.sent,
            info.delivered,
            info.readBy,
            info.readAt,
        )
    val closedSaid = stringResource(Res.string.watermark_closed_said)
    val rows =
        listOf(
            stringResource(Res.string.watermark_mark_sent) to info.sent,
            stringResource(Res.string.watermark_mark_delivered) to info.delivered,
            stringResource(Res.string.watermark_mark_read, info.readBy.uppercase()) to info.readAt,
        )
    var said by remember { mutableStateOf("") }
    LaunchedEffect(state, sounds, haptics, infoSaid, closedSaid) {
        val listener: (WatermarkEvent) -> Unit = { event ->
            sounds.play(event)
            when (event) {
                WatermarkEvent.Pick -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                WatermarkEvent.Glow -> said = infoSaid
                WatermarkEvent.Closed -> said = closedSaid
                else -> Unit
            }
        }
        state.onEvent = listener
        try {
            awaitCancellation()
        } finally {
            if (state.onEvent === listener) state.onEvent = null
        }
    }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.busy) {
                    val seen = state.frame
                    snapshotFlow { state.frame }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    state.step(dt)
                }
            }
        }
    }
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.backEnabled,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = { state.backCompleted() },
    )
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect { state.backProgress(it) }
    }
    LaunchedEffect(state.hintCount) {
        if (!state.hint) return@LaunchedEffect
        delay(2200)
        state.hideHint()
    }

    val serif =
        FontFamily(
            Font(Res.font.gelasio_regular, FontWeight.Normal),
            Font(Res.font.gelasio_bold, FontWeight.Bold),
        )
    val fonts = remember(serif) { mapOf(WatermarkSerif to serif) }
    val resolver = LocalFontFamilyResolver.current
    val bakeMeasurer =
        remember(resolver, density) { TextMeasurer(resolver, density, LayoutDirection.Ltr, 0) }
    var art by remember { mutableStateOf(KeptArt.art) }
    var bubbleW by remember { mutableFloatStateOf(0f) }
    var bubbleH by remember { mutableFloatStateOf(0f) }
    var screenW by remember { mutableFloatStateOf(0f) }
    var screenH by remember { mutableFloatStateOf(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val spec =
        if (bubbleW > 0f && screenW > 0f) {
            val g = WatermarkGeometry().apply { layout(screenW, screenH, bubbleW, bubbleH, 0f, 0f) }
            WatermarkArtSpec(
                width = screenW,
                height = screenH,
                bubbleW = bubbleW,
                bubbleH = bubbleH,
                sheetH = g.sheetH,
                lift = g.lift,
                density = density.density,
                fontScale = density.fontScale,
                message = message,
                messageStyle = MessageStyle,
                rows = rows,
                padX = PadX,
                padY = PadY,
                out1 = WatermarkColors.Out1,
                out2 = WatermarkColors.Out2,
                outInk = WatermarkColors.OutInk,
                fonts = fonts,
            )
        } else null
    LaunchedEffect(spec?.key) {
        val s = spec ?: return@LaunchedEffect
        if (art?.spec?.key == s.key) return@LaunchedEffect
        // A touch before the art is ready keeps its gesture: the state runs on, and the sheet is
        // drawn once the art is in.
        val made = bakeWatermarkArt(s, bakeMeasurer, art)
        KeptArt.art = made
        art = made
    }

    val pose = remember { SheetPose() }
    Box(modifier.background(colors.background)) {
        Column(
            Modifier.fillMaxSize().onGloballyPositioned {
                origin = it.positionInRoot()
                screenW = it.size.width / density.density
                screenH = it.size.height / density.density
            },
        ) {
            Bar(colors)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val scroll = rememberScrollState()
                LaunchedEffect(scroll.maxValue, state.resets) { scroll.scrollTo(scroll.maxValue) }
                val most = maxWidth * .78f
                val tall = maxHeight
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scroll),
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .heightIn(min = tall)
                            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
                    ) {
                        Day(colors, Modifier.align(Alignment.CenterHorizontally))
                        Incoming(stringResource(Res.string.watermark_in_1), false, colors, most)
                        Incoming(stringResource(Res.string.watermark_in_2), true, colors, most)
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Bubble(
                                state,
                                message,
                                infoText,
                                Modifier.onGloballyPositioned {
                                    val d = density.density
                                    val at = it.positionInRoot()
                                    bubbleW = it.size.width / d
                                    bubbleH = it.size.height / d
                                    state.layout(
                                        screenW,
                                        screenH,
                                        bubbleW,
                                        bubbleH,
                                        (at.x - origin.x) / d,
                                        (at.y - origin.y) / d,
                                    )
                                },
                            )
                        }
                        Meta(state, info.readAt, colors, Modifier.align(Alignment.End))
                        Incoming(stringResource(Res.string.watermark_in_3), true, colors, most)
                    }
                }
            }
            Composer(colors)
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            state.frame
            val a = art ?: return@Canvas
            // Art baked for a size that has since changed is drawn until its rebake is in, so a
            // relayout with the sheet up never blanks it.
            if (state.t <= 0f) return@Canvas
            val d = density.density
            state.geometry.pose(state.t, state.rot, state.bob, pose)
            drawIntoCanvas { canvas ->
                val c = Canvas2D(canvas, size.width.toInt(), size.height.toInt())
                c.scale(d, d)
                drawWatermark(c, state, a, pose, colors.scrim, colors.window)
            }
        }
        if (state.veil) Veil(state, Modifier.fillMaxSize())
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                if (said.isNotEmpty()) contentDescription = said
            },
        )
    }
}

// Once the canvas has taken over its drawing, the bubble stays in place, see-through, so it keeps
// its focus and its slot can still be read.
@Composable
private fun Bubble(state: WatermarkState, message: String, info: String, modifier: Modifier) {
    val density = LocalDensity.current.density
    val show = stringResource(Res.string.watermark_show)
    BasicText(
        message,
        modifier
            .graphicsLayer {
                state.frame
                alpha = if (state.t > 0f) 0f else 1f
            }
            .background(
                Brush.verticalGradient(listOf(WatermarkColors.Out1, WatermarkColors.Out2)),
                RoundedCornerShape(19.dp, 19.dp, 6.dp, 19.dp),
            )
            .clearAndSetSemantics {
                contentDescription = "$message. $info"
                role = Role.Button
                onClick {
                    state.toggle()
                    true
                }
                customActions =
                    listOf(
                        CustomAccessibilityAction(show) {
                            state.show()
                            true
                        },
                    )
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.Enter,
                    Key.NumPadEnter,
                    Key.Spacebar -> {
                        state.toggle()
                        true
                    }
                    Key.Escape -> {
                        val up = state.target > 0f
                        if (up) state.hide()
                        up
                    }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(state) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val ox = state.geometry.slotX
                    val oy = state.geometry.slotY
                    fun x(o: Offset) = ox + o.x / density
                    fun y(o: Offset) = oy + o.y / density
                    state.pressStart(x(down.position), y(down.position))
                    var ended = false
                    try {
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) {
                                state.pressEnd()
                                ended = true
                                break
                            }
                            if (state.lifted) {
                                c.consume()
                                state.pressMove(x(c.position), y(c.position))
                                continue
                            }
                            // Lifting is by holding only: a move past the slop before the hold, or
                            // one the chat takes to scroll, lets the press go, lifting nothing.
                            if ((c.position - down.position).getDistance() > slop) break
                            val f = awaitPointerEvent(PointerEventPass.Final)
                            if (f.changes.any { it.id == down.id && it.isConsumed }) break
                        }
                    } finally {
                        if (!ended) state.pressCancel()
                    }
                }
            }
            .padding(horizontal = PadX.dp, vertical = PadY.dp),
        style = MessageStyle,
        color = { WatermarkColors.OutInk },
    )
}

@Composable
private fun Veil(state: WatermarkState, modifier: Modifier) {
    val density = LocalDensity.current.density
    val held = remember { SheetPose() }
    Box(
        modifier.pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                state.lowerStart(down.position.x / density, down.position.y / density)
                var ended = false
                try {
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        if (!c.pressed) {
                            state.lowerEnd()
                            ended = true
                            break
                        }
                        state.lowerMove(c.position.y / density)
                    }
                } finally {
                    if (!ended) state.lowerCancel()
                }
            }
        },
    ) {
        Box(
            Modifier.fillMaxWidth()
                .offset {
                    state.frame
                    state.geometry.pose(1f, 0f, 0f, held)
                    IntOffset(0, ((held.cy - ExclusionBand / 2) * density).roundToInt())
                }
                .height(ExclusionBand.dp)
                .keepSystemGesturesOff(),
        )
    }
}

@Composable
private fun Meta(
    state: WatermarkState,
    readAt: String,
    colors: WatermarkColors,
    modifier: Modifier,
) {
    val reduced = state.reducedMotion
    val hint by
        animateFloatAsState(
            if (state.hint) 1f else 0f,
            if (reduced) snap() else tween(350, easing = EaseInOut),
        )
    val read = stringResource(Res.string.watermark_read)
    val style = TextStyle(fontSize = 11.5.sp)
    Layout(
        content = {
            BasicText(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(read) }
                    append(" ")
                    append(readAt)
                },
                Modifier.graphicsLayer {
                    alpha = 1 - hint
                    translationY = 4 * density * hint
                },
                style = style,
                color = { colors.muted },
                maxLines = 1,
            )
            BasicText(
                stringResource(Res.string.watermark_hint),
                Modifier.graphicsLayer {
                    alpha = hint
                    translationY = -4 * density * (1 - hint)
                },
                style = style,
                color = { colors.muted },
                maxLines = 1,
                softWrap = false,
            )
        },
        modifier =
            modifier
                .graphicsLayer {
                    state.frame
                    alpha = 1 - smooth(0f, .3f, state.t)
                }
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 8.dp),
    ) { measurables, constraints ->
        val m = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val h = measurables[1].measure(Constraints())
        // The hint sits on the meta line, right-aligned with it, and is wider than it: it takes no
        // room of its own, so it never pushes the next message down.
        layout(m.width, m.height) {
            m.place(0, 0)
            h.place(m.width - h.width, 0)
        }
    }
}

@Composable
private fun Day(colors: WatermarkColors, modifier: Modifier) {
    val today = stringResource(Res.string.watermark_today)
    val at = stringResource(Res.string.watermark_today_at)
    BasicText(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(today) }
            append(" ")
            append(at)
        },
        modifier.padding(top = 4.dp, bottom = 10.dp),
        style = TextStyle(fontSize = 11.5.sp),
        color = { colors.muted },
        maxLines = 1,
    )
}

@Composable
private fun Incoming(
    text: String,
    last: Boolean,
    colors: WatermarkColors,
    most: androidx.compose.ui.unit.Dp,
) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Avatar(26.dp, 10.sp, Modifier.graphicsLayer { alpha = if (last) 1f else 0f })
        BasicText(
            text,
            Modifier.widthIn(max = most)
                .background(
                    colors.incoming,
                    RoundedCornerShape(19.dp, 19.dp, 19.dp, if (last) 6.dp else 19.dp),
                )
                .padding(horizontal = 13.dp, vertical = 8.dp),
            style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
            color = { colors.ink },
        )
    }
}

@Composable
private fun Avatar(
    size: androidx.compose.ui.unit.Dp,
    font: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier,
) {
    Box(
        modifier.size(size).background(WatermarkColors.Avatar, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            stringResource(Res.string.watermark_initials),
            style = TextStyle(fontSize = font, fontWeight = FontWeight.Bold),
            color = { WatermarkColors.AvatarInk },
        )
    }
}

private val VideoIcon =
    PathParser()
        .parsePathString(
            "M3 7.5A1.5 1.5 0 0 1 4.5 6h9A1.5 1.5 0 0 1 15 7.5v9a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 3 16.5zM15 10.5l5-3v9l-5-3",
        )
        .toPath()

private val PhoneIcon =
    PathParser()
        .parsePathString(
            "M5 4h3l2 5-2.5 1.5a11 11 0 0 0 6 6L15 14l5 2v3a1.5 1.5 0 0 1-1.6 1.5A16 16 0 0 1 3.5 5.6 1.5 1.5 0 0 1 5 4z",
        )
        .toPath()

@Composable
private fun Bar(colors: WatermarkColors) {
    val back = stringResource(Res.string.watermark_back)
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(
                    colors.line,
                    Offset(0f, size.height - w / 2),
                    Offset(size.width, size.height - w / 2),
                    w,
                )
            }
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            "‹",
            Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp).clearAndSetSemantics {
                contentDescription = back
            },
            style = TextStyle(fontSize = 30.sp, lineHeight = 30.sp),
            color = { WatermarkColors.Out1 },
        )
        Avatar(36.dp, 13.sp, Modifier)
        Column(Modifier.weight(1f)) {
            BasicText(
                stringResource(Res.string.watermark_name),
                Modifier.semantics { heading() },
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight(650)),
                color = { colors.ink },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                stringResource(Res.string.watermark_status),
                style = TextStyle(fontSize = 12.sp),
                color = { colors.muted },
                maxLines = 1,
            )
        }
        for (icon in listOf(VideoIcon, PhoneIcon)) {
            Canvas(Modifier.padding(start = 10.dp).size(23.dp).clearAndSetSemantics {}) {
                val s = size.width / 24f
                scale(s, s, pivot = Offset.Zero) {
                    drawPath(
                        icon,
                        WatermarkColors.Out1,
                        style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

@Composable
private fun Composer(colors: WatermarkColors) {
    Row(
        Modifier.fillMaxWidth()
            .background(colors.background)
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(colors.line, Offset(0f, w / 2), Offset(size.width, w / 2), w)
            }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
            .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(32.dp).background(colors.chip, CircleShape), Alignment.Center) {
            BasicText(
                "+",
                style = TextStyle(fontSize = 22.sp, lineHeight = 22.sp),
                color = { colors.muted },
            )
        }
        BasicText(
            stringResource(Res.string.watermark_composer),
            Modifier.weight(1f)
                .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            style = TextStyle(fontSize = 15.sp),
            color = { colors.muted },
            maxLines = 1,
        )
    }
}
