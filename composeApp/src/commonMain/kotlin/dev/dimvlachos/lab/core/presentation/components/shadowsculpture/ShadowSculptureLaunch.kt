package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.ui.ShadowSculptureScreenColors
import dev.dimvlachos.lab.core.presentation.ui.ShadowSculptureScreenColors.Companion as Art
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal val ShadowSculptureSounds =
    setOf(
        Sound.SculptureOn,
        Sound.SculptureLock,
        Sound.SculptureGrab,
        Sound.SculptureLand,
        Sound.SculptureLandHigh,
        Sound.SculptureGather,
        Sound.SculptureHome,
    )

// The prototype's pentatonic run, one note per piece as it lands. The land clip is a G5 and the
// player resamples by at most 2, so the notes above G6 come from the G6 clip.
private val LandNotes =
    floatArrayOf(392f, 440f, 523f, 587f, 659f, 784f, 880f, 1047f, 1175f, 1319f, 1568f, 1760f, 2093f)
private const val LandClipNote = 784f
private const val LandHighClipNote = 1568f

internal class ShadowSculptureText(
    val clock: String,
    val apps: List<String>,
    val title: String,
    val greeting: String,
    val search: String,
    val chips: List<String>,
    val weekday: String,
    val day: String,
    val event: String,
    val eventSub: String,
    val eventsCount: String,
    val eventsLabel: String,
    val neighborsCount: String,
    val neighborsLabel: String,
    val notice: String,
    val noticeSub: String,
    val thisWeek: String,
    val fromNeighbors: String,
    val poster: String,
    val posterPlace: String,
    val post: String,
    val postShort: String,
    val tabs: List<String>,
    val initials: List<String>,
    val ready: String,
    val open: String,
    val goHome: String,
)

@Composable
internal fun ShadowSculptureLaunch(
    state: ShadowSculptureState,
    text: ShadowSculptureText,
    colors: ShadowSculptureScreenColors,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = SilentSoundPlayer,
    navInset: Dp = 0.dp,
    onTouch: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    BoxWithConstraints(modifier) {
        // The inset is the real screen's, so the home bar clears it at any scale.
        val realNav = max(navInset.value, ShadowSculptureScene.Nav)
        val fit = stageFit(maxWidth.value, maxHeight.value, realNav)
        val k = fit.scale
        val w = fit.width.dp
        val h = fit.height.dp
        val nav = realNav / k
        val outer = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(outer.density * k, outer.fontScale),
        ) {
            Box(Modifier.size(w, h).align(Alignment.Center)) {
                Scene(state, text, colors, sounds, w, h, nav, k, onTouch)
                overlay()
            }
        }
    }
}

private const val PhoneWidth = 360f
private const val PhoneHeight = 744f

internal class StageFit(val width: Float, val height: Float, val scale: Float)

// The shadow logo only works at a phone's proportions: a wide stage, or one too short for even the
// compact layout, lays the scene out at a phone's size and scales it whole into a column of that
// shape.
internal fun stageFit(width: Float, height: Float, nav: Float): StageFit =
    if (isWideStage(width.dp, height.dp) || !ShadowSculptureScene.fitsCompact(width, height, nav))
        StageFit(PhoneWidth, PhoneHeight, min(width / PhoneWidth, height / PhoneHeight))
    else StageFit(width, height, 1f)

