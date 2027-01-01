package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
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
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.TiltTracker
import dev.dimvlachos.lab.core.platform.TurnRates
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.playVaried
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.core.presentation.ui.GeodeColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.geode_album
import dev.dimvlachos.lab.resources.geode_close
import dev.dimvlachos.lab.resources.geode_count
import dev.dimvlachos.lab.resources.geode_new_album
import dev.dimvlachos.lab.resources.geode_open
import dev.dimvlachos.lab.resources.geode_pebble
import dev.dimvlachos.lab.resources.geode_photo
import dev.dimvlachos.lab.resources.geode_private
import dev.dimvlachos.lab.resources.geode_put_back
import dev.dimvlachos.lab.resources.geode_said_closed
import dev.dimvlachos.lab.resources.geode_said_open
import dev.dimvlachos.lab.resources.geode_said_put_back
import dev.dimvlachos.lab.resources.geode_tab_albums
import dev.dimvlachos.lab.resources.geode_tab_photos
import dev.dimvlachos.lab.resources.geode_tab_search
import dev.dimvlachos.lab.resources.geode_tab_shared
import dev.dimvlachos.lab.resources.geode_title
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal data class GeodeAlbum(val name: String, val count: Int, val cover: String)

// How a photo sits behind its crystal is the crystal's focus: the stone's shape and the ten
// photos are one set.
internal data class GeodePhoto(val name: String, val date: String, val file: String)

// The pictures the screen is drawn from, to keep across a rebuild. The photos behind the unlock
// are not among them.
@Stable
internal class GeodePictures {
    var maps by mutableStateOf<GeodeMaps?>(null)
    var simple by mutableStateOf<GeodeSimpleMaps?>(null)
    var covers by mutableStateOf<List<ImageBitmap?>>(emptyList())
    var seam by mutableStateOf<GeodeSeamArt?>(null)
}

private const val EdgeRoom = 40f
private const val SheetRadius = 14f

internal val GeodeSounds =
    setOf(
        Sound.GeodeTick,
        Sound.GeodeKnock,
        Sound.GeodeCrack,
        Sound.GeodeShut,
        Sound.GeodeThud,
        Sound.GeodeLift,
        Sound.GeodeDrop,
    )

// The two heard over and over change a little each time.
private fun SoundPlayer.play(sound: GeodeSound) =
    when (sound) {
        GeodeSound.Tick -> playVaried(Sound.GeodeTick)
        GeodeSound.Knock -> playVaried(Sound.GeodeKnock)
        GeodeSound.Crack -> play(Sound.GeodeCrack)
        GeodeSound.Shut -> play(Sound.GeodeShut)
        GeodeSound.Thud -> play(Sound.GeodeThud)
        GeodeSound.Lift -> play(Sound.GeodeLift)
        GeodeSound.Drop -> play(Sound.GeodeDrop)
    }

@Composable
internal fun rememberGeodeState(
    photos: List<GeodePhoto>,
    unlock: suspend () -> Boolean,
): GeodeState {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(unlock)
    return remember(scope, photos) {
        GeodeState(
            scope = scope,
            unlock = { latest() },
            loadPhotos = { loadGeodePhotos(photos.map { it.file }) },
            loadPhoto = { loadGeodePicture(photos[it].file) },
        )
    }
}

// unlock is where a real check goes.
@Composable
internal fun GeodeAlbums(
    albums: List<GeodeAlbum>,
    pebble: String,
    photos: List<GeodePhoto>,
    unlock: suspend () -> Boolean,
    modifier: Modifier = Modifier,
) {
    GeodeAlbums(rememberGeodeState(photos, unlock), albums, pebble, photos, modifier)
}

