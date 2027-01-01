package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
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
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.KnittedWoolColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.knittedwool_day
import dev.dimvlachos.lab.resources.knittedwool_degrees
import dev.dimvlachos.lab.resources.knittedwool_evening
import dev.dimvlachos.lab.resources.knittedwool_fireplace
import dev.dimvlachos.lab.resources.knittedwool_heating
import dev.dimvlachos.lab.resources.knittedwool_home
import dev.dimvlachos.lab.resources.knittedwool_lamps
import dev.dimvlachos.lab.resources.knittedwool_lower
import dev.dimvlachos.lab.resources.knittedwool_music
import dev.dimvlachos.lab.resources.knittedwool_night
import dev.dimvlachos.lab.resources.knittedwool_percent
import dev.dimvlachos.lab.resources.knittedwool_percent_spoken
import dev.dimvlachos.lab.resources.knittedwool_raise
import dev.dimvlachos.lab.resources.knittedwool_room
import dev.dimvlachos.lab.resources.knittedwool_said_scene
import dev.dimvlachos.lab.resources.knittedwool_scene
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val log = Logger.withTag("KnittedRoom")

private const val Layers = 6
private const val Smallest = 100f
private const val HeaderHeight = 40f
private const val HeaderGap = 12f
private const val LabelSize = 13f
private const val LabelLine = 24f
private const val TallestLabel = 44f
private const val TapePad = 13f
private const val TapeLeastPad = 8f
private const val FadeMs = 500
private val Ease = CubicBezierEasing(.42f, 0f, .58f, 1f)
private val Tape = RoundedCornerShape(2.dp)

// A label's tape is as tall as the prototype's line, following the system's text size.
internal fun knitLabelHeight(density: Density): Float =
    with(density) {
        (LabelSize.sp.toDp().value * LabelLine / LabelSize).coerceIn(LabelLine, TallestLabel)
    }

// What the room is drawn from, once baked; kept by a caller whose room is to outlive a rebuild.
@Stable
internal class KnittedRoomPictures {
    var painter: KnittedRoomPainter? by mutableStateOf(null)
        private set

    private var shownFor: KnitLayout? = null
    private var shownColors: KnittedWoolColors? = null
    private var atlas: KnitAtlas? = null
    private var atlasFor: Triple<Float, Float, Float>? = null
    private var felt: ImageBitmap? = null
    private var feltFor: Triple<KnitLayout, Int, FeltReach>? = null
    private var nap: IntArray? = null

    // A painter made for another size would lie under labels and hit boxes that have moved on.
    fun painterFor(layout: KnitLayout, density: Float): KnittedRoomPainter? = painter?.takeIf {
        shownFor === layout && atlasFor == atlasKey(layout, density)
    }

    suspend fun bake(
        state: KnittedRoomState,
        layout: KnitLayout,
        density: Float,
        colors: KnittedWoolColors,
        reach: FeltReach = FeltReach(),
    ) {
        arrange(state, layout)
        if (shows(layout, density, colors, reach)) return
        val started = TimeSource.Monotonic.markNow()
        val kept = atlas?.takeIf { atlasFor == atlasKey(layout, density) }
        val (atlas, felt) =
            coroutineScope {
                val stitches = async { kept ?: bakeKnitAtlas(layout, density) }
                val ground = async {
                    keptFelt(layout, colors, reach)
                        ?: bakeKnitFelt(layout, colors.felt, feltNap(), reach)
                }
                stitches.await() to ground.await()
            }
        val painter = KnittedRoomPainter.offThread(state, atlas, felt, colors, reach)
        show(layout, atlas, felt, colors, reach, painter)
        if (kept == null) {
            val stitches = 2 * TileStitches * TileStitches
            log.i { "baked $stitches stitches in ${started.elapsedNow().inWholeMilliseconds} ms" }
        }
    }

