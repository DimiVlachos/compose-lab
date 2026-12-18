package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.ShipBottleColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.core.presentation.ui.paintShipHero
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal val ShipBottleSounds =
    setOf(Sound.ShipFold, Sound.ShipTink, Sound.ShipCreak, Sound.ShipCork, Sound.ShipPop)

internal class ShipBottleText(
    val library: String,
    val app: String,
    val save: String,
    val saving: String,
    val offline: String,
    val savingAction: String,
    val savedAction: String,
    val kicker: String,
    val title: String,
    val dek: String,
    val byline: String,
    val offlineCopy: String,
    val heroDescription: String,
    val caption: String,
    val paragraphs: List<String>,
    val quote: String,
    val hintTitle: String,
    val hintBody: String,
    val shelf: String,
    val savedOne: String,
    val savedTwo: String,
    val bottle: String,
    val tag: String,
    val runningHead: String,
    val pull: String,
    val saltTitle: String,
    val saltTime: String,
    val capeTitle: String,
    val capeTime: String,
    val bottled: String,
    val saved: String,
    val removed: String,
    val cancelled: String,
)

// Where the screen's controls are, in the component's dp, for a scripted fingertip.
@Stable
internal class ShipPlaces {
    var pill by mutableStateOf(Offset.Zero)
        internal set

    var tag by mutableStateOf(Offset.Zero)
        internal set

    var bottle by mutableStateOf(Offset.Zero)
        internal set
}

