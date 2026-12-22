package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.LocalSoundOn
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.platform.speech.SpeechRenderer
import dev.dimvlachos.lab.core.platform.speech.VoiceFocus
import dev.dimvlachos.lab.core.platform.speech.VoicePcm
import dev.dimvlachos.lab.core.platform.speech.VoicePlayer
import dev.dimvlachos.lab.core.platform.speech.rememberSpeechRenderer
import dev.dimvlachos.lab.core.platform.speech.rememberVoiceFocus
import dev.dimvlachos.lab.core.platform.speech.rememberVoicePlayer
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PianoRollColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.pianoroll_closed
import dev.dimvlachos.lab.resources.pianoroll_closed_at
import dev.dimvlachos.lab.resources.pianoroll_done
import dev.dimvlachos.lab.resources.pianoroll_done_action
import dev.dimvlachos.lab.resources.pianoroll_ended
import dev.dimvlachos.lab.resources.pianoroll_header
import dev.dimvlachos.lab.resources.pianoroll_listen
import dev.dimvlachos.lab.resources.pianoroll_listen_action
import dev.dimvlachos.lab.resources.pianoroll_listening
import dev.dimvlachos.lab.resources.pianoroll_paper
import dev.dimvlachos.lab.resources.pianoroll_pause
import dev.dimvlachos.lab.resources.pianoroll_paused
import dev.dimvlachos.lab.resources.pianoroll_play
import dev.dimvlachos.lab.resources.pianoroll_playing
import dev.dimvlachos.lab.resources.pianoroll_resume
import dev.dimvlachos.lab.resources.pianoroll_resume_action
import dev.dimvlachos.lab.resources.pianoroll_rewind_action
import dev.dimvlachos.lab.resources.pianoroll_rewind_seconds
import dev.dimvlachos.lab.resources.pianoroll_rewound
import dev.dimvlachos.lab.resources.pianoroll_time_of
import dev.dimvlachos.lab.resources.pianoroll_voice_device
import dev.dimvlachos.lab.resources.pianoroll_voice_notes
import dev.dimvlachos.lab.resources.pianoroll_voice_off
import dev.dimvlachos.lab.resources.pianoroll_warming
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private val NoteClips = listOf(Sound.PianoRollNote1, Sound.PianoRollNote2, Sound.PianoRollNote3)
private val Scale = intArrayOf(0, 2, 4, 7, 9)
private val ActKeys = setOf(Key.Spacebar, Key.Enter, Key.NumPadEnter)
private val PianoRollSounds = (NoteClips + Sound.PianoRollOpen).toSet()

private const val NoteSpacingNanos = 45_000_000L
private const val FastestNote = 1.68f
private const val WarmingMillis = 280
// Below this the words and the slots no longer fit on the paper.
private const val NarrowestPaper = 170f
private const val ShortestPaper = 60f

internal fun pianoRollNote(pitch: Float): Pair<Sound, Float> {
    val step = (pitch * 14).roundToInt().coerceIn(0, 14)
    val rate = 2f.pow(Scale[step % Scale.size] / 12f)
    return NoteClips[step / Scale.size] to min(FastestNote, rate)
}

internal data class RollSpriteKey(
    val stage: RollStage,
    val density: Float,
    val colors: PianoRollColors,
    val head: RollHead,
)

// What outlives a run: nothing in here changes later or holds on to the phone's sound.
internal class PianoRollKept {
    var voice: SpokenRoll? = null
    var sprites: Pair<RollSpriteKey, RollSprites>? = null
}

