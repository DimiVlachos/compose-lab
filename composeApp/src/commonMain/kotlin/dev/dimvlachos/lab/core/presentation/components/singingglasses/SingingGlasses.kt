package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.PlayPcm
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SingingGlassesColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.singingglasses_artist
import dev.dimvlachos.lab.resources.singingglasses_band_1
import dev.dimvlachos.lab.resources.singingglasses_band_2
import dev.dimvlachos.lab.resources.singingglasses_band_3
import dev.dimvlachos.lab.resources.singingglasses_band_4
import dev.dimvlachos.lab.resources.singingglasses_band_5
import dev.dimvlachos.lab.resources.singingglasses_band_said
import dev.dimvlachos.lab.resources.singingglasses_bass
import dev.dimvlachos.lab.resources.singingglasses_custom
import dev.dimvlachos.lab.resources.singingglasses_flat
import dev.dimvlachos.lab.resources.singingglasses_flat_said
import dev.dimvlachos.lab.resources.singingglasses_label_1
import dev.dimvlachos.lab.resources.singingglasses_label_2
import dev.dimvlachos.lab.resources.singingglasses_label_3
import dev.dimvlachos.lab.resources.singingglasses_label_4
import dev.dimvlachos.lab.resources.singingglasses_label_5
import dev.dimvlachos.lab.resources.singingglasses_minus
import dev.dimvlachos.lab.resources.singingglasses_pause
import dev.dimvlachos.lab.resources.singingglasses_paused
import dev.dimvlachos.lab.resources.singingglasses_play
import dev.dimvlachos.lab.resources.singingglasses_playing
import dev.dimvlachos.lab.resources.singingglasses_plus
import dev.dimvlachos.lab.resources.singingglasses_preset_said
import dev.dimvlachos.lab.resources.singingglasses_ring
import dev.dimvlachos.lab.resources.singingglasses_song
import dev.dimvlachos.lab.resources.singingglasses_speaker
import dev.dimvlachos.lab.resources.singingglasses_title
import dev.dimvlachos.lab.resources.singingglasses_vocal
import dev.dimvlachos.lab.resources.singingglasses_warm
import dev.dimvlachos.lab.resources.singingglasses_zero
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal const val StageFadeMs = 300

// What is slow to make, kept across Watch's fresh runs. Nothing in it changes once made.
internal class KeptGlasses {
    var art: GlassesArt? by mutableStateOf(null)
    var song: FloatArray? = null
}

private class GlassesText(
    val title: String,
    val speaker: String,
    val song: String,
    val artist: String,
    val play: String,
    val pause: String,
    val playing: String,
    val paused: String,
    val labels: List<String>,
    val bands: List<String>,
    // By [GlassPreset.ordinal].
    val presets: List<String>,
    val ring: String,
    val flatSaid: String,
    val presetSaid: List<String>,
    // By dB, from -12.
    val levels: List<String>,
    private val spokenBands: List<String>,
    private val bandSaid: String,
) {
    fun level(db: Int): String = levels[db + MaxDb.toInt()]

    // Filled in as it is said: a string for every band at every dB is a long first frame.
    fun bandSaid(band: Int, db: Int): String =
        bandSaid.replace("%1\$s", spokenBands[band]).replace("%2\$s", level(db))
}

