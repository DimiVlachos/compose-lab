package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as blend
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.core.presentation.ui.ColdBreathColors
import dev.dimvlachos.lab.core.presentation.ui.ColdBreathFilmColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.coldbreath_captions
import dev.dimvlachos.lab.resources.coldbreath_captions_off
import dev.dimvlachos.lab.resources.coldbreath_captions_on
import dev.dimvlachos.lab.resources.coldbreath_film
import dev.dimvlachos.lab.resources.coldbreath_hint
import dev.dimvlachos.lab.resources.coldbreath_next
import dev.dimvlachos.lab.resources.coldbreath_pause
import dev.dimvlachos.lab.resources.coldbreath_play
import dev.dimvlachos.lab.resources.coldbreath_position
import dev.dimvlachos.lab.resources.coldbreath_seconds
import dev.dimvlachos.lab.resources.coldbreath_toggle_captions
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.coroutines.CoroutineContext
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.stringResource

internal class ColdBreathNext(val name: String, val detail: String)

internal class ColdBreathEpisode(
    val title: String,
    val subtitle: String,
    val upNextTitle: String,
    val upNext: List<ColdBreathNext>,
)

// Where the parts a finger uses are on the screen, in pixels of the root, for the tour's finger.
internal class ColdBreathSpots {
    var player = Rect.Zero
    var film = Rect.Zero
    var captions = Rect.Zero
    var play = Rect.Zero
    var scrubber = Rect.Zero
    var density = 1f
}

@Composable
internal fun rememberColdBreathState(): ColdBreathState =
    rememberSaveable(saver = ColdBreathState.Saver) { ColdBreathState() }

private val ColdBreathSounds =
    setOf(
        Sound.ColdBreathHer1,
        Sound.ColdBreathHer2,
        Sound.ColdBreathHer3,
        Sound.ColdBreathHim1,
        Sound.ColdBreathHim2,
        Sound.ColdBreathHim3,
        Sound.ColdBreathBreath,
        Sound.ColdBreathCold,
        Sound.ColdBreathWarm,
    )

private const val FilmRatio = 427f / 400f
private const val WideFilmRatio = 16f / 10f
internal const val FullPullOfFilm = .46f
internal const val ScrubInset = 16f
private const val NudgeSeconds = 5f

// The controls down to the Up next rows, and what is kept free under the last row.
private const val ControlsHeight = 106f
private const val FootHeight = 26f
private const val RowHeight = 56f
private const val RowGap = 8f

private val LetteringSlice = 6.milliseconds

