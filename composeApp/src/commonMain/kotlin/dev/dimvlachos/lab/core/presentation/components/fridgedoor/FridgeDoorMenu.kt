package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.fridgedoor_close
import dev.dimvlachos.lab.resources.fridgedoor_item
import dev.dimvlachos.lab.resources.fridgedoor_menu
import dev.dimvlachos.lab.resources.fridgedoor_open
import dev.dimvlachos.lab.resources.fridgedoor_said_closed
import dev.dimvlachos.lab.resources.fridgedoor_said_open
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal class FridgePage(
    val name: String,
    val title: String,
    val subtitle: String,
    val rows: List<FridgeRow>,
    val photo: Boolean,
    val checks: Boolean,
    // Path data on a 24 by 24 grid.
    val icon: String,
)

internal class FridgeRow(val title: String, val detail: String, val time: String?)

internal class FridgeHousehold(
    val name: String,
    val place: String,
    val faces: List<String>,
    val photoTitle: String,
    val photoNote: String,
    val photoDescription: String,
)

@Stable
internal class FridgeDoorImages {
    var interior by mutableStateOf<ImageBitmap?>(null)
    var interiorFor: Any? = null
    var lake by mutableStateOf<ImageBitmap?>(null)
    var mist by mutableStateOf<ImageBitmap?>(null)
    var grain by mutableStateOf<ImageBitmap?>(null)
}

internal val FridgeDoorSounds =
    setOf(Sound.FridgeDoorGive, Sound.FridgeDoorShut, Sound.FridgeDoorHum)

// The prototype's hum, at the level it has there, from a clip recorded much louder.
private const val HumLevel = .0156f

private const val Items = 5
private const val FadeMs = 300
private const val FitTries = 12

// The targets over these texts are what a screen reader reads.
private val Unread = Modifier.semantics { hideFromAccessibility() }

@Composable
internal fun FridgeDoorMenu(
    state: FridgeDoorState,
    household: FridgeHousehold,
    pages: List<FridgePage>,
    notes: List<String>,
    ticked: (page: Int, row: Int) -> Boolean,
    onTick: (page: Int, row: Int) -> Unit,
    modifier: Modifier = Modifier,
    images: FridgeDoorImages = remember { FridgeDoorImages() },
    sounds: SoundPlayer = SilentSoundPlayer,
    bottomInset: Dp = 0.dp,
    onTouch: () -> Unit = {},
) {
    require(pages.size == Items && notes.size == Items) { "A fridge door holds five pages" }
    val colors = if (LabTheme.isDark) FridgeDoorColors.Dark else FridgeDoorColors.Light
    val reduced = rememberReducedMotion()
    SideEffect { state.reducedMotion = reduced }
    val latestTouch = rememberUpdatedState(onTouch)
    // A preview keeps the pose it was given: run on, a door held by no finger would swing shut.
    if (!LocalInspectionMode.current) FrameLoop(state, sounds)
    DisposableEffect(state, sounds) {
        state.onEvent = {
            when (it) {
                FridgeDoorEvent.Gave -> sounds.play(Sound.FridgeDoorGive)
                FridgeDoorEvent.Shut -> sounds.play(Sound.FridgeDoorShut)
            }
        }
        onDispose { state.onEvent = null }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancel() }
    BackShutsTheDoor(state) { latestTouch.value() }

    // The hinge, the light and the pictures have one side: nothing is mirrored.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier) {
            if (constraints.maxWidth <= 0 || constraints.maxHeight <= 0) return@BoxWithConstraints
            val width = maxWidth.value
            val height = maxHeight.value
            val layout =
                remember(width, height, bottomInset) {
                    FridgeDoorLayout(width, height, bottomInset.value)
                }
            SideEffect { state.size(width, height) }
            Pictures(images, constraints.maxWidth, constraints.maxHeight, bottomInset)
            val fade = remember(images) { Animatable(if (images.interior != null) 1f else 0f) }
            LaunchedEffect(images, images.interior != null) {
                if (images.interior != null) fade.animateTo(1f, tween(FadeMs))
            }

            val type = fridgeType()
            val menu = remember { MenuFocus() }
            MoveFocus(state, menu)
            Box(
                Modifier.fillMaxSize().testTag("fridge").pointerInput(state) {
                    dragTheDoor(state) { latestTouch.value() }
                },
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .fridgeInterior(colors, state, { images.interior }, { fade.value }),
                ) {
                    Labels(layout, household, pages, notes, { state.page }, colors, type)
                }
                Box(
                    Modifier.fillMaxSize()
                        .fridgeMist(colors, state) { images.mist }
                        .fridgeDoor(colors, state) { images.grain },
                ) {
                    Box(Modifier.fillMaxSize().fridgeDoorPage(colors) { images.grain }) {
                        Door(
                            state,
                            layout,
                            household,
                            pages,
                            ticked,
                            onTick,
                            images,
                            bottomInset,
                            colors,
                            type,
                            menu,
                            onTouch = { latestTouch.value() },
                        )
                    }
                }
                PullExclusion(state, Modifier.align(Alignment.CenterStart))
                Targets(state, layout, pages, notes, bottomInset, colors, menu) {
                    latestTouch.value()
                }
            }
            Said(state, pages)
        }
    }
}

