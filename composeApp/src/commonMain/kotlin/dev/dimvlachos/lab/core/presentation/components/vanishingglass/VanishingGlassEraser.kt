package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.VanishingGlassColors
import dev.dimvlachos.lab.core.presentation.ui.VanishingGlassPhotoInk
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.vanishingglass_back_action
import dev.dimvlachos.lab.resources.vanishingglass_color_action
import dev.dimvlachos.lab.resources.vanishingglass_glass
import dev.dimvlachos.lab.resources.vanishingglass_gone
import dev.dimvlachos.lab.resources.vanishingglass_hint_circle
import dev.dimvlachos.lab.resources.vanishingglass_hint_miss
import dev.dimvlachos.lab.resources.vanishingglass_hint_more
import dev.dimvlachos.lab.resources.vanishingglass_hint_pour
import dev.dimvlachos.lab.resources.vanishingglass_hint_pull
import dev.dimvlachos.lab.resources.vanishingglass_hint_saved
import dev.dimvlachos.lab.resources.vanishingglass_hint_under
import dev.dimvlachos.lab.resources.vanishingglass_in_photo
import dev.dimvlachos.lab.resources.vanishingglass_oil
import dev.dimvlachos.lab.resources.vanishingglass_passerby
import dev.dimvlachos.lab.resources.vanishingglass_passerby_in_line
import dev.dimvlachos.lab.resources.vanishingglass_photo
import dev.dimvlachos.lab.resources.vanishingglass_pour_action
import dev.dimvlachos.lab.resources.vanishingglass_said_and
import dev.dimvlachos.lab.resources.vanishingglass_said_back
import dev.dimvlachos.lab.resources.vanishingglass_said_color
import dev.dimvlachos.lab.resources.vanishingglass_said_glass
import dev.dimvlachos.lab.resources.vanishingglass_said_miss
import dev.dimvlachos.lab.resources.vanishingglass_said_removed
import dev.dimvlachos.lab.resources.vanishingglass_said_saved
import dev.dimvlachos.lab.resources.vanishingglass_save
import dev.dimvlachos.lab.resources.vanishingglass_saved
import dev.dimvlachos.lab.resources.vanishingglass_title
import dev.dimvlachos.lab.resources.vanishingglass_trashcan
import dev.dimvlachos.lab.resources.vanishingglass_trashcan_in_line
import dev.dimvlachos.lab.resources.vanishingglass_turn_action
import dev.dimvlachos.lab.resources.vanishingglass_umbrella
import dev.dimvlachos.lab.resources.vanishingglass_umbrella_in_line
import dev.dimvlachos.lab.resources.vanishingglass_undo
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal val VanishingGlassSounds =
    setOf(
        Sound.VanishingGlassDrain,
        Sound.VanishingGlassColor,
        Sound.VanishingGlassSet,
        Sound.VanishingGlassGone,
        Sound.VanishingGlassFlow,
    )

@Composable
internal fun VanishingGlassEraser(
    state: VanishingGlassState,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = rememberSoundPlayer(VanishingGlassSounds),
    onTouch: () -> Unit = {},
    load: suspend () -> VanishingGlassImages = ::loadVanishingGlassImages,
) {
    val latestTouch = rememberUpdatedState(onTouch)
    val colors = if (LabTheme.isDark) VanishingGlassColors.Dark else VanishingGlassColors.Light
    val reduced = rememberReducedMotion()
    SideEffect { state.reducedMotion = reduced }

    Images(state, load)
    FrameLoop(state, sounds)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancelAll() }
    BackTakesTheGlass(state, latestTouch.value)

    val said = remember(state) { mutableStateOf("") }
    Events(state, sounds) { said.value = it }

    val type = editorType()
    BoxWithConstraints(modifier.background(colors.background)) {
        val wide = isWideStage(maxWidth, maxHeight)
        EditorLayout(
            wide,
            header = { Header(state, colors, type, latestTouch.value) },
            photoPlaced = { state.photoAt = it },
            photo = { Photo(state, reduced, latestTouch.value) },
            hint = {
                val hint by trailing(state, HintLag) { hint }
                Hint(hint, colors, type, reduced)
            },
            chips = { Chips(state, colors, type, latestTouch.value) },
            edges = { Edges(state, wide) },
        )
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                if (said.value.isNotEmpty()) contentDescription = said.value
            },
        )
    }
}

