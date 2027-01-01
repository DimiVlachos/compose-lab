package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.TeaSteepColors
import dev.dimvlachos.lab.core.presentation.ui.TeaSteepInk
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.teasteep_clear
import dev.dimvlachos.lab.resources.teasteep_hint_clear
import dev.dimvlachos.lab.resources.teasteep_hint_let_go
import dev.dimvlachos.lab.resources.teasteep_hint_pull
import dev.dimvlachos.lab.resources.teasteep_kelvin
import dev.dimvlachos.lab.resources.teasteep_off
import dev.dimvlachos.lab.resources.teasteep_said
import dev.dimvlachos.lab.resources.teasteep_said_off
import dev.dimvlachos.lab.resources.teasteep_slider
import dev.dimvlachos.lab.resources.teasteep_warmth
import kotlin.coroutines.CoroutineContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private const val BagNodeWidth = 76f
private const val BagNodeHeight = 92f
private const val BagNodeAbove = 4f
private const val LemonNodeWidth = 76f
private const val LemonNodeHeight = 56f

// The bag's touch area as it rests: the strip the system's back swipe is kept off.
private const val ExclusionHalf = 44f
private const val ExclusionTop = 4f
private const val ExclusionBelow = 96f

private const val TagWidth = 74f
private const val TagHeight = 42f
private const val TagTop = 7f

// As PunchedCalendar's: past this the tag's letters stop growing, or it covers the bag.
private const val TagFontScale = 1.3f

private val TagShape = GenericShape { size, _ ->
    val unit = size.height / TagHeight
    moveTo(0f, 3f * unit)
    lineTo(3f * unit, 0f)
    lineTo(size.width - 3f * unit, 0f)
    lineTo(size.width, 3f * unit)
    lineTo(size.width, 30f * unit)
    lineTo(size.width - 15f * unit, size.height)
    lineTo(15f * unit, size.height)
    lineTo(0f, 30f * unit)
    close()
}

/** A page with a tea bag over it: pull the bag down to warm everything under it. */
@Composable
internal fun TeaSteepWarmth(
    state: TeaSteepState,
    pictures: TeaSteepPictures?,
    modifier: Modifier = Modifier,
    work: CoroutineContext = Dispatchers.Default,
    endInset: Dp = 0.dp,
    onTouch: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val dark = LabTheme.isDark
    val colors = if (dark) TeaSteepColors.Dark else TeaSteepColors.Light
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val worker = remember(state) { TeaSteepWorker(state, scope, work) }
    val painter = remember { TeaSteepPainter() }
    val bagFocus = remember { FocusRequester() }
    val touched by rememberUpdatedState(onTouch)
    val touch = remember { { touched() } }

    TeaSteepLoop(state, worker, dark)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancel() }

    // The stage keeps its sides in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val width = maxWidth.value
            val height = maxHeight.value
            SideEffect {
                state.reducedMotion = reducedMotion
                state.size(width, height, endInset.value)
            }
            Box(
                Modifier.fillMaxSize().teaGestures(state, touch).semantics {
                    isTraversalGroup = true
                },
            ) {
                Box(
                    Modifier.fillMaxSize().drawWithContent {
                        drawContent()
                        with(painter) {
                            if (pictures != null) drawBag(state, pictures, dark)
                            val picture = worker.picture
                            if (picture != null) drawTea(picture)
                            else drawFlatTea(worker.evenStrength, dark)
                        }
                    },
                ) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer().background(colors.page).semantics {
                            isTraversalGroup = true
                            traversalIndex = 0f
                        },
                    ) {
                        content()
                    }
                }
                val place = state.place
                if (place != null) {
                    TeaTag(state, place, colors)
                    Spacer(
                        Modifier.fillMaxSize().drawBehind {
                            if (pictures == null) return@drawBehind
                            with(painter) {
                                drawLemon(state, pictures, dark)
                                drawDrops(state, pictures)
                            }
                        },
                    )
                    Box(
                        Modifier.offset((place.anchor - ExclusionHalf).dp, ExclusionTop.dp)
                            .size(
                                (ExclusionHalf * 2f).dp,
                                (place.rest + ExclusionBelow - ExclusionTop).dp,
                            )
                            .keepSystemGesturesOff(),
                    )
                    TeaBagControl(state, place, bagFocus, colors.focus, touch)
                    TeaLemonControl(state, place, bagFocus, colors.focus, touch)
                }
                TeaSaid(state)
            }
        }
    }
}