@Composable
private fun FrameLoop(state: FridgeDoorState, sounds: SoundPlayer) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, sounds, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            var hum: SoundLoop? = null
            try {
                while (true) {
                    val level = state.light * HumLevel
                    if (level > 0f) {
                        val loop = hum ?: sounds.loop(Sound.FridgeDoorHum, level).also { hum = it }
                        loop.setVolume(level)
                    } else {
                        hum?.stop()
                        hum = null
                    }
                    if (state.settled) {
                        val seen = state.wake
                        snapshotFlow { state.wake }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing; a stall can't blow the spring up.
                        val seconds =
                            if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                        last = now
                        state.step(seconds)
                    }
                }
            } finally {
                hum?.stop()
            }
        }
    }
}

@Composable
private fun BackShutsTheDoor(state: FridgeDoorState, onTouch: () -> Unit) {
    val latestTouch = rememberUpdatedState(onTouch)
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    val takesBack by remember(state) { derivedStateOf { state.takesBack } }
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
private fun Pictures(images: FridgeDoorImages, width: Int, height: Int, bottomInset: Dp) {
    val dark = LabTheme.isDark
    val density = LocalDensity.current.density
    val wanted = listOf(dark, width, height, bottomInset)
    val inset = bottomInset.value
    if (LocalInspectionMode.current) {
        // A preview draws one frame, so the pictures are read in it: reading does not suspend.
        remember(images, wanted) {
            CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
                // First: a read that does suspend leaves what follows it out of the frame.
                images.grain = fridgeGrainImage()
                images.interior = readFridgeInterior(dark, width, height, density, inset)
                images.lake = readFridgePicture(FridgeLake)
                images.mist = fridgeMistImage()
            }
        }
        return
    }
    LaunchedEffect(images, wanted) {
        if (images.interiorFor != wanted) {
            images.interior = loadFridgeInterior(dark, width, height, density, inset)
            images.interiorFor = wanted
        }
    }
    LaunchedEffect(images) {
        if (images.grain == null) images.grain = loadFridgeGrain()
        if (images.lake == null) images.lake = loadFridgeLake()
        if (images.mist == null) images.mist = loadFridgeMist()
    }
}

// In the Initial pass, so that the door is asked before what is under the finger.
private suspend fun PointerInputScope.dragTheDoor(state: FridgeDoorState, onTouch: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onTouch()
        val finger = down.id
        state.down(
            down.position.x / density,
            down.position.y / density,
            finger.value,
            down.uptimeMillis,
        )
        var dragging = false
        var lost = true
        var time = down.uptimeMillis
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.spendAllBut(finger)
                val change = event.changes.firstOrNull { it.id == finger } ?: break
                time = change.uptimeMillis
                // A touch the system takes away comes as a lift that is spent already.
                if (!change.pressed && change.isConsumed) break
                dragging =
                    state.move(
                        change.position.x / density,
                        change.position.y / density,
                        finger.value,
                        time,
                    ) || dragging
                if (dragging) change.consume()
                if (!change.pressed) {
                    lost = false
                    break
                }
                if (!dragging) {
                    // A move taken by what is under the finger is the page scrolling.
                    val after = awaitPointerEvent(PointerEventPass.Final)
                    if (after.changes.any { it.id == finger && it.isConsumed }) break
                }
            }
        } finally {
            state.release(finger.value, time, lost)
        }
        while (currentEvent.changes.any { it.pressed }) {
            awaitPointerEvent(PointerEventPass.Initial).spendAllBut(finger)
        }
    }
}

