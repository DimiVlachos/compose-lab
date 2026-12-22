package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.PinholeControlColors
import dev.dimvlachos.lab.core.presentation.ui.PinholeRoomColors
import dev.dimvlachos.lab.core.presentation.ui.RequestSystemBarIcons
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first

internal val PinholeRoomSounds =
    setOf(
        Sound.PinholeGrab,
        Sound.PinholeShut,
        Sound.PinholeThumb,
        Sound.PinholeTurn,
        Sound.PinholeFound,
        Sound.PinholeBird1,
        Sound.PinholeBird2,
        Sound.PinholeStreetNoise,
    )

internal enum class PinholeAction {
    Allow,
    Settings,
}

internal data class PinholeFind(val name: String, val day: String)

internal data class PinholeRoomText(
    val brand: String,
    val place: String,
    val title: String,
    val body: String,
    val off: String,
    val blocked: String,
    val stopped: String,
    val findsTitle: String,
    val finds: List<PinholeFind>,
    val notNow: String,
    val allow: String,
    val openSettings: String,
    val hole: String,
    val holdToCover: String,
    val tapToTurnOff: String,
    val treeName: String,
    val treeDetail: String,
    val treeMatch: String,
    val liveTitle: String,
    val liveDetail: String,
    val spokenLettingIn: String,
    val spokenOn: String,
    val spokenStreet: String,
    val spokenCovered: String,
    val spokenOff: String,
    val spokenRefused: String,
    val spokenBlocked: String,
    val spokenStopped: String,
)

@Composable
internal fun PinholeRoom(
    state: PinholeRoomState,
    street: PinholeStreet,
    text: PinholeRoomText,
    colors: PinholeRoomColors,
    sounds: SoundPlayer,
    live: Painter?,
    action: PinholeAction,
    onOpenRequest: () -> Unit,
    onNotNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    reducedMotion: Boolean = rememberReducedMotion(),
    onTouch: () -> Unit = {},
) {
    SideEffect { state.reducedMotion = reducedMotion }
    // A preview is a still of the state it was given, and its renderer pumps frames.
    if (!LocalInspectionMode.current) FrameLoop(state, sounds)
    val grown by remember(state) { derivedStateOf { pinholeGrow(state.tau) > .75f } }
    RequestSystemBarIcons(navigationDarkIcons = if (grown) false else null)
    var spoken by remember { mutableStateOf("") }
    LaunchedEffect(state, text, sounds) {
        val listener: (PinholeEvent) -> Unit = { event ->
            when (event) {
                PinholeEvent.Grab -> sounds.play(Sound.PinholeGrab)
                PinholeEvent.Thumb -> sounds.play(Sound.PinholeThumb)
                PinholeEvent.Turn -> sounds.play(Sound.PinholeTurn)
                PinholeEvent.Found -> sounds.play(Sound.PinholeFound)
                PinholeEvent.Shut -> sounds.play(Sound.PinholeShut)
                is PinholeEvent.Say -> {
                    val words = text.said(event.words, state)
                    // Only a change is read out: a space, which isn't spoken, tells a repeat apart.
                    spoken = if (words == spoken) "$words\u00A0" else words
                }
            }
        }
        state.onEvent = listener
        try {
            awaitCancellation()
        } catch (cancelled: CancellationException) {
            if (state.onEvent === listener) state.onEvent = null
            throw cancelled
        }
    }
    val request by rememberUpdatedState(onOpenRequest)
    val notNow by rememberUpdatedState(onNotNow)
    val settings by rememberUpdatedState(onOpenSettings)
    val button by rememberUpdatedState(action)
    val touched by rememberUpdatedState(onTouch)
    val presses =
        remember(state) {
            PinholePresses(
                touch = { touched() },
                open = { opened -> if (opened) request() },
                action = {
                    if (button == PinholeAction.Settings) settings()
                    else if (state.open()) request()
                },
                notNow = {
                    state.refused()
                    notNow()
                },
            )
        }

    val lines = cardLines(text)
    val scroll = rememberScrollState()
    // Once the room has grown over the page, a screen reader mustn't find the words under it.
    val pageUp by remember(state) { derivedStateOf { pinholeGrow(state.tau) < .3f } }
    fun page() = if (pageUp) Modifier else Modifier.clearAndSetSemantics {}
    SubcomposeLayout(modifier.background(colors.background)) { constraints ->
        val width = constraints.maxWidth.toDp()
        val height = constraints.maxHeight.toDp()
        val wide = isWideStage(width, height)
        val column = (PinholeLayout.wordsWidth(width.value, wide) + 32).dp.roundToPx()
        val words =
            Constraints(minWidth = column.coerceAtLeast(0), maxWidth = column.coerceAtLeast(0))
        val headerRoom = PinholeLayout.headerRoom(height.value, bottomInset.value, wide, lines)
        val header =
            subcompose("header") { Box(page()) { PinholeHeader(state, text, colors, scroll) } }
                .first()
                .measure(words.copy(maxHeight = headerRoom.dp.roundToPx()))
        val finds =
            subcompose("finds") { Box(page()) { PinholeFinds(text, colors) } }
                .first()
                .measure(words)
        val layout =
            PinholeLayout(
                width = width.value,
                height = height.value,
                bottomInset = bottomInset.value,
                headerBottom = header.height.toDp().value,
                wide = wide,
                // The block and the room's own gap under it.
                findsHeight = finds.height.toDp().value + 16,
                lines = lines,
            )
        val room =
            subcompose("room") {
                    PinholeStage(
                        state,
                        layout,
                        street,
                        text,
                        colors,
                        live,
                        action,
                        presses,
                        spoken,
                        scroll,
                        pageUp,
                    )
                }
                .first()
                .measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            header.place(0, 0)
            if (layout.finds) finds.place(0, layout.findsTop.dp.roundToPx())
            room.place(0, 0)
        }
    }
}