@Composable
private fun glassesText(): GlassesText {
    val bands =
        listOf(
            stringResource(Res.string.singingglasses_band_1),
            stringResource(Res.string.singingglasses_band_2),
            stringResource(Res.string.singingglasses_band_3),
            stringResource(Res.string.singingglasses_band_4),
            stringResource(Res.string.singingglasses_band_5),
        )
    val presets =
        listOf(
            stringResource(Res.string.singingglasses_flat),
            stringResource(Res.string.singingglasses_warm),
            stringResource(Res.string.singingglasses_vocal),
            stringResource(Res.string.singingglasses_bass),
            stringResource(Res.string.singingglasses_custom),
        )
    val levels =
        (-MaxDb.toInt()..MaxDb.toInt()).map { db ->
            when {
                db > 0 -> pluralStringResource(Res.plurals.singingglasses_plus, db, db)
                db < 0 -> pluralStringResource(Res.plurals.singingglasses_minus, -db, -db)
                else -> stringResource(Res.string.singingglasses_zero)
            }
        }
    return GlassesText(
        title = stringResource(Res.string.singingglasses_title),
        speaker = stringResource(Res.string.singingglasses_speaker),
        song = stringResource(Res.string.singingglasses_song),
        artist = stringResource(Res.string.singingglasses_artist),
        play = stringResource(Res.string.singingglasses_play),
        pause = stringResource(Res.string.singingglasses_pause),
        playing = stringResource(Res.string.singingglasses_playing),
        paused = stringResource(Res.string.singingglasses_paused),
        labels =
            listOf(
                stringResource(Res.string.singingglasses_label_1),
                stringResource(Res.string.singingglasses_label_2),
                stringResource(Res.string.singingglasses_label_3),
                stringResource(Res.string.singingglasses_label_4),
                stringResource(Res.string.singingglasses_label_5),
            ),
        bands = bands,
        presets = presets,
        ring = stringResource(Res.string.singingglasses_ring),
        flatSaid = stringResource(Res.string.singingglasses_flat_said),
        presetSaid = presets.map { stringResource(Res.string.singingglasses_preset_said, it) },
        levels = levels,
        spokenBands = bands,
        bandSaid = stringResource(Res.string.singingglasses_band_said),
    )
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

private fun GlassesState.mixerControls(): MixerControls =
    MixerControls(
        gains = FloatArray(BandCount) { glasses[it].level },
        rimHz = FloatArray(BandCount) { glassPitch(it, glasses[it].level) },
        rimGain = FloatArray(BandCount) { glasses[it].sing * .1f },
        songGain = if (playing) 1f else 0f,
        songAt = song.mod(SongSeconds).toFloat(),
    )

@Composable
internal fun SingingGlasses(
    state: GlassesState,
    modifier: Modifier = Modifier,
    kept: KeptGlasses = remember { KeptGlasses() },
    reducedMotion: Boolean = rememberReducedMotion(),
    onTouch: () -> Unit = {},
) {
    val colors = if (LabTheme.isDark) SingingGlassesColors.Dark else SingingGlassesColors.Light
    val text = glassesText()
    val density = LocalDensity.current.density
    val touched by rememberUpdatedState(onTouch)
    SideEffect { state.reducedMotion = reducedMotion }
    // A bake kept in the other theme would show, then cut to this one's.
    remember(kept) { kept.apply { if (art?.colors?.dark == !colors.dark) art = null } }

    val mixer = remember { GlassesMixer().also { it.song = kept.song } }
    LaunchedEffect(mixer) {
        if (kept.song == null) kept.song = renderSong(GlassesBakers)
        mixer.song = kept.song
    }
    PlayPcm(mixer) { state.awake }

    val layout = state.layout
    LaunchedEffect(layout, density, colors.dark) {
        val stage = layout ?: return@LaunchedEffect
        val made = kept.art
        if (
            made != null &&
                made.layout.width == stage.width &&
                made.layout.height == stage.height &&
                made.density == density &&
                made.colors.dark == colors.dark
        ) {
            return@LaunchedEffect
        }
        bakeGlassesArt(stage.width, stage.height, density, colors.dark)?.let { kept.art = it }
    }
    LaunchedEffect(colors.dark) { state.cancelPointer() }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, mixer, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (state.settled) {
                    val seen = state.frame
                    snapshotFlow { state.frame }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the water.
                    val dt = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    state.step(dt)
                    mixer.controls = state.mixerControls()
                }
            }
        }
    }

    val announcer = remember { Announcer() }
    DisposableEffect(state, text) {
        val listener: (GlassesEvent) -> Unit = { event ->
            announcer.say(
                when (event) {
                    is GlassesEvent.BandSet -> text.bandSaid(event.band, event.db)
                    is GlassesEvent.Chosen ->
                        if (event.preset == GlassPreset.Flat) text.flatSaid
                        else text.presetSaid[event.preset.ordinal]
                    is GlassesEvent.Playing -> if (event.playing) text.playing else text.paused
                },
            )
        }
        state.onEvent = listener
        onDispose { if (state.onEvent === listener) state.onEvent = null }
    }

    val appear = remember { Animatable(if (kept.art != null) 1f else 0f) }
    val skyHidden by
        remember(state, kept) {
            derivedStateOf { kept.art != null && appear.value == 1f }
        }
    Box(
        modifier
            .drawWithCache {
                val horizon = state.layout?.let { (it.tableY - 4) * density } ?: size.height
                val sky =
                    Brush.verticalGradient(
                        *colors.sky.toTypedArray(),
                        startY = 0f,
                        endY = horizon,
                    )
                // Under the scene it would only cost the GPU another whole stage at every frame.
                onDrawBehind { if (layout == null || !skyHidden) drawRect(sky) }
            }
            .onSizeChanged { state.layout(it.width / density, it.height / density) }
            // Any finger takes over from the demo's hand, before it is read.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToDownIgnoreConsumed() }) touched()
                    }
                }
            }
            .pointerInput(state, density) {
                awaitPointerEventScope {
                    var held: PointerId? = null
                    try {
                        while (true) {
                            val changes = awaitPointerEvent().changes
                            // The state may have let go of a finger still down, and this same
                            // event may bring the next one.
                            val pointer = held?.takeIf { state.owns(it.value) }
                            held = pointer
                            if (pointer == null) {
                                // Not awaitFirstDown: it waits for every finger to be new, so a
                                // thumb resting on the table would block the rest.
                                val down =
                                    changes.firstOrNull {
                                        val at = it.position / density
                                        it.changedToDown() && state.down(at.x, at.y, it.id.value)
                                    } ?: continue
                                down.consume()
                                held = down.id
                                continue
                            }
                            val change = changes.firstOrNull { it.id == pointer }
                            val lost = change == null || change.isConsumed
                            change?.consume()
                            if (!lost && change.pressed) {
                                val at = change.position / density
                                state.move(at.x, at.y, pointer.value)
                            } else {
                                state.release(pointer.value, cancel = lost)
                                held = null
                            }
                        }
                    } finally {
                        held?.let { state.release(it.value, cancel = true) }
                    }
                }
            },
    ) {
        if (layout != null) {
            Stage(state, layout, kept, text, appear)
            // A slide along the rims starts near the screen's edge on a narrow phone.
            Box(
                Modifier.offset(layout.rimStripStart.dp, (layout.rimY - 32).dp)
                    .size(
                        (layout.width - layout.rimStripStart).dp,
                        (layout.rimStripFoot - layout.rimY + 32).dp,
                    )
                    .testTag("rims")
                    .keepSystemGesturesOff(),
            )
            for (band in 0 until BandCount) {
                GlassBand(state, band, layout, colors, text, onTouch)
            }
            Header(layout, colors, text)
            SongCard(state, layout, colors, text, kept, onTouch)
            Presets(state, layout, colors, text, onTouch)
        }
        LiveRegion(announcer)
    }
}

