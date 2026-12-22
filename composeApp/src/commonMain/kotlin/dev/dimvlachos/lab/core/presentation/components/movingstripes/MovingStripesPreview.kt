package dev.dimvlachos.lab.core.presentation.components.movingstripes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.ui.MovingStripesColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.movingstripes_moment
import dev.dimvlachos.lab.resources.movingstripes_off
import dev.dimvlachos.lab.resources.movingstripes_paused
import dev.dimvlachos.lab.resources.movingstripes_playing
import dev.dimvlachos.lab.resources.movingstripes_sheet
import dev.dimvlachos.lab.resources.movingstripes_sliding
import dev.dimvlachos.lab.resources.movingstripes_still
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

internal const val StripeBandPadDp = 6f

internal const val MovingStripesSheetTag = "movingstripes.sheet"

@Composable
internal fun MovingStripesPreview(
    state: MovingStripesState,
    clip: MovingStripesClip,
    grid: StripeGrid,
    dark: Boolean,
    onTouch: () -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val colors = if (dark) MovingStripesColors.Dark else MovingStripesColors.Light
    SideEffect { state.reducedMotion = reducedMotion }

    LaunchedEffect(state, clip, grid, dark) {
        val shown = state.weave
        if (shown == null || shown.clip != clip || shown.grid != grid || shown.dark != dark) {
            state.show(withContext(Dispatchers.Default) { buildStripeWeave(clip, grid, dark) })
        }
    }

    val sounds = rememberSoundPlayer(StripeSounds)
    val slide = remember(sounds) { sounds.loop(Sound.StripesSlide, 0f) }
    DisposableEffect(slide) { onDispose { slide.stop() } }

    var said by remember { mutableStateOf("") }
    val playing = stringResource(Res.string.movingstripes_playing)
    val sliding = stringResource(Res.string.movingstripes_sliding)
    val still = stringResource(Res.string.movingstripes_still)
    val paused = stringResource(Res.string.movingstripes_paused)
    val off = stringResource(Res.string.movingstripes_off)
    val events =
        rememberUpdatedState<(MovingStripesEvent) -> Unit> { event ->
            when (event) {
                MovingStripesEvent.Paw -> sounds.play(Sound.StripesPaw)
                MovingStripesEvent.Playing -> said = playing
                MovingStripesEvent.SlidingOff -> said = sliding
                MovingStripesEvent.PreviewStill -> said = still
                MovingStripesEvent.Paused -> said = paused
                MovingStripesEvent.Off -> said = off
            }
        }
    LaunchedEffect(state) {
        val listener: (MovingStripesEvent) -> Unit = { events.value(it) }
        state.onEvent = listener
        try {
            awaitCancellation()
        } finally {
            if (state.onEvent === listener) state.onEvent = null
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle, slide) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            var volume = 0f
            // Leaving RESUMED cancels this mid-glide, and the slide would play on.
            try {
                while (true) {
                    if (state.settled) {
                        volume = 0f
                        slide.setVolume(volume)
                        snapshotFlow { state.settled }.first { !it }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing, so a stall can't jump the sheet.
                        val dt = if (last == 0L) 0f else (now - last) / 1e9f
                        last = now
                        state.step(dt)
                        val loudness = min(1f, state.speed / SlideFullSpeed)
                        volume += (loudness - volume) * (1 - exp(-dt / SlideEaseSeconds))
                    }
                    slide.setVolume(volume)
                }
            } finally {
                slide.setVolume(0f)
            }
        }
    }

    val appear = remember { Animatable(if (state.weave != null) 1f else 0f) }
    val built = state.weave != null
    LaunchedEffect(built) { if (built) appear.animateTo(1f, tween(FadeMillis)) }

    val label = stringResource(Res.string.movingstripes_sheet)
    val moment by
        remember(state) {
            derivedStateOf { state.travel.roundToInt().mod(state.moments) + 1 }
        }
    val uncovered by remember(state) { derivedStateOf { state.travel < .3f } }
    val stop by remember(state) { derivedStateOf { state.moment } }
    val stops = state.stops
    // Every moment's words up front: the sheet's place is read only by the semantics, so that
    // moving it doesn't recompose.
    val moments = state.moments
    val positions =
        List(moments) { stringResource(Res.string.movingstripes_moment, it + 1, moments) }
    val touched by rememberUpdatedState(onTouch)
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier =
            modifier
                .layout { measurable, _ ->
                    val width = grid.widthPx
                    val height = grid.ph * grid.q + 2 * StripeBandPadDp.dp.roundToPx()
                    val band = measurable.measure(Constraints.fixed(width, height))
                    layout(width, height) { band.place(0, 0) }
                }
                .testTag(MovingStripesSheetTag)
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { event ->
                    val act: () -> Unit =
                        when (event.key) {
                            Key.DirectionLeft,
                            Key.DirectionUp -> ({ state.stepMoment(1) })
                            Key.DirectionRight,
                            Key.DirectionDown -> ({ state.stepMoment(-1) })
                            Key.MoveHome -> state::toStart
                            Key.MoveEnd -> state::toEnd
                            Key.Enter,
                            Key.NumPadEnter,
                            Key.Spacebar -> state::toggle
                            else -> return@onKeyEvent false
                        }
                    if (event.type == KeyEventType.KeyDown) {
                        touched()
                        act()
                    }
                    true
                }
                .focusable()
                .semantics {
                    contentDescription = label
                    stateDescription = if (uncovered) off else positions[moment - 1]
                    progressBarRangeInfo =
                        ProgressBarRangeInfo(
                            current = stop.toFloat(),
                            range = 0f..stops.toFloat(),
                            steps = max(0, stops - 1),
                        )
                    setProgress { value ->
                        touched()
                        state.seek(value.roundToInt())
                        true
                    }
                }
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (state.weave == null) return@awaitEachGesture
                        // First, so the script's hand lets go: the sheet ignores a second finger.
                        touched()
                        down.consume()
                        var at = down.position.x
                        var released = false
                        state.pointerDown(at / density, down.uptimeMillis)
                        try {
                            while (!released) {
                                val change =
                                    awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                        ?: break
                                // An up where the last move was would only slow a flick.
                                if (change.position.x != at) {
                                    at = change.position.x
                                    state.pointerMove(at / density, change.uptimeMillis)
                                }
                                if (!change.pressed) {
                                    // A cancelled touch arrives as an up already consumed.
                                    state.pointerUp(change.uptimeMillis, change.isConsumed)
                                    released = true
                                }
                                change.consume()
                            }
                        } finally {
                            if (!released) state.pointerUp(down.uptimeMillis, cancel = true)
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (focused) {
                        val edge = 2.dp.toPx()
                        drawRect(
                            color = colors.accent,
                            topLeft = Offset(edge, edge),
                            size = Size(size.width - 2 * edge, size.height - 2 * edge),
                            style = Stroke(edge),
                        )
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.matchParentSize().drawBehind {
                if (appear.value < 1f) {
                    val pad = StripeBandPadDp.dp.roundToPx()
                    rect(colors.chip, 0, pad, grid.widthPx, grid.ph * grid.q)
                }
            },
        )
        Box(
            Modifier.matchParentSize()
                // Modulating each draw keeps the overhang, which an offscreen layer would clip.
                .graphicsLayer {
                    alpha = appear.value
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .drawWithCache {
                    val weave = state.weave
                    val sheen = weave?.let { sheenOf(it.grid) }
                    onDrawBehind {
                        if (weave != null && sheen != null) {
                            drawSheet(weave, state.x, colors, sheen)
                        }
                    }
                },
        )
        Box(Modifier.fillMaxWidth().requiredHeight(GestureExclusion).keepSystemGesturesOff())
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = said
            },
        )
    }
}

