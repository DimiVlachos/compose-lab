package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.archivo_extrabold
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.snowfootprints_add_time
import dev.dimvlachos.lab.resources.snowfootprints_brush
import dev.dimvlachos.lab.resources.snowfootprints_cant_see
import dev.dimvlachos.lab.resources.snowfootprints_here
import dev.dimvlachos.lab.resources.snowfootprints_hidden
import dev.dimvlachos.lab.resources.snowfootprints_hint
import dev.dimvlachos.lab.resources.snowfootprints_hint_ended
import dev.dimvlachos.lab.resources.snowfootprints_hour_left
import dev.dimvlachos.lab.resources.snowfootprints_map
import dev.dimvlachos.lab.resources.snowfootprints_map_here
import dev.dimvlachos.lab.resources.snowfootprints_map_hidden
import dev.dimvlachos.lab.resources.snowfootprints_minutes_left
import dev.dimvlachos.lab.resources.snowfootprints_said_brushing
import dev.dimvlachos.lab.resources.snowfootprints_said_hour
import dev.dimvlachos.lab.resources.snowfootprints_said_hour_up
import dev.dimvlachos.lab.resources.snowfootprints_said_minutes
import dev.dimvlachos.lab.resources.snowfootprints_said_started
import dev.dimvlachos.lab.resources.snowfootprints_said_stopped
import dev.dimvlachos.lab.resources.snowfootprints_share_again
import dev.dimvlachos.lab.resources.snowfootprints_sharing_ended
import dev.dimvlachos.lab.resources.snowfootprints_sharing_with
import dev.dimvlachos.lab.resources.snowfootprints_stop
import dev.dimvlachos.lab.resources.snowfootprints_walking
import dev.dimvlachos.lab.resources.snowfootprints_you
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val ArrivalMillis = 300
private const val ThemeMillis = 400
private const val BrushHalf = 38f
private const val GestureClear = 156f
private const val DriftSteps = 192f
private const val CardBelow = 14
private const val CardAbove = 12
// The room the card keeps beyond its words, before a button counts as fitting beside them.
private const val CardSpare = 6
// The header's own edge, which the card's snow may lie on.
private const val HeaderSpare = 4f
// A count in words that are filled in after they are composed.
private const val Count = "%1\$d"

internal class SnowFriend(val name: String, val firstName: String)

private class SnowStill(val left: Int, val top: Int, val image: ImageBitmap)

private class SnowPicture(
    val colors: SnowFootprintsColors,
    val scale: Float,
    val pixels: IntSize,
    val clear: ImageBitmap,
    val covered: ImageBitmap?,
    val patches: List<SnowStill>,
)

// Outlives a restart of the demo, so that Watch again doesn't bake the ground anew.
@Stable
internal class SnowScene(val state: SnowFootprintsState) {
    var ground by mutableStateOf<SnowGround?>(null)
    var covered by mutableStateOf<ImageBitmap?>(null)
    var tick by mutableIntStateOf(0)
    var arrival = Animatable(0f)

    // The middle of Stop, in dp of the stage: a demo's scripted finger taps it.
    var toggleAt: Offset? = null

    private val departure = Animatable(1f)
    private var leaving by mutableStateOf<SnowPicture?>(null)
    private val layer by lazy { Paint() }

    // One bake at a time: a cancelled one still has its stage to finish.
    private val baking = Mutex()

    // How much of the ground being left still shows.
    val fade: Float
        get() = if (leaving == null) 0f else departure.value

    val leftColors: SnowFootprintsColors?
        get() = leaving?.colors

    suspend fun follow(town: SnowTown, colors: SnowFootprintsColors, bakeOn: CoroutineContext) =
        coroutineScope {
            if (ground.let { it != null && it.bake.town !== town }) {
                ground = null
                covered = null
                leaving = null
                arrival.snapTo(0f)
            }
            // Eased on while the next ground bakes, or a switch inside one of these would leave the
            // stage half way through it.
            val arriving = ground != null
            if (arriving) launch { arrive() }
            val departing = if (leaving != null) launch { depart() } else null
            if (ground?.bake?.colors !== colors) {
                val bake = baked(bakeOn) { check -> bakeSnowGround(town, colors, check) }
                // A theme switch under the closing snow must not bare the map while it catches up.
                val snowed =
                    if (ground != null && state.cover > 0f) baked(bakeOn) { bake.covered() }
                    else null
                departing?.join()
                swap(bake, snowed)
                if (leaving != null) launch { depart() }
            }
            if (!arriving) launch { arrive() }
            val bake = ground?.bake ?: return@coroutineScope
            if (covered == null) covered = baked(bakeOn) { bake.covered() }
        }

    // The trail goes back under the snow by way of plain snow, never by a cut.
    suspend fun startOver() {
        arrival.animateTo(0f, tween(ThemeMillis))
        state.reset()
        arrive()
    }

    private suspend fun arrive() {
        arrival.animateTo(1f, tween(ArrivalMillis))
    }