private fun PinholeRoomText.said(words: PinholeSpoken, state: PinholeRoomState) =
    when (words) {
        PinholeSpoken.LettingIn -> spokenLettingIn
        PinholeSpoken.On ->
            when {
                state.source == PinholeSource.Live -> "$liveTitle. $liveDetail"
                state.cameraFailed -> spokenStreet
                else -> spokenOn
            }
        PinholeSpoken.Covered -> spokenCovered
        PinholeSpoken.Off -> spokenOff
        PinholeSpoken.Refused -> spokenRefused
        PinholeSpoken.Blocked -> spokenBlocked
        PinholeSpoken.Stopped -> spokenStopped
    }

@Composable
private fun FrameLoop(state: PinholeRoomState, sounds: SoundPlayer) {
    val ambience = remember(sounds) { PinholeAmbience(sounds) }
    DisposableEffect(ambience) { onDispose { ambience.stop() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The system's dialog pauses the screen, and the cover still has to settle behind it.
    val asking by
        remember(state) { derivedStateOf { state.gate == PinholeGate.Ajar && state.dir > 0 } }
    LaunchedEffect(state, lifecycle, asking, ambience) {
        val from = if (asking) Lifecycle.State.STARTED else Lifecycle.State.RESUMED
        lifecycle.repeatOnLifecycle(from) {
            var last = 0L
            try {
                while (true) {
                    ambience.follow(state)
                    if (state.settled) {
                        val seen = state.wake
                        snapshotFlow { state.wake }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing, so a stall can't jump the room.
                        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                        last = now
                        state.step(dt)
                    }
                }
            } finally {
                ambience.hush()
            }
        }
    }
}

private class PinholeAmbience(private val sounds: SoundPlayer) {
    private val noise = sounds.loop(Sound.PinholeStreetNoise, 0f)
    private var nextBird = 0f

    fun follow(state: PinholeRoomState) {
        val heard = if (state.source == PinholeSource.Street) state.light * state.streetPace else 0f
        noise.setVolume(heard * (.8f + .2f * sin(state.streetTime * .7f)))
        if (heard > .3f && state.streetTime > nextBird) {
            nextBird = state.streetTime + 1.8f + Random.nextFloat() * 3
            sounds.play(if (Random.nextBoolean()) Sound.PinholeBird1 else Sound.PinholeBird2)
        }
    }

    fun hush() = noise.setVolume(0f)

    fun stop() = noise.stop()
}

private class PinholePresses(
    val touch: () -> Unit,
    val open: (Boolean) -> Unit,
    val action: () -> Unit,
    val notNow: () -> Unit,
)

@Composable
private fun PinholeStage(
    state: PinholeRoomState,
    layout: PinholeLayout,
    street: PinholeStreet,
    text: PinholeRoomText,
    colors: PinholeRoomColors,
    live: Painter?,
    action: PinholeAction,
    presses: PinholePresses,
    spoken: String,
    scroll: ScrollState,
    pageUp: Boolean,
) {
    val density = LocalDensity.current.density
    // A preview draws one frame, before any effect could paint.
    if (LocalInspectionMode.current) {
        remember(layout) {
            street.paintNow(layout.width, layout.height, density)
            street.paintSpritesNow(layout, density)
            true
        }
    }
    LaunchedEffect(street, layout, density) {
        state.layout = layout
        state.stage(layout.width, layout.height)
    }
    // Keyed by what is painted: each measure makes a new layout, and would restart the paint.
    LaunchedEffect(street, layout.width, layout.height, density) {
        street.paint(layout.width, layout.height, density)
    }
    LaunchedEffect(street, street.key(layout, density)) { street.paintSprites(layout, density) }
    val picture = rememberGraphicsLayer()
    val words = controlText(layout, text, action)
    val current by rememberUpdatedState(layout)
    val viewfinder by
        remember(state) {
            derivedStateOf {
                pinholeSmooth(PinholeTimeline.WordsFrom, PinholeTimeline.WordsTo, state.tau) > .5f
            }
        }
    // A camera that has dropped out is not claimed to be on.
    val pictured by
        remember(state) {
            derivedStateOf { state.source != PinholeSource.Live || state.picture > .5f }
        }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(state, scroll) { pinholePresses(state, { current }, presses, scroll) }
            .drawBehind {
                drawPinholeRoom(state, layout, street, live, picture)
                drawPinholeControls(state, layout, colors, words)
            },
    ) {
        if (pageUp) {
            Box(
                Modifier.over(layout.notNow).semantics {
                    role = Role.Button
                    contentDescription = text.notNow
                    onClick {
                        presses.touch()
                        presses.notNow()
                        true
                    }
                },
            )
            Box(
                Modifier.over(layout.action).semantics {
                    role = Role.Button
                    contentDescription =
                        if (action == PinholeAction.Settings) text.openSettings else text.allow
                    onClick {
                        presses.touch()
                        presses.action()
                        true
                    }
                },
            )
        }
        if (viewfinder && pictured) {
            Box(
                Modifier.over(layout.result).semantics {
                    contentDescription =
                        if (state.source == PinholeSource.Live) {
                            "${text.liveTitle}. ${text.liveDetail}"
                        } else {
                            "${text.treeName}, ${text.treeDetail}, ${text.treeMatch}"
                        }
                },
            )
        }
        Box(
            Modifier.over(Rect(layout.hole - Offset(36f, 36f), layout.hole + Offset(36f, 36f)))
                .semantics {
                    role = Role.Switch
                    contentDescription = text.hole
                    toggleableState = ToggleableState(state.isOn)
                    onClick {
                        presses.touch()
                        presses.open(state.toggle())
                        true
                    }
                },
        )
        BasicText(
            spoken,
            Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = TextStyle(color = Color.Transparent),
        )
    }
}

private fun Modifier.over(rect: Rect) =
    absoluteOffset(rect.left.dp, rect.top.dp).size(rect.width.dp, rect.height.dp)

private suspend fun PointerInputScope.pinholePresses(
    state: PinholeRoomState,
    layout: () -> PinholeLayout,
    presses: PinholePresses,
    scroll: ScrollState,
) {
    awaitEachPress { down ->
        down.consume()
        // The scripted finger lets go before this one is weighed.
        presses.touch()
        val room = layout()
        fun inDp(position: Offset) = position / density
        val at = inDp(down.position)
        // A finger on nothing must not keep the next one off the hole, the cover or a button.
        val onControl = { position: Offset -> state.hasControlAt(inDp(position), layout()) }
        when {
            state.onCover(at, room) && state.dragStart(at.x, down.uptimeMillis) ->
                hold(
                    down,
                    move = { position, time -> state.dragTo(inDp(position).x, time) },
                    end = { presses.open(state.dragEnd(it.time, cancelled = !it.completed)) },
                )
            state.onHole(at, room) && state.thumbDown(down.uptimeMillis) ->
                hold(down) { presses.open(state.thumbUp(it.time, cancelled = !it.completed)) }
            // The stage lies over the words, so it scrolls them itself.
            scroll.maxValue > 0 && pinholeGrow(state.tau) < .3f && room.header.contains(at) -> {
                var last = down.position.y
                var travelled = 0f
                val lift =
                    follow(down.id, yieldsTo = onControl) { position, _ ->
                        travelled += abs(last - position.y)
                        scroll.dispatchRawDelta(last - position.y)
                        last = position.y
                    }
                if (!lift.gaveWay && travelled < viewConfiguration.touchSlop) state.hurry()
            }
            else -> {
                val onAction = state.onPage(room.action, at)
                val onNotNow = state.onPage(room.notNow, at)
                val lift = follow(down.id, yieldsTo = { !onAction && !onNotNow && onControl(it) })
                if (!lift.completed) return@awaitEachPress
                val last = inDp(lift.position)
                when {
                    onAction -> if (room.action.contains(last)) presses.action()
                    onNotNow -> if (room.notNow.contains(last)) presses.notNow()
                    else -> state.hurry()
                }
            }
        }
    }
}

private fun PinholeRoomState.onCover(at: Offset, room: PinholeLayout) =
    canDrag &&
        (at - room.hole - Offset(cover * PinholeSizes.Slide, 0f)).getDistance() < PinholeSizes.Grip

private fun PinholeRoomState.onHole(at: Offset, room: PinholeLayout) =
    canPress && (at - room.hole).getDistance() < PinholeSizes.HoleGrip

private fun PinholeRoomState.onPage(button: Rect, at: Offset) =
    pinholeGrow(tau) < .3f && button.contains(at)

private fun PinholeRoomState.hasControlAt(at: Offset, room: PinholeLayout) =
    onCover(at, room) || onHole(at, room) || onPage(room.action, at) || onPage(room.notNow, at)

// Not awaitEachGesture, which takes no new press until every finger has lifted.
private suspend fun PointerInputScope.awaitEachPress(
    press: suspend AwaitPointerEventScope.(PointerInputChange) -> Unit,
): Unit = awaitPointerEventScope {
    while (true) {
        awaitPointerEvent()
        // The event that ended a press may hold the finger it gave way to.
        while (true) {
            press(currentEvent.changes.firstOrNull { it.changedToDown() } ?: break)
        }
    }
}

private class PinholeLift(
    val position: Offset,
    val time: Long,
    val completed: Boolean,
    val gaveWay: Boolean = false,
)

// Ends the press also when the touch input is restarted under the finger.
private suspend fun AwaitPointerEventScope.hold(
    down: PointerInputChange,
    move: (Offset, Long) -> Unit = { _, _ -> },
    end: (PinholeLift) -> Unit,
) {
    var lift = PinholeLift(down.position, down.uptimeMillis, completed = false)
    try {
        lift = follow(down.id, move = move)
    } finally {
        end(lift)
    }
}

private suspend fun AwaitPointerEventScope.follow(
    id: PointerId,
    yieldsTo: (Offset) -> Boolean = { false },
    move: (Offset, Long) -> Unit = { _, _ -> },
): PinholeLift {
    var last = currentEvent.changes.first { it.id == id }
    // Not drag(), which carries on with another finger when this one lifts.
    while (true) {
        val changes = awaitPointerEvent().changes
        if (changes.any { it.changedToDown() && yieldsTo(it.position) }) {
            return PinholeLift(last.position, last.uptimeMillis, completed = false, gaveWay = true)
        }
        val change = changes.firstOrNull { it.id == id }
        if (change == null) return PinholeLift(last.position, last.uptimeMillis, completed = false)
        last = change
        val up = change.changedToUpIgnoreConsumed()
        if (!up && !change.positionChangedIgnoreConsumed()) continue
        val taken = change.isConsumed
        if (!up && !taken) move(change.position, change.uptimeMillis)
        change.consume()
        if (up || taken) {
            return PinholeLift(change.position, change.uptimeMillis, completed = !taken)
        }
    }
}

// The card's lines are as tall as the reader's text size makes them.
@Composable
private fun cardLines(text: PinholeRoomText): PinholeCardLines {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density, text.treeName, text.treeDetail) {
        val title = measurer.measure(text.treeName, CardTitle, maxLines = 1)
        val detail = measurer.measure(text.treeDetail, CardDetail, maxLines = 1)
        with(density) {
            pinholeCardLines(
                title.size.height.toDp().value,
                title.firstBaseline.toDp().value,
                detail.size.height.toDp().value,
                detail.firstBaseline.toDp().value,
            )
        }
    }
}

