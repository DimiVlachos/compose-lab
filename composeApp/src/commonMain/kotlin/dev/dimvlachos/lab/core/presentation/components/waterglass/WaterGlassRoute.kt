package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.waterglass_route
import dev.dimvlachos.lab.resources.waterglass_swap
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.stringResource

private val Log = Logger.withTag("WaterGlass")

private const val Step = 1f / 120
private const val LongestFrame = .05f
private const val FadeMillis = 200

// The pictures of both themes for the strip's size, kept so that a theme seen before comes back at
// once, and across Watch.
internal class WaterGlassPictures {
    var light: TableLight? = null
    // What the strip shows until the pictures for its size and theme land.
    var last: GlassArt? = null
    private val baked = mutableStateMapOf<WaterGlassColors, GlassArt>()

    fun find(plan: GlassPlan, colors: WaterGlassColors): GlassArt? =
        baked[colors]?.takeIf {
            it.plan.width == plan.width &&
                it.plan.radius == plan.radius &&
                it.plan.foot == plan.foot &&
                it.plan.cardTop == plan.cardTop
        }

    // The colours of what the strip shows, which lag the theme until its pictures are ready.
    fun shown(plan: GlassPlan, colors: WaterGlassColors): WaterGlassColors =
        (find(plan, colors) ?: last)?.colors ?: colors

    suspend fun bake(
        plan: GlassPlan,
        density: Float,
        colors: WaterGlassColors,
        context: CoroutineContext,
    ) {
        if (find(plan, colors) != null) return
        val start = TimeSource.Monotonic.markNow()
        val table = light ?: traceTableLight(context).also { light = it }
        val art = bakeWaterGlass(plan, plan.width, density, colors, table, context)
        // Uploaded now, so that the first frame that moves the glass does not have to.
        for (image in listOf(art.left, art.right, art.table, art.wall)) image.prepareToDraw()
        baked[colors] = art
        Log.i {
            "baked ${art.left.width}x${art.left.height} in " +
                "${start.elapsedNow().inWholeMilliseconds} ms"
        }
    }
}

// The strip with the names and the glass that swaps them. The glass is moved by the finger, the
// arrow keys or a click; [onSlide] hears its speed in route widths a second, each frame.
@Composable
internal fun WaterGlassRoute(
    state: WaterGlassState,
    from: Place,
    to: Place,
    plan: GlassPlan,
    wide: Boolean,
    modifier: Modifier = Modifier,
    overrun: WallOverrun = WallOverrun(),
    pictures: WaterGlassPictures = remember { WaterGlassPictures() },
    reducedMotion: Boolean = rememberReducedMotion(),
    baking: CoroutineContext = Dispatchers.Default,
    onSound: (WaterGlassSound) -> Unit = {},
    onSwap: (side: Int) -> Unit = {},
    onSlide: (speed: Float) -> Unit = {},
    onTouch: () -> Unit = {},
) {
    val density = LocalDensity.current
    val colors = if (LabTheme.isDark) WaterGlassColors.Dark else WaterGlassColors.Light
    val swapped = remember(state) { mutableStateOf(state.side != 0) }
    val sound by rememberUpdatedState(onSound)
    val swap by rememberUpdatedState(onSwap)
    val touch by rememberUpdatedState(onTouch)
    DisposableEffect(state) {
        state.emit = { event ->
            when (event) {
                is WaterGlassEvent.Sound -> sound(event.sound)
                is WaterGlassEvent.Sent -> {
                    swapped.value = true
                    swap(event.side)
                }
            }
        }
        onDispose { state.emit = {} }
    }
    SideEffect {
        state.travel = plan.travel
        state.reducedMotion = reducedMotion
    }

    if (LocalInspectionMode.current) {
        // A preview is a single frame, so the bake has to be done in it.
        remember(plan, colors) {
            runBlocking { pictures.bake(plan, density.density, colors, Dispatchers.Default) }
        }
    } else {
        LaunchedEffect(pictures, plan, colors) {
            pictures.bake(plan, density.density, colors, baking)
        }
    }
    val ready = pictures.find(plan, colors)
    val art = ready ?: pictures.last
    SideEffect { if (ready != null) pictures.last = ready }
    // The row keeps the old theme's colours until the pictures for the new one land.
    val shown = art?.colors ?: colors

    val font = rememberWaterGlassFont()
    val measurer = rememberTextMeasurer()
    val pieces =
        remember(plan, from, to, density, font, measurer) {
            layoutRow(
                plan,
                from,
                to,
                measurer,
                density,
                TextStyle(fontFamily = font, fontWeight = FontWeight.Bold),
                TextStyle(fontFamily = font, fontWeight = FontWeight.Medium),
            )
        }
    val row =
        remember(pieces, shown) {
            paintRow(pieces, plan, density, shown.ink, shown.muted).also {
                it.sheet.prepareToDraw()
                it.water.prepareToDraw()
            }
        }
    val painter =
        remember(plan, density, shown, art, row, overrun) {
            WaterGlassPainter(plan, plan.width, density.density, shown, art, row, overrun)
        }

    val reveal = remember(pictures) { Animatable(if (art == null) 0f else 1f) }
    val baked = art != null
    LaunchedEffect(reveal, baked) { if (baked) reveal.animateTo(1f, tween(FadeMillis)) }

    Run(state, onSlide)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.rest() }

    // The light has one side it falls from, and the text is English.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // Not clipped: on a wide stage the wall and the light run on past the strip.
        Box(modifier) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(state, plan) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        touch()
                        val x = down.position.x / density.density
                        val y = down.position.y / density.density
                        if (!plan.onGlass(x, y, state.q)) return@awaitEachGesture
                        val id = down.id
                        if (!state.down(id.value, x, down.uptimeMillis)) return@awaitEachGesture
                        down.consume()
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == id }
                                if (change == null || change.isConsumed) break
                                change.consume()
                                if (!change.pressed) {
                                    state.up(id.value, change.uptimeMillis)
                                    break
                                }
                                state.move(
                                    id.value,
                                    change.position.x / density.density,
                                    change.uptimeMillis,
                                )
                            }
                        } finally {
                            // Nothing to cancel after the finger has lifted.
                            state.cancel()
                        }
                    }
                },
            ) {
                with(painter) {
                    paint(state.q, state.tilt, state.ripple, state.phase, reveal.value)
                    if (!wide) drawShadow()
                }
            }
            // Before the glass's node: a later node with semantics would hide an earlier one.
            KeepOff(state, plan)
            GlassButton(state, from, to, plan, shown.accent, onTouch)
            Announcement(state, from, to, plan, swapped)
        }
    }
}

