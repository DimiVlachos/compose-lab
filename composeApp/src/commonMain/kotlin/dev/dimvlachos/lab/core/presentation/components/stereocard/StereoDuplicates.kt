package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.TiltTracker
import dev.dimvlachos.lab.core.platform.TurnRates
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.StereoCardColors
import dev.dimvlachos.lab.core.presentation.ui.StereoCardInks
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.gelasio_bold
import dev.dimvlachos.lab.resources.stereocard_albums
import dev.dimvlachos.lab.resources.stereocard_apart
import dev.dimvlachos.lab.resources.stereocard_avatar
import dev.dimvlachos.lab.resources.stereocard_clear
import dev.dimvlachos.lab.resources.stereocard_keep
import dev.dimvlachos.lab.resources.stereocard_keep_label
import dev.dimvlachos.lab.resources.stereocard_library
import dev.dimvlachos.lab.resources.stereocard_maker
import dev.dimvlachos.lab.resources.stereocard_merge
import dev.dimvlachos.lab.resources.stereocard_one
import dev.dimvlachos.lab.resources.stereocard_pairs
import dev.dimvlachos.lab.resources.stereocard_row_compare
import dev.dimvlachos.lab.resources.stereocard_row_date
import dev.dimvlachos.lab.resources.stereocard_row_freed
import dev.dimvlachos.lab.resources.stereocard_row_merged
import dev.dimvlachos.lab.resources.stereocard_said_apart
import dev.dimvlachos.lab.resources.stereocard_said_kept
import dev.dimvlachos.lab.resources.stereocard_said_locked
import dev.dimvlachos.lab.resources.stereocard_said_opened
import dev.dimvlachos.lab.resources.stereocard_tidy
import dev.dimvlachos.lab.resources.stereocard_title
import dev.dimvlachos.lab.resources.stereocard_two
import dev.dimvlachos.lab.resources.stereocard_views
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal data class StereoPhotoText(val name: String, val date: String, val caption: String)

internal class StereoPlaces {
    var stage = Size.Zero
    var card = Rect.Zero
    var button = Rect.Zero
    var pull = Rect.Zero

    var ready = false

    var tilting = false

    var origin = Offset.Zero
    var density = 1f

    fun of(at: LayoutCoordinates): Rect {
        val corner = (at.positionInRoot() - origin) / density
        return Rect(corner, Size(at.size.width / density, at.size.height / density))
    }
}

private const val CardTopHit = 6f
private const val ExclusionBand = 200f
private const val ButtonH = 44f
private const val ButtonHitPad = 2f
private const val ButtonShare = .38f
private const val ButtonGap = 8f
private const val RowTextX = 128f
private const val PillW = 80f
private const val PillBoxW = 96f
private const val PillBoxH = 48f
private const val CaptionSize = 9f
private const val CaptionSpacing = 1.1f
private const val MaxLetteringDensity = 3.4f

private val ButtonShape = RoundedCornerShape(13.dp)

private val StereoCardSounds =
    setOf(Sound.StereoSlide, Sound.StereoGrab, Sound.StereoLock, Sound.StereoKeep)