private const val FadeMillis = 200

// The prototype's gain.
private const val SlideFullSpeed = 440f
private const val SlideEaseSeconds = .05f

private val StripeSounds = setOf(Sound.StripesSlide, Sound.StripesPaw)

// As much of an edge as Android leaves an app to keep for itself.
private val GestureExclusion = 200.dp

private class Sheen(val brush: Brush, val size: Size)

private fun sheenOf(grid: StripeGrid): Sheen {
    val over = (StripeOverhangDp * grid.s).roundToInt()
    val size = Size(grid.cw * 1.4f * grid.q, ((grid.ph + 2 * over) * grid.q).toFloat())
    val ink = MovingStripesColors.SheenInk
    val brush =
        Brush.linearGradient(
            0f to ink.copy(alpha = 0f),
            .36f to ink.copy(alpha = 0f),
            .46f to ink.copy(alpha = .085f),
            .52f to ink.copy(alpha = .03f),
            .56f to ink.copy(alpha = .07f),
            .64f to ink.copy(alpha = 0f),
            1f to ink.copy(alpha = 0f),
            start = Offset.Zero,
            end = Offset(size.width, size.height * .9f),
        )
    return Sheen(brush, size)
}

private fun DrawScope.rect(color: Color, x: Int, y: Int, width: Int, height: Int) =
    drawRect(color, Offset(x.toFloat(), y.toFloat()), Size(width.toFloat(), height.toFloat()))

