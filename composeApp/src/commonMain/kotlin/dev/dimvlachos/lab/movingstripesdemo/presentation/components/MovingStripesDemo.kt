package dev.dimvlachos.lab.movingstripesdemo.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.components.movingstripes.MovingStripesPreview
import dev.dimvlachos.lab.core.presentation.components.movingstripes.MovingStripesState
import dev.dimvlachos.lab.core.presentation.components.movingstripes.StripeBandPadDp
import dev.dimvlachos.lab.core.presentation.components.movingstripes.StripeGrid
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.MovingStripesColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.movingstripesdemo.BiscuitClip
import dev.dimvlachos.lab.movingstripesdemo.MovingStripesHand
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.archivo_extrabold
import dev.dimvlachos.lab.resources.movingstripes_app
import dev.dimvlachos.lab.resources.movingstripes_initials
import dev.dimvlachos.lab.resources.movingstripes_next_1
import dev.dimvlachos.lab.resources.movingstripes_next_1_by
import dev.dimvlachos.lab.resources.movingstripes_next_2
import dev.dimvlachos.lab.resources.movingstripes_next_2_by
import dev.dimvlachos.lab.resources.movingstripes_next_3
import dev.dimvlachos.lab.resources.movingstripes_next_3_by
import dev.dimvlachos.lab.resources.movingstripes_play
import dev.dimvlachos.lab.resources.movingstripes_slide_off
import dev.dimvlachos.lab.resources.movingstripes_tab_explore
import dev.dimvlachos.lab.resources.movingstripes_tab_home
import dev.dimvlachos.lab.resources.movingstripes_tab_library
import dev.dimvlachos.lab.resources.movingstripes_tab_you
import dev.dimvlachos.lab.resources.movingstripes_up_next
import dev.dimvlachos.lab.resources.movingstripes_video_by
import dev.dimvlachos.lab.resources.movingstripes_video_title
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberMovingStripes(): MovingStripesState = remember {
    KeptSheet.take() ?: MovingStripesState().also { KeptSheet.keep(it) }
}

// Watch starts the demo afresh, and weaving the picture again would leave the band empty for its
// first moments. So the next run takes over the state and its bitmaps, the sheet back at home.
private object KeptSheet {
    private var state: MovingStripesState? = null
    private var pictures: Pair<Float, List<ImageBitmap>>? = null

    fun take(): MovingStripesState? = state?.also { it.reset() }

    fun keep(state: MovingStripesState) {
        this.state = state
    }

    fun pictures(density: Float, paint: () -> List<ImageBitmap>): List<ImageBitmap> =
        pictures?.takeIf { it.first == density }?.second
            ?: paint().also { pictures = density to it }
}

private val PictureTop = 61.dp

