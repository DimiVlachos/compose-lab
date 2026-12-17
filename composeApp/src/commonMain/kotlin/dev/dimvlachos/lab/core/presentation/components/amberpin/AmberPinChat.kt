package dev.dimvlachos.lab.core.presentation.components.amberpin

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState.Companion.smooth
import dev.dimvlachos.lab.core.presentation.ui.AmberPinColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.amberpin_bar_label
import dev.dimvlachos.lab.resources.amberpin_carol
import dev.dimvlachos.lab.resources.amberpin_composer
import dev.dimvlachos.lab.resources.amberpin_copy
import dev.dimvlachos.lab.resources.amberpin_dan
import dev.dimvlachos.lab.resources.amberpin_day
import dev.dimvlachos.lab.resources.amberpin_maya
import dev.dimvlachos.lab.resources.amberpin_members
import dev.dimvlachos.lab.resources.amberpin_menu
import dev.dimvlachos.lab.resources.amberpin_message_label
import dev.dimvlachos.lab.resources.amberpin_message_pinned_label
import dev.dimvlachos.lab.resources.amberpin_msg_1
import dev.dimvlachos.lab.resources.amberpin_msg_1_time
import dev.dimvlachos.lab.resources.amberpin_msg_2
import dev.dimvlachos.lab.resources.amberpin_msg_2_time
import dev.dimvlachos.lab.resources.amberpin_msg_3
import dev.dimvlachos.lab.resources.amberpin_msg_3_time
import dev.dimvlachos.lab.resources.amberpin_msg_4
import dev.dimvlachos.lab.resources.amberpin_msg_4_time
import dev.dimvlachos.lab.resources.amberpin_msg_5
import dev.dimvlachos.lab.resources.amberpin_msg_5_time
import dev.dimvlachos.lab.resources.amberpin_msg_6
import dev.dimvlachos.lab.resources.amberpin_msg_6_time
import dev.dimvlachos.lab.resources.amberpin_msg_7
import dev.dimvlachos.lab.resources.amberpin_msg_7_time
import dev.dimvlachos.lab.resources.amberpin_msg_8
import dev.dimvlachos.lab.resources.amberpin_msg_8_time
import dev.dimvlachos.lab.resources.amberpin_pin
import dev.dimvlachos.lab.resources.amberpin_pinned
import dev.dimvlachos.lab.resources.amberpin_pinned_message
import dev.dimvlachos.lab.resources.amberpin_pinned_preview
import dev.dimvlachos.lab.resources.amberpin_pinned_said
import dev.dimvlachos.lab.resources.amberpin_reply
import dev.dimvlachos.lab.resources.amberpin_title
import dev.dimvlachos.lab.resources.amberpin_unpin
import dev.dimvlachos.lab.resources.amberpin_unpinned_said
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val AmberPinSounds =
    setOf(
        Sound.AmberPour,
        Sound.AmberTink,
        Sound.AmberLift,
        Sound.AmberLand,
        Sound.AmberTap,
        Sound.AmberSoften,
        Sound.AmberPlip,
    )

@Stable
internal class AmberPinLayout {
    var message by mutableStateOf(Rect.Zero)
    var bar by mutableStateOf(Rect.Zero)
    var width by mutableStateOf(0f)
    var height by mutableStateOf(0f)

    // For a touch outside the menu to close it.
    var menu = Rect.Zero

    var msgTop = 0f
    var msgH = 0f
}

