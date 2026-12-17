package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.presentation.ui.TreeRingScreenColors
import dev.dimvlachos.lab.core.presentation.ui.TreeRingWoodColors
import dev.dimvlachos.lab.core.presentation.ui.treeRingRgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal val TreeRingSounds = setOf(Sound.TreeRingTick, Sound.TreeRingSettle, Sound.TreeRingLand)

internal class TreeRingText(
    val contact: String,
    val initial: String,
    val active: String,
    val back: String,
    val calendar: String,
    val message: String,
    val hint: List<String>,
    val hintWide: List<String>,
    val monthName: List<String>,
    val monthStats: List<String>,
    val monthStatsHere: List<String>,
    val ringButton: List<String>,
    val previewWho: List<String>,
    val opened: List<String>,
    val jumped: List<String>,
)

internal class TreeRingPlaces {
    var calendar = Offset.Zero
    var back = Offset.Zero
}

private class Glyph(val ch: String, val x: Float, val dy: Float)

private class Bubble(
    val message: ChatMessage,
    val month: Int,
    val gap: Float,
    val w: Float,
    val h: Float,
    val text: TextLayoutResult,
    val glyphs: List<Glyph>,
)

private sealed interface Row {
    class Pill(val month: Int, val first: Boolean) : Row

    class Message(val bubble: Bubble) : Row
}

private val Ease = CubicBezierEasing(.4f, 0f, .2f, 1f)
// Android honours only 200 dp of gesture exclusion per edge, kept from the bottom up, so a
// full-screen exclusion leaves the slice's own edge rows to system back.
private const val ExclusionBand = 200f
private const val Pad = 12f
private const val BubbleRadius = 18f
private const val TailRadius = 6f
private const val PhotoW = 172f
private const val PictureH = 108f
private const val PillTop = 16f
private const val ListTop = 6f
private const val ListBottom = 12f
private const val PillBottom = 6f
private const val PillH = 21f
private const val Gap = 3f
private const val SideGap = 6f
private const val BesidePad = 8f

