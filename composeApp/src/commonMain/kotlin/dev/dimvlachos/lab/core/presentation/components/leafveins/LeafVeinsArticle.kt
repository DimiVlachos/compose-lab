package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as mixColours
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.leafveins_article
import dev.dimvlachos.lab.resources.leafveins_back_to_article
import dev.dimvlachos.lab.resources.leafveins_finished
import dev.dimvlachos.lab.resources.leafveins_hint
import dev.dimvlachos.lab.resources.leafveins_minutes_left
import dev.dimvlachos.lab.resources.leafveins_outline
import dev.dimvlachos.lab.resources.leafveins_publication
import dev.dimvlachos.lab.resources.leafveins_read
import dev.dimvlachos.lab.resources.leafveins_said_article
import dev.dimvlachos.lab.resources.leafveins_said_article_at
import dev.dimvlachos.lab.resources.leafveins_said_outline
import dev.dimvlachos.lab.resources.leafveins_vein
import kotlin.coroutines.CoroutineContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

internal const val LeafStageTag = "leafveins.stage"

private val log = Logger.withTag("LeafVeins")

private val IconStroke = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private const val WideColumn = 460f
private const val LeastWidth = 160f
private const val LeastHeight = 260f
private const val LeastWideHeight = 140f
private const val WideShare = .59f
private const val AtlasLinesAFrame = 4
private const val SectionTop = 64f
private const val MidribAside = 3f

internal class LeafPose(
    val p: Float,
    val sap: FloatArray = FloatArray(LeafSections),
    val chosen: Int = -1,
    val pointed: Int = -1,
)

private data class LeafArtKey(
    val width: Float,
    val height: Float,
    val inset: Float,
    val wide: Boolean,
    val density: Float,
    val fontScale: Float,
    val serif: FontFamily,
    val sans: FontFamily,
    val shaders: Boolean,
)

internal class LeafArt(
    val key: Any,
    val shape: LeafVeinsShape,
    val painter: LeafVeinsPainter,
)

// The baked art and what was read. Watch composes its next run before it lets this one go, so they
// pass from run to run, and go once the demo is left.
internal class LeafVeinsKept {
    var art: LeafArt? = null

    var read = leafReadAtFirst()
        private set

    private var holders = 0

    fun hold(): RememberObserver {
        holders++
        return object : RememberObserver {
            override fun onRemembered() = Unit

            override fun onForgotten() = letGo()

            override fun onAbandoned() = letGo()
        }
    }

    private fun letGo() {
        if (--holders > 0) return
        art = null
        read = leafReadAtFirst()
    }
}

private class LeafTouch(private val shape: LeafVeinsShape?, private val button: Rect) : LeafHits {
    override fun vein(x: Float, y: Float): Int = shape?.vein(x, y) ?: -1

    override fun onButton(x: Float, y: Float): Boolean = button.contains(Offset(x, y))
}

private class Sayings(val outline: String, val article: String, val at: List<String>)

private class LeafType(fonts: LeafFonts) {
    val publication = style(fonts.sans, FontWeight.Bold, 14f, 22f)
    val title = style(fonts.serif, FontWeight.Medium, 26f, 30f)
    val label = style(fonts.sans, FontWeight.Bold, 14.5f, 18f)
    val stat = style(fonts.sans, FontWeight.Medium, 12.5f, 18f)
    val caption = style(fonts.sans, FontWeight.Medium, 13f, 18f)

    private fun style(family: FontFamily, weight: FontWeight, size: Float, line: Float) =
        TextStyle(
            fontFamily = family,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
        )
}

private class LeafChrome(
    val pill: Rect,
    val iconless: Boolean,
    val reach: Rect,
    val percent: Rect,
    val minutes: Rect,
    val caption: Rect,
)