private class NoteClock {
    var now = 0L
    var last = -NoteSpacingNanos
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

private data class Announcements(
    val listening: String,
    val playing: String,
    val paused: String,
    val rewound: String,
    val ended: String,
    val closedAt: String,
    val closed: String,
)

@Composable
private fun announcements() =
    Announcements(
        listening = stringResource(Res.string.pianoroll_listening),
        playing = stringResource(Res.string.pianoroll_playing),
        paused = stringResource(Res.string.pianoroll_paused),
        rewound = stringResource(Res.string.pianoroll_rewound),
        ended = stringResource(Res.string.pianoroll_ended),
        closedAt = stringResource(Res.string.pianoroll_closed_at),
        closed = stringResource(Res.string.pianoroll_closed),
    )

private fun String.with(sentence: String) = replace("%1\$s", sentence)

@Immutable
private data class ControlWords(
    val paper: String,
    val rewind: String,
    val play: String,
    val pause: String,
    val done: String,
    val listen: String,
    val resume: String,
    val warming: String,
)

@Composable
private fun controlWords() =
    ControlWords(
        paper = stringResource(Res.string.pianoroll_paper),
        rewind = stringResource(Res.string.pianoroll_rewind_action),
        play = stringResource(Res.string.pianoroll_play),
        pause = stringResource(Res.string.pianoroll_pause),
        done = stringResource(Res.string.pianoroll_done_action),
        listen = stringResource(Res.string.pianoroll_listen_action),
        resume = stringResource(Res.string.pianoroll_resume_action),
        warming = stringResource(Res.string.pianoroll_warming),
    )

@Immutable
private data class VoiceWords(
    val device: String,
    val notes: String,
    val off: String,
    val warming: String,
) {
    operator fun get(status: VoiceStatus): String =
        when (status) {
            VoiceStatus.Ready -> device
            VoiceStatus.Missing -> notes
            VoiceStatus.Off -> off
            VoiceStatus.Preparing -> warming
        }
}

private enum class Part {
    Paper,
    Play,
    Done,
    Voice,
    Rewind,
    ArticleTop,
    ArticleRest,
}

private val OnRoll = setOf(Part.Paper, Part.Play, Part.Done, Part.Voice, Part.Rewind)
private val OnArticle = setOf(Part.ArticleTop, Part.ArticleRest)

// A frame each, from the one after the tap: woken from rest, the tap's own frame has no time to
// spare. What takes the focus comes before what had it goes, but Play and Listen share a place, so
// on closing they swap in one frame and Listen takes the focus right after. From any mix of the
// two, either list ends with only its own.
private val Opening: List<(Set<Part>) -> Set<Part>> =
    listOf(
        { it + Part.Paper },
        { it + Part.Play },
        { it + Part.Done },
        { it + Part.Voice + Part.Rewind },
        { it - OnArticle },
    )
private val Closing: List<(Set<Part>) -> Set<Part>> =
    listOf(
        { it - Part.Play },
        { it - Part.Paper },
        { it - Part.Done },
        { it - Part.Voice - Part.Rewind },
        { it + Part.ArticleTop },
        { it + Part.ArticleRest },
    )

@Composable
internal fun PianoRollListen(
    state: PianoRollState,
    head: RollHead,
    paragraphs: List<String>,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets(0),
    recording: Boolean = false,
    reducedMotion: Boolean = rememberReducedMotion(),
    kept: PianoRollKept = remember { PianoRollKept() },
    renderer: SpeechRenderer = rememberSpeechRenderer(),
    focus: VoiceFocus = rememberVoiceFocus(),
    voicePlayer: @Composable (VoicePcm) -> VoicePlayer = { rememberVoicePlayer(it) },
    painting: CoroutineContext = Dispatchers.Default,
    onTouch: () -> Unit = {},
    onEvent: (PianoRollEvent) -> Unit = {},
) {
    val touched by rememberUpdatedState(onTouch)
    val heard by rememberUpdatedState(onEvent)
    SideEffect { state.reducedMotion = reducedMotion }

    val scope = rememberCoroutineScope()
    val voice =
        remember(state) {
            PianoRollVoice(
                state,
                paragraphs,
                renderer,
                focus,
                scope,
                recording,
                kept = kept.voice.takeUnless { recording },
            )
        }
    DisposableEffect(voice) {
        voice.attach()
        onDispose { voice.release() }
    }
    val soundOn = LocalSoundOn.current
    LaunchedEffect(voice, soundOn) {
        // The render must not hold back the first frame.
        if (soundOn) withFrameNanos {}
        voice.sound(soundOn)
    }
    voice.spoken?.let { spoken ->
        SideEffect { kept.voice = spoken }
        // A voice releases its player with it, so the next voice needs one of its own.
        val player = key(voice) { voicePlayer(spoken.pcm) }
        DisposableEffect(voice, player) {
            voice.player = player
            onDispose {}
        }
    }

    val sounds = rememberSoundPlayer(PianoRollSounds)
    val words = announcements()
    val announcer = remember { Announcer() }
    val notes = remember { NoteClock() }
    DisposableEffect(state, sounds, words) {
        val listener: (PianoRollEvent) -> Unit = { event ->
            when (event) {
                is PianoRollEvent.Listening -> {
                    sounds.play(Sound.PianoRollOpen)
                    announcer.say(words.listening.with(event.sentence))
                }
                PianoRollEvent.Playing -> announcer.say(words.playing)
                is PianoRollEvent.Paused -> announcer.say(words.paused.with(event.sentence))
                PianoRollEvent.Rewound -> announcer.say(words.rewound)
                PianoRollEvent.Ended -> announcer.say(words.ended)
                is PianoRollEvent.Closed -> {
                    sounds.play(Sound.PianoRollOpen)
                    announcer.say(
                        event.sentence?.let { words.closedAt.with(it) } ?: words.closed,
                    )
                }
                is PianoRollEvent.Reached ->
                    if (notes.now - notes.last >= NoteSpacingNanos) {
                        notes.last = notes.now
                        val (clip, rate) = pianoRollNote(event.pitch)
                        sounds.play(clip, rate = rate)
                    }
            }
            heard(event)
        }
        state.onEvent = listener
        onDispose { if (state.onEvent === listener) state.onEvent = null }
    }
    val warmingWords by rememberUpdatedState(stringResource(Res.string.pianoroll_warming))
    LaunchedEffect(state) {
        snapshotFlow { state.warming }.collect { if (it) announcer.say(warmingWords) }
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
                        // The first frame moves nothing, so a stall can't jump the roll.
                        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                        last = now
                        notes.now = now
                        state.step(dt)
                    }
                }
            } finally {
                state.leave()
            }
        }
    }

    BackToArticle(state, onTouch = { touched() })

    val colors = if (LabTheme.isDark) PianoRollColors.Dark else PianoRollColors.Light
    // What is on screen keeps its colours until the sprites in the new ones are painted.
    var sprites by remember {
        mutableStateOf(kept.sprites?.takeIf { it.first.colors === colors })
    }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // A held key repeats its key down.
    val heldKeys = remember { mutableSetOf<Key>() }
    BoxWithConstraints(
        modifier
            .onFocusChanged { if (!it.hasFocus) heldKeys.clear() }
            // Ahead of a focused button, which keeps the first key down and the key up to itself.
            .onPreviewKeyEvent {
                when (it.type) {
                    KeyEventType.KeyUp -> {
                        heldKeys -= it.key
                        false
                    }
                    // Only the first key down gets through, whichever child takes it.
                    KeyEventType.KeyDown -> it.key in ActKeys && !heldKeys.add(it.key)
                    else -> false
                }
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || state.mode != PianoRollMode.Roll)
                    return@onKeyEvent false
                val act: () -> Unit =
                    when (e.key) {
                        Key.DirectionDown,
                        Key.DirectionRight -> ({ state.stepWord(1) })
                        Key.DirectionUp,
                        Key.DirectionLeft -> ({ state.stepWord(-1) })
                        Key.Spacebar,
                        Key.Enter,
                        Key.NumPadEnter -> ({ state.toggle() })
                        Key.Escape -> ({ state.done() })
                        else -> return@onKeyEvent false
                    }
                touched()
                act()
                true
            },
    ) {
        val den = density.density
        val stage =
            RollStage(
                width = maxWidth.value,
                height = maxHeight.value,
                insetLeft = insets.getLeft(density, direction) / den,
                insetRight = insets.getRight(density, direction) / den,
                insetBottom = insets.getBottom(density) / den,
            )
        val fits =
            stage.paperRight - stage.paperLeft >= NarrowestPaper &&
                stage.paperBottom - stage.paperTop >= ShortestPaper
        val drawn = sprites?.takeIf {
            fits && it.first == RollSpriteKey(stage, den, it.first.colors, head)
        }
        Box(Modifier.fillMaxSize().background((drawn?.first?.colors ?: colors).background))
        if (fits) {
            Page(
                state,
                voice,
                stage,
                head,
                colors,
                drawn,
                onPainted = { sprites = it },
                kept,
                painting,
                reducedMotion,
                onTouch = { touched() },
            )
        }
        LiveRegion(announcer)
    }
}