    private suspend fun depart() {
        departure.animateTo(0f, tween(ThemeMillis))
        leaving = null
    }

    private suspend fun <T> baked(on: CoroutineContext, stages: (check: () -> Unit) -> T): T =
        baking.withLock {
            withContext(on) { stages { ensureActive() } }
        }

    private suspend fun swap(bake: SnowGroundBake, snowed: ImageBitmap?) {
        val shown = ground
        if (shown != null) {
            departure.snapTo(1f)
            leaving =
                SnowPicture(
                    colors = shown.bake.colors,
                    scale = shown.bake.scale,
                    pixels = IntSize(shown.bake.width, shown.bake.height),
                    clear = shown.bake.clear,
                    covered = covered,
                    patches =
                        shown.patches.mapNotNull { patch ->
                            patch.image?.let { SnowStill(patch.left, patch.top, it) }
                        },
                )
        }
        covered = snowed
        ground = SnowGround(bake)
    }

    fun DrawScope.drawGround(origin: Offset) {
        val live = ground ?: return
        val bake = live.bake
        val pixels = IntSize(bake.width, bake.height)
        asOnePicture(arrival.value) {
            drawWhole(bake.scale, pixels, bake.clear, origin)
            val patches = live.patches
            for (i in patches.indices) {
                val patch = patches[i]
                val image = patch.image ?: continue
                drawPatch(bake.scale, image, patch.left, patch.top, origin)
            }
            if (state.cover > 0f) {
                covered?.let { drawWhole(bake.scale, pixels, it, origin, state.cover) }
            }
        }
        val old = leaving ?: return
        asOnePicture(arrival.value * departure.value) {
            drawWhole(old.scale, old.pixels, old.clear, origin)
            for (i in old.patches.indices) {
                val patch = old.patches[i]
                drawPatch(old.scale, patch.image, patch.left, patch.top, origin)
            }
            if (state.cover > 0f) {
                old.covered?.let { drawWhole(old.scale, old.pixels, it, origin, state.cover) }
            }
        }
    }

    // Faded as one: patches faded each over their own ground would show as squares.
    private inline fun DrawScope.asOnePicture(alpha: Float, draw: () -> Unit) {
        if (alpha <= 0f) return
        if (alpha >= 1f) {
            draw()
            return
        }
        layer.alpha = alpha
        drawContext.canvas.saveLayer(size.toRect(), layer)
        draw()
        drawContext.canvas.restore()
    }
}