@Composable
private fun Scene(
    state: ShadowSculptureState,
    text: ShadowSculptureText,
    colors: ShadowSculptureScreenColors,
    sounds: SoundPlayer,
    width: Dp,
    height: Dp,
    nav: Float,
    scale: Float,
    onTouch: () -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val painter = remember { ShadowSculpturePainter() }
    val scene =
        remember(width, height, nav, scale) {
            ShadowSculptureScene(width.value, height.value, nav, scale)
        }
    SideEffect { state.scene = scene }
    val room = rememberGraphicsLayer()
    val home = rememberGraphicsLayer()
    val words = rememberGraphicsLayer()
    val layers = remember(room, home, words) { SculptureLayers(room, home, words) }
    val iconFocus = remember { FocusRequester() }
    val barFocus = remember { FocusRequester() }
    var focusIconAtHome by remember { mutableStateOf(false) }
    val atHome by remember(state) { derivedStateOf { state.tau <= -.9f } }
    // Only once the icon is focusable again: under reduced motion the launch jumps home in one
    // step, before the icon has recomposed.
    LaunchedEffect(atHome) {
        if (atHome && focusIconAtHome) {
            focusIconAtHome = false
            iconFocus.requestFocus()
        }
    }

    var said by remember { mutableStateOf("") }
    var sayings by remember { mutableStateOf(0) }
    LaunchedEffect(sayings) {
        if (sayings == 0) return@LaunchedEffect
        said = ""
        delay(30)
        said = text.ready
    }
    val frames = remember { longArrayOf(0L, -1L) }
    LaunchedEffect(state, sounds) {
        val listener: (ShadowEvent) -> Unit = { event ->
            when (event) {
                ShadowEvent.On -> sounds.play(Sound.SculptureOn)
                ShadowEvent.Lock -> sounds.play(Sound.SculptureLock)
                ShadowEvent.Grab -> sounds.play(Sound.SculptureGrab)
                is ShadowEvent.Land ->
                    // A step can land several pieces at once: one note a frame.
                    if (frames[1] != frames[0]) {
                        frames[1] = frames[0]
                        val note = LandNotes[event.order % LandNotes.size]
                        if (note > LandHighClipNote)
                            sounds.play(Sound.SculptureLandHigh, rate = note / LandHighClipNote)
                        else sounds.play(Sound.SculptureLand, rate = note / LandClipNote)
                    }
                ShadowEvent.Gather -> sounds.play(Sound.SculptureGather)
                ShadowEvent.Ready -> sayings++
                ShadowEvent.Home -> sounds.play(Sound.SculptureHome)
            }
        }
        state.onEvent = listener
        try {
            awaitCancellation()
        } finally {
            if (state.onEvent === listener) state.onEvent = null
        }
    }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (state.settled) {
                    val seen = state.version
                    snapshotFlow { state.version }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the launch.
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    frames[0]++
                    state.step(dt)
                }
            }
        }
    }

    Box(
        Modifier.fillMaxSize().pointerInput(state) { gestures(state, onTouch) },
    ) {
        for (p in scene.pieces) {
            key(p.kind) {
                val layer = rememberGraphicsLayer()
                SideEffect { layers.pieces[p.kind] = layer }
                Piece(p, layer, colors, text)
            }
        }
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            val tau = state.tau
            val offset = state.lampOffset
            val fade = state.crossfade
            val held = state.heldFade
            with(painter) {
                drawLaunch(
                    scene,
                    tau,
                    offset,
                    colors,
                    layers,
                    text,
                    measurer,
                    fade,
                    state.crossfadeTo,
                    held,
                    state.heldFadeTo,
                )
            }
        }
        val icon = scene.icon
        Box(
            Modifier.offset(icon.left.dp, icon.top.dp)
                .size(icon.width.dp, (icon.height + 18f).dp)
                .focusRequester(iconFocus)
                .onKeyEvent {
                    if (!atHome || !it.isPress()) return@onKeyEvent false
                    state.launch()
                    barFocus.requestFocus()
                    true
                }
                .focusable(enabled = atHome)
                .then(
                    if (atHome)
                        Modifier.semantics {
                            role = Role.Button
                            contentDescription = text.open
                            testTag = "openPorchlight"
                            onClick {
                                state.launch()
                                true
                            }
                        }
                    else Modifier.clearAndSetSemantics {},
                ),
        )
        Box(
            Modifier.offset((scene.width * .25f).dp, (scene.height - scene.barY + 15f - 28f).dp)
                .size((scene.width * .5f).dp, 28.dp)
                .focusRequester(barFocus)
                .onKeyEvent {
                    if (atHome || !it.isPress()) return@onKeyEvent false
                    focusIconAtHome = true
                    state.goHome()
                    true
                }
                // Focusable even at home: opening from the icon moves focus here at once.
                .focusable()
                .then(
                    if (!atHome)
                        Modifier.semantics {
                            role = Role.Button
                            contentDescription = text.goHome
                            testTag = "goHome"
                            onClick {
                                state.goHome()
                                true
                            }
                        }
                    else Modifier.clearAndSetSemantics {},
                ),
        )
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                if (said.isNotEmpty()) contentDescription = said
            },
        )
    }
}

private fun androidx.compose.ui.input.key.KeyEvent.isPress(): Boolean =
    type == KeyEventType.KeyUp &&
        (key == Key.Enter || key == Key.NumPadEnter || key == Key.Spacebar)

