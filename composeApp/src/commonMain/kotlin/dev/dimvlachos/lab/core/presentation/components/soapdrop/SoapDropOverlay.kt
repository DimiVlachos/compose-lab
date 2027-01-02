package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SoapDropColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.newsreader_medium
import dev.dimvlachos.lab.resources.soapdrop_back
import dev.dimvlachos.lab.resources.soapdrop_byline
import dev.dimvlachos.lab.resources.soapdrop_caption
import dev.dimvlachos.lab.resources.soapdrop_comments
import dev.dimvlachos.lab.resources.soapdrop_first_name
import dev.dimvlachos.lab.resources.soapdrop_hdr
import dev.dimvlachos.lab.resources.soapdrop_hidden
import dev.dimvlachos.lab.resources.soapdrop_initials
import dev.dimvlachos.lab.resources.soapdrop_last_name
import dev.dimvlachos.lab.resources.soapdrop_like
import dev.dimvlachos.lab.resources.soapdrop_more
import dev.dimvlachos.lab.resources.soapdrop_photo_hide
import dev.dimvlachos.lab.resources.soapdrop_photo_show
import dev.dimvlachos.lab.resources.soapdrop_place
import dev.dimvlachos.lab.resources.soapdrop_save
import dev.dimvlachos.lab.resources.soapdrop_share
import dev.dimvlachos.lab.resources.soapdrop_shown
import dev.dimvlachos.lab.resources.soapdrop_time
import dev.dimvlachos.lab.resources.soapdrop_title
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private val Margin = 12.dp
private const val DegreesPerRadian = 57.29578f
private const val SmallestTarget = 48f
private val LeastEdge = 24.dp

private val logger = Logger.withTag("SoapDrop")

private const val PlaceOrder = 2f
private const val HdrOrder = 3f
private const val PhotoOrder = 5f
private const val BylineOrder = 6f
private const val TitleOrder = 7f
private const val CaptionOrder = 8f

private val SoapButton.order
    get() =
        when (this) {
            SoapButton.Back -> 1f
            SoapButton.More -> 4f
            SoapButton.Like -> 9f
            SoapButton.Comments -> 10f
            SoapButton.Save -> 11f
            SoapButton.Share -> 12f
        }

@Composable
internal fun SoapDropOverlay(
    state: SoapDropState,
    insets: WindowInsets,
    modifier: Modifier = Modifier,
    onSound: (SoapSound) -> Unit = {},
    onTouch: () -> Unit = {},
    pictures: SoapPictures = rememberSoapPictures(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    // The words are English only, so the layout is not mirrored.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier) {
            val width = maxWidth.value
            val height = maxHeight.value
            val density = LocalDensity.current
            val layout =
                rememberSoapLayout(
                    width,
                    height,
                    insets.getLeft(density, LayoutDirection.Ltr) / density.density,
                    insets.getRight(density, LayoutDirection.Ltr) / density.density,
                    insets.getBottom(density) / density.density,
                )
            remember(layout) { state.layout(width, height, layout.homes) }
            Stage(state, layout, pictures, reducedMotion, onSound, onTouch)
        }
    }
}