// A video player on a porch: pull the film down and the evening turns cold, so that what the two
// say shows as breath and settles into captions.
@Composable
internal fun ColdBreathPlayer(
    state: ColdBreathState,
    episode: ColdBreathEpisode,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets(0, 0, 0, 0),
    reducedMotion: Boolean = rememberReducedMotion(),
    // Says whether the touch only took over from a tour, so that a tap does not also pause.
    onTouch: () -> Boolean = { false },
    spots: ColdBreathSpots = remember { ColdBreathSpots() },
    preparing: CoroutineContext = Dispatchers.Default,
) {
    val colors = if (LabTheme.isDark) ColdBreathColors.Dark else ColdBreathColors.Light
    val touched by rememberUpdatedState(onTouch)
    val density = LocalDensity.current.density
    SideEffect {
        state.reducedMotion = reducedMotion
        spots.density = density
    }
    Sounds(state)

    val sans =
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        )
    val stills =
        if (LocalInspectionMode.current) {
            imageResource(Res.drawable.coldbreath_next)
        } else {
            produceState<ImageBitmap?>(null) { value = readColdBreathStills(preparing) }.value
        }

    BoxWithConstraints(
        modifier
            .background(colors.background)
            .onGloballyPositioned { spots.player = it.boundsInRoot() }
            .windowInsetsPadding(insets),
    ) {
        val wide = isWideStage(maxWidth, maxHeight)
        val filmWidth =
            if (wide) min(WideFilmRatio * maxHeight.value, .58f * maxWidth.value)
            else maxWidth.value
        val filmHeight = filmWidth / if (wide) WideFilmRatio else FilmRatio
        val room = maxHeight.value - (if (wide) 0f else filmHeight) - ControlsHeight - FootHeight
        val rows =
            floor((room + RowGap) / (RowHeight + RowGap))
                .toInt()
                .coerceIn(1, episode.upNext.size.coerceAtLeast(1))

        val picture by
            rememberUpdatedState<@Composable () -> Unit> {
                if (filmWidth > 0f && filmHeight > 0f) {
                    Film(
                        state,
                        wide,
                        filmWidth,
                        filmHeight,
                        onTouch = { touched() },
                        spots = spots,
                        sans = sans,
                        preparing = preparing,
                    )
                }
            }
        // A rotation swaps the Column for a Row, and a film made anew would come back paused.
        val film = remember { movableContentOf { picture() } }
        val controls: @Composable (Modifier) -> Unit = { place ->
            Column(place.verticalScroll(rememberScrollState())) {
                Scrubber(state, colors, sans, spots) { touched() }
                TitleRow(state, episode, colors, sans, spots) { touched() }
                Spacer(Modifier.height(10.dp))
                UpNext(episode, rows, stills, colors, sans)
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                film()
                controls(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                film()
                controls(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
    Said(state)
}

@Composable
private fun Sounds(state: ColdBreathState) {
    // A preview's renderer has no sound pool.
    val sounds =
        if (LocalInspectionMode.current) SilentSoundPlayer
        else rememberSoundPlayer(ColdBreathSounds)
    DisposableEffect(state, sounds) {
        state.onSound = { sound ->
            when (sound) {
                is ColdBreathSound.Murmur -> {
                    val syllable = sound.syllable
                    val (clip, rate) = murmur(syllable)
                    sounds.play(clip, volume = syllable.strength, rate = rate)
                }
                is ColdBreathSound.Breath ->
                    sounds.play(Sound.ColdBreathBreath, volume = sound.volume)
                ColdBreathSound.Cooling -> sounds.play(Sound.ColdBreathCold)
                ColdBreathSound.Warming -> sounds.play(Sound.ColdBreathWarm)
            }
        }
        onDispose { state.onSound = {} }
    }
}

// One of the speaker's three vowels, at a pitch that moves with the line and lifts for a question.
internal fun murmur(syllable: Syllable): Pair<Sound, Float> {
    val vowel = ((syllable.start * 3.7f) % 1f * 3).toInt().coerceIn(0, 2)
    val clips =
        if (syllable.speaker == Speaker.Her) {
            listOf(Sound.ColdBreathHer1, Sound.ColdBreathHer2, Sound.ColdBreathHer3)
        } else {
            listOf(Sound.ColdBreathHim1, Sound.ColdBreathHim2, Sound.ColdBreathHim3)
        }
    val ending =
        when {
            !syllable.endsLine -> 1f
            syllable.asks -> 1.14f
            else -> .9f
        }
    return clips[vowel] to (1f + .1f * sin(syllable.start * 5.1f)) * ending
}

@Composable
private fun Film(
    state: ColdBreathState,
    wide: Boolean,
    width: Float,
    height: Float,
    onTouch: () -> Boolean,
    spots: ColdBreathSpots,
    sans: FontFamily,
    preparing: CoroutineContext,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val captionFont = coldBreathFont()
    val film =
        remember(width, height, density.fontScale, captionFont) {
            ColdBreathFilm(width, height, density.fontScale, captionMeasure(measurer, captionFont))
        }
    val scene =
        remember(film) {
            val laidOut = arrayOfNulls<TextLayoutResult>(ColdBreathScript.words.size)
            ColdBreathScene(film) { word ->
                laidOut[word.id]
                    ?: measurer.captionLayout(word.text, captionFont, film.captionSize).also {
                        laidOut[word.id] = it
                    }
            }
        }

    val pictures =
        if (LocalInspectionMode.current) {
            coldBreathPicturesNow(wide)
        } else {
            produceState<Pair<Boolean, ColdBreathPictures>?>(null, wide) {
                    value = wide to readColdBreathPictures(wide, preparing)
                }
                .value
                ?.takeIf { it.first == wide }
                ?.second
        }
    val painting = remember(film, pictures) { pictures?.let { ColdBreathPainting(film, it) } }
    SideEffect { scene.painting = painting }

    // The words are drawn once on this thread, a few at a time, and blurred off it.
    LaunchedEffect(scene) {
        val painter = ColdBreathAtlasPainter(film, measurer, captionFont)
        do {
            withFrameNanos {}
            val since = TimeSource.Monotonic.markNow()
            var more = true
            while (more && since.elapsedNow() < LetteringSlice) more = painter.paintNext()
        } while (more)
        scene.letter(withContext(preparing) { painter.bake() })
    }

    Loop(state, scene)

    val air = rememberPixelShader(ColdBreathAirShader)
    val word = rememberPixelShader(ColdBreathWordShader)
    val hint = stringResource(Res.string.coldbreath_hint)
    val dial = remember(measurer, sans) { Dial(measurer, sans) }
    val pull =
        remember(measurer, sans, hint, density.fontScale) {
            Hint(measurer, sans, hint, density.fontScale)
        }

    val filmLabel = stringResource(Res.string.coldbreath_film)
    val toggle = stringResource(Res.string.coldbreath_toggle_captions)
    val on = stringResource(Res.string.coldbreath_captions_on)
    val off = stringResource(Res.string.coldbreath_captions_off)

    Box(Modifier.size(width.dp, height.dp)) {
        Canvas(
            Modifier.fillMaxSize()
                // Its own layer, as the scrubber's and the buttons' are: a frame of a pull then
                // records and redraws these alone, not the whole screen with the list below.
                .graphicsLayer()
                .testTag("coldbreath.film")
                .onGloballyPositioned { spots.film = it.boundsInRoot() }
                .semantics {
                    contentDescription = filmLabel
                    stateDescription = if (state.captionsOn) on else off
                    customActions =
                        listOf(
                            CustomAccessibilityAction(toggle) {
                                onTouch()
                                state.toggleCaptions()
                                true
                            },
                        )
                }
                .pointerInput(state, height) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val mute = onTouch()
                        val id = down.id.value
                        var x = down.position.x / this.density
                        var time = down.uptimeMillis
                        state.pointerDown(
                            x,
                            down.position.y / this.density,
                            id,
                            time,
                            FullPullOfFilm * height,
                            mute,
                        )
                        var lifted = false
                        try {
                            while (!lifted) {
                                val change =
                                    awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                        ?: break
                                lifted = change.changedToUp()
                                if (!lifted && (change.isConsumed || !change.pressed)) break
                                x = change.position.x / this.density
                                time = change.uptimeMillis
                                state.pointerMove(change.position.y / this.density, id, time)
                                change.consume()
                            }
                        } finally {
                            state.pointerUp(x, id, time, cancelled = !lifted)
                        }
                    }
                },
        ) {
            // The figures are plain arrays, so the frame is what says they moved.
            state.frame
            scale(this.density, this.density, pivot = Offset.Zero) {
                drawIntoCanvas { canvas ->
                    scene.draw(
                        canvas,
                        this@Canvas.density,
                        air,
                        word,
                        state.cold,
                        state.position,
                        state.figures,
                        state.reducedMotion,
                    )
                }
                with(dial) { draw(state.cold, width) }
                with(pull) { draw(state.cold, width, height) }
            }
        }
        Caption(state, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(64.dp))
    }
}

@Composable
internal fun Loop(state: ColdBreathState, scene: ColdBreathScene) {
    val current by rememberUpdatedState(scene)
    DisposableEffect(state, scene) {
        state.onPuff = { speaker, strength, idle ->
            scene.puff(speaker, strength, idle, state.cold, state.figures)
        }
        state.onSeek = { scene.vapour.clear() }
        onDispose {
            state.onPuff = { _, _, _ -> }
            state.onSeek = {}
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            try {
                while (true) {
                    if (state.settled) {
                        val seen = state.frame
                        snapshotFlow { state.frame }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing, so a stall can't jump the film.
                        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.1f)
                        last = now
                        val film = state.step(dt)
                        current.breathe(
                            state.position,
                            film,
                            state.figures.time,
                            state.cold,
                            state.reducedMotion,
                        )
                    }
                }
            } finally {
                state.rest()
            }
        }
    }
}

// The line being said, for a screen reader to find. Not a live region: it would talk over the film.
@Composable
private fun Caption(state: ColdBreathState, modifier: Modifier) {
    val begun by
        remember(state) {
            derivedStateOf {
                val at = state.position
                if (state.captionsOn) ColdBreathScript.words.count { it.start <= at } else 0
            }
        }
    if (begun == 0) return
    val said =
        remember(begun) {
            val last = ColdBreathScript.words[begun - 1]
            val line = ColdBreathScript.lines[last.line].words
            line.take(last.place + 1).joinToString(" ") { it.text }
        }
    Box(modifier.testTag("coldbreath.caption").semantics { text = AnnotatedString(said) })
}

@Composable
private fun Said(state: ColdBreathState) {
    val words =
        when (state.turned) {
            null -> ""
            true -> stringResource(Res.string.coldbreath_captions_on)
            false -> stringResource(Res.string.coldbreath_captions_off)
        }
    Box(
        Modifier.size(1.dp).testTag("coldbreath.said").semantics {
            liveRegion = LiveRegionMode.Polite
            text = AnnotatedString(words)
        },
    )
}

// The thermometer in the film's corner, from 54 degrees down to 14.
private class Dial(private val measurer: TextMeasurer, private val sans: FontFamily) {
    private val degrees = HashMap<Int, TextLayoutResult>()
    private val arc = PathParser().parsePathString("M12.1 29.7A13 13 0 1 1 31.9 29.7").toPath()
    private val needle = PathParser().parsePathString("M20.9 24.5L22 10.5L23.1 24.5Z").toPath()
    private val dashes =
        Stroke(1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 3.3f)))
    private val ring = Stroke(2.4f)
    private val centre = Offset(22f, 21.4f)

    fun DrawScope.draw(cold: Float, width: Float) {
        translate(width - 56f, 42f) {
            drawCircle(ColdBreathFilmColors.dialShadow, 19.5f, Offset(22f, 22f))
            drawCircle(
                blend(ColdBreathFilmColors.dialWarm, ColdBreathFilmColors.dialCold, cold),
                18f,
                centre,
            )
            drawCircle(ColdBreathFilmColors.dialRim, 18f, centre, style = ring)
            drawPath(arc, ColdBreathFilmColors.dialMarks, style = dashes)
            rotate(lerp(38f, -78f, cold), centre) { drawPath(needle, ColdBreathFilmColors.needle) }
            drawCircle(ColdBreathFilmColors.needlePin, 2f, centre)
            val at = lerp(54f, 14f, cold).roundToInt()
            val label =
                degrees.getOrPut(at) {
                    measurer.measure(
                        "$at°",
                        TextStyle(
                            color = ColdBreathFilmColors.degrees,
                            fontFamily = sans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                        ),
                        density = Density(1f),
                    )
                }
            drawText(
                label,
                topLeft = Offset(22f - label.size.width / 2f, 35f - label.firstBaseline),
            )
        }
    }
}

