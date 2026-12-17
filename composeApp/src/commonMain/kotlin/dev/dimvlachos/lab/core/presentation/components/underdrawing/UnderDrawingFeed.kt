package dev.dimvlachos.lab.core.presentation.components.underdrawing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.UnderDrawingArt
import dev.dimvlachos.lab.core.presentation.ui.UnderDrawingColors
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest

internal class UnderDrawingText(
    val title: String,
    val subtitle: String,
    val refresh: String,
    val feed: String,
    val loading: String,
    val refreshing: String,
    val loaded: String,
    val tabs: List<String>,
)

internal val UnderDrawingSounds =
    setOf(
        Sound.UnderDrawingPencil,
        Sound.UnderDrawingNib,
        Sound.UnderDrawingWash,
        Sound.UnderDrawingErase,
        Sound.UnderDrawingTick,
    )

@Composable
internal fun UnderDrawingEffects(state: UnderDrawingState, sounds: SoundPlayer) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, sounds) {
        val listener: (UnderDrawingEvent) -> Unit = { event ->
            when (event) {
                UnderDrawingEvent.Pencil -> sounds.play(Sound.UnderDrawingPencil)
                UnderDrawingEvent.Nib -> sounds.play(Sound.UnderDrawingNib)
                UnderDrawingEvent.Wash -> sounds.play(Sound.UnderDrawingWash)
                UnderDrawingEvent.Erase -> sounds.play(Sound.UnderDrawingErase)
                UnderDrawingEvent.Tick -> sounds.play(Sound.UnderDrawingTick)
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
            snapshotFlow { state.awake }
                .collectLatest { awake ->
                    if (!awake) return@collectLatest
                    var last = 0L
                    while (true) {
                        withFrameNanos { now ->
                            // The first frame moves nothing, and a stall can't jump the clock.
                            val dt =
                                if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                            last = now
                            state.step(dt)
                        }
                    }
                }
        }
    }
}

@Composable
internal fun UnderDrawingFeed(
    state: UnderDrawingState,
    posts: List<UnderDrawingPost>,
    text: UnderDrawingText,
    colors: UnderDrawingColors,
    reducedMotion: Boolean,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
    onTouch: () -> Unit = {},
    onButtonPlaced: (LayoutCoordinates) -> Unit = {},
) {
    UnderDrawingEffects(state, sounds)
    val local = LocalDensity.current
    val pxPerDp = local.density
    val measurer = rememberTextMeasurer()
    val touched by rememberUpdatedState(onTouch)
    var feedW by remember { mutableFloatStateOf(0f) }
    var feedH by remember { mutableFloatStateOf(0f) }
    var top by remember { mutableFloatStateOf(0f) }
    val busy = state.busy
    val layout =
        remember(posts, feedW, top, measurer, local) {
            if (feedW <= 0f || top <= 0f) null
            else layoutUnderDrawing(posts, feedW, top, measurer, local, UnderDrawingArt::outline)
        }
    LaunchedEffect(state, layout, feedH) {
        val l = layout ?: return@LaunchedEffect
        if (feedH <= 0f) return@LaunchedEffect
        state.reducedMotion = reducedMotion
        state.layout(
            height = feedH,
            top = l.top,
            contentHeight = l.contentHeight,
            inkSpans = FloatArray(l.cards.size) { l.cards[it].inkSpan },
            hatchCounts = IntArray(l.cards.size) { l.cards[it].hatch.size },
        )
        state.start()
    }
    Box(modifier) {
        Column(Modifier.fillMaxSize().drawBehind { drawRect(colors.paper) }) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                Box(
                    Modifier.fillMaxSize()
                        .testTag("feed")
                        .onSizeChanged {
                            feedW = it.width / pxPerDp
                            feedH = it.height / pxPerDp
                        }
                        .semantics {
                            contentDescription = text.feed
                            if (busy) stateDescription = text.loading
                            verticalScrollAxisRange =
                                ScrollAxisRange(
                                    value = { state.scroll },
                                    maxValue = { state.maxScroll },
                                )
                            scrollBy { _, dy -> state.scrollBy(dy / pxPerDp) }
                        }
                        .pointerInput(state) {
                            awaitEachGesture {
                                val first = awaitFirstDown(requireUnconsumed = false)
                                touched()
                                val id = first.id
                                var done = false
                                try {
                                    state.down(
                                        first.position.x / density,
                                        first.position.y / density,
                                        first.uptimeMillis,
                                    )
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val c = event.changes.firstOrNull { it.id == id } ?: break
                                        val x = c.position.x / density
                                        val y = c.position.y / density
                                        if (!c.pressed) {
                                            state.up(x, y, c.uptimeMillis)
                                            done = true
                                            break
                                        }
                                        state.move(x, y, c.uptimeMillis)
                                        c.consume()
                                    }
                                } finally {
                                    // Taken away or lost, it's a cancel: never a refresh.
                                    if (!done) state.cancel()
                                }
                            }
                        }
                        .drawWithCache {
                            val d = pxPerDp
                            val layers = layout?.let {
                                buildUnderDrawingLayers(
                                    it,
                                    colors,
                                    size.width / d,
                                    size.height / d,
                                    d,
                                    measurer,
                                )
                            }
                            onDrawBehind {
                                state.frame
                                if (layout == null || layers == null) return@onDrawBehind
                                drawIntoCanvas { canvas ->
                                    val c =
                                        Canvas2D(
                                            canvas,
                                            size.width.roundToInt(),
                                            size.height.roundToInt(),
                                        )
                                    c.scale(d, d)
                                    c.drawUnderDrawing(state, layout, layers, colors, d)
                                }
                            }
                        },
                ) {
                    layout?.cards?.forEach { card -> PostLabel(state, card) }
                }
                Header(
                    state,
                    text,
                    colors,
                    onTouch,
                    onButtonPlaced,
                    Modifier.onSizeChanged { top = it.height / pxPerDp },
                )
            }
            Tabs(text.tabs, colors)
        }
        val said =
            when (state.said) {
                UnderDrawingSaid.None -> ""
                UnderDrawingSaid.Loading -> text.loading
                UnderDrawingSaid.Refreshing -> text.refreshing
                UnderDrawingSaid.Loaded -> text.loaded
            }
        Box(
            Modifier.size(1.dp).testTag("live").semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = said
            },
        )
    }
}

