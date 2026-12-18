package dev.dimvlachos.lab.core.presentation.components.marblecrop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.playVaried
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.MarbleCropColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.marblecrop_cancel
import dev.dimvlachos.lab.resources.marblecrop_caption
import dev.dimvlachos.lab.resources.marblecrop_crop_saved_said
import dev.dimvlachos.lab.resources.marblecrop_cropped_said
import dev.dimvlachos.lab.resources.marblecrop_dims
import dev.dimvlachos.lab.resources.marblecrop_done
import dev.dimvlachos.lab.resources.marblecrop_original
import dev.dimvlachos.lab.resources.marblecrop_photo
import dev.dimvlachos.lab.resources.marblecrop_photo_saved_said
import dev.dimvlachos.lab.resources.marblecrop_reset
import dev.dimvlachos.lab.resources.marblecrop_reset_said
import dev.dimvlachos.lab.resources.marblecrop_saved
import dev.dimvlachos.lab.resources.marblecrop_sixteen_nine
import dev.dimvlachos.lab.resources.marblecrop_square
import dev.dimvlachos.lab.resources.marblecrop_three_two
import dev.dimvlachos.lab.resources.marblecrop_title
import dev.dimvlachos.lab.resources.marblecrop_undo
import dev.dimvlachos.lab.resources.marblecrop_undone_said
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal val MarbleCropSounds =
    setOf(
        Sound.MarbleStrike1,
        Sound.MarbleStrike2,
        Sound.MarbleStrike3,
        Sound.MarbleFuse,
        Sound.MarblePolish,
    )

private val Strikes = listOf(Sound.MarbleStrike1, Sound.MarbleStrike2, Sound.MarbleStrike3)

// In dp from the crop's top left, for the script's finger.
internal class MarbleCropPlaces {
    var done = Offset.Zero
    var undo = Offset.Zero
    var reset = Offset.Zero
    val aspects = mutableMapOf<Aspect, Offset>()
    var width = 0f
    var height = 0f
}