@Composable
private fun BackToArticle(state: PianoRollState, onTouch: () -> Unit) {
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.mode == PianoRollMode.Roll,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = {
            onTouch()
            state.backCompleted()
        },
    )
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect {
                onTouch()
                state.backProgress(it)
            }
    }
}

@Composable
private fun Page(
    state: PianoRollState,
    voice: PianoRollVoice,
    stage: RollStage,
    head: RollHead,
    colors: PianoRollColors,
    drawn: Pair<RollSpriteKey, RollSprites>?,
    onPainted: (Pair<RollSpriteKey, RollSprites>) -> Unit,
    kept: PianoRollKept,
    painting: CoroutineContext,
    reducedMotion: Boolean,
    onTouch: () -> Unit,
) {
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val fonts = rememberPianoRollFonts()
    val type =
        remember(measurer, fonts, density, stage, head) {
            val texts = Snapshot.withoutReadObservation { state.score.words.map { it.text } }
            RollType(measurer, fonts, density, stage, head, texts)
        }
    val layout = remember(type, state) { derivedStateOf { type.layout(state.score) } }
    KeepLayout(state, layout)

    val labels =
        RollLabels(
            header = stringResource(Res.string.pianoroll_header),
            done = stringResource(Res.string.pianoroll_done),
            rewindSeconds = stringResource(Res.string.pianoroll_rewind_seconds),
            timeOf = stringResource(Res.string.pianoroll_time_of),
            warming = stringResource(Res.string.pianoroll_warming),
        )
    val listenPill = stringResource(Res.string.pianoroll_listen)
    val resumePill = stringResource(Res.string.pianoroll_resume)
    val controlWords = controlWords()
    val voiceWords =
        VoiceWords(
            device = stringResource(Res.string.pianoroll_voice_device),
            notes = stringResource(Res.string.pianoroll_voice_notes),
            off = stringResource(Res.string.pianoroll_voice_off),
            warming = labels.warming,
        )
    val voices = listOf(voiceWords.device, voiceWords.notes, voiceWords.off)
    MeasureAhead(state, type, labels, voices) { state.score }
    // Ahead of the Listen that brings the voice's score in.
    MeasureAhead(state, type, labels, voices) { voice.spoken?.score }
    // The player keeps the roll's last words while it slides away.
    val lastStatus = remember(state) { mutableStateOf<VoiceStatus?>(null) }
    KeepStatus(state, voice, lastStatus)
    val voiceLabel = {
        val status = if (state.mode == PianoRollMode.Roll) voice.status else lastStatus.value
        status?.let { voiceWords[it] }.orEmpty()
    }

    val key = RollSpriteKey(stage, density, colors, head)
    LaunchedEffect(type, colors) {
        val held =
            kept.sprites?.takeIf { it.first == key }
                ?: (key to withContext(painting) { bakeRollSprites(type, colors) })
        kept.sprites = held
        onPainted(held)
    }
    val painter = drawn?.let { (at, baked) ->
        remember(type, labels, baked) { PianoRollPainter(type, labels, at.colors, baked) }
    }

    val warm = remember {
        Animatable(Snapshot.withoutReadObservation { if (state.warming) 1f else 0f })
    }
    EaseWarming(state, reducedMotion, warm)

    val ring = (drawn?.first?.colors ?: colors).focusRing
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        Canvas(
            Modifier.fillMaxSize().testTag("pianoroll.canvas").pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onTouch()
                    state.pointerDown(
                        down.position.x / this.density,
                        down.position.y / this.density,
                        down.uptimeMillis,
                    )
                    var lifted = false
                    var time = down.uptimeMillis
                    try {
                        while (true) {
                            val change =
                                awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    ?: break
                            time = change.uptimeMillis
                            if (change.changedToUp()) {
                                lifted = true
                                break
                            }
                            if (change.isConsumed || !change.pressed) break
                            state.pointerMove(change.position.y / this.density, time)
                            change.consume()
                        }
                    } finally {
                        state.pointerUp(time, cancelled = !lifted)
                    }
                }
            },
        ) {
            val ready = painter ?: return@Canvas
            drawIntoCanvas {
                ready.draw(
                    Canvas2D(it, size.width.toInt(), size.height.toInt()),
                    layout.value,
                    RollFrame(
                        m = state.m,
                        pos = state.pos,
                        scroll = state.scroll,
                        pauseIcon = state.pauseIcon,
                        resumed = state.resumed,
                        pill = if (state.resumed) resumePill else listenPill,
                        voice = voiceLabel(),
                        warming = warm.value,
                        listenLeft = state.listenLeft,
                    ),
                )
            }
        }
        Said(
            { labels.header },
            Modifier.fillMaxWidth().height(stage.top.dp),
            isHeading = true,
        )
        Controls(
            state,
            stage,
            type,
            layout,
            controlWords,
            voiceLabel,
            ring,
            onTouch,
        )
    }
}

