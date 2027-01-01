package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font

private const val HeadFoot = 10f
private val TitleLine = 24.sp
private val StatusLine = 18.sp
private const val LongestFrame = .15f
private const val Button = 48f
private const val Side = 14f
private const val LabelSide = 10f
private const val ColumnSide = 10f

// Where the demo's hand finds the button that takes the picked messages to the paper.
internal fun SunPrintStage.shareAsImageButton(): Offset {
    val middle =
        if (wide) paperWidth + column / 2f
        else {
            val left = Side + Button + 10f
            left + (width - Side - left) / 2f
        }
    val top = if (wide) height - Button - Side else height - bar + 5f
    return Offset(middle, top + Button / 2f)
}

// Takes no insets: the caller keeps it clear of the screen's edges.
@Composable
internal fun SunPrintChat(
    state: SunPrintState,
    contact: String,
    status: String,
    initials: String,
    date: String,
    modifier: Modifier = Modifier,
    sharing: PictureSharing = rememberPictureSharing(),
    worker: CoroutineDispatcher = Dispatchers.Default,
) {
    val dark = LabTheme.colors.isDark
    val colors = if (dark) SunPrintColors.Dark else SunPrintColors.Light
    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val text = with(LocalDensity.current) { (TitleLine.toDp() + StatusLine.toDp()).value }
        val head = HeadTop + text + HeadFoot
        val usual = SunPrintStage(maxWidth.value, maxHeight.value)
        val stage = if (head > usual.head) usual.copy(head = head) else usual
        Story(state, stage, colors, dark, contact, status, initials, date, sharing, worker)
    }
}

@Composable
private fun Story(
    state: SunPrintState,
    stage: SunPrintStage,
    colors: SunPrintColors,
    dark: Boolean,
    contact: String,
    status: String,
    initials: String,
    date: String,
    sharing: PictureSharing,
    worker: CoroutineDispatcher,
) {
    val reduced = rememberReducedMotion()
    val inspection = LocalInspectionMode.current
    val family =
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        )
    val resolver = LocalFontFamilyResolver.current
    val fontScale = LocalDensity.current.fontScale
    val direction = LocalLayoutDirection.current
    val measurer =
        remember(resolver, fontScale, direction) {
            TextMeasurer(resolver, Density(1f, fontScale), direction)
        }
    val letters =
        remember(measurer, stage.paperWidth, family) {
            val words =
                TextStyle(
                    fontFamily = family,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.5.sp,
                    lineHeight = 20.5.sp,
                )
            state.items.map {
                if (it.fern) null
                else measurer.letters(it.message.text.orEmpty(), words, lineRoom(stage.paperWidth))
            }
        }
    val label =
        remember(measurer, date, family) {
            measurer.dateLetters(
                date,
                TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 12.sp),
            )
        }
    val face =
        remember(measurer, initials, family) {
            // The initials belong to the picture, so they keep its size at any font scale.
            measurer.measure(
                initials,
                TextStyle(
                    fontFamily = family,
                    fontWeight = FontWeight.Bold,
                    fontSize = (15.3f / fontScale).sp,
                ),
            )
        }

    val lay = {
        state.layout(
            stage,
            BlockSize(label.width, label.height),
            letters.map { BlockSize(it?.width ?: 0f, it?.height ?: 0f) },
        )
    }
    if (inspection) lay() else SideEffect { lay() }
    SideEffect { state.reducedMotion = reduced }

    val words = rememberSunPrintWords(state.items)
    val (arts, complete) = rememberArts(state, letters, label, colors, dark, worker)
    val baking = remember { mutableStateOf<Scene?>(null) }
    SceneBaker(state, arts, complete, colors, dark, worker, baking)
    val morph = remember(state) { BarMorph() }
    if (inspection) morph.snap(state)
    if (!inspection) FrameLoop(state, morph)
    BackSteps(state)
    val share = rememberPrintShare(state, sharing)
    PrintLanding(state, share, sharing, baking)
    // Nothing here follows the phase or the revision: a change of either would compose everything
    // at once, in one frame.
    val laidOut by
        remember(state) {
            derivedStateOf {
                state.revision
                state.stage != null
            }
        }

    var focused by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().stageGestures(state)) {
        Canvas(Modifier.fillMaxSize()) {
            state.frame
            state.revision
            if (state.stage == null) return@Canvas
            val scene = baking.value ?: return@Canvas
            val story = state.story()
            val dp = density
            withTransform({ scale(dp, dp, Offset.Zero) }) {
                drawLaidPaper(state, story, scene, dark)
                clipRect(0f, 0f, stage.width, stage.height) {
                    drawStory(state, story, scene, arts, colors, dark)
                    drawInitials(state, story, face, colors)
                    if (focused > 0) drawFocus(state, story, state.items[focused - 1], colors)
                }
            }
        }
        if (laidOut) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Messages(state, words, onFocus = { focused = it })
                Printed(state, words)
                Header(state, stage, colors, family, reduced, words, contact, status)
                Bar(state, stage, morph, colors, family, reduced, words, share)
                SunSlider(state, stage, words.sunSlider)
                Said(state, words)
            }
        }
    }
}

// A preview renders one frame only, so under inspection everything is baked at once.
@Composable
private fun <T : Any> baked(
    worker: CoroutineDispatcher,
    vararg keys: Any?,
    bake: () -> T?,
): T? {
    if (LocalInspectionMode.current) return remember(*keys) { bake() }
    val made by
        produceState<T?>(null, *keys) {
            withContext(worker) { bake() }?.let { value = it }
        }
    return made
}

@Composable
private fun rememberArts(
    state: SunPrintState,
    letters: List<Letters?>,
    label: Letters,
    colors: SunPrintColors,
    dark: Boolean,
    worker: CoroutineDispatcher,
): Pair<Map<Int, MessageArt>, Boolean> {
    // Kept through a new size, so that the messages stay on the paper while they are painted again.
    val arts = remember(state) { mutableStateMapOf<Int, MessageArt>() }
    var paintedFor by remember(state) { mutableStateOf<List<Letters?>?>(null) }
    val fern = state.items.firstOrNull { it.fern }
    if (LocalInspectionMode.current) {
        remember(arts, letters, label, colors) {
            arts[0] = dateArt(label, colors)
            state.items.forEach { item ->
                letters[item.index - 1]?.let {
                    arts[item.index] = bubbleArt(it, item.mine, colors)
                }
            }
            fern?.let { arts[it.index] = fernArt(colors, dark) }
        }
        return arts to true
    }
    LaunchedEffect(arts, letters, label, colors) {
        arts[0] = dateArt(label, colors)
        // Glyphs are drawn on the main thread, so one message a frame.
        for (item in state.items) {
            val words = letters[item.index - 1] ?: continue
            withFrameNanos {}
            val bubble = paintBubble(words, item.mine, colors)
            arts[item.index] = withContext(worker) { bubble.finish() }
        }
        fern?.let { arts[it.index] = withContext(worker) { fernArt(colors, dark) } }
        paintedFor = letters
    }
    return arts to (paintedFor === letters)
}