// How many frames each part follows the editor by. A gesture's first and last frames change several
// at once, and composing them all there costs a late frame on a slow phone.
private const val ChipLag = 1
private const val HintLag = 4
private const val HeaderLag = 5
private const val EdgesLag = 6
private const val BackLag = 7

@Composable
private fun <T> trailing(
    state: VanishingGlassState,
    frames: Int,
    value: VanishingGlassState.() -> T,
): State<T> {
    val shown =
        remember(state) { mutableStateOf(Snapshot.withoutReadObservation { state.value() }) }
    LaunchedEffect(shown) {
        snapshotFlow { state.value() }
            .collectLatest {
                repeat(frames) { withFrameNanos {} }
                shown.value = it
            }
    }
    return shown
}

@Composable
private fun Images(state: VanishingGlassState, load: suspend () -> VanishingGlassImages) {
    if (LocalInspectionMode.current) {
        // A preview draws one frame, so the pictures are read in it: reading does not suspend.
        remember(state) {
            CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
                if (state.images == null) state.show(readVanishingGlassImages())
            }
        }
    } else {
        LaunchedEffect(state) {
            if (state.images == null) state.show(load())
        }
    }
}

@Composable
private fun FrameLoop(state: VanishingGlassState, sounds: SoundPlayer) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle, sounds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            // The oil is heard only while it moves.
            var flow: SoundLoop? = null
            try {
                while (true) {
                    // At rest the loop sleeps, until a touch or a button wakes it.
                    if (state.settled) {
                        flow?.stop()
                        flow = null
                        val seen = state.wake
                        snapshotFlow { state.wake }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing; a stall can't blow the spring up.
                        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                        last = now
                        state.step(dt)
                    }
                    if (state.flow > 0f) {
                        val playing = flow ?: sounds.loop(Sound.VanishingGlassFlow, 0f)
                        playing.setVolume(state.flow)
                        flow = playing
                    } else {
                        flow?.stop()
                        flow = null
                    }
                }
            } finally {
                flow?.stop()
            }
        }
    }
}

@Composable
private fun BackTakesTheGlass(state: VanishingGlassState, onTouch: () -> Unit) {
    val latestTouch = rememberUpdatedState(onTouch)
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    val takesBack by trailing(state, BackLag) { takesBack }
    NavigationBackHandler(
        state = back,
        isBackEnabled = takesBack,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = {
            latestTouch.value()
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
                latestTouch.value()
                state.backProgressed(it)
            }
    }
}

@Composable
private fun Events(state: VanishingGlassState, sounds: SoundPlayer, say: (String) -> Unit) {
    val names =
        listOf(
            stringResource(Res.string.vanishingglass_passerby_in_line),
            stringResource(Res.string.vanishingglass_umbrella_in_line),
            stringResource(Res.string.vanishingglass_trashcan_in_line),
        )
    // The patterns are filled in as things happen, so they are read with their places kept.
    val glass = stringResource(Res.string.vanishingglass_said_glass, "%s")
    val color = stringResource(Res.string.vanishingglass_said_color, "%s")
    val removed = stringResource(Res.string.vanishingglass_said_removed, "%s")
    val and = stringResource(Res.string.vanishingglass_said_and, "%a", "%b")
    val miss = stringResource(Res.string.vanishingglass_said_miss)
    val saved = stringResource(Res.string.vanishingglass_said_saved)
    val restored = stringResource(Res.string.vanishingglass_said_back, "%s")
    fun list(things: List<GlassObject>) =
        things
            .map { names[it.ordinal] }
            .reduce { list, next -> and.replace("%a", list).replace("%b", next) }
    val words =
        rememberUpdatedState<(GlassEvent) -> String> { event ->
            when (event) {
                is GlassEvent.Drained -> glass.replace("%s", names[event.thing.ordinal])
                is GlassEvent.Coloured -> color.replace("%s", names[event.thing.ordinal])
                is GlassEvent.Landed -> removed.replace("%s", list(event.things))
                is GlassEvent.Restored -> restored.replace("%s", list(event.things))
                GlassEvent.Missed -> miss
                GlassEvent.Saved -> saved
            }
        }
    val latestSay = rememberUpdatedState(say)
    DisposableEffect(state, sounds) {
        state.onEvent = { event ->
            event.sound()?.let { sounds.play(it) }
            latestSay.value(words.value(event))
        }
        onDispose { state.onEvent = null }
    }
}

