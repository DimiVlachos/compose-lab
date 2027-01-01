package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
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
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePreviewFiles
import dev.dimvlachos.lab.core.presentation.ui.GlassAvatars
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.RibbedGlassColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.ribbedglass_app_title
import dev.dimvlachos.lab.resources.ribbedglass_caught_up
import dev.dimvlachos.lab.resources.ribbedglass_close
import dev.dimvlachos.lab.resources.ribbedglass_copied
import dev.dimvlachos.lab.resources.ribbedglass_copy
import dev.dimvlachos.lab.resources.ribbedglass_door_line
import dev.dimvlachos.lab.resources.ribbedglass_followers
import dev.dimvlachos.lab.resources.ribbedglass_like
import dev.dimvlachos.lab.resources.ribbedglass_more
import dev.dimvlachos.lab.resources.ribbedglass_more_options
import dev.dimvlachos.lab.resources.ribbedglass_mute
import dev.dimvlachos.lab.resources.ribbedglass_nothing_saved
import dev.dimvlachos.lab.resources.ribbedglass_photo
import dev.dimvlachos.lab.resources.ribbedglass_photo_count
import dev.dimvlachos.lab.resources.ribbedglass_profile_bio
import dev.dimvlachos.lab.resources.ribbedglass_profile_name
import dev.dimvlachos.lab.resources.ribbedglass_report
import dev.dimvlachos.lab.resources.ribbedglass_reported
import dev.dimvlachos.lab.resources.ribbedglass_save
import dev.dimvlachos.lab.resources.ribbedglass_saved
import dev.dimvlachos.lab.resources.ribbedglass_saved_hint
import dev.dimvlachos.lab.resources.ribbedglass_tab_explore
import dev.dimvlachos.lab.resources.ribbedglass_tab_home
import dev.dimvlachos.lab.resources.ribbedglass_tab_saved
import dev.dimvlachos.lab.resources.ribbedglass_tab_you
import dev.dimvlachos.lab.resources.ribbedglass_unmute
import dev.dimvlachos.lab.resources.ribbedglass_your_profile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

@Stable
internal class RibbedGlassPictures {
    var photos by mutableStateOf<List<ImageBitmap>?>(null)
}

private const val FadeMillis = 450
private const val LikeMillis = 200
// Past this the bars' labels no longer fit their tabs and their title its bar.
private const val BarTextLimit = 1.5f
private const val TitleLine = 40f
private const val TitleTravel = 70f

private const val FadeInside = 14f
private const val FadeOutside = 4f

private fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

