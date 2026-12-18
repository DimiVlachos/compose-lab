package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.ui.CloudSteamScreenColors
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal val CloudSteamSounds =
    setOf(
        Sound.CloudHiss,
        Sound.CloudSafe,
        Sound.CloudDone,
        Sound.CloudStart,
        Sound.CloudRain,
        Sound.CloudDrip,
    )

internal data class CloudSteamScreenText(
    val strip: CloudSteamText,
    val time: String,
    val title: String,
    val initials: String,
    val grid: String,
    val backUp: String,
    val freeUp: String,
    val restore: String,
    val startOver: String,
    val tabs: List<String>,
    val backingUp: String,
    val backedUp: String,
    val freed: String,
    val restoring: String,
    val restored: String,
    val allSafe: String,
    val startedOver: String,
) {
    fun pill(p: CloudPill) =
        when (p) {
            CloudPill.BackUp -> backUp
            CloudPill.FreeUp -> freeUp
            CloudPill.Restore -> restore
            CloudPill.StartOver -> startOver
        }

    fun say(s: CloudSay) =
        when (s) {
            CloudSay.BackingUp -> backingUp
            CloudSay.BackedUp -> backedUp
            CloudSay.Freed -> freed
            CloudSay.Restoring -> restoring
            CloudSay.Restored -> restored
            CloudSay.AllSafe -> allSafe
            CloudSay.StartedOver -> startedOver
        }
}

// Where the cloud and the pill are, in the library's dp, for the script's fingertip.
@Stable
internal class CloudSteamPlaces {
    var cloud = Offset.Zero
    var pill = Offset.Zero
}