    // On the caller's thread, for a preview, which has one frame to draw.
    fun bakeNow(
        state: KnittedRoomState,
        layout: KnitLayout,
        density: Float,
        colors: KnittedWoolColors,
        reach: FeltReach = FeltReach(),
    ) {
        arrange(state, layout)
        if (shows(layout, density, colors, reach)) return
        val nap = nap ?: bakeFeltNap().also { nap = it }
        val atlas = bakeKnitAtlasNow(layout, density)
        val felt = bakeKnitFeltNow(layout, colors.felt, nap, reach)
        val painter = KnittedRoomPainter(state, atlas, felt, colors, reach)
        show(layout, atlas, felt, colors, reach, painter)
    }

    fun arrange(state: KnittedRoomState, layout: KnitLayout) {
        if (state.layout !== layout) state.arrange(layout)
    }

    // A painter whose room has since been arranged anew is drawn as it was left.
    fun update(state: KnittedRoomState): Int =
        painter?.takeIf { shownFor === state.layout }?.update() ?: 0

    private fun shows(
        layout: KnitLayout,
        density: Float,
        colors: KnittedWoolColors,
        reach: FeltReach,
    ): Boolean =
        painterFor(layout, density) != null && shownColors === colors && feltFor?.third == reach

    private fun atlasKey(layout: KnitLayout, density: Float) =
        Triple(layout.stitchWidth, layout.stitchHeight, density)

    private fun keptFelt(
        layout: KnitLayout,
        colors: KnittedWoolColors,
        reach: FeltReach,
    ): ImageBitmap? = felt?.takeIf {
        feltFor?.first === layout && feltFor?.second == colors.felt && feltFor?.third == reach
    }

    private suspend fun feltNap(): IntArray =
        nap ?: withContext(Dispatchers.Default) { bakeFeltNap() }.also { nap = it }

    private fun show(
        layout: KnitLayout,
        atlas: KnitAtlas,
        felt: ImageBitmap,
        colors: KnittedWoolColors,
        reach: FeltReach,
        painter: KnittedRoomPainter,
    ) {
        this.atlas = atlas
        atlasFor = atlasKey(layout, atlas.density)
        this.felt = felt
        feltFor = Triple(layout, colors.felt, reach)
        shownFor = layout
        shownColors = colors
        painter.update()
        this.painter = painter
    }
}

