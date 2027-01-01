package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PufferLabelColors
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.archivo_extrabold
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.puffernylon_like
import dev.dimvlachos.lab.resources.puffernylon_next
import dev.dimvlachos.lab.resources.puffernylon_pause
import dev.dimvlachos.lab.resources.puffernylon_play
import dev.dimvlachos.lab.resources.puffernylon_position
import dev.dimvlachos.lab.resources.puffernylon_position_value
import dev.dimvlachos.lab.resources.puffernylon_previous
import dev.dimvlachos.lab.resources.puffernylon_said_liked
import dev.dimvlachos.lab.resources.puffernylon_said_paused
import dev.dimvlachos.lab.resources.puffernylon_said_playing
import dev.dimvlachos.lab.resources.puffernylon_said_start
import dev.dimvlachos.lab.resources.puffernylon_said_unliked
import dev.dimvlachos.lab.resources.puffernylon_said_volume
import dev.dimvlachos.lab.resources.puffernylon_song
import dev.dimvlachos.lab.resources.puffernylon_song1_artist
import dev.dimvlachos.lab.resources.puffernylon_song1_title
import dev.dimvlachos.lab.resources.puffernylon_song2_artist
import dev.dimvlachos.lab.resources.puffernylon_song2_title
import dev.dimvlachos.lab.resources.puffernylon_song3_artist
import dev.dimvlachos.lab.resources.puffernylon_song3_title
import dev.dimvlachos.lab.resources.puffernylon_title
import dev.dimvlachos.lab.resources.puffernylon_volume
import dev.dimvlachos.lab.resources.puffernylon_volume_down
import dev.dimvlachos.lab.resources.puffernylon_volume_up
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private val log = Logger.withTag("PufferNylon")

private const val Smallest = 100f
private const val Frame = 1f / 60f
private const val PreviewFrames = 30
private const val SeekStep = 5f
private const val TuneLead = .05f
private const val NoteEvery = .36f
private const val LongestStep = .15f
// The high clip is an octave above the low one.
private const val HighFrom = 8
private val Chords =
    arrayOf(
        intArrayOf(0, 7, 16, 14),
        intArrayOf(-4, 8, 15, 12),
        intArrayOf(-7, 5, 12, 9),
        intArrayOf(-5, 7, 11, 14),
    )
private val Walk = intArrayOf(0, 1, 2, 3, 1, 2, 3, 2)

private class PufferWords(
    val like: String,
    val position: String,
    val positionValue: String,
    val previous: String,
    val play: String,
    val pause: String,
    val next: String,
    val volumeDown: String,
    val volume: String,
    val volumeUp: String,
    val song: String,
    val playing: String,
    val paused: String,
    val start: String,
    val saidVolume: String,
    val liked: String,
    val unliked: String,
    val names: List<PufferName>,
) {
    fun song(song: Int): String = both(this.song, names[song].title, names[song].artist)

    fun position(seconds: Int, of: Int): String =
        both(positionValue, pufferClock(seconds), pufferClock(of))

    fun say(news: PufferNews?): String =
        when (news) {
            null -> ""
            is PufferNews.Playing -> playing.replace("%1\$s", names[news.song].title)
            PufferNews.Paused -> paused
            is PufferNews.Song -> song(news.song)
            PufferNews.BackToStart -> start
            is PufferNews.Volume -> saidVolume.replace("%1\$d", news.percent.toString())
            is PufferNews.Position -> pufferClock(news.seconds)
            PufferNews.Liked -> liked
            PufferNews.LikeRemoved -> unliked
        }

    private fun both(format: String, first: String, second: String): String =
        format.replace("%1\$s", first).replace("%2\$s", second)
}

// Looked up ahead, so that a press composes nothing.
@Composable
private fun words(): PufferWords =
    PufferWords(
        like = stringResource(Res.string.puffernylon_like),
        position = stringResource(Res.string.puffernylon_position),
        positionValue = stringResource(Res.string.puffernylon_position_value),
        previous = stringResource(Res.string.puffernylon_previous),
        play = stringResource(Res.string.puffernylon_play),
        pause = stringResource(Res.string.puffernylon_pause),
        next = stringResource(Res.string.puffernylon_next),
        volumeDown = stringResource(Res.string.puffernylon_volume_down),
        volume = stringResource(Res.string.puffernylon_volume),
        volumeUp = stringResource(Res.string.puffernylon_volume_up),
        song = stringResource(Res.string.puffernylon_song),
        playing = stringResource(Res.string.puffernylon_said_playing),
        paused = stringResource(Res.string.puffernylon_said_paused),
        start = stringResource(Res.string.puffernylon_said_start),
        saidVolume = stringResource(Res.string.puffernylon_said_volume),
        liked = stringResource(Res.string.puffernylon_said_liked),
        unliked = stringResource(Res.string.puffernylon_said_unliked),
        names =
            listOf(
                PufferName(
                    stringResource(Res.string.puffernylon_song1_title),
                    stringResource(Res.string.puffernylon_song1_artist),
                ),
                PufferName(
                    stringResource(Res.string.puffernylon_song2_title),
                    stringResource(Res.string.puffernylon_song2_artist),
                ),
                PufferName(
                    stringResource(Res.string.puffernylon_song3_title),
                    stringResource(Res.string.puffernylon_song3_artist),
                ),
            ),
    )