private suspend fun PointerInputScope.gestures(state: ShadowSculptureState, onTouch: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onTouch()
        state.down(down.position.x / density, down.position.y / density)
        val tracker = VelocityTracker()
        tracker.addPointerInputChange(down)
        down.consume()
        var ended = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPointerInputChange(change)
                val x = change.position.x / density
                val y = change.position.y / density
                if (change.positionChange() != Offset.Zero) state.move(x, y)
                change.consume()
                if (!change.pressed) {
                    val upSpeed = -tracker.calculateVelocity().y / density
                    state.up(x, y, upSpeed)
                    ended = true
                    break
                }
            }
        } finally {
            if (!ended) state.cancel()
        }
    }
}

@Composable
private fun Piece(
    piece: ShadowPiece,
    layer: GraphicsLayer,
    colors: ShadowSculptureScreenColors,
    text: ShadowSculptureText,
) {
    val measurer = rememberTextMeasurer(cacheSize = 8)
    Box(
        Modifier.offset(piece.slot.left.dp, piece.slot.top.dp)
            .size(piece.w.dp, piece.h.dp)
            .clearAndSetSemantics {}
            .drawWithContent { layer.record { this@drawWithContent.drawContent() } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            withDp { drawPiece(piece, colors, text, measurer) }
        }
    }
}

private inline fun DrawScope.withDp(crossinline block: DrawScope.() -> Unit) {
    val d = density
    withTransform({ scale(d, d, Offset.Zero) }) { block() }
}

private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    size: Float,
    color: Color,
    x: Float,
    baseline: Float,
    weight: FontWeight = FontWeight.Normal,
    centred: Boolean = false,
) {
    val layout: TextLayoutResult =
        measurer.measure(
            text,
            TextStyle(fontSize = size.sp, fontWeight = weight),
            constraints = Constraints(),
            density = Density(density, 1f),
        )
    val k = 1f / density
    val w = layout.size.width * k
    val left = if (centred) x - w / 2f else x
    withTransform(
        {
            translate(left, baseline - layout.firstBaseline * k)
            scale(k, k, Offset.Zero)
        },
    ) {
        drawText(layout, color)
    }
}

private fun DrawScope.card(w: Float, h: Float, r: Float, fill: Color, line: Color) {
    drawRoundRect(fill, Offset(.5f, .5f), Size(w - 1f, h - 1f), CornerRadius(r))
    drawRoundRect(line, Offset(.5f, .5f), Size(w - 1f, h - 1f), CornerRadius(r), style = Stroke(1f))
}