private fun feedback(event: StereoCardEvent, sounds: SoundPlayer, haptics: HapticFeedback) {
    when (event) {
        StereoCardEvent.Grabbed -> {
            sounds.play(Sound.StereoGrab)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        is StereoCardEvent.Locked -> {
            sounds.play(Sound.StereoLock)
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        is StereoCardEvent.Kept -> sounds.play(Sound.StereoKeep)
        is StereoCardEvent.Opened,
        is StereoCardEvent.Apart,
        StereoCardEvent.Slid -> sounds.play(Sound.StereoSlide)
    }
}

private fun megabytes(tenths: Int) = "${tenths / 10}.${tenths % 10}"

@Composable
internal fun StereoDuplicates(
    state: StereoCardState,
    photos: List<StereoPhotoText>,
    colors: StereoCardColors,
    modifier: Modifier = Modifier,
    places: StereoPlaces = remember { StereoPlaces() },
    tiltEnabled: Boolean = true,
    onTouch: () -> Unit = {},
) {
    val touched by rememberUpdatedState(onTouch)
    val reduced = rememberReducedMotion()
    SideEffect { state.reducedMotion = reduced }
    val serif = FontFamily(Font(Res.font.gelasio_bold, FontWeight.SemiBold))
    val scenes = remember(state) { state.photos.map { it.scene } }
    val art =
        rememberStereoArt(
            scenes,
            state.geometry,
            colors,
            serif,
            stringResource(Res.string.stereocard_maker),
            stringResource(Res.string.stereocard_views),
        )
    val density = LocalDensity.current.density
    val resolution = min(density, MaxLetteringDensity)
    val measurer = rememberTextMeasurer()
    val captions =
        remember(measurer, serif, photos, resolution) {
            photos.map {
                measureStereoLettering(
                    measurer,
                    serif,
                    it.caption,
                    CaptionSize,
                    CaptionSpacing,
                    resolution,
                )
            }
        }
    val sounds = rememberSoundPlayer(StereoCardSounds)
    val haptics = LocalHapticFeedback.current
    val said = announcements(state, photos) { feedback(it, sounds, haptics) }

    FrameLoop(state)
    Tilt(state, places, tiltEnabled && !reduced)

    val ready by
        remember(state, art) {
            derivedStateOf {
                val open = state.openIndex
                art.sprites != null &&
                    art.card != null &&
                    (open < 0 || art.pair(state.photos[open].scene) != null)
            }
        }
    // Read here, not inside the effect, so the screen composes again when the bake lands.
    val baked = ready
    SideEffect {
        places.ready = baked
        places.density = density
    }

    BoxWithConstraints(
        modifier
            .background(colors.background)
            .onGloballyPositioned { places.origin = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToDownIgnoreConsumed() }) touched()
                    }
                }
            },
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        SideEffect {
            state.layout(width, height)
            places.stage = Size(width, height)
        }
        val g = state.geometry ?: return@BoxWithConstraints
        Column(Modifier.fillMaxSize()) {
            val scroll = rememberScrollState()
            // A page that fits takes no drag, so a slide that starts upward is still the card's.
            val scrolls by remember(scroll) { derivedStateOf { scroll.maxValue > 0 } }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll, enabled = scrolls),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.width(g.column.dp)) {
                    Header(state, g, colors)
                    state.items.indices.forEach { i ->
                        key(i) {
                            Item(
                                state,
                                i,
                                g,
                                photos[i],
                                art,
                                captions[i],
                                resolution,
                                colors,
                                places,
                                onTouch,
                            )
                            Spacer(Modifier.height(g.gap.dp))
                        }
                    }
                }
            }
            if (g.roomy) TabBar(colors, g)
        }
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = said
            },
        )
    }
}

@Composable
private fun announcements(
    state: StereoCardState,
    photos: List<StereoPhotoText>,
    heard: (StereoCardEvent) -> Unit,
): String {
    var said by remember { mutableStateOf("") }
    val opened = photos.map { stringResource(Res.string.stereocard_said_opened, it.name) }
    val kept = photos.mapIndexed { i, photo ->
        stringResource(
            Res.string.stereocard_said_kept,
            photo.name,
            megabytes(state.photos[i].sizeTenths),
        )
    }
    val locked = stringResource(Res.string.stereocard_said_locked)
    val apart = stringResource(Res.string.stereocard_said_apart)
    val latest by
        rememberUpdatedState<(StereoCardEvent) -> Unit> { event ->
            heard(event)
            said =
                when (event) {
                    is StereoCardEvent.Opened -> opened[event.index]
                    is StereoCardEvent.Kept -> kept[event.index]
                    is StereoCardEvent.Apart -> apart
                    is StereoCardEvent.Locked ->
                        if (event.index == state.openIndex) locked else said
                    StereoCardEvent.Grabbed,
                    StereoCardEvent.Slid -> said
                }
        }
    DisposableEffect(state) {
        state.onEvent = { latest(it) }
        onDispose { state.onEvent = null }
    }
    return said
}