private fun PointerEvent.spendAllBut(finger: PointerId) {
    changes.forEach { if (it.id != finger) it.consume() }
}

// What is out of reach is read here alone, so that what is inside stays as it was composed.
@Composable
private fun OutOfReach(
    hidden: () -> Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier.then(if (hidden()) Modifier.clearAndSetSemantics {} else Modifier),
        propagateMinConstraints = true,
    ) {
        content()
    }
}

// Only by the finger pull is the system's edge swipe kept off, and only while there is a shut door
// to pull: anywhere else on that side it still goes back.
@Composable
private fun PullExclusion(state: FridgeDoorState, modifier: Modifier) {
    val offered by remember(state) { derivedStateOf { state.stuck && !state.open } }
    if (offered) Box(modifier.size(32.dp, 200.dp).keepSystemGesturesOff())
}

private class MenuFocus {
    val items = List(Items) { FocusRequester() }
    val button = FocusRequester()
    var inside = false
}

@Composable
private fun MoveFocus(state: FridgeDoorState, menu: MenuFocus) {
    val open = state.open
    LaunchedEffect(open, menu) {
        if (open) {
            runCatching { menu.items[state.page].requestFocus() }
        } else if (menu.inside) {
            menu.inside = false
            runCatching { menu.button.requestFocus() }
        }
    }
}

@Composable
private fun Said(state: FridgeDoorState, pages: List<FridgePage>) {
    var said by remember { mutableStateOf("") }
    val opened = rememberUpdatedState(stringResource(Res.string.fridgedoor_said_open))
    // The pattern is filled in as things happen, so it is read with its place kept.
    val closed = rememberUpdatedState(stringResource(Res.string.fridgedoor_said_closed, "%s"))
    val latestPages = rememberUpdatedState(pages)
    LaunchedEffect(state) {
        snapshotFlow { state.open }
            .drop(1)
            .collect {
                said =
                    if (it) opened.value
                    else closed.value.replace("%s", latestPages.value[state.page].name)
            }
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (said.isNotEmpty()) contentDescription = said
        },
    )
}

private class FridgeType(val family: FontFamily) {
    fun style(
        size: Float,
        line: Float,
        color: Color,
        weight: FontWeight = FontWeight.Medium,
        spacing: Float = 0f,
    ) =
        TextStyle(
            color = color,
            fontFamily = family,
            fontSize = size.sp,
            lineHeight = line.sp,
            fontWeight = weight,
            letterSpacing = spacing.em,
        )
}

@Composable
private fun fridgeType(): FridgeType {
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    return remember(medium, bold) { FridgeType(FontFamily(medium, bold)) }
}

private fun TextStyle.scaled(by: Float): TextStyle =
    if (by >= 1f) this else copy(fontSize = fontSize * by, lineHeight = lineHeight * by)

// Each line's size is rounded up, so the fit is measured again at the size it is drawn at.
private fun TextMeasurer.fit(lines: List<Pair<String, TextStyle>>, across: Int, tall: Int): Float {
    var fit = 1f
    repeat(FitTries) {
        val sizes = lines.map { (text, style) ->
            measure(text, style.scaled(fit), softWrap = false).size
        }
        val over =
            max(
                sizes.maxOf { it.width } / across.toFloat(),
                sizes.sumOf { it.height } / tall.toFloat(),
            )
        if (over <= 1f) return fit
        fit *= min(.98f, 1f / over)
    }
    return fit
}