private val BubbleStyle =
    TextStyle(
        fontSize = 15.sp,
        lineHeight = 19.5.sp,
        lineHeightStyle =
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
private val CaptionStyle =
    TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 16.25.sp,
        lineHeightStyle =
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

private fun monthIndex(months: List<MonthRing>, m: ChatMessage) = months.indexOfFirst {
    it.year == m.year && it.month == m.month
}

@Composable
internal fun TreeRingChat(
    state: TreeRingState,
    messages: List<ChatMessage>,
    text: TreeRingText,
    colors: TreeRingScreenColors,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
    places: TreeRingPlaces = remember { TreeRingPlaces() },
    onTouch: () -> Unit = {},
) {
    val density = LocalDensity.current
    val den = density.density
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var stageW by remember { mutableFloatStateOf(0f) }
    var stageH by remember { mutableFloatStateOf(0f) }
    var barH by remember { mutableFloatStateOf(0f) }
    var composerH by remember { mutableFloatStateOf(0f) }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun relayout() {
        if (stageW > 0f && stageH > 0f && barH > 0f && composerH > 0f) {
            state.layout(stageW, stageH, barH, stageH - barH - composerH)
        }
    }

    val chatW = if (stageW > 0f && stageH > 0f) chatColumnWidth(stageW, stageH) else stageW
    val rows =
        remember(messages, state.months, chatW, density.density, density.fontScale, measurer) {
            if (chatW <= 0f) emptyList() else rows(messages, state.months, chatW, measurer, density)
        }
    val bubbles =
        remember(rows) {
            rows.filterIsInstance<Row.Message>().associate { it.bubble.message.id to it.bubble }
        }
    val glyphs = remember(rows) { glyphLayouts(rows, measurer, density) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = Int.MAX_VALUE / 2)

    val currentRows by rememberUpdatedState(rows)
    SideEffect {
        state.topMonth = { topMonth(listState, currentRows, state.count) }
        state.bubbles = { visibleBubbles(listState, currentRows, chatW, barH, den) }
        state.landing = { m -> landingBubbles(listState, currentRows, m, chatW, barH, den) }
    }

    LaunchedEffect(state.scroll) {
        val req = state.scroll ?: return@LaunchedEffect
        val rows = snapshotFlow { currentRows }.first { it.isNotEmpty() }
        val (index, offset) = scrollTarget(rows, req.month, den)
        if (req.glide) {
            val heights = rowHeights(rows, den)
            val from =
                heights.sumUntil(listState.firstVisibleItemIndex) +
                    listState.firstVisibleItemScrollOffset
            val to = glideEnd(heights, index, offset, listState.layoutInfo.viewportSize.height, den)
            listState.animateScrollBy(
                (to - from).toFloat(),
                tween((TreeRingState.GlideSeconds * 1000).roundToInt(), easing = Ease),
            )
        }
        listState.scrollToItem(index, offset)
        withFrameNanos {}
        withFrameNanos {}
        state.scrolled(req)
    }

    // A resize or a turn mid-curl: the bubbles curl from where they sit once the list has laid
    // out its new rows.
    LaunchedEffect(rows, state.slice) {
        if (state.flock.isEmpty()) return@LaunchedEffect
        withFrameNanos {}
        withFrameNanos {}
        state.recapture()
    }

    val dark = colors.dark
    LaunchedEffect(state.slice, den, dark) {
        val slice = state.slice ?: return@LaunchedEffect
        val kept = state.wood
        if (kept != null && kept.r == slice.r && kept.density == den && kept.dark == dark)
            return@LaunchedEffect
        state.wood =
            withContext(Dispatchers.Default) { buildTreeRingWood(slice, state.months, den, dark) }
    }

    val announcer = remember { Announcer() }
    LaunchedEffect(state, sounds, text) {
        val listener: (TreeRingEvent) -> Unit = { event ->
            when (event) {
                is TreeRingEvent.Opened -> {
                    sounds.play(Sound.TreeRingSettle)
                    if (event.month >= 0) announcer.say(text.opened[event.month])
                }
                is TreeRingEvent.Picked -> {
                    if (event.tick > 0f) {
                        sounds.play(Sound.TreeRingTick, event.tick.coerceIn(.5f, 1.6f) / 1.6f)
                    }
                    announcer.say(text.monthName[event.month])
                }
                is TreeRingEvent.Jumped -> {
                    sounds.play(Sound.TreeRingLand)
                    announcer.say(text.jumped[event.month])
                }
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
                if (state.settled) {
                    val seen = Triple(state.frame, state.phase, state.p)
                    snapshotFlow { Triple(state.frame, state.phase, state.p) }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the slice.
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
        isBackEnabled = state.open,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = {
            onTouch()
            state.backCompleted()
        },
    )
    val touched by rememberUpdatedState(onTouch)
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect {
                touched()
                state.backProgress(it)
            }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(state.phase) {
        if (state.phase == TreeRingPhase.Slice) runCatching { focus.requestFocus() }
    }

    Box(
        modifier
            .background(colors.background)
            .onPlaced { root = it }
            .onSizeChanged {
                stageW = it.width / den
                stageH = it.height / den
                relayout()
            }
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || state.phase != TreeRingPhase.Slice)
                    return@onKeyEvent false
                val step =
                    when (e.key) {
                        Key.DirectionUp,
                        Key.DirectionRight -> 1
                        Key.DirectionDown,
                        Key.DirectionLeft -> -1
                        else -> 0
                    }
                when {
                    step != 0 -> {
                        onTouch()
                        state.key(step)
                        true
                    }
                    e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                        onTouch()
                        state.enterKey()
                        true
                    }
                    e.key == Key.Escape -> {
                        onTouch()
                        state.escape()
                        true
                    }
                    else -> false
                }
            },
    ) {
        Chat(
            state,
            rows,
            listState,
            text.monthName,
            colors,
            Modifier.fillMaxHeight().width(chatW.dp).padding(top = barH.dp, bottom = composerH.dp),
        )
        HitLayer(state, if (state.wide) 0f else barH, onTouch)
        // On a wide stage the slice lies over the bars, but the bars' buttons still take taps.
        Box(Modifier.fillMaxSize().zIndex(if (state.wide) 1f else 0f)) {
            if (state.wide) BarDim(state, colors, { barH }, { composerH })
            Canvas(Modifier.fillMaxSize()) {
                state.frame
                scale(den, den, Offset.Zero) {
                    drawCurl(state, bubbles, colors, measurer, glyphs, den)
                }
            }
            SliceUi(state, text, colors, messages)
            Label(state, text, colors)
            MonthButtons(state, text)
        }
        Column(Modifier.fillMaxSize()) {
            TopBar(
                state,
                text,
                colors,
                Modifier.onSizeChanged {
                    barH = it.height / den
                    relayout()
                },
                onBack = {
                    onTouch()
                    state.backButton()
                },
                onCalendar = {
                    onTouch()
                    state.calendar()
                },
                placeBack = { c ->
                    root?.let { places.back = it.localPositionOf(c, centre(c)) / den }
                },
                placeCalendar = { c ->
                    root?.let { places.calendar = it.localPositionOf(c, centre(c)) / den }
                },
            )
            Spacer(Modifier.weight(1f))
            Composer(
                text,
                colors,
                Modifier.onSizeChanged {
                    composerH = it.height / den
                    relayout()
                },
            )
        }
        LiveRegion(announcer)
    }
}

private class Announcer {
    var said by mutableStateOf("")
    var pending = ""
    var sayings by mutableIntStateOf(0)

    fun say(s: String) {
        pending = s
        sayings++
    }
}

@Composable
private fun LiveRegion(announcer: Announcer) {
    LaunchedEffect(announcer) {
        snapshotFlow { announcer.sayings }
            .collectLatest {
                if (it == 0) return@collectLatest
                announcer.said = ""
                delay(30)
                announcer.said = announcer.pending
            }
    }
    BasicText(
        announcer.said,
        Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = TextStyle(color = Color.Transparent),
    )
}

private fun centre(c: LayoutCoordinates) = Offset(c.size.width / 2f, c.size.height / 2f)

private fun rows(
    messages: List<ChatMessage>,
    months: List<MonthRing>,
    chatW: Float,
    measurer: TextMeasurer,
    density: Density,
): List<Row> {
    val den = density.density
    val maxText = ((chatW - 2 * Pad) * .76f - 2 * Pad).coerceAtLeast(40f)
    val out = mutableListOf<Row>()
    var lastMonth = -1
    var lastMe: Boolean? = null
    for (msg in messages) {
        val m = monthIndex(months, msg)
        if (m != lastMonth) {
            out += Row.Pill(m, first = out.isEmpty())
            lastMonth = m
            lastMe = null
        }
        val gap = Gap + if (lastMe != null && lastMe != msg.fromMe) SideGap else 0f
        lastMe = msg.fromMe
        val photo = msg.photo
        val bubble =
            if (photo != null) {
                val cap =
                    measurer.measure(
                        msg.text,
                        CaptionStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints(maxWidth = ((PhotoW - 24f) * den).roundToInt()),
                        density = density,
                    )
                Bubble(
                    msg,
                    m,
                    gap,
                    PhotoW,
                    4f + PictureH + 5f + cap.size.height / den + 3f + 4f,
                    cap,
                    emptyList(),
                )
            } else {
                val layout =
                    measurer.measure(
                        msg.text,
                        BubbleStyle,
                        constraints = Constraints(maxWidth = (maxText * den).roundToInt()),
                        density = density,
                    )
                var widest = 0f
                for (l in 0 until layout.lineCount) widest = max(widest, layout.getLineRight(l))
                val w = kotlin.math.ceil(widest / den) + 2 * Pad
                val h = layout.size.height / den + 16f
                val glyphs = buildList {
                    for (i in msg.text.indices) {
                        val ch = msg.text[i]
                        if (ch.isWhitespace()) continue
                        val box = layout.getBoundingBox(i)
                        if (box.width <= 0f) continue
                        add(
                            Glyph(
                                ch.toString(),
                                Pad + box.center.x / den,
                                8f + box.center.y / den - h / 2,
                            ),
                        )
                    }
                }
                Bubble(msg, m, gap, w, h, layout, glyphs)
            }
        out += Row.Message(bubble)
    }
    return out
}

private fun glyphLayouts(
    rows: List<Row>,
    measurer: TextMeasurer,
    density: Density,
): Map<String, TextLayoutResult> =
    rows
        .asSequence()
        .filterIsInstance<Row.Message>()
        .flatMap { row -> row.bubble.glyphs.asSequence().map { it.ch } }
        .distinct()
        .associateWith { measurer.measure(it, BubbleStyle, density = density) }

private fun topMonth(list: LazyListState, rows: List<Row>, count: Int): Int {
    if (rows.isEmpty() || !list.canScrollForward) return count - 1
    val info = list.layoutInfo
    val top =
        info.visibleItemsInfo.firstOrNull { it.offset + it.size > info.viewportStartOffset + 10 }
    return when (val row = top?.let { rows.getOrNull(it.index) }) {
        is Row.Pill -> row.month
        is Row.Message -> row.bubble.month
        null -> count - 1
    }
}

private fun scrollTarget(rows: List<Row>, month: Int, den: Float): Pair<Int, Int> {
    if (month < 0) return rows.lastIndex to 0
    val index = rows.indexOfFirst { it is Row.Pill && it.month == month }
    // The pill sits 4 dp under the chat's top, as the prototype's scrollTop does.
    val pillTop =
        if ((rows.getOrNull(index) as? Row.Pill)?.first == true) PillTop else Gap + PillTop
    return index to ((ListTop + pillTop - 4) * den).roundToInt()
}

private fun rowHeight(row: Row): Float =
    when (row) {
        is Row.Pill -> (if (row.first) PillTop else Gap + PillTop) + PillH + PillBottom
        is Row.Message -> row.bubble.gap + row.bubble.h
    }

private fun rowHeights(rows: List<Row>, den: Float) =
    IntArray(rows.size) {
        (rowHeight(rows[it]) * den).roundToInt()
    }

private fun IntArray.sumUntil(index: Int): Int {
    var sum = 0
    for (i in 0 until index.coerceAtMost(size)) sum += this[i]
    return sum
}

// Clamped at the list's end as scrollToItem clamps it, so the bubbles curl to where it rests.
private fun glideEnd(heights: IntArray, index: Int, offset: Int, viewport: Int, den: Float): Int {
    val content = (ListTop * den).roundToInt() + heights.sum() + (ListBottom * den).roundToInt()
    return (heights.sumUntil(index) + offset).coerceIn(0, max(0, content - viewport))
}

private fun landingBubbles(
    list: LazyListState,
    rows: List<Row>,
    month: Int,
    chatW: Float,
    chatTop: Float,
    den: Float,
): List<BubbleBox> {
    if (rows.isEmpty()) return emptyList()
    val viewport = list.layoutInfo.viewportSize.height
    val heights = rowHeights(rows, den)
    val (index, offset) = scrollTarget(rows, month, den)
    var y = (ListTop * den).roundToInt() - glideEnd(heights, index, offset, viewport, den)
    val out = mutableListOf<BubbleBox>()
    for ((i, row) in rows.withIndex()) {
        if (y > viewport) break
        if (row is Row.Message && y + heights[i] >= 0) {
            val b = row.bubble
            val x = if (b.message.fromMe) chatW - Pad - b.w else Pad
            out += BubbleBox(b.message.id, b.month, x, chatTop + y / den + b.gap, b.w, b.h)
        }
        y += heights[i]
    }
    return out
}

private fun visibleBubbles(
    list: LazyListState,
    rows: List<Row>,
    chatW: Float,
    chatTop: Float,
    den: Float,
): List<BubbleBox> {
    val info = list.layoutInfo
    return info.visibleItemsInfo.mapNotNull { item ->
        val b = (rows.getOrNull(item.index) as? Row.Message)?.bubble ?: return@mapNotNull null
        val y = chatTop + (item.offset - info.viewportStartOffset) / den + b.gap
        val x = if (b.message.fromMe) chatW - Pad - b.w else Pad
        BubbleBox(b.message.id, b.month, x, y, b.w, b.h)
    }
}

@Composable
private fun Chat(
    state: TreeRingState,
    rows: List<Row>,
    listState: LazyListState,
    monthNames: List<String>,
    colors: TreeRingScreenColors,
    modifier: Modifier,
) {
    LazyColumn(
        modifier.graphicsLayer { alpha = state.chatAlpha() },
        state = listState,
        contentPadding = PaddingValues(top = ListTop.dp, bottom = ListBottom.dp),
    ) {
        items(
            rows,
            key = {
                when (it) {
                    is Row.Pill -> "m${it.month}"
                    is Row.Message -> it.bubble.message.id
                }
            },
            contentType = { if (it is Row.Pill) 0 else 1 },
        ) { row ->
            when (row) {
                is Row.Pill -> Pill(state, row, monthNames.getOrNull(row.month).orEmpty(), colors)
                is Row.Message -> MessageRow(state, row.bubble, colors)
            }
        }
    }
}

@Composable
private fun Pill(state: TreeRingState, row: Row.Pill, name: String, colors: TreeRingScreenColors) {
    val top = if (row.first) PillTop else Gap + PillTop
    Box(Modifier.fillMaxWidth().height((top + PillH + PillBottom).dp)) {
        PillLabel(
            state,
            row.month,
            name,
            colors,
            Modifier.align(Alignment.TopCenter).padding(top = top.dp),
        )
    }
}

@Composable
private fun PillLabel(
    state: TreeRingState,
    month: Int,
    name: String,
    colors: TreeRingScreenColors,
    modifier: Modifier,
) {
    BasicText(
        name,
        modifier
            .drawBehind {
                state.frame
                val g = state.glow(month)
                if (g > 0f) {
                    drawRoundRect(
                        colors.pillGlow.copy(alpha = colors.pillGlow.alpha * g),
                        cornerRadius = CornerRadius(10.dp.toPx()),
                    )
                }
            }
            .padding(horizontal = 11.dp, vertical = 3.dp),
        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 15.sp),
        color = { lerp(colors.muted, colors.pillGlowInk, state.glow(month).also { state.frame }) },
    )
}