private const val LabelGap = 4

@Composable
private fun Stage(
    state: GlassesState,
    layout: GlassesLayout,
    kept: KeptGlasses,
    text: GlassesText,
    appear: Animatable<Float, AnimationVector1D>,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val slot = layout.centre(1) - layout.centre(0) - LabelGap
    val labels =
        remember(measurer, density.density, density.fontScale, text.labels, slot) {
            GlassesLabels(measurer, text.labels, slot, density.density)
        }
    val painter = remember(state) { GlassesPainter(state) }
    val ready = kept.art != null
    LaunchedEffect(ready) { if (ready) appear.animateTo(1f, tween(StageFadeMs)) }
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = appear.value }) {
        state.frame
        val art = kept.art ?: return@Canvas
        val stage = state.layout ?: return@Canvas
        with(painter) { paint(stage, art, labels) }
    }
}

// Places a line of text by its baseline, as the prototype's canvas writes it.
private fun Modifier.atBaseline(x: Dp, baseline: Dp, fromRight: Boolean = false): Modifier =
    layout { measurable, constraints ->
        val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(placed.width, placed.height) {
            placed.place(
                x.roundToPx() - if (fromRight) placed.width else 0,
                baseline.roundToPx() - placed[FirstBaseline],
            )
        }
    }

private fun style(size: Float, weight: Int, color: Color) =
    TextStyle(fontSize = size.sp, fontWeight = FontWeight(weight), color = color)

// One line in a slot of its own: large text shrinks rather than run into its neighbours.
@Composable
private fun SlotText(
    text: String,
    style: TextStyle,
    width: Dp,
    modifier: Modifier,
    rise: Dp = Dp.Infinity,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val size =
        remember(measurer, density.density, density.fontScale, text, style, width, rise) {
            with(density) {
                val laid = measurer.fit(listOf(text), style, width.toPx(), rise.toPx())
                laid.single().layoutInput.style.fontSize
            }
        }
    BasicText(text, modifier, style = style.copy(fontSize = size), softWrap = false)
}

private const val HeaderGap = 8

@Composable
private fun Header(layout: GlassesLayout, colors: SingingGlassesColors, text: GlassesText) {
    val measurer = rememberTextMeasurer()
    val title = style(19f, 700, colors.ink)
    val speaker = style(12.5f, 500, colors.sub)
    // The row is split as the two are long, so that neither shrinks while both fit.
    val titleLong = measurer.measure(text.title, title).size.width.toFloat()
    val speakerLong = measurer.measure(text.speaker, speaker).size.width
    val row = (layout.columnWidth - 44 - HeaderGap).dp
    val titleSlot = row * (titleLong / (titleLong + speakerLong))
    SlotText(text.title, title, titleSlot, Modifier.atBaseline(22.dp, 62.5.dp))
    SlotText(
        text.speaker,
        speaker,
        row - titleSlot,
        Modifier.atBaseline((layout.columnWidth - 22).dp, 61.5.dp, fromRight = true),
    )
}