@Composable
private fun Labels(
    layout: FridgeDoorLayout,
    household: FridgeHousehold,
    pages: List<FridgePage>,
    notes: List<String>,
    current: () -> Int,
    colors: FridgeDoorColors,
    type: FridgeType,
) {
    Box(Modifier.fillMaxSize()) {
        if (!layout.wide) Household(layout, household, colors, type)
        pages.forEachIndexed { i, page ->
            val mark = DpOffset(layout.markX(i).dp, layout.markY(i).dp)
            Mark(page.icon, colors, Modifier.absoluteOffset(mark.x - 11.dp, mark.y - 11.dp))
            ItemLabel(layout, i, page.name, notes[i], { i == current() }, colors, type)
        }
    }
}

@Composable
private fun Household(
    layout: FridgeDoorLayout,
    household: FridgeHousehold,
    colors: FridgeDoorColors,
    type: FridgeType,
) {
    val name = type.style(21f, 26f, colors.inInk, FontWeight.Bold, -.01f)
    val place = type.style(13f, 18f, colors.inMuted)
    val measurer = rememberTextMeasurer()
    val bottom = layout.top - 10f
    val left = 40f
    val across = layout.itemWidth(0) - left
    val tall = bottom - 4f
    val density = LocalDensity.current
    val fit =
        remember(household, name, place, across, tall, density, measurer) {
            with(density) {
                measurer.fit(
                    listOf(household.name to name, household.place to place),
                    across.dp.roundToPx(),
                    tall.dp.roundToPx(),
                )
            }
        }
    Box(
        Modifier.absoluteOffset(left.dp, (bottom - tall).dp).size(across.dp, tall.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column(Modifier.testTag("fridge-household")) {
            BasicText(household.name, Unread, style = name.scaled(fit), softWrap = false)
            BasicText(household.place, Unread, style = place.scaled(fit), softWrap = false)
        }
    }
}

@Composable
private fun Mark(icon: String, colors: FridgeDoorColors, modifier: Modifier) {
    val path = remember(icon) { PathParser().parsePathString(icon).toPath() }
    val stroke = remember { Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    Canvas(modifier.size(22.dp)) {
        scale(size.width / 24f, Offset.Zero) { drawPath(path, colors.jarInk, style = stroke) }
    }
}

@Composable
private fun ItemLabel(
    layout: FridgeDoorLayout,
    item: Int,
    name: String,
    note: String,
    here: () -> Boolean,
    colors: FridgeDoorColors,
    type: FridgeType,
) {
    val nameStyle = type.style(17f, 22f, colors.inInk, FontWeight.Bold, -.01f)
    val noteStyle = type.style(13f, 18f, colors.inMuted)
    val left = layout.markX(item) + 26f * layout.jarScale + 10f
    val across = max(1f, layout.itemLeft(item) + layout.itemWidth(item) - left)
    val shelf = layout.shelfOf(item)
    val bottom = shelf - 13f - (layout.jarScale - 1f) * 24f
    val tall = max(1f, bottom - (shelf - layout.rowHeight + 6f))
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val wide = with(density) { across.dp.roundToPx() }
    val high = with(density) { tall.dp.roundToPx() }
    // The note shrinks clear of the next jar; it is left out only where there is no height for it.
    val (fit, noteFit, noted) =
        remember(name, note, nameStyle, noteStyle, wide, high, measurer) {
            val fit = measurer.fit(listOf(name to nameStyle), wide, high)
            val noteFit = measurer.fit(listOf(note to noteStyle), wide, Int.MAX_VALUE)
            val title = measurer.measure(name, nameStyle.scaled(fit), softWrap = false).size
            val under = measurer.measure(note, noteStyle.scaled(noteFit), softWrap = false).size
            Triple(fit, noteFit, title.height + under.height <= high)
        }
    Box(
        Modifier.absoluteOffset(left.dp, (bottom - tall).dp).size(across.dp, tall.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column(Modifier.testTag("fridge-label-$item")) {
            BasicText(
                name,
                Unread,
                style = nameStyle.scaled(fit),
                softWrap = false,
                maxLines = 1,
                color = { if (here()) colors.here else colors.inInk },
            )
            if (noted) {
                BasicText(
                    note,
                    Unread,
                    style = noteStyle.scaled(noteFit),
                    softWrap = false,
                    maxLines = 1,
                    color = { if (here()) colors.here else colors.inMuted },
                )
            }
        }
    }
}

@Composable
private fun Targets(
    state: FridgeDoorState,
    layout: FridgeDoorLayout,
    pages: List<FridgePage>,
    notes: List<String>,
    bottomInset: Dp,
    colors: FridgeDoorColors,
    menu: MenuFocus,
    onTouch: () -> Unit,
) {
    val title = stringResource(Res.string.fridgedoor_menu)
    val close = stringResource(Res.string.fridgedoor_close)
    val open = stringResource(Res.string.fridgedoor_open)
    val away by remember(state) { derivedStateOf { state.stuck && !state.open } }
    OutOfReach({ away }, Modifier.fillMaxSize().placedWhen { !away }) {
        Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
            val headingAt = if (layout.wide) 0f else layout.top - 54f
            Box(
                Modifier.absoluteOffset(if (layout.wide) 8.dp else 40.dp, headingAt.dp)
                    .size(120.dp, if (layout.wide) 12.dp else 44.dp)
                    .semantics {
                        heading()
                        contentDescription = title
                        traversalIndex = 0f
                    },
            )
            pages.forEachIndexed { i, page ->
                val said = stringResource(Res.string.fridgedoor_item, page.name, notes[i])
                val shelf = layout.shelfOf(i)
                val top = shelf - layout.rowHeight + 6f
                val bottom = min(shelf + 2f, layout.height - bottomInset.value)
                Box(
                    Modifier.absoluteOffset(layout.itemLeft(i).dp, top.dp)
                        .size(layout.itemWidth(i).dp, max(0f, bottom - top).dp)
                        .focusRequester(menu.items[i])
                        .onFocusChanged { if (it.isFocused) menu.inside = true }
                        .focusRing(colors.here)
                        // A clickable alone takes no focus in touch mode, and a screen reader
                        // follows it.
                        .focusProperties { canFocus = true }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                        ) {
                            onTouch()
                            state.choose(i)
                        }
                        .semantics {
                            contentDescription = said
                            selected = i == state.page
                            traversalIndex = i + 1f
                        },
                )
            }
            Box(
                Modifier.layout { measurable, constraints ->
                        val free =
                            layout.screenX(
                                layout.doorWidth,
                                state.angle,
                                shift = state.pull * PullShift,
                            )
                        val from =
                            (free * density).roundToInt().coerceIn(0, constraints.maxWidth - 1)
                        val door =
                            measurable.measure(
                                Constraints.fixed(
                                    constraints.maxWidth - from,
                                    constraints.maxHeight,
                                ),
                            )
                        layout(constraints.maxWidth, constraints.maxHeight) { door.place(from, 0) }
                    }
                    .onFocusChanged { if (it.isFocused) menu.inside = true }
                    .focusRing(colors.here)
                    .clickable(interactionSource = null, indication = null, role = Role.Button) {
                        onTouch()
                        state.setOpen(!state.open)
                    }
                    .semantics {
                        contentDescription = if (state.open) close else open
                        traversalIndex = Items + 1f
                    },
            )
        }
    }
}

// Composed all along and placed only when wanted: what is not placed takes no finger and no focus.
private fun Modifier.placedWhen(shown: () -> Boolean): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { if (shown()) placeable.place(0, 0) }
    }