@Composable
private fun Stage(
    state: SoapDropState,
    layout: SoapLayout,
    pictures: SoapPictures,
    reducedMotion: Boolean,
    onSound: (SoapSound) -> Unit,
    onTouch: () -> Unit,
) {
    val colours = if (LabTheme.isDark) SoapDropColors.Dark else SoapDropColors.Light
    val wide = isWidePicture(state.width, state.height)
    val preview = LocalInspectionMode.current
    val painter = remember { SoapDropPainter() }
    val work = remember { Work() }
    val latestSound by rememberUpdatedState(onSound)
    val latestTouch by rememberUpdatedState(onTouch)
    val gestures by rememberUpdatedState(WindowInsets.systemGestures)
    SideEffect {
        state.reducedMotion = reducedMotion
        state.onSound = { latestSound(it) }
    }
    Picture(pictures, wide)
    val picture = pictures.of(wide)
    val shown = remember(wide) { Animatable(if (picture != null || preview) 1f else 0f) }
    LaunchedEffect(shown, picture != null) {
        if (picture != null) shown.animateTo(1f, tween(200))
    }
    LaunchedEffect(painter, picture, layout, colours) {
        if (picture != null) painter.paintFilm(state, picture, pictureHorizon(wide), colours)
    }
    FrameLoop(state, work)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancel(silently = true) }

    var focused by remember { mutableStateOf<SoapButton?>(null) }
    val photoFocus = remember { FocusRequester() }
    LaunchedEffect(state) {
        snapshotFlow { state.hidden }
            .collect { hidden ->
                if (hidden && focused != null) {
                    photoFocus.requestFocus()
                    focused = null
                }
            }
    }

    Box(
        Modifier.fillMaxSize()
            .semantics { isTraversalGroup = true }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    latestTouch()
                    val scale = this.density
                    var held = state.buttonAt(down.position.x / scale, down.position.y / scale)
                    val leftEdge =
                        maxOf(gestures.getLeft(this, LayoutDirection.Ltr), LeastEdge.roundToPx())
                    val rightEdge =
                        maxOf(gestures.getRight(this, LayoutDirection.Ltr), LeastEdge.roundToPx())
                    when {
                        held != null -> state.press(held.button)
                        down.position.x < leftEdge || down.position.x > size.width - rightEdge ->
                            state.waitForLift()
                        else -> state.touch(down.position.x / scale, down.position.y / scale)
                    }
                    down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        // A gesture the system takes over ends as a lift that is already consumed.
                        if (change == null || (!change.pressed && change.isConsumed)) {
                            state.cancel()
                            break
                        }
                        change.consume()
                        val at = change.position / scale
                        if (held != null && !held.holds(at.x, at.y)) {
                            state.release()
                            held = null
                        }
                        if (!change.pressed) {
                            state.release()
                            state.lift(at.x, at.y)
                            if (held != null && !state.hidden) state.act(held.button)
                            break
                        }
                    }
                }
            }
            .drawBehind {
                state.frame
                val start = TimeSource.Monotonic.markNow()
                with(painter) { draw(state, picture, pictureHorizon(wide), colours, shown.value) }
                work.drew(start.elapsedNow().inWholeMicroseconds)
            },
    ) {
        val back = stringResource(Res.string.soapdrop_back)
        val more = stringResource(Res.string.soapdrop_more)
        val like = stringResource(Res.string.soapdrop_like, Likes)
        val liked = stringResource(Res.string.soapdrop_like, Likes + 1)
        val comments = stringResource(Res.string.soapdrop_comments, Comments)
        val save = stringResource(Res.string.soapdrop_save)
        val share = stringResource(Res.string.soapdrop_share)
        val place = stringResource(Res.string.soapdrop_place)
        val hdr = stringResource(Res.string.soapdrop_hdr)
        // Read by the semantics alone, so that a Like composes nothing.
        val labels =
            remember(state, back, more, like, liked, comments, save, share) {
                mapOf<SoapButton, () -> String>(
                    SoapButton.Back to { back },
                    SoapButton.More to { more },
                    SoapButton.Like to { if (state.liked) liked else like },
                    SoapButton.Comments to { comments },
                    SoapButton.Save to { save },
                    SoapButton.Share to { share },
                )
            }

        @Composable
        fun piece(index: Int) {
            val home = layout.homes[index] ?: return
            val button = SoapButton.entries.firstOrNull { it.piece == index }
            val modifier =
                if (button != null) {
                    val label = labels.getValue(button)
                    remember(state, button, label) {
                        Modifier.button(
                            state,
                            button,
                            label,
                            // A hidden piece loses the focus by itself, before it can be passed on.
                            onFocus = { held ->
                                if (held) focused = button
                                else if (focused == button && !state.hidden) focused = null
                            },
                            onTouch = { latestTouch() },
                        )
                    }
                } else if (index == SoapPieces.Place || index == SoapPieces.Hdr) {
                    val words = if (index == SoapPieces.Hdr) hdr else place
                    val order = if (index == SoapPieces.Hdr) HdrOrder else PlaceOrder
                    remember(state, words, order) { Modifier.badge(state, words, order) }
                } else {
                    Modifier
                }
            Piece(
                state,
                index,
                home,
                colours,
                layout,
                ringed = { button != null && focused == button },
                modifier,
            )
        }

        for (index in SoapPieces.Back..SoapPieces.More) piece(index)
        Photo(state, photoFocus) { latestTouch() }
        Phrase(state, layout.byline, stringResource(Res.string.soapdrop_byline), BylineOrder)
        for (index in SoapPieces.Avatar..SoapPieces.Time) piece(index)
        Phrase(
            state,
            layout.title,
            stringResource(Res.string.soapdrop_title),
            TitleOrder,
            isHeading = true,
        )
        piece(SoapPieces.TitleFirst)
        piece(SoapPieces.TitleLast)
        Phrase(state, layout.caption, stringResource(Res.string.soapdrop_caption), CaptionOrder)
        for (word in 0 until SoapPieces.CaptionWords) piece(SoapPieces.Caption + word)
        for (index in SoapPieces.Like..SoapPieces.Share) piece(index)
        Announcer(state)
    }
}

private fun SoapDropState.act(button: SoapButton) {
    if (button == SoapButton.Like) toggleLike()
    if (button == SoapButton.Save) toggleSave()
}

// Where a button was drawn as a finger landed on it. The press is held to this box, as one flying
// home leaves a still finger.
private class ButtonBox(val button: SoapButton, piece: FloatingPiece) {
    private val x = piece.x + piece.bobX
    private val y = piece.y + piece.bobY
    private val angle = piece.angle + piece.bobX * .004f
    private val halfWidth = max(piece.width, SmallestTarget) / 2f
    private val halfHeight = max(piece.height, SmallestTarget) / 2f