@Composable
internal fun KnittedRoom(
    state: KnittedRoomState,
    modifier: Modifier = Modifier,
    pictures: KnittedRoomPictures = remember { KnittedRoomPictures() },
    insets: WindowInsets = WindowInsets(0),
    reducedMotion: Boolean = rememberReducedMotion(),
    onTouch: () -> Unit = {},
) {
    val colors = if (LabTheme.isDark) KnittedWoolColors.Dark else KnittedWoolColors.Light
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val touched by rememberUpdatedState(onTouch)
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    val fonts = remember(medium, bold) { FontFamily(medium, bold) }
    SideEffect { state.reducedMotion = reducedMotion }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancel() }
    DisposableEffect(state) { onDispose { state.cancel() } }

    // The knitted pictures have one way round in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.background(colors.ground).windowInsetsPadding(insets)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = constraints.maxWidth / density.density
                val height = constraints.maxHeight / density.density
                if (width < Smallest || height < Smallest) return@BoxWithConstraints
                val labelHeight = knitLabelHeight(density)
                val layout =
                    remember(state, width, height, labelHeight) {
                        state.layout?.takeIf {
                            it.width == width &&
                                it.height == height &&
                                it.labelHeight == labelHeight
                        } ?: knitLayout(width, height, labelHeight)
                    }
                val versions = remember { List(Layers) { mutableIntStateOf(0) } }
                val reach =
                    FeltReach.past(
                        insets.getLeft(density, LayoutDirection.Ltr) / density.density,
                        insets.getTop(density) / density.density,
                        insets.getRight(density, LayoutDirection.Ltr) / density.density,
                        insets.getBottom(density) / density.density,
                    )
                if (inspection) {
                    remember(layout, density.density, colors, reach) {
                        pictures.also {
                            it.bakeNow(state, layout, density.density, colors, reach)
                        }
                    }
                } else {
                    SideEffect { pictures.arrange(state, layout) }
                    LaunchedEffect(pictures, state, layout, density.density, colors, reach) {
                        pictures.bake(state, layout, density.density, colors, reach)
                    }
                    StepWhileMoving(state, pictures, versions)
                }

                val baked = pictures.painterFor(layout, density.density) != null
                val fade =
                    remember(pictures, layout, density.density) {
                        Animatable(if (baked) 1f else 0f)
                    }
                LaunchedEffect(fade, baked) {
                    if (baked) fade.animateTo(1f, tween(FadeMs, easing = Ease))
                }
                Box(
                    Modifier.fillMaxSize().pointerInput(state) {
                        awaitPointerEventScope {
                            val fingers = mutableSetOf<PointerId>()
                            try {
                                while (true) {
                                    for (change in awaitPointerEvent().changes) {
                                        val id = change.id
                                        val x = change.position.x / this.density
                                        val y = change.position.y / this.density
                                        if (change.changedToDownIgnoreConsumed()) {
                                            if (change.isConsumed) continue
                                            touched()
                                            if (state.press(x, y, id.value)) {
                                                fingers += id
                                                change.consume()
                                            }
                                        } else if (id in fingers) {
                                            if (change.isConsumed) {
                                                state.cancel(id.value)
                                                fingers -= id
                                            } else if (change.changedToUp()) {
                                                state.release(x, y, id.value)
                                                fingers -= id
                                                change.consume()
                                            } else if (change.positionChanged()) {
                                                state.move(x, y, id.value)
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            } finally {
                                fingers.forEach { state.cancel(it.value) }
                            }
                        }
                    },
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                        if (baked) {
                            Wool(pictures, versions)
                            Labels(state, layout, colors, fonts)
                        }
                    }
                    Header(layout, colors, fonts)
                    Controls(state, layout, colors) { touched() }
                    News(state)
                }
            }
        }
    }
}

@Composable
private fun StepWhileMoving(
    state: KnittedRoomState,
    pictures: KnittedRoomPictures,
    versions: List<MutableIntState>,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, pictures, versions, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (state.idle) {
                    snapshotFlow { state.idle }.first { !it }
                    last = 0L
                }
                withFrameNanos { now ->
                    state.step(if (last == 0L) 0f else (now - last) / 1e9f)
                    last = now
                    val dirty = pictures.update(state)
                    versions.forEachIndexed { layer, version ->
                        if (dirty and (1 shl layer) != 0) version.intValue++
                    }
                }
            }
        }
    }
}

// A layer for the felt and one for each card, so a change at rest records one of them.
@Composable
private fun Wool(pictures: KnittedRoomPictures, versions: List<MutableIntState>) {
    versions.forEachIndexed { layer, version ->
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            version.intValue
            val painter = pictures.painter ?: return@Canvas
            drawIntoCanvas {
                if (layer == 0) painter.drawFelt(it) else painter.drawCard(it, layer - 1)
            }
        }
    }
}