@Composable
private fun Modifier.focusRing(color: Color): Modifier {
    var focused by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    return onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (focused && input.inputMode == InputMode.Keyboard) {
                val line = 2.dp.toPx()
                drawRoundRect(
                    color,
                    Offset(line / 2f, line / 2f),
                    Size(size.width - line, size.height - line),
                    CornerRadius(12.dp.toPx()),
                    style = Stroke(line),
                )
            }
        }
}

@Composable
private fun Door(
    state: FridgeDoorState,
    layout: FridgeDoorLayout,
    household: FridgeHousehold,
    pages: List<FridgePage>,
    ticked: (Int, Int) -> Boolean,
    onTick: (Int, Int) -> Unit,
    images: FridgeDoorImages,
    bottomInset: Dp,
    colors: FridgeDoorColors,
    type: FridgeType,
    menu: MenuFocus,
    onTouch: () -> Unit,
) {
    // The open door is out of reach: the fridge is what is there to use.
    OutOfReach({ state.open }, Modifier.fillMaxSize()) {
        Column {
            Bar(state, household, colors, type, menu, onTouch)
            Pages(state, pages.size, Modifier.fillMaxWidth().weight(1f)) { i ->
                Page(
                    layout,
                    household,
                    pages[i],
                    images,
                    bottomInset,
                    colors,
                    type,
                    reachable = { !state.open },
                    ticked = { ticked(i, it) },
                    onTick = {
                        onTouch()
                        if (state.stuck) onTick(i, it)
                    },
                    onFocus = { menu.inside = false },
                )
            }
        }
        // The open door is drawn turned away but laid out flat: this keeps a finger or a pointer
        // there off its page.
        Box(Modifier.fillMaxSize().placedWhen { state.open }) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        }
    }
}