private fun occluder(item: SunPrintItem, art: MessageArt): Occluder? {
    val placed = item.placed ?: return null
    val stencil = art.stencil ?: return null
    return if (item.fern) {
        val scale = placed.scale * item.size.height / FernHeight
        Occluder(item.index, placed.copy(scale = scale), FernWidth, FernHeight, stencil)
    } else {
        Occluder(item.index, placed, item.size.width, item.size.height, stencil)
    }
}

internal data class PrintKey(val maps: LightMaps, val sun: Float, val covers: List<Float>)

internal fun SunPrintState.printKey(maps: LightMaps): PrintKey? {
    frame
    if (laying.x < 1f || sun.x < SunReady || sun.moving || touched && rinse.x == 0f) return null
    val picked = items.filter { it.selected }
    if (picked.any { it.cover > 0f && it.cover < 1f }) return null
    return PrintKey(maps, sun.x, items.map { if (it.selected) it.cover else 1f })
}

private class Scene(
    val paper: SunPrintPaperPainter?,
    val sky: SunPrintSkyPainter?,
    val simple: SunPrintSimplePainter?,
    val maps: LightMaps?,
    val bare: LightMaps?,
    val sheet: SimpleSheet?,
    val patches: SimplePatches?,
    val print: Pair<PrintKey, ImageBitmap>?,
    val look: PaperLook?,
    val noise: NoiseTile?,
)

// Returns nothing, so that what it reads composes it alone and not its caller.
@Composable
private fun SceneBaker(
    state: SunPrintState,
    arts: Map<Int, MessageArt>,
    complete: Boolean,
    colors: SunPrintColors,
    dark: Boolean,
    worker: CoroutineDispatcher,
    into: MutableState<Scene?>,
) {
    val paperShader = rememberPixelShader(PaperShaderSource)
    val skyShader = rememberPixelShader(SkyShaderSource)
    val shaded = paperShader != null && skyShader != null
    val sky =
        remember(skyShader, colors, shaded) {
            if (shaded) SunPrintSkyPainter(skyShader!!, colors) else null
        }
    val stage by
        remember(state) {
            derivedStateOf {
                state.revision
                state.stage
            }
        }
    val printing by remember(state) { derivedStateOf { state.phase == SunPrintPhase.Print } }
    val noise = baked(worker, Unit) { bakeNoise() }
    val paper =
        remember(paperShader, noise, shaded) {
            if (shaded && noise != null) SunPrintPaperPainter(paperShader!!, noise) else null
        }
    val simple =
        remember(noise, shaded) {
            if (!shaded && noise != null) SunPrintSimplePainter(noise) else null
        }
    val size = stage
    if (size == null) {
        SideEffect {
            into.value = Scene(paper, sky, simple, null, null, null, null, null, null, noise)
        }
        return
    }

    val width = size.paperWidth
    val height = size.paperHeight
    // Baked with the chat, so that the paper has something to draw from its first frame.
    val empty =
        baked(worker, noise, width, height, shaded) {
            if (!shaded || noise == null) null
            else bareMaps(width, height, noise.copy(), images = true)
        }
    val bare = empty?.takeIf { it.width == width && it.height == height }
    val laid = state.laidRevision
    val occluders =
        remember(laid, complete, width, height) {
            if (laid == 0 || !complete) null
            // Empty when a state kept across Watch comes back with nothing laid.
            else
                state.items
                    .mapNotNull { item -> occluder(item, arts.getValue(item.index)) }
                    .takeIf { it.isNotEmpty() }
        }
    val latest =
        baked(worker, occluders, noise, shaded) {
            if (occluders == null || noise == null) null
            else bakeMaps(width, height, occluders, noise.copy(), images = shaded)
        }
    val maps = latest?.takeIf {
        it.occluders === occluders && it.width == width && it.height == height
    }
    val inspection = LocalInspectionMode.current

    val sheet =
        baked(worker, noise, width, height, shaded) {
            if (shaded || noise == null) null else bakeSimpleSheet(width, height, noise)
        }
    val patches =
        baked(worker, maps, shaded) {
            if (shaded || maps == null) null else bakeSimplePatches(maps)
        }
    val look = remember(width, height) { PaperLook(width, height) }

    fun printOf(key: PrintKey, noise: NoiseTile): Pair<PrintKey, ImageBitmap> {
        val washed = PaperLook(width, height)
        washed.sun = key.sun
        key.covers.forEachIndexed { i, cover -> washed.covers[i] = cover }
        return key to bakeSimplePrint(washed, key.maps, noise)
    }
    val print =
        if (inspection) {
            remember(maps, shaded) {
                val key = maps?.let { state.printKey(it) }
                if (shaded || noise == null || key == null) null else printOf(key, noise)
            }
        } else {
            val made by
                produceState<Pair<PrintKey, ImageBitmap>?>(null, maps, shaded) {
                    if (shaded || maps == null || noise == null) return@produceState
                    snapshotFlow { state.printKey(maps) }
                        .filterNotNull()
                        .distinctUntilChanged()
                        .collectLatest { key ->
                            value = withContext(worker) { printOf(key, noise) }
                        }
                }
            made
        }
    val shown = patches?.takeIf { it.maps === maps }
    // The exposure eases in only once everything that shows it is there.
    val ready =
        maps != null && (shaded || shown != null && (!printing || print?.first?.maps === maps))
    if (inspection) {
        remember(maps, ready) {
            if (ready) {
                state.mapsBaked()
                state.step(1f)
            }
        }
    } else {
        LaunchedEffect(maps, ready) { if (ready) state.mapsBaked() }
    }
    SideEffect {
        into.value = Scene(paper, sky, simple, maps, bare, sheet, shown, print, look, noise)
    }
}