@Composable
private fun FrameLoop(state: StereoCardState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (state.settled) {
                    val seen = state.frame
                    snapshotFlow { state.frame }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    state.step(dt)
                }
            }
        }
    }
}

// The sensor runs only while there is depth to turn.
@Composable
private fun Tilt(state: StereoCardState, places: StereoPlaces, enabled: Boolean) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val locked by remember(state) { derivedStateOf { state.openLocked } }
    val on = enabled && locked && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val tracker = remember(on) { TiltTracker() }
    SideEffect { places.tilting = on }
    TurnRates(on) { rate, seconds -> tracker.turned(rate, seconds)?.let(state::tiltTo) }
    LaunchedEffect(state, on) { if (!on) state.tiltTo(0f) }
}

@Composable
private fun Header(state: StereoCardState, g: StereoGeometry, colors: StereoCardColors) {
    val pairs by remember(state) { derivedStateOf { state.items.count { !it.kept } } }
    val freed by remember(state) { derivedStateOf { state.shownFreed.roundToInt() } }
    Box(Modifier.fillMaxWidth().heightIn(min = g.top.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 56.dp)) {
            BasicText(
                stringResource(Res.string.stereocard_title),
                Modifier.paddingFromBaseline(top = (g.top - 30).dp),
                style =
                    TextStyle(color = colors.ink, fontSize = 25.sp, fontWeight = FontWeight(720)),
            )
            BasicText(
                if (pairs > 0) {
                    pluralStringResource(
                        Res.plurals.stereocard_pairs,
                        pairs,
                        pairs,
                        megabytes((state.total - freed).coerceAtLeast(0)),
                    )
                } else {
                    stringResource(Res.string.stereocard_clear, megabytes(freed))
                },
                Modifier.paddingFromBaseline(top = 18.dp),
                style = TextStyle(color = colors.muted, fontSize = 13.sp),
            )
        }
        Box(
            Modifier.align(Alignment.TopEnd)
                .padding(end = 17.dp, top = (g.top - 51).dp)
                .size(30.dp)
                .background(colors.avatar, CircleShape)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                stringResource(Res.string.stereocard_avatar),
                style =
                    TextStyle(
                        color = StereoCardInks.AvatarInk,
                        fontSize = with(LocalDensity.current) { 12.dp.toSp() },
                        fontWeight = FontWeight(650),
                    ),
            )
        }
    }
}