@Composable
private fun Header(layout: KnitLayout, colors: KnittedWoolColors, fonts: FontFamily) {
    val title = stringResource(Res.string.knittedwool_room)
    val home = stringResource(Res.string.knittedwool_home)
    Layout(
        content = {
            BasicText(
                title,
                Modifier.semantics { heading() },
                style =
                    TextStyle(
                        color = colors.ink,
                        fontFamily = fonts,
                        fontWeight = FontWeight.Bold,
                        fontSize = 25.sp,
                        letterSpacing = (-.025).em,
                    ),
                softWrap = false,
                maxLines = 1,
                autoSize =
                    TextAutoSize.StepBased(
                        minFontSize = 10.sp,
                        maxFontSize = 25.sp,
                        stepSize = .5.sp,
                    ),
            )
            BasicText(
                home,
                style =
                    TextStyle(
                        color = colors.muted,
                        fontFamily = fonts,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                    ),
                softWrap = false,
                maxLines = 1,
            )
        },
        modifier =
            Modifier.absoluteOffset(layout.headerInset.dp, layout.headerTop.dp)
                .size((layout.width - 2 * layout.headerInset).dp, HeaderHeight.dp),
    ) { measurables, constraints ->
        val name = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val line = measurables[1].measure(Constraints())
        val fits =
            name.width + HeaderGap.dp.roundToPx() + line.width <= constraints.maxWidth &&
                line.height <= constraints.maxHeight
        layout(constraints.maxWidth, constraints.maxHeight) {
            val top = (constraints.maxHeight - name.height) / 2
            name.place(0, top)
            if (fits) {
                line.place(
                    constraints.maxWidth - line.width,
                    top + name[FirstBaseline] - line[FirstBaseline],
                )
            }
        }
    }
}

private fun KnitLabel.text(): StringResource =
    when (this) {
        KnitLabel.Heating -> Res.string.knittedwool_heating
        KnitLabel.Lamps -> Res.string.knittedwool_lamps
        KnitLabel.Percent -> Res.string.knittedwool_percent
        KnitLabel.Music -> Res.string.knittedwool_music
        KnitLabel.Fireplace -> Res.string.knittedwool_fireplace
        KnitLabel.Day -> Res.string.knittedwool_day
        KnitLabel.Evening -> Res.string.knittedwool_evening
        KnitLabel.Night -> Res.string.knittedwool_night
    }

@Composable
private fun Labels(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    fonts: FontFamily,
) {
    val style =
        TextStyle(
            color = colors.tapeInk,
            fontFamily = fonts,
            fontWeight = FontWeight.Bold,
            fontSize = LabelSize.sp,
            fontFeatureSettings = "tnum",
        )
    KnitLabel.entries.forEach { label ->
        if (label == KnitLabel.Percent) {
            Percent(state, layout, colors, style)
        } else {
            val text = stringResource(label.text())
            WovenLabel(state, layout, label, text, colors, style) { Words(text, it) }
        }
    }
}

@Composable
private fun Percent(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    style: TextStyle,
) {
    WovenLabel(
        state,
        layout,
        KnitLabel.Percent,
        stringResource(Res.string.knittedwool_percent, 100),
        colors,
        style,
    ) {
        PercentWords(state, it)
    }
}

// On its own, so that a drag of the slider composes and measures these words and nothing else.
@Composable
private fun PercentWords(state: KnittedRoomState, style: TextStyle) {
    Words(stringResource(Res.string.knittedwool_percent, state.percent), style)
}

@Composable
private fun Words(text: String, style: TextStyle) {
    BasicText(
        text,
        Modifier.semantics { hideFromAccessibility() },
        style = style,
        softWrap = false,
        maxLines = 1,
    )
}

private class TapeFit(val width: Float, val fontSize: TextUnit)

// Scene names and other long words shrink rather than lie over their neighbour.
private fun fitTape(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    most: Float,
    height: Float,
    density: Density,
): TapeFit =
    with(density) {
        fun measure(size: TextUnit) =
            measurer.measure(text, style.copy(fontSize = size), softWrap = false, maxLines = 1).size
        var size = style.fontSize.toDp()
        var taken = measure(style.fontSize)
        val width = min(taken.width.toDp().value + 2 * TapePad, most)
        val room = max(1f, width - 2 * TapeLeastPad)
        var fontSize = style.fontSize
        var tries = 0
        while (
            (taken.width.toDp().value > room || taken.height.toDp().value > height) && tries < 4
        ) {
            size *= min(room / taken.width.toDp().value, height / taken.height.toDp().value) * .99f
            fontSize = size.toSp()
            taken = measure(fontSize)
            tries++
        }
        TapeFit(width, fontSize)
    }

internal fun knitLabelTag(label: KnitLabel): String = "knit-label-${label.name}"