private fun GlassEvent.sound(): Sound? =
    when (this) {
        is GlassEvent.Drained -> Sound.VanishingGlassDrain
        is GlassEvent.Coloured -> Sound.VanishingGlassColor
        is GlassEvent.Landed -> Sound.VanishingGlassGone
        GlassEvent.Saved -> Sound.VanishingGlassSet
        is GlassEvent.Restored,
        GlassEvent.Missed -> null
    }

private class EditorType(
    val title: TextStyle,
    val save: TextStyle,
    val hint: TextStyle,
    val name: TextStyle,
    val state: TextStyle,
)

@Composable
private fun editorType(): EditorType {
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    return remember(medium, bold) {
        val family = FontFamily(medium, bold)
        fun style(size: Float, line: Float, weight: FontWeight) =
            TextStyle(
                fontFamily = family,
                fontSize = size.sp,
                lineHeight = line.sp,
                fontWeight = weight,
            )
        EditorType(
            title = style(19f, 24f, FontWeight.Bold),
            save = style(14f, 18f, FontWeight.Bold),
            hint = style(14.5f, 18f, FontWeight.Medium),
            name = style(13f, 16f, FontWeight.Bold),
            state = style(12f, 16f, FontWeight.Medium),
        )
    }
}

private enum class Slot {
    Photo,
    Edges,
    Header,
    Hint,
    Chips,
}

// The header, the photo at three to four, the hint and the three buttons, one under the other; on a
// wide stage the photo takes the left at full height and the rest is a column beside it.
@Composable
private fun EditorLayout(
    wide: Boolean,
    header: @Composable () -> Unit,
    photoPlaced: (Offset) -> Unit,
    photo: @Composable () -> Unit,
    hint: @Composable () -> Unit,
    chips: @Composable () -> Unit,
    edges: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(Modifier.layoutId(Slot.Photo), propagateMinConstraints = true) { photo() }
            Box(Modifier.layoutId(Slot.Edges)) { edges() }
            Box(Modifier.layoutId(Slot.Header), propagateMinConstraints = true) { header() }
            Box(Modifier.layoutId(Slot.Hint), propagateMinConstraints = true) { hint() }
            Box(Modifier.layoutId(Slot.Chips), propagateMinConstraints = true) { chips() }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val side = 10.dp.roundToPx()
        val margin = PhotoTouchMargin.roundToPx()
        fun measure(slot: Slot, constraints: Constraints) =
            measurables.first { it.layoutId == slot }.measure(constraints)

        val tall = if (wide) max(0, height - 2 * side) else 0
        val beside = if (wide) min(tall * 3 / 4, width / 2) else 0
        val columnX = if (wide) side + beside else 0
        val columnWidth = width - columnX

        val top = measure(Slot.Header, Constraints.fixedWidth(columnWidth))
        val line =
            measure(Slot.Hint, Constraints.fixedWidth(max(0, columnWidth - 28.dp.roundToPx())))
        val row = measure(Slot.Chips, Constraints.fixedWidth(max(0, columnWidth - 2 * side)))

        val photoWidth: Int
        val photoHeight: Int
        val photoX: Int
        val photoY: Int
        val hintY: Int
        val chipsY: Int
        if (wide) {
            photoWidth = beside
            photoHeight = beside * 4 / 3
            photoX = side
            photoY = (height - photoHeight) / 2
            val below = line.height + side + row.height
            hintY = top.height + max(0, (height - top.height - below) / 2)
            chipsY = hintY + line.height + side
        } else {
            val under = 2.dp.roundToPx()
            val free = height - top.height - under - line.height - row.height - 46.dp.roundToPx()
            photoHeight = min(max(0, free), (width - 2 * side) * 4 / 3)
            photoWidth = photoHeight * 3 / 4
            photoX = (width - photoWidth) / 2
            photoY = top.height + under + min(26.dp.roundToPx(), max(0, free - photoHeight) / 2)
            val rest = height - 26.dp.roundToPx() - photoY - photoHeight
            val gap = max(side, (rest - line.height - row.height) / 3)
            hintY = photoY + photoHeight + gap
            chipsY = hintY + line.height + gap
        }

        val picture =
            measure(
                Slot.Photo,
                Constraints.fixed(photoWidth + 2 * margin, photoHeight + 2 * margin),
            )
        val edge = measure(Slot.Edges, Constraints.fixed(width, photoHeight))

        photoPlaced(Offset(photoX.toDp().value, photoY.toDp().value))
        layout(width, height) {
            picture.place(photoX - margin, photoY - margin)
            edge.place(0, photoY)
            top.place(columnX, 0)
            line.place(columnX + 14.dp.roundToPx(), hintY)
            row.place(columnX + side, chipsY)
        }
    }
}