// A long read in the Longleaf reading app, with Save offline in its top bar and an Offline shelf
// of glass bottles along its foot; saving folds the article into a ship that slides into a bottle.
@Composable
internal fun ShipBottleReader(
    state: ShipBottleState,
    text: ShipBottleText,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    places: ShipPlaces = remember { ShipPlaces() },
    sounds: SoundPlayer = SilentSoundPlayer,
    onTouch: () -> Unit = {},
) {
    val density = LocalDensity.current
    val dark = LabTheme.isDark
    val colors = if (dark) ShipBottleColors.Dark else ShipBottleColors.Light
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val measurer = rememberTextMeasurer()
    val geometry = remember { ShipBottleGeometry() }
    val painter = remember { ShipBottlePainter() }
    val scroll = rememberScrollState()
    SideEffect {
        state.reducedMotion = reducedMotion
        state.readScroll = { scroll.value.toFloat() }
    }
    LaunchedEffect(state, sounds) {
        val listener: (ShipEvent) -> Unit = { event ->
            sounds.play(
                when (event) {
                    ShipEvent.Fold -> Sound.ShipFold
                    ShipEvent.Tink -> Sound.ShipTink
                    ShipEvent.Creak -> Sound.ShipCreak
                    ShipEvent.Cork -> Sound.ShipCork
                    ShipEvent.Pop -> Sound.ShipPop
                },
            )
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
                if (!state.moving) {
                    val seen = state.frame to state.version
                    snapshotFlow { state.frame to state.version }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the ship.
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    state.step(dt)
                }
                state.scrollTarget()?.let { scroll.dispatchRawDelta(it - scroll.value) }
            }
        }
    }

    var stage by remember { mutableStateOf(IntSize.Zero) }
    var readerTop by remember { mutableStateOf(0f) }
    var readerSize by remember { mutableStateOf(IntSize.Zero) }
    val w = stage.width / density.density
    val h = stage.height / density.density
    val readerH = readerSize.height / density.density
    val wide = isWideStage(w.dp, h.dp)
    val stamp =
        remember(w, h, readerTop, readerH, wide) {
            if (wide) geometry.layoutWide(w, h, readerTop)
            else geometry.layout(w, h, readerTop, readerH, h - PlankFromFoot)
            geometry.stamp
        }
    val laidOut = stamp > 0 && geometry.width > 0f

    val pageLayer = rememberGraphicsLayer()
    var capture by remember { mutableStateOf<PageCapture?>(null) }
    var pages by remember { mutableStateOf<List<ImageBitmap>?>(null) }
    LaunchedEffect(readerSize, dark, density, text, colors) {
        if (readerSize.width <= 0 || readerSize.height <= 0) return@LaunchedEffect
        val scale = min(1f, MaxCacheDensity / density.density)
        val shot =
            PageCapture(
                scale,
                IntSize(
                    max(1, (readerSize.width * scale).roundToInt()),
                    max(1, (readerSize.height * scale).roundToInt()),
                ),
            )
        capture = shot
        val first =
            try {
                withFrameNanos {}
                withFrameNanos {}
                pageLayer.toImageBitmap()
            } finally {
                if (capture === shot) capture = null
            }
        val layouts =
            listOf(1, 2).map { layOutLaterPage(it, measurer, text, colors, readerSize, density) }
        val later =
            withContext(Dispatchers.Default) {
                layouts.map { paintLaterPage(it, colors, readerSize, shot, density) }
            }
        pages = listOf(first) + later
    }
    val labels =
        remember(measurer, text, geometry.k, density.fontScale, stamp, wide) {
            shelfLabels(measurer, text, geometry.k, Density(1f, density.fontScale), wide)
        }

    val root = remember { RootHolder() }
    Box(
        modifier
            .onSizeChanged { stage = it }
            .onGloballyPositioned { root.coords = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onTouch()
                }
            },
    ) {
        val readerPane: @Composable (Modifier) -> Unit = { paneModifier ->
            Box(paneModifier.onGloballyPositioned { readerSize = it.size }) {
                state.version
                val atRest = state.phase == ShipPhase.Article || state.saved
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            state.frame
                            val t = state.t
                            val s = geometry.readerScale(t)
                            scaleX = s
                            scaleY = s
                            alpha = geometry.readerAlpha(t)
                            val corner = geometry.readerCorner(t)
                            shape = RoundedCornerShape((16f * corner).dp)
                            clip = corner > 0f
                            shadowElevation = (16f * geometry.cardShadow(t)).dp.toPx()
                        }
                        .background(colors.paper)
                        .then(if (atRest) Modifier else Modifier.clearAndSetSemantics {}),
                ) {
                    Article(
                        state,
                        geometry,
                        text,
                        colors,
                        Modifier.verticalScroll(scroll, enabled = atRest).drawWithContent {
                            val shot = capture
                            if (shot != null) {
                                pageLayer.record(shot.size) {
                                    drawRect(colors.paper, size = shot.size.toSize())
                                    scale(shot.scale, shot.scale, Offset.Zero) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            }
                            drawContent()
                        },
                        hideChip = { capture != null },
                    )
                }
                Hint(
                    state,
                    text,
                    colors,
                    Modifier.fillMaxWidth().offset {
                        IntOffset(0, (readerSize.height * .34f).roundToInt())
                    },
                )
            }
        }
        Column(Modifier.fillMaxSize().background(colors.background)) {
            TopBar(state, geometry, text, colors, reducedMotion, places, root, density.density)
            val below =
                Modifier.fillMaxWidth().weight(1f).onGloballyPositioned {
                    readerTop = it.positionInParent().y / density.density
                }
            if (wide) {
                Row(below) {
                    readerPane(Modifier.weight(1f).fillMaxHeight())
                    ShelfColumn(state, text, colors, geometry)
                }
            } else {
                Column(below) {
                    readerPane(Modifier.fillMaxWidth().weight(1f))
                    Shelf(state, text, colors)
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            state.frame
            if (!laidOut) return@Canvas
            painter.prepare(geometry, colors, min(density.density, MaxCacheDensity))
            pages?.let { painter.setPages(it, geometry, colors, dark) }
            scale(density.density, density.density, Offset.Zero) {
                with(painter) { drawScene(state, geometry, colors, labels) }
            }
        }
        if (laidOut) Controls(state, geometry, text, places, h)
        LiveRegion(state, text)
    }
}