// The one explanation on screen, which goes as soon as the film is pulled.
private class Hint(
    measurer: TextMeasurer,
    sans: FontFamily,
    words: String,
    fontScale: Float,
) {
    private val label =
        measurer.measure(
            words,
            TextStyle(
                color = Color.White,
                fontFamily = sans,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
            ),
            softWrap = false,
            density = Density(1f, fontScale),
        )
    private val arrow = PathParser().parsePathString("M7 1.5v11M2.8 8.3L7 12.5l4.2-4.2").toPath()
    private val stroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun DrawScope.draw(cold: Float, width: Float, height: Float) {
        val alpha = 1f - smooth(0f, .3f, cold)
        if (alpha <= 0f) return
        val left = (width - (14f + 7f + label.size.width)) / 2
        translate(left, height - 40f + cold * 22f) {
            translate(0f, (label.size.height - 14f) / 2) {
                drawPath(arrow, Color.White, alpha = alpha, style = stroke)
            }
            drawText(label, topLeft = Offset(21f, 0f), alpha = alpha)
        }
    }
}

@Composable
private fun Scrubber(
    state: ColdBreathState,
    colors: ColdBreathColors,
    sans: FontFamily,
    spots: ColdBreathSpots,
    onTouch: () -> Unit,
) {
    val second by remember(state) { derivedStateOf { state.position.toInt() } }
    val length = ColdBreathScript.duration.toInt()
    val label = stringResource(Res.string.coldbreath_position)
    val seconds = stringResource(Res.string.coldbreath_seconds)
    val interaction = remember { MutableInteractionSource() }
    val times =
        TextStyle(
            color = colors.muted,
            fontFamily = sans,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            fontFeatureSettings = "tnum",
        )
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("coldbreath.scrubber")
            .onGloballyPositioned { spots.scrubber = it.boundsInRoot() }
            .keepSystemGesturesOff()
            .focusRing(interaction, colors.focusRing, corner = 6.dp)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val by =
                    when (event.key) {
                        Key.DirectionLeft -> -NudgeSeconds
                        Key.DirectionRight -> NudgeSeconds
                        else -> return@onKeyEvent false
                    }
                onTouch()
                state.seek(state.position + by)
                true
            }
            .focusable(interactionSource = interaction)
            .semantics {
                contentDescription = label
                stateDescription = seconds.replace("%1\$s", "$second").replace("%2\$s", "$length")
                progressBarRangeInfo = ProgressBarRangeInfo(second.toFloat(), 0f..length.toFloat())
                setProgress {
                    onTouch()
                    state.seek(it)
                    true
                }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onTouch()
                    val inset = ScrubInset.dp.toPx()
                    fun part(x: Float) = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
                    state.scrubStart(part(down.position.x))
                    down.consume()
                    try {
                        while (true) {
                            val change =
                                awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    ?: break
                            val lifted = change.changedToUp()
                            if (!lifted && (change.isConsumed || !change.pressed)) break
                            state.scrubTo(part(change.position.x))
                            change.consume()
                            if (lifted) break
                        }
                    } finally {
                        state.scrubEnd()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(24.dp).graphicsLayer()) {
            val inset = ScrubInset.dp.toPx()
            val along = size.width - 2 * inset
            val gone = along * state.position / ColdBreathScript.duration
            val color = blend(colors.scrubWarm, colors.scrubCold, smooth(0f, 1f, state.cold))
            val corner = CornerRadius(2.dp.toPx())
            val top = Offset(inset, 13.dp.toPx())
            drawRoundRect(colors.line, top, Size(along, 4.dp.toPx()), corner)
            drawRoundRect(color, top, Size(gone, 4.dp.toPx()), corner)
            drawCircle(color, 6.dp.toPx(), Offset(inset + gone, 15.dp.toPx()))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 23.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(clock(second), style = times)
            BasicText(clock(length), style = times)
        }
    }
}