@Composable
internal fun MovingStripesDemo(
    state: DemoState,
    sheet: MovingStripesState = rememberMovingStripes(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val hand = remember(sheet) { MovingStripesHand(sheet) }
    // The script's steps take turns: each waits for the sheet the one before it left moving.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // A key or a screen reader ends the replay but not the script: its later steps
                // still arrive.
                if (!state.replay && !state.recording) return@withLock
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
            }
        }
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }
    val takeOver = {
        hand.stop()
        if (state.replay) state.endReplay()
    }

    val dark = LabTheme.isDark
    val colors = if (dark) MovingStripesColors.Dark else MovingStripesColors.Light
    val touch = LabTheme.colors.touch
    val density = LocalDensity.current
    val insets = demoInsets(state)
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(insets)
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        val stageWidth = maxWidth
        val stageHeight = maxHeight
        val wide = isWideStage(stageWidth, stageHeight)
        val pictureWidth = if (wide) stageWidth * .58f else stageWidth
        val grid =
            remember(pictureWidth, stageHeight, density) {
                with(density) {
                    StripeGrid(pictureWidth.roundToPx(), stageHeight.roundToPx(), density.density)
                }
            }
        val pictureHeight = with(density) { (grid.ph * grid.q).toDp() }
        hand.stageHeight = stageHeight.value
        hand.picture =
            Rect(
                0f,
                PictureTop.value,
                pictureWidth.value,
                (PictureTop + pictureHeight).value,
            )

        TopBar(colors)
        val textTop = if (wide) PictureTop else PictureTop + pictureHeight
        Column(
            Modifier.offset(x = if (wide) pictureWidth else 0.dp, y = textTop)
                .width(if (wide) stageWidth - pictureWidth else stageWidth)
                .height((stageHeight - textTop).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (!wide) Spacer(Modifier.height(18.dp))
            VideoInfo(
                sheet,
                colors,
                onPlay = {
                    takeOver()
                    sheet.toggle()
                },
                onSlideOff = {
                    takeOver()
                    sheet.slideOff()
                },
                onSlideOffPlaced = { centre ->
                    hand.slideOffButton = (centre - origin) / density.density
                },
            )
            UpNext(colors)
            Spacer(Modifier.height(TabBarHeight))
        }
        TabBar(colors, Modifier.align(Alignment.BottomCenter))
        Box(
            Modifier.fillMaxSize().drawBehind {
                // The page's colour runs on behind the system bars and the cutout.
                val left = insets.getLeft(this, layoutDirection)
                val right = insets.getRight(this, layoutDirection)
                drawRect(
                    colors.pageDim,
                    topLeft = Offset(-left.toFloat(), 0f),
                    size = Size(size.width + left + right, size.height + insets.getBottom(this)),
                    alpha = sheet.cover,
                )
            },
        )
        MovingStripesPreview(
            state = sheet,
            clip = BiscuitClip,
            grid = grid,
            dark = dark,
            onTouch = takeOver,
            modifier = Modifier.offset(y = PictureTop - StripeBandPadDp.dp),
            reducedMotion = reducedMotion,
        )
        val fingerAlpha by animateFloatAsState(if (hand.shown) 1f else 0f, tween(200))
        val fingerSize by animateFloatAsState(if (hand.down) .82f else 1f, tween(120))
        Canvas(Modifier.fillMaxSize()) {
            if (fingerAlpha <= 0f) return@Canvas
            val at = hand.at * this.density
            scale(fingerSize, fingerSize, pivot = at) { drawTouch(touch, at, fingerAlpha) }
        }
    }
}

private fun style(
    color: Color,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    lineHeight: TextUnit = size * 1.35f,
) = TextStyle(color = color, fontSize = size, fontWeight = weight, lineHeight = lineHeight)

@Composable
private fun Glyph(
    path: String,
    color: Color,
    size: Dp,
    viewBox: Float = 24f,
    fill: Boolean = false,
) {
    val shape = remember(path) { PathParser().parsePathString(path).toPath() }
    val drawStyle: DrawStyle =
        if (fill) Fill else Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    Canvas(Modifier.size(size)) {
        val k = this.size.width / viewBox
        scale(k, k, pivot = Offset.Zero) { drawPath(shape, color, style = drawStyle) }
    }
}

@Composable
private fun TopBar(colors: MovingStripesColors) {
    val archivo = FontFamily(Font(Res.font.archivo_extrabold, FontWeight.ExtraBold))
    Row(
        Modifier.offset(y = 8.dp).fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            stringResource(Res.string.movingstripes_app),
            style =
                style(colors.ink, 20.sp, FontWeight.ExtraBold)
                    .copy(fontFamily = archivo, letterSpacing = (-.2f).sp),
            modifier = Modifier.weight(1f),
        )
        Glyph(SearchPath, colors.ink, 22.dp)
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(MovingStripesColors.Avatar),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                stringResource(Res.string.movingstripes_initials),
                style = style(MovingStripesColors.AvatarInk, 12.sp, FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun VideoInfo(
    sheet: MovingStripesState,
    colors: MovingStripesColors,
    onPlay: () -> Unit,
    onSlideOff: () -> Unit,
    onSlideOffPlaced: (Offset) -> Unit,
) {
    Column(Modifier.heightIn(min = 112.dp)) {
        BasicText(
            stringResource(Res.string.movingstripes_video_title),
            style = style(colors.ink, 17.sp, FontWeight.Bold, lineHeight = 21.sp),
        )
        BasicText(
            stringResource(Res.string.movingstripes_video_by),
            style = style(colors.muted, 13.sp),
            modifier = Modifier.padding(top = 3.dp),
        )
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pill(colors.accent, onPlay, Modifier, start = 14.dp) {
                Glyph(PlayPath, colors.accentInk, 18.dp, viewBox = 18f, fill = true)
                PillText(Res.string.movingstripes_play, colors.accentInk)
            }
            Pill(
                colors.chip,
                onSlideOff,
                Modifier.onGloballyPositioned {
                        onSlideOffPlaced(
                            it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f),
                        )
                    }
                    // Faint until there is a sheet to slide off.
                    .graphicsLayer {
                        alpha = .45f + .55f * (sheet.travel / 3).coerceIn(0f, 1f)
                    },
            ) {
                PillText(Res.string.movingstripes_slide_off, colors.ink)
            }
        }
    }
}