@Composable
private fun TopBar(
    state: ShipBottleState,
    geometry: ShipBottleGeometry,
    text: ShipBottleText,
    colors: ShipBottleColors,
    reducedMotion: Boolean,
    places: ShipPlaces,
    root: RootHolder,
    scale: Float,
) {
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(colors.background)
            .drawBehind {
                drawRect(
                    colors.line,
                    Offset(0f, size.height - 1.dp.toPx()),
                    Size(size.width, 1.dp.toPx()),
                )
            }
            .padding(start = 12.dp, end = 10.dp, top = 4.dp, bottom = 5.dp),
    ) {
        BasicText(
            text.library,
            Modifier.align(Alignment.CenterStart).padding(horizontal = 4.dp),
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
            color = { colors.accent },
            maxLines = 1,
        )
        BasicText(
            text.app,
            Modifier.align(Alignment.Center).semantics { heading() },
            style =
                TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = .01.em,
                ),
            color = { colors.ink },
            maxLines = 1,
        )
        SavePill(
            state,
            geometry,
            text,
            colors,
            reducedMotion,
            onTap = { state.tapPill() },
            Modifier.align(Alignment.CenterEnd)
                .onGloballyPositioned {
                    val r = root.coords ?: return@onGloballyPositioned
                    if (!r.isAttached || !it.isAttached) return@onGloballyPositioned
                    val p = r.localPositionOf(it, Offset.Zero)
                    places.pill =
                        Offset(p.x + it.size.width / 2f, p.y + it.size.height / 2f) / scale
                }
                .semantics { testTag = "save" },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Article(
    state: ShipBottleState,
    geometry: ShipBottleGeometry,
    text: ShipBottleText,
    colors: ShipBottleColors,
    modifier: Modifier,
    hideChip: () -> Boolean,
) {
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
    ) {
        BasicText(text.kicker.uppercase(), style = kickerStyle(colors))
        BasicText(
            text.title,
            Modifier.padding(top = 6.dp, bottom = 6.dp).semantics { heading() },
            style =
                TextStyle(
                    fontSize = 26.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = (-.01).em,
                    color = colors.ink,
                ),
        )
        BasicText(
            text.dek,
            Modifier.padding(bottom = 8.dp),
            style =
                TextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.7.sp,
                    fontStyle = FontStyle.Italic,
                    fontFamily = FontFamily.Serif,
                    color = colors.muted,
                ),
        )
        state.version
        FlowRow(
            Modifier.padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(text.byline, style = bylineStyle(colors.muted))
            BasicText(
                text.offlineCopy,
                Modifier.graphicsLayer {
                        state.frame
                        alpha = if (hideChip()) 0f else geometry.chipAlpha(state.t)
                    }
                    .background(colors.accent.copy(alpha = .16f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 1.dp)
                    .then(if (state.saved) Modifier else Modifier.clearAndSetSemantics {}),
                style = bylineStyle(colors.accent).copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Canvas(
            Modifier.fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(6.dp))
                .semantics { contentDescription = text.heroDescription },
        ) {
            scale(density, density, Offset.Zero) {
                paintShipHero(colors, size.width / density, size.height / density)
            }
        }
        BasicText(
            text.caption,
            Modifier.padding(top = 4.dp, bottom = 12.dp),
            style = TextStyle(fontSize = 11.5.sp, lineHeight = 15.5.sp, color = colors.muted),
        )
        text.paragraphs.forEachIndexed { i, p ->
            BasicText(p, Modifier.padding(bottom = 12.dp), style = bodyStyle(colors))
            if (i == 2) Quote(text.quote, colors)
        }
    }
}

@Composable
private fun Quote(quote: String, colors: ShipBottleColors) {
    BasicText(
        quote,
        Modifier.padding(top = 4.dp, bottom = 14.dp)
            .drawBehind { drawRect(colors.accent, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 12.dp),
        style = quoteStyle(colors),
    )
}

@Composable
private fun Hint(
    state: ShipBottleState,
    text: ShipBottleText,
    colors: ShipBottleColors,
    modifier: Modifier,
) {
    state.version
    Column(
        modifier
            .graphicsLayer {
                state.frame
                alpha = state.hintAlpha
            }
            .then(if (state.hintShown) Modifier else Modifier.clearAndSetSemantics {}),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text.hintTitle,
            Modifier.padding(bottom = 2.dp),
            style =
                TextStyle(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                ),
        )
        BasicText(
            text.hintBody,
            style =
                TextStyle(
                    fontSize = 14.sp,
                    lineHeight = 19.6.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                ),
        )
    }
}

@Composable
private fun Shelf(state: ShipBottleState, text: ShipBottleText, colors: ShipBottleColors) {
    state.version
    val foot = lerp(colors.background, colors.shelfWood, .12f)
    Box(
        Modifier.fillMaxWidth()
            .height(ShelfHeight.dp)
            .background(Brush.verticalGradient(listOf(colors.background, foot)))
            .drawBehind {
                drawRect(colors.line, size = Size(size.width, 1.dp.toPx()))
                drawPlank(colors, size.height - (PlankFromFoot).dp.toPx())
            }
            .padding(start = 16.dp, end = 16.dp, top = 9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ShelfName(text, colors)
            ShelfCount(if (state.bottled) text.savedTwo else text.savedOne, colors)
        }
    }
}

// The wide stage's shelf: a column down the right, its name over its count, and a plank under
// each bottle where the geometry stood it.
@Composable
private fun ShelfColumn(
    state: ShipBottleState,
    text: ShipBottleText,
    colors: ShipBottleColors,
    g: ShipBottleGeometry,
) {
    state.version
    val foot = lerp(colors.background, colors.shelfWood, .12f)
    Column(
        Modifier.width(g.shelfWidth.dp)
            .fillMaxHeight()
            .background(Brush.verticalGradient(listOf(colors.background, foot)))
            .drawBehind {
                drawRect(colors.line, size = Size(1.dp.toPx(), size.height))
                drawPlank(colors, (g.plank1 - g.readerTop).dp.toPx())
                drawPlank(colors, (g.plankTop - g.readerTop).dp.toPx())
            }
            .padding(start = 14.dp, end = 12.dp, top = 9.dp),
    ) {
        ShelfName(text, colors)
        ShelfCount(if (state.bottled) text.savedTwo else text.savedOne, colors)
    }
}

@Composable
private fun ShelfName(text: ShipBottleText, colors: ShipBottleColors) {
    BasicText(
        text.shelf.uppercase(),
        style =
            TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = .1.em,
                color = colors.shelfInk,
            ),
        maxLines = 1,
    )
}