@Composable
private fun rememberPrintShare(state: SunPrintState, sharing: PictureSharing): PrintShare {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val share =
        remember(state, sharing, lifecycle) {
            PrintShare(
                sharing,
                scope,
                state::shareFailed,
                awaitShown = {
                    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                },
            )
        }
    LaunchedEffect(share) { share.clearOld() }
    return share
}

@Composable
private fun PrintLanding(
    state: SunPrintState,
    share: PrintShare,
    sharing: PictureSharing,
    scene: State<Scene?>,
) {
    val printed by remember(state) { derivedStateOf { state.phase == SunPrintPhase.Print } }
    val maps by remember(scene) { derivedStateOf { scene.value?.maps } }
    val noise by remember(scene) { derivedStateOf { scene.value?.noise } }
    val own = maps
    val grain = noise
    LaunchedEffect(share, printed, own) {
        if (!printed) {
            share.drop()
        } else if (own != null && grain != null) {
            val sun = state.sun.x
            val covers = FloatArray(PaperLook.Zones) { 1f }
            for (item in state.items) covers[item.index - 1] = if (item.selected) item.cover else 1f
            share.landed {
                timedBake("shared picture") {
                    sharing.encode(bakePicture(own, sun, covers, grain))
                }
            }
        }
    }
}

private fun PaperLook.take(state: SunPrintState, story: Story, dark: Boolean) {
    sun = state.sun.x
    lit = state.lit
    lay = smooth(.04f, 1f, state.laying.x)
    awake = state.laying.x >= 1f
    front = story.front
    dry = smooth(0f, 1f, state.drying.x)
    card = ease(state.card.x)
    this.dark = dark
    time = state.time
    sunX = story.stage.sunAt(state.sun.x).x
    sunOn = ease(state.laying.x) * (1f - ease(state.card.x))
    covers.fill(1f)
    moving = false
    for (item in state.items) {
        if (!item.selected) continue
        covers[item.index - 1] = item.cover
        if (item.out || item.cover < 1f) moving = true
    }
}

// Lying flat, the paper's margin must not show beside its column. Lifted, its shadow must, and in
// the wide layout it also runs on past the stage, where a phone keeps room for its home bar.
private fun DrawScope.drawLaidPaper(
    state: SunPrintState,
    story: Story,
    scene: Scene,
    dark: Boolean,
) {
    if (state.laying.x <= 0f) return
    val stage = story.stage
    val lifted = if (stage.wide) ease(state.card.x) else 0f
    val past = onPixel(PaperMargin * lifted)
    val edge = if (stage.wide) stage.paperWidth + stage.column * lifted else stage.width
    clipRect(-past, 0f, onPixel(edge) + past, stage.height + past) {
        drawPaper(state, story, scene, dark)
    }
}

private fun DrawScope.drawStory(
    state: SunPrintState,
    story: Story,
    scene: Scene,
    arts: Map<Int, MessageArt>,
    colors: SunPrintColors,
    dark: Boolean,
) {
    val stage = story.stage
    besideColumn(stage) {
        drawMessages(state, story, arts, dark)
        drawChecks(state, story, colors)
        drawSky(state, story, scene, colors)
    }
}

// Below the sky the wide layout's button column shows none of these. It is clipped out rather
// than painted over, which would cut the paper's shadow off.
private fun DrawScope.besideColumn(stage: SunPrintStage, draw: DrawScope.() -> Unit) {
    if (!stage.wide) return draw()
    clipRect(
        onPixel(stage.paperWidth),
        onPixel(stage.sky),
        stage.width + 1f,
        stage.height + 1f,
        ClipOp.Difference,
    ) {
        draw()
    }
}

// The story is drawn in dp, and a clip edge between two pixels leaves a seam.
private fun DrawScope.onPixel(dp: Float): Float = (dp * density).roundToInt() / density

private fun DrawScope.drawPaper(state: SunPrintState, story: Story, scene: Scene, dark: Boolean) {
    val sheet = story.sheet
    val stage = story.stage
    val width = stage.paperWidth
    val height = stage.paperHeight
    // A new size is laid out a frame before anything is baked for it.
    val look =
        scene.look?.takeIf { it.width == width && it.height == height } ?: PaperLook(width, height)
    look.take(state, story, dark)
    fun LightMaps.fits() = this.width == look.width && this.height == look.height
    val maps = scene.maps?.takeIf { it.fits() }
    // Until the messages' own maps are baked there is nothing to cast a shadow, so no light yet.
    if (maps == null) look.lit = 0f
    withTransform(
        {
            translate(sheet.x, sheet.y + sheet.off)
            scale(sheet.scale, sheet.scale, Offset.Zero)
            translate(-width / 2f, -height / 2f)
        },
    ) {
        val under = maps ?: scene.bare?.takeIf { it.fits() }
        val paper = scene.paper
        val simple = scene.simple
        val baked = scene.sheet?.takeIf { it.width == width && it.height == height }
        if (paper != null && under != null) {
            with(paper) { paper(look, under) }
        } else if (simple != null && baked != null) {
            val print = maps?.let { own ->
                scene.print?.takeIf { it.first == state.printKey(own) }?.second
            }
            with(simple) { paper(look, baked, scene.patches, print) }
        } else {
            flatPaper(look)
        }
    }
}

private fun DrawScope.drawMessages(
    state: SunPrintState,
    story: Story,
    arts: Map<Int, MessageArt>,
    dark: Boolean,
) {
    val stage = story.stage
    val laid = state.laying.x
    val slant = if (story.laid > 0f) lerp(0f, -(state.sun.x * 2f - 1f) * .95f, ease(laid)) else 0f
    val warm = ease(laid) * (1f - state.card.x)
    arts[0]?.let {
        val q = labelPose(story, state.labelSize, state.labelRow)
        if (q.visible) message(it, q.x, q.y, 1f, 0f)
    }
    val held = state.held
    for (item in state.items.sortedWith(compareBy({ !it.fern }, { it === held }))) {
        val art = arts[item.index] ?: continue
        val q = state.pose(item, story)
        if (!q.visible) continue
        val wide = item.size.width * q.scale
        val high = item.size.height * q.scale
        if (q.y + high < 0f || q.y - high > stage.height) continue
        if (q.x + wide < 0f || q.x - wide > stage.width) continue
        val scale = if (item.fern) high / FernHeight else q.scale
        val off = 1.4f + q.height * 15f
        val strength =
            (if (dark) .5f else .16f + .16f * q.away) * (if (item.fern && q.away == 0f) .8f else 1f)
        messageShadow(
            art,
            q.x + slant * off,
            q.y + off * (if (slant != 0f) .75f else .9f),
            scale,
            q.rotation,
            strength,
            q.height,
            q.reveal,
        )
        message(art, q.x, q.y, scale, q.rotation, q.film, warm, q.reveal)
    }
}