private fun clock(seconds: Int): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

@Composable
private fun TitleRow(
    state: ColdBreathState,
    episode: ColdBreathEpisode,
    colors: ColdBreathColors,
    sans: FontFamily,
    spots: ColdBreathSpots,
    onTouch: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).testTag("coldbreath.title")) {
            BasicText(
                episode.title,
                Modifier.semantics { heading() },
                style =
                    TextStyle(
                        color = colors.ink,
                        fontFamily = sans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        letterSpacing = (-.2).sp,
                    ),
            )
            BasicText(
                episode.subtitle,
                style =
                    TextStyle(
                        color = colors.muted,
                        fontFamily = sans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CaptionsButton(state, colors, spots, onTouch)
        PlayButton(state, colors, spots, onTouch)
    }
}

@Composable
private fun CaptionsButton(
    state: ColdBreathState,
    colors: ColdBreathColors,
    spots: ColdBreathSpots,
    onTouch: () -> Unit,
) {
    val label = stringResource(Res.string.coldbreath_captions)
    val interaction = remember { MutableInteractionSource() }
    val letters = remember {
        PathParser()
            .parsePathString(
                "M10.4 10.6a2.2 2.2 0 1 0 0 2.8M17.4 10.6a2.2 2.2 0 1 0 0 2.8",
            )
            .toPath()
    }
    val stroke = remember { Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    ControlButton(
        Modifier.testTag("coldbreath.cc")
            .onGloballyPositioned { spots.captions = it.boundsInRoot() }
            .focusRing(interaction, colors.focusRing, corner = 24.dp)
            .toggleable(
                value = state.captionsOn,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
            ) {
                onTouch()
                state.toggleCaptions()
            }
            .semantics { contentDescription = label },
        colors,
    ) {
        val tint = blend(colors.scrubWarm, colors.scrubCold, smooth(0f, 1f, state.cold))
        val box = Offset(2.5f, 5f)
        val size = Size(19f, 14f)
        val corner = CornerRadius(3.5f)
        drawRoundRect(tint, box, size, corner, alpha = smooth(.1f, .9f, state.cold) * .38f)
        drawRoundRect(colors.ink, box, size, corner, style = stroke)
        drawPath(letters, colors.ink, style = stroke)
    }
}

@Composable
private fun PlayButton(
    state: ColdBreathState,
    colors: ColdBreathColors,
    spots: ColdBreathSpots,
    onTouch: () -> Unit,
) {
    val play = stringResource(Res.string.coldbreath_play)
    val pause = stringResource(Res.string.coldbreath_pause)
    val interaction = remember { MutableInteractionSource() }
    val path = remember { Path() }
    ControlButton(
        Modifier.testTag("coldbreath.play")
            .onGloballyPositioned { spots.play = it.boundsInRoot() }
            .focusRing(interaction, colors.focusRing, corner = 24.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
            ) {
                onTouch()
                state.togglePlay()
            }
            .semantics { contentDescription = if (state.playing) pause else play },
        colors,
    ) {
        path.playOrPause(1f - ease(state.playAmount))
        drawPath(path, colors.ink)
    }
}

// Two bars at 0, leaning into a triangle at 1.
private fun Path.playOrPause(triangle: Float) {
    fun at(bars: Float, play: Float) = lerp(bars, play, triangle)
    reset()
    moveTo(at(7f, 8f), at(5.5f, 5f))
    lineTo(at(10.5f, 13.6f), at(5.5f, 8.5f))
    lineTo(at(10.5f, 13.6f), at(18.5f, 15.5f))
    lineTo(at(7f, 8f), at(18.5f, 19f))
    close()
    moveTo(at(13.5f, 13.4f), at(5.5f, 8.4f))
    lineTo(at(17f, 19.4f), at(5.5f, 12f))
    lineTo(at(17f, 19.4f), at(18.5f, 12f))
    lineTo(at(13.5f, 13.4f), at(18.5f, 15.6f))
    close()
}

// A 48 dp target with a 42 dp chip and an icon drawn in a 24 by 24 box.
@Composable
private fun ControlButton(
    modifier: Modifier,
    colors: ColdBreathColors,
    icon: DrawScope.() -> Unit,
) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(42.dp).graphicsLayer()) {
            drawCircle(colors.chip)
            val unit = 1.dp.toPx()
            val inset = (size.width - 24 * unit) / 2
            translate(inset, inset) { scale(unit, unit, pivot = Offset.Zero) { icon() } }
        }
    }
}