@Composable
internal fun LeafVeinsArticle(
    article: LeafArticle,
    state: LeafVeinsState,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets(0),
    reducedMotion: Boolean = false,
    kept: LeafVeinsKept = remember { LeafVeinsKept() },
    painting: CoroutineContext = Dispatchers.Default,
    posed: LeafPose? = null,
    onTouch: () -> Unit = {},
    onEvent: (LeafVeinsEvent) -> Unit = {},
) {
    remember(kept) { kept.hold() }
    val colors = if (LabTheme.isDark) LeafVeinsColors.Dark else LeafVeinsColors.Light
    Box(
        modifier
            .fillMaxSize()
            // The wide glow is drawn past the leaf's canvas, to here and no further.
            .clipToBounds()
            .drawBehind {
                state.picture
                drawRect(barColour(colors, posed?.p ?: state.p))
            }
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
    ) {
        // The article is English and the leaf's places are fixed, so nothing here mirrors.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Stage(
                article,
                state,
                colors,
                insets,
                reducedMotion,
                kept,
                painting,
                posed,
                onTouch,
                onEvent,
            )
        }
    }
}

@Composable
private fun Stage(
    article: LeafArticle,
    state: LeafVeinsState,
    colors: LeafVeinsColors,
    insets: WindowInsets,
    reducedMotion: Boolean,
    kept: LeafVeinsKept,
    painting: CoroutineContext,
    posed: LeafPose?,
    onTouch: () -> Unit,
    onEvent: (LeafVeinsEvent) -> Unit,
) {
    val density = LocalDensity.current
    val inset = insets.getBottom(density) / density.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = isWideStage(maxWidth, maxHeight)
        // Smaller than any real window, but a pass at no size must not turn the geometry negative.
        val width = max(maxWidth.value, LeastWidth)
        val height = max(maxHeight.value, inset + if (wide) LeastWideHeight else LeastHeight)
        val column = if (wide) min(WideColumn, width * WideShare) else width
        val fonts = leafFonts()
        val measurer = rememberTextMeasurer()
        val page =
            remember(article, measurer, fonts.serif, fonts.sans, density, column, wide) {
                layLeafPage(article, measurer, fonts, density, column, wide)
            }
        val shader = rememberPixelShader(LeafVeinsShaderSource)
        val key =
            LeafArtKey(
                column,
                height,
                inset,
                wide,
                density.density,
                density.fontScale,
                fonts.serif,
                fonts.sans,
                shader != null,
            )
        val art =
            rememberLeafArt(key, shader, state, kept, painting) {
                LeafVeinsShape(LeafStage(column, height, inset, wide), page, density.fontScale)
            }

        val leafPage =
            remember(page, height, inset) {
                LeafPage(
                    height = height,
                    maxScroll = max(0f, page.length + inset - height),
                    sectionTops = page.sectionTops,
                    sectionBottoms = page.sectionBottoms,
                    sectionLines =
                        IntArray(LeafSections) { section ->
                            page.lines.count {
                                it.section == section && it.kind == LeafKind.Body
                            }
                        },
                )
            }
        remember(state, leafPage) { leafPage.also { state.page = it } }

        val type = remember(fonts.serif, fonts.sans) { LeafType(fonts) }
        val chrome = leafChrome(measurer, type, width, height, column, inset, wide)
        SideEffect {
            state.hits = LeafTouch(art?.shape, chrome.reach)
            state.places =
                art?.shape?.let { shape ->
                    LeafPlaces(
                        column,
                        height,
                        chrome.pill.center,
                        shape.veins.map {
                            Offset(shape.mx(it.stop) + MidribAside, shape.top + it.stop)
                        },
                    )
                }
        }

        val p = { posed?.p ?: state.p }
        val covered = if (posed != null) posed.p > 0f else state.covered
        val expanded = if (posed != null) posed.p >= 1f else state.expanded
        val pastHalf = if (posed != null) posed.p > .5f else state.pastHalf
        val pointed = posed?.pointed ?: state.pointed

        val latestTouch by rememberUpdatedState(onTouch)
        var said by remember { mutableStateOf("") }
        Announce(article, state, { said = it }, onEvent)
        LeafLoop(state)
        LeafBack(state) { latestTouch() }

        val pillFocus = remember { FocusRequester() }
        Box(
            Modifier.fillMaxSize()
                .testTag(LeafStageTag)
                .onKeyEvent {
                    val closes = it.type == KeyEventType.KeyDown && it.key == Key.Escape && covered
                    if (closes) {
                        latestTouch()
                        state.close()
                    }
                    closes
                }
                .pointerInput(state) {
                    awaitPointerEventScope {
                        while (true) {
                            // Ahead of the page's scroll, which a second finger has to stop.
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            for (change in event.changes) {
                                val id = change.id.value
                                val at = change.position / this@pointerInput.density
                                when {
                                    change.changedToDownIgnoreConsumed() -> {
                                        latestTouch()
                                        if (state.down(id, at)) change.consume()
                                    }
                                    change.changedToUpIgnoreConsumed() -> {
                                        // A cancelled pointer arrives as a consumed lift.
                                        val cancelled = change.isConsumed
                                        if (state.claims) change.consume()
                                        if (cancelled) state.cancel(id) else state.up(id)
                                    }
                                    change.pressed -> {
                                        state.move(id, at)
                                        if (state.claims) change.consume()
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            LeafScroll(
                page,
                state,
                colors,
                column,
                inset,
                covered,
                hidden = covered && art != null,
            )
            LeafCanvas(art, state, posed, colors, column, wide)
            if (!wide) LeafBars(state, p, colors, inset)
            LeafTexts(
                article,
                state,
                p,
                type,
                colors,
                chrome,
                column,
                wide,
                pointed,
            )
            if (art != null && posed == null && state.veinsTappable) {
                VeinButtons(article, state, art.shape, colors, pillFocus) { latestTouch() }
            }
            LeafPill(
                state,
                type,
                colors,
                chrome,
                expanded,
                pastHalf,
                reducedMotion,
                pillFocus,
            ) {
                latestTouch()
            }
            Box(
                Modifier.size(1.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = said
                },
            )
        }
    }
}

@Composable
private fun rememberLeafArt(
    key: LeafArtKey,
    shader: PixelShader?,
    state: LeafVeinsState,
    kept: LeafVeinsKept,
    painting: CoroutineContext,
    layShape: () -> LeafVeinsShape,
): LeafArt? {
    // A preview draws one frame, so it bakes within it.
    if (LocalInspectionMode.current) {
        return remember(key) {
            val shape = layShape()
            val bake = bakeLeaf(shape, shaders = shader != null)
            val atlas = LeafAtlas(shape.page, key.density).also { it.raster() }
            LeafArt(key, shape, leafPainter(shape, bake, atlas, shader, key.density))
        }
    }
    var art by remember { mutableStateOf(kept.art) }
    LaunchedEffect(key) {
        kept.art
            ?.takeIf { it.key == key }
            ?.let {
                art = it
                state.ready = true
                return@LaunchedEffect
            }
        state.ready = false
        state.halt()
        // Another layout can follow the first at once, when insets or a font arrive late.
        repeat(2) { withFrameNanos {} }
        val mark = TimeSource.Monotonic.markNow()
        val (shape, bake, atlas) =
            withContext(painting) {
                val shape = layShape()
                val bake = bakeLeaf(shape, shaders = shader != null) { ensureActive() }
                Triple(shape, bake, LeafAtlas(shape.page, key.density))
            }
        // The letters share their paint with the page's, so they are painted here, a few lines a
        // frame.
        while (!atlas.raster(AtlasLinesAFrame)) withFrameNanos {}
        val sap = state.sap.copyOf()
        val read = state.read.copyOf()
        val painter =
            withContext(painting) {
                leafPainter(shape, bake, atlas, shader, key.density).also {
                    // So the first moved frame does not have the gold to work out.
                    it.pose(LeafFrame(0f, sap, -1, read, 0f), LeafVeinsColors.Light, dark = false)
                }
            }
        log.i {
            "baked ${bake.venation.cells.count} cells in " +
                "${mark.elapsedNow().inWholeMilliseconds} ms, shader=${shader != null}"
        }
        val baked = LeafArt(key, shape, painter)
        kept.art = baked
        art = baked
        state.ready = true
    }
    return art?.takeIf { it.key == key }
}

// All that is left once the letters are painted, none of which needs the main thread.
private fun leafPainter(
    shape: LeafVeinsShape,
    bake: LeafBake,
    atlas: LeafAtlas,
    shader: PixelShader?,
    density: Float,
): LeafVeinsPainter {
    atlas.finish()
    val mask = paintLeafTextMask(shape, bake.box, atlas)
    return LeafVeinsPainter(shape, bake, atlas, mask, shader, density)
}

@Composable
private fun Announce(
    article: LeafArticle,
    state: LeafVeinsState,
    say: (String) -> Unit,
    onEvent: (LeafVeinsEvent) -> Unit,
) {
    val sayings by
        rememberUpdatedState(
            Sayings(
                outline = stringResource(Res.string.leafveins_said_outline),
                article = stringResource(Res.string.leafveins_said_article),
                at =
                    article.sections.map {
                        stringResource(Res.string.leafveins_said_article_at, it.heading)
                    },
            ),
        )
    val latest by rememberUpdatedState(onEvent)
    val latestSay by rememberUpdatedState(say)
    DisposableEffect(state) {
        val listener = { event: LeafVeinsEvent ->
            when (event) {
                is LeafVeinsEvent.Vein -> latestSay(article.sections[event.section].heading)
                is LeafVeinsEvent.Said ->
                    latestSay(
                        when {
                            event.open -> sayings.outline
                            event.section >= 0 -> sayings.at[event.section]
                            else -> sayings.article
                        },
                    )
                else -> Unit
            }
            latest(event)
        }
        state.onEvent = listener
        onDispose { if (state.onEvent === listener) state.onEvent = null }
    }
}

@Composable
private fun LeafLoop(state: LeafVeinsState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            try {
                while (true) {
                    if (state.settled) {
                        val seen = state.frame
                        snapshotFlow { state.frame }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        // The first frame moves nothing, so a stall can't jump the leaf.
                        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                        last = now
                        state.step(dt)
                    }
                }
            } finally {
                state.halt()
            }
        }
    }
}

@Composable
private fun LeafBack(state: LeafVeinsState, onTouch: () -> Unit) {
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.covered,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = {
            onTouch()
            state.backCompleted()
        },
    )
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect {
                onTouch()
                state.backProgress(it)
            }
    }
}

// It stays composed under the leaf, unseen and unread, so that it keeps its place.
@Composable
private fun LeafScroll(
    page: LeafPageText,
    state: LeafVeinsState,
    colors: LeafVeinsColors,
    column: Float,
    inset: Float,
    covered: Boolean,
    hidden: Boolean,
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current.density
    LaunchedEffect(scroll, state, density) {
        snapshotFlow { scroll.value }.collect { state.scroll = it / density }
    }
    LaunchedEffect(scroll, state, density) {
        snapshotFlow { state.scrollTarget }
            .filterNotNull()
            .collect {
                scroll.scrollTo((it * density).roundToInt())
                state.scroll = scroll.value / density
                state.scrolled()
            }
    }
    val laid = remember { arrayOf(page) }
    LaunchedEffect(page) {
        val before = laid[0]
        if (before === page) return@LaunchedEffect
        laid[0] = page
        val at = keptPlace(before, page, state.scroll)
        withFrameNanos {}
        scroll.scrollTo((at * density).roundToInt())
    }
    Box(
        Modifier.width(column.dp)
            .fillMaxHeight()
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
            .drawWithContent { if (!hidden) drawContent() }
            .verticalScroll(scroll, enabled = !covered),
    ) {
        Box(
            Modifier.width(column.dp).height((page.length + inset).dp).drawBehind {
                drawRect(colors.paper)
                for (rule in page.rules) {
                    drawRect(
                        colors.rule,
                        Offset(page.margin.dp.toPx(), rule.dp.toPx()),
                        Size((page.width - 2 * page.margin).dp.toPx(), 1.dp.toPx()),
                    )
                }
            },
        ) {
            PageText(page, colors)
        }
    }
}

private fun keptPlace(before: LeafPageText, after: LeafPageText, scroll: Float): Float {
    val section = before.sectionTops.indexOfLast { it <= scroll + SectionTop }
    if (section < 0) return scroll
    return after.sectionTops[section] + (scroll - before.sectionTops[section])
}

@Composable
private fun PageText(page: LeafPageText, colors: LeafVeinsColors) {
    val first =
        remember(page) { page.blocks.indices.map { i -> page.lines.first { it.block == i } } }
    val (title, rest) =
        remember(page) { page.blocks.indices.partition { first[it].kind == LeafKind.Title } }
    val block: @Composable (Int) -> Unit = { index ->
        val input = page.blocks[index].layout.layoutInput
        val ink =
            when (first[index].ink) {
                LeafInk.Text -> colors.text
                LeafInk.Soft -> colors.soft
                LeafInk.Accent -> colors.accent
            }
        BasicText(
            input.text,
            modifier =
                if (first[index].kind == LeafKind.Heading) Modifier.semantics { heading() }
                else Modifier,
            style = input.style.copy(color = ink),
            softWrap = input.softWrap,
        )
    }
    BlocksAt(rest.map { page.blocks[it] }) { for (index in rest) block(index) }
    val head = page.blocks[title.first()]
    BlocksAt(
        title.map { page.blocks[it] },
        head,
        Modifier.absoluteOffset {
                IntOffset((head.x * density).roundToInt(), (head.y * density).roundToInt())
            }
            .semantics(mergeDescendants = true) { heading() },
    ) {
        for (index in title) block(index)
    }
}

// Each child is measured as its block was, so that both break the same lines.
@Composable
private fun BlocksAt(
    blocks: List<LeafBlock>,
    origin: LeafBlock? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, _ ->
        val placed = measurables.mapIndexed { i, child ->
            child.measure(blocks[i].layout.layoutInput.constraints)
        }
        val left = ((origin?.x ?: 0f) * density).roundToInt()
        val top = ((origin?.y ?: 0f) * density).roundToInt()
        val at = blocks.map {
            IntOffset((it.x * density).roundToInt() - left, (it.y * density).roundToInt() - top)
        }
        layout(
            placed.indices.maxOfOrNull { at[it].x + placed[it].width } ?: 0,
            placed.indices.maxOfOrNull { at[it].y + placed[it].height } ?: 0,
        ) {
            placed.forEachIndexed { i, child -> child.place(at[i]) }
        }
    }
}