@Composable
private fun KeepLayout(state: PianoRollState, layout: State<RollLayout>) {
    val now = layout.value
    SideEffect { state.layout(now) }
}

@Composable
private fun KeepStatus(
    state: PianoRollState,
    voice: PianoRollVoice,
    last: MutableState<VoiceStatus?>,
) {
    if (state.mode != PianoRollMode.Roll) return
    val now = voice.status
    SideEffect { last.value = now }
}

@Composable
private fun EaseWarming(
    state: PianoRollState,
    reducedMotion: Boolean,
    warm: Animatable<Float, AnimationVector1D>,
) {
    val to = if (state.warming) 1f else 0f
    LaunchedEffect(to, reducedMotion) {
        if (warm.value == to) return@LaunchedEffect
        warm.animateTo(
            to,
            if (reducedMotion) snap() else tween(WarmingMillis, easing = EaseInOut),
        )
    }
}

@Composable
private fun Controls(
    state: PianoRollState,
    stage: RollStage,
    type: RollType,
    layout: State<RollLayout>,
    words: ControlWords,
    voiceLabel: () -> String,
    ring: Color,
    onTouch: () -> Unit,
) {
    val shown =
        remember(state) {
            val open = Snapshot.withoutReadObservation { state.mode == PianoRollMode.Roll }
            mutableStateOf(if (open) OnRoll else OnArticle)
        }
    val parts = shown.value
    val paperFocus = remember { FocusRequester() }
    val listenFocus = remember { FocusRequester() }
    SwapControls(state, shown, paperFocus, listenFocus)
    if (Part.Paper in parts) PaperSlider(state, stage, words.paper, paperFocus, ring, onTouch)
    if (Part.Voice in parts) VoiceText(stage, voiceLabel)
    if (Part.Rewind in parts) {
        RollButton(
            { words.rewind },
            x = stage.rewindX,
            y = stage.controlsY,
            width = 56f,
            height = 48f,
            ring = ring,
        ) {
            onTouch()
            state.rewind()
        }
    }
    if (Part.Play in parts) PlayButton(state, stage, words, ring, onTouch)
    if (Part.Done in parts) {
        RollButton(
            { words.done },
            x = stage.doneX,
            y = stage.controlsY,
            width = 76f,
            height = 48f,
            ring = ring,
        ) {
            onTouch()
            state.done()
        }
    }
    if (Part.ArticleTop in parts) {
        ArticleText(state, type, layout, whole = Part.ArticleRest in parts)
    }
    // Play and Listen share a place.
    if (Part.Play !in parts) ListenButton(state, stage, type, words, listenFocus, ring, onTouch)
}

