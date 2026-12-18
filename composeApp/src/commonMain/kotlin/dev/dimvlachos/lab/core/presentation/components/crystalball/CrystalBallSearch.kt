package dev.dimvlachos.lab.core.presentation.components.crystalball

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.FooterH
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.HintWords
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.PanelPadTop
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.smooth
import dev.dimvlachos.lab.core.presentation.ui.CrystalBallScreenColors
import kotlin.math.roundToInt

internal val CrystalBallSounds =
    setOf(
        Sound.CrystalKey,
        Sound.CrystalTink1,
        Sound.CrystalTink2,
        Sound.CrystalTink3,
        Sound.CrystalTink4,
        Sound.CrystalTink5,
        Sound.CrystalTink6,
        Sound.CrystalTink7,
        Sound.CrystalShimmer1,
        Sound.CrystalShimmer2,
        Sound.CrystalShimmer3,
        Sound.CrystalShimmer4,
        Sound.CrystalSwallow,
        Sound.CrystalStir,
    )

private val Tinks =
    listOf(
        Sound.CrystalTink1,
        Sound.CrystalTink2,
        Sound.CrystalTink3,
        Sound.CrystalTink4,
        Sound.CrystalTink5,
        Sound.CrystalTink6,
        Sound.CrystalTink7,
    )

private val Shimmers =
    listOf(
        Sound.CrystalShimmer1,
        Sound.CrystalShimmer2,
        Sound.CrystalShimmer3,
        Sound.CrystalShimmer4,
    )

private fun clipOf(sound: BallSound, n: Int): Sound =
    when (sound) {
        BallSound.Tink -> Tinks[n.mod(Tinks.size)]
        BallSound.Shimmer -> Shimmers[n.mod(Shimmers.size)]
        BallSound.Swallow -> Sound.CrystalSwallow
        BallSound.Stir -> Sound.CrystalStir
    }

internal class CrystalBallText(
    val label: String,
    val placeholder: String,
    val clear: String,
    val suggestions: String,
    val sweepHint: String,
    val nothing: String,
    val count: (Int) -> String,
    val noSuggestions: String,
    val picked: @Composable (String) -> String,
    val cleared: String,
)

@Stable
private class Places {
    var root: LayoutCoordinates? = null
    var text: LayoutCoordinates? = null
    var layout: (() -> TextLayoutResult?)? = null
    var fieldBottom by mutableFloatStateOf(0f)
    var ballX by mutableFloatStateOf(0f)
    var ballY by mutableFloatStateOf(0f)
    var roomBottom = 0f
}