private fun DrawScope.drawChecks(state: SunPrintState, story: Story, colors: SunPrintColors) {
    val shown = ease(story.picking) * (1f - ease((story.laid * 3f).coerceIn(0f, 1f)))
    if (shown <= 0f) return
    val x = lerp(-16f, 25f, shown)
    for (item in state.items) {
        val at = Offset(x, item.row + story.scroll)
        drawCircle(colors.ring, 10f, at, style = Stroke(1.6f))
        val on = ease(item.check)
        if (on > 0f) drawCircle(colors.check, 10.5f * on, at)
        val drawn = (on * 2f - .9f).coerceIn(0f, 1f)
        if (drawn <= 0f) continue
        val tick =
            Path().apply {
                moveTo(at.x - 4.4f, at.y + .4f)
                val first = (drawn / .4f).coerceAtMost(1f)
                lineTo(at.x - 4.4f + 3.1f * first, at.y + .4f + 3f * first)
                if (drawn > .4f) {
                    val second = (drawn - .4f) / .6f
                    lineTo(at.x - 1.3f + 5.9f * second, at.y + 3.4f - 6.6f * second)
                }
            }
        drawPath(
            tick,
            colors.tick,
            style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawSky(
    state: SunPrintState,
    story: Story,
    scene: Scene,
    colors: SunPrintColors,
) {
    val stage = story.stage
    val pose = state.sunPose()
    val look = SkyLook(stage.width, state.headHeight())
    look.sunX = pose.x
    look.sunY = pose.y
    look.radius = pose.radius
    look.open = ease((pose.open * 1.15f).coerceIn(0f, 1f))
    look.sun = state.sun.x
    look.card = ease(state.card.x)
    look.trackLeft = stage.trackLeft
    look.trackRight = stage.trackRight
    look.arcY = stage.sunAt(0f).y
    look.arcRise = stage.sunAt(0f).y - stage.sunAt(.5f).y
    val sky = scene.sky
    if (sky != null) with(sky) { sky(look) } else simpleSky(look, colors)
}

private fun DrawScope.drawInitials(
    state: SunPrintState,
    story: Story,
    face: TextLayoutResult,
    colors: SunPrintColors,
) {
    val size = 1f - smooth(0f, .4f, story.laid)
    if (size <= 0f) return
    val pose = state.sunPose()
    withTransform(
        {
            translate(pose.x, pose.y)
            rotate(ease(story.laid) * 2f * 180f / PI.toFloat(), Offset.Zero)
            scale(size, size, Offset.Zero)
        },
    ) {
        drawText(face, colors.avatarInk, Offset(-face.size.width / 2f, -face.size.height / 2f))
    }
}

private fun DrawScope.drawFocus(
    state: SunPrintState,
    story: Story,
    item: SunPrintItem,
    colors: SunPrintColors,
) {
    val q = state.pose(item, story)
    val wide = item.size.width * q.scale + 8f
    val high = item.size.height * q.scale + 8f
    drawRoundRect(
        colors.focusRing,
        Offset(q.x - wide / 2f, q.y - high / 2f),
        Size(wide, high),
        CornerRadius(18f),
        style = Stroke(2.5f),
    )
}

@Composable
private fun FrameLoop(state: SunPrintState, morph: BarMorph) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, morph, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.busy && !morph.busy(state)) {
                    last = 0L
                    val seen = state.frame
                    snapshotFlow { state.frame }.first { it != seen }
                }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 1f / 60f else min(LongestFrame, (now - last) / 1e9f)
                    last = now
                    if (state.busy) state.step(dt)
                    morph.step(state, dt)
                }
            }
        }
    }
}

@Composable
private fun BackSteps(state: SunPrintState) {
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    val takesBack by
        remember(state) {
            derivedStateOf {
                state.phase != SunPrintPhase.Chat && state.phase != SunPrintPhase.Leave
            }
        }
    NavigationBackHandler(
        state = back,
        isBackEnabled = takesBack,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = { state.backCompleted() },
    )
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect { state.backProgress(it) }
    }
}

private fun Modifier.stageGestures(state: SunPrintState): Modifier =
    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown()
            var at = down.position / density
            var time = down.uptimeMillis
            state.down(at.x, at.y, time)
            var lifted = false
            try {
                while (true) {
                    val change =
                        awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    at = change.position / density
                    time = change.uptimeMillis
                    if (change.changedToUpIgnoreConsumed()) {
                        state.up(at.x, at.y, time)
                        lifted = true
                        break
                    }
                    if (change.positionChange() != Offset.Zero) {
                        state.move(at.x, at.y, time)
                        change.consume()
                    }
                }
            } finally {
                if (!lifted) state.up(at.x, at.y, time, lost = true)
            }
        }
    }

private fun Modifier.at(centre: () -> Offset, size: () -> Size): Modifier =
    layout { measurable, _ ->
        val s = size()
        val wide = s.width.dp.roundToPx()
        val high = s.height.dp.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(max(0, wide), max(0, high)))
        val middle = centre()
        val x = (middle.x * density - wide / 2f).roundToInt()
        val y = (middle.y * density - high / 2f).roundToInt()
        layout(placeable.width, placeable.height) { placeable.place(x, y) }
    }

private fun Modifier.spot(left: () -> Float, top: () -> Float, size: () -> Size): Modifier =
    at(
        centre = {
            val s = size()
            Offset(left() + s.width / 2f, top() + s.height / 2f)
        },
        size = size,
    )

private fun Modifier.keys(action: () -> Unit): Modifier = onKeyEvent {
    val pressed = it.key == Key.Enter || it.key == Key.Spacebar || it.key == Key.DirectionCenter
    if (pressed && it.type == KeyEventType.KeyUp) action()
    pressed
}

private data class Target(val selected: Boolean, val picking: Boolean)

// Every message can be pressed in the chat, and after it what still lies on the sheet.
private fun SunPrintState.target(item: SunPrintItem): Target? {
    revision
    return when (phase) {
        SunPrintPhase.Chat,
        SunPrintPhase.Select -> Target(item.selected, picking = true)
        SunPrintPhase.Paper ->
            if (item.selected && !item.out) Target(selected = true, picking = false) else null
        else -> null
    }
}