// Apart from the controls, so that a tap recomposes none of them.
@Composable
private fun SwapControls(
    state: PianoRollState,
    shown: MutableState<Set<Part>>,
    paperFocus: FocusRequester,
    listenFocus: FocusRequester,
) {
    val open = state.mode == PianoRollMode.Roll
    LaunchedEffect(state, open) {
        for (step in if (open) Opening else Closing) {
            if (step(shown.value) != shown.value) {
                withFrameNanos { shown.value = step(shown.value) }
            }
        }
    }
    val input = LocalInputModeManager.current
    var opened by remember(state) { mutableStateOf(false) }
    val takesFocus =
        when {
            open -> paperFocus.takeIf { Part.Paper in shown.value }
            else -> listenFocus.takeIf { Part.Play !in shown.value }
        }
    LaunchedEffect(takesFocus) {
        val to = takesFocus.takeIf { open || opened }
        if (open) opened = true
        if (input.inputMode == InputMode.Keyboard) runCatching { to?.requestFocus() }
    }
}

@Composable
private fun MeasureAhead(
    state: PianoRollState,
    type: RollType,
    labels: RollLabels,
    voices: List<String>,
    score: () -> RollScore?,
) {
    val ahead = score()
    LaunchedEffect(state, type, labels, voices, ahead) {
        if (ahead == null) return@LaunchedEffect
        var mode = state.mode
        type.measureAhead(type.playerTexts(labels, voices, ahead.total)) {
            // Not in the frame the roll opens or closes, nor while it folds.
            val still = state.mode == mode && !state.folding
            mode = state.mode
            still
        }
        // A whole layout is too much for one frame of a moving roll, so it waits for the article.
        val atRest = { state.mode == PianoRollMode.Article && !state.folding }
        do {
            snapshotFlow(atRest).first { it }
            withFrameNanos {}
        } while (!atRest())
        if (ahead !== state.score) type.layout(ahead)
    }
}