@Composable
internal fun AmberPinChat(
    state: AmberPinState,
    layout: AmberPinLayout,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
) {
    val dark = LabTheme.isDark
    val colors = if (dark) AmberPinColors.Dark else AmberPinColors.Light
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Opens at the latest messages, as a chat does: the scroll is held to its end once measured.
    val scroll = rememberScrollState(Int.MAX_VALUE)
    val pinnedSaid = stringResource(Res.string.amberpin_pinned_said)
    val unpinnedSaid = stringResource(Res.string.amberpin_unpinned_said)
    var said by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf("") }
    var sayings by remember { mutableIntStateOf(0) }
    LaunchedEffect(sayings) {
        if (sayings == 0) return@LaunchedEffect
        said = ""
        delay(30)
        said = pending
    }
    LaunchedEffect(state, sounds, pinnedSaid, unpinnedSaid) {
        val listener: (AmberEvent) -> Unit = { event ->
            when (event) {
                AmberEvent.MenuOpened -> sounds.play(Sound.AmberTap)
                AmberEvent.Pour -> sounds.play(Sound.AmberPour)
                AmberEvent.Tink -> sounds.play(Sound.AmberTink)
                AmberEvent.Lift -> sounds.play(Sound.AmberLift)
                AmberEvent.Landed -> {
                    sounds.play(Sound.AmberLand)
                    pending = pinnedSaid
                    sayings++
                }
                AmberEvent.Glow -> sounds.play(Sound.AmberLand)
                AmberEvent.Soften -> sounds.play(Sound.AmberSoften)
                AmberEvent.Plip -> sounds.play(Sound.AmberPlip)
                AmberEvent.Unpinned -> {
                    pending = unpinnedSaid
                    sayings++
                }
            }
        }
        state.onEvent = listener
        try {
            awaitCancellation()
        } finally {
            if (state.onEvent === listener) state.onEvent = null
        }
    }
    // The chat's scroll is the state's to move while it scrolls to the message, and the
    // person's otherwise.
    LaunchedEffect(state, scroll, density) {
        snapshotFlow { scroll.value }
            .collect {
                if (state.scrolling) return@collect
                val at = it / density.density
                if (at != state.scroll) state.chatScrolled()
                state.scroll = at
            }
    }
    LaunchedEffect(state, scroll, density) {
        snapshotFlow { scroll.isScrollInProgress }
            .collect { if (it) state.takeScroll(scroll.value / density.density) }
    }
    LaunchedEffect(state, scroll, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                // At rest the loop sleeps, until a touch or the script moves it.
                if (!state.busyDrawing) {
                    val seen = state.frame
                    snapshotFlow { state.frame }.first { it != seen }
                    last = 0L
                }
                var moving = false
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    moving = state.scrolling
                    state.step(dt)
                    moving = moving || state.scrolling
                }
                if (moving) scroll.dispatchRawDelta(state.scroll * density.density - scroll.value)
            }
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.menuOpen,
        onBackCompleted = { state.closeMenu() },
    )

    val messageFocus = remember { FocusRequester() }
    val cabs = remember { CabCache() }
    val bubbleLayer = rememberGraphicsLayer()
    val bubble = remember(bubbleLayer) { BubbleShot(bubbleLayer) }
    val spriteLayer = rememberGraphicsLayer()
    val gemLayer = rememberGraphicsLayer()
    var piece by remember { mutableStateOf<AmberPiece?>(null) }
    var gemMade by remember { mutableIntStateOf(0) }
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
    val honey = remember {
        AmberHoney(
            AmberPinColors.HoneyLiquidEdge,
            AmberPinColors.HoneyLiquidMid,
            AmberPinColors.HoneyLiquidCore,
            AmberPinColors.HoneySetEdge,
            AmberPinColors.HoneySetMid,
            AmberPinColors.HoneySetCore,
        )
    }
    val phase = state.phase
    val needPiece = phase != AmberPhase.Idle || state.pinned
    val needGem =
        state.pinned ||
            phase == AmberPhase.Set ||
            phase == AmberPhase.Lift ||
            phase == AmberPhase.Descend ||
            phase == AmberPhase.Melt
    // The bubble is drawn into the piece as it is now, once a press needs it; a new size or theme
    // makes it again, keeping the old one, gem and all, until the new one is ready.
    LaunchedEffect(needPiece, bubbleSize, dark, density.density, colors) {
        if (!needPiece || bubbleSize == IntSize.Zero) return@LaunchedEffect
        bubble.take()
        val made =
            capturePiece(bubble.layer, spriteLayer, bubbleSize, density.density, dark, colors)
        val old = piece
        if (old?.gem != null) made.gem = makeGem(gemLayer, made, honey, density.density)
        piece = made
        gemMade++
    }
    LaunchedEffect(piece, needGem) {
        val p = piece ?: return@LaunchedEffect
        if (!needGem || p.gem != null) return@LaunchedEffect
        p.gem = makeGem(gemLayer, p, honey, density.density)
        gemMade++
    }

    BoxWithConstraints(
        modifier
            .background(colors.background)
            .onGloballyPositioned {
                layout.width = it.size.width / density.density
                layout.height = it.size.height / density.density
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
                    val at = down.position / density.density
                    if (
                        state.menuOpen && !layout.menu.contains(at) && !layout.message.contains(at)
                    ) {
                        state.closeMenu()
                    }
                }
            },
    ) {
        val wide = isWideStage(maxWidth, maxHeight)
        var root by remember { mutableStateOf(Offset.Zero) }
        var chat by remember { mutableStateOf(Rect.Zero) }
        Column(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }) {
            Header(colors, wide)
            Box(
                Modifier.fillMaxWidth().weight(1f).clipToBounds().onGloballyPositioned {
                    val at = (it.positionInRoot() - root) / density.density
                    val w = it.size.width / density.density
                    val h = it.size.height / density.density
                    chat = Rect(at.x, at.y, at.x + w, at.y + h)
                    layout.bar = Rect(at.x, at.y, at.x + w, at.y + AmberPinState.BarH)
                    state.layoutChat(
                        h,
                        scroll.maxValue / density.density,
                        layout.msgTop,
                        layout.msgH,
                    )
                },
            ) {
                Messages(
                    state = state,
                    scroll = scroll,
                    colors = colors,
                    wide = wide,
                    bubble = bubble,
                    messageFocus = messageFocus,
                    onMessage = { coords ->
                        val at = (coords.positionInRoot() - root) / density.density
                        val w = coords.size.width / density.density
                        val h = coords.size.height / density.density
                        layout.message = Rect(at.x, at.y, at.x + w, at.y + h)
                        bubbleSize = coords.size
                        layout.msgTop = at.y - chat.top + scroll.value / density.density
                        layout.msgH = h
                        state.layoutChat(
                            chat.height,
                            scroll.maxValue / density.density,
                            layout.msgTop,
                            layout.msgH,
                        )
                    },
                )
                PinnedBar(state, colors, piece, gemMade, cabs)
            }
            Composer(colors)
        }
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            },
        ) {
            state.frame
            gemMade
            val p = piece ?: return@Canvas
            drawAmber(state, p, honey, layout.message, chat, cabs)
        }
        Menu(state, colors, layout, chat, messageFocus)
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                if (said.isNotEmpty()) contentDescription = said
            },
        )
    }
}