@Composable
private fun WovenLabel(
    state: KnittedRoomState,
    layout: KnitLayout,
    label: KnitLabel,
    widest: String,
    colors: KnittedWoolColors,
    style: TextStyle,
    words: @Composable (TextStyle) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val place = layout.label(label)
    val height = layout.labelHeight
    val fit =
        remember(measurer, widest, style, place, height, density) {
            fitTape(measurer, widest, style, place.maxWidth, height, density)
        }
    val left = place.left(fit.width)
    val give = remember { FloatArray(3) }
    Box(
        Modifier.absoluteOffset(left.dp, place.top.dp)
            .size(fit.width.dp, height.dp)
            .graphicsLayer {
                state.frame
                val cloth = state.cloth ?: return@graphicsLayer
                val y = place.top + height / 2
                cloth.at(left + fit.width / 2, y, give)
                translationX = give[0].dp.toPx()
                translationY = give[1].dp.toPx()
                val sunk = 1 + min(0f, give[2]) * .006f
                scaleX = sunk
                scaleY = sunk
                cloth.at(left + fit.width, y, give)
                val far = give[1]
                cloth.at(left, y, give)
                rotationZ = (far - give[1]) / fit.width * .8f * (180 / PI.toFloat())
            }
            .dropShadow(
                Tape,
                Shadow(1.5.dp, colors.tapeShadow, offset = DpOffset(0.dp, 1.dp), alpha = .42f),
            )
            .dropShadow(
                Tape,
                Shadow(5.dp, colors.tapeShadow, offset = DpOffset(0.dp, 2.5.dp), alpha = .22f),
            )
            .clip(Tape)
            .woven(colors)
            .testTag(knitLabelTag(label)),
        contentAlignment = Alignment.Center,
    ) {
        words(style.copy(fontSize = fit.fontSize))
    }
}

private fun Modifier.woven(colors: KnittedWoolColors): Modifier = drawWithCache {
    val width = size.width / density
    val height = size.height / density
    val random = Random((width * 31).toInt())
    val weft = FloatArray(height.toInt() + 1) { (if (it and 1 == 1) .07f else .02f) }
    for (i in weft.indices) weft[i] += random.nextFloat() * .02f
    val warp = FloatArray((width / 1.5f).toInt() + 1) { .012f + random.nextFloat() * .03f }
    val sheen =
        Brush.linearGradient(
            0f to colors.tapeSheen,
            .45f to Color.White.copy(alpha = 0f),
            1f to Color.Black.copy(alpha = .07f),
            start = Offset.Zero,
            end = Offset(width, height),
        )
    val ends =
        listOf(0f to 7f, width to width - 7f).map { (from, to) ->
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = .2f),
                .25f to Color.White.copy(alpha = .1f),
                .8f to Color.Black.copy(alpha = .02f),
                1f to Color.Black.copy(alpha = .1f),
                startX = from,
                endX = to,
            )
        }
    onDrawBehind {
        scale(density, density, pivot = Offset.Zero) {
            drawRect(colors.tape, size = Size(width, height))
            weft.forEachIndexed { y, alpha ->
                drawRect(
                    colors.tapeWeft.copy(alpha = alpha),
                    Offset(0f, y.toFloat()),
                    Size(width, .5f),
                )
            }
            warp.forEachIndexed { i, alpha ->
                drawRect(
                    Color.Black.copy(alpha = alpha),
                    Offset(i * 1.5f, 0f),
                    Size(.5f, height),
                )
            }
            drawRect(sheen, size = Size(width, height))
            drawRect(colors.tapeEdge, size = Size(width, .8f))
            drawRect(colors.tapeEdge, Offset(0f, height - .8f), Size(width, .8f))
            drawRect(ends[0], size = Size(7f, height))
            drawRect(ends[1], Offset(width - 7f, 0f), Size(7f, height))
            stitches(4f, height, colors.tapeThread)
            stitches(width - 4f, height, colors.tapeThread)
        }
    }
}