@Composable
internal fun RibbedGlassApp(
    photos: List<GlassPhoto>,
    modifier: Modifier = Modifier,
    state: RibbedGlassState = remember { RibbedGlassState(photos.map { it.author }) },
    pictures: RibbedGlassPictures = remember { RibbedGlassPictures() },
    insets: WindowInsets = WindowInsets(0),
    onSound: (GlassSound) -> Unit = {},
    onTouch: () -> Unit = {},
    compile: () -> RibbedGlass? = ::compileRibbedGlass,
) {
    require(photos.size == GlassShot.entries.size) { "One entry for every picture, in order" }
    val colors = if (LabTheme.isDark) RibbedGlassColors.Dark else RibbedGlassColors.Light
    val painter = rememberRibbedGlassPainter(compile)
    val appear = rememberAppear(pictures)
    val density = LocalDensity.current
    val dp = density.density
    LaunchedEffect(painter, appear, colors, dp) {
        painter.warmDoor(dp, colors) { snapshotFlow { appear.value }.first { it == 1f } }
    }
    val lines = lines(photos)
    val medium = Font(Res.font.instrument_sans_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, weight = FontWeight.Bold)
    val type =
        remember(medium, bold, colors, density.density, density.fontScale) {
            GlassType(FontFamily(medium, bold), colors, density)
        }
    val measurer = rememberTextMeasurer()
    val measure = remember(measurer, lines, type) { measureOf(measurer, lines, type, density) }

    // Two live regions take turns, so that a line said again still changes one of them.
    var said by remember { mutableStateOf("") }
    var turn by remember { mutableStateOf(false) }
    Listen(state, lines, onSound) {
        said = it
        turn = !turn
    }
    Run(state, onTouch)

    val words = rememberGraphicsLayer()
    val touched by rememberUpdatedState(onTouch)
    // The geometry is physical in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxSize().clipToBounds().background(colors.app)) {
            val width = constraints.maxWidth / dp
            val height = constraints.maxHeight / dp
            val left = insets.getLeft(density, LayoutDirection.Ltr) / dp
            val right = insets.getRight(density, LayoutDirection.Ltr) / dp
            val bottom = insets.getBottom(density) / dp
            val around = remember(left, right, bottom) { GlassInsets(left, right, bottom) }
            // The door and the bars take this one, which a new list of saved photos leaves alone.
            val frame =
                remember(width, height, around, measure) {
                    ribbedGlassLayout(width, height, around, emptyList(), measure)
                }
            val layout =
                remember(frame, state.saved) { frame.withSaved(state.saved, around, measure) }
            val reduced = rememberReducedMotion()
            val longPress = LocalViewConfiguration.current.longPressTimeoutMillis
            SideEffect {
                state.reducedMotion = reduced
                state.longPressMillis = longPress
                state.layout = layout
            }
            Box(Modifier.fillMaxSize().fingers(state) { touched() }) {
                Canvas(Modifier.fillMaxSize()) {
                    with(painter) {
                        drawPages(
                            state,
                            layout,
                            pictures.photos,
                            colors,
                            appear = appear.value,
                        )
                    }
                }
                Pages(state, layout, lines, type, colors, words, onTouch)
                Canvas(Modifier.fillMaxSize()) {
                    with(painter) {
                        drawGlass(state, layout, pictures.photos, colors, appear.value) {
                            drawLayer(words)
                        }
                    }
                }
                Door(state, frame, lines, type, colors, { painter.warming }, onTouch)
                Box(Modifier.fillMaxSize().cutByDoor(state, frame)) {
                    TopBar(state, frame, lines, type, colors, onTouch)
                    TabBar(state, frame, lines, type, colors, onTouch)
                }
            }
            // Not a text composable: that would compose and measure again in the middle of a
            // move. Side by side, since Android drops a node that another one covers.
            for (second in listOf(false, true)) {
                Box(
                    Modifier.offset(x = if (second) 1.dp else 0.dp).size(1.dp).semantics {
                        liveRegion = LiveRegionMode.Polite
                        text = AnnotatedString(if (turn == second) said else "")
                    },
                )
            }
        }
    }
}

// The pictures fade in together once they are decoded. A preview is a single frame, which can't
// wait for another thread, so there they are read as it composes.
@Composable
private fun rememberAppear(pictures: RibbedGlassPictures): Animatable<Float, AnimationVector1D> {
    if (LocalInspectionMode.current) {
        GeodePreviewFiles()
        remember(pictures) {
            runBlocking { loadRibbedGlassPhotos() }.also { pictures.photos = it }
        }
    } else {
        LaunchedEffect(pictures) {
            if (pictures.photos == null) pictures.photos = loadRibbedGlassPhotos()
        }
    }
    val appear = remember(pictures) { Animatable(if (pictures.photos == null) 0f else 1f) }
    val decoded = pictures.photos != null
    LaunchedEffect(appear, decoded) {
        if (decoded) appear.animateTo(1f, tween(FadeMillis, easing = EaseInOut))
    }
    return appear
}

private data class Lines(
    val authors: List<String>,
    val titles: List<String>,
    val places: List<String>,
    val doorLines: List<String>,
    val photos: List<String>,
    val likes: List<String>,
    val mores: List<String>,
    val mutes: List<String>,
    val unmutes: List<String>,
    val tabs: List<String>,
    val appTitle: String,
    val yourProfile: String,
    val moreOptions: String,
    val caughtUp: String,
    val nothingSaved: String,
    val savedHint: String,
    val profileName: String,
    val profileBio: String,
    val photoCount: String,
    val followers: String,
    val close: String,
    val save: String,
    val saved: String,
    val copy: String,
    val copied: String,
    val report: String,
    val reported: String,
) {
    fun row(row: GlassRow, on: Boolean, photo: Int): String =
        when (row) {
            GlassRow.Save -> if (on) saved else save
            GlassRow.Copy -> if (on) copied else copy
            GlassRow.Mute -> if (on) unmutes[photo] else mutes[photo]
            GlassRow.Report -> if (on) reported else report
        }

    fun rowsEitherWay(row: GlassRow): List<String> =
        titles.indices.flatMap { listOf(row(row, false, it), row(row, true, it)) }.distinct()
}

private fun RibbedGlassState.isOn(row: GlassRow, photo: Int): Boolean =
    when (row) {
        GlassRow.Save -> photo in saved
        GlassRow.Copy -> copied == photo
        GlassRow.Mute -> isMuted(photo)
        GlassRow.Report -> photo in reported
    }