@Composable
private fun PostLabel(state: UnderDrawingState, card: SketchCard) {
    val p = card.post
    val label =
        remember(p) {
            listOfNotNull("${p.name}, ${p.place}: ${p.title}.", p.body, p.meta)
                .joinToString(" ")
                .replace(Regex("\\s+"), " ")
        }
    Box(
        Modifier.offset {
                // Scroll and pull aren't snapshot state; reading the frame reruns the placement.
                state.frame
                IntOffset(
                    card.x.dp.roundToPx(),
                    (card.y + state.pull - state.scroll).dp.roundToPx(),
                )
            }
            .size(card.w.dp, card.h.dp)
            .clearAndSetSemantics { contentDescription = label },
    )
}

@Composable
private fun Header(
    state: UnderDrawingState,
    text: UnderDrawingText,
    colors: UnderDrawingColors,
    onTouch: () -> Unit,
    onButtonPlaced: (LayoutCoordinates) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(colors.paper.copy(alpha = .88f))
                val edge = (state.scroll / 16f).coerceIn(0f, 1f)
                if (edge > 0f) {
                    val w = 1.dp.toPx()
                    drawRect(
                        colors.line.copy(alpha = edge),
                        Offset(0f, size.height - w),
                        size.copy(height = w),
                    )
                }
            }
            .heightIn(min = 62.dp)
            .padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text.title,
                Modifier.semantics { heading() },
                style =
                    TextStyle(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 25.sp,
                        letterSpacing = (-.01).em,
                        color = colors.ink,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text.subtitle,
                Modifier.padding(top = 2.dp),
                style = TextStyle(fontSize = 12.5.sp, color = colors.muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.size(44.dp)
                .onGloballyPositioned(onButtonPlaced)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    onTouch()
                    state.refresh()
                }
                .semantics { contentDescription = text.refresh }
                .testTag("refresh"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(RefreshIcon, colors.ink, 1.8f, 21f)
        }
    }
}

@Composable
private fun Tabs(labels: List<String>, colors: UnderDrawingColors) {
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawRect(colors.paper)
                drawRect(colors.line, size = size.copy(height = 1.dp.toPx()))
            }
            .padding(top = 6.dp, bottom = 8.dp)
            .clearAndSetSemantics {},
    ) {
        val icons = listOf(ExploreIcon, SavedIcon, TripsIcon, YouIcon)
        labels.forEachIndexed { i, label ->
            val on = i == 0
            val tint = if (on) colors.accent else colors.muted
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(icons[i], tint, 1.7f, 22f)
                BasicText(
                    label,
                    style =
                        TextStyle(
                            fontSize = 10.5.sp,
                            fontWeight = if (on) FontWeight(650) else FontWeight.Normal,
                            color = tint,
                        ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Icon(paths: List<Path>, color: Color, width: Float, size: Float) {
    Canvas(Modifier.size(size.dp)) { strokeIcon(paths, color, width) }
}

private fun DrawScope.strokeIcon(paths: List<Path>, color: Color, width: Float) {
    val s = size.width / 24f
    scale(s, s, pivot = Offset.Zero) {
        val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        for (p in paths) drawPath(p, color, style = stroke)
    }
}

private fun svg(vararg d: String): List<Path> = d.map { PathParser().parsePathString(it).toPath() }

private val RefreshIcon by lazy { svg("M20 12a8 8 0 1 1-2.4-5.7", "M20 4v4.5h-4.5") }
private val ExploreIcon by lazy {
    svg("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0z", "M15.5 8.5l-2 5-5 2 2-5z")
}
private val SavedIcon by lazy { svg("M7 4h10v16l-5-3.5L7 20z") }
private val TripsIcon by lazy { svg("M4 18l5-12 4 8 3-4 4 8z") }
private val YouIcon by lazy {
    svg("M8.4 9a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0-7.2 0z", "M5 20c1.2-3.6 4-5 7-5s5.8 1.4 7 5")
}