private fun DrawScope.drawAmber(
    state: AmberPinState,
    piece: AmberPiece,
    honey: AmberHoney,
    message: Rect,
    chat: Rect,
    cabs: CabCache,
) {
    val d = density
    val slab =
        Rect(
            message.left - AmberPad,
            message.top - AmberPad,
            message.left - AmberPad + piece.w,
            message.top - AmberPad + piece.h,
        )
    val bezel = cabRect(chat)
    drawIntoCanvas { canvas ->
        val g = Canvas2D(canvas, size.width.toInt(), size.height.toInt())
        g.scale(d, d)
        val gem = piece.gem
        val cab: (Canvas2D) -> Unit = { c ->
            if (gem != null) c.drawImage(cabs.cab(piece, gem, state.warm, d), 0f, 0f, CabW, CabH)
        }
        when (state.phase) {
            AmberPhase.Pressing,
            AmberPhase.Flow,
            AmberPhase.Set -> {
                g.save()
                g.beginPath()
                g.rect(chat.left, chat.top, chat.width, chat.height)
                g.clip()
                AmberResin.drawPieceAt(
                    g,
                    piece,
                    honey,
                    slab.left,
                    slab.top,
                    state.cover,
                    state.set,
                    0f,
                    smooth(.55f, 1f, state.cover),
                    state.now,
                )
                g.restore()
            }
            AmberPhase.Lift ->
                AmberResin.drawFlight(
                    g,
                    piece,
                    honey,
                    slab,
                    bezel,
                    state.lift,
                    1 - smooth(0f, .4f, state.lift),
                    cab,
                )
            AmberPhase.Descend ->
                AmberResin.drawFlight(
                    g,
                    piece,
                    honey,
                    slab,
                    bezel,
                    1 - state.descend,
                    smooth(.6f, 1f, state.descend),
                    cab,
                )
            AmberPhase.Melt -> {
                g.save()
                g.beginPath()
                g.rect(chat.left, chat.top, chat.width, chat.height)
                g.clip()
                AmberResin.drawPieceAt(
                    g,
                    piece,
                    honey,
                    slab.left,
                    slab.top,
                    1f,
                    state.set,
                    state.melt,
                    1 - smooth(.4f, 1f, state.melt),
                    state.now,
                )
                g.restore()
            }
            else -> Unit
        }
        if (state.drips.isNotEmpty()) {
            g.save()
            g.beginPath()
            g.rect(chat.left, chat.top, chat.width, chat.height)
            g.clip()
            AmberResin.drawDrips(g, state.drips, slab, piece)
            g.restore()
        }
        AmberResin.drawWarmth(g, chat.left + state.warmX, chat.top + state.warmY, state.warm)
    }
}

// The cabochon and its shadow, painted once per gem, warmth and density: a frame only places
// them.
private class CabCache {
    private var gem: ImageBitmap? = null
    private var softGem: ImageBitmap? = null
    private var warm = -1f
    private var dpr = 0f
    private var cab: ImageBitmap? = null
    private var shadowDpr = 0f
    private var shadow: ImageBitmap? = null

    fun cab(piece: AmberPiece, gem: ImageBitmap, warm: Float, dpr: Float): ImageBitmap {
        val kept = cab
        if (kept != null && gem === this.gem && warm == this.warm && dpr == this.dpr) return kept
        // The gem is a layer snapshot, a HARDWARE bitmap on Android, which the cab's software
        // canvas refuses to draw; it is copied once per gem, as the warmth remakes the cab.
        val soft = softGem?.takeIf { gem === this.gem } ?: gem.drawableInSoftware()
        val g = Canvas2D.create((CabW * dpr).roundToInt(), (CabH * dpr).roundToInt())
        g.scale(dpr, dpr)
        AmberResin.drawCab(g, piece, soft, CabW, CabH, warm)
        val made = g.bitmap.also { it.freeze() }
        this.gem = gem
        softGem = soft
        this.warm = warm
        this.dpr = dpr
        cab = made
        return made
    }