@Composable
private fun Bar(
    state: FridgeDoorState,
    household: FridgeHousehold,
    colors: FridgeDoorColors,
    type: FridgeType,
    menu: MenuFocus,
    onTouch: () -> Unit,
) {
    val open = stringResource(Res.string.fridgedoor_open)
    val input = LocalInputModeManager.current
    val interaction = remember { MutableInteractionSource() }
    val marked = remember(interaction, input) { WithoutTouchFocus(interaction, input) }
    Row(
        Modifier.padding(start = 9.dp, end = 14.dp, top = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp)
                .focusRequester(menu.button)
                .onFocusChanged { if (it.isFocused) menu.inside = false }
                .clip(RoundedCornerShape(12.dp))
                .focusProperties { canFocus = !state.open }
                .clickable(interaction, indication = null, role = Role.Button) {
                    onTouch()
                    state.setOpen(true)
                }
                .indication(marked, LocalIndication.current)
                .semantics { contentDescription = open },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(24.dp)) {
                scale(size.width / 24f, Offset.Zero) {
                    for ((y, across) in listOf(7f to 16f, 12f to 16f, 17f to 10f)) {
                        drawLine(
                            colors.appInk,
                            Offset(4f, y),
                            Offset(4f + across, y),
                            1.9f,
                            StrokeCap.Round,
                        )
                    }
                }
            }
        }
        BasicText(
            household.name,
            Modifier.weight(1f).padding(start = 2.dp),
            style = type.style(15f, 20f, colors.appInk, FontWeight.Bold),
        )
        val letter = with(LocalDensity.current) { 12.dp.toSp() }
        Row(
            Modifier.clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy((-7).dp),
        ) {
            for (face in household.faces) {
                Box(
                    Modifier.size(30.dp).drawBehind {
                        drawCircle(colors.app, 17.dp.toPx())
                        drawCircle(colors.face, 15.dp.toPx())
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        face,
                        style =
                            TextStyle(
                                color = colors.appInk,
                                fontFamily = type.family,
                                fontWeight = FontWeight.Bold,
                                fontSize = letter,
                            ),
                    )
                }
            }
        }
    }
}

// The button is given the focus back after a tap too, which is not to mark it for a finger.
private class WithoutTouchFocus(source: InteractionSource, input: InputModeManager) :
    InteractionSource {
    override val interactions =
        source.interactions.filterNot {
            it is FocusInteraction.Focus && input.inputMode == InputMode.Touch
        }
}