    fun holds(atX: Float, atY: Float): Boolean {
        val dx = atX - x
        val dy = atY - y
        return abs(dx * cos(angle) + dy * sin(angle)) <= halfWidth &&
            abs(-dx * sin(angle) + dy * cos(angle)) <= halfHeight
    }
}

// The button under a point, where it is drawn: one flying home works on its way.
private fun SoapDropState.buttonAt(x: Float, y: Float): ButtonBox? {
    if (hidden) return null
    return SoapButton.entries.asReversed().firstNotNullOfOrNull {
        val piece = pieces[it.piece]
        if (!piece.present || piece.parked) null
        else ButtonBox(it, piece).takeIf { box -> box.holds(x, y) }
    }
}

private fun isActivation(key: Key) =
    key == Key.Enter || key == Key.NumPadEnter || key == Key.Spacebar || key == Key.DirectionCenter

private fun Modifier.badge(state: SoapDropState, words: String, order: Float) = semantics {
    contentDescription = words
    traversalIndex = order
    if (state.hidden) hideFromAccessibility()
}

private fun Modifier.button(
    state: SoapDropState,
    button: SoapButton,
    label: () -> String,
    onFocus: (Boolean) -> Unit,
    onTouch: () -> Unit,
): Modifier {
    // Only a key's own press is let go of as the focus leaves: a finger's is not the keyboard's.
    var keyed = false
    return focusProperties { canFocus = !state.hidden }
        .onFocusChanged {
            if (!it.isFocused && keyed) {
                keyed = false
                if (state.pressed == button) state.release()
            }
            onFocus(it.isFocused)
        }
        .onKeyEvent {
            if (!isActivation(it.key)) return@onKeyEvent false
            if (it.type == KeyEventType.KeyDown && state.pressed != button) {
                keyed = true
                onTouch()
                state.press(button)
            } else if (it.type == KeyEventType.KeyUp && keyed) {
                keyed = false
                if (state.pressed == button) {
                    state.release()
                    state.act(button)
                }
            }
            true
        }
        .focusable()
        .semantics {
            contentDescription = label()
            role = Role.Button
            traversalIndex = button.order
            if (button == SoapButton.Like) toggleableState = ToggleableState(state.liked)
            if (button == SoapButton.Save) toggleableState = ToggleableState(state.saved)
            onClick {
                onTouch()
                state.act(button)
                true
            }
            if (state.hidden) hideFromAccessibility()
        }
}

@Composable
private fun Piece(
    state: SoapDropState,
    index: Int,
    home: Rect,
    colours: SoapDropColors,
    layout: SoapLayout,
    ringed: () -> Boolean,
    modifier: Modifier,
) {
    val keyboard = LocalInputModeManager.current
    val piece = state.pieces[index]
    Box(
        Modifier.offset(home.left.dp - Margin, home.top.dp - Margin)
            .size(home.width.dp + Margin * 2, home.height.dp + Margin * 2)
            .graphicsLayer {
                state.frame
                translationX = (piece.x - piece.homeX + piece.bobX) * density
                translationY = (piece.y - piece.homeY + piece.bobY + piece.dip * 1.6f) * density
                rotationZ = (piece.angle + piece.bobX * .004f) * DegreesPerRadian
                scaleX = 1f - piece.dip * .06f
                scaleY = scaleX
                alpha = if (piece.parked) 0f else state.pieceAlpha
                // The words' shadows reach past their boxes, into the margin.
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        Box(
            Modifier.offset(Margin, Margin)
                .size(home.width.dp, home.height.dp)
                .then(modifier)
                .drawBehind {
                    face(state, layout.faces[index] ?: return@drawBehind, colours)
                    if (ringed() && keyboard.inputMode == InputMode.Keyboard) focusRing()
                },
        )
    }
}

private fun DrawScope.focusRing() {
    val out = 3.25.dp.toPx()
    drawRoundRect(
        SoapDropColors.Focus,
        topLeft = Offset(-out, -out),
        size = Size(size.width + out * 2, size.height + out * 2),
        cornerRadius = CornerRadius(size.height / 2f + out),
        style = Stroke(2.5.dp.toPx()),
    )
}

@Composable
private fun Photo(state: SoapDropState, focus: FocusRequester, onTouch: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    var keyed by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    // Both looked up ahead, and read by the semantics alone: the frame of a touch has no time to.
    val show = stringResource(Res.string.soapdrop_photo_show)
    val hide = stringResource(Res.string.soapdrop_photo_hide)
    val drop = {
        onTouch()
        state.toggleAtMiddle()
    }
    Box(
        Modifier.fillMaxSize()
            // Composed after the top row for the focus order, and under everything: Android drops
            // what a later node with semantics covers from its accessibility tree.
            .zIndex(-1f)
            .focusRequester(focus)
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) keyed = false
            }
            .onKeyEvent {
                if (!isActivation(it.key)) return@onKeyEvent false
                if (it.type == KeyEventType.KeyDown) {
                    keyed = true
                } else if (it.type == KeyEventType.KeyUp && keyed) {
                    keyed = false
                    drop()
                }
                true
            }
            .focusable()
            .semantics {
                contentDescription = if (state.hidden) show else hide
                role = Role.Button
                traversalIndex = PhotoOrder
                onClick {
                    drop()
                    true
                }
            }
            .drawBehind {
                if (!focused || input.inputMode != InputMode.Keyboard) return@drawBehind
                val inset = 5.dp.toPx()
                drawRect(
                    SoapDropColors.Focus,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    style = Stroke(2.dp.toPx()),
                )
            },
    )
}