private fun DrawScope.drawPiece(
    p: ShadowPiece,
    c: ShadowSculptureScreenColors,
    t: ShadowSculptureText,
    m: TextMeasurer,
) {
    val w = p.w
    val h = p.h
    val round = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (p.kind) {
        PieceKind.AvatarA,
        PieceKind.AvatarB -> {
            val a = p.kind == PieceKind.AvatarA
            drawCircle(
                Brush.linearGradient(
                    0f to (if (a) Art.VioletLight else Art.SageLight),
                    1f to (if (a) Art.Violet else Art.Sage),
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
                w / 2f - .5f,
                Offset(w / 2f, h / 2f),
            )
            val initials = t.initials.getOrElse(if (a) 0 else 1) { "" }
            label(
                m,
                initials,
                w * .36f,
                Art.OnAvatar,
                w / 2f,
                h / 2f + w * .13f,
                FontWeight.Bold,
                true,
            )
        }
        PieceKind.Bell -> {
            card(w, h, 12f, c.chip, c.line)
            val bell = Path()
            bell.moveTo(11f, 23f)
            bell.lineTo(25f, 23f)
            bell.moveTo(12.5f, 23f)
            bell.quadraticTo(12.5f, 11f, 18f, 11f)
            bell.quadraticTo(23.5f, 11f, 23.5f, 23f)
            drawPath(bell, c.ink, style = round)
            drawArc(c.ink, 0f, 180f, false, Offset(16f, 24f), Size(4f, 4f), style = round)
            drawCircle(Art.BellDot, 3.6f, Offset(25f, 11f))
        }
        PieceKind.Search -> {
            drawRoundRect(c.chip, size = Size(w, h), cornerRadius = CornerRadius(h / 2f))
            drawCircle(c.muted, 6f, Offset(22f, h / 2f - 1f), style = Stroke(1.8f))
            drawLine(c.muted, Offset(26.5f, h / 2f + 3.5f), Offset(30.5f, h / 2f + 7.5f), 1.8f)
            label(m, t.search, 14.5f, c.muted, 40f, h / 2f + 5f)
        }
        PieceKind.Chip1,
        PieceKind.Chip2 -> {
            val r = CornerRadius((h - 1.5f) / 2f)
            drawRoundRect(c.card, Offset(.75f, .75f), Size(w - 1.5f, h - 1.5f), r)
            drawRoundRect(
                c.line,
                Offset(.75f, .75f),
                Size(w - 1.5f, h - 1.5f),
                r,
                style = Stroke(1.5f),
            )
            val chip = t.chips.getOrElse(if (p.kind == PieceKind.Chip1) 0 else 1) { "" }
            label(m, chip, 13f, c.ink, w / 2f, h / 2f + 4.5f, FontWeight(550), true)
        }
        PieceKind.Event -> {
            card(w, h, 16f, c.card, c.line)
            val d = h - 24f
            drawRoundRect(c.accent, Offset(12f, 12f), Size(d * .9f, d), CornerRadius(12f))
            label(
                m,
                t.weekday,
                11f,
                c.onAccent,
                12f + d * .45f,
                12f + d * .38f,
                FontWeight.Bold,
                true,
            )
            label(
                m,
                t.day,
                d * .36f,
                c.onAccent,
                12f + d * .45f,
                12f + d * .8f,
                FontWeight.ExtraBold,
                true,
            )
            val x0 = 12f + d * .9f + 12f
            label(m, t.event, 15f, c.ink, x0, h * .4f, FontWeight.Bold)
            label(m, t.eventSub, 12.5f, c.muted, x0, h * .4f + 19f)
            listOf(Art.GoingAmber, Art.GoingSlate, Art.GoingPlum).forEachIndexed { i, col ->
                val at = Offset(x0 + 9f + i * 13f, h * .4f + 37f)
                drawCircle(col, 8f, at)
                drawCircle(c.card, 8f, at, style = Stroke(2f))
            }
        }
        PieceKind.TileL,
        PieceKind.TileR -> {
            val people = p.kind == PieceKind.TileR
            card(w, h, 16f, c.card, c.line)
            val cx = 26f
            val cy = h / 2f
            drawCircle(if (people) c.tileCool else c.tileWarm, 14f, Offset(cx, cy))
            val ink = if (people) Art.Sage else c.accent
            if (!people) {
                drawRoundRect(
                    ink,
                    Offset(cx - 7f, cy - 6f),
                    Size(14f, 13f),
                    CornerRadius(2.5f),
                    style = round,
                )
                drawLine(
                    ink,
                    Offset(cx - 7f, cy - 2f),
                    Offset(cx + 7f, cy - 2f),
                    1.7f,
                    StrokeCap.Round,
                )
                drawLine(
                    ink,
                    Offset(cx - 3.5f, cy - 9f),
                    Offset(cx - 3.5f, cy - 5f),
                    1.7f,
                    StrokeCap.Round,
                )
                drawLine(
                    ink,
                    Offset(cx + 3.5f, cy - 9f),
                    Offset(cx + 3.5f, cy - 5f),
                    1.7f,
                    StrokeCap.Round,
                )
            } else {
                drawCircle(ink, 3f, Offset(cx - 3.5f, cy - 3f), style = round)
                drawCircle(ink, 2.5f, Offset(cx + 4.5f, cy - 2f), style = round)
                drawArc(
                    ink,
                    180f,
                    180f,
                    false,
                    Offset(cx - 9f, cy + 1.5f),
                    Size(11f, 11f),
                    style = round,
                )
            }
            label(
                m,
                if (people) t.neighborsCount else t.eventsCount,
                19f,
                c.ink,
                48f,
                h / 2f + 1f,
                FontWeight.ExtraBold,
            )
            label(
                m,
                if (people) t.neighborsLabel else t.eventsLabel,
                12f,
                c.muted,
                48f,
                h / 2f + 18f,
                FontWeight.Medium,
            )
        }
        PieceKind.Notice -> {
            card(w, h, 14f, c.note, c.line)
            label(m, t.notice, 13.5f, c.noteInk, 46f, h * .45f, FontWeight.Bold)
            label(m, t.noticeSub, 12.5f, c.noteInk, 46f, h * .45f + 18f)
            val broom = Path()
            broom.moveTo(22f, h * .3f)
            broom.lineTo(28f, h * .62f)
            broom.moveTo(20f, h * .62f)
            broom.lineTo(34f, h * .62f)
            broom.lineTo(31f, h * .76f)
            broom.lineTo(23f, h * .76f)
            broom.close()
            drawPath(broom, c.noteInk, style = round)
        }
        PieceKind.Photo -> {
            val clip = Path()
            clip.addRoundRect(
                androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(14f)),
            )
            clipPath(clip) {
                drawRect(
                    Brush.verticalGradient(
                        0f to Art.PhotoSky,
                        .55f to Art.PhotoHaze,
                        .56f to Art.PhotoGrass,
                        1f to Art.PhotoGrassDeep,
                        endY = h,
                    ),
                    size = Size(w, h),
                )
                val picket = Path()
                for (i in 0 until 9) {
                    val x = 4f + i * 10.5f
                    drawRect(Art.PhotoFence, Offset(x, h * .38f), Size(6f, h * .24f))
                    picket.reset()
                    picket.moveTo(x, h * .38f)
                    picket.lineTo(x + 3f, h * .33f)
                    picket.lineTo(x + 6f, h * .38f)
                    picket.close()
                    drawPath(picket, Art.PhotoFence)
                }
                drawRect(Art.PhotoFence, Offset(0f, h * .44f), Size(w, 3f))
                val tulips =
                    listOf(
                        Art.TulipRed,
                        Art.TulipYellow,
                        Art.TulipPink,
                        Art.TulipRed,
                        Art.TulipCream,
                        Art.TulipPink,
                    )
                for (i in 0 until 14) {
                    val x = 5f + i * 6.4f + (i % 2) * 2f
                    val y = h * .7f + (i % 3) * 7f
                    drawLine(Art.TulipStem, Offset(x, y), Offset(x, y + 12f), 1.2f)
                    drawOval(tulips[i % tulips.size], Offset(x - 3f, y - 4f), Size(6f, 8f))
                }
            }
        }
        PieceKind.Fab -> {
            drawRoundRect(c.accent, size = Size(w, h), cornerRadius = CornerRadius(17f))
            val plus = Stroke(2.6f, cap = StrokeCap.Round)
            drawLine(
                c.onAccent,
                Offset(w / 2f, h / 2f - 10f),
                Offset(w / 2f, h / 2f + 10f),
                plus.width,
                StrokeCap.Round,
            )
            drawLine(
                c.onAccent,
                Offset(w / 2f - 10f, h / 2f),
                Offset(w / 2f + 10f, h / 2f),
                plus.width,
                StrokeCap.Round,
            )
        }
        PieceKind.TabBar -> {
            drawRect(c.card, size = Size(w, h))
            drawRect(c.line, size = Size(w, 1f))
            val stroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val icon = Path()
            t.tabs.forEachIndexed { i, name ->
                val cx = w * (i + .5f) / t.tabs.size
                val on = i == 0
                val ink = if (on) c.accent else c.muted
                icon.reset()
                when (i) {
                    0 -> {
                        icon.moveTo(cx - 9f, 20f)
                        icon.lineTo(cx, 11f)
                        icon.lineTo(cx + 9f, 20f)
                        icon.moveTo(cx - 7f, 18f)
                        icon.lineTo(cx - 7f, 28f)
                        icon.lineTo(cx + 7f, 28f)
                        icon.lineTo(cx + 7f, 18f)
                    }
                    1 -> {
                        icon.addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                cx - 8f,
                                12f,
                                cx + 8f,
                                27f,
                                CornerRadius(3f),
                            ),
                        )
                        icon.moveTo(cx - 8f, 17f)
                        icon.lineTo(cx + 8f, 17f)
                    }
                    2 -> {
                        icon.moveTo(cx, 28f)
                        icon.quadraticTo(cx - 8f, 19f, cx - 7f, 16f)
                        icon.arcTo(
                            androidx.compose.ui.geometry.Rect(cx - 7f, 10f, cx + 7f, 24f),
                            180f,
                            180f,
                            false,
                        )
                        icon.quadraticTo(cx + 8f, 19f, cx, 28f)
                    }
                    else -> {
                        icon.addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                cx - 9f,
                                12f,
                                cx + 9f,
                                26f,
                                CornerRadius(3f),
                            ),
                        )
                        icon.moveTo(cx - 9f, 14f)
                        icon.lineTo(cx, 20f)
                        icon.lineTo(cx + 9f, 14f)
                    }
                }
                drawPath(icon, ink, style = stroke)
                label(
                    m,
                    name,
                    11f,
                    ink,
                    cx,
                    44f,
                    if (on) FontWeight(650) else FontWeight.Medium,
                    true,
                )
            }
        }
    }
}