private fun DrawScope.stitches(x: Float, height: Float, thread: Color) {
    var y = 4f
    while (y < height - 3) {
        drawLine(
            Color.Black.copy(alpha = .3f),
            Offset(x, y + .5f),
            Offset(x, y + 3.2f),
            1.3f,
            StrokeCap.Round,
        )
        drawLine(thread, Offset(x, y), Offset(x, y + 2.7f), 1f, StrokeCap.Round)
        y += 5
    }
}

@Composable
private fun Controls(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    onTouch: () -> Unit,
) {
    Heating(state, layout, colors, onTouch)
    Lamps(state, layout, colors, onTouch)
    Switches(state, layout, colors, onTouch)
    Scenes(state, layout, colors, onTouch)
}

@Composable
private fun Heating(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    onTouch: () -> Unit,
) {
    val now = state.degrees
    val degrees = stringResource(Res.string.knittedwool_degrees, now)
    val lowerName = stringResource(Res.string.knittedwool_lower)
    val raiseName = stringResource(Res.string.knittedwool_raise)
    fun lower() {
        onTouch()
        state.lower()
    }
    fun raise() {
        onTouch()
        state.raise()
    }
    Node(layout.target(KnitTarget.Lower), colors.focus, press = ::lower) {
        role = Role.Button
        contentDescription = lowerName
        stateDescription = degrees
        if (now <= LowestDegrees) disabled()
        onClick {
            lower()
            true
        }
    }
    Node(layout.target(KnitTarget.Raise), colors.focus, press = ::raise) {
        role = Role.Button
        contentDescription = raiseName
        stateDescription = degrees
        if (now >= HighestDegrees) disabled()
        onClick {
            raise()
            true
        }
    }
}

@Composable
private fun Lamps(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    onTouch: () -> Unit,
) {
    val percent = state.percent
    val name = stringResource(Res.string.knittedwool_lamps)
    val spoken = stringResource(Res.string.knittedwool_percent_spoken, percent)
    fun set(value: Float) {
        onTouch()
        state.setLamps(value)
    }
    Node(
        layout.target(KnitTarget.Lamps),
        colors.focus,
        steer = { key ->
            val by =
                when (key) {
                    Key.DirectionRight,
                    Key.DirectionUp -> .05f
                    Key.DirectionLeft,
                    Key.DirectionDown -> -.05f
                    Key.PageUp -> .2f
                    Key.PageDown -> -.2f
                    Key.MoveHome -> -1f
                    Key.MoveEnd -> 1f
                    else -> null
                }
            if (by != null) set(((state.percent / 100f + by) * 20).roundToInt() / 20f)
            by != null
        },
    ) {
        contentDescription = name
        stateDescription = spoken
        progressBarRangeInfo = ProgressBarRangeInfo(percent.toFloat(), 0f..100f)
        setProgress {
            set(it / 100f)
            true
        }
    }
}

@Composable
private fun Switches(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    onTouch: () -> Unit,
) {
    for (target in listOf(KnitTarget.Music, KnitTarget.Fireplace)) {
        val music = target == KnitTarget.Music
        val on = if (music) state.music else state.fireplace
        val name =
            stringResource(
                if (music) Res.string.knittedwool_music else Res.string.knittedwool_fireplace,
            )
        fun flip() {
            onTouch()
            state.flip(target)
        }
        Node(layout.target(target), colors.focus, press = ::flip) {
            role = Role.Switch
            contentDescription = name
            toggleableState = ToggleableState(on)
            onClick {
                flip()
                true
            }
        }
    }
}

private fun KnitScene.text(): StringResource =
    when (this) {
        KnitScene.Day -> Res.string.knittedwool_day
        KnitScene.Evening -> Res.string.knittedwool_evening
        KnitScene.Night -> Res.string.knittedwool_night
    }

private fun KnitScene.target(): KnitTarget =
    when (this) {
        KnitScene.Day -> KnitTarget.Day
        KnitScene.Evening -> KnitTarget.Evening
        KnitScene.Night -> KnitTarget.Night
    }