private enum class Part {
    Card,
    Text,
    Chevron,
    Pill,
    Divider,
    RowTap,
    Touch,
    Primary,
    Secondary,
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Item(
    state: StereoCardState,
    i: Int,
    g: StereoGeometry,
    photo: StereoPhotoText,
    art: StereoArt,
    caption: TextLayoutResult,
    resolution: Float,
    colors: StereoCardColors,
    places: StereoPlaces,
    onTouch: () -> Unit,
) {
    val item = state.items[i]
    val last = i == state.items.lastIndex
    val isOpen by remember(state, i) { derivedStateOf { state.openIndex == i } }
    val tappable by
        remember(state, i) {
            derivedStateOf { state.openIndex != i && item.open < .4f && !item.kept }
        }
    val pill by remember(item) { derivedStateOf { item.kp > .01f } }
    val actions by remember(item) { derivedStateOf { item.open > .02f } }
    val live by remember(state, i) { derivedStateOf { state.openIndex == i && item.open > .5f } }
    val merged by remember(state, i) { derivedStateOf { state.openIndex == i && state.merged } }
    val parted by remember(item) { derivedStateOf { item.d > .2f } }
    val requester = remember { BringIntoViewRequester() }
    // Written in measure and read in draw of the same frame, so it needs no state.
    val rowHeight = remember { floatArrayOf(StereoGeometry.Row) }
    if (isOpen) {
        LaunchedEffect(g) {
            snapshotFlow { item.open }.first { it == 1f }
            requester.bringIntoView()
        }
    }
    val apart = stringResource(Res.string.stereocard_apart)
    val merge = stringResource(Res.string.stereocard_merge)
    val size = megabytes(item.photo.sizeTenths)
    val keep = stringResource(Res.string.stereocard_keep, size)

    Layout(
        content = {
            Card(i, state, g, art, caption, resolution, colors, rowHeight)
            RowText(item, photo, colors)
            Chevron(item, colors)
            if (pill) {
                val description = stringResource(Res.string.stereocard_row_merged, photo.name)
                Pill(item, apart, description, colors, places) {
                    onTouch()
                    state.pullApart(i)
                }
            }
            if (!last) {
                Box(
                    Modifier.layoutId(Part.Divider)
                        .graphicsLayer { alpha = 1 - smooth(0f, .5f, item.open) }
                        .background(colors.line),
                )
            }
            if (tappable) {
                val description = stringResource(Res.string.stereocard_row_compare, photo.name)
                Box(
                    Modifier.layoutId(Part.RowTap)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                        ) {
                            onTouch()
                            state.open(i)
                        }
                        .semantics { contentDescription = description },
                )
            }
            if (isOpen) CardTouch(state, item, g, photo, art, places)
            if (actions) {
                val keepDescription = stringResource(Res.string.stereocard_keep_label, size)
                CardButton(
                    description = if (merged) keepDescription else merge,
                    fill = colors.accent,
                    enabled = live,
                    modifier =
                        Modifier.layoutId(Part.Primary).onGloballyPositioned {
                            if (isOpen) places.button = places.of(it)
                        },
                    onClick = {
                        onTouch()
                        if (state.merged) state.keepOne() else state.merge()
                    },
                ) {
                    val style =
                        TextStyle(
                            color = colors.accentInk,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight(650),
                            textAlign = TextAlign.Center,
                        )
                    ButtonLabel(merge, style) { -it * split(item.d) }
                    ButtonLabel(keep, style) { it * (1 - split(item.d)) }
                }
                if (parted) {
                    CardButton(
                        description = apart,
                        fill = colors.soft,
                        enabled = live && item.d > .6f,
                        modifier = Modifier.layoutId(Part.Secondary),
                        onClick = {
                            onTouch()
                            state.pullApart(i)
                        },
                    ) {
                        ButtonLabel(
                            apart,
                            TextStyle(
                                color = colors.ink,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ),
                            alpha = { smooth(.5f, 1f, split(item.d)) },
                        ) {
                            0f
                        }
                    }
                }
            }
        },
        modifier =
            Modifier.zIndex(if (isOpen) 1f else 0f)
                .testTag("stereo-item-$i")
                .bringIntoViewRequester(requester),
    ) { measurables, constraints ->
        val parts = measurables.associateBy { it.layoutId as Part }
        val width = constraints.maxWidth
        fun px(dp: Float) = (dp * density).roundToInt()
        fun Measurable.fixed(w: Int, h: Int): Placeable =
            measure(Constraints.fixed(w.coerceAtLeast(0), h.coerceAtLeast(0)))

        val open = item.open
        val column = width / density
        val pillW = if (item.kept) px(PillBoxW) else px(40f)
        val text =
            parts
                .getValue(Part.Text)
                .measure(Constraints(maxWidth = (width - px(RowTextX) - pillW).coerceAtLeast(0)))
        val row = max(px(StereoGeometry.Row), text.height)
        rowHeight[0] = row / density
        val card = g.cardRect(open, column, rowHeight[0])

        val m = split(item.d)
        val secondW = (g.cw - ButtonGap) * ButtonShare * m
        val gap = ButtonGap * m
        val primary = parts[Part.Primary]
        val secondary = parts[Part.Secondary]
        // Measured at the narrowest each will be, so a large font doesn't change them as they part.
        val widest = (g.cw - ButtonGap) * ButtonShare
        val buttonH =
            max(
                px(ButtonH + 2 * ButtonHitPad),
                max(
                    primary?.minIntrinsicHeight(px(g.cw - widest - ButtonGap)) ?: 0,
                    secondary?.minIntrinsicHeight(px(widest)) ?: 0,
                ),
            )
        val extra = buttonH - px(ButtonH + 2 * ButtonHitPad)
        val itemH = lerp(row, px(g.ch + g.act) + extra, open)

        val cardNode = parts.getValue(Part.Card).fixed(width, itemH)
        val chevron = parts.getValue(Part.Chevron).fixed(px(10f), px(14f))
        val pillNode = parts[Part.Pill]?.measure(Constraints(maxHeight = max(row, px(PillBoxH))))
        val divider = parts[Part.Divider]?.fixed(width - px(RowTextX), max(1, px(1f)))
        val rowTap = parts[Part.RowTap]?.fixed(width - px(16f), row)
        val touch = parts[Part.Touch]?.fixed(px(card.width), px(card.height + CardTopHit + 4))
        val primaryNode = primary?.fixed(px(g.cw - secondW - gap), buttonH)
        val secondaryNode = secondary?.fixed(px(secondW), buttonH)

        layout(width, itemH) {
            cardNode.place(0, 0)
            text.place(px(RowTextX), 0)
            chevron.place(width - px(27f), row / 2 - px(7f))
            pillNode?.place(width - px(8f) - pillNode.width, row / 2 - pillNode.height / 2)
            divider?.place(px(RowTextX), itemH + px(g.gap / 2) - divider.height / 2)
            rowTap?.place(px(8f), 0)
            touch?.place(px(card.left), px(card.top - CardTopHit))
            val openX = (column - g.cw) / 2
            val under = px(card.bottom + 9 - ButtonHitPad)
            secondaryNode?.placeWithLayer(px(openX), under) { alpha = smooth(.7f, 1f, item.open) }
            primaryNode?.placeWithLayer(px(openX + secondW + gap), under) {
                alpha = smooth(.7f, 1f, item.open)
            }
        }
    }
}