// Sleeps while the tea, the bag and the worker are all at rest.
@Composable
private fun TeaSteepLoop(state: TeaSteepState, worker: TeaSteepWorker, dark: Boolean) {
    // A preview shows one still frame, and a loop that never sleeps would hang the renderer.
    if (LocalInspectionMode.current) return
    val themed by rememberUpdatedState(dark)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, worker) {
        snapshotFlow { state.place }.filterNotNull().collectLatest(worker::prepare)
    }
    LaunchedEffect(state, worker, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (state.settled && !worker.busy) {
                    val seen = state.wake
                    snapshotFlow { state.wake }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    val seconds = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    state.step(seconds)
                    worker.frame(themed)
                }
            }
        }
    }
}

private fun Modifier.teaGestures(state: TeaSteepState, onTouch: () -> Unit): Modifier =
    pointerInput(state) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            onTouch()
            val pointer = first.id.value
            val at = first.position / density
            if (!state.down(at.x, at.y, pointer)) return@awaitEachGesture
            first.consume()
            var lifted = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == first.id } ?: break
                    if (event.changes.any { it.id != first.id && it.pressed }) {
                        event.changes.forEach { it.consume() }
                        break
                    }
                    if (!change.pressed) {
                        // A lift already consumed is the system taking the gesture away.
                        lifted = !change.isConsumed
                        change.consume()
                        break
                    }
                    val to = change.position / density
                    state.move(to.x, to.y, pointer)
                    change.consume()
                }
            } finally {
                state.release(pointer, cancelled = !lifted)
            }
            while (currentEvent.changes.any { it.pressed }) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }

@Composable
private fun teaFont(): FontFamily {
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    return remember(medium, bold) { FontFamily(medium, bold) }
}

private val Centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun teaValue(step: Int, off: String, kelvin: String): String =
    if (step == 0) off else kelvin.replace("%s", teaKelvin(step).toString())

