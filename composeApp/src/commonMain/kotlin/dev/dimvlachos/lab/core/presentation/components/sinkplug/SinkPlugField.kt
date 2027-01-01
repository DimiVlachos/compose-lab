package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.sinkplug_back
import dev.dimvlachos.lab.resources.sinkplug_bring_back
import dev.dimvlachos.lab.resources.sinkplug_clear
import dev.dimvlachos.lab.resources.sinkplug_cleared
import dev.dimvlachos.lab.resources.sinkplug_emptied
import dev.dimvlachos.lab.resources.sinkplug_label
import dev.dimvlachos.lab.resources.sinkplug_placeholder
import dev.dimvlachos.lab.resources.sinkplug_put_in
import kotlin.coroutines.CoroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal const val LongestText = 200

private const val PlugReach = 84

// What is most often typed, pictured beforehand: a letter's two pictures are too much for a frame.
private const val Typed = "abcdefghijklmnopqrstuvwxyz"

// On a wider field the letters would cross it to the drain in leaps.
internal const val WidestField = 400
private const val LetterScale = 1.3f
private const val LongestFrame = .05f

internal class SinkPlugWords(
    val label: String,
    val placeholder: String,
    val clear: String,
    val putIn: String,
    val emptied: String,
    private val bringBack: String,
    private val cleared: String,
    private val back: String,
) {
    fun bringBack(text: String) = bringBack.replace("%1\$s", text)

    fun cleared(text: String) = cleared.replace("%1\$s", text)

    fun back(text: String) = back.replace("%1\$s", text)
}

@Composable
internal fun sinkPlugWords(): SinkPlugWords =
    SinkPlugWords(
        label = stringResource(Res.string.sinkplug_label),
        placeholder = stringResource(Res.string.sinkplug_placeholder),
        clear = stringResource(Res.string.sinkplug_clear),
        putIn = stringResource(Res.string.sinkplug_put_in),
        emptied = stringResource(Res.string.sinkplug_emptied),
        bringBack = stringResource(Res.string.sinkplug_bring_back),
        cleared = stringResource(Res.string.sinkplug_cleared),
        back = stringResource(Res.string.sinkplug_back),
    )

@Stable
internal class SinkPlugFieldState(initial: String) {
    val field = TextFieldState(initial)
    val scroll = ScrollState(0)
    val text = FieldText(field, scroll)
    var onSound: (SinkPlugSound) -> Unit = {}
    val plug = SinkPlugState(text) { onSound(it) }
    var places: List<PiecePlace> = emptyList()

    val caretHidden by derivedStateOf {
        plug.picture
        plug.batches.any { it.returning }
    }
}

internal class FieldText(
    private val field: TextFieldState,
    private val live: ScrollState,
) : SinkPlugText {
    // The field cannot scroll to where it was before the text that came back is laid out.
    var awaited by mutableStateOf<Int?>(null)
        private set

    override val text
        get() = field.text.toString()

    override val selection
        get() = field.selection

    override val scroll
        get() = awaited ?: live.value

    override fun clear() {
        awaited = null
        field.clearText()
    }

    override fun restore(text: String, selection: TextRange, scroll: Int) {
        field.edit {
            replace(0, length, text)
            this.selection = selection
        }
        awaited = scroll
    }

    fun settle() {
        val to = awaited ?: return
        awaited = null
        live.dispatchRawDelta((to - live.value).toFloat())
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal object SinkPlugInput : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        for (i in 0 until length) {
            val char = charAt(i)
            if (char == '\n' || char == '\r') replace(i, i + 1, " ")
        }
        for (i in changes.changeCount - 1 downTo 0) {
            val over = length - LongestText
            if (over <= 0) return
            val put = changes.getRange(i)
            val most = put.max - over
            val characters = cutPieces(asCharSequence().substring(0, put.max), words = false)
            val end = characters.lastOrNull { it.end <= most }?.end ?: 0
            delete(max(end, put.min), put.max)
        }
    }
}