private fun DrawScope.drawWhole(
    scale: Float,
    pixels: IntSize,
    image: ImageBitmap,
    origin: Offset,
    alpha: Float = 1f,
) {
    val per = density / scale
    drawImage(
        image,
        dstOffset = IntOffset(origin.x.toInt(), origin.y.toInt()),
        dstSize = IntSize((pixels.width * per).roundToInt(), (pixels.height * per).roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Low,
    )
}

private fun DrawScope.drawPatch(
    scale: Float,
    image: ImageBitmap,
    left: Int,
    top: Int,
    origin: Offset,
) {
    val per = density / scale
    val x = (left * per).roundToInt()
    val y = (top * per).roundToInt()
    drawImage(
        image,
        srcOffset = IntOffset(1, 1),
        srcSize = IntSize(SnowPatchSize, SnowPatchSize),
        dstOffset = IntOffset(origin.x.toInt() + x, origin.y.toInt() + y),
        dstSize =
            IntSize(
                ((left + SnowPatchSize) * per).roundToInt() - x,
                ((top + SnowPatchSize) * per).roundToInt() - y,
            ),
        filterQuality = FilterQuality.Low,
    )
}

// The mean of the lit snow, by the light and tone curve the ground is baked with.
private fun SnowFootprintsColors.snowMean(): Color {
    fun lit(channel: Int): Float {
        val light = ambient[channel] * .88f + sunlight[channel] * .455f
        return if (light > .82f) 1f - .18f * exp(-(light - .82f) / .18f) else light
    }
    return Color(lit(0), lit(1), lit(2))
}

private class SnowFonts(val medium: FontFamily, val bold: FontFamily, val count: FontFamily)

@Composable
private fun snowFonts(): SnowFonts {
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    val count = Font(Res.font.archivo_extrabold, FontWeight.ExtraBold)
    return remember(medium, bold, count) {
        SnowFonts(FontFamily(medium), FontFamily(bold), FontFamily(count))
    }
}

@Composable
internal fun SnowFootprintsMap(
    scene: SnowScene,
    friend: SnowFriend,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets(0, 0, 0, 0),
    onTouch: () -> Unit = {},
    onEvent: (SnowEvent) -> Unit = {},
    bakeOn: CoroutineContext = Dispatchers.Default,
) {
    val state = scene.state
    val dark = LabTheme.isDark
    val colors = if (dark) SnowFootprintsColors.Dark else SnowFootprintsColors.Light
    val mean = remember(colors) { colors.snowMean() }
    val page = LabTheme.colors.background
    val density = LocalDensity.current
    val fonts = snowFonts()
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val touched by rememberUpdatedState(onTouch)
    val forward by rememberUpdatedState(onEvent)
    // A kept scene's town already has its card's room, and must not be laid out without it.
    var cardRoom by remember(scene) { mutableFloatStateOf(state.town?.cardRoom ?: SnowCardRoom) }
    var saying by remember(scene) { mutableStateOf<SnowEvent.Said?>(null) }

    val reducedMotion = rememberReducedMotion()
    SideEffect { state.reducedMotion = reducedMotion }

    DisposableEffect(state) {
        val listener: (SnowEvent) -> Unit = {
            if (it is SnowEvent.Said) saying = it
            forward(it)
        }
        state.onEvent = listener
        onDispose { if (state.onEvent === listener) state.onEvent = {} }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // A preview's renderer runs frames too, which would walk the pose it was given away.
    val posed = LocalInspectionMode.current
    LaunchedEffect(scene, lifecycle) {
        if (posed) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                val ground = scene.ground
                if (ground == null || (state.asleep && ground.rested)) {
                    val seen = state.frame to ground
                    snapshotFlow { state.frame to scene.ground }.first { it != seen }
                    last = 0L
                    continue
                }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    state.advance(dt)
                    scene.ground?.update(state, dt)
                    scene.tick++
                }
            }
        }
    }

    val you = stringResource(Res.string.snowfootprints_you)
    val youLayout = remember(you, fonts, density) { youLabel(you, measurer, fonts.bold, density) }
    // By theme: the map wears the colours of the ground it shows, which lags the theme's own.
    val wardrobe =
        remember(density.density, youLayout) { mutableMapOf<SnowFootprintsColors, SnowSprites>() }
    val wear: (SnowFootprintsColors) -> SnowSprites = { worn ->
        wardrobe.getOrPut(worn) { SnowSprites(density, worn, youLayout) }
    }
    val sprites = wear(colors)

    var stage by remember { mutableStateOf<LayoutCoordinates?>(null) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind { drawRect(mean) }
            // On the parent of everything: a sibling under the map would never see a touch.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched()
                }
            }
            .windowInsetsPadding(insets)
            .onPlaced { stage = it },
    ) {
        val wide = isWideStage(maxWidth, maxHeight)
        val stageWidth = maxWidth.value
        val stageHeight = maxHeight.value
        // Laid out while composing, so that the first frame's words already know the walk.
        val town =
            remember(scene, stageWidth, stageHeight, cardRoom) {
                if (stageWidth > 0f && stageHeight > 0f) {
                    val now = state.town
                    // A preview lays the town out before the stage has a pixel size to round to.
                    val same =
                        now != null &&
                            abs(now.width - stageWidth) < 1f &&
                            abs(now.height - stageHeight) < 1f
                    Snapshot.withoutReadObservation {
                        state.layout(
                            if (same) now.width else stageWidth,
                            if (same) now.height else stageHeight,
                            cardRoom,
                        )
                    }
                }
                state.town
            }
        LaunchedEffect(scene, town, colors) { town?.let { scene.follow(it, colors, bakeOn) } }

        val eta by
            remember(state) {
                derivedStateOf {
                    state.frame
                    state.etaMinutes
                }
            }
        // Left as lambdas for layout and semantics to call, here and in the card: read while
        // composing, a tap on Stop would compose the whole stage again in the frame it answers in.
        val hidden = stringResource(Res.string.snowfootprints_hidden)
        val here = stringResource(Res.string.snowfootprints_here, friend.firstName)
        val walking = stringResource(Res.string.snowfootprints_walking)
        val status = {
            when {
                !state.sharing -> hidden
                eta <= 0 -> here
                else -> walking.counting(eta)
            }
        }
        val mapHidden = stringResource(Res.string.snowfootprints_map_hidden, friend.name)
        val mapHere = stringResource(Res.string.snowfootprints_map_here, friend.name)
        val map = stringResource(Res.string.snowfootprints_map, friend.name, Count)
        val description = {
            when {
                !state.sharing -> mapHidden
                eta <= 0 -> mapHere
                else -> map.counting(eta)
            }
        }
        val names =
            remember(town, fonts, density) {
                town?.let { snowNames(it, measurer, fonts.bold, density) }.orEmpty()
            }
        val area =
            if (wide) Modifier.fillMaxSize().absolutePadding(right = 300.dp).clipToBounds()
            else Modifier.fillMaxSize()
        val column =
            if (wide) {
                Modifier.align(AbsoluteAlignment.CenterRight).width(300.dp).fillMaxHeight()
            } else {
                Modifier.fillMaxSize()
            }

        Canvas(
            area
                .semantics { contentDescription = description() }
                .pointerInput(scene) { brushAndPan(scene) },
        ) {
            scene.tick
            state.frame
            if (scene.ground == null) return@Canvas
            drawMap(scene, wear, names)
        }

        if (wide) Box(column.drawBehind { drawRect(page) })

        var headerFoot by remember { mutableIntStateOf(0) }
        Box(column) {
            SnowHeader(
                friend,
                status,
                ahead = listOf(hidden, here),
                sprites.face,
                colors,
                fonts,
                measurer,
                grows = wide,
                Modifier.onSizeChanged { headerFoot = it.height },
            )
        }

        Canvas(area) {
            scene.tick
            state.frame
            val worn = scene.ground?.bake?.colors ?: return@Canvas
            val own = wear(worn)
            val left = scene.leftColors
            drawBrush(
                own,
                Offset(state.brush.x * this.density, state.brush.y * this.density),
                state.brushAngle,
                state.brushLift,
                scene.arrival.value,
                if (left == null) own.brushShadow
                else tint(lerp(worn.brushShadow, left.brushShadow, scene.fade)),
            )
        }

        Box(if (wide) column.below { headerFoot } else column) {
            SnowCard(
                state,
                friend,
                colors,
                fonts,
                measurer,
                onToggle = {
                    touched()
                    if (state.sharing) state.stop() else state.shareAgain()
                },
                onRoom = { if (abs(it - cardRoom) >= 1f) cardRoom = it },
                onTogglePlaced = { toggle ->
                    val middle = Offset(toggle.size.width / 2f, toggle.size.height / 2f)
                    scene.toggleAt = stage?.localPositionOf(toggle, middle)?.div(density.density)
                },
                fitted = wide,
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .padding(start = 12.dp, end = 12.dp, bottom = CardBelow.dp),
            )
        }

        BrushButton(
            state,
            friend,
            colors,
            onBrush = {
                touched()
                state.sweepTrail()
            },
        )

        town?.let {
            // The brush lies by the screen's edge, where a drag would otherwise leave the demo.
            Box(
                Modifier.align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset(
                        (it.brushHome.x - GestureClear / 2f).dp,
                        (it.brushHome.y - GestureClear / 2f).dp,
                    )
                    .size(GestureClear.dp)
                    .keepSystemGesturesOff(),
            )
        }

        SnowSaid({ saying }, friend)
    }
}