private class Speaker {
    var out: (PufferSound) -> Unit = {}
    private var muted = false

    fun sound(sound: PufferSound) {
        if (muted) return
        if (sound == PufferSound.Press) log.i { "sound press" }
        out(sound)
    }

    fun quietly(act: () -> Unit) {
        muted = true
        act()
        muted = false
    }
}

// The prototype's tune, a note at a time: a bar's chord walked up and down, higher for each later
// song. Where it has got to is kept over a pause.
private class PufferTune {
    private var wait = TuneLead
    private var next = 0
    private var running = false

    fun advance(
        dt: Float,
        state: PufferPlayerState,
        note: (high: Boolean, rate: Float, volume: Float) -> Unit,
    ) {
        if (!state.playing) return stop()
        if (!running) {
            running = true
            log.i { "song on" }
        }
        wait -= min(dt, LongestStep)
        if (wait > 0f) return
        wait += NoteEvery
        val semitones = Chords[(next shr 3) % Chords.size][Walk[next % Walk.size]] + state.song * 2
        next++
        if (state.volume <= 0f) return
        val high = semitones >= HighFrom
        note(high, 2f.pow((if (high) semitones - 12 else semitones) / 12f), state.volume)
    }

    fun stop() {
        wait = TuneLead
        if (!running) return
        running = false
        log.i { "song off" }
    }
}

@Composable
private fun ownJacket(): PufferJacket {
    val inspection = LocalInspectionMode.current
    val jacket = remember {
        if (inspection) {
            // A preview has one frame, so it bakes and lights within it, with no clock to stop it.
            PufferJacket(Dispatchers.Unconfined) { maps, scope ->
                PufferTouched(maps, scope, nanos = { 0L })
            }
        } else {
            PufferJacket()
        }
    }
    DisposableEffect(jacket) { onDispose { jacket.close() } }
    return jacket
}

// A music player sewn from a down jacket. A [jacket] kept by the caller outlives it.
@Composable
internal fun PufferPlayer(
    state: PufferPlayerState,
    modifier: Modifier = Modifier,
    jacket: PufferJacket = ownJacket(),
    insets: WindowInsets = WindowInsets(0),
    reducedMotion: Boolean = rememberReducedMotion(),
    onSound: (PufferSound) -> Unit = {},
    onNote: (high: Boolean, rate: Float, volume: Float) -> Unit = { _, _, _ -> },
    onTouch: () -> Unit = {},
) {
    val dark = LabTheme.isDark
    // The cloth of a new theme takes a while to bake, and everything turns with it.
    val worn by remember(jacket, dark) { derivedStateOf { jacket.shown?.dark ?: dark } }
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val touched by rememberUpdatedState(onTouch)
    val note = rememberUpdatedState(onNote)
    val words = words()
    val title = stringResource(Res.string.puffernylon_title)
    val display = Font(Res.font.archivo_extrabold, FontWeight.ExtraBold)
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    val fonts =
        remember(display, medium, bold) {
            PufferFonts(FontFamily(display), FontFamily(medium, bold))
        }
    val speaker = remember(state) { Speaker() }
    val tune = remember(state) { PufferTune() }
    SideEffect {
        speaker.out = onSound
        state.sound = speaker::sound
        state.reducedMotion = reducedMotion
    }
    // Out of sight a press lets go without a sound, and the tune waits.
    fun hush() {
        speaker.quietly { state.cancel() }
        tune.stop()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { hush() }
    DisposableEffect(state, tune) { onDispose { hush() } }

    // A player's controls run one way in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // Read only when drawn or after the fit: on a new size the fit itself changes the theme
        // worn.
        Box(
            modifier.drawBehind { drawRect(nylonColors(worn).app) }.windowInsetsPadding(insets),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = constraints.maxWidth / density.density
                val height = constraints.maxHeight / density.density
                if (width < Smallest || height < Smallest) return@BoxWithConstraints
                val frame = remember { mutableIntStateOf(0) }
                val pattern =
                    remember(state, jacket, width, height, density.fontScale, dark) {
                        // Or a skip, or the first picture landing, would compose all of this again.
                        Snapshot.withoutReadObservation {
                            jacket
                                .fit(
                                    width,
                                    height,
                                    density.fontScale,
                                    dark,
                                    state.song,
                                    state.volume,
                                )
                                .also {
                                    if (inspection) {
                                        repeat(PreviewFrames) { jacket.advance(Frame, state) }
                                    }
                                }
                        }
                    }
                if (!inspection) StepWhileMoving(state, jacket, pattern, tune, frame, note)
                val colors = nylonColors(worn)
                val labelColors = if (worn) PufferLabelColors.Dark else PufferLabelColors.Light

                Box(
                    Modifier.fillMaxSize()
                        .semantics { isTraversalGroup = true }
                        .pointerInput(state, pattern) {
                            awaitPointerEventScope {
                                var holder: PointerId? = null
                                try {
                                    while (true) {
                                        for (change in awaitPointerEvent().changes) {
                                            val id = change.id
                                            val x = change.position.x / this.density
                                            val y = change.position.y / this.density
                                            if (change.changedToDownIgnoreConsumed()) {
                                                if (change.isConsumed) continue
                                                touched()
                                                if (state.down(id.value, x, y, pattern)) {
                                                    holder = id
                                                    change.consume()
                                                }
                                            } else if (id == holder) {
                                                // The system's back swipe takes a press away
                                                // with an up already consumed.
                                                if (change.isConsumed) {
                                                    state.cancel()
                                                    holder = null
                                                } else if (change.changedToUp()) {
                                                    state.up(id.value, x, y, pattern)
                                                    holder = null
                                                    change.consume()
                                                } else if (change.positionChanged()) {
                                                    state.move(id.value, x, y, pattern)
                                                    change.consume()
                                                }
                                            }
                                        }
                                    }
                                } finally {
                                    if (holder != null) speaker.quietly { state.cancel() }
                                }
                            }
                        },
                ) {
                    Canvas(Modifier.fillMaxSize().clipToBounds()) {
                        frame.intValue
                        drawPufferJacket(jacket, state)
                    }
                    PufferPrint(state, pattern, colors, fonts)
                    PufferLabel(state, pattern, words.names, colors, labelColors, fonts, frame)
                    PufferTitle(title, pattern, colors, fonts)
                    Controls(state, pattern, words, colors.print) { touched() }
                    News(state, words)
                }
            }
        }
    }
}