@Composable
internal fun CrystalBallSearch(
    state: CrystalBallState,
    text: CrystalBallText,
    colors: CrystalBallScreenColors,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = SilentSoundPlayer,
    painter: CrystalBallPainter = remember { CrystalBallPainter() },
    focus: FocusRequester = remember { FocusRequester() },
    onTouch: () -> Unit = {},
    header: @Composable () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    val places = remember { Places() }
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val measurer = rememberTextMeasurer()
    val scroll = rememberScrollState()
    val fieldStyle = TextStyle(color = colors.ink, fontSize = FieldFont.sp)
    val letterSize = with(density) { FieldFont.sp.toDp().value }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { state.animate() }
    }
    DisposableEffect(state, sounds) {
        state.onSound = { sound, n -> sounds.play(clipOf(sound, n)) }
        onDispose { state.onSound = null }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.field.text.toString() }.collect { state.onText(it) }
    }
    state.glyphs =
        remember(state, measurer, fieldStyle) {
            GlyphPlaces { s, i ->
                glyphAt(places, measurer, fieldStyle, scroll, s, i, density.density)
            }
        }

    fun rooms() {
        if (places.fieldBottom <= 0f || places.roomBottom <= 0f) return
        val avail = places.roomBottom - (places.fieldBottom + 8f) - 36f - 18f
        state.maxRows = CrystalBallState.rowsFor(avail)
    }

    Box(
        modifier
            .onGloballyPositioned { places.root = it }
            .pointerInput(state) {
                awaitEachGesture {
                    val down =
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onTouch()
                    val d = this@pointerInput.density
                    if (!state.sweepDown(down.position.x / d, down.position.y / d)) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    var done = false
                    while (!done) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id }
                        if (c == null) {
                            state.sweepCancel()
                            break
                        }
                        state.sweepMove(c.position.x / d, c.position.y / d)
                        c.consume()
                        if (!c.pressed) {
                            done = true
                            if (state.sweepUp() == SweepResult.None) focus.requestFocus()
                        }
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime).onGloballyPositioned {
                val root = places.root ?: return@onGloballyPositioned
                if (!root.isAttached || !it.isAttached) return@onGloballyPositioned
                places.roomBottom =
                    root.localPositionOf(it, Offset(0f, it.size.height.toFloat())).y /
                        density.density
                rooms()
            },
        )
        Column(Modifier.fillMaxSize()) {
            header()
            Field(state, text, colors, places, fieldStyle, scroll, focus, painter) { rooms() }
            content()
        }
        Panel(state, text, colors, places, measurer) { focusManager.clearFocus() }
        // The ball's hit area and the sweep's path to the right of it, out to the screen's edge,
        // where a sweep would otherwise be Android's back gesture.
        Box(
            Modifier.offset {
                    IntOffset(0, ((places.ballY - SweepReach) * density.density).roundToInt())
                }
                .layout { m, _ ->
                    val w = ((places.ballX + SweepReach + 64f) * density.density).roundToInt()
                    val h = (SweepReach * 2 * density.density).roundToInt()
                    val p = m.measure(Constraints.fixed(w.coerceAtLeast(0), h))
                    layout(p.width, p.height) { p.place(0, 0) }
                }
                .keepSystemGesturesOff(),
        )
        // In the dark the wisps add up as light, among themselves only: they get a layer of their
        // own while one flies, and none the rest of the time.
        Canvas(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    state.frame
                    compositingStrategy =
                        if (colors.dark && state.wisps.isNotEmpty()) CompositingStrategy.Offscreen
                        else CompositingStrategy.Auto
                }
                .clearAndSetSemantics {},
        ) {
            state.frame
            overlay(0f, 0f) { with(painter) { drawWisps(state, colors) } }
        }
        // The mist adds up as light on the glass, which is opaque, so the ball needs no layer.
        Canvas(
            Modifier.offset {
                    IntOffset(
                        ((places.ballX - BallReach) * density.density).roundToInt(),
                        ((places.ballY - BallReach) * density.density).roundToInt(),
                    )
                }
                .size((BallReach * 2).dp)
                .clearAndSetSemantics {},
        ) {
            state.frame
            overlay(places.ballX - BallReach, places.ballY - BallReach) {
                with(painter) { drawBall(state, state.mist, it) }
            }
        }
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            state.frame
            overlay(0f, 0f) {
                with(painter) { drawFlights(state, colors, measurer, letterSize, it) }
            }
        }
        LiveRegion(state, text)
    }
}

private fun DrawScope.overlay(x: Float, y: Float, draw: Canvas2D.(density: Float) -> Unit) {
    val k = density
    drawIntoCanvas {
        val c = Canvas2D(it, size.width.toInt(), size.height.toInt())
        c.scale(k, k)
        c.translate(-x, -y)
        c.draw(k)
    }
}

private fun glyphAt(
    places: Places,
    measurer: androidx.compose.ui.text.TextMeasurer,
    style: TextStyle,
    scroll: ScrollState,
    s: String,
    i: Int,
    density: Float,
): Offset? {
    val root = places.root ?: return null
    val box = places.text ?: return null
    if (!root.isAttached || !box.isAttached || i !in s.indices) return null
    val layout = places.layout?.invoke()
    val at =
        if (layout != null && layout.layoutInput.text.text == s) {
            layout.getBoundingBox(i).center
        } else {
            // The field hasn't laid the new letter out yet: measure up to it, as the prototype's
            // measureText() does.
            val before = if (i > 0) measurer.measure(s.substring(0, i), style).size.width else 0
            val w = measurer.measure(s[i].toString(), style).size.width
            Offset(before + w / 2f, box.size.height / 2f)
        }
    val p = root.localPositionOf(box, Offset(at.x - scroll.value, at.y))
    return Offset(p.x / density, p.y / density)
}