@Composable
private fun TeaTag(state: TeaSteepState, place: TeaPlace, colors: TeaSteepColors) {
    val density = LocalDensity.current
    val grown = min(density.fontScale, TagFontScale)
    val label = stringResource(Res.string.teasteep_warmth)
    val font = teaFont()
    val style =
        remember(font) {
            TextStyle(fontFamily = font, lineHeightStyle = Centred)
        }
    CompositionLocalProvider(LocalDensity provides Density(density.density, grown)) {
        Column(
            Modifier.offset((place.anchor - TagWidth / 2f * grown).dp, TagTop.dp)
                .size((TagWidth * grown).dp, (TagHeight * grown).dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(.5f, 1f)
                    rotationZ = (state.sway * .08f + state.swaySpeed * .006f).coerceIn(-4f, 4f)
                    val swell = 1f + .10f * state.tagSwell
                    scaleX = swell
                    scaleY = swell
                }
                .dropShadow(
                    TagShape,
                    Shadow(
                        radius = 5.dp,
                        color = TeaSteepInk.tagShadowFar,
                        offset = DpOffset(1.dp, 4.dp),
                    ),
                )
                .dropShadow(
                    TagShape,
                    Shadow(
                        radius = 1.dp,
                        color = TeaSteepInk.tagShadowNear,
                        offset = DpOffset(0.dp, 1.dp),
                    ),
                )
                .background(colors.tag, TagShape)
                .background(
                    Brush.linearGradient(
                        listOf(TeaSteepInk.tagShine, TeaSteepInk.tagShade),
                        Offset.Zero,
                        Offset.Infinite,
                    ),
                    TagShape,
                )
                .padding(top = (4f * grown).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                label,
                Modifier.semantics { hideFromAccessibility() },
                style.copy(
                    color = colors.tagMuted,
                    fontSize = 12.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                softWrap = false,
            )
            TagValue(
                state,
                style.copy(
                    color = colors.tagInk,
                    fontSize = 15.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

// Alone, so that a new number recomposes nothing else.
@Composable
private fun TagValue(state: TeaSteepState, style: TextStyle) {
    val off = stringResource(Res.string.teasteep_off)
    val kelvin = stringResource(Res.string.teasteep_kelvin, "%s")
    BasicText(
        teaValue(state.tagWarmth, off, kelvin),
        Modifier.semantics { hideFromAccessibility() },
        style,
        maxLines = 1,
        softWrap = false,
    )
}

// Where the focus goes back to the bag once the lemon that had it is gone.
@Stable
private class LemonFocus {
    var back = false
}

private val Key.activates: Boolean
    get() =
        this == Key.Enter ||
            this == Key.NumPadEnter ||
            this == Key.Spacebar ||
            this == Key.DirectionCenter

// A held key can outlast the control it went down on and come up on another, which leaves it be.
private class KeyPress {
    private var down: Key? = null

    fun take(event: KeyEvent, act: () -> Unit) {
        if (event.type == KeyEventType.KeyDown) {
            down = event.key
        } else if (event.type == KeyEventType.KeyUp && event.key == down) {
            down = null
            act()
        }
    }

    fun forget() {
        down = null
    }
}

private fun bagKey(
    event: KeyEvent,
    press: KeyPress,
    state: TeaSteepState,
    onTouch: () -> Unit,
): Boolean {
    val by =
        when (event.key) {
            Key.DirectionUp,
            Key.DirectionRight -> 1
            Key.DirectionDown,
            Key.DirectionLeft -> -1
            Key.PageUp -> 5
            Key.PageDown -> -5
            Key.MoveHome -> -TeaSteps
            Key.MoveEnd -> TeaSteps
            else -> 0
        }
    if (by != 0) {
        if (event.type == KeyEventType.KeyDown) {
            onTouch()
            state.changeWarmth(by)
        }
        return true
    }
    if (!event.key.activates) return false
    // On the way up, so that a held key dips the bag once.
    press.take(event) {
        onTouch()
        state.dunk()
    }
    return true
}

@Composable
private fun TeaBagControl(
    state: TeaSteepState,
    place: TeaPlace,
    focus: FocusRequester,
    ring: Color,
    onTouch: () -> Unit,
) {
    val name = stringResource(Res.string.teasteep_slider)
    val press = remember { KeyPress() }
    // The warmth is read in the semantics alone, so that a pull recomposes nothing here.
    val off = stringResource(Res.string.teasteep_off)
    val kelvin = stringResource(Res.string.teasteep_kelvin, "%s")
    Box(
        Modifier.offset {
                IntOffset(
                    (place.anchor + state.sway - BagNodeWidth / 2f).dp.roundToPx(),
                    (place.rest + state.depth - BagNodeAbove).dp.roundToPx(),
                )
            }
            .size(BagNodeWidth.dp, BagNodeHeight.dp)
            .focusRing(ring, 16.dp)
            .focusRequester(focus)
            .onFocusChanged { if (!it.isFocused) press.forget() }
            .onKeyEvent { bagKey(it, press, state, onTouch) }
            .focusProperties { canFocus = true }
            .focusable()
            .semantics {
                val warmth = state.warmth
                contentDescription = name
                stateDescription = teaValue(warmth, off, kelvin)
                traversalIndex = 1f
                progressBarRangeInfo =
                    ProgressBarRangeInfo(warmth.toFloat(), 0f..TeaSteps.toFloat(), TeaSteps - 1)
                setProgress { target ->
                    val to = target.roundToInt().coerceIn(0, TeaSteps)
                    if (to == state.warmth) return@setProgress false
                    onTouch()
                    state.changeWarmth(to - state.warmth)
                    true
                }
                onClick {
                    onTouch()
                    state.dunk()
                    true
                }
            },
    )
}

@Composable
private fun TeaLemonControl(
    state: TeaSteepState,
    place: TeaPlace,
    bagFocus: FocusRequester,
    ring: Color,
    onTouch: () -> Unit,
) {
    val focus = remember { LemonFocus() }
    val offered = state.lemonOffered
    LaunchedEffect(offered) {
        if (!offered && focus.back) {
            focus.back = false
            bagFocus.requestFocus()
        }
    }
    // Looked up ahead of the lemon, so that it is not loaded in the frame of a touch.
    val name = stringResource(Res.string.teasteep_clear)
    if (!offered) return
    val press = remember { KeyPress() }
    val squeeze = {
        onTouch()
        focus.back = true
        state.squeezeLemon()
    }
    Box(
        Modifier.offset((place.lemonX - LemonNodeWidth / 2f).dp, TeaRim.dp)
            .size(LemonNodeWidth.dp, LemonNodeHeight.dp)
            .focusRing(ring, 12.dp)
            // The lemon's going takes its focus with it, which is not a move away.
            .onFocusChanged {
                if (!it.isFocused) press.forget()
                if (it.isFocused) focus.back = true else if (state.lemonOffered) focus.back = false
            }
            .onKeyEvent {
                if (!it.key.activates) return@onKeyEvent false
                press.take(it, squeeze)
                true
            }
            .focusProperties { canFocus = true }
            .focusable()
            .semantics {
                contentDescription = name
                role = Role.Button
                traversalIndex = 2f
                onClick {
                    squeeze()
                    true
                }
            },
    )
}

@Composable
private fun BoxScope.TeaSaid(state: TeaSteepState) {
    val off = stringResource(Res.string.teasteep_said_off)
    val some = stringResource(Res.string.teasteep_said, "%s")
    val kelvin = stringResource(Res.string.teasteep_kelvin, "%s")
    val step = state.announced
    val said =
        when (step) {
            null -> null
            0 -> off
            else -> some.replace("%s", kelvin.replace("%s", teaKelvin(step).toString()))
        }
    Box(
        Modifier.align(Alignment.BottomStart).size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            traversalIndex = 3f
            if (said != null) contentDescription = said
        },
    )
}

/** What to do next, one line rolling into the next. */
@Composable
internal fun TeaSteepHint(state: TeaSteepState, modifier: Modifier = Modifier) {
    val pull = stringResource(Res.string.teasteep_hint_pull)
    val letGo = stringResource(Res.string.teasteep_hint_let_go)
    val clear = stringResource(Res.string.teasteep_hint_clear)
    fun words(hint: TeaHint) =
        when (hint) {
            TeaHint.Pull -> pull
            TeaHint.LetGo -> letGo
            TeaHint.Clear -> clear
        }
    val colors = if (LabTheme.isDark) TeaSteepColors.Dark else TeaSteepColors.Light
    val style =
        TextStyle(
            color = colors.muted,
            fontFamily = teaFont(),
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 22.sp,
            lineHeightStyle = Centred,
        )
    val rolling by remember(state) { derivedStateOf { state.hintRoll < 1f } }
    Box(modifier.clipToBounds()) {
        if (rolling) {
            BasicText(
                words(state.hintBefore),
                Modifier.graphicsLayer {
                        translationY = -size.height * smooth(0f, 1f, state.hintRoll)
                    }
                    .semantics { hideFromAccessibility() },
                style,
            )
        }
        BasicText(
            words(state.hint),
            Modifier.graphicsLayer {
                    translationY = size.height * (1f - smooth(0f, 1f, state.hintRoll))
                }
                .semantics { hideFromAccessibility() },
            style,
        )
    }
}

@Composable
private fun Modifier.focusRing(color: Color, radius: Dp): Modifier {
    var focused by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    return onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (focused && input.inputMode == InputMode.Keyboard) {
                val width = 2.5.dp.toPx()
                val out = 1.dp.toPx() + width / 2f
                drawRoundRect(
                    color,
                    Offset(-out, -out),
                    Size(size.width + 2f * out, size.height + 2f * out),
                    CornerRadius(radius.toPx() + out),
                    style = Stroke(width),
                )
            }
        }
}