    fun shadow(dpr: Float): ImageBitmap {
        val kept = shadow
        if (kept != null && dpr == shadowDpr) return kept
        val m = CabShadowPad
        val g =
            Canvas2D.create(
                ((CabW + m * 2) * dpr).roundToInt(),
                ((CabH + m * 2) * dpr).roundToInt(),
            )
        g.scale(dpr, dpr)
        g.translate(m, m)
        AmberResin.drawCabShadow(g, CabW, CabH, 1f, dpr)
        val made = g.bitmap.also { it.freeze() }
        shadowDpr = dpr
        shadow = made
        return made
    }
}

private const val CabShadowPad = 8f

private const val CabW = 50f
private const val CabH = 36f
private const val CabLeft = 12f

private fun cabRect(chat: Rect): Rect {
    val top = chat.top + (AmberPinState.BarH - CabH) / 2
    return Rect(chat.left + CabLeft, top, chat.left + CabLeft + CabW, top + CabH)
}

// Carol's real bubble, recorded only when a piece is to be made, by the draw that follows the ask:
// a recording made earlier could be in the size or theme it had before.
@Stable
private class BubbleShot(val layer: GraphicsLayer) {
    private var asked by mutableIntStateOf(0)
    private var taken = 0
    private var waiting: CompletableDeferred<Unit>? = null

    suspend fun take() {
        val done = CompletableDeferred<Unit>()
        waiting = done
        asked++
        done.await()
    }

    fun ContentDrawScope.drawAndTake() {
        val ask = asked
        if (ask == taken) {
            drawContent()
            return
        }
        layer.record { this@drawAndTake.drawContent() }
        drawLayer(layer)
        taken = ask
        waiting?.complete(Unit)
        waiting = null
    }
}

private suspend fun capturePiece(
    bubbleLayer: GraphicsLayer,
    spriteLayer: GraphicsLayer,
    bubble: IntSize,
    density: Float,
    dark: Boolean,
    colors: AmberPinColors,
): AmberPiece {
    val w = bubble.width / density + AmberPad * 2
    val h = bubble.height / density + AmberPad * 2
    val px = IntSize((w * density).toInt(), (h * density).toInt())
    val pad = AmberPad * density
    spriteLayer.record(Density(density), LayoutDirection.Ltr, px) {
        drawRect(colors.background)
        translate(pad, pad) { drawLayer(bubbleLayer) }
    }
    val sprite = spriteLayer.toImageBitmap()
    return AmberPiece(w, h, sprite.width / w, dark, sprite)
}

private suspend fun makeGem(
    gemLayer: GraphicsLayer,
    piece: AmberPiece,
    honey: AmberHoney,
    density: Float,
): ImageBitmap {
    val px = IntSize(piece.sprite.width, piece.sprite.height)
    gemLayer.record(Density(density), LayoutDirection.Ltr, px) {
        drawIntoCanvas { canvas ->
            val g = Canvas2D(canvas, px.width, px.height)
            g.scale(piece.dpr, piece.dpr)
            AmberResin.drawGem(g, piece, honey)
        }
    }
    return gemLayer.toImageBitmap()
}

@Composable
private fun Header(colors: AmberPinColors, wide: Boolean) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = if (wide) 48.dp else 56.dp)
            .drawBehind {
                drawLine(
                    colors.line,
                    Offset(0f, size.height - .5f.dp.toPx()),
                    Offset(size.width, size.height - .5f.dp.toPx()),
                    1.dp.toPx(),
                )
            }
            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.size(36.dp, 40.dp).clearAndSetSemantics {}) {
            val k = 22.dp.toPx() / 24f
            translate((size.width - 22.dp.toPx()) / 2, (size.height - 22.dp.toPx()) / 2) {
                val p =
                    Path().apply {
                        moveTo(15f * k, 5f * k)
                        lineTo(8f * k, 12f * k)
                        lineTo(15f * k, 19f * k)
                    }
                drawPath(p, colors.ink, style = IconStroke(2f * k))
            }
        }
        Faces(colors)
        Column(Modifier.weight(1f)) {
            BasicText(
                stringResource(Res.string.amberpin_title),
                Modifier.semantics { heading() },
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                color = { colors.ink },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                stringResource(Res.string.amberpin_members),
                style = TextStyle(fontSize = 12.5.sp),
                color = { colors.muted },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Canvas(Modifier.size(32.dp, 22.dp).clearAndSetSemantics {}) {
            val k = 22.dp.toPx() / 24f
            translate((size.width - 22.dp.toPx()) / 2, 0f) {
                for (y in listOf(5.5f, 12f, 18.5f)) {
                    drawCircle(
                        colors.muted,
                        radius = .8f * k,
                        center = Offset(12f * k, y * k),
                        style = IconStroke(2f * k),
                    )
                }
            }
        }
    }
}

private fun IconStroke(width: Float) =
    Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