@Composable
private fun Field(
    state: CrystalBallState,
    text: CrystalBallText,
    colors: CrystalBallScreenColors,
    places: Places,
    style: TextStyle,
    scroll: ScrollState,
    focus: FocusRequester,
    painter: CrystalBallPainter,
    onPlaced: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(28.dp)
    val density = LocalDensity.current
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)
            .fillMaxWidth()
            .height(56.dp)
            .shadow(6.dp, shape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.field, shape)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(
                    colors.line,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(size.height / 2),
                    style = Stroke(w),
                )
            }
            .onGloballyPositioned {
                val root = places.root ?: return@onGloballyPositioned
                if (!root.isAttached) return@onGloballyPositioned
                val p = root.localPositionOf(it, Offset(0f, it.size.height.toFloat()))
                places.fieldBottom = p.y / density.density
                onPlaced()
            }
            .padding(start = 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(44.dp).testTag("ball").onGloballyPositioned {
                val root = places.root ?: return@onGloballyPositioned
                if (!root.isAttached) return@onGloballyPositioned
                val c = root.localPositionOf(it, Offset(it.size.width / 2f, it.size.height / 2f))
                val d = density.density
                val center = Offset(c.x / d, c.y / d - 2f)
                if (center != state.ball) {
                    state.ballAt(center, BallR)
                    painter.moved()
                }
                places.ballX = center.x
                places.ballY = center.y
            },
        )
        BasicTextField(
            state = state.field,
            modifier =
                Modifier.weight(1f)
                    .fillMaxSize()
                    .focusRequester(focus)
                    .onFocusChanged { state.focused = it.isFocused }
                    .onPreviewKeyEvent { keys(it, state) { focusManager.clearFocus() } }
                    .semantics { contentDescription = text.label }
                    .testTag("search"),
            textStyle = style,
            cursorBrush = SolidColor(colors.accent),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions =
                KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            onKeyboardAction = {
                state.clear()
                focusManager.clearFocus()
            },
            onTextLayout = { places.layout = it },
            scrollState = scroll,
            decorator = { inner ->
                Box(
                    Modifier.fillMaxSize().padding(start = 4.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.field.text.isEmpty()) {
                        val shown by
                            animateFloatAsState(
                                if (state.hush) 0f else 1f,
                                if (state.hush || state.reducedMotion) snap() else tween(600),
                                label = "placeholder",
                            )
                        BasicText(
                            text.placeholder,
                            style = style,
                            maxLines = 1,
                            color = { colors.muted.copy(alpha = colors.muted.alpha * shown) },
                        )
                    }
                    Box(Modifier.fillMaxWidth().onGloballyPositioned { places.text = it }) {
                        inner()
                    }
                }
            },
        )
        ClearButton(state, text, colors)
    }
}

private fun keys(e: KeyEvent, state: CrystalBallState, blur: () -> Unit): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when (e.key) {
        Key.DirectionDown -> {
            state.moveActive(down = true)
            true
        }
        Key.DirectionUp -> {
            state.moveActive(down = false)
            true
        }
        Key.Enter,
        Key.NumPadEnter -> {
            state.pickActive()
            blur()
            true
        }
        Key.Escape -> {
            state.clear()
            true
        }
        else -> false
    }
}