@Composable
private fun UpNext(
    episode: ColdBreathEpisode,
    rows: Int,
    stills: ImageBitmap?,
    colors: ColdBreathColors,
    sans: FontFamily,
) {
    val name =
        TextStyle(
            color = colors.ink,
            fontFamily = sans,
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
        )
    val detail =
        TextStyle(
            color = colors.muted,
            fontFamily = sans,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
        )
    Column(Modifier.padding(horizontal = 16.dp).testTag("coldbreath.upnext")) {
        BasicText(
            episode.upNextTitle,
            Modifier.padding(bottom = 8.dp).semantics { heading() },
            style = name.copy(fontSize = 14.sp, lineHeight = 18.sp),
        )
        episode.upNext.take(rows).forEachIndexed { index, next ->
            Row(
                Modifier.padding(bottom = RowGap.dp).heightIn(min = RowHeight.dp).semantics(
                    mergeDescendants = true,
                ) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Still(stills, index, colors, width = 94.dp, height = RowHeight.dp)
                Column {
                    BasicText(next.name, style = name)
                    BasicText(next.detail, style = detail)
                }
            }
        }
    }
}

@Composable
private fun Still(
    stills: ImageBitmap?,
    index: Int,
    colors: ColdBreathColors,
    width: Dp,
    height: Dp,
) {
    val outline = remember { Path() }
    Canvas(Modifier.size(width, height)) {
        outline.reset()
        outline.addRoundRect(
            RoundRect(
                Rect(Offset.Zero, size),
                CornerRadius(8.dp.toPx()),
            ),
        )
        clipPath(outline) {
            if (stills == null) {
                drawRect(colors.chip)
            } else {
                val tile = IntSize(stills.width / 2, stills.height / 2)
                drawImage(
                    stills,
                    IntOffset(index % 2 * tile.width, index / 2 % 2 * tile.height),
                    tile,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                )
            }
        }
    }
}

// No indication is drawn on a press, so the keyboard's focus is drawn here.
@Composable
private fun Modifier.focusRing(interaction: InteractionSource, color: Color, corner: Dp): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    val input = LocalInputModeManager.current
    return drawBehind {
        if (!focused || input.inputMode != InputMode.Keyboard) return@drawBehind
        val line = 2.dp.toPx()
        drawRoundRect(
            color,
            Offset(line / 2, line / 2),
            Size(size.width - line, size.height - line),
            CornerRadius(corner.toPx()),
            Stroke(line),
        )
    }
}