private fun String.counting(count: Int) = replace(Count, "$count")

private fun Modifier.below(foot: () -> Int) = layout { measurable, constraints ->
    val top = foot()
    val placeable = measurable.measure(constraints.offset(vertical = -top))
    layout(placeable.width, top + placeable.height) { placeable.place(0, top) }
}

@Composable
private fun SnowSaid(saying: () -> SnowEvent.Said?, friend: SnowFriend) {
    val stopped = stringResource(Res.string.snowfootprints_said_stopped)
    val hourUp = stringResource(Res.string.snowfootprints_said_hour_up)
    val started = stringResource(Res.string.snowfootprints_said_started, friend.firstName)
    val brushing = stringResource(Res.string.snowfootprints_said_brushing)
    val hour = stringResource(Res.string.snowfootprints_said_hour)
    val minutes by remember {
        derivedStateOf { saying()?.takeIf { it.message == SnowMessage.MinutesLeft }?.minutes }
    }
    val left = minutes?.let {
        pluralStringResource(Res.plurals.snowfootprints_said_minutes, it, it)
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            val said =
                when (saying()?.message) {
                    null -> ""
                    SnowMessage.SharingStopped -> stopped
                    SnowMessage.HourUp -> hourUp
                    SnowMessage.SharingStarted -> started
                    SnowMessage.Brushing -> brushing
                    SnowMessage.HourLeft -> hour
                    SnowMessage.MinutesLeft -> left.orEmpty()
                }
            text = AnnotatedString(said)
        },
    )
}

private suspend fun PointerInputScope.brushAndPan(scene: SnowScene) {
    val state = scene.state
    awaitEachGesture {
        val down = awaitFirstDown()
        if (scene.ground == null) return@awaitEachGesture
        var millis = down.uptimeMillis
        state.down(down.position.x / density, down.position.y / density, millis)
        if (!state.held) return@awaitEachGesture
        down.consume()
        var lifted = false
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                millis = change.uptimeMillis
                val x = change.position.x / density
                val y = change.position.y / density
                // Before the lift is looked for: a cancelled touch comes up already consumed.
                if (change.isConsumed) break
                if (change.changedToUpIgnoreConsumed()) {
                    state.up(x, y, millis)
                    lifted = true
                    change.consume()
                    break
                }
                state.move(x, y, millis)
                change.consume()
            }
        } finally {
            if (!lifted) state.cancel(millis)
        }
    }
}

private fun tint(color: Color) = ColorFilter.tint(color, BlendMode.SrcIn)