// The boxes stay in the tree through every phase, bare when there is nothing to press: a new one
// for each message would all be made in the one frame that brings them back.
@Composable
private fun Messages(state: SunPrintState, words: SunPrintWords, onFocus: (Int) -> Unit) {
    val shown by
        remember(state) {
            derivedStateOf {
                state.phase == SunPrintPhase.Chat ||
                    state.phase == SunPrintPhase.Select ||
                    state.phase == SunPrintPhase.Paper
            }
        }
    val picking by
        remember(state) {
            derivedStateOf {
                state.phase == SunPrintPhase.Chat || state.phase == SunPrintPhase.Select
            }
        }
    val stage by
        remember(state) {
            derivedStateOf {
                state.revision
                state.stage
            }
        }
    val size = stage ?: return
    val top = size.head
    val density = LocalDensity.current.density
    val bottom = size.height - size.bar
    val scrolls = picking
    Box(
        if (!shown) {
            Modifier
        } else {
            Modifier.spot(
                    left = { 0f },
                    top = { top },
                    size = { Size(size.paperWidth, max(0f, bottom - top)) },
                )
                .semantics {
                    if (scrolls) {
                        verticalScrollAxisRange =
                            ScrollAxisRange({ state.overflow - state.scroll }, { state.overflow })
                        scrollBy { _, y ->
                            state.scrollBy(y / density)
                            true
                        }
                    }
                }
        },
    ) {
        for (item in state.items) {
            MessageTarget(state, item, top, words, onFocus)
        }
    }
}

@Composable
private fun MessageTarget(
    state: SunPrintState,
    item: SunPrintItem,
    top: Float,
    words: SunPrintWords,
    onFocus: (Int) -> Unit,
) {
    val target by remember(state, item) { derivedStateOf { state.target(item) } }
    Box(target?.let { Modifier.message(state, item, it, top, words, onFocus) } ?: Modifier)
}

private fun Modifier.message(
    state: SunPrintState,
    item: SunPrintItem,
    target: Target,
    top: Float,
    words: SunPrintWords,
    onFocus: (Int) -> Unit,
): Modifier {
    val picking = target.picking
    val label = (if (picking) words.messages else words.onPaper)[item.index - 1]
    val way = if (item.mine) 1 else -1
    val press = { if (picking) state.toggle(item) else state.leaveOut(item, way) }
    return at(
            centre = {
                state.frame
                val q = state.pose(item)
                Offset(q.x, q.y - top)
            },
            size = {
                state.frame
                val q = state.pose(item)
                Size(
                    max(Button, item.size.width * q.scale),
                    max(Button, item.size.height * q.scale),
                )
            },
        )
        .onFocusChanged {
            if (it.isFocused) state.reveal(item)
            onFocus(if (it.isFocused) item.index else 0)
        }
        .keys(press)
        .focusable()
        .semantics {
            contentDescription = label
            role = Role.Checkbox
            toggleableState = ToggleableState(target.selected)
            onClick {
                press()
                true
            }
            if (!picking) {
                customActions =
                    listOf(
                        CustomAccessibilityAction(words.leaveOut) {
                            press()
                            true
                        },
                    )
            }
        }
}

private fun SunPrintState.printedLines(words: SunPrintWords): String? {
    revision
    if (phase != SunPrintPhase.Print) return null
    return chosen.sortedBy { it.placed?.y }.joinToString("\n") { words.messages[it.index - 1] }
}

// The picture on screen says what is on it; the one that is shared goes without any text.
@Composable
private fun Printed(state: SunPrintState, words: SunPrintWords) {
    val lines by remember(state, words) { derivedStateOf { state.printedLines(words) } }
    val stage by
        remember(state) {
            derivedStateOf {
                state.revision
                state.stage
            }
        }
    val size = stage ?: return
    val description = lines
    Box(
        if (description == null) {
            Modifier
        } else {
            Modifier.spot(
                    left = {
                        state.frame
                        state.story().sheet.screenX(0f, size)
                    },
                    top = {
                        state.frame
                        state.story().sheet.screenY(0f, size)
                    },
                    size = {
                        state.frame
                        val scale = state.story().sheet.scale
                        Size(size.paperWidth * scale, size.paperHeight * scale)
                    },
                )
                .semantics {
                    contentDescription = description
                    role = Role.Image
                }
        },
    )
}

private fun SunPrintState.title(words: SunPrintWords, contact: String): String {
    revision
    return when (phase) {
        SunPrintPhase.Select -> {
            val count = items.count { it.selected }
            if (count > 0) words.selected[count - 1] else words.selectMessages
        }
        SunPrintPhase.Paper -> if (ready) words.swipeToRinse else words.dragTheSun
        SunPrintPhase.Rinse -> words.rinsing
        SunPrintPhase.Print -> words.yourPrint
        SunPrintPhase.Chat,
        SunPrintPhase.Leave -> contact
    }
}

private fun SunPrintState.subtitle(words: SunPrintWords, status: String): String =
    when (phase) {
        SunPrintPhase.Select ->
            if (notice == SunPrintNotice.SheetFull) words.noRoom else words.tapToAdd
        SunPrintPhase.Paper -> words.slideAside
        SunPrintPhase.Rinse -> words.washesWhite
        SunPrintPhase.Print ->
            if (notice == SunPrintNotice.ShareFailed) words.shareFailed else words.pullDown
        SunPrintPhase.Chat,
        SunPrintPhase.Leave -> status
    }

// Each part composes by itself, when what it shows changes.
@Composable
private fun Header(
    state: SunPrintState,
    stage: SunPrintStage,
    colors: SunPrintColors,
    family: FontFamily,
    reduced: Boolean,
    words: SunPrintWords,
    contact: String,
    status: String,
) {
    BackButton(state, stage, colors, words.backToChat)
    Titles(state, stage, colors, family, reduced, words, contact, status)
    PictureButton(state, stage, colors, words.shareMessages)
}

@Composable
private fun BackButton(
    state: SunPrintState,
    stage: SunPrintStage,
    colors: SunPrintColors,
    back: String,
) {
    val goesBack by
        remember(state) {
            derivedStateOf {
                state.phase != SunPrintPhase.Chat && state.phase != SunPrintPhase.Leave
            }
        }
    Box(
        Modifier.offset(2.dp, (stage.headMiddle - 20f).dp)
            .size(Button.dp)
            .then(
                if (goesBack) {
                    Modifier.clip(CircleShape)
                        .clickable(role = Role.Button) { state.goBack() }
                        .semantics { contentDescription = back }
                } else {
                    Modifier
                },
            )
            .drawBehind { icon(Icon.Back, colors.text, Offset(size.width / 2f, 20.dp.toPx())) },
    )
}