@Composable
internal fun GeodeAlbums(
    state: GeodeState,
    albums: List<GeodeAlbum>,
    pebble: String,
    photos: List<GeodePhoto>,
    modifier: Modifier = Modifier,
    pictures: GeodePictures = remember { GeodePictures() },
    sounds: SoundPlayer = rememberSoundPlayer(GeodeSounds),
    onTouch: () -> Unit = {},
) {
    require(albums.size == GeodeCells - 1) { "The pebble takes the sixth place" }
    require(photos.size == GeodeShape.crystals.size) { "Every crystal holds a photo" }
    val colors = if (LabTheme.isDark) GeodeColors.Dark else GeodeColors.Light
    val dp = LocalDensity.current.density
    val inspection = LocalInspectionMode.current
    if (inspection) GeodePreviewFiles()

    val stoneShader = rememberPixelShader(GeodeStoneSource)
    val liftShader = rememberPixelShader(GeodeLiftSource)
    val shaded = stoneShader != null && liftShader != null
    LoadPictures(pictures, albums, shaded, inspection)

    // Two live regions take turns, so that a line said again still changes one of them.
    var said by remember { mutableStateOf("") }
    var turn by remember { mutableStateOf(false) }
    Listen(state, pebble, photos, sounds) {
        said = it
        turn = !turn
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { said = "" }
    Run(state, onTouch)
    HideFromRecents(state)

    val medium = Font(Res.font.instrument_sans_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, weight = FontWeight.Bold)
    val fonts = remember(medium, bold) { FontFamily(medium, bold) }
    BoxWithConstraints(modifier.background(colors.background)) {
        val width = constraints.maxWidth / dp
        val height = constraints.maxHeight / dp
        val layout = remember(width, height, dp) { geodeAlbumsLayout(width, height, dp) }
        // Read while composing: a read inside the effect wouldn't run it again.
        val ready = (shaded && pictures.maps != null) || pictures.simple != null
        val atlas = shaded && pictures.maps != null
        SideEffect {
            if (state.stage(layout.wide)) said = ""
            state.layout = layout.stone
            state.dp = dp
            state.drawsAtlas = atlas
            state.ready = ready
        }
        val touched by rememberUpdatedState(onTouch)
        Box(
            Modifier.fillMaxSize().pointerInput(state) {
                awaitPointerEventScope {
                    val down = mutableSetOf<PointerId>()
                    try {
                        while (true) {
                            for (change in awaitPointerEvent().changes) {
                                val id = change.id
                                val at = change.position
                                val time = change.uptimeMillis
                                if (change.changedToDownIgnoreConsumed()) {
                                    if (change.isConsumed) continue
                                    down += id
                                    val edge = EdgeRoom.dp.toPx()
                                    val traces = at.x in edge..(size.width - edge)
                                    // A tour's finger lifts before this one lands.
                                    touched()
                                    if (state.down(id.value, at, time, traces)) {
                                        change.consume()
                                    }
                                } else if (id in down) {
                                    if (change.isConsumed) {
                                        state.cancel(id.value)
                                        down -= id
                                        continue
                                    }
                                    val owned = state.gesture != null
                                    if (change.changedToUp()) {
                                        state.up(id.value, at, time)
                                        down -= id
                                    } else if (change.positionChanged()) {
                                        state.move(id.value, at, time)
                                    }
                                    if (owned) change.consume()
                                }
                            }
                        }
                    } finally {
                        down.forEach { state.cancel(it.value) }
                    }
                }
            },
        ) {
            Albums(state, layout, albums, pebble, pictures, colors, fonts)
            Stone(state, layout, pictures, colors, stoneShader, liftShader)
            Header(state, layout, colors, fonts, onTouch)
            Caption(state, layout, photos, fonts)
            Nodes(state, layout, pebble, photos, colors, onTouch)
            KeepOff(state, layout)
            // Not a text composable: that would compose and measure again in the middle of the
            // stone's move.
            for (second in listOf(false, true)) {
                Box(
                    Modifier.size(1.dp).semantics {
                        liveRegion = LiveRegionMode.Polite
                        text = AnnotatedString(if (turn == second) said else "")
                    },
                )
            }
        }
    }
}

// A preview is a single frame, which can't wait for another thread, so there the pictures are read
// as it composes.
@Composable
private fun LoadPictures(
    pictures: GeodePictures,
    albums: List<GeodeAlbum>,
    shaded: Boolean,
    inspection: Boolean,
) {
    suspend fun load() {
        if (pictures.seam == null) pictures.seam = loadGeodeSeamArt()
        if (pictures.covers.isEmpty()) {
            pictures.covers = albums.map { loadGeodePicture(it.cover) }
        }
        if (shaded && pictures.maps == null) pictures.maps = loadGeodeMaps()
        if (pictures.maps == null || !shaded) {
            if (pictures.simple == null) pictures.simple = loadGeodeSimpleMaps()
        }
    }
    if (inspection) {
        remember(pictures, shaded) { runBlocking { load() } }
    } else {
        LaunchedEffect(pictures, shaded) { load() }
    }
}

@Composable
private fun Listen(
    state: GeodeState,
    pebble: String,
    photos: List<GeodePhoto>,
    sounds: SoundPlayer,
    say: (String) -> Unit,
) {
    val tapped by rememberUpdatedState(stringResource(Res.string.geode_pebble, pebble))
    val opened by rememberUpdatedState(stringResource(Res.string.geode_said_open, photos.size))
    val closed by rememberUpdatedState(stringResource(Res.string.geode_said_closed, pebble))
    val putBack by rememberUpdatedState(stringResource(Res.string.geode_said_put_back))
    val photoLines = photos.map { stringResource(Res.string.geode_photo, it.name, it.date) }
    val lines by rememberUpdatedState(photoLines)
    val player by rememberUpdatedState(sounds)
    val said by rememberUpdatedState(say)
    val haptics = LocalHapticFeedback.current
    DisposableEffect(state, haptics) {
        val listener: (GeodeEvent) -> Unit = { event ->
            when (event) {
                is GeodeEvent.Sound -> player.play(event.sound)
                GeodeEvent.Haptic -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                is GeodeEvent.Spoken ->
                    said(
                        when (val line = event.line) {
                            GeodeLine.Pebble -> tapped
                            GeodeLine.Opened -> opened
                            GeodeLine.Closed -> closed
                            is GeodeLine.Photo -> lines[line.index]
                            GeodeLine.PutBack -> putBack
                        },
                    )
            }
        }
        state.emit = listener
        onDispose { if (state.emit === listener) state.emit = {} }
    }
}

// The loop, the system's back and tilt, and shutting when the app leaves the front.
@Composable
private fun Run(state: GeodeState, onTouch: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reduced = rememberReducedMotion()
    SideEffect { state.reducedMotion = reduced }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.moving) {
                    snapshotFlow { state.moving }.first { it }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the stone.
                    val seconds = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    state.step(seconds)
                }
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.pause() }

    val tracker = remember { TiltTracker() }
    TurnRates(state.opened && !reduced) { rate, seconds ->
        tracker.turned(rate, seconds)?.let(state::tiltTo)
    }

    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.opened,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = {
            onTouch()
            state.backCompleted()
        },
    )
    val touched by rememberUpdatedState(onTouch)
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect {
                touched()
                state.backProgress(it)
            }
    }
}