@Composable
private fun Said(words: () -> String, modifier: Modifier, isHeading: Boolean = false) {
    Box(
        modifier.semantics {
            text = AnnotatedString(words())
            if (isHeading) heading()
        },
    )
}

@Composable
private fun VoiceText(stage: RollStage, label: () -> String) {
    Said(
        label,
        Modifier.absoluteOffset(
                (stage.cardLeft + stage.cardWidth - 122).dp,
                (stage.cardTop + 9).dp,
            )
            .size(100.dp, 20.dp),
    )
}

private class ArticleParagraph(val words: String, val top: Float, val height: Float)

// The page is drawn on the canvas, so these say it where it is drawn.
@Composable
private fun ArticleText(
    state: PianoRollState,
    type: RollType,
    layout: State<RollLayout>,
    whole: Boolean,
) {
    val stage = type.stage
    val head = type.head
    val density = LocalDensity.current.density
    // The voice's score moves nothing in the article.
    val paragraphs =
        remember(type, state) {
            val laid = Snapshot.withoutReadObservation { layout.value }
            laid.score.words
                .groupBy { it.paragraph }
                .values
                .map { words ->
                    val first = laid.places[words.first().index].articleY
                    val last = laid.places[words.last().index].articleY
                    ArticleParagraph(
                        words.joinToString(" ") { it.text },
                        first - stage.lineHeight / 2,
                        last - first + stage.lineHeight,
                    )
                }
        }
    Box(
        Modifier.absoluteOffset(y = stage.top.dp)
            .size(stage.width.dp, (stage.height - stage.top).dp)
            .clipToBounds()
            .semantics {
                verticalScrollAxisRange =
                    ScrollAxisRange({ state.scroll }, { layout.value.articleHeight })
                scrollBy { _, y ->
                    state.scrollPage(y / density)
                    true
                }
            },
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        PageText(
            state,
            stage,
            "${head.kicker}. ${head.title.joinToString(" ")}. ${head.byline}",
            x = stage.articleLeft,
            y = stage.top,
            width = stage.articleWidth,
            height = stage.headHeight,
            isHeading = true,
        )
        for (paragraph in if (whole) paragraphs else paragraphs.take(paragraphs.size / 2)) {
            PageText(
                state,
                stage,
                paragraph.words,
                x = stage.articleLeft + 22,
                y = paragraph.top,
                width = stage.articleWidth - 44,
                height = paragraph.height,
            )
        }
    }
}