// The other pages are composed one a frame while the door is still shut, so that neither opening it
// nor choosing one composes anything.
@Composable
private fun Pages(
    state: FridgeDoorState,
    count: Int,
    modifier: Modifier,
    page: @Composable (Int) -> Unit,
) {
    var ahead by remember { mutableIntStateOf(0) }
    LaunchedEffect(count) {
        while (ahead < count) {
            withFrameNanos {}
            ahead++
        }
    }
    Layout(
        content = {
            for (i in 0 until count) {
                if (i < ahead || i == state.page || i == state.previousPage) {
                    key(i) {
                        val hidden by remember { derivedStateOf { i != state.page } }
                        OutOfReach({ hidden }, Modifier.layoutId(i)) { page(i) }
                    }
                }
            }
        },
        modifier = modifier.clipToBounds(),
    ) { measurables, constraints ->
        val whole = Constraints.fixed(constraints.maxWidth, constraints.maxHeight)
        val placeables = measurables.map { it.layoutId as Int to it.measure(whole) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val slide = state.slide
            val down = (state.page - state.previousPage).sign
            for ((i, placeable) in placeables) {
                val at =
                    when {
                        i == state.page -> down * (1f - slide)
                        i == state.previousPage && slide < 1f -> -down * slide
                        else -> continue
                    }
                placeable.place(IntOffset(0, (at * constraints.maxHeight).roundToInt()))
            }
        }
    }
}

@Composable
private fun Page(
    layout: FridgeDoorLayout,
    household: FridgeHousehold,
    page: FridgePage,
    images: FridgeDoorImages,
    bottomInset: Dp,
    colors: FridgeDoorColors,
    type: FridgeType,
    reachable: () -> Boolean,
    ticked: (Int) -> Boolean,
    onTick: (Int) -> Unit,
    onFocus: () -> Unit,
) {
    val rows: @Composable () -> Unit = {
        val shown = if (page.photo) page.rows.take(layout.homeRows) else page.rows
        shown.forEachIndexed { i, row ->
            PageRow(row, page.checks, ticked(i), reachable, colors, type, onFocus) { onTick(i) }
        }
    }
    val head: @Composable () -> Unit = {
        BasicText(
            page.title,
            Modifier.semantics { heading() },
            style = type.style(33f, 36f, colors.appInk, FontWeight.Bold, -.025f),
        )
        BasicText(
            page.subtitle,
            Modifier.padding(top = 1.dp, bottom = 10.dp),
            style = type.style(14f, 20f, colors.appMuted),
        )
        if (page.photo) Photo(layout, household, images, colors, type)
    }
    if (layout.wide) {
        Box(Modifier.fillMaxSize().testTag("fridge-page")) {
            Column(
                Modifier.fillMaxHeight()
                    .fillMaxWidth(.44f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 21.dp, top = 4.dp, end = 8.dp, bottom = bottomInset),
            ) {
                head()
            }
            Column(
                Modifier.align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(.56f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 20.dp, bottom = bottomInset),
            ) {
                rows()
            }
        }
    } else {
        Column(
            Modifier.fillMaxSize()
                .testTag("fridge-page")
                .verticalScroll(rememberScrollState())
                .padding(start = 21.dp, top = 4.dp, end = 20.dp, bottom = bottomInset),
        ) {
            head()
            rows()
        }
    }
}

@Composable
private fun Photo(
    layout: FridgeDoorLayout,
    household: FridgeHousehold,
    images: FridgeDoorImages,
    colors: FridgeDoorColors,
    type: FridgeType,
) {
    val shape = RoundedCornerShape(14.dp)
    val description = household.photoDescription
    Box(
        Modifier.padding(bottom = 4.dp)
            .fillMaxWidth()
            .height(layout.photoHeight.dp)
            .dropShadow(
                shape,
                Shadow(
                    radius = 18.dp,
                    color = FridgeDoorColors.RimShade,
                    spread = (-10).dp,
                    offset = DpOffset(0.dp, 8.dp),
                    alpha = .45f,
                ),
            )
            .dropShadow(
                shape,
                Shadow(
                    radius = 2.dp,
                    color = FridgeDoorColors.SheenShade,
                    offset = DpOffset(0.dp, 1.dp),
                    alpha = .18f,
                ),
            )
            .clip(shape),
    ) {
        Canvas(
            Modifier.fillMaxSize().semantics {
                contentDescription = description
                role = Role.Image
            },
        ) {
            drawRect(colors.face)
            images.lake?.let { lake ->
                val cover = max(size.width / lake.width, size.height / lake.height)
                val taken =
                    IntSize(
                        (size.width / cover).roundToInt(),
                        (size.height / cover).roundToInt(),
                    )
                drawImage(
                    lake,
                    srcOffset =
                        IntOffset(
                            (lake.width - taken.width) / 2,
                            (lake.height - taken.height) / 2,
                        ),
                    srcSize = taken,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                )
            }
            drawRect(
                Brush.verticalGradient(
                    0f to FridgeDoorColors.PhotoShade.copy(alpha = 0f),
                    1f to FridgeDoorColors.PhotoShade.copy(alpha = .62f),
                    startY = size.height * .55f,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height * .55f),
                size = Size(size.width, size.height * .45f),
            )
            if (colors.photoDim > 0f) {
                drawRect(FridgeDoorColors.PhotoDim, alpha = colors.photoDim)
            }
        }
        Column(
            Modifier.align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 11.dp, end = 14.dp),
        ) {
            BasicText(
                household.photoTitle,
                style = type.style(17f, 22f, FridgeDoorColors.PhotoInk, FontWeight.Bold),
            )
            BasicText(household.photoNote, style = type.style(13f, 18f, FridgeDoorColors.PhotoInk))
        }
    }
}