@Composable
private fun LeafCanvas(
    art: LeafArt?,
    state: LeafVeinsState,
    posed: LeafPose?,
    colors: LeafVeinsColors,
    column: Float,
    wide: Boolean,
) {
    // A layer of its own, so that a moving leaf records nothing else again.
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        state.picture
        val edge = column.dp.toPx()
        // Wide, the background runs on under the panel's words and both horizontal insets.
        val left = if (wide) -size.width else 0f
        val right = if (wide) 2f * size.width else edge
        if (art == null || (posed?.p ?: state.p) <= 0f) {
            if (wide) drawRect(colors.edge, Offset(edge, 0f), Size(right - edge, size.height))
            return@Canvas
        }
        art.painter.pose(
            if (posed != null) LeafFrame(posed.p, posed.sap, posed.chosen, state.read, 0f)
            else LeafFrame(state.p, state.sap, state.chosen, state.read, state.scroll),
            colors,
            dark = colors === LeafVeinsColors.Dark,
        )
        drawIntoCanvas { art.painter.draw(it, edge, size.height, left, right) }
    }
}

private fun barColour(colors: LeafVeinsColors, p: Float): Color =
    mixColours(colors.paper, colors.edge, (1f - zOf(p)) * .97f)

@Composable
private fun LeafBars(
    state: LeafVeinsState,
    p: () -> Float,
    colors: LeafVeinsColors,
    inset: Float,
) {
    val back = remember { PathParser().parsePathString("M13.5 4 6.5 11l7 7").toPath() }
    val bookmark = remember { PathParser().parsePathString("M6 3.5h10v15l-5-4-5 4z").toPath() }
    val at by rememberUpdatedState(p)
    // Read through a derived state, so the brushes are made anew only when their colour changes.
    val shade by
        remember(state, colors) {
            derivedStateOf {
                state.picture
                barColour(colors, at())
            }
        }
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val clear = shade.copy(alpha = 0f)
            val head = 50.dp.toPx()
            val top = Brush.verticalGradient(0f to shade, .7f to shade, 1f to clear, endY = head)
            val foot = (96f + inset).dp.toPx()
            val bottom =
                Brush.verticalGradient(
                    0f to clear,
                    15.4f / (96f + inset) to shade,
                    1f to shade,
                    startY = size.height - foot,
                    endY = size.height,
                )
            onDrawBehind {
                drawRect(top, size = Size(size.width, head))
                drawRect(bottom, Offset(0f, size.height - foot), Size(size.width, foot))
                drawIcon(back, colors.text, 18.dp.toPx(), 7.dp.toPx())
                drawIcon(bookmark, colors.text, size.width - 42.dp.toPx(), 7.dp.toPx())
            }
        },
    )
}