@Composable
private fun Titles(
    state: SunPrintState,
    stage: SunPrintStage,
    colors: SunPrintColors,
    family: FontFamily,
    reduced: Boolean,
    words: SunPrintWords,
    contact: String,
    status: String,
) {
    val title by remember(state, words, contact) { derivedStateOf { state.title(words, contact) } }
    val subtitle by
        remember(state, words, status) { derivedStateOf { state.subtitle(words, status) } }
    val underSky by
        remember(state) {
            derivedStateOf {
                state.frame
                ease(state.laying.x * (1f - state.pulled.x)) > .3f
            }
        }

    fun laid() = state.laying.x * (1f - state.pulled.x)
    Box(
        Modifier.spot(
            left = {
                state.frame
                lerp(93f, 50f, ease(((laid() - .3f) / .5f).coerceIn(0f, 1f)))
            },
            top = { HeadTop },
            size = {
                state.frame
                val wide = stage.width - lerp(93f + 54f, 62f, ease(laid()))
                Size(max(0f, wide), stage.head - HeadTop)
            },
        ),
    ) {
        Rolling(
            title,
            TextStyle(
                color = colors.text,
                fontFamily = family,
                fontWeight = FontWeight.Bold,
                fontSize = 17.5.sp,
                lineHeight = TitleLine,
                letterSpacing = (-.175).sp,
            ),
            reduced,
        )
        Rolling(
            subtitle,
            TextStyle(
                color = if (underSky) colors.text else colors.muted,
                fontFamily = family,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                lineHeight = StatusLine,
            ),
            reduced,
            Modifier.padding(top = with(LocalDensity.current) { TitleLine.toDp() }),
        )
    }
}

@Composable
private fun PictureButton(
    state: SunPrintState,
    stage: SunPrintStage,
    colors: SunPrintColors,
    picture: String,
) {
    fun scale() = 1f - max(ease(state.picking.x), ease(state.laying.x * (1f - state.pulled.x)))
    val shown by
        remember(state) {
            derivedStateOf {
                state.frame
                scale() >= .02f
            }
        }
    val chatting by remember(state) { derivedStateOf { state.phase == SunPrintPhase.Chat } }
    if (!shown) return
    Box(
        Modifier.offset((stage.width - 10f - Button).dp, (stage.headMiddle - 20f).dp)
            .size(Button.dp)
            .graphicsLayer {
                state.frame
                val k = scale()
                scaleX = k
                scaleY = k
                transformOrigin = TransformOrigin(.5f, 20.dp.toPx() / size.height)
            }
            .then(
                if (chatting) {
                    Modifier.clip(CircleShape)
                        .clickable(role = Role.Button) { state.openPicker() }
                        .semantics { contentDescription = picture }
                } else {
                    Modifier
                },
            )
            .drawBehind {
                icon(Icon.Picture, colors.text, Offset(size.width / 2f, 20.dp.toPx()))
            },
    )
}

@Composable
private fun Said(state: SunPrintState, words: SunPrintWords) {
    val said =
        when (val it = state.said) {
            null -> ""
            is SunPrintSaid.Selected -> words.selected[it.count - 1]
            SunPrintSaid.Cleared -> words.saidCleared
            SunPrintSaid.SheetFull -> words.noRoom
            SunPrintSaid.SelectMessages -> words.saidSelectFirst
            SunPrintSaid.Laid -> words.saidLaid
            SunPrintSaid.SunFirst -> words.saidSunFirst
            SunPrintSaid.SunMoving -> words.saidSunMoving
            SunPrintSaid.ReadyToRinse -> words.swipeToRinse
            SunPrintSaid.Rinsing -> words.rinsing
            SunPrintSaid.Printed -> words.saidPrinted
            SunPrintSaid.Back -> words.backToChat
            SunPrintSaid.InChat -> words.saidInChat
            is SunPrintSaid.LeftOut -> words.leftOut[it.index - 1]
            is SunPrintSaid.PutBack -> words.putBackOnPaper[it.index - 1]
            SunPrintSaid.NothingLeft -> words.saidNothingLeft
            SunPrintSaid.ShareFailed -> words.shareFailed
        }
    var told by remember { mutableStateOf("") }
    // A live region speaks when its text changes, so each status empties it first.
    LaunchedEffect(state.sayings, said) {
        told = ""
        withFrameNanos {}
        told = said
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = told
        },
    )
}

@Composable
private fun SunSlider(state: SunPrintState, stage: SunPrintStage, label: String) {
    val paper by remember(state) { derivedStateOf { state.phase == SunPrintPhase.Paper } }
    if (!paper) return
    val told by
        remember(state) {
            derivedStateOf {
                state.frame
                (state.sun.to * 20f).roundToInt() * 5
            }
        }
    val middle = (stage.sunAt(0f).y + stage.sunAt(.5f).y) / 2f
    fun set(percent: Float) = state.setSun(percent / 100f)
    Box(
        Modifier.spot(
                left = { stage.trackLeft },
                top = { middle - Button / 2f },
                size = { Size(stage.trackRight - stage.trackLeft, Button) },
            )
            .keepSystemGesturesOff()
            .onKeyEvent {
                val way =
                    when (it.key) {
                        Key.DirectionLeft -> -5f
                        Key.DirectionRight -> 5f
                        else -> return@onKeyEvent false
                    }
                if (it.type == KeyEventType.KeyDown) set(told + way)
                true
            }
            .focusable()
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(told.toFloat(), 0f..100f, 19)
                setProgress {
                    set(it)
                    true
                }
            },
    )
}

private enum class Face {
    Plus,
    Undo,
}

private class BarMorph {
    var left by mutableFloatStateOf(Button)
        private set

    var fill by mutableFloatStateOf(0f)
        private set

    var face by mutableStateOf(Face.Plus)
        private set

    private fun nextFace(state: SunPrintState): Face =
        when (state.phase) {
            SunPrintPhase.Paper -> Face.Undo
            SunPrintPhase.Rinse,
            SunPrintPhase.Print -> face
            else -> Face.Plus
        }

    private fun wantLeft(state: SunPrintState): Float =
        if (nextFace(state) != face) {
            0f
        } else {
            when (state.phase) {
                SunPrintPhase.Paper -> if (state.anyOut) Button else 0f
                SunPrintPhase.Rinse,
                SunPrintPhase.Print -> 0f
                else -> Button
            }
        }