@Composable
private fun Scenes(
    state: KnittedRoomState,
    layout: KnitLayout,
    colors: KnittedWoolColors,
    onTouch: () -> Unit,
) {
    val chosen = state.scene
    val requesters = remember { List(KnitScene.entries.size) { FocusRequester() } }
    val rects = KnitScene.entries.map { layout.target(it.target()) }
    val left = rects.minOf { it.left }
    val top = rects.minOf { it.top }
    val group =
        KnitRect(left, top, rects.maxOf { it.right } - left, rects.maxOf { it.bottom } - top)
    val groupName = stringResource(Res.string.knittedwool_scene)
    Box(
        Modifier.absoluteOffset(group.left.dp, group.top.dp)
            .size(group.width.dp, group.height.dp)
            .semantics {
                selectableGroup()
                isTraversalGroup = true
                contentDescription = groupName
            },
    ) {
        KnitScene.entries.forEach { scene ->
            val name = stringResource(scene.text())
            fun choose(to: KnitScene) {
                onTouch()
                state.choose(to)
            }
            Node(
                rects[scene.ordinal],
                colors.focus,
                within = group,
                modifier =
                    Modifier.focusRequester(requesters[scene.ordinal]).focusProperties {
                        canFocus = state.scene == scene
                    },
                press = { choose(scene) },
                steer = { key ->
                    val by =
                        when (key) {
                            Key.DirectionRight,
                            Key.DirectionDown -> 1
                            Key.DirectionLeft,
                            Key.DirectionUp -> -1
                            else -> 0
                        }
                    if (by != 0) {
                        val next = (scene.ordinal + by).mod(KnitScene.entries.size)
                        choose(KnitScene.entries[next])
                        requesters[next].requestFocus()
                    }
                    by != 0
                },
            ) {
                role = Role.RadioButton
                contentDescription = name
                selected = chosen == scene
                onClick {
                    choose(scene)
                    true
                }
            }
        }
    }
}

// Enter and space press a focused node and other keys steer it. Not clickable, which would take the
// pointer from the stage.
@Composable
private fun Node(
    rect: KnitRect,
    ring: Color,
    modifier: Modifier = Modifier,
    within: KnitRect? = null,
    press: (() -> Unit)? = null,
    steer: (Key) -> Boolean = { false },
    semantics: SemanticsPropertyReceiver.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val keys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    Box(
        Modifier.absoluteOffset(
                (rect.left - (within?.left ?: 0f)).dp,
                (rect.top - (within?.top ?: 0f)).dp,
            )
            .size(rect.width.dp, rect.height.dp)
            .drawBehind {
                if (focused && keys) {
                    val out = 1.25.dp.toPx()
                    drawRoundRect(
                        ring,
                        Offset(-out, -out),
                        Size(size.width + 2 * out, size.height + 2 * out),
                        CornerRadius(18.dp.toPx() + out),
                        style = Stroke(2.5.dp.toPx()),
                    )
                }
            }
            .then(modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) held = false
            }
            .onKeyEvent {
                val pressing =
                    it.key == Key.Enter || it.key == Key.NumPadEnter || it.key == Key.Spacebar
                if (press != null && pressing) {
                    // On the way up, as the platform's buttons do.
                    if (it.type == KeyEventType.KeyDown) {
                        held = true
                    } else if (it.type == KeyEventType.KeyUp && held) {
                        held = false
                        press()
                    }
                    true
                } else {
                    it.type == KeyEventType.KeyDown && steer(it.key)
                }
            }
            .focusable()
            .semantics(properties = semantics),
    )
}

@Composable
private fun News(state: KnittedRoomState) {
    val news = state.news
    val said =
        if (news == null) {
            ""
        } else {
            stringResource(
                Res.string.knittedwool_said_scene,
                stringResource(news.scene.text()),
                news.degrees,
                news.percent,
            )
        }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            text = AnnotatedString(said)
        },
    )
}
