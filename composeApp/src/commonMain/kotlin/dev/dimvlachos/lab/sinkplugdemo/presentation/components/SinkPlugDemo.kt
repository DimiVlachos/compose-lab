package dev.dimvlachos.lab.sinkplugdemo.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugField
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugFieldState
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugKept
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugSound
import dev.dimvlachos.lab.core.presentation.components.sinkplug.WidestField
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.demo.presentation.screen.takeOverOnTouch
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.sinkplug_all
import dev.dimvlachos.lab.resources.sinkplug_count
import dev.dimvlachos.lab.resources.sinkplug_title
import dev.dimvlachos.lab.resources.sinkplug_undo
import dev.dimvlachos.lab.resources.young_serif_regular
import dev.dimvlachos.lab.sinkplugdemo.PaintColors
import dev.dimvlachos.lab.sinkplugdemo.SinkPlugDemos
import dev.dimvlachos.lab.sinkplugdemo.SinkPlugHand
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal const val SearchAtFirst = "sea glass"

// Under this the title makes way for the field, as with the keyboard up on a phone on its side.
private const val ShortStage = 170
private const val TitleHeight = 44
private const val TitleGap = 8
private const val FieldTop = 4
private const val CountGap = 4
private const val FieldSide = 16

// The water's level moving this fast, in whole basins a second, sounds at full.
private const val LoudestFlow = 1.5f

private val Kept = SinkPlugKept()

private val Clips =
    setOf(
        Sound.SinkPlugPop,
        Sound.SinkPlugSeat,
        Sound.SinkPlugDrop,
        Sound.SinkPlugGurgle,
        Sound.SinkPlugRun,
    )

@Composable
internal fun SinkPlugDemo(
    state: DemoState,
    field: SinkPlugFieldState = remember { SinkPlugFieldState(SearchAtFirst) },
    sounds: SoundPlayer = rememberSoundPlayer(Clips),
) {
    val colors = if (LabTheme.isDark) SinkPlugColors.Dark else SinkPlugColors.Light
    val reducedMotion = rememberReducedMotion()
    val hand = remember(field, state) { SinkPlugHand(field.plug, state) }
    val matching =
        remember(field) {
            derivedStateOf { PaintColors.matching(field.field.text.toString()) }
        }
    Voice(field, sounds)

    DisposableEffect(state, hand) {
        state.setControlTapHandler {
            if (!state.replay && !state.recording) return@setControlTapHandler
            try {
                if (it == SinkPlugDemos.Tour) hand.play()
            } catch (e: CancellationException) {
                hand.stop()
                throw e
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            hand.stop()
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    var fieldAt by remember { mutableStateOf(IntOffset.Zero) }
    val touch = LabTheme.colors.touch
    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.screen).takeOverOnTouch(state.replay) {
            hand.stop()
            state.endReplay()
        },
    ) {
        // Judged before the keyboard takes its part, so opening it never rearranges the stage.
        val wide = isWideStage(maxWidth, maxHeight)
        val insets = demoInsets(state).union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
        ) {
            Layout(
                contents =
                    listOf(
                        { Title(colors) },
                        {
                            SinkPlugField(
                                field,
                                kept = Kept,
                                reducedMotion = reducedMotion,
                            )
                        },
                        { Count(field, matching, colors, reducedMotion) },
                        {
                            PaintResults(matching, colors, reducedMotion) {
                                insets.getBottom(this)
                            }
                        },
                    ),
                modifier = Modifier.fillMaxSize(),
            ) { (titles, fields, counts, lists), constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val clear = height - insets.getBottom(this)
                val column =
                    if (wide) min((WidestField + 2 * FieldSide).dp.roundToPx(), width / 2)
                    else min((WidestField + 2 * FieldSide).dp.roundToPx(), width)
                val left = if (wide) 0 else (width - column) / 2
                val loose = Constraints(maxWidth = column)
                val title = titles.first().measure(loose)
                val input =
                    fields
                        .first()
                        .measure(
                            Constraints.fixedWidth(max(column - 2 * FieldSide.dp.roundToPx(), 0)),
                        )
                val count = counts.first().measure(Constraints.fixedWidth(column))
                val under = input.height + CountGap.dp.roundToPx() + count.height
                val titled =
                    clear >= ShortStage.dp.roundToPx() &&
                        title.height + TitleGap.dp.roundToPx() + under <= clear
                val inputTop =
                    if (titled) title.height + TitleGap.dp.roundToPx() else FieldTop.dp.roundToPx()
                val countTop = inputTop + input.height + CountGap.dp.roundToPx()
                val listLeft = if (wide) column else left
                val listTop = if (wide) 0 else countTop + count.height
                val list =
                    lists
                        .first()
                        .measure(
                            Constraints.fixed(
                                if (wide) width - column else column,
                                max(height - listTop, 0),
                            ),
                        )
                // The columns change sides with the reading direction; the basin does not mirror.
                fun across(x: Int, w: Int) =
                    if (layoutDirection == LayoutDirection.Rtl) width - x - w else x
                layout(width, height) {
                    if (titled) title.place(across(left, title.width), 0)
                    val at =
                        IntOffset(
                            across(left, column) + FieldSide.dp.roundToPx(),
                            inputTop,
                        )
                    fieldAt = at
                    input.place(at)
                    count.place(across(left, column), countTop)
                    list.place(across(listLeft, list.width), listTop)
                }
            }
            Canvas(Modifier.matchParentSize()) {
                val shown = hand.shown
                if (shown <= 0f) return@Canvas
                val at = Offset(fieldAt.x.toFloat(), fieldAt.y.toFloat()) + hand.at * density
                val pressed = if (hand.down) .82f else 1f
                scale(pressed, pressed, pivot = at) { drawTouch(touch, at, shown) }
            }
        }
    }
}