@Composable
private fun ClearButton(
    state: CrystalBallState,
    text: CrystalBallText,
    colors: CrystalBallScreenColors,
) {
    val on = state.field.text.isNotEmpty()
    val shown by
        animateFloatAsState(
            if (on) 1f else 0f,
            if (state.reducedMotion) snap() else tween(250),
            label = "clear",
        )
    Box(
        Modifier.size(32.dp)
            .graphicsLayer { alpha = shown }
            .clip(CircleShape)
            .background(colors.clearDisc)
            .focusProperties { canFocus = false }
            .then(
                if (on)
                    Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                        ) {
                            state.clear()
                        }
                        .semantics { contentDescription = text.clear }
                else Modifier.clearAndSetSemantics {},
            )
            .testTag("clear"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(11.dp)) {
            val s = size.width / 12f
            val st = Stroke(1.8f * s, cap = StrokeCap.Round)
            val path =
                androidx.compose.ui.graphics.Path().apply {
                    moveTo(2f * s, 2f * s)
                    lineTo(10f * s, 10f * s)
                    moveTo(10f * s, 2f * s)
                    lineTo(2f * s, 10f * s)
                }
            drawPath(path, colors.muted, style = st)
        }
    }
}

@Composable
private fun Panel(
    state: CrystalBallState,
    text: CrystalBallText,
    colors: CrystalBallScreenColors,
    places: Places,
    measurer: androidx.compose.ui.text.TextMeasurer,
    blur: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val density = LocalDensity.current
    Box(
        Modifier.offset {
                IntOffset(0, ((places.fieldBottom + 8f) * density.density).roundToInt())
            }
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            // The card itself is the spring's height: the rows run on under its clip and the foot
            // rides its bottom edge.
            .layout { m, c ->
                val h = (state.panelH * density.density).roundToInt()
                val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                layout(p.width, h) { p.place(0, 0) }
            }
            // A touch between the rows or on the foot is the panel's: the page under it would
            // take the field's focus, and the keyboard with it.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .testTag("panel")
            .graphicsLayer {
                alpha = smooth(0f, 40f, state.panelH)
                clip = true
                this.shape = shape
                shadowElevation = 10.dp.toPx() * alpha
                ambientShadowColor = colors.shadow
                spotShadowColor = colors.shadow
            }
            .background(colors.card)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(
                    colors.line,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(w),
                )
            },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .padding(top = PanelPadTop.dp)
                .semantics {
                    contentDescription = text.suggestions
                    collectionInfo = CollectionInfo(state.slots.count { state.pickable(it) }, 1)
                },
        ) {
            for (slot in state.slots) {
                SlotRow(state, slot, text.nothing, colors, places, measurer, blur)
            }
        }
        Footer(
            text,
            colors,
            Modifier.align(Alignment.BottomCenter)
                .wrapContentHeight(Alignment.Bottom, unbounded = true),
        )
    }
}

@Composable
private fun Footer(text: CrystalBallText, colors: CrystalBallScreenColors, modifier: Modifier) {
    Row(
        modifier
            .background(colors.card)
            .padding(top = 4.dp)
            .fillMaxWidth()
            .height((FooterH - 4f).dp)
            .drawBehind { drawRect(colors.line, size = Size(size.width, 1.dp.toPx())) }
            .testTag("panel-foot")
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(SweepPath, colors.muted, 22f, 12f, 1.5f)
        BasicText(text.sweepHint, style = TextStyle(fontSize = 12.sp), color = { colors.muted })
    }
}

@Composable
private fun SlotRow(
    state: CrystalBallState,
    slot: Slot,
    nothing: String,
    colors: CrystalBallScreenColors,
    places: Places,
    measurer: androidx.compose.ui.text.TextMeasurer,
    blur: () -> Unit,
) {
    val h = state.heightOf(slot)
    val ghost = slot.ghost
    Box(Modifier.fillMaxWidth().height(h.dp).graphicsLayer { alpha = slot.room.value }) {
        if (ghost != null) {
            Box(
                Modifier.matchParentSize()
                    .clearAndSetSemantics {}
                    .condensing { slot.ghostCondense.value }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                EventRow(ghost, slot.ghostQuery, { slot.ghostCondense.value }, colors, measurer)
            }
        }
        SlotBody(state, slot, nothing, colors, places, measurer, blur)
    }
}