    private fun wantFill(state: SunPrintState): Float {
        val picked = if (state.items.any { it.selected }) ease(state.picking.x) else 0f
        return max(picked, ease(state.laying.x * (1f - state.pulled.x)))
    }

    fun busy(state: SunPrintState): Boolean =
        nextFace(state) != face || left != wantLeft(state) || fill != wantFill(state)

    fun step(state: SunPrintState, dt: Float) {
        if (state.reducedMotion) {
            snap(state)
            return
        }
        if (nextFace(state) != face && left < 3f) face = nextFace(state)
        val wide = wantLeft(state)
        val next = left + (wide - left) * (1f - exp(-dt * 11f))
        left = if (abs(wide - next) < .3f) wide else next
        val full = wantFill(state)
        val filled = fill + (full - fill) * (1f - exp(-dt * 9f))
        fill = if (abs(full - filled) < .002f) full else filled
    }

    fun snap(state: SunPrintState) {
        face = nextFace(state)
        left = wantLeft(state)
        fill = wantFill(state)
    }
}

private data class MainButton(val words: String, val label: String?, val enabled: Boolean)

private fun SunPrintState.mainButton(words: SunPrintWords): MainButton {
    revision
    return when (phase) {
        SunPrintPhase.Select -> {
            val count = items.count { it.selected }
            MainButton(
                words.shareAsImage,
                if (count > 0) words.shareCount[count - 1] else words.shareAsImage,
                count > 0,
            )
        }
        SunPrintPhase.Paper ->
            if (ready) MainButton(words.rinse, words.rinseThePaper, true)
            else MainButton(words.moveTheSun, words.moveSunAcross, true)
        SunPrintPhase.Rinse -> MainButton(words.rinse, words.rinsing, false)
        SunPrintPhase.Print -> MainButton(words.share, words.shareThePrint, true)
        SunPrintPhase.Chat,
        SunPrintPhase.Leave -> MainButton(words.message, null, true)
    }
}

private fun mainTop(stage: SunPrintStage) =
    if (stage.wide) stage.height - Button - Side else stage.height - stage.bar + 5f

private fun gap(morph: BarMorph) = min(10f, morph.left / 3f)

// Each part composes by itself, when what it shows changes.
@Composable
private fun Bar(
    state: SunPrintState,
    stage: SunPrintStage,
    morph: BarMorph,
    colors: SunPrintColors,
    family: FontFamily,
    reduced: Boolean,
    words: SunPrintWords,
    share: PrintShare,
) {
    if (!stage.wide) {
        Box(
            Modifier.spot(
                    left = { 0f },
                    top = { stage.height - stage.bar },
                    size = { Size(stage.width, stage.bar) },
                )
                .background(colors.background),
        )
    }
    LeftButton(state, stage, morph, colors, words)
    MainButton(state, stage, morph, colors, family, reduced, words, share)
}

@Composable
private fun LeftButton(
    state: SunPrintState,
    stage: SunPrintStage,
    morph: BarMorph,
    colors: SunPrintColors,
    words: SunPrintWords,
) {
    val shown by remember(morph) { derivedStateOf { morph.left >= 2f } }
    val label by
        remember(state, words) {
            derivedStateOf {
                when (state.phase) {
                    SunPrintPhase.Select -> words.cancel
                    SunPrintPhase.Paper -> words.putBack
                    else -> null
                }
            }
        }
    val enabled by
        remember(state) {
            derivedStateOf {
                state.revision
                state.phase == SunPrintPhase.Select || state.anyOut
            }
        }
    if (!shown) return
    val wide = stage.wide
    val top = mainTop(stage)
    val leftLabel = label
    Box(
        Modifier.spot(
                left = { if (wide) stage.paperWidth + ColumnSide else Side },
                top = { if (wide) top - gap(morph) - morph.left else top },
                size = {
                    if (wide) Size(stage.column - 2f * ColumnSide, morph.left)
                    else Size(morph.left, Button)
                },
            )
            .clip(CircleShape)
            .background(colors.field)
            .then(
                if (leftLabel != null) {
                    Modifier.clickable(enabled = enabled, role = Role.Button) { state.left() }
                        .semantics { contentDescription = leftLabel }
                } else {
                    Modifier
                },
            )
            .drawBehind {
                state.frame
                val at = Offset(size.width / 2f, size.height / 2f)
                if (morph.face == Face.Undo) {
                    icon(Icon.Undo, colors.text, at)
                } else {
                    rotate(ease(state.picking.x) * 45f, at) { icon(Icon.Plus, colors.text, at) }
                }
            },
    )
}