@Composable
internal fun MarbleChiselCrop(
    state: MarbleCropState,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
    places: MarbleCropPlaces = remember { MarbleCropPlaces() },
    onTouch: () -> Unit = {},
) {
    val dark = LabTheme.isDark
    val colors = if (dark) MarbleCropColors.Dark else MarbleCropColors.Light
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    // The stone is plain state: frame tells the drawing and the buttons it stepped, and wake tells
    // the sleeping loop it changed.
    var frame by remember { mutableIntStateOf(0) }
    var wake by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf(false) }
    var savings by remember { mutableIntStateOf(0) }
    var said by remember { mutableStateOf("") }
    var laidOut by remember { mutableStateOf(DpBox(0f, 0f, 0f, 0f)) }

    LaunchedEffect(savings) {
        if (savings == 0) return@LaunchedEffect
        delay(SavedMs)
        saved = false
    }
    LaunchedEffect(state, sounds) {
        val random = Random.Default
        suspend fun dims(rect: CropRect): String {
            val (w, h) = MarbleCropState.pixels(rect)
            return getString(Res.string.marblecrop_dims, w.toString(), h.toString())
        }
        // Cleared first, so saying the same thing twice is heard twice.
        fun say(text: StringResource, rect: CropRect?) {
            scope.launch {
                said = ""
                delay(30)
                said = if (rect == null) getString(text) else getString(text, dims(rect))
            }
        }
        val listener: (MarbleEvent) -> Unit = { event ->
            when (event) {
                is MarbleEvent.Strike ->
                    sounds.playVaried(Strikes[random.nextInt(Strikes.size)], event.volume)
                MarbleEvent.Fuse -> sounds.play(Sound.MarbleFuse)
                MarbleEvent.Polish -> sounds.play(Sound.MarblePolish)
                is MarbleEvent.Cropped -> say(Res.string.marblecrop_cropped_said, event.to)
                is MarbleEvent.Undone -> say(Res.string.marblecrop_undone_said, event.to)
                MarbleEvent.Reset -> say(Res.string.marblecrop_reset_said, CropRect.Full)
                is MarbleEvent.Saved -> {
                    saved = true
                    savings++
                    if (event.crop.isFull) say(Res.string.marblecrop_photo_saved_said, null)
                    else say(Res.string.marblecrop_crop_saved_said, event.crop)
                }
            }
        }
        val waker: () -> Unit = { wake++ }
        state.onEvent = listener
        state.onWake = waker
        try {
            awaitCancellation()
        } finally {
            if (state.onEvent === listener) state.onEvent = null
            if (state.onWake === waker) state.onWake = null
        }
    }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                // At rest the loop sleeps, until a touch, a button or the script moves the stone.
                if (!state.busy) {
                    frame++
                    val seen = wake
                    snapshotFlow { wake }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    state.step(dt)
                }
                frame++
            }
        }
    }

    remember { BakedClaim() }
    val scale = min(density, MarbleStone.MaxScale)
    val stone by
        produceState(Baked.stone, laidOut.w, laidOut.h, scale) {
            val s = laidOut
            if (s.w <= 0f) return@produceState
            val p = state.photo
            val key = listOf(s.w, s.h, p.w, p.h, scale)
            if (Baked.stoneKey == key) {
                value = Baked.stone
                return@produceState
            }
            val art =
                withContext(Dispatchers.Default) {
                    MarbleStone.bake(s.w, s.h, p.w, p.h, scale)
                }
            Baked.stoneKey = key
            Baked.stone = art
            value = art
        }
    val shadow by
        produceState(Baked.shadow, laidOut.w, laidOut.h, scale, dark) {
            val s = laidOut
            if (s.w <= 0f) return@produceState
            val key = listOf(s.w, s.h, scale, dark)
            if (Baked.shadowKey == key) {
                value = Baked.shadow
                return@produceState
            }
            val art =
                withContext(Dispatchers.Default) {
                    MarbleStone.shadow(s.w, s.h, scale, dark)
                }
            Baked.shadowKey = key
            Baked.shadow = art
            value = art
        }
    val painter = remember { MarbleCropPainter() }

    BoxWithConstraints(modifier.background(colors.screen)) {
        val short = maxHeight < 680.dp
        val wide = isWideStage(maxWidth, maxHeight)
        val screenW = maxWidth.value
        val screenH = maxHeight.value
        var origin by remember { mutableStateOf(Offset.Zero) }
        fun place(at: androidx.compose.ui.layout.LayoutCoordinates): Offset {
            val c = at.boundsInRoot().center
            return Offset((c.x - origin.x) / density, (c.y - origin.y) / density)
        }
        Column(
            Modifier.fillMaxSize().onGloballyPositioned {
                origin = it.positionInRoot()
                places.width = it.size.width / density
                places.height = it.size.height / density
            },
        ) {
            Bar(
                colors,
                saved,
                onCancel = {
                    onTouch()
                    state.reset()
                },
                onDone = {
                    onTouch()
                    state.done()
                },
                onDonePlaced = { places.done = place(it) },
            )
            val photo = stringResource(Res.string.marblecrop_photo)
            val stage =
                Modifier.onGloballyPositioned {
                        val at = it.positionInRoot() - origin
                        state.layout(
                            screenW,
                            screenH,
                            DpBox(
                                at.x / density,
                                at.y / density,
                                it.size.width / density,
                                it.size.height / density,
                            ),
                        )
                        laidOut = state.slab
                    }
                    .semantics {
                        contentDescription = photo
                        role = Role.Image
                    }
                    .pointerInput(state) { carve(state, onTouch) }
            val controls: @Composable () -> Unit = {
                Meta(state, colors, short) { frame }
                Aspects(
                    state,
                    colors,
                    { frame + wake },
                    { a, at -> places.aspects[a] = place(at) },
                ) {
                    onTouch()
                    state.aspect(it)
                }
                Tools(
                    state,
                    colors,
                    short,
                    { frame + wake },
                    onUndoPlaced = { places.undo = place(it) },
                    onResetPlaced = { places.reset = place(it) },
                    onUndo = {
                        onTouch()
                        state.undo()
                    },
                    onReset = {
                        onTouch()
                        state.reset()
                    },
                )
            }
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxHeight().then(stage))
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        controls()
                    }
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().then(stage))
                controls()
            }
        }
        // The side and corner chisels reach into the screen's edges, where Android's back gesture
        // would take a drag that starts on their handles: their grips keep it off.
        for (id in EdgeChisels) {
            Box(
                Modifier.offset {
                        frame
                        val h = state.handle(id)
                        IntOffset(
                            ((h.x - GripDp / 2) * density).roundToInt(),
                            ((h.y - GripDp / 2) * density).roundToInt(),
                        )
                    }
                    .size(GripDp.dp)
                    .keepSystemGesturesOff(),
            )
        }
        // Over everything, as the prototype's canvas is: chips fall off the block across the bars.
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            frame
            val art = stone ?: return@Canvas
            val sh = shadow ?: return@Canvas
            if (state.photo.w <= 0f) return@Canvas
            drawIntoCanvas { canvas ->
                val c = Canvas2D(canvas, size.width.toInt(), size.height.toInt())
                c.scale(density, density)
                painter.draw(c, state, art, sh, dark)
            }
        }
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                if (said.isNotEmpty()) contentDescription = said
            },
        )
    }
}