@Composable
private fun MessageRow(state: TreeRingState, b: Bubble, colors: TreeRingScreenColors) {
    Box(
        Modifier.fillMaxWidth()
            .height((b.gap + b.h).dp)
            .semantics { contentDescription = b.message.text }
            .drawBehind {
                if (!state.inChat(b.message.id)) return@drawBehind
                val den = density
                val x = if (b.message.fromMe) size.width / den - Pad - b.w else Pad
                scale(den, den, Offset.Zero) { drawBubble(b, x, b.gap, colors, den, 1f) }
            },
    )
}

private fun DrawScope.drawBubble(
    b: Bubble,
    x: Float,
    y: Float,
    colors: TreeRingScreenColors,
    den: Float,
    alpha: Float,
) {
    val me = b.message.fromMe
    val photo = b.message.photo
    if (photo != null) {
        drawPhotoCard(x, y, b, photo, colors, den, alpha)
        return
    }
    drawPath(bubbleShape(x, y, b.w, b.h, me), if (me) colors.me else colors.them, alpha = alpha)
    drawLayout(b.text, x + Pad, y + 8f, if (me) colors.meInk else colors.ink, den, alpha)
}

private fun bubbleShape(x: Float, y: Float, w: Float, h: Float, me: Boolean): Path {
    val r = CornerRadius(min(BubbleRadius, h / 2))
    val tail = CornerRadius(TailRadius)
    return Path().apply {
        addRoundRect(
            RoundRect(
                Rect(x, y, x + w, y + h),
                topLeft = r,
                topRight = r,
                bottomRight = if (me) tail else r,
                bottomLeft = if (me) r else tail,
            ),
        )
    }
}