@Composable
internal fun CloudSteamLibrary(
    state: CloudSteamState,
    text: CloudSteamScreenText,
    colors: CloudSteamScreenColors,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
    artwork: CloudSteamArtwork = remember { CloudSteamArtwork() },
    places: CloudSteamPlaces = remember { CloudSteamPlaces() },
    onTouch: () -> Unit = {},
) {
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val painter = remember { CloudSteamPainter() }
    val dark = colors === CloudSteamScreenColors.Dark

    // Cleared first, as the prototype's say() does, so the same words twice are heard twice.
    var said by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf("") }
    var sayings by remember { mutableIntStateOf(0) }
    LaunchedEffect(sayings) {
        if (sayings == 0) return@LaunchedEffect
        said = ""
        delay(30)
        said = pending
    }
    LaunchedEffect(state, sounds, text) {
        val listener: (CloudSteamEvent) -> Unit = { event ->
            when (event) {
                is CloudSteamEvent.Say -> {
                    pending = text.say(event.what)
                    sayings++
                }
                CloudSteamEvent.Start -> sounds.play(Sound.CloudStart)
                is CloudSteamEvent.Safe -> sounds.play(Sound.CloudSafe, rate = event.rate)
                CloudSteamEvent.Done -> sounds.play(Sound.CloudDone)
                CloudSteamEvent.Rain -> sounds.play(Sound.CloudRain)
                is CloudSteamEvent.Drip ->
                    sounds.play(Sound.CloudDrip, volume = event.volume, rate = event.rate)
            }
        }
        state.onEvent = listener
        try {
            awaitCancellation()
        } finally {
            if (state.onEvent === listener) state.onEvent = null
        }
    }
    val hiss = remember(sounds) { sounds.loop(Sound.CloudHiss, 0f) }
    DisposableEffect(hiss) { onDispose { hiss.stop() } }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            try {
                while (true) {
                    if (state.settled) {
                        hiss.setVolume(0f)
                        val seen = state.version
                        snapshotFlow { state.version }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing, so a stall can't jump the steam.
                        var left = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                        last = now
                        if (left <= 0f) state.step(0f)
                        while (left > 1e-6f) {
                            val h = minOf(left, 1f / 60f)
                            state.step(h)
                            left -= h
                        }
                    }
                    hiss.setVolume(state.hiss)
                }
            } finally {
                hiss.setVolume(0f)
            }
        }
    }

    val root = remember { Holder() }
    val grid = remember { Holder() }
    val cloud = remember { Holder() }
    fun local(it: LayoutCoordinates): Offset? {
        val r = root.coords ?: return null
        if (!r.isAttached || !it.isAttached) return null
        return r.localPositionOf(it, Offset.Zero) / density.density
    }
    fun relayout() {
        val r = root.coords ?: return
        val g = grid.coords ?: return
        val c = cloud.coords ?: return
        val go = local(g) ?: return
        val co = local(c) ?: return
        val d = density.density
        state.layout(
            r.size.width / d,
            r.size.height / d,
            go.x,
            go.y,
            g.size.width / d,
            g.size.height / d,
            co.x + c.size.width / d / 2,
            co.y + c.size.height / d / 2,
        )
        places.cloud = Offset(co.x + c.size.width / d / 2, co.y + c.size.height / d / 2)
    }
    LaunchedEffect(state.version, dark, density.density) {
        artwork.build(state, density.density, colors.muted)
        state.updateShape()
    }

    val badgeStyle =
        TextStyle(
            color = CloudSteamScreenColors.BadgeInk,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
        )
    val one = remember(density.fontScale) { Density(1f, density.fontScale) }
    val badges = remember(measurer, one) { HashMap<Int, TextLayoutResult>() }
    val badge: (Int) -> TextLayoutResult = { n ->
        badges.getOrPut(n) { measurer.measure(n.toString(), badgeStyle, density = one) }
    }
    val cloudFocus = remember { FocusRequester() }
    var cloudFocused by remember { mutableStateOf(false) }
    val touched by rememberUpdatedState(onTouch)

    Layout(
        modifier =
            modifier
                .background(colors.background)
                .onGloballyPositioned {
                    root.coords = it
                    relayout()
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        touched()
                    }
                },
        content = {
            Column(Modifier.fillMaxWidth()) {
                Status(text.time, colors)
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicText(
                        text.title,
                        Modifier.weight(1f),
                        style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight(750)),
                        color = { colors.ink },
                        maxLines = 1,
                    )
                    state.version
                    val label = text.strip.cloudLabel(state)
                    Box(
                        Modifier.size(52.dp, 46.dp)
                            .onGloballyPositioned {
                                cloud.coords = it
                                relayout()
                            }
                            .pointerInput(state) { cloudGesture(state) { touched() } }
                            .drawBehind { if (cloudFocused) focusRing(colors.accent, 12.dp) }
                            .focusRequester(cloudFocus)
                            .onKeyEvent {
                                val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                                if (
                                    (enter || it.key == Key.Spacebar) &&
                                        it.type == KeyEventType.KeyUp
                                ) {
                                    onTouch()
                                    state.cloudAction()
                                    true
                                } else false
                            }
                            .onFocusChanged { cloudFocused = it.isFocused }
                            .focusable()
                            .semantics {
                                role = Role.Button
                                contentDescription = label
                                testTag = "cloud"
                                onClick {
                                    onTouch()
                                    state.cloudAction()
                                    true
                                }
                            },
                    )
                    Avatar(text.initials)
                }
                Strip(state, text, colors, measurer, places, cloudFocus, root, onTouch)
                Box(
                    Modifier.fillMaxWidth()
                        .weight(1f)
                        .onGloballyPositioned {
                            grid.coords = it
                            relayout()
                        }
                        .semantics {
                            role = Role.Image
                            contentDescription = text.grid
                        },
                )
            }
            Canvas(Modifier.fillMaxSize().graphicsLayer {}.clearAndSetSemantics {}) {
                state.frame
                with(painter) { drawLibrary(state, artwork, colors, dark, badge) }
            }
            Tabs(text.tabs, colors)
            Box(
                Modifier.size(1.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                    if (said.isNotEmpty()) contentDescription = said
                },
            )
        },
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val tabs = measurables[2].measure(Constraints(minWidth = w, maxWidth = w))
        val top = (h - tabs.height).coerceAtLeast(0)
        val column = measurables[0].measure(Constraints.fixed(w, top))
        val canvas = measurables[1].measure(Constraints.fixed(w, h))
        val live = measurables[3].measure(Constraints())
        layout(w, h) {
            column.place(0, 0)
            canvas.place(0, 0)
            tabs.place(0, top)
            live.place(0, 0)
        }
    }
}

private suspend fun PointerInputScope.cloudGesture(state: CloudSteamState, onTouch: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        onTouch()
        state.pressStart(down.position.x / density, down.position.y / density)
        down.consume()
        var ended = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                state.pressMove(change.position.x / density, change.position.y / density)
                change.consume()
                if (!change.pressed) {
                    state.pressEnd()
                    ended = true
                    return@awaitEachGesture
                }
            }
        } finally {
            if (!ended) state.pressCancel()
        }
    }
}