private fun nylonColors(dark: Boolean): PufferNylonColors =
    if (dark) PufferNylonColors.Dark else PufferNylonColors.Light

@Composable
private fun StepWhileMoving(
    state: PufferPlayerState,
    jacket: PufferJacket,
    pattern: PufferPattern,
    tune: PufferTune,
    frame: MutableIntState,
    note: State<(Boolean, Float, Float) -> Unit>,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, jacket, pattern, tune, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            var moving = true
            var stirred = 0
            var shown: PufferSet? = null
            var wanted: PufferSet? = null
            var lit: PufferLit? = null
            while (true) {
                if (!moving) {
                    // A touch, a key, or a picture that has been baked.
                    snapshotFlow {
                        state.stirred != stirred ||
                            jacket.shown !== shown ||
                            jacket.wanted !== wanted ||
                            jacket.wanted?.lit !== lit
                    }
                        .first { it }
                    last = 0L
                }
                withFrameNanos { now ->
                    stirred = state.stirred
                    shown = jacket.shown
                    wanted = jacket.wanted
                    lit = wanted?.lit
                    // The first frame after a sleep has no time to pass yet.
                    val first = last == 0L
                    val dt = if (first) 0f else (now - last) / 1e9f
                    last = now
                    val air = state.advance(dt, pattern)
                    val cloth = jacket.advance(dt, state)
                    tune.advance(dt, state, note.value)
                    moving = first || air || cloth
                    frame.intValue++
                }
            }
        }
    }
}