private fun DrawScope.drawIcon(path: Path, color: Color, x: Float, y: Float) {
    val unit = density
    withTransform(
        {
            translate(x, y)
            scale(unit, unit, Offset.Zero)
        },
    ) {
        drawPath(path, color, style = IconStroke)
    }
}

@Composable
private fun leafChrome(
    measurer: TextMeasurer,
    type: LeafType,
    width: Float,
    height: Float,
    column: Float,
    inset: Float,
    wide: Boolean,
): LeafChrome {
    val density = LocalDensity.current
    val outline = stringResource(Res.string.leafveins_outline)
    val article = stringResource(Res.string.leafveins_article)
    val widestRead = stringResource(Res.string.leafveins_read, 100)
    val widestLeft = stringResource(Res.string.leafveins_minutes_left, 10)
    return remember(measurer, type, density, width, height, column, inset, wide, outline) {
        val d = density.density
        fun size(text: String, style: TextStyle, within: Float? = null): Size {
            val layout =
                measurer.measure(
                    text,
                    style,
                    constraints =
                        within?.let { Constraints(maxWidth = max(1, (it * d).toInt())) }
                            ?: Constraints(),
                )
            return Size(layout.size.width / d, layout.size.height / d)
        }
        val label = listOf(size(outline, type.label), size(article, type.label)).maxBy { it.width }
        val pillHeight = max(44f, label.height + 8f)
        val full = max(124f, 43f + label.width + 17f)
        val room = if (wide) width - column - 8f else width - 16f
        val pillWidth = min(full, room)
        val margin = ((width - column - pillWidth) / 2f).coerceIn(4f, 24f)
        val left = if (wide) column + margin else (width - pillWidth) / 2f
        val top = height - inset - 32f - pillHeight
        val pill = Rect(Offset(left, top), Size(pillWidth, pillHeight))
        val captionHeight = size(article, type.caption).height
        val percent: Rect
        val minutes: Rect
        val caption: Rect
        if (wide) {
            val inner = width - column - 2 * margin
            val read = size(widestRead, type.stat, inner)
            val toGo = size(widestLeft, type.stat, inner)
            val stacked = read.width + toGo.width + 8f > inner
            val rows = if (stacked) read.height + toGo.height else max(read.height, toGo.height)
            val statsTop = top - 20f - rows
            percent = Rect(Offset(left, statsTop), Size(inner, read.height))
            minutes =
                Rect(
                    Offset(left, if (stacked) statsTop + read.height else statsTop),
                    Size(inner, toGo.height),
                )
            caption =
                Rect(
                    Offset(left, statsTop - 11f - captionHeight),
                    Size(inner, captionHeight),
                )
        } else {
            val side = max(1f, left - 24f)
            val tall =
                max(
                    size(widestRead, type.stat, side).height,
                    size(widestLeft, type.stat, side).height,
                )
            val middle = height - inset - 32f - pillHeight / 2f
            percent = Rect(Offset(20f, middle - tall / 2f), Size(side, tall))
            minutes = Rect(Offset(width - 20f - side, middle - tall / 2f), Size(side, tall))
            val bottom = maxOf(82f, 38f + pillHeight, 36f + pillHeight / 2f + tall / 2f)
            caption =
                Rect(
                    Offset(28f, height - inset - bottom - captionHeight),
                    Size(max(1f, width - 56f), captionHeight),
                )
        }
        val reach =
            if (wide) pill
            else Rect(pill.left - 8f, pill.top - 6f, pill.right + 8f, pill.bottom + 8f)
        LeafChrome(pill, full > room, reach, percent, minutes, caption)
    }
}