// How far outside the photo a finger still reaches it.
private val PhotoTouchMargin = 14.dp

@Composable
private fun Header(
    state: VanishingGlassState,
    colors: VanishingGlassColors,
    type: EditorType,
    onTouch: () -> Unit,
) {
    val buttons by trailing(state, HeaderLag) { Triple(canUndo, canSave, isSaved) }
    val (canUndo, canSave, isSaved) = buttons
    Row(
        Modifier.heightIn(min = 48.dp).padding(start = 18.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(Res.string.vanishingglass_title),
            Modifier.weight(1f).semantics { heading() },
            style = type.title.copy(color = colors.ink),
        )
        val undo = stringResource(Res.string.vanishingglass_undo)
        Box(
            Modifier.testTag("vg-undo")
                .size(46.dp)
                .clip(CircleShape)
                .clickable(enabled = canUndo, role = Role.Button) {
                    onTouch()
                    state.undo()
                }
                .semantics { contentDescription = undo },
            contentAlignment = Alignment.Center,
        ) {
            UndoIcon(colors.ink.copy(alpha = if (canUndo) 1f else .32f))
        }
        Box(
            Modifier.testTag("vg-save").defaultMinSize(minHeight = 46.dp).clickable(
                enabled = canSave,
                role = Role.Button,
            ) {
                onTouch()
                state.save()
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.clip(CircleShape)
                    .background(if (canSave) colors.button else colors.chip)
                    .defaultMinSize(minWidth = 70.dp)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    stringResource(
                        if (isSaved) Res.string.vanishingglass_saved
                        else Res.string.vanishingglass_save,
                    ),
                    style =
                        type.save.copy(
                            color = if (canSave) colors.buttonInk else colors.muted,
                        ),
                )
            }
        }
    }
}