@Composable
private fun lines(photos: List<GlassPhoto>): Lines {
    val titles = photos.map { stringResource(it.title) }
    val places = photos.map { stringResource(it.place) }
    val authors = photos.map { it.author }
    val first = authors.map { it.substringBefore(' ') }
    return Lines(
        authors = authors,
        titles = titles,
        places = places,
        doorLines =
            authors.indices.map {
                stringResource(
                    Res.string.ribbedglass_door_line,
                    authors[it],
                    places[it].substringBefore(", "),
                )
            },
        photos =
            authors.indices.map {
                stringResource(Res.string.ribbedglass_photo, titles[it], authors[it])
            },
        likes = authors.map { stringResource(Res.string.ribbedglass_like, it) },
        mores = authors.map { stringResource(Res.string.ribbedglass_more, it) },
        mutes = first.map { stringResource(Res.string.ribbedglass_mute, it) },
        unmutes = first.map { stringResource(Res.string.ribbedglass_unmute, it) },
        tabs =
            listOf(
                stringResource(Res.string.ribbedglass_tab_home),
                stringResource(Res.string.ribbedglass_tab_explore),
                stringResource(Res.string.ribbedglass_tab_saved),
                stringResource(Res.string.ribbedglass_tab_you),
            ),
        appTitle = stringResource(Res.string.ribbedglass_app_title),
        yourProfile = stringResource(Res.string.ribbedglass_your_profile),
        moreOptions = stringResource(Res.string.ribbedglass_more_options),
        caughtUp = stringResource(Res.string.ribbedglass_caught_up),
        nothingSaved = stringResource(Res.string.ribbedglass_nothing_saved),
        savedHint = stringResource(Res.string.ribbedglass_saved_hint),
        profileName = stringResource(Res.string.ribbedglass_profile_name),
        profileBio = stringResource(Res.string.ribbedglass_profile_bio),
        photoCount = stringResource(Res.string.ribbedglass_photo_count),
        followers = stringResource(Res.string.ribbedglass_followers),
        close = stringResource(Res.string.ribbedglass_close),
        save = stringResource(Res.string.ribbedglass_save),
        saved = stringResource(Res.string.ribbedglass_saved),
        copy = stringResource(Res.string.ribbedglass_copy),
        copied = stringResource(Res.string.ribbedglass_copied),
        report = stringResource(Res.string.ribbedglass_report),
        reported = stringResource(Res.string.ribbedglass_reported),
    )
}

private class GlassType(fonts: FontFamily, colors: RibbedGlassColors, density: Density) {
    private val barScale = min(density.fontScale, BarTextLimit) / density.fontScale
    private val family = fonts

    private fun style(
        size: Float,
        line: Float,
        weight: FontWeight,
        color: Color,
        align: TextAlign = TextAlign.Start,
    ) =
        TextStyle(
            color = color,
            fontFamily = family,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            lineHeightStyle =
                LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            textAlign = align,
        )

    // The title's line stays within the top bar.
    val title =
        style(
                25f * barScale,
                min(TitleLine * min(density.fontScale, BarTextLimit), TitleLine + 12f) /
                    density.fontScale,
                FontWeight.Bold,
                colors.glassInk,
            )
            .copy(letterSpacing = (-.02f).em)
    val tab = style(12f * barScale, 16f * barScale, FontWeight.Bold, colors.glassInk)
    val name = style(15f, 21f, FontWeight.Bold, colors.ink)
    val place = style(13f, 18f, FontWeight.Medium, colors.muted)
    val caughtUp = style(14f, 20f, FontWeight.Medium, colors.muted, TextAlign.Center)
    val savedTitle = style(14f, 20f, FontWeight.Bold, colors.ink)
    val savedAuthor = style(13f, 18f, FontWeight.Medium, colors.muted)
    val nothingSaved = style(18f, 25f, FontWeight.Bold, colors.ink, TextAlign.Center)
    val savedHint = style(14f, 20f, FontWeight.Medium, colors.muted, TextAlign.Center)
    val profileName = style(22f, 28f, FontWeight.Bold, colors.ink)
    val profileBio = style(14f, 20f, FontWeight.Medium, colors.muted)
    val count = style(14f, 20f, FontWeight.Bold, colors.ink)
    val doorTitle =
        style(22f, 27f, FontWeight.Bold, colors.glassInk).copy(letterSpacing = (-.015f).em)
    val doorLine = style(14f, 20f, FontWeight.Bold, colors.glassInk)
    val row = style(16f, 22f, FontWeight.Bold, colors.glassInk)
    val initials = style(13f, 16f, FontWeight.Bold, Color.White, TextAlign.Center)
}