@Composable
private fun ShelfCount(count: String, colors: ShipBottleColors) {
    BasicText(
        count,
        style =
            TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = .04.em,
                color = colors.shelfInk,
            ),
        maxLines = 1,
    )
}

private fun DrawScope.drawPlank(colors: ShipBottleColors, top: Float) {
    val plank = 14.dp.toPx()
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = .25f), Color.Transparent),
            top + plank,
            top + plank + 6.dp.toPx(),
        ),
        Offset(0f, top + plank),
        Size(size.width, 6.dp.toPx()),
    )
    drawRect(
        Brush.verticalGradient(
            0f to colors.plankLit,
            .55f to colors.plank,
            1f to colors.plankDeep,
            startY = top,
            endY = top + plank,
        ),
        Offset(0f, top),
        Size(size.width, plank),
    )
    drawRect(
        Brush.horizontalGradient(
            0f to colors.plankSheen.copy(alpha = .35f),
            .4f to colors.plankSheen.copy(alpha = .15f),
            1f to colors.plankSheen.copy(alpha = .3f),
        ),
        Offset(0f, top),
        Size(size.width, 3.dp.toPx()),
    )
}

// The bottle and the tag, as real buttons over the drawing. The tag's touch area keeps clear of
// the foot of the screen, where a drag that starts would be the system's.
@Composable
private fun Controls(
    state: ShipBottleState,
    g: ShipBottleGeometry,
    text: ShipBottleText,
    places: ShipPlaces,
    height: Float,
) {
    state.version
    val b = g.dims
    SideEffect {
        places.bottle = Offset(g.b2 + 14f * g.k + (b.len - 10f * g.k) / 2f, g.ay)
        places.tag = Offset(g.tag.x, g.tag.y + 6f)
    }
    Box(
        Modifier.offset((g.b2 + 14f * g.k).dp, (g.ay - b.body - 4f).dp)
            .size((b.len - 10f * g.k).dp, (b.body * 2f + 8f).dp)
            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                state.tapBottle()
            }
            .semantics { contentDescription = text.bottle }
            .semantics { testTag = "bottle" },
    )
    if (state.tagShown) {
        val top = g.tag.y - 26f
        val bottom = min(g.tag.y + 34f, height - TagClearOfFoot)
        Box(
            Modifier.offset((g.tag.x - 30f).dp, top.dp)
                .size(56.dp, (bottom - top).coerceAtLeast(1f).dp)
                .keepSystemGesturesOff()
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val id = down.id.value
                        val k = density
                        if (!state.pressDown(down.position.x / k, down.position.y / k, id))
                            return@awaitEachGesture
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                state.pressCancel()
                                return@awaitEachGesture
                            }
                            if (!change.pressed) {
                                change.consume()
                                state.pressUp()
                                return@awaitEachGesture
                            }
                            change.consume()
                            state.pressMove(change.position.x / k, change.position.y / k)
                        }
                    }
                }
                .semantics {
                    role = Role.Button
                    contentDescription = text.tag
                    onClick {
                        state.pull()
                        true
                    }
                }
                .semantics { testTag = "tag" },
        )
    }
}

@Composable
private fun LiveRegion(state: ShipBottleState, text: ShipBottleText) {
    val words =
        when (state.said) {
            ShipSay.Idle -> ""
            ShipSay.Bottled -> text.bottled
            ShipSay.Saved -> text.saved
            ShipSay.Removed -> text.removed
            ShipSay.Cancelled -> text.cancelled
        }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (words.isNotEmpty()) contentDescription = words
        },
    )
}

private fun kickerStyle(colors: ShipBottleColors) =
    TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = .12.em,
        color = colors.accent,
    )

private fun bylineStyle(color: Color) =
    TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 17.5.sp,
        fontWeight = FontWeight.Medium,
        color = color,
    )

private fun bodyStyle(colors: ShipBottleColors) =
    TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontFamily = FontFamily.Serif,
        color = colors.ink,
    )