private val CardTitle = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight(700))
private val CardDetail = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight(400))

// Large text would cut a button's label short, so the label shrinks, at most by half.
internal fun TextMeasurer.fitToWidth(
    words: String,
    style: TextStyle,
    maxWidth: Int,
): TextLayoutResult {
    fun at(size: Float) =
        measure(
            words,
            style.copy(fontSize = style.fontSize * size),
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = maxWidth),
        )
    for (step in 20 downTo 11) {
        val line = at(step / 20f)
        if (!line.isLineEllipsized(0)) return line
    }
    return at(.5f)
}

@Composable
private fun controlText(
    layout: PinholeLayout,
    text: PinholeRoomText,
    action: PinholeAction,
): PinholeControlText {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density, layout.notNow, layout.action, layout.result, text, action) {
        fun line(words: String, style: TextStyle, width: Float) =
            measurer.measure(
                words,
                style,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints =
                    Constraints(
                        maxWidth = with(density) { width.dp.roundToPx() }.coerceAtLeast(0),
                    ),
            )
        fun line(words: String, size: Float, weight: Int, width: Float) =
            line(words, TextStyle(fontSize = size.sp, fontWeight = FontWeight(weight)), width)
        fun button(words: String, weight: Int, width: Float) =
            measurer.fitToWidth(
                words,
                TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight(weight)),
                with(density) { (width - 8).dp.roundToPx() }.coerceAtLeast(0),
            )
        val card = layout.result.width
        val match = line(text.treeMatch, 13.5f, 700, card / 3)
        val matchWidth = with(density) { match.size.width.toDp().value }
        PinholeControlText(
            notNow = button(text.notNow, 600, layout.notNow.width),
            action =
                button(
                    if (action == PinholeAction.Settings) text.openSettings else text.allow,
                    650,
                    layout.action.width,
                ),
            name = line(text.treeName, CardTitle, card - 62 - 24 - matchWidth),
            detail = line(text.treeDetail, CardDetail, card - 62 - 12),
            match = match,
            liveTitle = line(text.liveTitle, CardTitle, card - 32),
            liveDetail = line(text.liveDetail, CardDetail, card - 32),
            holdToCover = line(text.holdToCover, 12f, 600, layout.width - layout.hole.x - 48),
            tapToTurnOff = line(text.tapToTurnOff, 11.5f, 400, layout.width - layout.hole.x - 48),
        )
    }
}