private data class LookKey(
    val width: Float,
    val density: Float,
    val fontScale: Float,
    val night: Boolean,
    val shaded: Boolean,
    val placeholder: String,
)

internal class SinkPlugLook(
    val key: Any,
    val colors: SinkPlugColors,
    val pictures: SinkPlugPictures,
    val sprites: SinkPlugSprites,
    val placeholder: SinkPlugPlaceholder,
)

// The bake. Watch composes its next run before it lets this one go, so it passes from run to run,
// and goes once the demo is left.
internal class SinkPlugKept {
    var look by mutableStateOf<SinkPlugLook?>(null)

    private var holders = 0

    fun hold(): RememberObserver {
        holders++
        return object : RememberObserver {
            override fun onRemembered() = Unit

            override fun onForgotten() = letGo()

            override fun onAbandoned() = letGo()
        }
    }

    private fun letGo() {
        if (--holders == 0) look = null
    }
}

@Composable
internal fun SinkPlugField(
    state: SinkPlugFieldState,
    modifier: Modifier = Modifier,
    words: SinkPlugWords = sinkPlugWords(),
    kept: SinkPlugKept = remember { SinkPlugKept() },
    reducedMotion: Boolean = false,
    baking: CoroutineContext = Dispatchers.Default,
) {
    remember(kept) { kept.hold() }
    val colors = if (LabTheme.isDark) SinkPlugColors.Dark else SinkPlugColors.Light
    val plug = state.plug
    SideEffect { plug.reducedMotion = reducedMotion }
    val outer = LocalDensity.current
    val inner = Density(outer.density, min(outer.fontScale, LetterScale))
    val bold = FontFamily(Font(Res.font.instrument_sans_bold, FontWeight.Bold))
    val medium = FontFamily(Font(Res.font.instrument_sans_medium, FontWeight.Medium))
    val letters =
        TextStyle(
            color = colors.letter,
            fontFamily = bold,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            textDirection = TextDirection.Content,
        )
    val shader = rememberPixelShader(SinkPlugShaderSource)
    FrameLoop(plug)

    // The light, the chain and the metal are drawn from one side, so nothing mirrors.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier.widthIn(max = WidestField.dp).fillMaxWidth().height(BasinHeight.dp),
        ) {
            val width = maxWidth.value
            Bake(
                kept,
                width,
                colors,
                shaded = shader != null,
                words.placeholder,
                letters,
                TextStyle(
                    fontFamily = medium,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp,
                ),
                inner,
                state,
                baking,
            )
            val look = kept.look
            val painter =
                remember(look, shader) {
                    look?.let {
                        SinkPlugPainter(
                            it.pictures,
                            it.colors,
                            it.sprites,
                            shader.takeIf { _ -> it.pictures.water == null },
                        )
                    }
                }
            val faded = remember { Animatable(if (kept.look != null) 1f else 0f) }
            LaunchedEffect(painter != null) {
                if (painter != null) faded.animateTo(1f, tween(if (reducedMotion) 0 else 200))
            }
            var focused by remember { mutableStateOf(false) }
            val ring = ring(reducedMotion) { focused }

            Box(
                Modifier.fillMaxSize()
                    .onSizeChanged { plug.resize(it.width / outer.density) }
                    .drawWithContent {
                        drawContent()
                        focusRing(colors.link, ring.value)
                        if (painter != null) {
                            follow(state)
                            val geometry = plug.geometry
                            val line =
                                composingLine(
                                    state.places,
                                    state.field.composition,
                                    geometry.textStart,
                                    geometry.textWidth,
                                    plug.scroll,
                                )
                            with(painter) { drawAbove(plug, line) }
                        }
                    },
            ) {
                Spacer(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            alpha = faded.value
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .drawBehind {
                            if (painter != null) {
                                follow(state)
                                with(painter) {
                                    drawBelow(plug, look?.placeholder, smooth(0f, 1f, plug.hint))
                                }
                            }
                        },
                )
                CompositionLocalProvider(
                    LocalDensity provides inner,
                    LocalTextSelectionColors provides
                        TextSelectionColors(colors.link, colors.selection),
                ) {
                    val textWidth = SinkPlugGeometry(width).textWidth
                    val textStart = SinkPlugGeometry(width).textStart
                    val focus = LocalFocusManager.current
                    BasicTextField(
                        state = state.field,
                        modifier =
                            Modifier.width((textStart + textWidth).dp)
                                .fillMaxHeight()
                                .onFocusChanged { focused = it.isFocused }
                                .semantics { contentDescription = words.label }
                                .testTag("search"),
                        textStyle =
                            if (painter == null) letters
                            else letters.copy(color = Color.Transparent),
                        cursorBrush = SolidColor(colors.caret),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        inputTransformation = SinkPlugInput,
                        keyboardOptions =
                            KeyboardOptions(
                                imeAction = ImeAction.Search,
                                autoCorrectEnabled = false,
                            ),
                        onKeyboardAction = { focus.clearFocus() },
                        onTextLayout = { result ->
                            result()?.let {
                                state.places = plug.follow(it, density, quiet = !plug.laid)
                            }
                        },
                        scrollState = state.scroll,
                        decorator = { text ->
                            Box(
                                Modifier.fillMaxSize().padding(start = textStart.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    Modifier.settled(state.text).drawWithContent {
                                        // A selection has no caret, and its letters are not drawn
                                        // here once there is a painter.
                                        val caret = state.field.selection.collapsed
                                        if (painter == null || !caret || !state.caretHidden) {
                                            drawContent()
                                        }
                                    },
                                ) {
                                    text()
                                }
                            }
                        },
                    )
                }
                PlugButton(
                    state,
                    words,
                    width,
                    colors.link,
                    reducedMotion,
                    Modifier.align(Alignment.TopEnd),
                )
                Said(plug, words)
            }
        }
    }
}