@Composable
private fun MainButton(
    state: SunPrintState,
    stage: SunPrintStage,
    morph: BarMorph,
    colors: SunPrintColors,
    family: FontFamily,
    reduced: Boolean,
    words: SunPrintWords,
    share: PrintShare,
) {
    val button by remember(state, words) { derivedStateOf { state.mainButton(words) } }
    val filled by remember(morph) { derivedStateOf { morph.fill > .5f } }
    val busy by
        remember(state, share) {
            derivedStateOf { state.phase == SunPrintPhase.Print && share.waiting }
        }
    val soft by animateFloatAsState(if (busy) .55f else 1f, tween(250))
    val wide = stage.wide
    val top = mainTop(stage)
    val style =
        TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp,
            textAlign = TextAlign.Center,
        )
    val narrowest =
        if (wide) stage.column - 2f * ColumnSide else stage.width - 2f * Side - Button - 10f
    val sizes = fittedSizes(words, style, narrowest - 2f * LabelSide)
    val mainLabel = button.label
    val enabled = button.enabled
    val waiting = busy
    Box(
        Modifier.spot(
                left = {
                    if (wide) stage.paperWidth + ColumnSide else Side + morph.left + gap(morph)
                },
                top = { top },
                size = {
                    if (wide) Size(stage.column - 2f * ColumnSide, Button)
                    else Size(max(0f, stage.width - 2f * Side - morph.left - gap(morph)), Button)
                },
            )
            .clip(CircleShape)
            .drawBehind {
                drawRect(colors.field)
                drawRoundRect(
                    colors.accent,
                    Offset(-(1f - morph.fill) * 1.01f * size.width, 0f),
                    size,
                    CornerRadius(size.height / 2f),
                    alpha = soft,
                )
            }
            .then(
                if (mainLabel != null) {
                    Modifier.clickable(enabled = enabled, role = Role.Button) {
                            if (state.phase == SunPrintPhase.Print) share.tap() else state.main()
                        }
                        .semantics {
                            contentDescription = mainLabel
                            if (waiting) stateDescription = words.preparing
                            if (!enabled) disabled()
                        }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Rolling(
            button.words,
            style.copy(color = if (filled) colors.onAccent else colors.muted),
            reduced,
            Modifier.padding(horizontal = LabelSide.dp).clearAndSetSemantics {},
            sizes,
        )
    }
}

// Smaller for a word too long for the button. Fitted at the default font scale, so that a larger
// scale still makes it larger.
@Composable
private fun fittedSizes(
    words: SunPrintWords,
    style: TextStyle,
    room: Float,
): Map<String, TextUnit> {
    val resolver = LocalFontFamilyResolver.current
    val direction = LocalLayoutDirection.current
    return remember(words, style, room, resolver, direction) {
        val measurer = TextMeasurer(resolver, Density(1f, 1f), direction)
        listOf(words.shareAsImage, words.rinse, words.moveTheSun, words.share, words.message)
            .associateWith {
                val long = measurer.measure(it, style, softWrap = false, maxLines = 1).size.width
                style.fontSize * ((room - 2f) / long).coerceIn(.5f, 1f)
            }
    }
}

private enum class Icon {
    Back,
    Picture,
    Plus,
    Undo,
}

private fun DrawScope.icon(icon: Icon, color: Color, centre: Offset) {
    val line = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val dp = density
    withTransform(
        {
            translate(centre.x, centre.y)
            scale(dp, dp, Offset.Zero)
            translate(-12f, -12f)
        },
    ) {
        val path = Path()
        when (icon) {
            Icon.Back -> {
                path.moveTo(14.5f, 5.5f)
                path.lineTo(8f, 12f)
                path.lineTo(14.5f, 18.5f)
            }
            Icon.Plus -> {
                path.moveTo(12f, 5f)
                path.lineTo(12f, 19f)
                path.moveTo(5f, 12f)
                path.lineTo(19f, 12f)
            }
            Icon.Undo -> {
                path.moveTo(8.5f, 5f)
                path.lineTo(4.5f, 9f)
                path.lineTo(8.5f, 13f)
                path.moveTo(5f, 9f)
                path.lineTo(14f, 9f)
                path.arcTo(Rect(9f, 9f, 19f, 19f), -90f, 180f, false)
                path.lineTo(11f, 19f)
            }
            Icon.Picture -> {
                drawRoundRect(
                    color,
                    Offset(4f, 4.5f),
                    Size(16f, 15f),
                    CornerRadius(3.2f),
                    style = line,
                )
                drawCircle(color, 1.6f, Offset(9f, 9.6f), style = line)
                path.moveTo(4.6f, 17f)
                path.lineTo(9.2f, 13f)
                path.lineTo(12.2f, 15.4f)
                path.lineTo(15.6f, 11.8f)
                path.lineTo(19.6f, 15.6f)
            }
        }
        drawPath(path, color, style = line)
    }
}

private val PreviewMessages =
    listOf(
        PrintMessage("o1", "June", false, "Made it up to Harlow Gorge before the rain"),
        PrintMessage("o2", "You", true, "Jealous. Bring me back something green"),
        PrintMessage("fern", "June", false, "Pressed fern", PrintPicture.Fern),
        PrintMessage("m3", "June", false, "Pressed it in your field guide"),
        PrintMessage(
            "quote",
            "You",
            true,
            "It’s beautiful. Keep one small thing from every good day",
        ),
        PrintMessage("wall", "June", false, "Okay, that is going on my wall"),
        PrintMessage("m6", "You", true, "Same trail next week?"),
    )

private enum class Shown {
    Rest,
    Selecting,
    Paper,
    Print,
}

private fun previewState(width: Float, height: Float, shown: Shown): SunPrintState {
    val state = SunPrintState(PreviewMessages)
    fun run(seconds: Float) = repeat((seconds * 60).toInt()) { state.step(1f / 60f) }
    state.layout(
        SunPrintStage(width, height),
        BlockSize(150f, 22f),
        List(PreviewMessages.size) { BlockSize(220f, 46f) },
    )
    if (shown == Shown.Rest) return state
    state.openPicker()
    listOf(2, 4, 5).forEach { state.toggle(state.items[it]) }
    run(2f)
    if (shown == Shown.Selecting) return state
    state.main()
    run(3f)
    state.setSun(if (shown == Shown.Paper) .5f else 1f)
    run(4f)
    if (shown == Shown.Paper) return state
    state.main()
    run(8f)
    return state
}

@Composable
private fun ChatPreview(width: Int, height: Int, shown: Shown, dark: Boolean = false) {
    val state = remember { previewState(width.toFloat(), height.toFloat(), shown) }
    CompositionLocalProvider(LocalPixelShaders provides false) {
        LabTheme(darkTheme = dark) {
            SunPrintChat(
                state,
                contact = "June Alder",
                status = "Active 5 min ago",
                initials = "JA",
                date = "Saturday 10:24 AM",
            )
        }
    }
}

@Preview(widthDp = 412, heightDp = 800)
@Composable
private fun RestPreview() = ChatPreview(412, 800, Shown.Rest)

@Preview(widthDp = 412, heightDp = 800)
@Composable
private fun SelectingDarkPreview() = ChatPreview(412, 800, Shown.Selecting, dark = true)

@Preview(widthDp = 320, heightDp = 600)
@Composable
private fun SmallRestPreview() = ChatPreview(320, 600, Shown.Rest)

@Preview(widthDp = 320, heightDp = 600)
@Composable
private fun SmallPaperPreview() = ChatPreview(320, 600, Shown.Paper)

@Preview(widthDp = 760, heightDp = 270)
@Composable
private fun WideSelectingPreview() = ChatPreview(760, 270, Shown.Selecting)

@Preview(widthDp = 760, heightDp = 270)
@Composable
private fun WidePaperDarkPreview() = ChatPreview(760, 270, Shown.Paper, dark = true)

@Preview(widthDp = 320, heightDp = 600)
@Composable
private fun SmallPrintPreview() = ChatPreview(320, 600, Shown.Print)

@Preview(widthDp = 412, heightDp = 800)
@Composable
private fun PrintDarkPreview() = ChatPreview(412, 800, Shown.Print, dark = true)