private fun Modifier.graphicsAlpha(alpha: () -> Float) = graphicsLayer { this.alpha = alpha() }

private fun words(size: Float, weight: Int, color: Color) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight(weight))

@Composable
private fun PinholeHeader(
    state: PinholeRoomState,
    text: PinholeRoomText,
    colors: PinholeRoomColors,
    scroll: ScrollState,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Canvas(Modifier.size(20.dp, 34.dp)) {
                drawIntoCanvas {
                    val g = Canvas2D(it, size.width.toInt(), size.height.toInt())
                    g.scale(density, density)
                    g.fillStyle = colors.accent
                    g.beginPath()
                    g.moveTo(6f, 13f)
                    g.quadraticCurveTo(15f, 22f, 6f, 33f)
                    g.quadraticCurveTo(-3f, 22f, 6f, 13f)
                    g.fill()
                }
            }
            BasicText(
                text.brand,
                Modifier.paddingFromBaseline(top = 29.dp),
                style = words(14.5f, 700, colors.ink),
                maxLines = 1,
            )
            BasicText(
                text.place,
                Modifier.weight(1f).padding(start = 8.dp).paddingFromBaseline(top = 29.dp),
                style = words(12.5f, 500, colors.muted).copy(textAlign = TextAlign.End),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
        }
        BasicText(
            text.title,
            Modifier.paddingFromBaseline(top = 30.dp),
            style = words(23f, 750, colors.ink),
        )
        // Both wordings are laid out, so the change between them moves nothing.
        Box(Modifier.paddingFromBaseline(top = 16.dp)) {
            val asking = state.words == PinholeWords.Ask
            fun readIf(used: Boolean) = if (used) Modifier else Modifier.clearAndSetSemantics {}
            val body = words(13.5f, 400, colors.muted).copy(lineHeight = 18.sp)
            BasicText(
                text.body,
                readIf(asking).graphicsAlpha { 1 - pinholeSmooth(0f, .5f, state.deniedText) },
                style = body,
            )
            BasicText(
                when (state.otherWords) {
                    PinholeWords.Stopped -> text.stopped
                    PinholeWords.Settings -> text.blocked
                    else -> text.off
                },
                readIf(!asking).graphicsAlpha { pinholeSmooth(.5f, 1f, state.deniedText) },
                style = body,
            )
        }
    }
}