private fun measureOf(
    measurer: TextMeasurer,
    lines: Lines,
    type: GlassType,
    density: Density,
) = GlassMeasure { copy, index, width ->
    val (texts, style) =
        when (copy) {
            GlassCopy.Title -> listOf(lines.appTitle) to type.title
            GlassCopy.Name -> listOf(lines.authors[index]) to type.name
            GlassCopy.Place -> listOf(lines.places[index]) to type.place
            GlassCopy.CaughtUp -> listOf(lines.caughtUp) to type.caughtUp
            GlassCopy.SavedTitle -> listOf(lines.titles[index]) to type.savedTitle
            GlassCopy.SavedAuthor -> listOf(lines.authors[index]) to type.savedAuthor
            GlassCopy.NothingSaved -> listOf(lines.nothingSaved) to type.nothingSaved
            GlassCopy.SavedHint -> listOf(lines.savedHint) to type.savedHint
            GlassCopy.ProfileName -> listOf(lines.profileName) to type.profileName
            GlassCopy.ProfileBio -> listOf(lines.profileBio) to type.profileBio
            GlassCopy.PhotoCount -> listOf(lines.photoCount) to type.count
            GlassCopy.Followers -> listOf(lines.followers) to type.count
            // The door is one size for every photo.
            GlassCopy.DoorTitle -> lines.titles to type.doorTitle
            GlassCopy.DoorLine -> lines.doorLines to type.doorLine
            GlassCopy.Row -> lines.rowsEitherWay(GlassRow.entries[index]) to type.row
        }
    val most = Constraints(maxWidth = (width * density.density).roundToInt().coerceAtLeast(0))
    texts.maxOf { measurer.measure(it, style, constraints = most).size.height } / density.density
}

@Composable
private fun Listen(
    state: RibbedGlassState,
    lines: Lines,
    onSound: (GlassSound) -> Unit,
    say: (String) -> Unit,
) {
    val words by rememberUpdatedState(lines)
    val play by rememberUpdatedState(onSound)
    val said by rememberUpdatedState(say)
    DisposableEffect(state) {
        val listener: (GlassEvent) -> Unit = { event ->
            when (event) {
                is GlassEvent.Sound -> play(event.sound)
                is GlassEvent.Chose -> {
                    val photo = state.doorPhoto
                    said(words.row(event.row, state.isOn(event.row, photo), photo))
                }
            }
        }
        state.emit = listener
        onDispose { if (state.emit === listener) state.emit = {} }
    }
}

@Composable
private fun Run(state: RibbedGlassState, onTouch: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.moving) {
                    snapshotFlow { state.moving }.first { it }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the page.
                    val seconds = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    state.step(seconds)
                }
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancel() }

    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.doorOpen,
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

// Every touch on the stage is the state's to read: it knows what is under a finger.
private fun Modifier.fingers(state: RibbedGlassState, onTouch: () -> Unit): Modifier =
    pointerInput(state) {
        awaitPointerEventScope {
            val down = mutableSetOf<PointerId>()
            try {
                while (true) {
                    for (change in awaitPointerEvent().changes) {
                        val id = change.id
                        val at = change.position / density
                        val time = change.uptimeMillis
                        if (change.changedToDownIgnoreConsumed()) {
                            if (change.isConsumed) continue
                            down += id
                            // A tour's finger lifts before this one lands.
                            onTouch()
                            state.down(id.value, at, time)
                        } else if (id in down) {
                            // A gesture the system takes over comes as one already consumed.
                            if (change.isConsumed) {
                                state.cancel()
                                down -= id
                                continue
                            }
                            if (change.changedToUp()) {
                                state.up(id.value, at, time)
                                down -= id
                            } else if (change.positionChanged()) {
                                state.move(id.value, at, time)
                            }
                        }
                        change.consume()
                    }
                }
            } finally {
                if (down.isNotEmpty()) state.cancel()
            }
        }
    }

private fun RibbedGlassState.covers(layout: RibbedGlassLayout, bar: Rect): Boolean =
    doorOpen && layout.doorOverBars && layout.door.overlaps(bar)

private fun Modifier.cutByDoor(state: RibbedGlassState, layout: RibbedGlassLayout): Modifier =
    drawWithContent {
        if (!layout.doorOverBars || state.door <= .001f) {
            drawContent()
            return@drawWithContent
        }
        clipRect(
            left = state.doorX() * density,
            top = layout.door.top * density,
            bottom = layout.door.bottom * density,
            clipOp = ClipOp.Difference,
        ) {
            this@drawWithContent.drawContent()
        }
    }