@Composable
private fun Title(colors: SinkPlugColors) {
    Box(
        Modifier.heightIn(min = TitleHeight.dp).padding(start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            stringResource(Res.string.sinkplug_title),
            style =
                TextStyle(
                    color = colors.ink,
                    fontFamily = FontFamily(Font(Res.font.young_serif_regular)),
                    fontSize = 25.sp,
                ),
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
        )
    }
}

@Composable
private fun Count(
    field: SinkPlugFieldState,
    matching: State<List<Int>>,
    colors: SinkPlugColors,
    reducedMotion: Boolean,
) {
    val all = PaintColors.all.size
    val counts =
        List(all + 1) { pluralStringResource(Res.plurals.sinkplug_count, it, it) } +
            stringResource(Res.string.sinkplug_all, all)
    Row(
        Modifier.padding(start = 20.dp, end = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneOf(
            counts,
            TextStyle(
                color = colors.muted,
                fontFamily = FontFamily(Font(Res.font.instrument_sans_medium, FontWeight.Medium)),
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            ),
            Modifier.weight(1f),
        ) {
            if (field.field.text.isBlank()) counts.lastIndex else matching.value.size
        }
        Undo(field, colors, reducedMotion)
    }
}

// Every text there can be, laid out beforehand, so that going from one to another only draws.
@Composable
private fun OneOf(
    texts: List<String>,
    style: TextStyle,
    modifier: Modifier,
    shown: () -> Int,
) {
    val measurer = rememberTextMeasurer(cacheSize = texts.size)
    var laid by remember { mutableStateOf(emptyList<TextLayoutResult>()) }
    Spacer(
        modifier
            .semantics { text = AnnotatedString(texts[shown()]) }
            .layout { measurable, constraints ->
                val room = Constraints(constraints.minWidth, constraints.maxWidth)
                val lines = texts.map { measurer.measure(it, style, constraints = room) }
                laid = lines
                val width = constraints.constrainWidth(lines.maxOf { it.size.width })
                val height = constraints.constrainHeight(lines.maxOf { it.size.height })
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            }
            .drawBehind {
                val line = laid[shown()]
                drawText(line, topLeft = Offset(0f, (size.height - line.size.height) / 2f))
            },
    )
}

@Composable
private fun Undo(field: SinkPlugFieldState, colors: SinkPlugColors, reducedMotion: Boolean) {
    val plug = field.plug
    val shown =
        remember(plug) {
            val there = Snapshot.withoutReadObservation { plug.canBringBack }
            Animatable(if (there) 1f else 0f)
        }
    LaunchedEffect(plug, reducedMotion) {
        snapshotFlow { plug.canBringBack }
            .collectLatest {
                shown.animateTo(if (it) 1f else 0f, tween(if (reducedMotion) 0 else 200))
            }
    }
    // Always there: composing it as the plug is tapped would make that frame late.
    Box(
        Modifier.graphicsLayer {
                alpha = shown.value
                translationY = (1f - shown.value) * 8.dp.toPx()
            }
            .semantics { if (!plug.canBringBack) hideFromAccessibility() }
            .focusProperties { canFocus = plug.canBringBack }
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button) { if (plug.canBringBack) plug.bringBack() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            stringResource(Res.string.sinkplug_undo),
            style =
                TextStyle(
                    color = colors.link,
                    fontFamily = FontFamily(Font(Res.font.instrument_sans_bold, FontWeight.Bold)),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                ),
            maxLines = 1,
        )
    }
}

@Composable
private fun Voice(field: SinkPlugFieldState, sounds: SoundPlayer) {
    DisposableEffect(field, sounds) {
        field.onSound = {
            when (it) {
                SinkPlugSound.Pop -> sounds.play(Sound.SinkPlugPop)
                SinkPlugSound.Seat -> sounds.play(Sound.SinkPlugSeat)
                // No two drops alike.
                SinkPlugSound.Drop ->
                    sounds.play(Sound.SinkPlugDrop, rate = .85f + .3f * Random.nextFloat())
                SinkPlugSound.Gurgle -> sounds.play(Sound.SinkPlugGurgle)
            }
        }
        onDispose { field.onSound = {} }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(field, sounds, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var running: SoundLoop? = null
            try {
                snapshotFlow {
                    field.plug.picture
                    (min(field.plug.flow / LoudestFlow, 1f) * 50).roundToInt() / 50f
                }
                    .collect { volume ->
                        if (volume <= 0f) {
                            running?.stop()
                            running = null
                        } else {
                            val loop = running ?: sounds.loop(Sound.SinkPlugRun, volume)
                            loop.setVolume(volume)
                            running = loop
                        }
                    }
            } finally {
                running?.stop()
            }
        }
    }
}