@Composable
private fun PinholeFinds(text: PinholeRoomText, colors: PinholeRoomColors) {
    // Beside the leaf, large words have too little width to stay whole.
    val stacked = LocalDensity.current.fontScale > 1.5f
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        BasicText(
            text.findsTitle,
            Modifier.padding(start = 2.dp).paddingFromBaseline(top = 16.dp, bottom = 12.dp),
            style = words(13.5f, 650, colors.ink),
        )
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            text.finds.forEachIndexed { i, find ->
                val shape = RoundedCornerShape(14.dp)
                val chip =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 58.dp)
                        .background(colors.card, shape)
                        .border(1.dp, colors.line, shape)
                if (stacked) {
                    Column(chip) {
                        FindLeaf(i, Modifier.size(40.dp, 48.dp))
                        FindWords(find, colors, Modifier.padding(start = 10.dp))
                    }
                } else {
                    Row(chip) {
                        FindLeaf(i, Modifier.size(40.dp, 58.dp))
                        FindWords(find, colors, Modifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun FindLeaf(index: Int, modifier: Modifier) {
    Canvas(modifier) {
        drawIntoCanvas {
            val g = Canvas2D(it, size.width.toInt(), size.height.toInt())
            g.scale(density, density)
            g.pinholeLeaf(
                22f,
                29f,
                PinholeControlColors.Finds[index % PinholeControlColors.Finds.size],
                PinholeLeaf.entries[index % 3],
            )
        }
    }
}

@Composable
private fun FindWords(find: PinholeFind, colors: PinholeRoomColors, modifier: Modifier) {
    Column(modifier.padding(end = 6.dp, bottom = 10.dp)) {
        BasicText(
            find.name,
            Modifier.paddingFromBaseline(top = 28.dp),
            style = words(12.5f, 600, colors.ink),
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
        )
        BasicText(
            find.day,
            Modifier.paddingFromBaseline(top = 12.dp),
            style = words(11f, 400, colors.muted),
            maxLines = 1,
        )
    }
}

private val PreviewText =
    PinholeRoomText(
        brand = "Treeline",
        place = "Maple St, Burlington VT",
        title = "What tree is that?",
        body =
            "Let some light in and Treeline names the tree in front of you. Nothing is recorded.",
        off = "The camera is off, so the room stays dark. Slide the cover any time.",
        blocked =
            "The camera is off for this app. Turn it on in your phone’s settings to let the " +
                "light in.",
        stopped = "The camera stopped, so the room went dark.",
        findsTitle = "Recent finds",
        finds =
            listOf(
                PinholeFind("Red oak", "Tue"),
                PinholeFind("Ginkgo", "Sun"),
                PinholeFind("River birch", "Oct 4"),
            ),
        notNow = "Not now",
        allow = "Allow camera",
        openSettings = "Open settings",
        hole = "Camera",
        holdToCover = "Hold to cover",
        tapToTurnOff = "Tap to turn off",
        treeName = "Sugar maple",
        treeDetail = "Acer saccharum · about 60 years old",
        treeMatch = "96%",
        liveTitle = "Your camera is on",
        liveDetail = "Treeline would name the tree here",
        spokenLettingIn = "Letting the light in",
        spokenOn = "Camera on. Sugar maple, 96 percent match",
        spokenStreet = "Camera off. Drawn street: sugar maple, 96 percent match",
        spokenCovered = "Camera covered. Lift to turn it back on",
        spokenOff = "Camera off",
        spokenRefused = "Camera is off. Slide the cover any time.",
        spokenBlocked =
            "The camera is off for this app. Turn it on in your phone’s settings to let the " +
                "light in.",
        spokenStopped = "The camera stopped, so the room went dark.",
    )

@Composable
private fun PinholeRoomPreview(tau: Float, colors: PinholeRoomColors) {
    val state = remember {
        PinholeRoomState().apply {
            if (tau > 0) {
                open()
                repeat((tau * 600).roundToInt()) { if (this.tau < tau) step(1f / 60) }
            }
        }
    }
    PinholeRoom(
        state = state,
        street = remember { PinholeStreet() },
        text = PreviewText,
        colors = colors,
        sounds = SilentSoundPlayer,
        live = null,
        action = PinholeAction.Allow,
        onOpenRequest = {},
        onNotNow = {},
        onOpenSettings = {},
        reducedMotion = false,
    )
}

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomShutLightPreview() = PinholeRoomPreview(0f, PinholeRoomColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomShutDarkPreview() = PinholeRoomPreview(0f, PinholeRoomColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomWideHoleLightPreview() = PinholeRoomPreview(1.05f, PinholeRoomColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomWideHoleDarkPreview() = PinholeRoomPreview(1.05f, PinholeRoomColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomTurningLightPreview() = PinholeRoomPreview(3.9f, PinholeRoomColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomTurningDarkPreview() = PinholeRoomPreview(3.9f, PinholeRoomColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomOpenLightPreview() =
    PinholeRoomPreview(PinholeTimeline.End, PinholeRoomColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PinholeRoomOpenDarkPreview() =
    PinholeRoomPreview(PinholeTimeline.End, PinholeRoomColors.Dark)

@Preview(widthDp = 780, heightDp = 360)
@Composable
private fun PinholeRoomShutWidePreview() = PinholeRoomPreview(0f, PinholeRoomColors.Light)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun PinholeRoomOpenWidePreview() =
    PinholeRoomPreview(PinholeTimeline.End, PinholeRoomColors.Light)

@Preview(widthDp = 780, heightDp = 360)
@Composable
private fun PinholeRoomWideHoleWideDarkPreview() = PinholeRoomPreview(1.05f, PinholeRoomColors.Dark)