private fun Modifier.at(area: Rect, within: Offset = Offset.Zero): Modifier =
    layout { measurable, _ ->
        val placeable =
            measurable.measure(
                Constraints.fixed(
                    area.width.dp.roundToPx().coerceAtLeast(0),
                    area.height.dp.roundToPx().coerceAtLeast(0),
                ),
            )
        layout(0, 0) {
            placeable.place(
                area.left.dp.roundToPx() - within.x.dp.roundToPx(),
                area.top.dp.roundToPx() - within.y.dp.roundToPx(),
            )
        }
    }

private class Laid {
    var result: TextLayoutResult? = null
}

private fun SemanticsPropertyReceiver.reads(line: String, laid: Laid) {
    text = AnnotatedString(line)
    getTextLayoutResult { results -> laid.result?.let(results::add) != null }
}

@Composable
private fun Words(
    line: String,
    style: TextStyle,
    modifier: Modifier,
    softWrap: Boolean = true,
    isHeading: Boolean = false,
    shown: () -> Boolean,
) {
    val laid = remember { Laid() }
    Box(
        modifier.clearAndSetSemantics {
            if (shown()) {
                reads(line, laid)
                if (isHeading) heading()
            }
        },
        propagateMinConstraints = true,
    ) {
        BasicText(line, style = style, softWrap = softWrap, onTextLayout = { laid.result = it })
    }
}