@Composable
private fun UndoIcon(color: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(23.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            val arrow =
                Path().apply {
                    moveTo(8f, 5f)
                    lineTo(4f, 9f)
                    lineTo(8f, 13f)
                    moveTo(4f, 9f)
                    lineTo(14f, 9f)
                    arcTo(Rect(8.5f, 9f, 19.5f, 20f), -90f, 180f, false)
                    lineTo(10f, 20f)
                }
            drawPath(
                arrow,
                color,
                style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

@Composable
private fun Photo(state: VanishingGlassState, reduced: Boolean, onTouch: () -> Unit) {
    val latestTouch = rememberUpdatedState(onTouch)
    val description = stringResource(Res.string.vanishingglass_photo)
    val images = state.images
    val painter = remember(images) { images?.let { VanishingGlassPainter(it) } }
    val shown by
        animateFloatAsState(
            if (images != null) 1f else 0f,
            if (reduced) snap() else tween(500, easing = EaseInOut),
        )
    val density = LocalDensity.current
    Box(Modifier.pointerInput(state) { touches(state) { latestTouch.value() } }) {
        Box(
            Modifier.fillMaxSize().padding(PhotoTouchMargin).onSizeChanged {
                with(density) { state.size(it.width.toDp().value, it.height.toDp().value) }
            },
        ) {
            Box(
                Modifier.testTag("vg-photo")
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(VanishingGlassPhotoInk.Placeholder)
                    .semantics { contentDescription = description },
            ) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
                    state.frame
                    painter?.draw(this, state)
                }
                Ink(state)
            }
            Grip(state, latestTouch.value)
        }
    }
}

// The finger's circle, and the oil's drag.
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.touches(
    state: VanishingGlassState,
    onTouch: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val pointer = down.id.value
        fun x(at: Offset) = at.x / density - PhotoTouchMargin.value
        fun y(at: Offset) = at.y / density - PhotoTouchMargin.value
        // Told first: a tour's finger lets go, and this one can take its place.
        onTouch()
        if (!state.down(x(down.position), y(down.position), pointer, down.uptimeMillis)) {
            return@awaitEachGesture
        }
        down.consume()
        var lifted = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                // A second finger, or a gesture that takes the first one, ends it.
                if (event.changes.any { it.id != down.id && it.pressed }) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.changedToUpIgnoreConsumed()) {
                    state.up(x(change.position), y(change.position), pointer, change.uptimeMillis)
                    lifted = true
                    break
                }
                if (change.isConsumed) break
                state.move(x(change.position), y(change.position), pointer, change.uptimeMillis)
                change.consume()
            }
        } finally {
            if (!lifted) state.cancel(pointer)
        }
    }
}

// The line round what is being circled, and the line turning into the outline it found.
@Composable
private fun Ink(state: VanishingGlassState) {
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        state.frame
        state.ink
        val loop = state.loop
        val morph = state.morph
        var alpha = 1f
        path.rewind()
        if (loop.isNotEmpty()) {
            path.softly(loop, size)
        } else if (morph != null) {
            val t = morph.progress.coerceIn(0f, 1f)
            val eased = if (morph.miss) smoothstep(0f, 1f, t) else EaseInOut.transform(t)
            for (i in 0 until morph.from.size / 2) {
                val u = morph.from[2 * i] + (morph.to[2 * i] - morph.from[2 * i]) * eased
                val v =
                    morph.from[2 * i + 1] + (morph.to[2 * i + 1] - morph.from[2 * i + 1]) * eased
                if (i == 0) path.moveTo(u * size.width, v * size.height)
                else path.lineTo(u * size.width, v * size.height)
            }
            path.close()
            alpha = 1f - smoothstep(if (morph.miss) 0f else .55f, 1f, t)
        } else {
            return@Canvas
        }
        ink(path, VanishingGlassPhotoInk.Under.copy(alpha = .35f * alpha), 6.5f)
        ink(path, VanishingGlassPhotoInk.Line.copy(alpha = alpha), 3.2f)
    }
}