// A second finger is ignored only while one holds a chisel: a thumb resting on the stone leaves
// the chisels free.
private suspend fun PointerInputScope.carve(state: MarbleCropState, onTouch: () -> Unit) {
    awaitEachGesture {
        fun at(p: Offset) = Offset(p.x / density + state.stage.x, p.y / density + state.stage.y)
        var held: PointerId? = null
        try {
            do {
                val e = awaitPointerEvent()
                val id = held
                if (id == null) {
                    for (ch in e.changes) {
                        if (!ch.changedToDownIgnoreConsumed()) continue
                        onTouch()
                        val p = at(ch.position)
                        if (state.pressStart(p.x, p.y)) {
                            held = ch.id
                            ch.consume()
                            break
                        }
                    }
                } else {
                    val ch = e.changes.firstOrNull { it.id == id }
                    if (ch != null) {
                        val p = at(ch.position)
                        state.pressMove(p.x, p.y)
                        ch.consume()
                    }
                    if (ch == null || !ch.pressed) {
                        held = null
                        state.pressEnd()
                    }
                }
            } while (e.changes.any { it.pressed })
        } finally {
            if (held != null) state.pressEnd()
        }
    }
}

@Composable
private fun Bar(
    colors: MarbleCropColors,
    saved: Boolean,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    onDonePlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        TextButton(
            stringResource(Res.string.marblecrop_cancel),
            Modifier.align(Alignment.CenterStart),
            onClick = onCancel,
        ) {
            colors.ink
        }
        BasicText(
            stringResource(Res.string.marblecrop_title),
            Modifier.align(Alignment.Center).semantics { heading() },
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = { colors.ink },
        )
        val ink by animateColorAsState(if (saved) colors.muted else colors.accent, tween(400))
        val done = stringResource(Res.string.marblecrop_done)
        val savedLabel = stringResource(Res.string.marblecrop_saved)
        Box(
            Modifier.align(Alignment.CenterEnd)
                .heightIn(min = 40.dp)
                .widthIn(min = 64.dp)
                .onGloballyPositioned(onDonePlaced)
                .clickable(interactionSource = null, indication = null, role = Role.Button) {
                    onDone()
                }
                .semantics { contentDescription = if (saved) savedLabel else done }
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            // Two words with nothing in common to morph: an eased crossfade, both right-aligned.
            AnimatedContent(
                saved,
                transitionSpec = {
                    fadeIn(tween(450, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(450, easing = FastOutSlowInEasing))
                },
                contentAlignment = Alignment.CenterEnd,
            ) { on ->
                // The button's own label speaks, so the word fading out isn't read with it.
                BasicText(
                    if (on) savedLabel else done,
                    Modifier.clearAndSetSemantics {},
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight(650)),
                    color = { ink },
                )
            }
        }
    }
}

@Composable
private fun TextButton(
    label: String,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    ink: () -> Color,
) {
    BasicText(
        label,
        modifier
            .heightIn(min = 40.dp)
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
        color = ink,
    )
}

@Composable
private fun Meta(
    state: MarbleCropState,
    colors: MarbleCropColors,
    short: Boolean,
    tick: () -> Int,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = if (short) 2.dp else 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicText(
            stringResource(Res.string.marblecrop_caption),
            style = TextStyle(fontSize = 13.sp),
            color = { colors.muted },
            maxLines = 1,
        )
        val dims by
            remember(state) {
                derivedStateOf { tick().let { MarbleCropState.pixels(state.visible) } }
            }
        val (w, h) = dims
        BasicText(
            stringResource(Res.string.marblecrop_dims, w.toString(), h.toString()),
            style =
                TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
            color = { colors.ink },
            maxLines = 1,
        )
    }
}

private val AspectLabels =
    mapOf(
        Aspect.Original to Res.string.marblecrop_original,
        Aspect.Square to Res.string.marblecrop_square,
        Aspect.ThreeTwo to Res.string.marblecrop_three_two,
        Aspect.SixteenNine to Res.string.marblecrop_sixteen_nine,
    )