@Composable
private fun Phrase(
    state: SoapDropState,
    place: Rect?,
    words: String,
    order: Float,
    isHeading: Boolean = false,
) {
    if (place == null) return
    Box(
        Modifier.offset(place.left.dp, place.top.dp)
            .size(place.width.dp, place.height.dp)
            .semantics {
                contentDescription = words
                traversalIndex = order
                if (isHeading) heading()
                if (state.hidden) hideFromAccessibility()
            },
    )
}

@Composable
private fun Announcer(state: SoapDropState) {
    var said by remember { mutableStateOf("") }
    val hidden = stringResource(Res.string.soapdrop_hidden)
    val shown = stringResource(Res.string.soapdrop_shown)
    LaunchedEffect(state, hidden, shown) {
        snapshotFlow { state.hidden }.drop(1).collect { said = if (it) hidden else shown }
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = said
        },
    )
}

@Composable
private fun Picture(pictures: SoapPictures, wide: Boolean) {
    if (LocalInspectionMode.current) {
        // A preview draws one frame, so the picture is read in it: reading does not suspend.
        remember(pictures, wide) {
            CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
                if (pictures.of(wide) == null) pictures.fetch(wide, ::readSoapPicture)
            }
        }
    } else {
        LaunchedEffect(pictures, wide) {
            if (pictures.of(wide) == null) {
                val start = TimeSource.Monotonic.markNow()
                if (pictures.fetch(wide, pictures.load)) {
                    logger.i { "pictures in ${start.elapsedNow().inWholeMilliseconds} ms" }
                }
            }
        }
    }
}

// Without its picture the film and the controls stand on the plain deep colour, and still work.
private suspend fun SoapPictures.fetch(
    wide: Boolean,
    read: suspend (Boolean) -> ImageBitmap,
): Boolean =
    try {
        keep(wide, read(wide))
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(e) { "picture failed to load" }
        false
    }

private class Work {
    private var toggle = 0
    private var running = false
    private var hiding = false
    private var flying = 0
    private var frames = 0
    private var total = 0L
    private var worst = 0L
    private var frame = 0L

    fun drew(microseconds: Long) {
        frame += microseconds
    }

    fun stepped(state: SoapDropState, microseconds: Long) {
        if (state.toggles != toggle) {
            report()
            toggle = state.toggles
            running = true
            hiding = state.hidden
            flying = state.flyingAtToggle
        }
        if (running) {
            // The drawing of the last step is this frame's share with it.
            val spent = frame + microseconds
            frames++
            total += spent
            worst = max(worst, spent)
            if (state.still) report()
        }
        frame = 0L
    }

    private fun report() {
        if (!running) return
        running = false
        val mean = if (frames > 0) total / frames / 1000f else 0f
        logger.i {
            "${if (hiding) "hide" else "show"}, $flying flying at start, $frames frames, " +
                "work $mean ms mean, ${worst / 1000f} ms worst"
        }
        frames = 0
        total = 0L
        worst = 0L
    }
}

@Composable
private fun FrameLoop(state: SoapDropState, work: Work) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                // At rest the loop sleeps, until a touch or a button wakes it.
                if (state.settled) {
                    val seen = state.wake
                    snapshotFlow { state.wake }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing.
                    val dt = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    val start = TimeSource.Monotonic.markNow()
                    state.advance(dt)
                    work.stepped(state, start.elapsedNow().inWholeMicroseconds)
                }
            }
        }
    }
}

private const val Likes = 128
private const val Comments = 14
private const val Side = 16f
private const val Foot = 24f
private const val WideFoot = 16f
private const val TopRowCentre = 35f
private const val TopRowClear = 66f
private const val Gap = 8f
private const val RoundButton = 46f
private const val Badge = 28f
private const val WidestText = 440f
private const val TitleSize = 35f
private const val TitleLine = 40f
private const val SmallestTitle = 20f
private const val TitleStep = 1f