@Composable
private fun Run(state: WaterGlassState, onSlide: (Float) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val slide by rememberUpdatedState(onSlide)
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            try {
                while (true) {
                    if (!state.moving) {
                        slide(0f)
                        snapshotFlow { state.moving }.first { it }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        val seconds =
                            if (last == 0L) Step else min((now - last) / 1e9f, LongestFrame)
                        last = now
                        // Equal steps, none longer than [Step], so that the motion is even at
                        // any refresh rate.
                        val steps = ceil(seconds / Step - .01f).toInt()
                        repeat(steps) { state.step(seconds / steps) }
                    }
                    slide(abs(state.speed))
                }
            } finally {
                slide(0f)
            }
        }
    }
}

private fun Modifier.area(left: Float, top: Float, width: Float, height: Float): Modifier =
    absoluteOffset(left.dp, top.dp).size(width.dp, height.dp)

// Keeps the swipe back off the side the glass stands at, or is going to.
@Composable
private fun KeepOff(state: WaterGlassState, plan: GlassPlan) {
    val box = plan.restingBox(state.side)
    Box(
        Modifier.area(box.left, box.top, box.width, box.height)
            .testTag("waterGlassEdge")
            .keepSystemGesturesOff(),
    )
}

// What a keyboard and a screen reader have of the glass, over where it stands or is going to.
@Composable
private fun GlassButton(
    state: WaterGlassState,
    from: Place,
    to: Place,
    plan: GlassPlan,
    ring: Color,
    onTouch: () -> Unit,
) {
    // Both ways are read here, so that a swap only chooses between them and recomposes nothing.
    val there = stringResource(Res.string.waterglass_swap, from.city, to.city)
    val back = stringResource(Res.string.waterglass_swap, to.city, from.city)
    val focused = remember { mutableStateOf(false) }
    val held = remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    val high = PictureTop * plan.radius
    Box(
        Modifier.absoluteOffset {
                val left = plan.glassAt(state.side.toFloat()) - plan.radius
                IntOffset(left.dp.roundToPx(), (plan.foot - high).dp.roundToPx())
            }
            .size((2 * plan.radius).dp, high.dp)
            .drawWithContent {
                drawContent()
                if (focused.value && input.inputMode == InputMode.Keyboard) {
                    val line = 2.dp.toPx()
                    drawRoundRect(
                        ring,
                        Offset(line / 2, line / 2),
                        Size(size.width - line, size.height - line),
                        CornerRadius(10.dp.toPx()),
                        style = Stroke(line),
                    )
                }
            }
            .onFocusChanged {
                focused.value = it.isFocused
                if (!it.isFocused) held.value = false
            }
            .onKeyEvent {
                val down = it.type == KeyEventType.KeyDown
                when (it.key) {
                    Key.DirectionLeft,
                    Key.DirectionRight -> {
                        if (down) {
                            onTouch()
                            state.send(if (it.key == Key.DirectionRight) 1 else 0)
                        }
                        true
                    }
                    Key.Enter,
                    Key.NumPadEnter,
                    Key.Spacebar -> {
                        if (down) {
                            held.value = true
                        } else if (it.type == KeyEventType.KeyUp && held.value) {
                            held.value = false
                            onTouch()
                            state.tap()
                        }
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .semantics {
                role = Role.Button
                contentDescription = if (state.side == 0) there else back
                onClick {
                    onTouch()
                    state.tap()
                    true
                }
            },
    )
}

// Says the new route as the glass is let go towards the other side.
@Composable
private fun Announcement(
    state: WaterGlassState,
    from: Place,
    to: Place,
    plan: GlassPlan,
    swapped: State<Boolean>,
) {
    val there = stringResource(Res.string.waterglass_route, from.city, to.city)
    val back = stringResource(Res.string.waterglass_route, to.city, from.city)
    // A screen reader goes by the place on screen: under the glass, clear of it, is after it.
    Box(
        Modifier.area(0f, plan.foot + 2, 1f, 1f).semantics {
            liveRegion = LiveRegionMode.Polite
            val route = if (state.side == 0) there else back
            text = AnnotatedString(if (swapped.value) route else "")
        },
    )
}