// Whole pixels, each bitmap pixel an exact q by q block: anything else and the strips shimmer.
private fun DrawScope.blit(image: ImageBitmap, x: Int, y: Int, q: Int) =
    drawImage(
        image = image,
        dstOffset = IntOffset(x, y),
        dstSize = IntSize(image.width * q, image.height * q),
        filterQuality = FilterQuality.None,
    )

// Sizes are in the prototype's canvas pixels, q screen pixels each. The sheet's x is in screen
// pixels, so that a slow drag moves it finely.
private fun DrawScope.drawSheet(
    weave: StripeWeave,
    at: Float,
    colors: MovingStripesColors,
    sheen: Sheen,
) {
    val grid = weave.grid
    val q = grid.q
    fun canvas(units: Float) = units.roundToInt() * q

    val x = (at * grid.density).roundToInt()
    val pictureTop = StripeBandPadDp.dp.roundToPx()
    val pictureWidth = grid.widthPx
    val pictureHeight = grid.ph * q
    val over = canvas(StripeOverhangDp * grid.s)
    val left = max(0, x)
    val right = min(pictureWidth, x + grid.length)
    val wide = right - left
    val top = pictureTop - over
    val tall = pictureHeight + 2 * over
    val line = max(1, grid.s.roundToInt()) * q

    clipRect(0f, -size.height, pictureWidth.toFloat(), 2 * size.height) {
        blit(weave.rest, 0, pictureTop, q)
        if (wide <= 0) return@clipRect

        val spread = (10 * grid.s).roundToInt()
        for (i in 0 until spread) {
            val shade =
                MovingStripesColors.ContactShadow.copy(alpha = .045f * (1 - i.toFloat() / spread))
            rect(shade, x - i * q, top + 3 * q, (1 + i) * q, tall)
            if (i < 7 * grid.s) rect(shade, left, top + tall, wide, i * q)
        }

        rect(colors.filmMargin, left, top, wide, over)
        rect(colors.filmMargin, left, pictureTop + pictureHeight, wide, over)
        val period = grid.moments * grid.momentPx
        clipRect(
            left.toFloat(),
            pictureTop.toFloat(),
            right.toFloat(),
            (pictureTop + pictureHeight).toFloat(),
        ) {
            blit(weave.lit, 0, pictureTop, q)
            blit(weave.print, x.mod(period) - period, pictureTop, q)
        }

        val arm = canvas(4 * grid.s)
        val rise = over / q / 2 * q
        fun cross(cx: Int, cy: Int) {
            rect(colors.filmMark, cx - arm, cy, 2 * arm + line, line)
            rect(colors.filmMark, cx, cy - arm + q, line, 2 * arm - q)
        }
        var mark = x + canvas(StripeTapeDp * grid.s) + period
        while (mark < right) {
            if (mark > 0) {
                cross(mark, top + rise)
                cross(mark, pictureTop + pictureHeight + rise)
            }
            mark += period
        }

        clipRect(left.toFloat(), top.toFloat(), right.toFloat(), (top + tall).toFloat()) {
            val drift = x * .55f
            val width = (grid.cw * q).toFloat()
            fun glint(from: Float) =
                translate(from.roundToInt().toFloat(), top.toFloat()) {
                    drawRect(sheen.brush, size = sheen.size)
                }
            glint(drift - width * .2f)
            if (drift < -width * .1f) glint(drift + width * 1.2f)
        }
        rect(MovingStripesColors.EdgeLight.copy(alpha = .55f), left, top, wide, line)
        rect(MovingStripesColors.EdgeShade.copy(alpha = .28f), left, top + tall - line, wide, line)
        if (x > -weave.tape.width * q) {
            blit(weave.tape, x, top, q)
            rect(MovingStripesColors.EdgeLight.copy(alpha = .7f), x, top, line, tall)
        }
    }
}