private fun split(d: Float) = smooth(.15f, .95f, d)

@Composable
private fun Card(
    i: Int,
    state: StereoCardState,
    g: StereoGeometry,
    art: StereoArt,
    caption: TextLayoutResult,
    resolution: Float,
    colors: StereoCardColors,
    rowHeight: FloatArray,
) {
    val item = state.items[i]
    Box(
        Modifier.layoutId(Part.Card).graphicsLayer().drawBehind {
            val card = g.cardRect(item.open, size.width / density, rowHeight[0])
            drawIntoCanvas {
                val canvas = Canvas2D(it, size.width.toInt(), size.height.toInt())
                canvas.scale(density, density)
                canvas.stereoCard(card, item, g, art, caption, resolution, colors)
            }
        },
    )
}

@Composable
private fun RowText(item: StereoItem, photo: StereoPhotoText, colors: StereoCardColors) {
    Column(
        Modifier.layoutId(Part.Text)
            .graphicsLayer { alpha = 1 - smooth(.02f, .42f, item.open) }
            .padding(bottom = 10.dp)
            .clearAndSetSemantics {},
    ) {
        BasicText(
            photo.name,
            Modifier.paddingFromBaseline(top = 26.dp),
            style =
                TextStyle(color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        )
        Box(Modifier.clipToBounds()) {
            BasicText(
                stringResource(Res.string.stereocard_row_date, photo.date),
                Modifier.graphicsLayer { translationY = -item.kp * size.height }
                    .paddingFromBaseline(top = 18.dp),
                style = TextStyle(color = colors.muted, fontSize = 12.5.sp),
            )
            BasicText(
                stringResource(
                    Res.string.stereocard_row_freed,
                    megabytes(item.photo.sizeTenths),
                ),
                Modifier.graphicsLayer { translationY = (1 - item.kp) * size.height }
                    .paddingFromBaseline(top = 18.dp),
                style = TextStyle(color = colors.accent, fontSize = 12.5.sp),
            )
        }
    }
}

@Composable
private fun Chevron(item: StereoItem, colors: StereoCardColors) {
    Canvas(
        Modifier.layoutId(Part.Chevron).graphicsLayer {
            alpha = (1 - smooth(.02f, .42f, item.open)) * (1 - item.kp).coerceIn(0f, 1f)
        },
    ) {
        val width = 1.8.dp.toPx()
        val tip = Offset(7.dp.toPx(), 7.dp.toPx())
        drawLine(colors.muted, Offset(2.dp.toPx(), 2.dp.toPx()), tip, width, StrokeCap.Round)
        drawLine(colors.muted, tip, Offset(2.dp.toPx(), 12.dp.toPx()), width, StrokeCap.Round)
    }
}

@Composable
private fun Pill(
    item: StereoItem,
    label: String,
    description: String,
    colors: StereoCardColors,
    places: StereoPlaces,
    onClick: () -> Unit,
) {
    Box(
        Modifier.layoutId(Part.Pill)
            .onGloballyPositioned { places.pull = places.of(it) }
            .graphicsLayer {
                alpha = (1 - smooth(.02f, .42f, item.open)) * item.kp.coerceIn(0f, 1f)
            }
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = item.kept,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .heightIn(min = PillBoxH.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 32.dp)
                .drawBehind {
                    val grown = size.width * lerp(.6f, 1f, item.kp.coerceIn(0f, 1f))
                    drawRoundRect(
                        colors.soft,
                        Offset((size.width - grown) / 2, 0f),
                        Size(grown, size.height),
                        CornerRadius(16.dp.toPx()),
                    )
                }
                .widthIn(min = PillW.dp)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                label,
                Modifier.semantics { hideFromAccessibility() },
                style =
                    TextStyle(
                        color = colors.ink,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
            )
        }
    }
}