private enum class Icon(val path: String?, val size: Float, val stroke: Float = 1.8f) {
    Back("M14.5 5.5L8 12l6.5 6.5", 22f),
    Place(
        "M12 21c4.200-4.700 6.500-8 6.500-11.200a6.500 6.500 0 10-13 0C5.500 13 7.800 16.300 12 21z",
        15f,
        2.2f,
    ),
    More(null, 22f),
    Heart(
        "M12 20.300C5.800 15.900 3.200 12.700 3.200 9.200A4.700 4.700 0 0112 6.900a4.700 4.700 0 018.800 2.300" +
            "c0 3.500-2.600 6.700-8.800 11.100z",
        22f,
    ),
    Comment(
        "M12 4.500c-4.900 0-8.700 3.200-8.700 7.300 0 2.200 1.100 4.100 2.900 5.500l-.7 3.200 3.700-1.700" +
            "c.9.2 1.8.3 2.800.3 4.900 0 8.700-3.200 8.700-7.300S16.900 4.500 12 4.500z",
        22f,
    ),
    Bookmark("M6.500 4.500h11v15.500L12 15.800 6.500 20z", 22f),
    Share(
        "M12 15V4M8 7.600L12 3.700l4 3.900M5.500 12.500V19a1.300 1.300 0 001.300 1.300h10.400a1.300 1.300 0 001.300-1.300v-6.500",
        22f,
    );

    val outline by lazy { path?.let { PathParser().parsePathString(it).toPath() } }
}

private sealed interface Face {
    class Words(val text: TextLayoutResult, val second: Boolean = false) : Face

    class Chip(
        val icon: Icon?,
        val iconAt: Offset,
        val text: TextLayoutResult?,
        val textAt: Offset,
        val next: TextLayoutResult? = null,
    ) : Face
}

private class SoapLayout(
    val homes: List<Rect?>,
    val faces: List<Face?>,
    val byline: Rect,
    val title: Rect,
    val caption: Rect,
)

private data class SoapWords(
    val place: String,
    val hdr: String,
    val initials: String,
    val firstName: String,
    val lastName: String,
    val time: String,
    val title: String,
    val caption: String,
)

@Composable
private fun rememberSoapLayout(
    width: Float,
    height: Float,
    left: Float,
    right: Float,
    bottom: Float,
): SoapLayout {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val sans =
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        )
    val serif = FontFamily(Font(Res.font.newsreader_medium, FontWeight.Medium))
    val place = stringResource(Res.string.soapdrop_place)
    val hdr = stringResource(Res.string.soapdrop_hdr)
    val initials = stringResource(Res.string.soapdrop_initials)
    val firstName = stringResource(Res.string.soapdrop_first_name)
    val lastName = stringResource(Res.string.soapdrop_last_name)
    val time = stringResource(Res.string.soapdrop_time)
    val title = stringResource(Res.string.soapdrop_title)
    val caption = stringResource(Res.string.soapdrop_caption)
    val words = SoapWords(place, hdr, initials, firstName, lastName, time, title, caption)
    return remember(width, height, left, right, bottom, density, sans, serif, words) {
        SoapTypesetter(measurer, density, sans, serif)
            .layout(words, width, height, left, right, bottom)
    }
}