private fun quoteStyle(colors: ShipBottleColors) =
    TextStyle(
        fontSize = 19.sp,
        lineHeight = 25.65.sp,
        fontStyle = FontStyle.Italic,
        fontFamily = FontFamily.Serif,
        color = colors.ink,
    )

private class PageCapture(val scale: Float, val size: IntSize)

private class LaterPage(
    val head: TextLayoutResult,
    val number: TextLayoutResult,
    val body: List<TextLayoutResult>,
    val quote: TextLayoutResult?,
)

private fun layOutLaterPage(
    page: Int,
    measurer: TextMeasurer,
    text: ShipBottleText,
    colors: ShipBottleColors,
    reader: IntSize,
    density: Density,
): LaterPage {
    val inner = reader.width - 2 * with(density) { 20.dp.toPx() }
    val constraints = Constraints(maxWidth = inner.roundToInt().coerceAtLeast(1))
    val paragraphs = if (page == 1) text.paragraphs.subList(1, 3) else text.paragraphs.subList(3, 6)
    return LaterPage(
        head =
            measurer.measure(text.runningHead.uppercase(), kickerStyle(colors), density = density),
        number = measurer.measure((page + 1).toString(), kickerStyle(colors), density = density),
        body =
            paragraphs.map {
                measurer.measure(
                    it,
                    bodyStyle(colors),
                    constraints = constraints,
                    density = density,
                )
            },
        quote =
            if (page != 1) null
            else
                measurer.measure(
                    text.quote,
                    quoteStyle(colors),
                    constraints =
                        Constraints(
                            maxWidth =
                                (inner - with(density) { 12.dp.toPx() })
                                    .roundToInt()
                                    .coerceAtLeast(1),
                        ),
                    density = density,
                ),
    )
}

// Pages 2 and 3 of the article at the reader's own size, with a running head and page number.
private fun paintLaterPage(
    laid: LaterPage,
    colors: ShipBottleColors,
    reader: IntSize,
    shot: PageCapture,
    density: Density,
): ImageBitmap {
    val image = ImageBitmap(shot.size.width, shot.size.height)
    CanvasDrawScope().draw(
        density,
        LayoutDirection.Ltr,
        GraphicsCanvas(image),
        shot.size.toSize(),
    ) {
        drawRect(colors.paper)
        scale(shot.scale, shot.scale, Offset.Zero) {
            val x = 20.dp.toPx()
            val width = reader.width - 2 * x
            drawText(laid.head, topLeft = Offset(x, 30.dp.toPx() - laid.head.firstBaseline))
            drawText(
                laid.number,
                topLeft =
                    Offset(
                        x + width - laid.number.size.width,
                        30.dp.toPx() - laid.number.firstBaseline,
                    ),
            )
            drawRect(
                colors.ink.copy(alpha = .12f),
                Offset(x, 40.dp.toPx()),
                Size(width, 1.dp.toPx()),
            )
            var y = 54.dp.toPx()
            for (layout in laid.body) {
                drawText(layout, topLeft = Offset(x, y))
                y += layout.size.height + 5.dp.toPx()
            }
            val quote = laid.quote
            if (quote != null) {
                drawRect(
                    colors.accent,
                    Offset(x, y + 2.dp.toPx()),
                    Size(3.dp.toPx(), 25.65f * 2.2f * density.fontScale * density.density),
                )
                drawText(quote, topLeft = Offset(x + 12.dp.toPx(), y))
            }
        }
    }
    return image
}

private fun shelfLabels(
    measurer: TextMeasurer,
    text: ShipBottleText,
    k: Float,
    density: Density,
    wide: Boolean,
): ShipBottleLabels {
    val title =
        TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
    val time = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val pull = TextStyle(fontSize = (5.6f * k).sp, fontWeight = FontWeight.Bold)
    fun m(s: String, style: TextStyle) =
        measurer.measure(s, style, maxLines = 1, softWrap = false, density = density)
    return ShipBottleLabels(
        saltTitle = m(text.saltTitle, title),
        saltTime = m(if (wide) text.saltTime else "  ·  " + text.saltTime, time),
        capeTitle = m(text.capeTitle, title),
        capeTime = m(if (wide) text.capeTime else "  ·  " + text.capeTime, time),
        pull = m(text.pull, pull),
    )
}

private class RootHolder {
    var coords: LayoutCoordinates? = null
}

private const val ShelfHeight = 156f
private const val PlankFromFoot = 40f
private const val TagClearOfFoot = 24f
private const val MaxCacheDensity = 1.5f