private fun Modifier.at(rect: Rect): Modifier =
    absoluteOffset(rect.left.dp, rect.top.dp).size(rect.width.dp, rect.height.dp)

@Composable
private fun LeafTexts(
    article: LeafArticle,
    state: LeafVeinsState,
    p: () -> Float,
    type: LeafType,
    colors: LeafVeinsColors,
    chrome: LeafChrome,
    column: Float,
    wide: Boolean,
    pointed: Int,
) {
    val publication = stringResource(Res.string.leafveins_publication)
    val percent = state.percent
    val left = ceil(article.minutes * (1f - percent / 100f) - .05f).toInt().coerceAtLeast(0)
    val stat = type.stat.copy(color = colors.soft)
    if (wide) {
        val heading = Rect(Offset(chrome.percent.left, 8f), Size(chrome.percent.width, 22f))
        BasicText(
            publication,
            Modifier.at(heading),
            type.publication.copy(color = colors.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val room = max(0f, chrome.caption.top - 39f)
        BasicText(
            article.title.joinToString("\n"),
            Modifier.at(Rect(Offset(chrome.percent.left, 31f), Size(chrome.percent.width, room)))
                .clipToBounds()
                .semantics { hideFromAccessibility() },
            type.title.copy(color = colors.text),
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        BasicText(
            publication,
            Modifier.at(Rect(Offset(44f, 7f), Size(max(1f, column - 88f), 44f))),
            type.publication.copy(color = colors.text, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    BasicText(
        if (pointed < 0) stringResource(Res.string.leafveins_hint)
        else article.sections[pointed].paragraphs.first(),
        Modifier.at(chrome.caption)
            .graphicsLayer {
                state.picture
                alpha = smooth(.82f, 1f, p())
            }
            // The live region says what is pointed out.
            .semantics { hideFromAccessibility() },
        type.caption.copy(
            color = colors.soft,
            textAlign = if (wide) TextAlign.Start else TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    BasicText(stringResource(Res.string.leafveins_read, percent), Modifier.at(chrome.percent), stat)
    BasicText(
        if (left > 0) stringResource(Res.string.leafveins_minutes_left, left)
        else stringResource(Res.string.leafveins_finished),
        Modifier.at(chrome.minutes),
        stat.copy(textAlign = TextAlign.End),
    )
}

@Composable
private fun LeafPill(
    state: LeafVeinsState,
    type: LeafType,
    colors: LeafVeinsColors,
    chrome: LeafChrome,
    expanded: Boolean,
    pastHalf: Boolean,
    reducedMotion: Boolean,
    focus: FocusRequester,
    onTouch: () -> Unit,
) {
    val outline = stringResource(Res.string.leafveins_outline)
    val article = stringResource(Res.string.leafveins_article)
    val description =
        if (expanded) stringResource(Res.string.leafveins_back_to_article) else outline
    val roll by
        animateFloatAsState(
            if (pastHalf) 1f else 0f,
            if (reducedMotion) snap() else tween(320, easing = EaseInOut),
        )
    val sprig = remember {
        PathParser()
            .parsePathString("M9 1.5v15M9 5 14.5 7.5M9 9.5 15 12.5M9 7 3.5 9.5M9 11.5 4.5 14")
            .toPath()
    }
    val press = {
        onTouch()
        state.toggle()
    }
    val interaction = remember { MutableInteractionSource() }
    val pill = chrome.pill
    // Its pointer is the stage's to take, so this is for keys and screen readers.
    Box(
        Modifier.at(Rect(pill.left, pill.top - 2f, pill.right, pill.bottom + 2f))
            .focusRing(interaction, colors.accent, corner = 24f)
            .focusRequester(focus)
            .onKeyPress(press)
            .focusable(interactionSource = interaction)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                val act = {
                    press()
                    true
                }
                if (expanded) collapse(action = act) else expand(action = act)
                onClick(action = act)
            }
            .drawBehind {
                val inset = 2.dp.toPx()
                drawRoundRect(
                    colors.pill,
                    Offset(0f, inset),
                    Size(size.width, size.height - 2 * inset),
                    CornerRadius(size.height / 2 - inset),
                )
                if (!chrome.iconless) {
                    drawIcon(sprig, colors.onPill, 17.dp.toPx(), size.height / 2 - 9.dp.toPx())
                }
            },
    ) {
        val start = if (chrome.iconless) 0f else 43f
        val style =
            type.label.copy(
                color = colors.onPill,
                textAlign = if (chrome.iconless) TextAlign.Center else TextAlign.Start,
            )
        Box(
            Modifier.at(Rect(Offset(start, 2f), Size(pill.width - start, pill.height)))
                .clipToBounds()
                .clearAndSetSemantics {},
        ) {
            for ((index, label) in listOf(outline, article).withIndex()) {
                Box(
                    Modifier.size((pill.width - start).dp, pill.height.dp).graphicsLayer {
                        translationY = (index - roll) * size.height
                    },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicText(
                        label,
                        Modifier.width((pill.width - start).dp),
                        style,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// For keys and screen readers: a finger is the stage's to take.
@Composable
private fun VeinButtons(
    article: LeafArticle,
    state: LeafVeinsState,
    shape: LeafVeinsShape,
    colors: LeafVeinsColors,
    pillFocus: FocusRequester,
    onTouch: () -> Unit,
) {
    val input = LocalInputModeManager.current
    Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        article.sections.forEachIndexed { index, section ->
            val description =
                stringResource(
                    Res.string.leafveins_vein,
                    section.heading,
                    index + 1,
                    article.sections.size,
                    (state.read[index] * 100f).roundToInt(),
                )
            val vein = shape.veins[index]
            val centre = shape.pt(vein.side, vein.t - shape.headingSize * .5f, vein.mid)
            val size = Size(max(88f, vein.labelWidth * .92f), if (shape.stage.wide) 36f else 46f)
            val open = {
                onTouch()
                state.open(index)
                if (input.inputMode == InputMode.Keyboard) pillFocus.requestFocus()
            }
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.at(
                        Rect(Offset(centre.x - size.width / 2, centre.y - size.height / 2), size),
                    )
                    .focusRing(interaction, colors.accent, corner = 22f)
                    .onFocusChanged {
                        if (it.isFocused && input.inputMode == InputMode.Keyboard) {
                            state.focus(index)
                        } else if (!it.isFocused && state.pointed == index) {
                            state.focus(-1)
                        }
                    }
                    .onKeyPress(open)
                    .focusable(interactionSource = interaction)
                    .semantics {
                        role = Role.Button
                        contentDescription = description
                        traversalIndex = index.toFloat()
                        onClick {
                            open()
                            true
                        }
                    },
            )
        }
    }
}

// A held key repeats its KeyDown, so a press is the lift of a key that went down on the same
// button: a section opens and hands the focus on before its key is up.
@Composable
private fun Modifier.onKeyPress(press: () -> Unit): Modifier {
    val latest by rememberUpdatedState(press)
    var held by remember { mutableStateOf<Key?>(null) }
    return onFocusChanged { if (!it.isFocused) held = null }
        .onKeyEvent {
            if (!it.presses()) return@onKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                held = it.key
            } else if (it.type == KeyEventType.KeyUp && held == it.key) {
                held = null
                latest()
            }
            true
        }
}

private fun KeyEvent.presses(): Boolean =
    key == Key.Enter || key == Key.NumPadEnter || key == Key.Spacebar

// No indication is drawn on a press, so the keyboard's focus is drawn here.
@Composable
private fun Modifier.focusRing(
    interaction: InteractionSource,
    color: Color,
    corner: Float,
): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    val input = LocalInputModeManager.current
    return drawBehind {
        if (!focused || input.inputMode != InputMode.Keyboard) return@drawBehind
        val line = 2.dp.toPx()
        val out = 2.dp.toPx() + line / 2
        drawRoundRect(
            color,
            Offset(-out, -out),
            Size(size.width + 2 * out, size.height + 2 * out),
            CornerRadius(corner.dp.toPx() + out),
            Stroke(line),
        )
    }
}
