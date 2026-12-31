package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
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
import dev.dimvlachos.lab.resources.sunprint_back_to_chat
import dev.dimvlachos.lab.resources.sunprint_cancel
import dev.dimvlachos.lab.resources.sunprint_drag_the_sun
import dev.dimvlachos.lab.resources.sunprint_leave_out
import dev.dimvlachos.lab.resources.sunprint_message
import dev.dimvlachos.lab.resources.sunprint_message_button
import dev.dimvlachos.lab.resources.sunprint_move_sun_across
import dev.dimvlachos.lab.resources.sunprint_move_the_sun
import dev.dimvlachos.lab.resources.sunprint_no_room
import dev.dimvlachos.lab.resources.sunprint_on_paper
import dev.dimvlachos.lab.resources.sunprint_pull_down
import dev.dimvlachos.lab.resources.sunprint_put_back
import dev.dimvlachos.lab.resources.sunprint_rinse
import dev.dimvlachos.lab.resources.sunprint_rinse_the_paper
import dev.dimvlachos.lab.resources.sunprint_rinsing
import dev.dimvlachos.lab.resources.sunprint_said_cleared
import dev.dimvlachos.lab.resources.sunprint_said_in_chat
import dev.dimvlachos.lab.resources.sunprint_said_laid
import dev.dimvlachos.lab.resources.sunprint_said_left_out
import dev.dimvlachos.lab.resources.sunprint_said_nothing_left
import dev.dimvlachos.lab.resources.sunprint_said_printed
import dev.dimvlachos.lab.resources.sunprint_said_put_back
import dev.dimvlachos.lab.resources.sunprint_said_select_first
import dev.dimvlachos.lab.resources.sunprint_said_sun_first
import dev.dimvlachos.lab.resources.sunprint_said_sun_moving
import dev.dimvlachos.lab.resources.sunprint_select_messages
import dev.dimvlachos.lab.resources.sunprint_selected
import dev.dimvlachos.lab.resources.sunprint_share
import dev.dimvlachos.lab.resources.sunprint_share_as_image
import dev.dimvlachos.lab.resources.sunprint_share_messages
import dev.dimvlachos.lab.resources.sunprint_share_n
import dev.dimvlachos.lab.resources.sunprint_share_the_print
import dev.dimvlachos.lab.resources.sunprint_slide_aside
import dev.dimvlachos.lab.resources.sunprint_sun_slider
import dev.dimvlachos.lab.resources.sunprint_swipe_to_rinse
import dev.dimvlachos.lab.resources.sunprint_tap_to_add
import dev.dimvlachos.lab.resources.sunprint_washes_white
import dev.dimvlachos.lab.resources.sunprint_your_print
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private const val LongestFrame = .15f
private const val Button = 48f
private const val Side = 14f
private const val ColumnSide = 10f
private val RollEasing = Easing { ease(it) }

// Takes no insets: the caller keeps it clear of the screen's edges.
@Composable
internal fun SunPrintChat(
    state: SunPrintState,
    contact: String,
    status: String,
    initials: String,
    date: String,
    modifier: Modifier = Modifier,
) {
    val dark = LabTheme.colors.isDark
    val colors = if (dark) SunPrintColors.Dark else SunPrintColors.Light
    BoxWithConstraints(modifier.fillMaxSize().background(colors.background).clipToBounds()) {
        val stage = SunPrintStage(maxWidth.value, maxHeight.value)
        Story(state, stage, colors, dark, contact, status, initials, date)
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

    val arts = rememberArts(state, letters, label, colors, dark)
    val scene = rememberScene(state, arts, colors, dark)
    val morph = remember(state) { BarMorph() }
    if (inspection) morph.snap(state)
    if (!inspection) FrameLoop(state, morph)
    BackSteps(state)

    var focused by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().stageGestures(state)) {
        Canvas(Modifier.fillMaxSize()) {
            state.frame
            state.revision
            if (state.stage == null) return@Canvas
            val story = state.story()
            val dp = density
            withTransform({ scale(dp, dp, Offset.Zero) }) {
                drawStory(state, story, scene, arts, colors, dark)
                drawInitials(state, story, face, colors)
                if (focused > 0) drawFocus(state, story, state.items[focused - 1], colors)
            }
        }
        state.revision
        if (state.stage != null) {
            Messages(state, onFocus = { focused = it })
            Header(state, stage, colors, family, reduced, contact, status)
            Bar(state, stage, morph, colors, family, reduced)
            SunSlider(state, stage)
            Said(state)
        }
    }
}