// Enter and space press a focused node, and a ring shows where the keys are. Not clickable, which
// would take the pointer from the stage. Goes before a node's clearAndSetSemantics, which would
// otherwise drop what focusable says about it.
@Composable
private fun Modifier.pressedByKeys(
    ring: Color,
    enabled: () -> Boolean = { true },
    onReached: () -> Unit = {},
    press: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    return drawWithContent {
        drawContent()
        if (focused && input.inputMode == InputMode.Keyboard) {
            val inset = 3.dp.toPx()
            drawRoundRect(
                ring,
                Offset(inset, inset),
                Size(size.width - 2 * inset, size.height - 2 * inset),
                CornerRadius(10.dp.toPx()),
                style = Stroke(2.dp.toPx()),
            )
        }
    }
        .focusProperties { canFocus = enabled() }
        .onFocusChanged {
            focused = it.isFocused
            if (!it.isFocused) {
                held = false
            } else if (input.inputMode == InputMode.Keyboard) {
                onReached()
            }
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

// The prototype's icons, on a 24 by 24 field. The arcs' flags are written apart: PathParser reads
// SVG's packed "100" as one number.
private enum class GlassIcon(data: String, val stroke: Float = 1.9f) {
    Heart(
        "M12 20.300C5.500 15.900 3.200 12.600 3.200 9.200 3.200 6.500 5.300 4.500 7.800 4.500c1.700 0 " +
            "3.300 1 4.200 2.700.9-1.700 2.500-2.700 4.200-2.700 2.500 0 4.600 2 4.600 4.700 0 " +
            "3.400-2.300 6.700-8.800 11.100z",
    ),
    Dots("M5 12h.01M12 12h.01M19 12h.01", 2.8f),
    Mark("M6.500 4h11v16.200L12 16.300l-5.500 3.900z"),
    Link(
        "M10 14a4 4 0 0 0 5.700 0l3-3A4 4 0 0 0 13 5.300l-1 1M14 10a4 4 0 0 0 -5.700 0l-3 3A4 4 0 0 " +
            "0 11 18.700l1-1",
    ),
    Mute("M4 9.500v5h3.500L12 18.500v-13L7.500 9.500zM16 10l4.500 4.500M20.500 10L16 14.500"),
    Flag("M6 21V4.500c3-1.500 6 1.500 12 0v9c-6 1.500-9-1.500-12 0"),
    Home("M4 11l8-7 8 7v8.500H4z"),
    Look("M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17zM15.500 8.500l-2 5-5 2 2-5z"),
    You("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4.500 20.500c.6-4 3.700-6 7.500-6s6.900 2 7.500 6z"),
    Close("M6.500 6.500l11 11M17.500 6.500l-11 11");

    val path by lazy { PathParser().parsePathString(data).toPath() }
}

private val TabIcons = listOf(GlassIcon.Home, GlassIcon.Look, GlassIcon.Mark, GlassIcon.You)
private val RowIcons = listOf(GlassIcon.Mark, GlassIcon.Link, GlassIcon.Mute, GlassIcon.Flag)

private fun DrawScope.icon(icon: GlassIcon, color: Color, fill: Float = 0f) {
    translate(center.x - 12 * density, center.y - 12 * density) {
        scale(density, density, Offset.Zero) {
            if (fill > 0f) drawPath(icon.path, color, alpha = fill)
            drawPath(
                icon.path,
                color,
                style = Stroke(icon.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

// In a circle of a fixed size, so large type does not grow them.
@Composable
private fun Initials(name: String, size: Float, style: TextStyle) {
    val fixed = with(LocalDensity.current) { size.dp.toSp() }
    val letters = name.split(' ').joinToString("") { it.take(1) }
    BasicText(
        letters,
        style = style.copy(fontSize = fixed, lineHeight = fixed),
        softWrap = false,
    )
}

@Composable
private fun Pages(
    state: RibbedGlassState,
    layout: RibbedGlassLayout,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    words: GraphicsLayer,
    onTouch: () -> Unit,
) {
    val dp = LocalDensity.current.density
    Box(
        Modifier.fillMaxSize()
            .semantics {
                if (state.doorOpen) return@semantics
                verticalScrollAxisRange =
                    ScrollAxisRange(
                        value = { state.scroll(state.tab) },
                        maxValue = { layout.pages[state.tab.ordinal].height - layout.height },
                    )
                scrollBy { _, y ->
                    onTouch()
                    state.scrollBy(y / dp)
                    true
                }
            }
            .drawWithContent {
                words.record { this@drawWithContent.drawContent() }
                drawLayer(words)
            },
    ) {
        for (tab in GlassTab.entries) {
            Box(
                Modifier.fillMaxSize().offset {
                    val across = (tab.ordinal - state.page) * (layout.width + GlassPageGap)
                    IntOffset(across.dp.roundToPx(), -state.scroll(tab).dp.roundToPx())
                },
            ) {
                Page(state, tab, layout.pages[tab.ordinal], lines, type, colors, onTouch)
            }
        }
    }
}

@Composable
private fun Page(
    state: RibbedGlassState,
    tab: GlassTab,
    page: GlassPage,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    onTouch: () -> Unit,
) {
    fun current() = state.tab == tab && !state.doorOpen
    for (place in page.photos) {
        val photo = place.photo
        val open = {
            onTouch()
            state.openDoor(photo)
        }
        Box(
            Modifier.at(place.rect)
                .then(
                    if (tab == GlassTab.Home) {
                        Modifier
                    } else {
                        Modifier.pressedByKeys(
                            colors.ink,
                            enabled = ::current,
                            onReached = { state.reveal(place.rect.top) },
                            press = open,
                        )
                    },
                )
                .clearAndSetSemantics {
                    if (!current()) return@clearAndSetSemantics
                    contentDescription = lines.photos[photo]
                    customActions =
                        listOf(
                            CustomAccessibilityAction(lines.moreOptions) {
                                open()
                                true
                            },
                        )
                    if (tab != GlassTab.Home) {
                        role = Role.Button
                        onClick {
                            open()
                            true
                        }
                    }
                },
        )
    }
    for (mark in page.marks) Mark(state, mark, lines, type, colors, ::current, onTouch)
    for (word in page.words) {
        val (line, style) =
            when (word.copy) {
                GlassCopy.Name -> lines.authors[word.photo] to type.name
                GlassCopy.Place -> lines.places[word.photo] to type.place
                GlassCopy.CaughtUp -> lines.caughtUp to type.caughtUp
                GlassCopy.SavedTitle -> lines.titles[word.photo] to type.savedTitle
                GlassCopy.SavedAuthor -> lines.authors[word.photo] to type.savedAuthor
                GlassCopy.NothingSaved -> lines.nothingSaved to type.nothingSaved
                GlassCopy.SavedHint -> lines.savedHint to type.savedHint
                GlassCopy.ProfileName -> lines.profileName to type.profileName
                GlassCopy.ProfileBio -> lines.profileBio to type.profileBio
                GlassCopy.PhotoCount -> lines.photoCount to type.count
                GlassCopy.Followers -> lines.followers to type.count
                else -> continue
            }
        Words(line, style, Modifier.at(word.rect), shown = ::current)
    }
}

@Composable
private fun Mark(
    state: RibbedGlassState,
    mark: MarkPlace,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    current: () -> Boolean,
    onTouch: () -> Unit,
) {
    val photo = mark.photo
    when (mark.mark) {
        GlassMark.Avatar ->
            Box(
                Modifier.at(mark.rect)
                    .clearAndSetSemantics {}
                    .drawBehind {
                        drawCircle(GlassAvatars[photo])
                    },
                contentAlignment = Alignment.Center,
            ) {
                Initials(lines.authors[photo], 13f, type.initials)
            }
        GlassMark.Face ->
            Box(
                Modifier.at(mark.rect)
                    .clearAndSetSemantics {}
                    .drawBehind {
                        drawCircle(colors.app, size.minDimension / 2 + 4.dp.toPx())
                        drawCircle(GlassAvatars[photo])
                    },
                contentAlignment = Alignment.Center,
            ) {
                Initials(lines.profileName, 28f, type.initials)
            }
        GlassMark.Like -> {
            val like = {
                onTouch()
                state.like(photo)
            }
            val fill by
                animateFloatAsState(
                    if (photo in state.liked) 1f else 0f,
                    tween(LikeMillis, easing = EaseInOut),
                )
            Box(
                Modifier.at(mark.rect)
                    .pressedByKeys(
                        colors.ink,
                        enabled = current,
                        onReached = { state.reveal(mark.rect.top) },
                        press = like,
                    )
                    .clearAndSetSemantics {
                        if (!current()) return@clearAndSetSemantics
                        contentDescription = lines.likes[photo]
                        role = Role.Button
                        toggleableState = ToggleableState(photo in state.liked)
                        onClick {
                            like()
                            true
                        }
                    }
                    .drawBehind {
                        icon(GlassIcon.Heart, lerp(colors.ink, colors.heart, fill), fill)
                    },
            )
        }
        GlassMark.More -> {
            val open = {
                onTouch()
                state.openDoor(photo)
            }
            Box(
                Modifier.at(mark.rect)
                    .pressedByKeys(
                        colors.ink,
                        enabled = current,
                        onReached = { state.reveal(mark.rect.top) },
                        press = open,
                    )
                    .clearAndSetSemantics {
                        if (!current()) return@clearAndSetSemantics
                        contentDescription = lines.mores[photo]
                        role = Role.Button
                        onClick {
                            open()
                            true
                        }
                    }
                    .drawBehind { icon(GlassIcon.Dots, colors.ink) },
            )
        }
    }
}

// Composed while it is shut too, so no frame of its slide has words to lay out. Until it is open
// there is nothing in it to reach.
@Composable
private fun Door(
    state: RibbedGlassState,
    layout: RibbedGlassLayout,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    warming: () -> Boolean,
    onTouch: () -> Unit,
) {
    val photo = state.doorPhoto
    val title = lines.titles[photo]
    val over = remember { Paint() }
    val open = { state.doorOpen }
    Box(
        Modifier.layout { measurable, _ ->
                val door = layout.door
                val placeable =
                    measurable.measure(
                        Constraints.fixed(door.width.dp.roundToPx(), door.height.dp.roundToPx()),
                    )
                layout(0, 0) {
                    placeable.place(state.doorX().dp.roundToPx(), door.top.dp.roundToPx())
                }
            }
            .semantics {
                if (state.doorOpen) {
                    paneTitle = title
                    isTraversalGroup = true
                }
            }
            .drawWithContent {
                if (state.door > .001f) {
                    drawWords(state, layout, over)
                } else if (warming()) {
                    translate((layout.door.left - state.doorX()) * density) {
                        drawUnseen { this@drawWithContent.drawContent() }
                    }
                }
            }
            .clipToBounds(),
    ) {
        Box(Modifier.fillMaxSize().offset { IntOffset(0, -state.doorScroll.dp.roundToPx()) }) {
            Words(
                title,
                type.doorTitle,
                Modifier.at(layout.doorTitle),
                isHeading = true,
                shown = open,
            )
            Words(lines.doorLines[photo], type.doorLine, Modifier.at(layout.doorLine), shown = open)
            val close = {
                onTouch()
                state.closeDoor()
            }
            Box(
                Modifier.at(layout.close)
                    .pressedByKeys(colors.glassInk, enabled = open, press = close)
                    .clearAndSetSemantics {
                        if (!state.doorOpen) return@clearAndSetSemantics
                        contentDescription = lines.close
                        role = Role.Button
                        onClick {
                            close()
                            true
                        }
                    }
                    .drawBehind { icon(GlassIcon.Close, colors.glassInk) },
            )
            for (row in GlassRow.entries) {
                DoorRow(state, row, photo, layout, lines, type, colors, onTouch)
            }
        }
    }
}

@Composable
private fun DoorRow(
    state: RibbedGlassState,
    row: GlassRow,
    photo: Int,
    layout: RibbedGlassLayout,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    onTouch: () -> Unit,
) {
    val on = state.isOn(row, photo)
    val line = lines.row(row, on, photo)
    val laid = remember { Laid() }
    val choose = {
        onTouch()
        state.choose(row)
    }
    val fill = if (on && (row == GlassRow.Save || row == GlassRow.Report)) 1f else 0f
    Row(
        Modifier.at(layout.rows[row.ordinal])
            .pressedByKeys(colors.glassInk, enabled = { state.doorOpen }, press = choose)
            .clearAndSetSemantics {
                if (!state.doorOpen) return@clearAndSetSemantics
                reads(line, laid)
                role = Role.Button
                onClick {
                    choose()
                    true
                }
            }
            .padding(horizontal = layout.rowPad.dp),
        horizontalArrangement = Arrangement.spacedBy(layout.rowGap.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(RowIcon.dp).drawBehind {
                icon(RowIcons[row.ordinal], colors.glassInk, fill)
            },
        )
        BasicText(line, style = type.row, onTextLayout = { laid.result = it })
    }
}

private val GlassWindow.partsWords: Boolean
    get() = part == GlassPart.Door && r > 1f

private fun ContentDrawScope.drawWords(
    state: RibbedGlassState,
    layout: RibbedGlassLayout,
    over: Paint,
) {
    if (state.windows.none { it.partsWords }) {
        drawContent()
        return
    }
    drawContext.canvas.saveLayer(size.toRect(), over)
    drawContent()
    for (window in state.windows) {
        if (!window.partsWords) continue
        val reach = window.r + FadeOutside
        drawRect(
            Brush.radialGradient(
                max(0f, window.r - FadeInside) / reach to Color.Transparent,
                1f to Color.Black,
                center = Offset(window.x - state.doorX(), window.y - layout.door.top) * density,
                radius = reach * density,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
    drawContext.canvas.restore()
}

@Composable
private fun TopBar(
    state: RibbedGlassState,
    layout: RibbedGlassLayout,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    onTouch: () -> Unit,
) {
    fun inReach() = !state.covers(layout, layout.top)
    for (tab in GlassTab.entries) {
        Words(
            if (tab == GlassTab.Home) lines.appTitle else lines.tabs[tab.ordinal],
            type.title,
            Modifier.at(layout.title).graphicsLayer {
                val away = tab.ordinal - state.page
                alpha = smooth(.35f, 1f, 1 - abs(away))
                translationX = away * TitleTravel.dp.toPx()
            },
            softWrap = false,
            isHeading = true,
        ) {
            state.tab == tab && inReach()
        }
    }
    val profile = {
        onTouch()
        state.choose(GlassTab.You)
    }
    Box(
        Modifier.at(layout.me)
            .pressedByKeys(colors.glassInk, enabled = ::inReach, press = profile)
            .clearAndSetSemantics {
                if (!inReach()) return@clearAndSetSemantics
                contentDescription = lines.yourProfile
                role = Role.Button
                onClick {
                    profile()
                    true
                }
            }
            .drawBehind { drawCircle(GlassAvatars[GlassShot.Lake.ordinal], 15.dp.toPx()) },
        contentAlignment = Alignment.Center,
    ) {
        Initials(lines.profileName, 12f, type.initials)
    }
}

@Composable
private fun TabBar(
    state: RibbedGlassState,
    layout: RibbedGlassLayout,
    lines: Lines,
    type: GlassType,
    colors: RibbedGlassColors,
    onTouch: () -> Unit,
) {
    fun inReach() = !state.covers(layout, layout.bar)
    Box(Modifier.at(layout.bar).semantics { if (inReach()) selectableGroup() }) {
        for (tab in GlassTab.entries) {
            val name = lines.tabs[tab.ordinal]
            val laid = remember { Laid() }
            val choose = {
                onTouch()
                state.choose(tab)
            }
            Column(
                Modifier.at(layout.tabs[tab.ordinal], within = layout.bar.topLeft)
                    .pressedByKeys(colors.glassInk, enabled = ::inReach, press = choose)
                    .clearAndSetSemantics {
                        if (!inReach()) return@clearAndSetSemantics
                        reads(name, laid)
                        role = Role.Tab
                        selected = state.tab == tab
                        onClick {
                            choose()
                            true
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(24.dp).drawBehind {
                        val near = 1 - abs(tab.ordinal - state.page)
                        icon(TabIcons[tab.ordinal], colors.glassInk, smooth(.4f, 1f, near))
                    },
                )
                BasicText(
                    name,
                    style = type.tab,
                    softWrap = false,
                    maxLines = 1,
                    onTextLayout = { laid.result = it },
                )
            }
        }
    }
}