// Reads [FieldText.awaited] as it is placed, so that a text that comes back is settled even when it
// is laid out just as the field already was.
private fun Modifier.settled(text: FieldText): Modifier = onGloballyPositioned {
    text.settle()
}
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            text.awaited
            placeable.place(0, 0)
        }
    }

// The letters are placed by the field's scroll, which it settles after its layout.
private fun DrawScope.follow(state: SinkPlugFieldState) {
    state.plug.scroll = state.text.scroll / density
}

@Composable
private fun ring(reducedMotion: Boolean, shown: () -> Boolean): Animatable<Float, *> {
    val ring = remember { Animatable(0f) }
    LaunchedEffect(shown, reducedMotion) {
        snapshotFlow { shown() }
            .collectLatest {
                ring.animateTo(if (it) .55f else 0f, tween(if (reducedMotion) 0 else 180))
            }
    }
    return ring
}

private fun DrawScope.focusRing(color: Color, alpha: Float) {
    if (alpha <= 0f) return
    val out = 3.dp.toPx()
    val line = 2.dp.toPx()
    // The ring lies just outside the basin.
    drawRoundRect(
        color,
        topLeft = Offset(-out + line / 2, -out + line / 2),
        size = Size(size.width + 2 * out - line, size.height + 2 * out - line),
        cornerRadius = CornerRadius(25.dp.toPx() - line / 2),
        alpha = alpha,
        style = Stroke(line),
    )
}