@Composable
private fun Faces(colors: AmberPinColors) {
    // Each face's initial: the first letter of the name, after any title.
    val carol = stringResource(Res.string.amberpin_carol).split(' ').last().first()
    val dan = stringResource(Res.string.amberpin_dan).split(' ').last().first()
    Box(Modifier.size(40.dp, 34.dp).clearAndSetSemantics {}) {
        Face(carol.toString(), AmberPinColors.FaceCarol, colors, Modifier)
        Face(dan.toString(), AmberPinColors.FaceDan, colors, Modifier.offset(14.dp, 8.dp))
    }
}

@Composable
private fun Face(letter: String, fill: Color, colors: AmberPinColors, modifier: Modifier) {
    Box(
        modifier
            .size(26.dp)
            .background(colors.background, CircleShape)
            .padding(2.dp)
            .background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val onAccent = LabTheme.colors.onAccent
        BasicText(
            letter,
            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = { onAccent },
        )
    }
}

private enum class Sender {
    Carol,
    Dan,
    Maya,
    Me,
}

private class Line(
    val sender: Sender,
    val text: StringResource,
    val time: StringResource,
    val gap: Boolean = false,
)

private val Lines =
    listOf(
        Line(Sender.Dan, Res.string.amberpin_msg_1, Res.string.amberpin_msg_1_time),
        Line(Sender.Me, Res.string.amberpin_msg_2, Res.string.amberpin_msg_2_time),
        Line(Sender.Maya, Res.string.amberpin_msg_3, Res.string.amberpin_msg_3_time, gap = true),
        Line(Sender.Me, Res.string.amberpin_msg_4, Res.string.amberpin_msg_4_time),
        Line(Sender.Carol, Res.string.amberpin_msg_5, Res.string.amberpin_msg_5_time),
        Line(Sender.Dan, Res.string.amberpin_msg_6, Res.string.amberpin_msg_6_time),
        Line(Sender.Maya, Res.string.amberpin_msg_7, Res.string.amberpin_msg_7_time),
        Line(Sender.Carol, Res.string.amberpin_msg_8, Res.string.amberpin_msg_8_time, gap = true),
    )

private const val PinnedLine = 4

private val WideContent = 560.dp