private fun DrawScope.drawMap(
    scene: SnowScene,
    wear: (SnowFootprintsColors) -> SnowSprites,
    names: List<SnowName>,
) {
    val state = scene.state
    val bake = scene.ground?.bake ?: return
    val town = bake.town
    val colors = bake.colors
    val sprites = wear(colors)
    // While the ground of another theme still shows, its colours go out along with it.
    val left = scene.leftColors
    val fade = scene.fade
    val old = left?.let(wear)
    val alpha = scene.arrival.value
    val panX = state.pan.x - SnowMapMargin
    val panY = state.pan.y - SnowMapMargin
    // Whole pixels, or the patches would shimmer against the ground as the map moves.
    val origin =
        Offset(
            (panX * density).roundToInt().toFloat(),
            (panY * density).roundToInt().toFloat(),
        )
    with(scene) { drawGround(origin) }
    drawNames(
        names,
        origin,
        if (left == null) colors.labelInk else lerp(colors.labelInk, left.labelInk, fade),
        if (left == null) colors.labelShadow else lerp(colors.labelShadow, left.labelShadow, fade),
        alpha,
    )

    val me = origin + town.you * density
    drawCentred(sprites.me, me, alpha)
    if (old != null) drawCentred(old.me, me, alpha * fade)
    drawYouLabel(sprites.youLabel, me, alpha)
    if (old != null) drawYouLabel(old.youLabel, me, alpha * fade)

    val friendSize = 1f - smooth(.15f, .8f, state.cover)
    if (friendSize > 0f) {
        val at = town.trail.pointAt(state.walked + 9f)
        val way = town.trail.dirAt(state.walked)
        val bob =
            sin(state.walked / town.stride * kotlin.math.PI.toFloat()) *
                1.2f *
                state.pace.coerceIn(0f, 1f)
        val centre = origin + Offset(at.x + way.y * bob, at.y - way.x * bob) * density
        withTransform({ scale(friendSize, friendSize, centre) }) {
            drawCentred(sprites.friend, centre, alpha)
        }
    }

    val snow = sprites.flakes
    snow.addSnowfall(state.snowing, state.fall, town.areaWidth, town.height, density)
    snow.addPowder(state.powder, panX, panY, density)
    snow.draw(drawContext.canvas, left?.let { tint(lerp(colors.flake, it.flake, fade)) })
}

// The words of one style, each laid out once: the measurer's own cache compares whole styles and
// fonts at every look-up.
private class SnowTexts(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
    private val lines: Int,
) {
    private val laid = HashMap<String, TextLayoutResult>()
    private var width = 0

    fun of(words: String, maxWidth: Int): TextLayoutResult {
        if (maxWidth != width) {
            laid.clear()
            width = maxWidth
        }
        return laid.getOrPut(words) {
            measurer.measure(
                words,
                style,
                overflow = TextOverflow.Ellipsis,
                maxLines = lines,
                constraints = Constraints(maxWidth = maxWidth),
            )
        }
    }
}

@Composable
private fun rememberTexts(measurer: TextMeasurer, style: TextStyle, lines: Int = 1) =
    remember(measurer, style, lines) { SnowTexts(measurer, style, lines) }

@Composable
private fun SnowText(
    texts: SnowTexts,
    text: () -> String,
    color: () -> Color,
    modifier: Modifier = Modifier,
    // Measured along with [text], so that the frame a tap changes it in measures nothing.
    ahead: List<String> = emptyList(),
) {
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    Layout(
        modifier
            .semantics { this.text = AnnotatedString(text()) }
            .drawBehind { laid?.let { drawText(it, color()) } },
    ) { _, constraints ->
        for (i in ahead.indices) texts.of(ahead[i], constraints.maxWidth)
        val result = texts.of(text(), constraints.maxWidth)
        laid = result
        layout(constraints.constrainWidth(result.size.width), result.size.height) {}
    }
}