@Composable
private fun SlotBody(
    state: CrystalBallState,
    slot: Slot,
    nothing: String,
    colors: CrystalBallScreenColors,
    places: Places,
    measurer: androidx.compose.ui.text.TextMeasurer,
    blur: () -> Unit,
) {
    val item = slot.item
    val showing =
        slot.k < state.maxRows &&
            (slot.phase == SlotPhase.Entering || slot.phase == SlotPhase.Shown)
    val tint by
        animateFloatAsState(
            if (slot.picked) 1f else 0f,
            if (state.reducedMotion) snap() else tween(450, easing = FastOutSlowInEasing),
            label = "picked",
        )
    val active = state.activeSlot == slot.k && state.activeChip < 0
    val density = LocalDensity.current.density
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { translationY = slot.y.value * density }
            .drawBehind {
                if (tint > 0f) drawRect(colors.picked.copy(alpha = colors.picked.alpha * tint))
                if (active) {
                    drawRect(colors.active)
                    drawRect(colors.accent, size = Size(3.dp.toPx(), size.height))
                }
            }
            .focusProperties { canFocus = false }
            .then(
                if (item is Suggestion.Event && showing)
                    Modifier.clickable(interactionSource = null, indication = null) {
                            if (state.pick(slot.k)) blur()
                        }
                        .semantics {
                            collectionItemInfo = CollectionItemInfo(slot.k, 1, 0, 1)
                            selected = active
                            text = AnnotatedString(item.item.title)
                        }
                else if (item == Suggestion.Hints && showing) Modifier
                else Modifier.clearAndSetSemantics {},
            )
            .testTag("row${slot.k}")
            .condensing { slot.condense.value }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        when (item) {
            null -> Unit
            is Suggestion.Event ->
                EventRow(
                    item.item,
                    slot.query,
                    { slot.condense.value },
                    colors,
                    measurer,
                    Modifier.anchor(state, slot, places, density),
                )
            Suggestion.Hints ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                        LineIcon(HorizonPath, colors.muted, 16f, 16f, 1.6f)
                    }
                    Spacer(Modifier.width(10.dp))
                    HintText(state, slot, colors, places, nothing)
                }
        }
    }
}

private fun Modifier.condensing(condense: () -> Float) = graphicsLayer {
    val a = condense()
    alpha = a
    translationX = if (a > .995f) 0f else (1 - a) * -8f * density
    val r = (1 - a) * 6f * density
    renderEffect = if (r > .01f) BlurEffect(r, r, TileMode.Decal) else null
}

@Composable
private fun EventRow(
    item: EventItem,
    query: String,
    condense: () -> Float,
    colors: CrystalBallScreenColors,
    measurer: androidx.compose.ui.text.TextMeasurer,
    anchor: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            LineIcon(SparklePath, colors.muted, 16f, 16f, 1.6f)
        }
        Spacer(Modifier.width(10.dp))
        EventText(item, query, condense, colors, measurer, anchor)
    }
}