@Composable
private fun PageRow(
    row: FridgeRow,
    checks: Boolean,
    ticked: Boolean,
    reachable: () -> Boolean,
    colors: FridgeDoorColors,
    type: FridgeType,
    onFocus: () -> Unit,
    onTick: () -> Unit,
) {
    val press =
        if (checks) {
            Modifier.onFocusChanged { if (it.isFocused) onFocus() }
                .focusProperties { canFocus = reachable() }
                .toggleable(ticked, role = Role.Checkbox) { onTick() }
        } else {
            Modifier.semantics(mergeDescendants = true) {}
        }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).then(press).drawBehind {
            val line = 1.dp.toPx()
            drawRect(
                colors.rule,
                Offset(0f, size.height - line),
                Size(size.width, line),
            )
        },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            BasicText(
                row.title,
                style =
                    type.style(
                        15.5f,
                        21f,
                        if (checks && ticked) colors.appMuted else colors.appInk,
                        FontWeight.Bold,
                    ),
            )
            BasicText(row.detail, style = type.style(13f, 18f, colors.appMuted))
        }
        row.time?.let {
            BasicText(
                it,
                style = type.style(13.5f, 18f, colors.appMuted),
                softWrap = false,
                maxLines = 1,
            )
        }
        if (checks) TickBox(ticked, colors)
    }
}

@Composable
private fun TickBox(ticked: Boolean, colors: FridgeDoorColors) {
    val reduced = rememberReducedMotion()
    val filled by
        animateFloatAsState(
            if (ticked) 1f else 0f,
            if (reduced) snap() else tween(200, easing = EaseInOut),
        )
    val drawn by
        animateFloatAsState(
            if (ticked) 1f else 0f,
            if (reduced) snap() else tween(250, easing = EaseInOut),
        )
    val check = remember {
        Path().apply {
            moveTo(3.5f, 8.5f)
            lineTo(6.5f, 11.5f)
            lineTo(12.5f, 4.5f)
        }
    }
    Canvas(Modifier.size(24.dp)) {
        val line = 1.8.dp.toPx()
        val corner = CornerRadius(8.dp.toPx())
        drawRoundRect(colors.tick, cornerRadius = corner, alpha = filled)
        drawRoundRect(
            lerp(colors.appMuted, colors.tick, filled),
            Offset(line / 2f, line / 2f),
            Size(size.width - line, size.height - line),
            CornerRadius(8.dp.toPx() - line / 2f),
            style = Stroke(line),
        )
        if (drawn <= 0f) return@Canvas
        val unit = 1.dp.toPx()
        val inset = (size.width - 16f * unit) / 2f
        withTransform(
            {
                translate(inset, inset)
                scale(unit, unit, Offset.Zero)
            },
        ) {
            drawPath(
                check,
                colors.tickInk,
                style =
                    Stroke(
                        2.4f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect =
                            PathEffect.dashPathEffect(floatArrayOf(16f, 16f), 16f * (1f - drawn)),
                    ),
            )
        }
    }
}