// The nodes a screen reader and the keys go by. They lie over the controls, none over another, and
// take no touches.
@Composable
private fun Controls(
    state: PufferPlayerState,
    pattern: PufferPattern,
    words: PufferWords,
    ring: Color,
    onTouch: () -> Unit,
) {
    // A control that a finger holds is the finger's.
    fun act(control: PufferControl) {
        onTouch()
        if (state.holding != control) state.activate(control, pattern)
    }
    fun turn(value: Float) {
        onTouch()
        if (state.holding != PufferControl.Volume) state.turnVolume(value)
    }
    fun seek(seconds: Float) {
        onTouch()
        if (state.holding != PufferControl.Seek) state.seekTo(seconds)
    }

    @Composable
    fun Button(
        control: PufferControl,
        order: Float,
        rect: Rect = pattern.bounds(control),
        semantics: SemanticsPropertyReceiver.() -> Unit,
    ) {
        Node(rect, ring, press = { act(control) }) {
            role = Role.Button
            traversalIndex = order
            onClick {
                act(control)
                true
            }
            semantics()
        }
    }

    Button(PufferControl.Like, 1f) {
        contentDescription = words.like
        toggleableState = ToggleableState(state.liked)
    }

    val label = pattern.label
    Node(Rect(label.left, pattern.labelTop, label.right, pattern.seekTop), ring) {
        traversalIndex = 2f
        contentDescription = words.song(state.song)
    }

    Node(
        pattern.bounds(PufferControl.Seek),
        ring,
        steer = { key ->
            val to =
                when (key) {
                    Key.MoveHome -> 0f
                    Key.MoveEnd -> state.length.toFloat()
                    else -> stepsFor(key)?.let { state.position + it * SeekStep }
                }
            if (to != null) seek(to)
            to != null
        },
    ) {
        traversalIndex = 3f
        contentDescription = words.position
        stateDescription = words.position(state.toldSecond, state.length)
        progressBarRangeInfo =
            ProgressBarRangeInfo(state.toldSecond.toFloat(), 0f..state.length.toFloat())
        setProgress {
            // A screen reader steps from the told position, which may be far behind the song.
            val by = it - state.toldSecond
            val isStep = abs(abs(by) - state.length / 20f) <= .01f
            seek(if (isStep) state.position + by else it)
            true
        }
    }

    Button(PufferControl.Previous, 4f) { contentDescription = words.previous }
    // Trimmed to its row, or it would lie over the song's position and the volume.
    val play = pattern.bounds(PufferControl.Play)
    Button(
        PufferControl.Play,
        5f,
        Rect(play.left, pattern.transportTop, play.right, pattern.volumeTop),
    ) {
        contentDescription = if (state.playing) words.pause else words.play
    }
    Button(PufferControl.Next, 6f) { contentDescription = words.next }

    Button(PufferControl.VolumeDown, 7f) {
        contentDescription = words.volumeDown
        if (state.volume <= 0f) disabled()
    }
    Node(
        pattern.bounds(PufferControl.Volume),
        ring,
        steer = { key ->
            val to =
                when (key) {
                    Key.MoveHome -> 0f
                    Key.MoveEnd -> 1f
                    else -> stepsFor(key)?.let { state.volume + it / (2f * VolumeChambers) }
                }
            if (to != null) turn(to)
            to != null
        },
    ) {
        traversalIndex = 8f
        contentDescription = words.volume
        progressBarRangeInfo =
            ProgressBarRangeInfo((state.volume * 100).roundToInt().toFloat(), 0f..100f)
        setProgress {
            turn(it / 100)
            true
        }
    }
    Button(PufferControl.VolumeUp, 9f) {
        contentDescription = words.volumeUp
        if (state.volume >= 1f) disabled()
    }
}

private fun stepsFor(key: Key): Int? =
    when (key) {
        Key.DirectionRight,
        Key.DirectionUp -> 1
        Key.DirectionLeft,
        Key.DirectionDown -> -1
        Key.PageUp -> 2
        Key.PageDown -> -2
        else -> null
    }

@Composable
private fun Node(
    rect: Rect,
    ring: Color,
    press: (() -> Unit)? = null,
    steer: ((Key) -> Boolean)? = null,
    semantics: SemanticsPropertyReceiver.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    // The key may come up in another window.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { held = false }
    Box(
        Modifier.absoluteOffset(rect.left.dp, rect.top.dp)
            .size(rect.width.dp, rect.height.dp)
            .drawBehind {
                if (focused && input.inputMode != InputMode.Touch) {
                    val inset = 3.75.dp.toPx()
                    val inner = Size(size.width - 2 * inset, size.height - 2 * inset)
                    drawRoundRect(
                        ring,
                        Offset(inset, inset),
                        inner,
                        CornerRadius(12.dp.toPx()),
                        style = Stroke(2.5.dp.toPx()),
                    )
                }
            }
            .then(
                if (press == null && steer == null) {
                    Modifier
                } else {
                    Modifier.onFocusChanged {
                            focused = it.isFocused
                            if (!it.isFocused) held = false
                        }
                        .onKeyEvent {
                            val pressing =
                                it.key == Key.Enter ||
                                    it.key == Key.NumPadEnter ||
                                    it.key == Key.DirectionCenter ||
                                    it.key == Key.Spacebar
                            if (press != null && pressing) {
                                // On the way up, as the platform's buttons do.
                                if (it.type == KeyEventType.KeyDown) {
                                    held = true
                                } else if (it.type == KeyEventType.KeyUp && held) {
                                    held = false
                                    press()
                                }
                                true
                            } else {
                                it.type == KeyEventType.KeyDown && steer?.invoke(it.key) == true
                            }
                        }
                        .focusable()
                },
            )
            .semantics(properties = semantics),
    )
}

@Composable
private fun News(state: PufferPlayerState, words: PufferWords) {
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            text = AnnotatedString(words.say(state.news))
        },
    )
}