@Composable
private fun EventText(
    item: EventItem,
    query: String,
    condense: () -> Float,
    colors: CrystalBallScreenColors,
    measurer: androidx.compose.ui.text.TextMeasurer,
    anchor: Modifier,
) {
    val title =
        remember(item.title, query, colors) {
            val mark = CrystalBallState.markOf(item.title, query)
            buildAnnotatedString {
                if (mark == null) append(item.title)
                else {
                    append(item.title.substring(0, mark.first))
                    withStyle(SpanStyle(color = colors.mark, fontWeight = FontWeight.Bold)) {
                        append(item.title.substring(mark.first, mark.last + 1))
                    }
                    append(item.title.substring(mark.last + 1))
                }
            }
        }
    Column(Modifier.fillMaxWidth()) {
        // The title condenses as its letter spacing eases to nothing: measured in draw, so a row
        // condensing doesn't recompose every frame, and only again when the spacing or the size
        // changes.
        Spacer(
            Modifier.fillMaxWidth().height(TitleLineH.dp).then(anchor).drawWithCache {
                val a = condense()
                val spacing = if (a > .995f) 0f else (1 - a) * .16f
                val laid =
                    measurer.measure(
                        title,
                        TitleStyle.copy(color = colors.ink, letterSpacing = spacing.em),
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        maxLines = 1,
                        constraints = Constraints(maxWidth = size.width.toInt().coerceAtLeast(0)),
                    )
                val top = Offset(0f, (size.height - laid.size.height) / 2f)
                onDrawBehind { drawText(laid, topLeft = top) }
            },
        )
        BasicText(
            item.venue,
            style = TextStyle(fontSize = 12.5.sp),
            color = { colors.muted },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun Modifier.anchor(state: CrystalBallState, slot: Slot, places: Places, d: Float) =
    onGloballyPositioned {
        val root = places.root ?: return@onGloballyPositioned
        if (!root.isAttached) return@onGloballyPositioned
        val p = root.localPositionOf(it, Offset.Zero)
        state.anchorAt(slot.k, Offset(p.x / d + 6f, p.y / d + it.size.height / d * .55f))
    }

@Composable
private fun HintText(
    state: CrystalBallState,
    slot: Slot,
    colors: CrystalBallScreenColors,
    places: Places,
    nothing: String,
) {
    val density = LocalDensity.current
    Column(Modifier.fillMaxWidth()) {
        BasicText(
            nothing,
            Modifier.anchor(state, slot, places, density.density),
            style = TitleStyle.copy(fontStyle = FontStyle.Italic),
            color = { colors.muted },
            maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HintWords.forEachIndexed { i, word ->
                val active = state.activeSlot == slot.k && state.activeChip == i
                Box(
                    Modifier.height(48.dp)
                        .focusProperties { canFocus = false }
                        .clickable(interactionSource = null, indication = null) {
                            if (state.pickable(slot)) state.pickHint(word)
                        }
                        .semantics {
                            role = Role.Button
                            selected = active
                            collectionItemInfo = CollectionItemInfo(i, 1, 0, 1)
                            onClick {
                                if (state.pickable(slot)) state.pickHint(word)
                                true
                            }
                        }
                        .testTag("hint-$word"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        word,
                        Modifier.background(if (active) colors.active else colors.card, ChipShape)
                            .drawBehind {
                                val w = 1.dp.toPx()
                                drawRoundRect(
                                    if (active) colors.accent else colors.line,
                                    topLeft = Offset(w / 2, w / 2),
                                    size = Size(size.width - w, size.height - w),
                                    cornerRadius = CornerRadius(size.height / 2),
                                    style = Stroke(w),
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        style = TextStyle(fontSize = 12.5.sp),
                        color = { colors.ink },
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveRegion(state: CrystalBallState, text: CrystalBallText) {
    val said =
        when (val a = state.announcement) {
            is Announcement.Count -> text.count(a.n)
            Announcement.NoSuggestions -> text.noSuggestions
            is Announcement.Picked -> text.picked(a.title)
            Announcement.Cleared -> text.cleared
            null -> ""
        }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = said
        },
    )
}

@Composable
private fun LineIcon(path: String, color: Color, w: Float, h: Float, stroke: Float) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(Modifier.size(w.dp, h.dp)) {
        val s = size.width / w
        scale(s, s, pivot = Offset.Zero) {
            drawPath(
                p,
                color,
                style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private const val FieldFont = 16.5f
private const val TitleLineH = 22f
private const val SweepReach = 37f
private const val BallR = 44f * .34f

// The halo's reach, the farthest the ball draws from its centre.
private const val BallReach = BallR * 2.6f + 1f
private val TitleStyle = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
private val ChipShape = RoundedCornerShape(50)
private const val SparklePath =
    "M8 1.8v3M8 11.2v3M1.8 8h3M11.2 8h3M3.7 3.7l1.8 1.8M10.5 10.5l1.8 1.8M12.3 3.7l-1.8 1.8M5.5 10.5l-1.8 1.8"
private const val HorizonPath = "M3 10.5c0-3 2.2-5 5-5s5 2 5 5M2 12.5h12"
private const val SweepPath = "M1 8c4-6 8-6 10-2s6 4 10-2"