// A preview renders one frame only, so under inspection everything is baked at once.
@Composable
private fun <T : Any> baked(vararg keys: Any?, bake: () -> T?): T? {
    if (LocalInspectionMode.current) return remember(*keys) { bake() }
    val made by
        produceState<T?>(null, *keys) {
            withContext(Dispatchers.Default) { bake() }?.let { value = it }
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
): Map<Int, MessageArt> {
    val arts = remember(state, letters) { mutableStateMapOf<Int, MessageArt>() }
    fun bubble(item: SunPrintItem) =
        letters[item.index - 1]?.let { bubbleArt(it, item.mine, colors) }
    val fern = state.items.firstOrNull { it.fern }
    if (LocalInspectionMode.current) {
        remember(arts, label, colors) {
            arts[0] = dateArt(label, colors)
            state.items.forEach { item -> bubble(item)?.let { arts[item.index] = it } }
            fern?.let { arts[it.index] = fernArt(colors, dark) }
        }
    } else {
        LaunchedEffect(arts, label, colors) {
            arts[0] = dateArt(label, colors)
            // Glyphs are drawn on the main thread, so one message a frame.
            for (item in state.items) {
                if (item.fern) continue
                withFrameNanos {}
                bubble(item)?.let { arts[item.index] = it }
            }
            fern?.let {
                arts[it.index] = withContext(Dispatchers.Default) { fernArt(colors, dark) }
            }
        }
    }
    return arts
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

private data class PrintKey(val sun: Float, val covers: List<Float>)

private fun SunPrintState.printKey(): PrintKey? {
    frame
    if (laying.x < 1f || sun.x < SunReady || sun.moving || touched && rinse.x == 0f) return null
    val picked = items.filter { it.selected }
    if (picked.any { it.cover > 0f && it.cover < 1f }) return null
    return PrintKey(sun.x, items.map { if (it.selected) it.cover else 1f })
}

private class Scene(
    val paper: SunPrintPaperPainter?,
    val sky: SunPrintSkyPainter?,
    val simple: SunPrintSimplePainter?,
    val maps: LightMaps?,
    val sheet: SimpleSheet?,
    val patches: SimplePatches?,
    val print: Pair<PrintKey, ImageBitmap>?,
    val look: PaperLook?,
)

@Composable
private fun rememberScene(
    state: SunPrintState,
    arts: Map<Int, MessageArt>,
    colors: SunPrintColors,
    dark: Boolean,
): Scene {
    val paperShader = rememberPixelShader(PaperShaderSource)
    val skyShader = rememberPixelShader(SkyShaderSource)
    val shaded = paperShader != null && skyShader != null
    val sky =
        remember(skyShader, colors, shaded) {
            if (shaded) SunPrintSkyPainter(skyShader!!, colors) else null
        }
    state.revision
    val stage = state.stage
    val noise = baked(Unit) { bakeNoise() }
    val paper =
        remember(paperShader, noise, shaded) {
            if (shaded && noise != null) SunPrintPaperPainter(paperShader!!, noise) else null
        }
    val simple =
        remember(noise, shaded) {
            if (!shaded && noise != null) SunPrintSimplePainter(noise) else null
        }
    if (stage == null) return Scene(paper, sky, simple, null, null, null, null, null)

    val width = stage.paperWidth
    val height = stage.paperHeight
    val complete by remember(arts, state) { derivedStateOf { arts.size > state.items.size } }
    val laid = state.laidRevision
    val occluders =
        remember(laid, complete, width, height) {
            if (laid == 0 || !complete) null
            else state.items.mapNotNull { item -> occluder(item, arts.getValue(item.index)) }
        }
    val latest =
        baked(occluders, noise) {
            if (occluders == null || noise == null) null
            else bakeMaps(width, height, occluders, noise.copy())
        }
    val maps = latest?.takeIf { it.width == width && it.height == height }
    val inspection = LocalInspectionMode.current
    if (inspection) {
        remember(maps) {
            if (maps != null) {
                state.mapsBaked()
                state.step(1f)
            }
        }
    } else {
        LaunchedEffect(maps) { if (maps != null) state.mapsBaked() }
    }

    val sheet =
        baked(noise, width, height, shaded) {
            if (shaded || noise == null) null else bakeSimpleSheet(width, height, noise)
        }
    val patches =
        baked(maps, shaded) {
            if (shaded || maps == null) null else bakeSimplePatches(maps)
        }
    val look = remember(width, height) { PaperLook(width, height) }

    fun printOf(key: PrintKey, maps: LightMaps, noise: NoiseTile): Pair<PrintKey, ImageBitmap> {
        val washed = PaperLook(width, height)
        washed.sun = key.sun
        key.covers.forEachIndexed { i, cover -> washed.covers[i] = cover }
        return key to bakeSimplePrint(washed, maps, noise)
    }
    val print =
        if (inspection) {
            remember(maps, shaded) {
                val key = state.printKey()
                if (shaded || maps == null || noise == null || key == null) null
                else printOf(key, maps, noise)
            }
        } else {
            val made by
                produceState<Pair<PrintKey, ImageBitmap>?>(null, maps, shaded) {
                    if (shaded || maps == null || noise == null) return@produceState
                    snapshotFlow { state.printKey() }
                        .filterNotNull()
                        .distinctUntilChanged()
                        .collectLatest { key ->
                            value = withContext(Dispatchers.Default) { printOf(key, maps, noise) }
                        }
                }
            made
        }
    return Scene(paper, sky, simple, maps, sheet, patches?.takeIf { it.maps === maps }, print, look)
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

private fun DrawScope.drawStory(
    state: SunPrintState,
    story: Story,
    scene: Scene,
    arts: Map<Int, MessageArt>,
    colors: SunPrintColors,
    dark: Boolean,
) {
    if (state.laying.x > 0f) drawPaper(state, story, scene, dark)
    drawMessages(state, story, arts, dark)
    drawChecks(state, story, colors)
    drawSky(state, story, scene, colors)
}

private fun DrawScope.drawPaper(state: SunPrintState, story: Story, scene: Scene, dark: Boolean) {
    val look = scene.look ?: return
    val sheet = story.sheet
    val stage = story.stage
    look.take(state, story, dark)
    withTransform(
        {
            translate(sheet.x, sheet.y + sheet.off)
            scale(sheet.scale, sheet.scale, Offset.Zero)
            translate(-stage.paperWidth / 2f, -stage.paperHeight / 2f)
        },
    ) {
        val maps = scene.maps
        val paper = scene.paper
        val simple = scene.simple
        val mask = scene.sheet
        if (paper != null && maps != null) {
            with(paper) { paper(look, maps) }
        } else if (simple != null && mask != null && mask.width == look.width) {
            val print = scene.print?.takeIf { it.first == state.printKey() }?.second
            with(simple) { paper(look, mask, scene.patches, print) }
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

@Composable
private fun Messages(state: SunPrintState, onFocus: (Int) -> Unit) {
    val stage = state.stage ?: return
    state.revision
    val phase = state.phase
    val picking = phase == SunPrintPhase.Chat || phase == SunPrintPhase.Select
    if (!picking && phase != SunPrintPhase.Paper) return
    val leaveOut = stringResource(Res.string.sunprint_leave_out)
    val top = stage.head
    val density = LocalDensity.current.density
    val bottom = stage.height - stage.bar
    Box(
        Modifier.spot(
                left = { 0f },
                top = { top },
                size = { Size(stage.paperWidth, max(0f, bottom - top)) },
            )
            .semantics {
                if (picking) {
                    verticalScrollAxisRange =
                        ScrollAxisRange({ state.overflow - state.scroll }, { state.overflow })
                    scrollBy { _, y ->
                        state.scrollBy(y / density)
                        true
                    }
                }
            },
    ) {
        for (item in state.items) {
            if (!picking && (!item.selected || item.out)) continue
            val text = item.message.text.orEmpty()
            val label =
                if (picking) {
                    stringResource(Res.string.sunprint_message, item.message.author, text)
                } else {
                    stringResource(Res.string.sunprint_on_paper, text)
                }
            val way = if (item.mine) 1 else -1
            val press = { if (picking) state.toggle(item) else state.leaveOut(item, way) }
            val selected = item.selected
            Box(
                Modifier.at(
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
                        toggleableState = ToggleableState(selected)
                        onClick {
                            press()
                            true
                        }
                        if (!picking) {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction(leaveOut) {
                                        press()
                                        true
                                    },
                                )
                        }
                    },
            )
        }
    }
}

@Composable
private fun Header(
    state: SunPrintState,
    stage: SunPrintStage,
    colors: SunPrintColors,
    family: FontFamily,
    reduced: Boolean,
    contact: String,
    status: String,
) {
    state.revision
    val phase = state.phase
    val count = state.items.count { it.selected }
    val notice = state.notice
    val title =
        when (phase) {
            SunPrintPhase.Select ->
                if (count > 0) stringResource(Res.string.sunprint_selected, count)
                else stringResource(Res.string.sunprint_select_messages)
            SunPrintPhase.Paper ->
                if (state.ready) stringResource(Res.string.sunprint_swipe_to_rinse)
                else stringResource(Res.string.sunprint_drag_the_sun)
            SunPrintPhase.Rinse -> stringResource(Res.string.sunprint_rinsing)
            SunPrintPhase.Print -> stringResource(Res.string.sunprint_your_print)
            SunPrintPhase.Chat,
            SunPrintPhase.Leave -> contact
        }
    val subtitle =
        when (phase) {
            SunPrintPhase.Select ->
                if (notice == SunPrintNotice.SheetFull) {
                    stringResource(Res.string.sunprint_no_room)
                } else {
                    stringResource(Res.string.sunprint_tap_to_add)
                }
            SunPrintPhase.Paper -> stringResource(Res.string.sunprint_slide_aside)
            SunPrintPhase.Rinse -> stringResource(Res.string.sunprint_washes_white)
            SunPrintPhase.Print -> stringResource(Res.string.sunprint_pull_down)
            SunPrintPhase.Chat,
            SunPrintPhase.Leave -> status
        }
    val underSky by
        remember(state) {
            derivedStateOf {
                state.frame
                ease(state.laying.x * (1f - state.pulled.x)) > .3f
            }
        }
    val back = stringResource(Res.string.sunprint_back_to_chat)
    val goesBack = phase != SunPrintPhase.Chat && phase != SunPrintPhase.Leave
    Box(
        Modifier.offset(2.dp, 0.dp)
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

    fun laid() = state.laying.x * (1f - state.pulled.x)
    Box(
        Modifier.spot(
            left = {
                state.frame
                lerp(93f, 50f, ease(((laid() - .3f) / .5f).coerceIn(0f, 1f)))
            },
            top = { 0f },
            size = {
                state.frame
                Size(max(0f, stage.width - lerp(93f + 54f, 62f, ease(laid()))), stage.head)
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
                lineHeight = 24.sp,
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
                lineHeight = 18.sp,
            ),
            reduced,
            Modifier.padding(top = 24.dp),
        )
    }

    val picture = stringResource(Res.string.sunprint_share_messages)
    fun scale() = 1f - max(ease(state.picking.x), ease(state.laying.x * (1f - state.pulled.x)))
    val shown by
        remember(state) {
            derivedStateOf {
                state.frame
                scale() >= .02f
            }
        }
    if (shown) {
        Box(
            Modifier.offset((stage.width - 10f - Button).dp, 0.dp)
                .size(Button.dp)
                .graphicsLayer {
                    state.frame
                    val k = scale()
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(.5f, 20.dp.toPx() / size.height)
                }
                .then(
                    if (phase == SunPrintPhase.Chat) {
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
}

@Composable
private fun Rolling(
    text: String,
    style: TextStyle,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        text,
        modifier.clipToBounds(),
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                slideInVertically(tween(RollMs, easing = RollEasing)) { it } togetherWith
                    slideOutVertically(tween(RollMs, easing = RollEasing)) { -it }
            }
        },
    ) {
        BasicText(it, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val RollMs = 420

@Composable
private fun Said(state: SunPrintState) {
    fun text(index: Int) = state.items[index - 1].message.text.orEmpty()
    val said =
        when (val it = state.said) {
            null -> ""
            is SunPrintSaid.Selected -> stringResource(Res.string.sunprint_selected, it.count)
            SunPrintSaid.Cleared -> stringResource(Res.string.sunprint_said_cleared)
            SunPrintSaid.SheetFull -> stringResource(Res.string.sunprint_no_room)
            SunPrintSaid.SelectMessages -> stringResource(Res.string.sunprint_said_select_first)
            SunPrintSaid.Laid -> stringResource(Res.string.sunprint_said_laid)
            SunPrintSaid.SunFirst -> stringResource(Res.string.sunprint_said_sun_first)
            SunPrintSaid.SunMoving -> stringResource(Res.string.sunprint_said_sun_moving)
            SunPrintSaid.ReadyToRinse -> stringResource(Res.string.sunprint_swipe_to_rinse)
            SunPrintSaid.Rinsing -> stringResource(Res.string.sunprint_rinsing)
            SunPrintSaid.Printed -> stringResource(Res.string.sunprint_said_printed)
            SunPrintSaid.Back -> stringResource(Res.string.sunprint_back_to_chat)
            SunPrintSaid.InChat -> stringResource(Res.string.sunprint_said_in_chat)
            is SunPrintSaid.LeftOut ->
                stringResource(Res.string.sunprint_said_left_out, text(it.index))
            is SunPrintSaid.PutBack ->
                stringResource(Res.string.sunprint_said_put_back, text(it.index))
            SunPrintSaid.NothingLeft -> stringResource(Res.string.sunprint_said_nothing_left)
            SunPrintSaid.ShareFailed -> ""
        }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = said
        },
    )
}

@Composable
private fun SunSlider(state: SunPrintState, stage: SunPrintStage) {
    if (state.phase != SunPrintPhase.Paper) return
    val label = stringResource(Res.string.sunprint_sun_slider)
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

@Composable
private fun Bar(
    state: SunPrintState,
    stage: SunPrintStage,
    morph: BarMorph,
    colors: SunPrintColors,
    family: FontFamily,
    reduced: Boolean,
) {
    state.revision
    val phase = state.phase
    val count = state.items.count { it.selected }
    val wide = stage.wide
    Box(
        Modifier.spot(
                left = { if (wide) stage.paperWidth else 0f },
                top = { if (wide) stage.sky else stage.height - stage.bar },
                size = {
                    if (wide) Size(stage.column, stage.height - stage.sky)
                    else Size(stage.width, stage.bar)
                },
            )
            .background(colors.background),
    )
    val buttons = stage.column - 2f * ColumnSide
    val mainTop = if (wide) stage.height - Button - Side else stage.height - stage.bar + 5f
    fun gap() = min(10f, morph.left / 3f)

    val leftLabel =
        when (phase) {
            SunPrintPhase.Select -> stringResource(Res.string.sunprint_cancel)
            SunPrintPhase.Paper -> stringResource(Res.string.sunprint_put_back)
            else -> null
        }
    val leftShown by remember(morph) { derivedStateOf { morph.left >= 2f } }
    if (leftShown) {
        val enabled = phase == SunPrintPhase.Select || state.anyOut
        Box(
            Modifier.spot(
                    left = { if (wide) stage.paperWidth + ColumnSide else Side },
                    top = { if (wide) mainTop - gap() - morph.left else mainTop },
                    size = {
                        if (wide) Size(buttons, morph.left) else Size(morph.left, Button)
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

    val words =
        when (phase) {
            SunPrintPhase.Select -> stringResource(Res.string.sunprint_share_as_image)
            SunPrintPhase.Paper ->
                if (state.ready) stringResource(Res.string.sunprint_rinse)
                else stringResource(Res.string.sunprint_move_the_sun)
            SunPrintPhase.Rinse -> stringResource(Res.string.sunprint_rinse)
            SunPrintPhase.Print -> stringResource(Res.string.sunprint_share)
            SunPrintPhase.Chat,
            SunPrintPhase.Leave -> stringResource(Res.string.sunprint_message_button)
        }
    val mainLabel =
        when (phase) {
            SunPrintPhase.Select ->
                if (count > 0) stringResource(Res.string.sunprint_share_n, count)
                else stringResource(Res.string.sunprint_share_as_image)
            SunPrintPhase.Paper ->
                if (state.ready) stringResource(Res.string.sunprint_rinse_the_paper)
                else stringResource(Res.string.sunprint_move_sun_across)
            SunPrintPhase.Rinse -> stringResource(Res.string.sunprint_rinsing)
            SunPrintPhase.Print -> stringResource(Res.string.sunprint_share_the_print)
            SunPrintPhase.Chat,
            SunPrintPhase.Leave -> null
        }
    val filled by remember(morph) { derivedStateOf { morph.fill > .5f } }
    val enabled = phase != SunPrintPhase.Rinse && (phase != SunPrintPhase.Select || count > 0)
    Box(
        Modifier.spot(
                left = {
                    if (wide) stage.paperWidth + ColumnSide else Side + morph.left + gap()
                },
                top = { mainTop },
                size = {
                    if (wide) Size(buttons, Button)
                    else Size(max(0f, stage.width - 2f * Side - morph.left - gap()), Button)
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
                )
            }
            .then(
                if (mainLabel != null) {
                    Modifier.clickable(enabled = enabled, role = Role.Button) { state.main() }
                        .semantics {
                            contentDescription = mainLabel
                            if (!enabled) disabled()
                        }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Rolling(
            words,
            TextStyle(
                color = if (filled) colors.onAccent else colors.muted,
                fontFamily = family,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                textAlign = TextAlign.Center,
            ),
            reduced,
            Modifier.clearAndSetSemantics {},
        )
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