@Composable
private fun CardTouch(
    state: StereoCardState,
    item: StereoItem,
    g: StereoGeometry,
    photo: StereoPhotoText,
    art: StereoArt,
    places: StereoPlaces,
) {
    val locked by remember(state) { derivedStateOf { state.openLocked } }
    val condition =
        stringResource(if (locked) Res.string.stereocard_one else Res.string.stereocard_two)
    Box(
        Modifier.layoutId(Part.Touch)
            .onGloballyPositioned {
                val box = places.of(it)
                places.card = Rect(box.left, box.top + CardTopHit, box.right, box.bottom - 4)
            }
            .semantics {
                contentDescription = photo.name
                stateDescription = condition
            }
            .cardGesture(state) { art.pair(item.photo.scene) != null && item.open > .5f },
    ) {
        // Back starts at the screen's edge, where the prints are; only their lowest 200 dp can be
        // kept from it.
        val band = min(ExclusionBand, g.ph)
        Box(
            Modifier.offset(y = (CardTopHit + BoardTop + g.ph - band).dp)
                .fillMaxWidth()
                .height(band.dp)
                .keepSystemGesturesOff(),
        )
    }
}

// The card takes a sideways start and leaves an upward one to a page that scrolls.
private fun Modifier.cardGesture(state: StereoCardState, ready: () -> Boolean) =
    pointerInput(state) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            if (!ready()) return@awaitEachGesture
            val mine = mutableSetOf<PointerId>()
            var upward = false
            var scrolled = false

            fun x(position: Offset) = (position.x - size.width / 2f) / density

            fun claim(change: PointerInputChange) {
                mine += change.id
                // The other fingers are claimed as they land.
                val pressed = if (change.id == first.id) first.position else change.position
                state.down(change.id.value, x(change.position), change.uptimeMillis, x(pressed))
                change.consume()
            }
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    if (!scrolled) {
                        val lead = event.changes.firstOrNull { it.id == first.id && it.pressed }
                        for (change in event.changes) {
                            if (change.id in mine) {
                                val id = change.id.value
                                if (!change.pressed) {
                                    mine -= change.id
                                    // A pointer the system takes back arrives consumed.
                                    if (change.isConsumed) state.cancel(id)
                                    else state.up(id, change.uptimeMillis)
                                } else if (change.positionChanged()) {
                                    state.move(id, x(change.position), change.uptimeMillis)
                                    change.consume()
                                }
                            } else if (
                                change.id != first.id && change.changedToDownIgnoreConsumed()
                            ) {
                                if (mine.isEmpty() && lead != null) claim(lead)
                                claim(change)
                            }
                        }
                        if (mine.isEmpty() && lead != null) {
                            val moved = lead.position - first.position
                            val sideways =
                                abs(moved.x) > slop && (upward || abs(moved.x) > abs(moved.y))
                            if (sideways) {
                                claim(lead)
                            } else if (upward || abs(moved.y) > slop) {
                                upward = true
                                val after = awaitPointerEvent(PointerEventPass.Final)
                                scrolled = after.changes.any { it.id == first.id && it.isConsumed }
                            }
                        }
                    }
                    if (event.changes.none { it.pressed }) break
                }
            } finally {
                for (id in mine) state.cancel(id.value)
            }
        }
    }