@Composable
private fun Messages(
    state: AmberPinState,
    scroll: ScrollState,
    colors: AmberPinColors,
    wide: Boolean,
    bubble: BubbleShot,
    messageFocus: FocusRequester,
    onMessage: (LayoutCoordinates) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).testTag("amberpin.chat"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            Modifier.then(if (wide) Modifier.widthIn(max = WideContent) else Modifier)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
        ) {
            val most = maxWidth * .78f
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    stringResource(Res.string.amberpin_day),
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 6.dp),
                    style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = { colors.muted },
                )
                Lines.forEachIndexed { i, line ->
                    if (i == PinnedLine) {
                        CarolsMessage(
                            state,
                            line,
                            colors,
                            most,
                            bubble,
                            messageFocus,
                            onMessage,
                        )
                        PinnedTag(state, colors)
                    } else {
                        Bubble(
                            line,
                            colors,
                            most,
                            Modifier.padding(top = if (line.gap) 8.dp else 0.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun whoColor(sender: Sender, colors: AmberPinColors) =
    when (sender) {
        Sender.Carol -> AmberPinColors.WhoCarol
        Sender.Dan -> AmberPinColors.WhoDan
        Sender.Maya -> AmberPinColors.WhoMaya
        Sender.Me -> colors.onMine
    }

private fun senderName(sender: Sender) =
    when (sender) {
        Sender.Carol -> Res.string.amberpin_carol
        Sender.Dan -> Res.string.amberpin_dan
        Sender.Maya -> Res.string.amberpin_maya
        Sender.Me -> null
    }

private val TheirShape =
    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
private val MyShape =
    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 6.dp, bottomStart = 18.dp)

@Composable
private fun Bubble(line: Line, colors: AmberPinColors, most: Dp, modifier: Modifier = Modifier) {
    val mine = line.sender == Sender.Me
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        BubbleBody(line, colors, most, modifier)
    }
}

@Composable
private fun BubbleBody(
    line: Line,
    colors: AmberPinColors,
    most: Dp,
    modifier: Modifier = Modifier,
) {
    val mine = line.sender == Sender.Me
    Column(
        modifier
            .widthIn(max = most)
            .then(
                if (mine) Modifier.background(colors.mine, MyShape)
                else
                    Modifier.background(colors.card, TheirShape)
                        .border(1.dp, colors.line, TheirShape),
            )
            .padding(start = 11.dp, end = 11.dp, top = 7.dp, bottom = 6.dp),
    ) {
        senderName(line.sender)?.let {
            BasicText(
                stringResource(it),
                Modifier.padding(bottom = 1.dp),
                style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                color = { whoColor(line.sender, colors) },
            )
        }
        TextWithTime(
            stringResource(line.text),
            stringResource(line.time),
            ink = if (mine) colors.onMine else colors.ink,
            timeInk = if (mine) colors.onMine.copy(alpha = .7f) else colors.muted,
        )
    }
}

@Composable
private fun TextWithTime(text: String, time: String, ink: Color, timeInk: Color) {
    // Not state: it is written while the text is measured and read straight after.
    val last = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(
        content = {
            BasicText(
                text,
                style = TextStyle(fontSize = 15.sp, lineHeight = 20.25.sp),
                color = { ink },
                onTextLayout = { last[0] = it },
            )
            BasicText(
                time,
                Modifier.padding(start = 6.dp, top = 6.dp),
                style = TextStyle(fontSize = 11.sp),
                color = { timeInk },
                maxLines = 1,
            )
        },
    ) { measurables, constraints ->
        val body = measurables[0].measure(constraints.copy(minWidth = 0))
        val stamp = measurables[1].measure(Constraints())
        val result = last[0]
        val lineRight =
            if (result != null && result.lineCount > 0) result.getLineRight(result.lineCount - 1)
            else body.width.toFloat()
        val fits = lineRight + stamp.width <= constraints.maxWidth
        val width =
            if (fits) maxOf(body.width, (lineRight + stamp.width).toInt())
            else maxOf(body.width, stamp.width)
        val height = if (fits) maxOf(body.height, stamp.height) else body.height + stamp.height
        layout(width.coerceAtMost(constraints.maxWidth), height) {
            body.place(0, 0)
            stamp.place(width - stamp.width, height - stamp.height)
        }
    }
}

@Composable
private fun CarolsMessage(
    state: AmberPinState,
    line: Line,
    colors: AmberPinColors,
    most: Dp,
    bubble: BubbleShot,
    focus: FocusRequester,
    onMessage: (LayoutCoordinates) -> Unit,
) {
    val density = LocalDensity.current
    val reduced = state.reducedMotion
    val glow by
        animateFloatAsState(
            if (state.glowing) 1f else 0f,
            if (reduced) snap() else tween(GlowFadeMs, easing = FastOutSlowInEasing),
        )
    val pinned = state.pinned
    val label =
        stringResource(
            if (pinned) Res.string.amberpin_message_pinned_label
            else Res.string.amberpin_message_label,
        )
    val action = stringResource(if (pinned) Res.string.amberpin_unpin else Res.string.amberpin_pin)
    var placed by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        BubbleBody(
            line,
            colors,
            most,
            Modifier.onGloballyPositioned(onMessage)
                .testTag("amberpin.message")
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    role = Role.Button
                    customActions =
                        listOf(
                            CustomAccessibilityAction(action) {
                                state.tapPin()
                                true
                            },
                        )
                    onClick {
                        state.openMenu()
                        true
                    }
                }
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (it.key) {
                        Key.Enter,
                        Key.Spacebar -> {
                            state.openMenu()
                            true
                        }
                        Key.Escape -> {
                            state.closeMenu()
                            true
                        }
                        else -> false
                    }
                }
                .focusRequester(focus)
                .focusable()
                .onGloballyPositioned { placed = it }
                .pointerInput(state) {
                    // On the screen, not the bubble: a scroll carries the bubble along with the
                    // finger.
                    fun onScreen(at: Offset): Offset =
                        (placed?.localToRoot(at) ?: at) / density.density
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val at = onScreen(down.position)
                        if (!state.pressDown(at.x, at.y)) return@awaitEachGesture
                        try {
                            while (true) {
                                val e = awaitPointerEvent()
                                val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val now = onScreen(ch.position)
                                state.pressMove(now.x, now.y)
                            }
                        } finally {
                            state.pressEnd()
                        }
                    }
                }
                .drawWithCache {
                    val d = density.density
                    val w = size.width / d
                    val h = size.height / d
                    val halo by lazy { glowHalo(w, h, d, AmberPinColors.GlowHalo) }
                    onDrawBehind {
                        if (glow <= 0f) return@onDrawBehind
                        drawIntoCanvas { canvas ->
                            val g = Canvas2D(canvas, size.width.toInt(), size.height.toInt())
                            g.scale(d, d)
                            val m = HaloPad
                            g.globalAlpha = glow
                            g.drawImage(halo, -m, -m, w + m * 2, h + m * 2)
                            g.globalAlpha = 1f
                            g.beginPath()
                            g.roundRect(
                                -1.5f,
                                -1.5f,
                                w + 3,
                                h + 3,
                                floatArrayOf(19.5f, 19.5f, 19.5f, 7.5f),
                            )
                            g.lineWidth = 3f
                            g.strokeStyle =
                                AmberPinColors.GlowRing.copy(
                                    alpha = AmberPinColors.GlowRing.alpha * glow,
                                )
                            g.stroke()
                        }
                    }
                }
                .drawWithContent { with(bubble) { drawAndTake() } },
        )
    }
}