private fun DrawScope.drawLayout(
    layout: TextLayoutResult,
    x: Float,
    y: Float,
    color: Color,
    den: Float,
    alpha: Float,
) {
    withTransform(
        {
            translate(x, y)
            scale(1 / den, 1 / den, Offset.Zero)
        },
    ) {
        drawText(layout, color = color, alpha = alpha)
    }
}

// The list and the curl draw a photo through this one function, so the handover can't show.
private fun DrawScope.drawPhotoCard(
    x: Float,
    y: Float,
    b: Bubble,
    photo: PhotoCard,
    colors: TreeRingScreenColors,
    den: Float,
    alpha: Float,
) {
    val me = b.message.fromMe
    drawPath(bubbleShape(x, y, b.w, b.h, me), if (me) colors.me else colors.them, alpha = alpha)
    val px = x + 4f
    val py = y + 4f
    val pw = b.w - 8f
    val pic =
        Path().apply {
            addRoundRect(RoundRect(Rect(px, py, px + pw, py + PictureH), CornerRadius(14f)))
        }
    drawPath(
        pic,
        cssLinear(165f, px, py, pw, PictureH, listOf(0f to photo.sky[0], 1f to photo.sky[1])),
        alpha = alpha,
    )
    val clear = colors.photoShade.copy(alpha = 0f)
    drawPath(
        pic,
        cssLinear(
            176f,
            px,
            py,
            pw,
            PictureH,
            listOf(.58f to clear, .59f to colors.photoShade, 1f to colors.photoShade),
        ),
        alpha = alpha,
    )
    val sx = px + pw * photo.sunX
    val sy = py + PictureH * photo.sunY
    val far =
        hypot(
            max(pw * photo.sunX, pw * (1 - photo.sunX)),
            max(PictureH * photo.sunY, PictureH * (1 - photo.sunY)),
        )
    drawPath(
        pic,
        Brush.radialGradient(
            .875f to colors.sun,
            1f to colors.sun.copy(alpha = 0f),
            center = Offset(sx, sy),
            radius = far * .08f,
        ),
        alpha = alpha,
    )
    drawLayout(
        b.text,
        x + 4f + 8f,
        py + PictureH + 5f,
        if (me) colors.meInk else colors.ink,
        den,
        alpha * .85f,
    )
}

private fun cssLinear(
    deg: Float,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    stops: List<Pair<Float, Color>>,
): Brush {
    val a = deg * PI.toFloat() / 180f
    val len = abs(w * sin(a)) + abs(h * cos(a))
    val gx = sin(a) * len / 2
    val gy = -cos(a) * len / 2
    val mx = x + w / 2
    val my = y + h / 2
    return Brush.linearGradient(
        *stops.toTypedArray(),
        start = Offset(mx - gx, my - gy),
        end = Offset(mx + gx, my + gy),
    )
}

private fun woodOf(state: TreeRingState, m: Int, dark: Boolean): Color {
    val t = state.months[m].tint
    val early = treeRingRgb(TreeRingWoodColors.Early)
    val late = treeRingRgb(TreeRingWoodColors.Late)
    val c = lerp(lerp(early, t, .085f), late, .32f)
    return if (dark) Color(c.red * .82f, c.green * .82f, c.blue * .82f) else c
}