@Composable
private fun SongCard(
    state: GlassesState,
    layout: GlassesLayout,
    colors: SingingGlassesColors,
    text: GlassesText,
    kept: KeptGlasses,
    onTouch: () -> Unit,
) {
    val width = layout.columnWidth - 28
    Box(
        Modifier.offset(14.dp, CardY.dp)
            .size(width.dp, CardHeight.dp)
            .background(colors.card, RoundedCornerShape(18.dp)),
    ) {
        kept.art?.let { art ->
            Image(
                art.cover,
                contentDescription = null,
                Modifier.offset(8.dp, 8.dp).size(44.dp).clip(RoundedCornerShape(11.dp)),
            )
        }
        // From the cover to the play button. Each line may rise only to what is over it.
        val slot = (width - 63 - 54 - 4).dp
        SlotText(
            text.song,
            style(15f, 650, colors.ink),
            slot,
            Modifier.atBaseline(63.dp, 25.dp),
            rise = 25.dp,
        )
        SlotText(
            text.artist,
            style(12.5f, 400, colors.sub),
            slot,
            Modifier.atBaseline(63.dp, 41.dp),
            rise = 16.dp,
        )
        // A layer of its own: it moves at every frame, and nothing under it need be drawn again.
        Canvas(Modifier.fillMaxSize().graphicsLayer {}) {
            state.frame
            val length = (width - 135).dp.toPx()
            val top = Offset(63.dp.toPx(), 49.dp.toPx())
            val tall = 2.5.dp.toPx()
            val round = CornerRadius(1.25.dp.toPx())
            drawRoundRect(colors.line, top, Size(length, tall), round)
            // The card shows one short loop as a minute and a quarter into a song.
            val played = ((74 + state.song) % 222 / 222).toFloat()
            drawRoundRect(colors.ink, top, Size(length * played, tall), round)
        }
        PlayButton(state, colors, text, Modifier.offset((width - 54).dp, 6.dp), onTouch)
    }
}

// Play's triangle and pause's bars, each half of one shape.
private val PlayShape =
    listOf(
        floatArrayOf(-6f, -9f, 2.2f, -4.4f, 2.2f, 4.4f, -6f, 9f),
        floatArrayOf(1.8f, -4.6f, 10f, 0f, 10f, 0f, 1.8f, 4.6f),
    )
private val PauseShape =
    listOf(
        floatArrayOf(-7f, -8f, -2.5f, -8f, -2.5f, 8f, -7f, 8f),
        floatArrayOf(2.5f, -8f, 7f, -8f, 7f, 8f, 2.5f, 8f),
    )

@Composable
private fun PlayButton(
    state: GlassesState,
    colors: SingingGlassesColors,
    text: GlassesText,
    modifier: Modifier,
    onTouch: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val name = if (state.playing) text.pause else text.play
    val glyph = remember { PlayGlyph() }
    Canvas(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(if (focused) Modifier.border(2.dp, colors.focus, CircleShape) else Modifier)
            .clickable(interaction, indication = null, role = Role.Button) {
                onTouch()
                state.togglePlay()
            }
            .semantics { contentDescription = name },
    ) {
        state.frame
        glyph.shape(ease(state.playK), center, 1.dp.toPx())
        for (half in glyph.halves) drawPath(half, colors.ink)
    }
}

// Kept as they are until they change: a path made again at every frame is drawn from nothing.
private class PlayGlyph {
    val halves = List(2) { Path() }
    private var k = -1f
    private var centre = Offset.Zero
    private var unit = 0f