private fun DrawScope.ink(path: Path, color: androidx.compose.ui.graphics.Color, width: Float) =
    drawPath(
        path,
        color,
        style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

// Rounds a finger's few samples into one soft line.
private fun Path.softly(points: List<Float>, size: Size) {
    val count = points.size / 2
    fun x(i: Int) = points[2 * i] * size.width
    fun y(i: Int) = points[2 * i + 1] * size.height
    moveTo(x(0), y(0))
    for (i in 1 until count - 1) {
        quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
    }
    if (count > 1) lineTo(x(count - 1), y(count - 1))
}

// Rides on the oil's surface: a slider for a screen reader and the keys, and a mark for the finger,
// whose touches are the photo's.
@Composable
private fun Grip(state: VanishingGlassState, onTouch: () -> Unit) {
    val shown by
        remember(state) {
            derivedStateOf {
                state.frame
                state.gripShown > .02f
            }
        }
    if (!shown) return
    val label = stringResource(Res.string.vanishingglass_oil)
    val pour = stringResource(Res.string.vanishingglass_pour_action)
    fun move(to: Float) {
        onTouch()
        state.setGoal(to)
    }
    fun pour(full: Boolean) {
        onTouch()
        state.pour(full)
    }
    Box(
        Modifier.offset {
                state.frame
                val height = state.photoHeight.dp.toPx()
                val at = (1 - state.level) * height
                val edge = 22.dp.toPx()
                IntOffset(
                    4.dp.roundToPx(),
                    (at.coerceIn(edge, max(edge, height - edge)) - 24.dp.toPx()).roundToInt(),
                )
            }
            .size(96.dp, 48.dp)
            .testTag("vg-grip")
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionUp,
                    Key.DirectionRight -> move(state.target + .06f)
                    Key.DirectionDown,
                    Key.DirectionLeft -> move(state.target - .06f)
                    Key.PageUp -> move(state.target + .2f)
                    Key.PageDown -> move(state.target - .2f)
                    Key.MoveHome -> pour(false)
                    Key.MoveEnd -> pour(true)
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .semantics {
                contentDescription = label
                progressBarRangeInfo =
                    ProgressBarRangeInfo(state.target.coerceIn(OilRest, 1f), OilRest..1f, 14)
                setProgress {
                    move(it)
                    true
                }
                onClick(pour) {
                    pour(state.target != 1f)
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer {
                    state.frame
                    scaleX = state.gripShown
                    scaleY = state.gripShown
                }
                .size(44.dp, 23.dp)
                .shadow(3.dp, CircleShape, spotColor = VanishingGlassPhotoInk.GripShadow)
                .background(VanishingGlassPhotoInk.Grip, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(18.dp)) {
                scale(size.width / 18f, pivot = Offset.Zero) {
                    val marks =
                        Path().apply {
                            moveTo(5.5f, 7f)
                            lineTo(9f, 3.5f)
                            lineTo(12.5f, 7f)
                            moveTo(5.5f, 11f)
                            lineTo(9f, 14.5f)
                            lineTo(12.5f, 11f)
                        }
                    drawPath(
                        marks,
                        VanishingGlassPhotoInk.GripMark,
                        style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

@Composable
private fun Hint(
    hint: GlassHint,
    colors: VanishingGlassColors,
    type: EditorType,
    reduced: Boolean,
) {
    val style = type.hint.copy(color = colors.ink, textAlign = TextAlign.Center)
    Box(contentAlignment = Alignment.Center) {
        Room { GlassHint.entries.forEach { BasicText(words(it), Modifier.fillMaxWidth(), style) } }
        AnimatedContent(
            hint,
            Modifier.testTag("vg-hint").heightIn(min = 24.dp),
            transitionSpec = {
                if (reduced) EnterTransition.None togetherWith ExitTransition.None
                else
                    slideInVertically(tween(420, easing = EaseInOut)) { it } togetherWith
                        slideOutVertically(tween(420, easing = EaseInOut)) { -it }
            },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(words(it), Modifier.fillMaxWidth(), style)
        }
    }
}

@Composable
private fun words(hint: GlassHint): String =
    stringResource(
        when (hint) {
            GlassHint.Circle -> Res.string.vanishingglass_hint_circle
            GlassHint.CircleMore -> Res.string.vanishingglass_hint_more
            GlassHint.Pour -> Res.string.vanishingglass_hint_pour
            GlassHint.Under -> Res.string.vanishingglass_hint_under
            GlassHint.PullDown -> Res.string.vanishingglass_hint_pull
            GlassHint.Miss -> Res.string.vanishingglass_hint_miss
            GlassHint.Saved -> Res.string.vanishingglass_hint_saved
        },
    )

// Laid out and never seen: it holds the room for the longest wording, so that new words resize
// neither the photo nor a chip under a finger.
@Composable
private fun Room(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.alpha(0f).clearAndSetSemantics {}, content = content)
}

@Composable
private fun Chips(
    state: VanishingGlassState,
    colors: VanishingGlassColors,
    type: EditorType,
    onTouch: () -> Unit,
) {
    val names =
        listOf(
            Res.string.vanishingglass_passerby,
            Res.string.vanishingglass_umbrella,
            Res.string.vanishingglass_trashcan,
        )
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        GlassObject.entries.forEach { thing ->
            val i = thing.ordinal
            Chip(
                state,
                i,
                stringResource(names[i]),
                colors,
                type,
                onTouch,
                Modifier.weight(ChipWeights[i]).fillMaxHeight(),
            )
        }
    }
}

// The longer names get a little more room.
private val ChipWeights = floatArrayOf(1.08f, 1f, 1.03f)

@Composable
private fun Chip(
    state: VanishingGlassState,
    i: Int,
    name: String,
    colors: VanishingGlassColors,
    type: EditorType,
    onTouch: () -> Unit,
    modifier: Modifier,
) {
    val stage by trailing(state, ChipLag + i) { stage(i) }
    val turn = stringResource(Res.string.vanishingglass_turn_action)
    val pour = stringResource(Res.string.vanishingglass_pour_action)
    val color = stringResource(Res.string.vanishingglass_color_action)
    val bring = stringResource(Res.string.vanishingglass_back_action)
    fun act(action: () -> Unit): Boolean {
        onTouch()
        action()
        return true
    }
    val shape = RoundedCornerShape(14.dp)
    FlowRow(
        modifier
            .testTag("vg-chip-$i")
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(colors.chip)
            .border(1.dp, colors.chipLine, shape)
            .clickable(
                enabled = state.ready,
                onClickLabel =
                    when (stage) {
                        GlassStage.InPhoto -> turn
                        GlassStage.Glass -> pour
                        GlassStage.Gone -> bring
                    },
                role = Role.Button,
            ) {
                act { state.toggle(i) }
            }
            .semantics {
                customActions =
                    when (stage) {
                        GlassStage.InPhoto ->
                            listOf(CustomAccessibilityAction(turn) { act { state.turnToGlass(i) } })
                        GlassStage.Glass ->
                            listOf(
                                CustomAccessibilityAction(pour) { act { state.pour(true) } },
                                CustomAccessibilityAction(color) { act { state.colourBack(i) } },
                            )
                        GlassStage.Gone -> emptyList()
                    }
            }
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(state, i)
        Column {
            BasicText(name, style = type.name.copy(color = colors.ink))
            StageLine(stage, colors, type)
        }
    }
}

// Every wording is laid out from the start and only its layer's alpha changes: three chips measured
// again in one frame are a late frame on a slow phone.
@Composable
private fun StageLine(
    stage: GlassStage,
    colors: VanishingGlassColors,
    type: EditorType,
) {
    Box {
        GlassStage.entries.forEach {
            val shown = it == stage
            BasicText(
                words(it),
                Modifier.graphicsLayer { alpha = if (shown) 1f else 0f }
                    .then(if (shown) Modifier else Modifier.clearAndSetSemantics {}),
                style =
                    if (it == GlassStage.InPhoto) type.state.copy(color = colors.muted)
                    else type.state.copy(color = colors.gold, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun words(stage: GlassStage): String =
    stringResource(
        when (stage) {
            GlassStage.InPhoto -> Res.string.vanishingglass_in_photo
            GlassStage.Glass -> Res.string.vanishingglass_glass
            GlassStage.Gone -> Res.string.vanishingglass_gone
        },
    )

// The object as it is in the photo, with a little room round it.
@Composable
private fun Thumbnail(state: VanishingGlassState, i: Int) {
    val images = state.images
    Canvas(
        Modifier.size(34.dp, 46.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(VanishingGlassPhotoInk.Placeholder),
    ) {
        if (images == null) return@Canvas
        val box = images.shapes[i].box
        val tall =
            max(box.height * PhotoHeight * 1.16f, box.width * PhotoWidth * 1.1f * 138f / 102f)
        val across = tall * 102f / 138f
        val left = (box.center.x * PhotoWidth - across / 2).coerceIn(0f, PhotoWidth - across)
        val top = (box.center.y * PhotoHeight - tall / 2).coerceIn(0f, PhotoHeight - tall)
        drawImage(
            images.photo,
            srcOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            srcSize = IntSize(across.toInt(), tall.toInt()),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.High,
        )
    }
}

internal const val LeftEdge = false
internal const val RightEdge = true

// The part of the photo's height, 0 to 1, beside an edge where a circle can start around an object
// still in the photo; null when there is none.
internal fun edgeSpan(
    shapes: List<ObjectShape>,
    right: Boolean,
    inPhoto: (GlassObject) -> Boolean,
): Pair<Float, Float>? {
    val reached =
        if (right) listOf(GlassObject.PasserBy)
        else listOf(GlassObject.Umbrella, GlassObject.TrashCan)
    val boxes = reached.filter(inPhoto).map { shapes[it.ordinal].box }
    if (boxes.isEmpty()) return null
    return boxes.minOf { it.top } - .035f to boxes.maxOf { it.bottom } + .035f
}

// Keeps the system's back swipe off the strips of the screen's edges where a circle starts.
@Composable
private fun Edges(state: VanishingGlassState, wide: Boolean) {
    val circled by
        trailing(state, EdgesLag) {
            GlassObject.entries.filter { stage(it.ordinal) != GlassStage.InPhoto }
        }
    val images = state.images ?: return
    val inPhoto = { thing: GlassObject -> thing !in circled }
    // On a wide stage the photo's right side is nowhere near the screen's.
    val spans =
        listOfNotNull(
            edgeSpan(images.shapes, LeftEdge, inPhoto)?.let { it to LeftEdge },
            if (wide) null
            else edgeSpan(images.shapes, RightEdge, inPhoto)?.let { it to RightEdge },
        )
    Layout(
        content = {
            spans.forEach { Box(Modifier.keepSystemGesturesOff()) }
        },
    ) { measurables, constraints ->
        val height = constraints.maxHeight
        // Android honours no more than this on one edge, taken from the foot: the can first.
        val most = 200.dp.roundToPx()
        val boxes = measurables.mapIndexed { i, measurable ->
            val (span, _) = spans[i]
            val bottom = (span.second * height).roundToInt()
            val top = max((span.first * height).roundToInt(), bottom - most)
            top to measurable.measure(Constraints.fixed(48.dp.roundToPx(), max(0, bottom - top)))
        }
        layout(constraints.maxWidth, height) {
            boxes.forEachIndexed { i, (top, box) ->
                val x = if (spans[i].second == RightEdge) constraints.maxWidth - box.width else 0
                box.place(x, top)
            }
        }
    }
}

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassRestPreview() = VanishingGlassPreview(dark = false)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassDrainingPreview() =
    VanishingGlassPreview(dark = false, listOf(.5f, 0f, 0f), level = .03f)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassGlassPreview() =
    VanishingGlassPreview(dark = true, listOf(1f, 0f, 0f), level = OilRest)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassHalfPreview() =
    VanishingGlassPreview(dark = true, listOf(1f, 0f, 0f), level = .48f)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassGonePreview() =
    VanishingGlassPreview(dark = false, listOf(1f, 0f, 0f), level = 1f)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassAllPreview() =
    VanishingGlassPreview(dark = false, listOf(1f, 1f, 1f), level = OilRest)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassAllHalfPreview() =
    VanishingGlassPreview(dark = true, listOf(1f, 1f, 1f), level = .42f)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun VanishingGlassWidePreview() =
    VanishingGlassPreview(dark = false, listOf(1f, 0f, 0f), level = .48f)

// A preview is one frame, so each of these is posed before it.
@Composable
private fun VanishingGlassPreview(
    dark: Boolean,
    colours: List<Float> = listOf(0f, 0f, 0f),
    level: Float = OilOff,
) {
    val state = remember { VanishingGlassState().apply { pose(colours, level) } }
    // The host that renders previews has no SoundPool.
    LabTheme(darkTheme = dark) { VanishingGlassEraser(state, sounds = SilentSoundPlayer) }
}