private fun Path.poly(cx: Float, cy: Float, rad: Float) {
    val n = 144
    for (k in 0..n) {
        val th = k.toFloat() / n * TAU
        val r = rad * warp(th)
        val x = cx + cos(th) * r
        val y = cy + sin(th) * r
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.drawCurl(
    state: TreeRingState,
    bubbles: Map<Int, Bubble>,
    colors: TreeRingScreenColors,
    measurer: TextMeasurer,
    glyphs: Map<String, TextLayoutResult>,
    den: Float,
) {
    val p = state.p
    val slice = state.slice ?: return
    val wood = state.wood
    val g = state.growth()
    val sa = state.sliceAlpha()
    if (p > 0f && wood != null && g > 0f && sa > 0f) {
        val cx = slice.cx
        val cy = slice.cy
        val r = slice.r
        val rg = lerp(slice.edges[0] * .6f, r + 1, g)
        val k = state.sliceScale()
        scale(k, k, Offset(cx, cy)) {
            val shk = rg / r * (r / wood.r)
            val shw = wood.shadowSize / den * shk
            drawBitmap(wood.shadow, cx - shw / 2, cy - shw / 2 + 10 * g, shw / wood.shadowSize, sa)
            val ws = wood.size / den * (r / wood.r)
            val sheen =
                Brush.radialGradient(
                    0f to colors.sheen,
                    .55f to colors.sheen.copy(alpha = .04f),
                    1f to colors.sheen.copy(alpha = 0f),
                    center = Offset(state.sheenX, state.sheenY),
                    radius = r * 1.15f,
                )
            if (g < 1f) {
                // Only while it grows is the slice clipped to its living edge.
                val edge = Path().apply { poly(cx, cy, rg) }
                clipPath(edge) {
                    drawBitmap(wood.wood, cx - ws / 2, cy - ws / 2, ws / wood.size, sa)
                    drawRect(sheen, Offset(cx - r, cy - r), Size(2 * r, 2 * r), alpha = sa)
                }
                drawPath(
                    edge,
                    colors.cambium,
                    alpha = .7f * (1 - smooth(.85f, 1f, g)) * sa,
                    style = Stroke(1.6f),
                )
            } else {
                drawBitmap(wood.wood, cx - ws / 2, cy - ws / 2, ws / wood.size, sa)
                drawPath(Path().apply { poly(cx, cy, rg) }, sheen, alpha = sa)
            }
            val ua = smooth(.84f, 1f, p) * sa
            if (ua > 0f) {
                drawMarks(state, slice, colors, measurer, den, ua)
                if (state.sel >= 0) drawSelection(state, slice, colors, ua)
            }
        }
    }
    for (f in state.flock) {
        val b = bubbles[f.id] ?: continue
        drawFlyer(state, slice, f, b, colors, glyphs, den)
    }
}

private fun DrawScope.drawBitmap(
    image: androidx.compose.ui.graphics.ImageBitmap,
    x: Float,
    y: Float,
    k: Float,
    alpha: Float,
) {
    withTransform(
        {
            translate(x, y)
            scale(k, k, Offset.Zero)
        },
    ) {
        drawImage(image, alpha = alpha)
    }
}

private fun DrawScope.drawMarks(
    state: TreeRingState,
    slice: SliceGeometry,
    colors: TreeRingScreenColors,
    measurer: TextMeasurer,
    den: Float,
    alpha: Float,
) {
    val th = 2.62f
    val cs = cos(th)
    val sn = sin(th)
    val e = slice.edges
    val style = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = colors.pen)
    for (b in 12..state.count step 12) {
        val r = e[b] * warp(th)
        drawLine(
            colors.pen,
            Offset(slice.cx + cs * r - sn * 4, slice.cy + sn * r + cs * 4),
            Offset(slice.cx + cs * r + sn * 4, slice.cy + sn * r - cs * 4),
            strokeWidth = .8f,
            alpha = alpha,
        )
        val a = b - 12
        val rm = (e[a] + e[b]) / 2 * warp(th)
        val label = measurer.measure(state.months[a].year.toString(), style, density = this)
        withTransform(
            {
                translate(slice.cx + cs * rm, slice.cy + sn * rm)
                rotateRad(th - PI.toFloat(), Offset.Zero)
                scale(1 / den, 1 / den, Offset.Zero)
            },
        ) {
            drawText(
                label,
                topLeft = Offset(-label.size.width / 2f, -5.5f * den - label.size.height / 2f),
                alpha = alpha,
            )
        }
    }
}

private fun DrawScope.drawSelection(
    state: TreeRingState,
    slice: SliceGeometry,
    colors: TreeRingScreenColors,
    alpha: Float,
) {
    val r1 = state.labelR + state.labelT / 2
    val r0 = max(.1f, state.labelR - state.labelT / 2)
    val band =
        Path().apply {
            fillType = PathFillType.EvenOdd
            poly(slice.cx, slice.cy, r1)
            poly(slice.cx, slice.cy, r0)
        }
    drawPath(band, colors.selFill, alpha = alpha)
    drawPath(
        Path().apply { poly(slice.cx, slice.cy, r1) },
        colors.selLine,
        alpha = alpha,
        style = Stroke(1f),
    )
    if (r0 > 2f)
        drawPath(
            Path().apply { poly(slice.cx, slice.cy, r0) },
            colors.selLine,
            alpha = alpha,
            style = Stroke(1f),
        )
}

private fun DrawScope.drawFlyer(
    state: TreeRingState,
    slice: SliceGeometry,
    f: Flyer,
    b: Bubble,
    colors: TreeRingScreenColors,
    glyphs: Map<String, TextLayoutResult>,
    den: Float,
) {
    val c = f.path
    val q = state.bubbleProgress(f)
    val e = easeIO(q)
    val al = 1 - smooth(.82f, 1f, q)
    if (al <= .01f) return
    if (e == 0f) {
        drawBubble(b, c.x, c.y, colors, den, al)
        return
    }
    val me = b.message.fromMe
    val photo = b.message.photo
    val ins = if (photo != null) 1.2f * (1 - smooth(0f, .38f, e)) else 0f
    val thick = lerp(c.h, c.t2, e) - 2 * ins
    val rc = min(lerp(c.end, c.t2 / 2, e), thick / 2)
    val hw = max(0f, thick / 2 - rc)
    val pts = centreline(c, slice, e)
    val n = pts.size - 1
    fun nrm(k: Int): Offset {
        val a = pts[max(0, k - 1)]
        val z = pts[min(n, k + 1)]
        val dx = z.x - a.x
        val dy = z.y - a.y
        val l = hypot(dx, dy).takeIf { it > 0f } ?: 1f
        return Offset(-dy / l, dx / l)
    }
    val toWood = smooth(.2f, .85f, q)
    val wood = woodOf(state, f.path.month, colors.dark)
    val col =
        lerp(if (photo != null) photo.sky[1] else if (me) colors.me else colors.them, wood, toWood)
    val brush =
        if (photo != null) {
            val mid = pts[n shr 1]
            val nm = nrm(n shr 1)
            Brush.linearGradient(
                0f to lerp(photo.sky[0], wood, toWood),
                1f to col,
                start = mid - nm * (thick / 2),
                end = mid + nm * (thick / 2),
            )
        } else SolidColor(col)
    val body =
        Path().apply {
            for (k in 0..n) {
                val o = pts[k] + nrm(k) * hw
                if (k == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
            }
            for (k in n downTo 0) {
                val o = pts[k] - nrm(k) * hw
                lineTo(o.x, o.y)
            }
            close()
        }
    drawPath(body, brush, alpha = al)
    if (rc > .2f)
        drawPath(
            body,
            brush,
            alpha = al,
            style = Stroke(rc * 2, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
    // The chat's tail corner is a 6 dp radius: it starts square-ish and rounds off as the bubble
    // lifts.
    val sq = rc * (1 - smooth(0f, .3f, e))
    if (sq > .3f) {
        val ke = if (me) n else 0
        val a0 = pts[max(0, ke - 1)]
        val a1 = pts[min(n, ke + 1)]
        val ta = atan2(a1.y - a0.y, a1.x - a0.x)
        val t = Offset(cos(ta), sin(ta))
        val nm = nrm(ke)
        val sg = if (me) 1f else -1f
        val corner = pts[ke] + t * (sg * rc) + nm * (thick / 2)
        val rr = CornerRadius(min(TailRadius, sq))
        val tail =
            Path().apply {
                addRoundRect(
                    if (me) RoundRect(Rect(-sq, -sq, 0f, 0f), bottomRight = rr)
                    else RoundRect(Rect(0f, -sq, sq, 0f), bottomLeft = rr),
                )
            }
        withTransform(
            {
                translate(corner.x, corner.y)
                rotateRad(ta, Offset.Zero)
            },
        ) {
            drawPath(tail, brush, alpha = al)
        }
    }
    val ca = if (photo != null) al * (1 - smooth(0f, .38f, e)) else 0f
    if (photo != null && ca > .01f) {
        val k = n shr 1
        val a0 = pts[k - 1]
        val a1 = pts[k + 1]
        val ta = atan2(a1.y - a0.y, a1.x - a0.x)
        var len = 0f
        for (i in 1..n) len += (pts[i] - pts[i - 1]).getDistance()
        val l = max(1f, c.w - 2 * c.end)
        val sx = (len + 2 * rc) / (l + 2 * c.end)
        val sy = thick / c.h
        withTransform(
            {
                translate(pts[k].x, pts[k].y)
                rotateRad(ta, Offset.Zero)
                scale(sx, sy, Offset.Zero)
            },
        ) {
            drawPhotoCard(-c.w / 2, -c.h / 2, b, photo, colors, den, ca)
        }
    }
    val ta = al * (1 - smooth(.35f, .75f, q))
    if (b.glyphs.isNotEmpty() && ta > .02f) {
        val sc = thick / c.h
        val fs = max(.3f, sc)
        val ink = if (me) colors.meInk else colors.ink
        for (gl in b.glyphs) {
            val at = glyphPlace(c, slice, e, c.x + gl.x, gl.dy, sc)
            val layout = glyphs[gl.ch] ?: continue
            val box = layout.getBoundingBox(0)
            withTransform(
                {
                    translate(at.x, at.y)
                    rotateRad(at.angle, Offset.Zero)
                    scale(fs / den, fs / den, Offset.Zero)
                },
            ) {
                drawText(layout, color = ink, topLeft = -box.center, alpha = ta)
            }
        }
    }
}

@Composable
private fun BarDim(
    state: TreeRingState,
    colors: TreeRingScreenColors,
    barH: () -> Float,
    composerH: () -> Float,
) {
    Canvas(Modifier.fillMaxSize()) {
        val k = state.barDim()
        if (k <= 0f) return@Canvas
        val dim = colors.barDim.copy(alpha = colors.barDim.alpha * k)
        drawRect(dim, size = Size(size.width, barH() * density))
        val composerTop = size.height - composerH() * density
        drawRect(dim, Offset(0f, composerTop), Size(size.width, size.height - composerTop))
    }
}

@Composable
private fun SliceUi(
    state: TreeRingState,
    text: TreeRingText,
    colors: TreeRingScreenColors,
    messages: List<ChatMessage>,
) {
    val firsts =
        remember(messages, state.months) {
            List(state.count) { m ->
                val ofMonth = messages.filter { monthIndex(state.months, it) == m }
                ofMonth.firstOrNull { it.photo == null } ?: ofMonth.firstOrNull()
            }
        }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = state.uiAlpha() }) {
        Canvas(Modifier.fillMaxSize()) {
            state.frame
            val at = state.labelPoint() ?: return@Canvas
            if (state.labelAlpha() <= 0f && state.uiAlpha() <= 0f) return@Canvas
            val c = at * density
            val r = 5.dp.toPx()
            drawCircle(colors.dotShadow, r + 1.dp.toPx(), c + Offset(0f, 2.dp.toPx()))
            drawCircle(colors.dotRing, r + 2.dp.toPx(), c)
            drawCircle(colors.dot, r, c)
        }
        val sel = state.sel
        val first = firsts.getOrNull(sel)
        if (first != null) Preview(state, text, colors, sel, first)
        Hint(state, text, colors)
    }
}

@Composable
private fun Preview(
    state: TreeRingState,
    text: TreeRingText,
    colors: TreeRingScreenColors,
    sel: Int,
    first: ChatMessage,
) {
    val me = first.fromMe
    val side = remember { Animatable(if (me) 1f else 0f) }
    LaunchedEffect(me) {
        val target = if (me) 1f else 0f
        if (state.uiAlpha() > .02f && !state.reducedMotion)
            side.animateTo(target, tween((420 * 1.3f).roundToInt(), easing = Ease))
        else side.snapTo(target)
    }
    val wide = state.wide
    Column(
        Modifier.fillMaxWidth()
            .layout { m, cs ->
                state.frame
                val strip = state.previewStrip()
                if (strip != null) return@layout placeBeside(state, strip, m, cs)
                val s = state.slice
                val left = sideLeft(state, density)
                val pl =
                    m.measure(
                        cs.copy(
                            minWidth = cs.maxWidth - left,
                            maxWidth = cs.maxWidth - left,
                            minHeight = 0,
                        ),
                    )
                val top = if (s == null) 0 else ((s.cy + s.r + 14) * density).roundToInt()
                layout(cs.maxWidth, pl.height) { pl.place(left, top) }
            }
            .padding(horizontal = if (wide) BesidePad.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        SlideRow(side) {
            BasicText(
                text.previewWho[sel],
                Modifier.padding(horizontal = 4.dp),
                style = TextStyle(fontSize = 11.5.sp, color = colors.muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SlideRow(side, widthFraction = if (wide) 1f else .88f) {
            BasicText(
                first.text,
                Modifier.drawBehind {
                        val k = side.value
                        val big = CornerRadius(18.dp.toPx())
                        val bl = CornerRadius(lerp(6.dp.toPx(), 18.dp.toPx(), k))
                        val br = CornerRadius(lerp(18.dp.toPx(), 6.dp.toPx(), k))
                        drawPath(
                            Path().apply {
                                addRoundRect(RoundRect(Rect(Offset.Zero, size), big, big, br, bl))
                            },
                            lerp(colors.them, colors.me, k),
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = TextStyle(fontSize = 14.5.sp, lineHeight = 18.85.sp),
                maxLines = if (wide) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                color = { lerp(colors.ink, colors.meInk, side.value) },
            )
        }
    }
}

@Composable
private fun SlideRow(
    side: Animatable<Float, *>,
    widthFraction: Float = 1f,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().layout { m, cs ->
            val pl =
                m.measure(
                    cs.copy(minWidth = 0, maxWidth = (cs.maxWidth * widthFraction).roundToInt()),
                )
            layout(cs.maxWidth, pl.height) {
                val x = lerp(0f, (cs.maxWidth - pl.width).toFloat(), side.value)
                pl.place(x.roundToInt(), 0)
            }
        },
    ) {
        content()
    }
}

private fun sideLeft(state: TreeRingState, density: Float): Int =
    if (state.wide) (state.chatW * density).roundToInt() else 0

private fun MeasureScope.placeBeside(
    state: TreeRingState,
    strip: Strip,
    m: Measurable,
    cs: Constraints,
): MeasureResult {
    val w = ((strip.right - strip.left) * density).roundToInt().coerceAtLeast(0)
    val pl = m.measure(cs.copy(minWidth = w, maxWidth = w, minHeight = 0))
    val top = (state.besideTop(pl.height / density) * density).roundToInt()
    return layout(cs.maxWidth, pl.height) { pl.place((strip.left * density).roundToInt(), top) }
}

@Composable
private fun Hint(state: TreeRingState, text: TreeRingText, colors: TreeRingScreenColors) {
    val wide = state.wide
    Column(
        Modifier.fillMaxWidth()
            .layout { m, cs ->
                state.frame
                val strip = state.hintStrip()
                if (strip != null) return@layout placeBeside(state, strip, m, cs)
                val s = state.slice
                val left = sideLeft(state, density)
                val pl =
                    m.measure(
                        cs.copy(
                            minWidth = cs.maxWidth - left,
                            maxWidth = cs.maxWidth - left,
                            minHeight = 0,
                        ),
                    )
                val top = if (s == null) 0 else ((s.cy + s.r + 14 + 70) * density).roundToInt()
                layout(cs.maxWidth, pl.height) { pl.place(left, top) }
            }
            .padding(horizontal = if (wide) BesidePad.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lines = if (wide) text.hintWide else text.hint
        lines.forEachIndexed { i, line ->
            BasicText(
                line,
                Modifier.graphicsLayer { alpha = if (i == lines.lastIndex) .75f else 1f },
                style =
                    TextStyle(
                        fontSize = 12.sp,
                        lineHeight = 19.2.sp,
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                    ),
                maxLines = if (wide) Int.MAX_VALUE else 1,
            )
        }
    }
}

@Composable
private fun HitLayer(state: TreeRingState, chatTop: Float, onTouch: () -> Unit) {
    if (!state.open) return
    Box(
        Modifier.fillMaxSize().padding(top = chatTop.dp).pointerInput(
            state,
            chatTop,
        ) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                onTouch()
                fun at(o: Offset) = Offset(o.x / density, o.y / density + chatTop)
                val d = at(down.position)
                state.pointerDown(d.x, d.y)
                down.consume()
                var pinch = false
                var pinchDone = false
                var d0 = 1f
                var lastAt = d
                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.filter { it.pressed }
                    if (!pinch && pressed.size >= 2) {
                        pinch = true
                        d0 =
                            (pressed[0].position - pressed[1].position)
                                .getDistance()
                                .coerceAtLeast(1f)
                        state.pinchStart()
                    } else if (pinch && !pinchDone && pressed.size >= 2) {
                        state.pinch((pressed[0].position - pressed[1].position).getDistance() / d0)
                    } else if (pinch && !pinchDone) {
                        pinchDone = true
                        state.pinchEnd()
                    } else if (!pinch && pressed.size == 1) {
                        lastAt = at(pressed[0].position)
                        state.pointerMove(lastAt.x, lastAt.y)
                    }
                    ev.changes.forEach { it.consume() }
                    if (pressed.isEmpty()) {
                        if (!pinch) {
                            val up = ev.changes.firstOrNull()?.let { at(it.position) } ?: lastAt
                            state.pointerUp(up.x, up.y)
                        }
                        break
                    }
                }
            }
        },
    ) {
        val slice = state.slice
        if (slice != null) {
            Box(
                Modifier.fillMaxWidth()
                    .offset(y = (slice.cy - chatTop - ExclusionBand / 2).dp)
                    .height(ExclusionBand.dp)
                    .keepSystemGesturesOff(),
            )
        }
    }
}

@Composable
private fun Label(state: TreeRingState, text: TreeRingText, colors: TreeRingScreenColors) {
    val sel = state.sel
    if (sel < 0 || !state.open) return
    val name = text.monthName.getOrNull(sel).orEmpty()
    val stats =
        (if (sel == state.entry) text.monthStatsHere else text.monthStats).getOrNull(sel).orEmpty()
    val den = LocalDensity.current.density
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.offset {
                    state.frame
                    val tl = state.labelTopLeft() ?: Offset.Zero
                    IntOffset((tl.x * density).roundToInt(), (tl.y * density).roundToInt())
                }
                .onSizeChanged {
                    state.labelW = it.width / den
                    state.labelH = it.height / den
                }
                .graphicsLayer { alpha = state.labelAlpha() }
                .wrapContentSize()
                .drawBehind {
                    state.frame
                    val at = state.labelPoint() ?: return@drawBehind
                    val tl = state.labelTopLeft() ?: return@drawBehind
                    val tip =
                        ((at.x - tl.x) * density).coerceIn(14.dp.toPx(), size.width - 14.dp.toPx())
                    val s = 10.dp.toPx() / kotlin.math.sqrt(2f)
                    val y = size.height
                    drawPath(
                        Path().apply {
                            moveTo(tip - s, y)
                            lineTo(tip, y + s)
                            lineTo(tip + s, y)
                            close()
                        },
                        colors.label,
                    )
                }
                .shadow(
                    8.dp,
                    RoundedCornerShape(14.dp),
                    ambientColor = colors.labelShadow,
                    spotColor = colors.labelShadow,
                )
                .background(colors.label, RoundedCornerShape(14.dp))
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 7.dp)
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = "$name, $stats"
                    onClick {
                        state.jumpTo(state.sel)
                        true
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                name,
                style =
                    TextStyle(
                        fontSize = 14.5.sp,
                        lineHeight = 16.7.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.labelInk,
                    ),
            )
            BasicText(
                stats,
                Modifier.graphicsLayer { alpha = .78f },
                style =
                    TextStyle(fontSize = 11.5.sp, lineHeight = 13.2.sp, color = colors.labelInk),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MonthButtons(state: TreeRingState, text: TreeRingText) {
    if (state.phase != TreeRingPhase.Slice) return
    val slice = state.slice ?: return
    Box(Modifier.fillMaxSize()) {
        for (m in 0 until state.count) {
            val at = slice.ringPoint(m, -PI.toFloat() / 2)
            Box(
                Modifier.offset((at.x - 6f).dp, (at.y - 6f).dp).size(12.dp).clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = text.ringButton[m]
                    onClick {
                        state.jumpTo(m)
                        true
                    }
                },
            )
        }
    }
}

@Composable
private fun TopBar(
    state: TreeRingState,
    text: TreeRingText,
    colors: TreeRingScreenColors,
    modifier: Modifier,
    onBack: () -> Unit,
    onCalendar: () -> Unit,
    placeBack: (LayoutCoordinates) -> Unit,
    placeCalendar: (LayoutCoordinates) -> Unit,
) {
    val on = state.phase == TreeRingPhase.Slice
    val fade: AnimationSpec<Color> = if (state.reducedMotion) snap() else tween(650)
    val calBack by
        animateColorAsState(
            if (on) colors.calendarOnBack else colors.calendarOnBack.copy(alpha = 0f),
            fade,
        )
    val calInk by animateColorAsState(if (on) colors.calendarOn else colors.accent, fade)
    Column(modifier.fillMaxWidth().background(colors.background)) {
        Row(
            Modifier.fillMaxWidth()
                .height(52.dp + 10.dp)
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.size(34.dp, 40.dp)
                    .onPlaced(placeBack)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = null,
                        onClick = onBack,
                    )
                    .semantics { contentDescription = text.back },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "‹",
                    style = TextStyle(fontSize = 30.sp, lineHeight = 30.sp, color = colors.accent),
                )
            }
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(34.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(colors.avatarLight, colors.avatarDeep),
                                start = Offset(0f, 0f),
                                end = Offset.Infinite,
                            ),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text.initial,
                        style =
                            TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.avatarInk,
                            ),
                    )
                }
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text.contact,
                        style =
                            TextStyle(
                                fontSize = 15.5.sp,
                                lineHeight = 18.6.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.ink,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        text.active,
                        style =
                            TextStyle(fontSize = 12.sp, lineHeight = 14.4.sp, color = colors.muted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                Modifier.size(42.dp)
                    .onPlaced(placeCalendar)
                    .drawBehind {
                        drawRoundRect(calBack, cornerRadius = CornerRadius(12.dp.toPx()))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onCalendar,
                    )
                    .semantics {
                        contentDescription = text.calendar
                        selected = on
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(23.dp)) { drawCalendar(calInk) }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}

private fun DrawScope.drawCalendar(ink: Color) {
    val k = size.width / 24f
    val stroke = Stroke(1.8f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawRoundRect(
        ink,
        Offset(3.5f * k, 5f * k),
        Size(17f * k, 15.5f * k),
        CornerRadius(3f * k),
        style = stroke,
    )
    drawLine(
        ink,
        Offset(3.5f * k, 9.6f * k),
        Offset(20.5f * k, 9.6f * k),
        1.8f * k,
        StrokeCap.Round,
    )
    drawLine(ink, Offset(8f * k, 3f * k), Offset(8f * k, 7f * k), 1.8f * k, StrokeCap.Round)
    drawLine(ink, Offset(16f * k, 3f * k), Offset(16f * k, 7f * k), 1.8f * k, StrokeCap.Round)
    drawCircle(ink, 2.2f * k, Offset(12f * k, 15f * k), style = stroke)
}

@Composable
private fun Composer(text: TreeRingText, colors: TreeRingScreenColors, modifier: Modifier) {
    Column(modifier.fillMaxWidth().background(colors.background)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                BasicText(
                    "+",
                    style = TextStyle(fontSize = 24.sp, lineHeight = 24.sp, color = colors.accent),
                )
            }
            Box(
                Modifier.weight(1f)
                    .height(36.dp)
                    .background(colors.card, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(
                    text.message,
                    style = TextStyle(fontSize = 15.sp, color = colors.muted),
                    maxLines = 1,
                )
            }
        }
    }
}