@Composable
private fun Aspects(
    state: MarbleCropState,
    colors: MarbleCropColors,
    tick: () -> Int,
    onPlaced: (Aspect, androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onAspect: (Aspect) -> Unit,
) {
    // At a large font the chips outgrow the row: it scrolls, so 16:9 stays in reach.
    Box(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val lit by
                remember(state) {
                    derivedStateOf { tick().let { Aspect.entries.filter(state::isLit) } }
                }
            for (a in Aspect.entries) {
                val on = a in lit
                val back by animateColorAsState(if (on) colors.ink else colors.chip, tween(300))
                val ink by animateColorAsState(if (on) colors.screen else colors.ink, tween(300))
                BasicText(
                    stringResource(AspectLabels.getValue(a)),
                    Modifier.onGloballyPositioned { onPlaced(a, it) }
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .drawBehind { drawRect(back) }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                        ) {
                            onAspect(a)
                        }
                        .semantics { selected = on }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = { ink },
                    maxLines = 1,
                )
            }
        }
    }
}

private val UndoIcon =
    listOf("M9 7L4.5 11.5 9 16", "M5 11.5h9.5a5 5 0 0 1 0 10H11").map {
        PathParser().parsePathString(it).toPath()
    }
private val ResetIcon =
    listOf("M4.5 12a7.5 7.5 0 1 0 2.2 -5.3", "M4.5 3.8v3.6h3.6").map {
        PathParser().parsePathString(it).toPath()
    }

@Composable
private fun Tools(
    state: MarbleCropState,
    colors: MarbleCropColors,
    short: Boolean,
    tick: () -> Int,
    onUndoPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onResetPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onUndo: () -> Unit,
    onReset: () -> Unit,
) {
    val canUndo by remember(state) { derivedStateOf { tick().let { state.canUndo } } }
    val canReset by remember(state) { derivedStateOf { tick().let { state.canReset } } }
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawLine(
                    colors.line,
                    Offset(0f, .5f * density),
                    Offset(size.width, .5f * density),
                    1 * density,
                )
            }
            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = if (short) 6.dp else 12.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Tool(
            stringResource(Res.string.marblecrop_undo),
            UndoIcon,
            canUndo,
            colors,
            onUndoPlaced,
            onUndo,
        )
        Tool(
            stringResource(Res.string.marblecrop_reset),
            ResetIcon,
            canReset,
            colors,
            onResetPlaced,
            onReset,
        )
    }
}

@Composable
private fun Tool(
    label: String,
    icon: List<androidx.compose.ui.graphics.Path>,
    enabled: Boolean,
    colors: MarbleCropColors,
    onPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
) {
    val ink = if (enabled) colors.ink else colors.muted
    Column(
        Modifier.widthIn(min = 64.dp)
            .heightIn(min = 48.dp)
            .onGloballyPositioned(onPlaced)
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .alpha(if (enabled) 1f else .5f)
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Canvas(Modifier.size(22.dp)) {
            val k = size.width / 24f
            scale(k, k, pivot = Offset.Zero) {
                for (p in icon) {
                    drawPath(
                        p,
                        ink,
                        style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
        BasicText(
            label,
            style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
            color = { ink },
        )
    }
}

// Kept while a crop is on screen: Watch composes the demo afresh, and the new crop draws the
// stone at once rather than behind a blank frame while it bakes again.
private object Baked {
    var stoneKey: List<Any>? = null
    var stone: MarbleStoneArt? = null
    var shadowKey: List<Any>? = null
    var shadow: ImageBitmap? = null
    var users = 0

    fun release() {
        stoneKey = null
        stone = null
        shadowKey = null
        shadow = null
    }
}

// Counted from composition, before the crop it replaces is forgotten, so a Watch keeps the stone
// and leaving the demo lets it go.
private class BakedClaim : RememberObserver {
    init {
        Baked.users++
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = letGo()

    override fun onAbandoned() = letGo()

    private fun letGo() {
        if (--Baked.users == 0) Baked.release()
    }
}

private val EdgeChisels = listOf(Chisel.L, Chisel.R, Chisel.TL, Chisel.TR, Chisel.BR, Chisel.BL)

private const val GripDp = 2 * (MarbleCropState.HitRadius + MarbleCropState.SideTie)
private const val SavedMs = 3120L