@Composable
private fun CardButton(
    description: String,
    fill: Color,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(vertical = ButtonHitPad.dp)
            .clip(ButtonShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ButtonLabel(
    text: String,
    style: TextStyle,
    alpha: () -> Float = { 1f },
    shift: (Float) -> Float,
) {
    BasicText(
        text,
        Modifier.graphicsLayer {
                translationY = shift((ButtonH * 26 / 44 * 1.3f).dp.toPx())
                this.alpha = alpha()
            }
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .semantics { hideFromAccessibility() },
        style = style,
    )
}

@Composable
private fun TabBar(colors: StereoCardColors, g: StereoGeometry) {
    val labels =
        listOf(
            stringResource(Res.string.stereocard_library),
            stringResource(Res.string.stereocard_albums),
            stringResource(Res.string.stereocard_tidy),
        )
    Column(Modifier.fillMaxWidth().background(colors.bar).clearAndSetSemantics {}) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        Row(Modifier.fillMaxWidth().heightIn(min = (g.tabs - 1).dp)) {
            labels.forEachIndexed { i, label ->
                val on = i == labels.lastIndex
                val ink = if (on) colors.accent else colors.muted
                Box(
                    Modifier.weight(1f).drawBehind {
                        drawIntoCanvas {
                            val canvas = Canvas2D(it, size.width.toInt(), size.height.toInt())
                            canvas.scale(density, density)
                            canvas.translate(size.width / density / 2, -1f)
                            canvas.tabIcon(i, ink, colors.bar)
                        }
                    },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    BasicText(
                        label,
                        Modifier.paddingFromBaseline(top = 41.dp),
                        style =
                            TextStyle(
                                color = ink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight(if (on) 650 else 500),
                            ),
                    )
                }
            }
        }
    }
}

private fun Canvas2D.tabIcon(index: Int, ink: Color, bar: Color) {
    strokeStyle = ink
    lineWidth = 1.7f
    lineJoin = "round"
    fun box(x: Float, y: Float, w: Float, h: Float) {
        beginPath()
        roundRect(x, y, w, h, 3f)
        stroke()
    }
    when (index) {
        0 -> {
            box(-9f, 11f, 18f, 15f)
            beginPath()
            moveTo(-7f, 23f)
            lineTo(-2f, 17f)
            lineTo(2f, 21f)
            lineTo(5f, 18f)
            lineTo(8f, 22f)
            stroke()
        }
        1 -> {
            box(-9f, 14f, 18f, 12f)
            beginPath()
            moveTo(-6f, 10.5f)
            lineTo(6f, 10.5f)
            stroke()
        }
        else -> {
            box(-9f, 10f, 12f, 12f)
            beginPath()
            roundRect(-3f, 15f, 12f, 12f, 3f)
            fillStyle = bar
            fill()
            stroke()
        }
    }
}