@Composable
private fun Bake(
    kept: SinkPlugKept,
    width: Float,
    colors: SinkPlugColors,
    shaded: Boolean,
    placeholder: String,
    letters: TextStyle,
    words: TextStyle,
    inner: Density,
    state: SinkPlugFieldState,
    baking: CoroutineContext,
) {
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current
    val key = LookKey(width, density.density, density.fontScale, colors.night, shaded, placeholder)
    LaunchedEffect(kept, key, letters, words) {
        if (kept.look?.key == key || width <= 0f) return@LaunchedEffect
        val text = state.field.text.toString()
        val afloat = mutableListOf<Piece>()
        state.plug.everyLetter { afloat += it.piece }
        kept.look =
            withContext(baking) {
                val pictures = bakeSinkPlugInFour(width, density.density, colors, shaders = shaded)
                // A measurer of its own: one is not to be shared between threads.
                val measurer = TextMeasurer(fonts, inner, LayoutDirection.Ltr, cacheSize = 0)
                val sprites =
                    SinkPlugSprites(
                        measurer,
                        letters,
                        inner,
                        lip = colors.letterLip,
                        shade = if (colors.night) .48f else .30f,
                        rim = colors.letterRim,
                    )
                val laid =
                    measurer.measure(
                        text,
                        letters,
                        softWrap = false,
                        maxLines = 1,
                        density = inner,
                    )
                val written = placePieces(cutPieces(text), laid, inner.density).map { it.piece }
                for (piece in cutPieces(Typed) + written + afloat) {
                    if (piece.text.isNotBlank()) sprites.of(piece)
                }
                SinkPlugLook(
                    key,
                    colors,
                    pictures,
                    sprites,
                    sinkPlugPlaceholder(
                        measurer,
                        placeholder,
                        words,
                        colors,
                        SinkPlugGeometry(width),
                        pictures.scale,
                        sprites.baseline,
                        inner.fontScale,
                    ),
                )
            }
    }
}

@Composable
private fun FrameLoop(plug: SinkPlugState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(plug, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                var last = 0L
                while (true) {
                    if (plug.settled) {
                        last = 0L
                        val seen = plug.picture
                        snapshotFlow { plug.picture }.first { it != seen }
                    }
                    withFrameNanos { now ->
                        val dt =
                            if (last == 0L) 1f / 60f else min(LongestFrame, (now - last) / 1e9f)
                        last = now
                        plug.step(dt)
                    }
                }
            } finally {
                // A finger the app is taken from never comes up.
                plug.cancel()
            }
        }
    }
}

@Composable
private fun PlugButton(
    state: SinkPlugFieldState,
    words: SinkPlugWords,
    width: Float,
    link: Color,
    reducedMotion: Boolean,
    modifier: Modifier,
) {
    val plug = state.plug
    val input = LocalInputModeManager.current
    var focused by remember { mutableStateOf(false) }
    val ring = ring(reducedMotion) { focused && input.inputMode == InputMode.Keyboard }
    Box(
        modifier
            .size(PlugReach.dp, BasinHeight.dp)
            .drawBehind { focusRing(link, ring.value) }
            .keepSystemGesturesOff()
            .pointerInput(plug, width) {
                val left = width - PlugReach
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var at = down.position / density
                    if (!plug.down(left + at.x, at.y, down.id.value)) return@awaitEachGesture
                    down.consume()
                    var lifted = false
                    try {
                        while (true) {
                            val change =
                                awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    ?: break
                            at = change.position / density
                            if (change.changedToUpIgnoreConsumed()) {
                                // Consumed already, the gesture was taken away.
                                if (!change.isConsumed) {
                                    plug.up(left + at.x, at.y, down.id.value)
                                    lifted = true
                                }
                                change.consume()
                                break
                            }
                            plug.move(left + at.x, at.y, down.id.value)
                            change.consume()
                        }
                    } finally {
                        if (!lifted) plug.cancel()
                    }
                }
            }
            .onKeyEvent {
                val pressed = it.key == Key.Enter || it.key == Key.Spacebar
                if (pressed && it.type == KeyEventType.KeyUp) plug.toggle()
                pressed
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .semantics {
                val remembered = plug.rememberedText
                role = Role.Button
                contentDescription =
                    when {
                        !plug.pulled -> words.clear
                        remembered.isNullOrEmpty() -> words.putIn
                        else -> words.bringBack(remembered)
                    }
                onClick {
                    plug.toggle()
                    true
                }
            }
            .testTag("plug"),
    )
}

@Composable
private fun Said(plug: SinkPlugState, words: SinkPlugWords) {
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            when (val news = plug.news) {
                null -> Unit
                SinkPlugNews.Emptied -> contentDescription = words.emptied
                is SinkPlugNews.Cleared -> contentDescription = words.cleared(news.text)
                is SinkPlugNews.Back -> contentDescription = words.back(news.text)
            }
        },
    )
}