private class SoapTypesetter(
    private val measurer: TextMeasurer,
    private val density: Density,
    sans: FontFamily,
    serif: FontFamily,
) {
    // A chip has one height, so its words stop growing early.
    private val chipDensity = Density(density.density, density.fontScale.coerceAtMost(1.3f))
    private val scale = density.density
    private val chipStyle =
        TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    private val badgeStyle = chipStyle.copy(fontSize = 12.5.sp)
    private val hdrStyle = badgeStyle.copy(letterSpacing = .04.em)
    private val initialsStyle = chipStyle.copy(fontSize = 12.sp)
    private val numberStyle = chipStyle.copy(fontFeatureSettings = "tnum")
    private val nameStyle = chipStyle.copy(fontSize = 13.5.sp)
    private val timeStyle = nameStyle.copy(fontWeight = FontWeight.Medium)
    private val exact = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    private val titleStyle =
        TextStyle(
            fontFamily = serif,
            fontWeight = FontWeight.Medium,
            fontSize = TitleSize.sp,
            lineHeight = TitleLine.sp,
            lineHeightStyle = exact,
            letterSpacing = (-.02).em,
        )
    private val captionStyle =
        TextStyle(
            fontFamily = sans,
            fontWeight = FontWeight.Medium,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            lineHeightStyle = exact,
        )

    private val homes = arrayOfNulls<Rect>(SoapPieces.Count)
    private val faces = arrayOfNulls<Face>(SoapPieces.Count)

    private val TextLayoutResult.across
        get() = size.width / scale

    private val TextLayoutResult.down
        get() = size.height / scale

    private fun measure(text: String, style: TextStyle) =
        measurer.measure(text, style, softWrap = false, maxLines = 1, density = density)

    private fun label(
        text: String,
        style: TextStyle,
        widest: Float = Float.MAX_VALUE,
        density: Density = chipDensity,
    ) =
        measurer.measure(
            text,
            style,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            constraints =
                if (widest == Float.MAX_VALUE) Constraints()
                else Constraints(maxWidth = (widest * scale).toInt().coerceAtLeast(0)),
            density = density,
        )

    private fun put(index: Int, x: Float, y: Float, width: Float, height: Float, face: Face) {
        homes[index] = Rect(x, y, x + width, y + height)
        faces[index] = face
    }

    private fun centred(text: TextLayoutResult, width: Float, height: Float) =
        Offset((width - text.across) / 2f * scale, (height - text.down) / 2f * scale)

    private fun iconAt(icon: Icon, x: Float, height: Float) =
        Offset(x * scale, (height - icon.size) / 2f * scale)

    private fun round(index: Int, x: Float, centreY: Float, icon: Icon) {
        val inset = (RoundButton - icon.size) / 2f
        val face = Face.Chip(icon, iconAt(icon, inset, RoundButton), null, Offset.Zero)
        put(index, x, centreY - RoundButton / 2f, RoundButton, RoundButton, face)
    }

    private fun counted(
        index: Int,
        x: Float,
        centreY: Float,
        icon: Icon,
        count: TextLayoutResult,
        next: TextLayoutResult?,
    ) {
        val width = countedWidth(count)
        val textAt = Offset((13f + icon.size + 7f) * scale, (RoundButton - count.down) / 2f * scale)
        val face = Face.Chip(icon, iconAt(icon, 13f, RoundButton), count, textAt, next)
        put(index, x, centreY - RoundButton / 2f, width, RoundButton, face)
    }

    private fun countedWidth(count: TextLayoutResult) =
        maxOf(RoundButton, 13f + 22f + 7f + count.across + 16f)

    fun layout(
        words: SoapWords,
        width: Float,
        height: Float,
        left: Float,
        right: Float,
        bottom: Float,
    ): SoapLayout {
        topRow(words, width, left, right)
        val wide = width > height
        val foot = height - bottom - if (wide) WideFoot else Foot
        val start = Side + left
        val end = width - Side - right
        val likes = label(Likes.toString(), numberStyle)
        val comments = label(Comments.toString(), chipStyle)
        val likeWidth = countedWidth(likes)
        val acts = likeWidth + countedWidth(comments) + RoundButton * 2 + Gap * 3
        val actsCentre = foot - RoundButton / 2f
        val likeAt = if (wide) end - acts else start
        counted(
            SoapPieces.Like,
            likeAt,
            actsCentre,
            Icon.Heart,
            likes,
            label((Likes + 1).toString(), numberStyle),
        )
        counted(
            SoapPieces.Comments,
            likeAt + likeWidth + Gap,
            actsCentre,
            Icon.Comment,
            comments,
            null,
        )
        round(SoapPieces.Save, end - RoundButton * 2 - Gap, actsCentre, Icon.Bookmark)
        round(SoapPieces.Share, end - RoundButton, actsCentre, Icon.Share)
        val textWidth = if (wide) minOf(WidestText, end - start - Foot - acts) else end - start
        val textFoot = if (wide) foot else foot - RoundButton - 15f
        return textBlock(words, start, textWidth, textFoot)
    }

    private fun topRow(words: SoapWords, width: Float, left: Float, right: Float) {
        round(SoapPieces.Back, 12f + left, TopRowCentre, Icon.Back)
        round(SoapPieces.More, width - 12f - right - RoundButton, TopRowCentre, Icon.More)
        val content = width - left - right - 24f
        fun roomBeside(badge: Float?) =
            content - RoundButton * 2 - if (badge != null) badge + Gap * 5 else Gap * 4
        val whole = label(words.place, badgeStyle)
        // Narrower than this there is no room for both badges. HDR also goes before the place name
        // would be cut.
        val hdr =
            if (width >= 340f) {
                label(words.hdr, hdrStyle).takeIf {
                    whole.size.width <= ((roomBeside(20f + it.across) - 38f) * scale).toInt()
                }
            } else {
                null
            }
        val hdrWidth = hdr?.let { 20f + it.across }
        val place = label(words.place, badgeStyle, roomBeside(hdrWidth) - 38f)
        val placeWidth = 8f + 15f + 4f + place.across + 11f
        val group = placeWidth + if (hdrWidth != null) Gap + hdrWidth else 0f
        val x = left + (width - left - right - group) / 2f
        val y = TopRowCentre - Badge / 2f
        val textAt = Offset(27f * scale, (Badge - place.down) / 2f * scale)
        put(
            SoapPieces.Place,
            x,
            y,
            placeWidth,
            Badge,
            Face.Chip(Icon.Place, iconAt(Icon.Place, 8f, Badge), place, textAt),
        )
        if (hdr != null && hdrWidth != null) {
            val face = Face.Chip(null, Offset.Zero, hdr, centred(hdr, hdrWidth, Badge))
            put(SoapPieces.Hdr, x + placeWidth + Gap, y, hdrWidth, Badge, face)
        }
    }

    private class Item(
        val index: Int,
        val gap: Float,
        val width: Float,
        val height: Float,
        val face: Face,
    ) {
        var x = 0f
        var line = 0
    }

    private fun flow(items: List<Item>, widest: Float): Int {
        var x = 0f
        var line = 0
        items.forEach {
            var at = if (x > 0f) x + it.gap else 0f
            if (x > 0f && at + it.width > widest) {
                line++
                at = 0f
            }
            it.x = at
            it.line = line
            x = at + it.width
        }
        return line + 1
    }

    private fun textBlock(
        words: SoapWords,
        start: Float,
        textWidth: Float,
        textFoot: Float,
    ): SoapLayout {
        val name = nameRow(words, textWidth)
        val row = name.maxOf { it.height }

        var titleSize = sp(TitleSize)
        var titleLine = sp(TitleLine)
        var title = titleWords(words.title, titleStyle, sp(TitleSize * .22f), titleLine)
        var titleHeight = flow(title, textWidth) * titleLine

        val full =
            measurer.measure(
                words.caption,
                captionStyle,
                constraints = Constraints(maxWidth = (textWidth * scale).toInt().coerceAtLeast(1)),
                density = density,
            )
        val captionLine = sp(20f)
        fun spare() = textFoot - TopRowClear - row - 5f - titleHeight - 3f
        val lines = (spare() / captionLine).toInt().coerceIn(0, full.lineCount)
        // With the caption gone, the title gives way until the block is clear of the top row.
        while (spare() < 0f && titleSize > SmallestTitle) {
            titleSize = max(SmallestTitle, titleSize - TitleStep)
            titleLine = titleSize * TitleLine / TitleSize
            val style =
                with(density) {
                    titleStyle.copy(
                        fontSize = titleSize.dp.toSp(),
                        lineHeight = titleLine.dp.toSp(),
                    )
                }
            title = titleWords(words.title, style, titleSize * .22f, titleLine)
            titleHeight = flow(title, textWidth) * titleLine
        }
        val captionTop = textFoot - lines * captionLine
        val titleTop = captionTop - 3f - titleHeight
        val nameTop = titleTop - 5f - row

        name.forEach {
            val y = nameTop + (row - it.height) / 2f
            put(it.index, start + it.x, y, it.width, it.height, it.face)
        }
        title.forEach {
            put(
                it.index,
                start + it.x,
                titleTop + it.line * titleLine,
                it.width,
                it.height,
                it.face,
            )
        }
        captionWords(words.caption, full, lines, start, captionTop, textWidth)

        return SoapLayout(
            homes.toList(),
            faces.toList(),
            byline = Rect(start, nameTop, start + name.maxOf { it.x + it.width }, titleTop - 5f),
            title = Rect(start, titleTop, start + title.maxOf { it.x + it.width }, captionTop - 3f),
            caption =
                Rect(start, captionTop - if (lines == 0) 1f else 0f, start + textWidth, textFoot),
        )
    }

    // One line: where the words do not fit, the last one that does ends in an ellipsis.
    private fun nameRow(words: SoapWords, widest: Float): List<Item> {
        val initials = label(words.initials, initialsStyle)
        val face = Face.Chip(null, Offset.Zero, initials, centred(initials, Badge, Badge))
        val row = mutableListOf(Item(SoapPieces.Avatar, 0f, Badge, Badge, face))

        val parts =
            listOf(
                Triple(SoapPieces.FirstName, words.firstName, Gap),
                Triple(SoapPieces.LastName, words.lastName, sp(13.5f * .28f)),
                Triple(SoapPieces.Time, words.time, 10f),
            )
        fun style(index: Int) = if (index == SoapPieces.Time) timeStyle else nameStyle
        val whole = parts.map { (index, word) -> measure(word, style(index)) }
        val starts = FloatArray(parts.size)
        var end = Badge
        parts.forEachIndexed { i, (_, _, gap) ->
            starts[i] = end + gap
            end = starts[i] + whole[i].across
        }

        var last = parts.lastIndex
        var ending: TextLayoutResult? = null
        if (end > widest) {
            while (last >= 0) {
                val (index, word) = parts[last]
                val text = measure("$word…", style(index))
                if (starts[last] + text.across <= widest) {
                    ending = text
                    break
                }
                last--
            }
            if (ending == null) {
                last = 0
                val (index, word) = parts[0]
                ending = label(word, style(index), widest - starts[0], density)
            }
        }

        for (i in 0..last) {
            val (index, _, gap) = parts[i]
            val text = ending?.takeIf { i == last } ?: whole[i]
            val shown = Face.Words(text, second = index == SoapPieces.Time)
            row += Item(index, gap, text.across, text.down, shown)
        }
        var x = 0f
        row.forEach {
            it.x = x + it.gap
            x = it.x + it.width
        }
        return row
    }

    private fun titleWords(title: String, style: TextStyle, gap: Float, line: Float) =
        title.split(' ').take(2).mapIndexed { i, word ->
            val text = measure(word, style)
            Item(SoapPieces.TitleFirst + i, gap, text.across, line, Face.Words(text))
        }

    private fun sp(value: Float) = with(density) { value.sp.toDp().value }

    // Each word floats by itself, from where the whole paragraph puts it. What no longer fits the
    // stage ends in an ellipsis.
    private fun captionWords(
        caption: String,
        full: TextLayoutResult,
        lines: Int,
        start: Float,
        top: Float,
        textWidth: Float,
    ) {
        var from = 0
        val words =
            caption.split(' ').take(SoapPieces.CaptionWords).map { word ->
                val at = caption.indexOf(word, from)
                from = at + word.length
                at to word
            }
        val kept = words.filter { (at, _) -> full.getLineForOffset(at) < lines }
        var last = kept.size - 1
        var ending: TextLayoutResult? = null
        if (lines < full.lineCount) {
            while (last >= 0) {
                val (at, word) = kept[last]
                val text = measure("$word…", captionStyle)
                if (full.getHorizontalPosition(at, true) + text.size.width <= textWidth * scale) {
                    ending = text
                    break
                }
                last--
            }
        }
        for (i in 0..last) {
            val (at, word) = kept[i]
            val text = ending?.takeIf { i == last } ?: measure(word, captionStyle)
            val line = full.getLineForOffset(at)
            val x = start + full.getHorizontalPosition(at, true) / scale
            val y = top + (full.getLineBaseline(line) - text.firstBaseline) / scale
            put(SoapPieces.Caption + i, x, y, text.across, text.down, Face.Words(text))
        }
    }
}