@Composable
private fun Pill(
    background: Color,
    onClick: () -> Unit,
    modifier: Modifier,
    start: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(background)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = start, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun PillText(text: StringResource, color: Color) {
    BasicText(stringResource(text), style = style(color, 14.sp, FontWeight.SemiBold))
}

private val NextVideos =
    listOf(
        Res.string.movingstripes_next_1 to Res.string.movingstripes_next_1_by,
        Res.string.movingstripes_next_2 to Res.string.movingstripes_next_2_by,
        Res.string.movingstripes_next_3 to Res.string.movingstripes_next_3_by,
    )

@Composable
private fun UpNext(colors: MovingStripesColors) {
    val density = LocalDensity.current.density
    val pictures =
        remember(density) {
            KeptSheet.pictures(density) {
                List(BiscuitClip.ThumbnailCount) { index ->
                    val canvas =
                        Canvas2D.create(
                            (BiscuitClip.ThumbnailWidth * density).roundToInt(),
                            (BiscuitClip.ThumbnailHeight * density).roundToInt(),
                        )
                    canvas.scale(density, density)
                    BiscuitClip.thumbnail(canvas, index)
                    canvas.bitmap.also { it.freeze() }
                }
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(
            stringResource(Res.string.movingstripes_up_next),
            style = style(colors.ink, 14.sp, FontWeight.Bold),
        )
        NextVideos.forEachIndexed { index, (title, by) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    bitmap = pictures[index],
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier =
                        Modifier.size(
                                BiscuitClip.ThumbnailWidth.dp,
                                BiscuitClip.ThumbnailHeight.dp,
                            )
                            .clip(RoundedCornerShape(8.dp)),
                )
                Column {
                    BasicText(
                        stringResource(title),
                        style =
                            style(colors.ink, 13.5.sp, FontWeight.SemiBold, lineHeight = 17.5.sp),
                    )
                    BasicText(
                        stringResource(by),
                        style = style(colors.muted, 12.sp),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

private val TabBarHeight = 72.dp

private val Tabs =
    listOf(
        Res.string.movingstripes_tab_home to "M4 11 12 4l8 7v9H4z",
        Res.string.movingstripes_tab_explore to
            "M4 12a8 8 0 1 0 16 0a8 8 0 1 0-16 0M15 9l-2 4-4 2 2-4z",
        Res.string.movingstripes_tab_library to
            "M7 5h10a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3zM4 10h16",
        Res.string.movingstripes_tab_you to
            "M8 8.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4.5 20c1-4 4-5.5 7.5-5.5s6.5 1.5 7.5 5.5",
    )

private const val SearchPath = "M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0M15.5 15.5 21 21"

private const val PlayPath =
    "M4.5 2.6v12.8a.8.8 0 0 0 1.2.7l10-6.4a.8.8 0 0 0 0-1.4l-10-6.4a.8.8 0 0 0-1.2.7Z"

@Composable
private fun TabBar(colors: MovingStripesColors, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(TabBarHeight)
            .background(colors.background)
            .drawBehind { drawRect(colors.line, size = size.copy(height = 1.dp.toPx())) }
            .padding(top = 9.dp),
    ) {
        Tabs.forEachIndexed { index, (name, path) ->
            val on = index == 0
            val color = if (on) colors.accent else colors.muted
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Glyph(path, color, 21.dp)
                BasicText(
                    stringResource(name),
                    style =
                        style(color, 11.sp, if (on) FontWeight(650) else FontWeight.Normal)
                            .copy(textAlign = TextAlign.Center),
                )
            }
        }
    }
}