// The glow's warm halo round a [w] by [h] bubble, painted once: only the shadow of its outline,
// which the canvas blurs.
private fun glowHalo(w: Float, h: Float, dpr: Float, color: Color): ImageBitmap {
    val m = HaloPad
    val g = Canvas2D.create(((w + m * 2) * dpr).roundToInt(), ((h + m * 2) * dpr).roundToInt())
    g.scale(dpr, dpr)
    g.translate(m, m)
    g.translate(-4000f, 0f)
    g.beginPath()
    g.roundRect(-4f, -4f, w + 8, h + 8, floatArrayOf(22f, 22f, 22f, 10f))
    g.setShadowColor(color)
    g.shadowBlur = 26 * dpr
    g.shadowOffsetX = 4000 * dpr
    g.fillStyle = "#000"
    g.fill()
    return g.bitmap.also { it.freeze() }
}

// Room round the bubble for the halo's blur, about three times its spread.
private const val HaloPad = 48f

@Composable
private fun PinnedTag(state: AmberPinState, colors: AmberPinColors) {
    val shown by
        animateFloatAsState(
            if (state.pinned) 1f else 0f,
            if (state.reducedMotion) snap() else tween(TagFadeMs),
        )
    Row(
        Modifier.padding(start = 4.dp, bottom = 4.dp)
            .height(15.dp)
            .graphicsLayer { alpha = shown }
            .testTag("amberpin.tag")
            .then(if (state.pinned) Modifier else Modifier.clearAndSetSemantics {}),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Bead(colors, 8.dp)
        BasicText(
            stringResource(Res.string.amberpin_pinned),
            style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
            color = { colors.amberInk },
        )
    }
}

@Composable
private fun Bead(colors: AmberPinColors, size: Dp) {
    Canvas(Modifier.size(size)) {
        drawCircle(
            Brush.radialGradient(
                0f to AmberPinColors.BeadLight,
                .55f to AmberPinColors.BeadMid,
                1f to AmberPinColors.BeadDeep,
                center = Offset(this.size.width * .35f, this.size.height * .3f),
                radius = this.size.minDimension * .75f,
            ),
        )
    }
}

@Composable
private fun PinnedBar(
    state: AmberPinState,
    colors: AmberPinColors,
    piece: AmberPiece?,
    gemMade: Int,
    cabs: CabCache,
) {
    val density = LocalDensity.current
    val shown by
        animateFloatAsState(
            if (state.pinned) 1f else 0f,
            if (state.reducedMotion) snap()
            else tween(BarSlideMs, easing = CubicBezierEasing(.45f, 0f, .2f, 1f)),
        )
    val label = stringResource(Res.string.amberpin_bar_label)
    val unpin = stringResource(Res.string.amberpin_unpin)
    Row(
        Modifier.fillMaxWidth()
            .height(AmberPinState.BarH.dp)
            .graphicsLayer { translationY = -(1 - shown) * size.height * 1.01f }
            .background(colors.bar)
            .drawBehind {
                drawLine(
                    colors.line,
                    Offset(0f, size.height - .5f.dp.toPx()),
                    Offset(size.width, size.height - .5f.dp.toPx()),
                    1.dp.toPx(),
                )
            }
            .keepSystemGesturesOff()
            .testTag("amberpin.bar")
            .then(
                if (state.pinned)
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = label
                        role = Role.Button
                        onClick {
                            state.jump()
                            true
                        }
                        customActions =
                            listOf(
                                CustomAccessibilityAction(unpin) {
                                    state.unpin()
                                    true
                                },
                            )
                    }
                else Modifier.clearAndSetSemantics {},
            )
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.Enter,
                    Key.Spacebar -> {
                        state.jump()
                        true
                    }
                    Key.Delete,
                    Key.Backspace -> {
                        state.unpin()
                        true
                    }
                    else -> false
                }
            }
            .focusable(enabled = state.pinned)
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val d = density.density
                    if (!state.holdDown(down.position.x / d, down.position.y / d)) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    var cancel = true
                    try {
                        while (true) {
                            val e = awaitPointerEvent()
                            val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                cancel = false
                                break
                            }
                            ch.consume()
                            state.holdMove(ch.position.x / d, ch.position.y / d)
                        }
                    } finally {
                        state.holdEnd(cancel)
                    }
                }
            }
            .padding(start = CabLeft.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Canvas(Modifier.size(CabW.dp, CabH.dp).testTag("amberpin.cab")) {
            state.frame
            gemMade
            val p = piece ?: return@Canvas
            val gem = p.gem ?: return@Canvas
            val alpha =
                when (state.phase) {
                    AmberPhase.Lift -> smooth(.72f, 1f, state.lift)
                    AmberPhase.Descend -> smooth(.72f, 1f, 1 - state.descend)
                    else -> 1f
                }
            if (alpha <= 0f) return@Canvas
            val d = density.density
            drawIntoCanvas { canvas ->
                val g = Canvas2D(canvas, size.width.toInt(), size.height.toInt())
                g.scale(d, d)
                val m = CabShadowPad
                g.globalAlpha = alpha
                g.drawImage(cabs.shadow(d), -m, -m, CabW + m * 2, CabH + m * 2)
                g.drawImage(cabs.cab(p, gem, state.warm, d), 0f, 0f, CabW, CabH)
                g.globalAlpha = 1f
            }
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                stringResource(Res.string.amberpin_pinned_message),
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = { colors.amberInk },
            )
            BasicText(
                stringResource(Res.string.amberpin_pinned_preview),
                style = TextStyle(fontSize = 13.5.sp),
                color = { colors.ink },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Canvas(Modifier.size(18.dp)) {
            val k = size.width / 24f
            val p =
                Path().apply {
                    moveTo(6f * k, 9f * k)
                    lineTo(12f * k, 15f * k)
                    lineTo(18f * k, 9f * k)
                }
            drawPath(p, colors.muted, style = IconStroke(2f * k))
        }
    }
}