private fun Modifier.area(area: Rect): Modifier =
    absoluteOffset(area.left.dp, area.top.dp).size(area.width.dp, area.height.dp)

@Composable
private fun KeepOff(state: GeodeState, layout: GeodeAlbumsLayout) {
    val kept by
        remember(state, layout) {
            derivedStateOf {
                layout.keepOff(
                    closed = !state.opened && state.open == 0f,
                    pushAt = state.pushAt?.div(state.dp),
                )
            }
        }
    kept?.let { Box(Modifier.area(it).keepSystemGesturesOff()) }
}

@Composable
private fun Albums(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    albums: List<GeodeAlbum>,
    pebble: String,
    pictures: GeodePictures,
    colors: GeodeColors,
    fonts: FontFamily,
) {
    // Under the opened stone there is nothing to read.
    val hidden = if (state.opened) Modifier.clearAndSetSemantics {} else Modifier
    Box(Modifier.fillMaxSize().then(hidden)) {
        AlbumSheet(state, layout, albums, pebble, pictures, colors, fonts)
    }
}

@Composable
private fun AlbumSheet(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    albums: List<GeodeAlbum>,
    pebble: String,
    pictures: GeodePictures,
    colors: GeodeColors,
    fonts: FontFamily,
) {
    Box(Modifier.fillMaxSize()) {
        // The open stone covers every cell, so none is drawn under it.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (state.open >= 1f) 0f else 1f }) {
            layout.cells.forEachIndexed { i, cell ->
                val stone = i == GeodePebbleCell
                val index = if (i < GeodePebbleCell) i else i - 1
                if (!stone) {
                    val shape = RoundedCornerShape(SheetRadius.dp)
                    Box(Modifier.area(cell).clip(shape).background(colors.chip)) {
                        pictures.covers.getOrNull(index)?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
                val name = if (stone) pebble else albums[index].name
                val count = if (stone) 1 else albums[index].count
                val spoken = stringResource(Res.string.geode_album, name, count)
                val label =
                    Modifier.absoluteOffset((cell.left + 2f).dp, (cell.bottom + 2f).dp)
                        .width((cell.width - 2f).dp)
                        .height((GeodeLabelHeight - 2f).dp)
                        // The pebble says its own label.
                        .clearAndSetSemantics { if (!stone) contentDescription = spoken }
                Row(label) {
                    BasicText(
                        name,
                        Modifier.weight(1f, fill = false).alignByBaseline(),
                        style = style(fonts, FontWeight.Bold, 13.5f, colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        "$count",
                        Modifier.padding(start = 9.dp).alignByBaseline(),
                        style = style(fonts, FontWeight.Medium, 12.5f, colors.muted),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        if (!layout.wide) Tabs(colors, fonts, Modifier.align(Alignment.BottomCenter))
    }
}

private fun style(
    fonts: FontFamily,
    weight: FontWeight,
    size: Float,
    color: Color,
) = TextStyle(color = color, fontFamily = fonts, fontWeight = weight, fontSize = size.sp)

// Text that gives way before it leaves its box, so large system type stays on the stage.
@Composable
private fun Fitted(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier,
        style = style,
        maxLines = 1,
        softWrap = false,
        autoSize =
            TextAutoSize.StepBased(
                minFontSize = 6.sp,
                maxFontSize = style.fontSize,
                stepSize = .5.sp,
            ),
    )
}

@Composable
private fun Tabs(colors: GeodeColors, fonts: FontFamily, modifier: Modifier) {
    val names =
        listOf(
            stringResource(Res.string.geode_tab_photos),
            stringResource(Res.string.geode_tab_albums),
            stringResource(Res.string.geode_tab_shared),
            stringResource(Res.string.geode_tab_search),
        )
    Column(modifier.fillMaxWidth().height(GeodeTabHeight.dp).background(colors.background)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        Row(Modifier.fillMaxSize()) {
            names.forEachIndexed { i, name ->
                val on = i == 1
                val color = if (on) colors.accent else colors.muted
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(top = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.size(24.dp, 20.dp)) { tabIcon(i, color) }
                    Fitted(
                        name,
                        style(
                            fonts,
                            if (on) FontWeight.Bold else FontWeight.Medium,
                            11f,
                            color,
                        ),
                        Modifier.padding(top = 4.dp).height(30.dp),
                    )
                }
            }
        }
    }
}

// The prototype's strokes, from the middle of the icon across and 10 dp under its top.
private fun DrawScope.tabIcon(index: Int, color: Color) {
    val path = Path()
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
        path.addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(r)))
    fun ring(x: Float, y: Float, r: Float) = path.addOval(Rect(Offset(x, y), r))
    when (index) {
        0 -> {
            box(-10f, 1f, 20f, 16f, 3.5f)
            path.moveTo(-9f, 14f)
            path.lineTo(-3f, 8f)
            path.lineTo(2f, 12.5f)
            path.lineTo(5f, 10f)
            path.lineTo(9.5f, 14f)
        }
        1 -> {
            box(-9f, 0f, 7.5f, 7f, 2f)
            box(1.5f, 0f, 7.5f, 7f, 2f)
            box(-9f, 9.5f, 7.5f, 7f, 2f)
            box(1.5f, 9.5f, 7.5f, 7f, 2f)
        }
        2 -> {
            ring(-3.5f, 5f, 3.6f)
            path.moveTo(-10.5f, 17f)
            path.quadraticTo(-3.5f, 7.5f, 3.5f, 17f)
            ring(5.6f, 7f, 3f)
            path.moveTo(7f, 13f)
            path.quadraticTo(10f, 13.4f, 11f, 17f)
        }
        else -> {
            ring(-1.4f, 7f, 6f)
            path.moveTo(3f, 11.4f)
            path.lineTo(8.6f, 17f)
        }
    }
    scale(density, pivot = Offset.Zero) {
        drawContext.transform.translate(size.width / density / 2f, 1f)
        drawPath(path, color, style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun Stone(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    pictures: GeodePictures,
    colors: GeodeColors,
    stoneShader: PixelShader?,
    liftShader: PixelShader?,
) {
    val maps = pictures.maps
    val simple = pictures.simple
    val shaded =
        remember(stoneShader, liftShader) {
            if (stoneShader != null && liftShader != null) {
                GeodeStoneShader(stoneShader) to GeodeLiftShader(liftShader)
            } else {
                null
            }
        }
    val plain = remember(simple) { simple?.let { GeodeStoneSimple(it) to GeodeLiftSimple(it) } }
    val seam = remember(pictures.seam) { GeodeSeam(pictures.seam) }
    val layer = rememberGraphicsLayer()
    val sheet = remember(layout) { geodePose(1f, layout.stone).tile }
    DisposableEffect(state, shaded, plain) {
        val forget: () -> Unit = {
            shaded?.first?.forget()
            shaded?.second?.forget()
            plain?.second?.forget()
        }
        state.onForget = forget
        onDispose { if (state.onForget === forget) state.onForget = {} }
    }
    Canvas(Modifier.fillMaxSize()) {
        val pose = geodePose(state.open, layout.stone, state.rock)
        val selected = state.selected
        val lift = state.lift
        val out = selected >= 0 && lift > .0005f
        val frame =
            GeodeStoneFrame(
                pose = pose,
                sandDim = colors.sandDim,
                light = state.light,
                photos = state.photoShare,
                lifted = if (out) selected else -1,
                lift = lift.coerceIn(0f, 1f),
                lit = smoothStep(0f, .42f, state.open),
                spill =
                    smoothStep(0f, .07f, state.open) * (1f - smoothStep(.10f, .62f, state.open)),
            )
        val photos = state.photos
        when {
            shaded != null && maps != null ->
                drawReduced(layer, pose.tile) { px ->
                    with(shaded.first) { drawStone(frame, maps, photos, px) }
                }
            plain != null -> with(plain.first) { drawStone(frame) }
            else -> flatPebble(pose)
        }
        with(seam) {
            drawTrace(pose, state.trace)
            drawSparkles(pose, state.light, frame.lit, smoothStep(0f, 1f, lift))
        }
        if (out) {
            val at = geodeLift(pose, selected, lift, layout.photo, density)
            // On a low stage the photo's shadow would reach past the sheet, onto the app.
            clipRect(sheet.left, sheet.top, sheet.right, sheet.bottom) {
                if (shaded != null && maps != null && photos != null) {
                    with(shaded.second) { drawLift(at, photos, state.full, state.light) }
                } else if (plain != null) {
                    with(plain.second) { drawLift(at, state.full, state.light) }
                }
            }
        }
    }
}

// Before the maps are read: the pebble's cell as sand and a flat stone.
private fun DrawScope.flatPebble(pose: GeodePose) {
    drawRoundRect(GeodeColors.Sand, pose.tile.topLeft, pose.tile.size, CornerRadius(pose.radius))
    val stone = Path()
    for (i in 0 until 48) {
        val turn = i / 48f * 6.2831855f
        val c = cos(turn)
        val s = sin(turn)
        val x = sign(c) * abs(c).pow(2f / 2.35f) * pose.unit
        val y = sign(s) * abs(s).pow(2f / 2.35f) * GeodeShape.Height * pose.unit
        if (i == 0) stone.moveTo(x, y) else stone.lineTo(x, y)
    }
    stone.close()
    stone.translate(pose.center)
    rotate(pose.tilt * 57.29578f, pose.center) {
        drawPath(stone, GeodeColors.Pebble)
        drawLine(
            Color.Black.copy(alpha = .3f),
            pose.center - Offset(pose.unit, 0f),
            pose.center + Offset(pose.unit, 0f),
            1.2f * density,
        )
    }
}

@Composable
private fun Header(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    colors: GeodeColors,
    fonts: FontFamily,
    onTouch: () -> Unit,
) {
    val across = if (layout.wide) layout.titleWidth - 17f else layout.titleWidth - 17f - 60f
    val top = if (layout.wide) 12f else 38f
    val title = stringResource(Res.string.geode_title)
    Fitted(
        title,
        style(fonts, FontWeight.Bold, 29f, colors.text),
        Modifier.absoluteOffset(17.dp, top.dp).size(across.dp, 38.dp).semantics { heading() },
    )
    val shut = stringResource(Res.string.geode_count, GeodeCells)
    val private = stringResource(Res.string.geode_private, GeodeShape.crystals.size)
    val small = style(fonts, FontWeight.Medium, 13f, colors.muted)
    fun rolled() = state.rolled()
    Box(
        Modifier.absoluteOffset(18.dp, (top + 38f).dp)
            .size(across.dp, 20.dp)
            .clipToBounds()
            .clearAndSetSemantics { contentDescription = if (state.opened) private else shut },
    ) {
        // The old count rolls out before the new one rolls in.
        Fitted(
            shut,
            small,
            Modifier.fillMaxSize().graphicsLayer {
                translationY = -size.height * minOf(1f, rolled() * 2f)
            },
        )
        Fitted(
            private,
            small,
            Modifier.fillMaxSize().graphicsLayer {
                translationY = size.height * (1f - maxOf(0f, rolled() * 2f - 1f))
            },
        )
    }
    val button =
        if (layout.wide) Offset(17f + 19f, top + 84f) else Offset(layout.titleWidth - 36f, 64f)
    HeaderButton(state, button, colors, onTouch)
}

// Nothing in the header may change before the unlock has said yes, so not the opening alone.
private fun GeodeState.rolled() = if (unlocked) smoothStep(.1f, .9f, open) else 0f

@Composable
private fun HeaderButton(
    state: GeodeState,
    button: Offset,
    colors: GeodeColors,
    onTouch: () -> Unit,
) {
    val close = stringResource(Res.string.geode_close)
    val add = stringResource(Res.string.geode_new_album)
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.opened) {
        if (state.opened) runCatching { focus.requestFocus() }
    }
    val opened = state.opened
    val press =
        if (opened) {
            Modifier.clickable(role = Role.Button) {
                    onTouch()
                    state.close()
                }
                .semantics { contentDescription = close }
        } else {
            Modifier.semantics {
                role = Role.Button
                contentDescription = add
                disabled()
            }
        }
    Box(
        Modifier.absoluteOffset((button.x - 24f).dp, (button.y - 24f).dp)
            .size(48.dp)
            .focusRequester(focus)
            .clip(CircleShape)
            .then(press),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(38.dp)) {
            drawCircle(colors.chip)
            rotate(state.rolled() * 135f) {
                val arm = 7.dp.toPx()
                val width = 2.dp.toPx()
                val across2 = Offset(arm, 0f)
                val down = Offset(0f, arm)
                drawLine(colors.text, center - across2, center + across2, width, StrokeCap.Round)
                drawLine(colors.text, center - down, center + down, width, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Caption(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    photos: List<GeodePhoto>,
    fonts: FontFamily,
) {
    // Kept after the photo is back, out of sight: taking it down would hold up the last frames.
    val last = remember { intArrayOf(-1) }
    if (state.selected >= 0) last[0] = state.selected
    val photo = photos.getOrNull(last[0]) ?: return
    val box = layout.caption
    Column(
        // The photo's own node says both lines.
        Modifier.area(box).clipToBounds().clearAndSetSemantics {},
        verticalArrangement = if (layout.wide) Arrangement.Center else Arrangement.Top,
    ) {
        val align = if (layout.wide) TextAlign.Start else TextAlign.Center
        val slide =
            Modifier.fillMaxWidth().graphicsLayer {
                val shown = smoothStep(.45f, 1f, state.lift)
                translationY = -52.dp.toPx() * (1f - shown)
                alpha = smoothStep(.45f, .6f, state.lift)
            }
        BasicText(
            photo.name,
            slide,
            style = style(fonts, FontWeight.Bold, 17f, GeodeColors.Caption).copy(textAlign = align),
            maxLines = if (layout.wide) 3 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            photo.date,
            slide,
            style =
                style(fonts, FontWeight.Medium, 13f, GeodeColors.Caption).copy(textAlign = align),
            maxLines = 1,
        )
    }
}

// The canvas has no semantics of its own. A crystal is in the tree only while the stone is open.
@Composable
private fun Nodes(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    pebble: String,
    photos: List<GeodePhoto>,
    colors: GeodeColors,
    onTouch: () -> Unit,
) {
    val crystals = remember { List(GeodeShape.crystals.size) { FocusRequester() } }
    // The crystal the keys lifted, whose focus goes with the photo and comes back with it.
    val keyed = remember { mutableIntStateOf(-1) }
    PebbleNode(state, layout.cells[GeodePebbleCell], pebble, colors, onTouch)
    LiftedNode(state, layout, photos, crystals, keyed, onTouch)
    Crystals(
        state,
        layout,
        photos,
        crystals,
        onKey = {
            onTouch()
            keyed.intValue = it
            state.show(it)
        },
        onTouch = onTouch,
    )
}

@Composable
private fun PebbleNode(
    state: GeodeState,
    cell: Rect,
    pebble: String,
    colors: GeodeColors,
    onTouch: () -> Unit,
) {
    val label = stringResource(Res.string.geode_pebble, pebble)
    val open = stringResource(Res.string.geode_open)
    val focus = remember { FocusRequester() }
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.opened) {
        if (state.opened) {
            wasOpen = true
        } else if (wasOpen) {
            wasOpen = false
            runCatching { focus.requestFocus() }
        }
    }
    if (state.opened) return
    Box(
        Modifier.area(cell)
            .keepSystemGesturesOff()
            .pressedByKeys(colors.accent, SheetRadius, focus) {
                onTouch()
                state.openByClick()
            }
            .semantics {
                contentDescription = label
                customActions =
                    listOf(
                        CustomAccessibilityAction(open) {
                            onTouch()
                            state.openByClick()
                            true
                        },
                    )
                onClick {
                    onTouch()
                    state.knock()
                    true
                }
            },
    )
}

@Composable
private fun LiftedNode(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    photos: List<GeodePhoto>,
    crystals: List<FocusRequester>,
    keyed: MutableIntState,
    onTouch: () -> Unit,
) {
    val dp = LocalDensity.current.density
    val focus = remember { FocusRequester() }
    val putBack = stringResource(Res.string.geode_put_back)
    val lines = photos.map { stringResource(Res.string.geode_photo, it.name, it.date) }
    val out by
        remember(state) {
            derivedStateOf { state.opened && state.lifted && state.selected >= 0 }
        }
    if (out) {
        Box(
            Modifier.area(layout.photo * (1f / dp))
                .pressedByKeys(GeodeColors.Caption, SheetRadius, focus) {
                    onTouch()
                    state.putBack()
                }
                .semantics {
                    role = Role.Button
                    contentDescription = lines.getOrElse(state.selected) { "" }
                    onClick(putBack) {
                        onTouch()
                        state.putBack()
                        true
                    }
                },
        )
    }
    LaunchedEffect(out) {
        val key = keyed.intValue
        if (key < 0) return@LaunchedEffect
        if (out) {
            runCatching { focus.requestFocus() }
        } else {
            if (state.opened) runCatching { crystals[key].requestFocus() }
            keyed.intValue = -1
        }
    }
}

// Composed once, while the stone is shut too: ten nodes changed in the frame a move starts or ends
// are a late frame on a slow phone. Until it is open there is nothing in them to reach.
@Composable
private fun Crystals(
    state: GeodeState,
    layout: GeodeAlbumsLayout,
    photos: List<GeodePhoto>,
    requesters: List<FocusRequester>,
    onKey: (Int) -> Unit,
    onTouch: () -> Unit,
) {
    val dp = LocalDensity.current.density
    val pose = remember(layout) { geodePose(1f, layout.stone) }
    fun reachable() = state.opened && !(state.lifted && state.selected >= 0)
    GeodeShape.crystals.forEachIndexed { i, crystal ->
        val at = pose.toScreen(crystal.center) / dp
        val half = maxOf(22f, pose.unit * .15f / dp)
        val line = stringResource(Res.string.geode_photo, photos[i].name, photos[i].date)
        Box(
            Modifier.area(Rect(at.x - half, at.y - half, at.x + half, at.y + half))
                .focusProperties { canFocus = reachable() }
                .pressedByKeys(GeodeColors.Caption, half, requesters[i]) { onKey(i) }
                .semantics {
                    if (!reachable()) return@semantics
                    role = Role.Button
                    contentDescription = line
                    onClick {
                        onTouch()
                        state.show(i)
                        true
                    }
                },
        )
    }
}

// Enter and space press a focused node, and a ring shows where the keys are. Not clickable, which
// would take the pointer from the stone.
@Composable
private fun Modifier.pressedByKeys(
    ring: Color,
    corner: Float,
    requester: FocusRequester,
    press: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val keys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    return drawBehind {
            if (focused && keys) {
                val out = 2.dp.toPx()
                drawRoundRect(
                    ring,
                    Offset(-out, -out),
                    Size(size.width + 2 * out, size.height + 2 * out),
                    CornerRadius(corner.dp.toPx() + out),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        .focusRequester(requester)
        .onFocusChanged {
            focused = it.isFocused
            if (!it.isFocused) held = false
        }
        .onKeyEvent {
            if (it.key != Key.Enter && it.key != Key.NumPadEnter && it.key != Key.Spacebar) {
                return@onKeyEvent false
            }
            // On the way up: a press moves the focus on, where the same key must not press too.
            if (it.type == KeyEventType.KeyDown) {
                held = true
            } else if (it.type == KeyEventType.KeyUp && held) {
                held = false
                press()
            }
            true
        }
        .focusable()
}

@Composable
private fun GeodeAlbumsPreview(dark: Boolean) {
    LabTheme(darkTheme = dark) {
        GeodeAlbums(
            rememberGeodeState(PreviewPhotos) { true },
            PreviewAlbums,
            "Creek bed",
            PreviewPhotos,
            // The host that renders previews has no SoundPool.
            sounds = SilentSoundPlayer,
        )
    }
}

private val PreviewAlbums =
    listOf("Saturday hikes", "Biscuit", "Nana's garden", "Road trips", "Sunday kitchen")
        .zip(listOf(214, 388, 96, 152, 71))
        .mapIndexed { i, (name, count) -> GeodeAlbum(name, count, "files/geode/album_$i.webp") }

private val PreviewPhotos =
    List(10) { GeodePhoto("Low tide, Outer Banks", "July 28", "files/geode/photo_$it.webp") }

@Preview(widthDp = 411, heightDp = 844)
@Composable
private fun GeodeAlbumsLightPreview() = GeodeAlbumsPreview(dark = false)

@Preview(widthDp = 411, heightDp = 844)
@Composable
private fun GeodeAlbumsDarkPreview() = GeodeAlbumsPreview(dark = true)

@Preview(widthDp = 720, heightDp = 320)
@Composable
private fun GeodeAlbumsWidePreview() = GeodeAlbumsPreview(dark = true)

@Preview(widthDp = 411, heightDp = 844)
@Composable
private fun GeodeAlbumsPlainPreview() {
    CompositionLocalProvider(LocalPixelShaders provides false) {
        GeodeAlbumsPreview(dark = false)
    }
}