    fun shape(k: Float, centre: Offset, unit: Float) {
        if (k == this.k && centre == this.centre && unit == this.unit) return
        this.k = k
        this.centre = centre
        this.unit = unit
        halves.forEachIndexed { half, path ->
            val from = PlayShape[half]
            val to = PauseShape[half]
            path.reset()
            for (p in 0 until 4) {
                val x = centre.x + lerp(from[2 * p], to[2 * p], k) * unit
                val y = centre.y + lerp(from[2 * p + 1], to[2 * p + 1], k) * unit
                if (p == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
    }
}

private val PillEasing = CubicBezierEasing(.4f, 0f, .2f, 1f)

@Composable
private fun Presets(
    state: GlassesState,
    layout: GlassesLayout,
    colors: SingingGlassesColors,
    text: GlassesText,
    onTouch: () -> Unit,
) {
    val width = layout.columnWidth - 28
    val slot = (width - 6) / GlassPreset.entries.size
    val index by
        animateFloatAsState(
            state.preset.ordinal.toFloat(),
            tween(if (state.reducedMotion) 0 else 550, easing = PillEasing),
            label = "preset pill",
        )
    val hasCustom by remember(state) { derivedStateOf { state.custom != null } }
    Box(
        Modifier.offset(14.dp, (layout.height - 38 - 46).dp)
            .size(width.dp, 46.dp)
            .background(colors.track, RoundedCornerShape(23.dp))
            .padding(3.dp),
    ) {
        Box(
            Modifier.offset { IntOffset((slot * index).dp.roundToPx(), 0) }
                .width(slot.dp)
                .fillMaxHeight()
                .background(colors.pill, RoundedCornerShape(20.dp)),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            for (preset in GlassPreset.entries) {
                val selected = state.preset == preset
                val enabled = preset != GlassPreset.Custom || hasCustom
                val ink by
                    animateColorAsState(
                        if (selected) colors.pillInk else colors.ink,
                        tween(if (state.reducedMotion) 0 else 500),
                        label = "preset ink",
                    )
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                Box(
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (focused) {
                                Modifier.border(2.dp, colors.focus, RoundedCornerShape(20.dp))
                            } else {
                                Modifier
                            },
                        )
                        .selectable(
                            selected = selected,
                            interactionSource = interaction,
                            indication = null,
                            enabled = enabled,
                            role = Role.RadioButton,
                        ) {
                            onTouch()
                            state.choose(preset)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text.presets[preset.ordinal],
                        Modifier.padding(horizontal = 2.dp),
                        style = style(13.5f, 600, Color.Unspecified),
                        maxLines = 1,
                        color =
                            ColorProducer {
                                if (enabled) ink else ink.copy(alpha = ink.alpha * .5f)
                            },
                        autoSize =
                            TextAutoSize.StepBased(minFontSize = 4.sp, maxFontSize = 13.5.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassBand(
    state: GlassesState,
    band: Int,
    layout: GlassesLayout,
    colors: SingingGlassesColors,
    text: GlassesText,
    onTouch: () -> Unit,
) {
    val glass = state.glasses[band]
    // Read while composing, so that a screen reader hears of each new decibel.
    val db = glass.wholeGoal.coerceIn(-MaxDb.toInt(), MaxDb.toInt())
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        Modifier.offset(
                (layout.centre(band) - layout.radius - 2).dp,
                (layout.rimY - 10).dp,
            )
            .size((2 * layout.radius + 4).dp, (layout.footY - layout.rimY + 24).dp)
            .testTag("glass$band")
            .then(
                if (focused) Modifier.border(2.dp, colors.focus, RoundedCornerShape(26.dp))
                else Modifier,
            )
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val goal = glass.goal.roundToInt().toFloat()
                val to =
                    when (event.key) {
                        Key.DirectionUp,
                        Key.DirectionRight -> goal + 1
                        Key.DirectionDown,
                        Key.DirectionLeft -> goal - 1
                        Key.PageUp -> goal + 3
                        Key.PageDown -> goal - 3
                        Key.MoveHome -> -MaxDb
                        Key.MoveEnd -> MaxDb
                        Key.Enter,
                        Key.NumPadEnter,
                        Key.Spacebar -> null
                        else -> return@onKeyEvent false
                    }
                onTouch()
                if (to == null) state.ring(band) else state.setBand(band, to)
                true
            }
            .focusable(interactionSource = interaction)
            .semantics(mergeDescendants = true) {
                contentDescription = text.bands[band]
                stateDescription = text.level(db)
                progressBarRangeInfo = ProgressBarRangeInfo(db.toFloat(), -MaxDb..MaxDb, steps = 23)
                setProgress { value ->
                    onTouch()
                    state.setBand(band, value)
                    true
                }
                onClick(label = text.ring) {
                    onTouch()
                    state.ring(band)
                    true
                }
            },
    )
}

@Composable
private fun LiveRegion(announcer: Announcer) {
    LaunchedEffect(announcer) {
        snapshotFlow { announcer.sayings }
            .collectLatest {
                if (it == 0) return@collectLatest
                // Emptied first, so that the same words are said again.
                announcer.said = ""
                delay(30)
                announcer.said = announcer.pending
            }
    }
    BasicText(
        announcer.said,
        Modifier.size(1.dp).testTag("announcement").semantics {
            liveRegion = LiveRegionMode.Polite
        },
        style = TextStyle(color = Color.Transparent),
    )
}