@Composable
private fun Status(time: String, colors: CloudSteamScreenColors) {
    Row(
        Modifier.fillMaxWidth()
            .height(30.dp)
            .padding(start = 22.dp, end = 22.dp, top = 12.dp)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            time,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight(650)),
            color = { colors.ink },
        )
        Canvas(Modifier.size(22.dp, 10.dp).graphicsLayer { alpha = .8f }) {
            val s = 1.5.dp.toPx()
            drawRoundRect(
                colors.ink,
                Offset(s / 2, s / 2),
                Size(size.width - s, size.height - s),
                CornerRadius(3.dp.toPx()),
                style = Stroke(s),
            )
            drawRoundRect(
                colors.ink,
                Offset(s * 2, s * 2),
                Size(size.width - s * 3 - 5.dp.toPx(), size.height - s * 4),
                CornerRadius(1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun Avatar(initials: String) {
    Box(
        Modifier.size(32.dp)
            .drawBehind {
                // CSS's 140deg: the gradient line runs from the top left to the bottom right,
                // 40 degrees past straight down.
                val dx = .643f * size.width / 2
                val dy = .766f * size.height / 2
                val k = (.643f * size.width + .766f * size.height) / 2 / (size.width / 2)
                drawCircle(
                    Brush.linearGradient(
                        listOf(CloudSteamScreenColors.AvatarFrom, CloudSteamScreenColors.AvatarTo),
                        start = center - Offset(dx, dy) * k,
                        end = center + Offset(dx, dy) * k,
                    ),
                )
            }
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            initials,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = { CloudSteamScreenColors.AvatarInk },
        )
    }
}

@Composable
private fun Strip(
    state: CloudSteamState,
    text: CloudSteamScreenText,
    colors: CloudSteamScreenColors,
    measurer: androidx.compose.ui.text.TextMeasurer,
    places: CloudSteamPlaces,
    cloudFocus: FocusRequester,
    root: Holder,
    onTouch: () -> Unit,
) {
    state.version
    Row(
        Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(colors.card, RoundedCornerShape(14.dp))
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text.strip.title(state),
                style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight(650)),
                color = { colors.ink },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text.strip.sub(state),
                style = TextStyle(fontSize = 12.5.sp),
                color = { colors.muted },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Pill(state.pill, state, text, colors, measurer, places, cloudFocus, root, onTouch)
    }
}

@Composable
private fun Pill(
    model: PillModel,
    state: CloudSteamState,
    text: CloudSteamScreenText,
    colors: CloudSteamScreenColors,
    measurer: androidx.compose.ui.text.TextMeasurer,
    places: CloudSteamPlaces,
    cloudFocus: FocusRequester,
    root: Holder,
    onTouch: () -> Unit,
) {
    val density = LocalDensity.current
    val gone = model.label == null
    var label by remember { mutableStateOf(model.label?.let(text::pill) ?: "") }
    var older by remember { mutableStateOf("") }
    var ghost by remember { mutableStateOf(model.ghost) }
    val swap = remember { Animatable(1f) }
    val style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val next = model.label?.let(text::pill)
    LaunchedEffect(next, model.ghost) {
        if (next == null) return@LaunchedEffect
        ghost = model.ghost
        if (next == label) return@LaunchedEffect
        older = label
        label = next
        if (state.reducedMotion || older.isEmpty()) {
            swap.snapTo(1f)
        } else {
            swap.snapTo(0f)
            swap.animateTo(1f, tween((PillMs * .6f).roundToInt(), easing = PillEasing))
        }
    }
    val labelW = measurer.measure(label, style, density = density).size.width / density.density
    val width by animateFloatAsState(labelW + 28 - if (ghost) 16 else 0, pillSpec(state))
    val ghostT by animateFloatAsState(if (ghost) 1f else 0f, pillSpec(state))
    val goneT by animateFloatAsState(if (gone) 1f else 0f, pillSpec(state))
    var focused by remember { mutableStateOf(false) }
    // Read as the pill goes, before its focus target leaves and clears focused.
    val handOff = remember(gone) { gone && focused }
    LaunchedEffect(handOff) { if (handOff) cloudFocus.requestFocus() }
    Box(
        Modifier.layout { m, _ ->
                val w = width.dp.roundToPx()
                val h = 36.dp.roundToPx()
                val p = m.measure(Constraints.fixed(w, h))
                layout(w, h) { p.place(0, 0) }
            }
            .graphicsLayer {
                alpha = 1 - goneT
                scaleX = 1 - .3f * goneT
                scaleY = 1 - .3f * goneT
            }
            .drawBehind {
                drawRoundRect(
                    lerp(colors.accent, colors.accent.copy(alpha = 0f), ghostT),
                    cornerRadius = CornerRadius(size.height / 2),
                )
                if (focused) focusRing(colors.accent, (size.height / 2).toDp())
            }
            .onGloballyPositioned {
                val r = root.coords ?: return@onGloballyPositioned
                if (!r.isAttached || !it.isAttached) return@onGloballyPositioned
                val p = r.localPositionOf(it, Offset.Zero) / density.density
                places.pill =
                    Offset(
                        p.x + it.size.width / density.density / 2,
                        p.y + it.size.height / density.density / 2,
                    )
            }
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (gone) Modifier.clearAndSetSemantics {}
                else
                // A text button: no ripple.
                Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                        ) {
                            onTouch()
                            state.pillAction()
                        }
                        .semantics {
                            contentDescription = label
                            testTag = "pill"
                        },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val ink = { lerp(colors.accentInk, colors.accent, ghostT) }
        if (older.isNotEmpty()) {
            BasicText(
                older,
                Modifier.graphicsLayer { alpha = 1 - swap.value }.clearAndSetSemantics {},
                style = style,
                color = ink,
                maxLines = 1,
                softWrap = false,
            )
        }
        BasicText(
            label,
            Modifier.graphicsLayer { alpha = swap.value }.clearAndSetSemantics {},
            style = style,
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Tabs(labels: List<String>, colors: CloudSteamScreenColors) {
    Row(
        Modifier.fillMaxWidth()
            .background(colors.background)
            .drawBehind { drawRect(colors.line, size = Size(size.width, 1.dp.toPx())) }
            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 8.dp)
            .clearAndSetSemantics {},
    ) {
        labels.forEachIndexed { i, label ->
            val c = if (i == 0) colors.accent else colors.muted
            Column(
                Modifier.weight(1f).padding(top = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Canvas(Modifier.size(21.dp)) { tabIcon(i, c) }
                BasicText(
                    label,
                    style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = { c },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

// The prototype's 24-unit tab icons: Library, For you, Albums and Search.
private fun DrawScope.tabIcon(i: Int, c: Color) {
    val u = size.width / 24f
    val stroke = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun pt(x: Float, y: Float) = Offset(x * u, y * u)
    when (i) {
        0 -> {
            drawRoundRect(
                c,
                pt(3.5f, 4.5f),
                Size(17 * u, 15 * u),
                CornerRadius(2.5f * u),
                style = stroke,
            )
            val p = Path()
            p.moveTo(3.5f * u, 15f * u)
            p.relativeLineTo(5 * u, -4.5f * u)
            p.relativeLineTo(4 * u, 3.5f * u)
            p.relativeLineTo(3 * u, -2.5f * u)
            p.relativeLineTo(5 * u, 4 * u)
            drawPath(p, c, style = stroke)
        }
        1 -> {
            val p = Path()
            p.moveTo(12 * u, 4 * u)
            for ((dx, dy) in Star) p.relativeLineTo(dx * u, dy * u)
            p.close()
            drawPath(p, c, style = stroke)
        }
        2 ->
            for ((x, y) in listOf(4f to 4f, 13f to 4f, 4f to 13f, 13f to 13f)) {
                drawRoundRect(
                    c,
                    pt(x, y),
                    Size(7 * u, 7 * u),
                    CornerRadius(1.5f * u),
                    style = stroke,
                )
            }
        else -> {
            drawCircle(c, 6 * u, pt(11f, 11f), style = stroke)
            drawLine(c, pt(16f, 16f), pt(20f, 20f), 1.8f * u, StrokeCap.Round)
        }
    }
}

private val Star =
    listOf(
        2.3f to 4.8f,
        5.2f to .7f,
        -3.8f to 3.6f,
        .9f to 5.2f,
        -4.6f to -2.5f,
        -4.6f to 2.5f,
        .9f to -5.2f,
        -3.8f to -3.6f,
        5.2f to -.7f,
    )

private const val PillMs = 585

private val PillEasing = CubicBezierEasing(.4f, 0f, .2f, 1f)

private fun pillSpec(state: CloudSteamState): AnimationSpec<Float> =
    if (state.reducedMotion) snap() else tween(PillMs, easing = PillEasing)

// Centred 3 dp out: the prototype's 2 dp outline-offset plus half its 2 dp outline.
private fun DrawScope.focusRing(color: Color, radius: Dp) {
    val out = 3.dp.toPx()
    drawRoundRect(
        color,
        Offset(-out, -out),
        Size(size.width + out * 2, size.height + out * 2),
        CornerRadius(radius.toPx() + out),
        style = Stroke(2.dp.toPx()),
    )
}

private class Holder {
    var coords: LayoutCoordinates? = null
}