// CSS blurs by half its blur radius; Skia by .577 of the radius and half a pixel.
private fun DrawScope.textShadow(alpha: Float, x: Float, y: Float, blur: Float) =
    Shadow(
        SoapDropColors.TextShadow.copy(alpha = alpha),
        Offset(x * density, y * density),
        ((blur * density / 2f - .5f) / .57735f).coerceAtLeast(.1f),
    )

private fun DrawScope.face(state: SoapDropState, face: Face, colours: SoapDropColors) {
    when (face) {
        is Face.Words -> {
            val colour = if (face.second) colours.textSecond else colours.text
            drawText(face.text, colour, shadow = textShadow(.4f, 1f, 3f, 7f))
            drawText(face.text, colour, shadow = textShadow(.5f, 0f, 1f, 2f))
        }
        is Face.Chip -> {
            chip(colours)
            icon(state, face, colours)
            val text = face.text ?: return
            if (face.next == null) {
                drawText(text, colours.chipInk, face.textAt)
                return
            }
            val row = 20.sp.toPx()
            val y = (size.height - row) / 2f
            val rolled = row * easeInOut(state.roll)
            clipRect(top = y, bottom = y + row) {
                val inRow = Offset(face.textAt.x, y + (row - text.size.height) / 2f - rolled)
                drawText(text, colours.chipInk, inRow)
                drawText(face.next, colours.chipInk, inRow + Offset(0f, row))
            }
        }
    }
}