@Composable
private fun Menu(
    state: AmberPinState,
    colors: AmberPinColors,
    layout: AmberPinLayout,
    chat: Rect,
    messageFocus: FocusRequester,
) {
    val reduced = state.reducedMotion
    val open = state.menuOpen
    val shown =
        animateFloatAsState(if (open) 1f else 0f, if (reduced) snap() else tween(MenuFadeMs))
    val present by remember { derivedStateOf { state.menuOpen || shown.value > 0f } }
    if (!present) return
    val below = state.menuBelow
    val density = LocalDensity.current
    val pinFocus = remember { FocusRequester() }
    // Latched while open: closing disables the items, which drops focus before the close is seen.
    val focusInside = remember { booleanArrayOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(Res.string.amberpin_menu)
    Row(
        Modifier.offset {
                val m = layout.message
                val x = m.left.coerceIn(8f, maxOf(8f, layout.width - 200f))
                val y =
                    if (below) minOf(m.bottom + 8f, chat.bottom - 50f)
                    else m.top - AmberPinState.MenuRise
                IntOffset((x * density.density).toInt(), (y * density.density).toInt())
            }
            .onFocusChanged { if (state.menuOpen) focusInside[0] = it.hasFocus }
            .onGloballyPositioned {
                val at = it.positionInRoot()
                layout.menu =
                    Rect(
                        at.x / density.density,
                        at.y / density.density,
                        (at.x + it.size.width) / density.density,
                        (at.y + it.size.height) / density.density,
                    )
            }
            .graphicsLayer {
                val k = shown.value
                alpha = k
                val s = .96f + .04f * k
                scaleX = s
                scaleY = s
                translationY = (1 - k) * 6.dp.toPx() * if (below) -1 else 1
                transformOrigin = TransformOrigin(.3f, if (below) 0f else 1f)
            }
            .background(colors.card, RoundedCornerShape(14.dp))
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .padding(4.dp)
            .testTag("amberpin.menu")
            .then(
                if (open) Modifier.semantics { contentDescription = label }
                else Modifier.clearAndSetSemantics {},
            )
            .onKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) {
                    state.closeMenu()
                    true
                } else false
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        MenuItem(
            stringResource(Res.string.amberpin_reply),
            colors.ink,
            open,
            interaction,
        ) {
            state.closeMenu()
        }
        MenuItem(stringResource(Res.string.amberpin_copy), colors.ink, open, interaction) {
            state.closeMenu()
        }
        MenuItem(
            stringResource(
                if (state.pinned) Res.string.amberpin_unpin else Res.string.amberpin_pin,
            ),
            colors.amberInk,
            open,
            interaction,
            Modifier.focusRequester(pinFocus).testTag("amberpin.pin"),
            leading = { Bead(colors, 10.dp) },
        ) {
            state.tapPin()
        }
    }
    LaunchedEffect(open) {
        if (open) {
            pinFocus.requestFocus()
        } else if (focusInside[0]) {
            focusInside[0] = false
            messageFocus.requestFocus()
        }
    }
}

@Composable
private fun MenuItem(
    text: String,
    ink: Color,
    enabled: Boolean,
    interaction: MutableInteractionSource,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .heightIn(min = 38.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        BasicText(
            text,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = { ink },
        )
    }
}

@Composable
private fun Composer(colors: AmberPinColors) {
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawLine(colors.line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp)
            .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.weight(1f)
                .heightIn(min = 40.dp)
                .background(colors.card, RoundedCornerShape(20.dp))
                .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                stringResource(Res.string.amberpin_composer),
                style = TextStyle(fontSize = 15.sp),
                color = { colors.muted },
            )
        }
        Box(
            Modifier.size(40.dp).background(colors.mine, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(18.dp)) {
                val k = size.width / 24f
                val p =
                    Path().apply {
                        moveTo(5f * k, 12f * k)
                        lineTo(18f * k, 12f * k)
                        moveTo(13f * k, 6f * k)
                        lineTo(19f * k, 12f * k)
                        lineTo(13f * k, 18f * k)
                    }
                drawPath(p, colors.onMine, style = IconStroke(2.2f * k))
            }
        }
    }
}

// The prototype's CSS transitions, 1.3 times slower: the glow .5 s, the tag .4 s, the bar .45 s
// and the menu .2 s.
private const val GlowFadeMs = 650
private const val TagFadeMs = 520
private const val BarSlideMs = 585
private const val MenuFadeMs = 260