private fun style(
    font: FontFamily,
    weight: FontWeight,
    size: Float,
    line: Float,
) = TextStyle(fontFamily = font, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

@Composable
private fun SnowHeader(
    friend: SnowFriend,
    status: () -> String,
    ahead: List<String>,
    face: ImageBitmap,
    colors: SnowFootprintsColors,
    fonts: SnowFonts,
    measurer: TextMeasurer,
    grows: Boolean,
    modifier: Modifier = Modifier,
) {
    val name = rememberTexts(measurer, style(fonts.bold, FontWeight.Bold, 16f, 19.2f))
    val note = rememberTexts(measurer, style(fonts.medium, FontWeight.Medium, 13f, 16.25f))
    Row(
        modifier
            .fillMaxWidth()
            // Its own layer, or its words would be drawn again with every frame of the map.
            .graphicsLayer()
            .drawBehind {
                drawRect(colors.card)
                val line = 1.dp.toPx()
                drawRect(colors.cardLine, Offset(0f, size.height - line), Size(size.width, line))
            }
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .then(if (grows) Modifier.heightIn(min = 48.dp) else Modifier.height(48.dp)),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The way back is the demo screen's own; this one is only drawn.
        Box(
            Modifier.size(12.dp, 20.dp).drawWithCache {
                val path =
                    Path().apply {
                        moveTo(10.dp.toPx(), 2.dp.toPx())
                        lineTo(2.dp.toPx(), 10.dp.toPx())
                        lineTo(10.dp.toPx(), 18.dp.toPx())
                    }
                val stroke = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind { drawPath(path, colors.cardInk, style = stroke) }
            },
        )
        Canvas(Modifier.size(36.dp)) {
            drawImage(face, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        }
        Column {
            SnowText(name, { friend.name }, color = { colors.cardInk })
            SnowText(note, status, color = { colors.cardMuted }, ahead = ahead)
        }
    }
}

// The room between the card's parts, in dp: as drawn, and drawn in on a stage too short for it.
private class SnowGaps(val top: Float, val between: Float, val foot: Float) {
    val total = top + 2 * between + foot
}

private val EasyGaps = SnowGaps(top = 19f, between = 8f, foot = 14f)
private val TightGaps = SnowGaps(top = 12f, between = 5f, foot = 9f)

private fun gapsFor(tightness: Float) =
    if (tightness <= 0f) EasyGaps
    else {
        SnowGaps(
            lerp(EasyGaps.top, TightGaps.top, tightness),
            lerp(EasyGaps.between, TightGaps.between, tightness),
            lerp(EasyGaps.foot, TightGaps.foot, tightness),
        )
    }

@Composable
private fun SnowCard(
    state: SnowFootprintsState,
    friend: SnowFriend,
    colors: SnowFootprintsColors,
    fonts: SnowFonts,
    measurer: TextMeasurer,
    onToggle: () -> Unit,
    onRoom: (Float) -> Unit,
    onTogglePlaced: (LayoutCoordinates) -> Unit,
    // Whether the card, with its snow, must fit the height it is given.
    fitted: Boolean,
    modifier: Modifier = Modifier,
) {
    val minutes by remember(state) { derivedStateOf { ceil(state.minutesLeft - .02f).toInt() } }
    // In steps too fine to see, so that the walk doesn't restart the drift's spring every frame.
    fun buried(): Float {
        val share = if (state.sharing) 1f - state.minutesLeft / 60f else 1f
        return (share * DriftSteps).roundToInt() / DriftSteps
    }
    val depth = remember(state) { Animatable(Snapshot.withoutReadObservation { buried() }) }
    LaunchedEffect(state) { snapshotFlow { buried() }.collectLatest { depth.animateTo(it) } }
    val drift = remember(colors) { SnowDrift(colors) }
    val with = stringResource(Res.string.snowfootprints_sharing_with, friend.firstName)
    val unseen = stringResource(Res.string.snowfootprints_cant_see, friend.firstName)
    val ended = stringResource(Res.string.snowfootprints_sharing_ended)
    val hour = stringResource(Res.string.snowfootprints_hour_left)
    val left = stringResource(Res.string.snowfootprints_minutes_left)
    val hint = stringResource(Res.string.snowfootprints_hint)
    val gone = stringResource(Res.string.snowfootprints_hint_ended, friend.firstName)
    val stop = stringResource(Res.string.snowfootprints_stop)
    val again = stringResource(Res.string.snowfootprints_share_again)
    // The longest the count gets while sharing, or near it.
    val long = left.counting(59)
    val labels = rememberTexts(measurer, style(fonts.medium, FontWeight.Medium, 13f, 15.6f))
    val counts =
        rememberTexts(
            measurer,
            style(fonts.count, FontWeight.ExtraBold, 24f, 28.8f).copy(letterSpacing = (-.24f).sp),
        )
    val pills = rememberTexts(measurer, style(fonts.bold, FontWeight.Bold, 14.5f, 18f))
    val notes =
        rememberTexts(measurer, style(fonts.medium, FontWeight.Medium, 13f, 16.25f), lines = 2)
    val shape = RoundedCornerShape(22.dp)
    var room by remember { mutableIntStateOf(Constraints.Infinity) }
    var driftRoom by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val scroll = rememberScrollState()
    val fit =
        if (!fitted) Modifier
        else {
            Modifier.layout { measurable, constraints ->
                    room = constraints.maxHeight
                    val placeable = measurable.measure(constraints)
                    driftRoom = (room - placeable.height).toDp().value + HeaderSpare
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .verticalScroll(scroll)
        }

    Layout(
        content = {
            Column {
                SnowText(
                    labels,
                    { if (state.sharing) with else unseen },
                    color = { colors.cardMuted },
                    ahead = listOf(with, unseen),
                )
                SnowText(
                    counts,
                    {
                        when {
                            !state.sharing -> ended
                            minutes >= 60 -> hour
                            else -> left.counting(minutes)
                        }
                    },
                    color = { colors.cardInk },
                    ahead = listOf(ended, hour),
                )
            }
            SnowToggle(
                state,
                stop,
                again,
                pills,
                colors,
                onToggle,
                Modifier.onGloballyPositioned(onTogglePlaced),
            )
            SnowText(
                notes,
                { if (state.sharing) hint else gone },
                color = { colors.cardMuted },
                ahead = listOf(hint, gone),
            )
        },
        modifier =
            modifier
                .fillMaxWidth()
                .shadow(12.dp, shape, clip = false)
                .background(colors.card, shape)
                .drawWithCache {
                    drift.prepare(size.width.roundToInt(), density)
                    onDrawBehind {
                        with(drift) {
                            draw(
                                if (fitted) depth.value.coerceAtMost(driftWithin(driftRoom))
                                else depth.value,
                            )
                        }
                    }
                }
                .then(fit),
    ) { (words, button, note), constraints ->
        val width = constraints.maxWidth
        val inset = 18.dp.roundToPx()
        val buttonInset = 14.dp.roundToPx()
        val toggle = button.measure(Constraints())
        val inner = Constraints(maxWidth = width - 2 * inset)
        val text = words.measure(inner)
        val foot = note.measure(inner)

        // The narrow column of a wide stage has no room for the button beside the words.
        fun fits(words: Int, toggleWidth: Int) =
            inset + words + 12.dp.roundToPx() + toggleWidth + buttonInset <= width
        fun buttonTop(beside: Boolean, gaps: SnowGaps) =
            if (beside) (gaps.top + 1f).dp.roundToPx()
            else gaps.top.dp.roundToPx() + text.height + gaps.between.dp.roundToPx()
        fun tall(beside: Boolean, footHeight: Int, gaps: SnowGaps): Int {
            val above =
                maxOf(
                    gaps.top.dp.roundToPx() + text.height,
                    buttonTop(beside, gaps) + toggle.height,
                ) + gaps.between.dp.roundToPx()
            return maxOf(116.dp.roundToPx(), above + footHeight + gaps.foot.dp.roundToPx())
        }

        // The map is kept clear of the card at its tallest, so that Stop doesn't move the town.
        fun tallIn(label: String, count: Int, pill: String, hint: String): Int {
            val widest = maxOf(labels.of(label, inner.maxWidth).size.width, count)
            val pillWidth =
                maxOf(
                    88.dp.roundToPx(),
                    pills.of(pill, Constraints.Infinity).size.width + 36.dp.roundToPx(),
                )
            return tall(
                fits(widest + CardSpare.dp.roundToPx(), pillWidth),
                notes.of(hint, inner.maxWidth).size.height,
                EasyGaps,
            )
        }
        fun countWidth(words: String) = counts.of(words, inner.maxWidth).size.width
        val tallest =
            maxOf(
                tallIn(with, maxOf(countWidth(hour), countWidth(long)), stop, hint),
                tallIn(unseen, countWidth(ended), again, gone),
            )
        onRoom(tallest.toDp().value + CardBelow + CardAbove)

        val beside = fits(text.width, toggle.width)
        val gaps =
            if (!fitted) EasyGaps
            else {
                val over =
                    (tall(beside, foot.height, EasyGaps) - room).toDp().value + DriftHeight -
                        HeaderSpare
                gapsFor((over / (EasyGaps.total - TightGaps.total)).coerceIn(0f, 1f))
            }
        val height = tall(beside, foot.height, gaps)
        layout(width, height) {
            text.place(inset, gaps.top.dp.roundToPx())
            toggle.place(
                if (beside) width - buttonInset - toggle.width else inset,
                buttonTop(beside, gaps),
            )
            foot.place(inset, height - gaps.foot.dp.roundToPx() - foot.height)
        }
    }
}

@Composable
private fun SnowToggle(
    state: SnowFootprintsState,
    stop: String,
    again: String,
    texts: SnowTexts,
    colors: SnowFootprintsColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun ended() = if (state.sharing) 0f else 1f
    val go = remember(state) { Animatable(Snapshot.withoutReadObservation { ended() }) }
    LaunchedEffect(state) {
        snapshotFlow { ended() }.collectLatest { go.animateTo(it, tween(500)) }
    }
    Box(
        modifier
            .focusRing(colors.me, 22.dp)
            .height(44.dp)
            .widthIn(min = 88.dp)
            .clip(RoundedCornerShape(22.dp))
            .drawBehind { drawRect(lerp(colors.soft, colors.me, go.value)) }
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        SnowText(
            texts,
            { if (state.sharing) stop else again },
            color = { lerp(colors.stop, Color.White, go.value) },
            ahead = listOf(stop, again),
        )
    }
}

@Composable
private fun Modifier.focusRing(color: Color, radius: Dp): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }
        .drawBehind {
            if (!focused) return@drawBehind
            val out = 2.dp.toPx()
            drawRoundRect(
                color,
                Offset(-out, -out),
                Size(size.width + 2 * out, size.height + 2 * out),
                CornerRadius(radius.toPx() + out),
                style = Stroke(2.5.dp.toPx()),
            )
        }
}

// The brush itself is drawn, and dragged, on the map: this is it for a key or a screen reader.
@Composable
private fun BrushButton(
    state: SnowFootprintsState,
    friend: SnowFriend,
    colors: SnowFootprintsColors,
    onBrush: () -> Unit,
) {
    val density = LocalDensity.current.density
    val spot by
        remember(state, density) {
            derivedStateOf {
                state.frame
                IntOffset(
                    ((state.brush.x - BrushHalf) * density).roundToInt(),
                    ((state.brush.y - BrushHalf) * density).roundToInt(),
                )
            }
        }
    val label = stringResource(Res.string.snowfootprints_brush, friend.firstName)
    val action = stringResource(Res.string.snowfootprints_add_time)
    Box(
        Modifier.absoluteOffset { spot }
            .size((2 * BrushHalf).dp)
            .focusRing(colors.me, BrushHalf.dp)
            .onKeyEvent {
                val press =
                    it.key == Key.Enter ||
                        it.key == Key.NumPadEnter ||
                        it.key == Key.Spacebar ||
                        it.key == Key.DirectionCenter
                if (press && it.type == KeyEventType.KeyUp) onBrush()
                press
            }
            .focusProperties { canFocus = state.sharing }
            .focusable()
            .semantics {
                role = Role.Button
                contentDescription = label
                if (!state.sharing) disabled()
                onClick(label = action) {
                    onBrush()
                    true
                }
            },
    )
}

private val PreviewNames =
    SnowTownNames(
        streets = listOf("MAPLE ST", "ELM ST", "MILL RD", "COURT ST", "LIBRARY LN"),
        green = "Town Green",
    )

private fun previewScene(
    width: Float,
    height: Float,
    colors: SnowFootprintsColors,
    pose: SnowFootprintsState.(SnowTown) -> Unit,
): SnowScene {
    val state = SnowFootprintsState(PreviewNames, random = Random(1))
    state.layout(width, height)
    val town = checkNotNull(state.town)
    state.pose(town)
    val bake = bakeSnowGround(town, colors)
    val ground = SnowGround(bake)
    var frames = 0
    while (!ground.rested && frames++ < 600) ground.update(state, 1f / 60f)
    return SnowScene(state).also {
        it.ground = ground
        it.covered = bake.covered()
        it.arrival = Animatable(1f)
    }
}

private fun SnowFootprintsState.live(seconds: Float) =
    repeat((seconds * 90f).roundToInt()) { advance(1f / 90f) }

// The brush drawn from 84% of the trail back to 40% of it, and held.
private fun SnowFootprintsState.holdASweep(town: SnowTown) {
    val reached = walked
    fun onTrail(share: Float) =
        town.trail.at(reached * share).let {
            Offset(it.x - SnowMapMargin + pan.x, it.y - SnowMapMargin + pan.y)
        }
    val rest = brush
    val start = onTrail(.84f)
    down(rest.x, rest.y, 0)
    for (i in 1..30) {
        val at = rest + (start - rest) * (i / 30f)
        move(at.x, at.y, i * 11L)
        advance(1f / 90f)
    }
    for (i in 1..90) {
        val at = onTrail(.84f - .44f * (i / 90f))
        move(at.x, at.y, 330 + i * 11L)
        advance(1f / 90f)
    }
    live(.5f)
}

private fun SnowFootprintsState.panAway(town: SnowTown) {
    val x = town.areaWidth / 2f
    val y = town.top + (town.bottom - town.top) * .3f
    down(x, y, 0)
    move(x + 40f, y + 40f, 50)
    up(x + 40f, y + 40f, 400)
    live(.2f)
}

@Composable
private fun SnowPreview(
    dark: Boolean,
    width: Float = 427f,
    height: Float = 844f,
    pose: SnowFootprintsState.(SnowTown) -> Unit = {},
) {
    val colors = if (dark) SnowFootprintsColors.Dark else SnowFootprintsColors.Light
    val scene = remember { previewScene(width, height, colors, pose) }
    LabTheme(darkTheme = dark) { SnowFootprintsMap(scene, SnowFriend("Ben Whitaker", "Ben")) }
}

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowSharingLightPreview() = SnowPreview(dark = false)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowSharingDarkPreview() = SnowPreview(dark = true)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowSweepingLightPreview() = SnowPreview(dark = false) { holdASweep(it) }

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowSweepingDarkPreview() = SnowPreview(dark = true) { holdASweep(it) }

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowPannedPreview() = SnowPreview(dark = false) { panAway(it) }

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowSnowingOverPreview() =
    SnowPreview(dark = false) {
        stop()
        live(1.5f)
    }

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun SnowEndedPreview() =
    SnowPreview(dark = false) {
        stop()
        live(7.5f)
    }

@Preview(widthDp = 900, heightDp = 270)
@Composable
private fun SnowLandscapePreview() = SnowPreview(dark = false, width = 900f, height = 270f)

@Preview(widthDp = 780, heightDp = 228)
@Composable
private fun SnowShortLandscapePreview() =
    SnowPreview(dark = false, width = 780f, height = 228f) {
        stop()
        live(7.5f)
    }