@Composable
private fun PageText(
    state: PianoRollState,
    stage: RollStage,
    words: String,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    isHeading: Boolean = false,
) {
    Said(
        { words },
        Modifier.absoluteOffset {
                IntOffset(
                    (x * density).roundToInt(),
                    ((y - stage.top - state.scroll) * density).roundToInt(),
                )
            }
            .size(width.dp, height.dp),
        isHeading,
    )
}

@Composable
private fun PaperSlider(
    state: PianoRollState,
    stage: RollStage,
    label: String,
    focus: FocusRequester,
    ring: Color,
    onTouch: () -> Unit,
) {
    val told =
        remember(state) {
            mutableIntStateOf(Snapshot.withoutReadObservation { state.word })
        }
    KeepTold(state, told)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.absoluteOffset(stage.paperLeft.dp, stage.paperTop.dp)
            .size(
                (stage.paperRight - stage.paperLeft).dp,
                (stage.paperBottom - stage.paperTop).dp,
            )
            .testTag("pianoroll.paper")
            .focusRing(interaction, ring, corner = 4f)
            .focusRequester(focus)
            .focusable(interactionSource = interaction)
            .semantics {
                contentDescription = label
                val last = state.score.words.lastIndex
                stateDescription = state.score.sentenceText(state.word)
                progressBarRangeInfo =
                    ProgressBarRangeInfo(
                        told.intValue.toFloat(),
                        0f..last.toFloat(),
                        last - 1,
                    )
                setProgress {
                    onTouch()
                    val by = it.roundToInt() - told.intValue
                    // A screen reader's raise or lower goes from where the roll is heading.
                    if (abs(by) == 1) state.stepWord(by) else state.seekWord(it.roundToInt())
                    true
                }
            },
    )
}

@Composable
private fun KeepTold(state: PianoRollState, told: MutableIntState) {
    if (state.mode != PianoRollMode.Roll) return
    val word = state.word
    // Left to itself the roll is told once a sentence, or a screen reader talks over the voice.
    val steady = state.playing && !state.held && !state.seeking
    val arrived = remember(state.score, state.score.words[word].sentence, steady) { word }
    val now = if (steady) arrived else word
    SideEffect { told.intValue = now }
}

@Composable
private fun PlayButton(
    state: PianoRollState,
    stage: RollStage,
    words: ControlWords,
    ring: Color,
    onTouch: () -> Unit,
) {
    RollButton(
        { if (state.playing) words.pause else words.play },
        x = stage.playX,
        y = stage.controlsY,
        width = 58f,
        height = 58f,
        ring = ring,
    ) {
        onTouch()
        state.toggle()
    }
}

@Composable
private fun ListenButton(
    state: PianoRollState,
    stage: RollStage,
    type: RollType,
    words: ControlWords,
    focus: FocusRequester,
    ring: Color,
    onTouch: () -> Unit,
) {
    RollButton(
        {
            when {
                state.warming -> words.warming
                state.resumed -> words.resume
                else -> words.listen
            }
        },
        x = stage.listenX,
        y = stage.controlsY,
        width = if (state.warming) warmPillWidth(type, words.warming) else PillWidth,
        height = 50f,
        ring = ring,
        Modifier.testTag("pianoroll.listen").focusRequester(focus),
    ) {
        onTouch()
        state.listen()
    }
}

@Composable
private fun RollButton(
    label: () -> String,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    ring: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.absoluteOffset((x - width / 2).dp, (y - height / 2).dp)
            .size(width.dp, height.dp)
            .focusRing(interaction, ring, corner = 18f)
            .then(modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = label() },
    )
}

// No indication is drawn on a press, so the keyboard's focus is drawn here.
@Composable
private fun Modifier.focusRing(
    interaction: InteractionSource,
    color: Color,
    corner: Float,
): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    val input = LocalInputModeManager.current
    return drawBehind {
        if (!focused || input.inputMode != InputMode.Keyboard) return@drawBehind
        val line = 2.dp.toPx()
        val out = 2.dp.toPx() + line / 2
        drawRoundRect(
            color,
            Offset(-out, -out),
            Size(size.width + 2 * out, size.height + 2 * out),
            CornerRadius(corner.dp.toPx() + out),
            Stroke(line),
        )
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
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            text = AnnotatedString(announcer.said)
        },
    )
}