private fun easeInOut(t: Float): Float {
    if (t < .5f) return 4f * t * t * t
    val rest = -2f * t + 2f
    return 1f - rest * rest * rest / 2f
}

// Compose has no inset shadow: the rim and the edge are what a shifted copy of the
// capsule leaves uncovered.
private fun DrawScope.chip(colours: SoapDropColors) {
    val radius = CornerRadius(size.height / 2f)
    val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), radius)) }
    // CSS's 155 degrees.
    val towards = Offset(.4226f, .9063f)
    val reach = (size.width * towards.x + size.height * towards.y) / 2f
    drawPath(
        shape,
        Brush.linearGradient(
            .35f to colours.chip,
            1f to colours.chipLow,
            start = center - towards * reach,
            end = center + towards * reach,
        ),
    )
    inset(shape, Offset(.8.dp.toPx(), 1.dp.toPx()), colours.chipRim)
    inset(shape, Offset(-.8.dp.toPx(), -1.4.dp.toPx()), colours.chipEdge)
}

private fun DrawScope.inset(shape: Path, by: Offset, colour: Color) {
    val moved = Path().apply { addPath(shape, by) }
    drawPath(Path.combine(PathOperation.Difference, shape, moved), colour)
}

private fun DrawScope.icon(state: SoapDropState, face: Face.Chip, colours: SoapDropColors) {
    val icon = face.icon ?: return
    val unit = icon.size.dp.toPx() / 24f
    translate(face.iconAt.x, face.iconAt.y) {
        scale(unit, unit, pivot = Offset.Zero) {
            val outline = icon.outline
            val line = Stroke(icon.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            var ink = colours.chipInk
            when (icon) {
                Icon.More ->
                    listOf(5.5f, 12f, 18.5f).forEach { drawCircle(ink, 1.8f, Offset(it, 12f)) }
                Icon.Place -> drawCircle(ink, 1.9f, Offset(12f, 9.8f), style = line)
                Icon.Heart -> {
                    val bounds = outline!!.getBounds()
                    val middle = Offset(bounds.center.x, bounds.top + bounds.height * .54f)
                    val amount = state.likeAmount.coerceAtLeast(0f)
                    scale(amount, amount, pivot = middle) { drawPath(outline, colours.heart) }
                    if (state.likeAmount > .5f) ink = colours.heart
                }
                Icon.Bookmark -> {
                    val top = outline!!.getBounds().top
                    scale(1f, state.saveAmount.coerceIn(0f, 1f), pivot = Offset(12f, top)) {
                        drawPath(outline, ink)
                    }
                }
                else -> Unit
            }
            if (outline != null) drawPath(outline, ink, style = line)
        }
    }
}
