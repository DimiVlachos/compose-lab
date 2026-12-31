package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.punchedcalendar_and
import dev.dimvlachos.lab.resources.punchedcalendar_clear_day
import dev.dimvlachos.lab.resources.punchedcalendar_clear_rule
import dev.dimvlachos.lab.resources.punchedcalendar_comma
import dev.dimvlachos.lab.resources.punchedcalendar_date
import dev.dimvlachos.lab.resources.punchedcalendar_dec
import dev.dimvlachos.lab.resources.punchedcalendar_every
import dev.dimvlachos.lab.resources.punchedcalendar_every_day
import dev.dimvlachos.lab.resources.punchedcalendar_every_other
import dev.dimvlachos.lab.resources.punchedcalendar_every_two_weeks
import dev.dimvlachos.lab.resources.punchedcalendar_every_week
import dev.dimvlachos.lab.resources.punchedcalendar_except
import dev.dimvlachos.lab.resources.punchedcalendar_feb
import dev.dimvlachos.lab.resources.punchedcalendar_fold
import dev.dimvlachos.lab.resources.punchedcalendar_fri
import dev.dimvlachos.lab.resources.punchedcalendar_friday
import dev.dimvlachos.lab.resources.punchedcalendar_from
import dev.dimvlachos.lab.resources.punchedcalendar_hint_fold_up
import dev.dimvlachos.lab.resources.punchedcalendar_hint_next_two_weeks
import dev.dimvlachos.lab.resources.punchedcalendar_hint_next_week
import dev.dimvlachos.lab.resources.punchedcalendar_hint_press_day
import dev.dimvlachos.lab.resources.punchedcalendar_hint_pull_down
import dev.dimvlachos.lab.resources.punchedcalendar_hint_tap_hole
import dev.dimvlachos.lab.resources.punchedcalendar_jan
import dev.dimvlachos.lab.resources.punchedcalendar_many_dates
import dev.dimvlachos.lab.resources.punchedcalendar_mon
import dev.dimvlachos.lab.resources.punchedcalendar_monday
import dev.dimvlachos.lab.resources.punchedcalendar_month
import dev.dimvlachos.lab.resources.punchedcalendar_move_to
import dev.dimvlachos.lab.resources.punchedcalendar_new_event
import dev.dimvlachos.lab.resources.punchedcalendar_no_repeat
import dev.dimvlachos.lab.resources.punchedcalendar_one_date
import dev.dimvlachos.lab.resources.punchedcalendar_page
import dev.dimvlachos.lab.resources.punchedcalendar_punch_day
import dev.dimvlachos.lab.resources.punchedcalendar_repeats
import dev.dimvlachos.lab.resources.punchedcalendar_said_already
import dev.dimvlachos.lab.resources.punchedcalendar_said_back
import dev.dimvlachos.lab.resources.punchedcalendar_said_folded
import dev.dimvlachos.lab.resources.punchedcalendar_said_saved
import dev.dimvlachos.lab.resources.punchedcalendar_said_skipped
import dev.dimvlachos.lab.resources.punchedcalendar_said_tall_folds
import dev.dimvlachos.lab.resources.punchedcalendar_said_week_folds
import dev.dimvlachos.lab.resources.punchedcalendar_sat
import dev.dimvlachos.lab.resources.punchedcalendar_saturday
import dev.dimvlachos.lab.resources.punchedcalendar_save
import dev.dimvlachos.lab.resources.punchedcalendar_saved
import dev.dimvlachos.lab.resources.punchedcalendar_several_at
import dev.dimvlachos.lab.resources.punchedcalendar_single
import dev.dimvlachos.lab.resources.punchedcalendar_skip_date
import dev.dimvlachos.lab.resources.punchedcalendar_sun
import dev.dimvlachos.lab.resources.punchedcalendar_sunday
import dev.dimvlachos.lab.resources.punchedcalendar_thu
import dev.dimvlachos.lab.resources.punchedcalendar_thursday
import dev.dimvlachos.lab.resources.punchedcalendar_tue
import dev.dimvlachos.lab.resources.punchedcalendar_tuesday
import dev.dimvlachos.lab.resources.punchedcalendar_unfold
import dev.dimvlachos.lab.resources.punchedcalendar_wed
import dev.dimvlachos.lab.resources.punchedcalendar_wednesday
import dev.dimvlachos.lab.resources.punchedcalendar_weekday_at
import dev.dimvlachos.lab.resources.punchedcalendar_year
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private const val PrintInMillis = 200
private const val ThumbMillis = 220
private const val SaveWidth = 74f
private const val FoldWidth = 84f
private const val FootGap = 10f
private const val StackReach = 120f

private class PageStrings(val words: CalendarWords, val print: PageText)

@Composable
private fun pageStrings(): PageStrings {
    val days =
        listOf(
                Res.string.punchedcalendar_sunday,
                Res.string.punchedcalendar_monday,
                Res.string.punchedcalendar_tuesday,
                Res.string.punchedcalendar_wednesday,
                Res.string.punchedcalendar_thursday,
                Res.string.punchedcalendar_friday,
                Res.string.punchedcalendar_saturday,
            )
            .map { stringResource(it) }
    val short =
        listOf(
                Res.string.punchedcalendar_sun,
                Res.string.punchedcalendar_mon,
                Res.string.punchedcalendar_tue,
                Res.string.punchedcalendar_wed,
                Res.string.punchedcalendar_thu,
                Res.string.punchedcalendar_fri,
                Res.string.punchedcalendar_sat,
            )
            .map { stringResource(it) }
    val months =
        listOf(
                Res.string.punchedcalendar_dec,
                Res.string.punchedcalendar_jan,
                Res.string.punchedcalendar_feb,
            )
            .map { stringResource(it) }
    val words =
        CalendarWords(
            days = days,
            shortDays = short,
            months = months,
            date = stringResource(Res.string.punchedcalendar_date),
            single = stringResource(Res.string.punchedcalendar_single),
            weekdayAt = stringResource(Res.string.punchedcalendar_weekday_at),
            severalAt = stringResource(Res.string.punchedcalendar_several_at),
            noRepeat = stringResource(Res.string.punchedcalendar_no_repeat),
            repeats = stringResource(Res.string.punchedcalendar_repeats),
            everyDay = stringResource(Res.string.punchedcalendar_every_day),
            every = stringResource(Res.string.punchedcalendar_every),
            everyOther = stringResource(Res.string.punchedcalendar_every_other),
            except = stringResource(Res.string.punchedcalendar_except),
            from = stringResource(Res.string.punchedcalendar_from),
            oneDate = stringResource(Res.string.punchedcalendar_one_date),
            manyDates = stringResource(Res.string.punchedcalendar_many_dates),
            comma = stringResource(Res.string.punchedcalendar_comma),
            and = stringResource(Res.string.punchedcalendar_and),
        )
    val print =
        PageText(
            stringResource(Res.string.punchedcalendar_month),
            stringResource(Res.string.punchedcalendar_year),
            short,
        )
    return remember(words, print.month, print.year) { PageStrings(words, print) }
}

private data class ArtKey(
    val width: Float,
    val height: Float,
    val insetLeft: Float,
    val insetRight: Float,
    val insetBottom: Float,
    val fontScale: Float,
    val density: Float,
    val dark: Boolean,
    val shaded: Boolean,
    val fonts: PunchedCalendarFonts,
    val print: PageText,
) {
    fun samePlace(other: ArtKey): Boolean =
        width == other.width &&
            height == other.height &&
            insetLeft == other.insetLeft &&
            insetRight == other.insetRight &&
            insetBottom == other.insetBottom &&
            density == other.density &&
            shaded == other.shaded
}

private class Art(
    val key: ArtKey,
    val colors: PunchedCalendarColors,
    val lit: PageArt?,
    val plain: PlainArt?,
)

private class Announcer {
    var said by mutableStateOf("")
    var pending = ""
    var sayings by mutableStateOf(0)

    fun say(sentence: String) {
        pending = sentence
        sayings++
    }
}

// `onTouch` hears of every finger, button and back gesture before `state` does.
@Composable
internal fun PunchedCalendarRepeat(
    state: PunchedCalendarState,
    title: String,
    time: String,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets(0),
    onTouch: () -> Unit = {},
) {
    val density = LocalDensity.current
    val capped = Density(density.density, min(density.fontScale, MaxFontScale))
    val direction = LocalLayoutDirection.current
    val colors = if (LabTheme.isDark) PunchedCalendarColors.Dark else PunchedCalendarColors.Light
    val reducedMotion = rememberReducedMotion()
    SideEffect { state.reducedMotion = reducedMotion }
    val touched by rememberUpdatedState(onTouch)

    CompositionLocalProvider(LocalDensity provides capped) {
        BoxWithConstraints(modifier) {
            val den = capped.density
            val width = maxWidth.value
            val height = maxHeight.value
            val insetLeft = insets.getLeft(density, direction) / den
            val insetRight = insets.getRight(density, direction) / den
            val insetBottom = insets.getBottom(density) / den
            val stage =
                remember(width, height, insetLeft, insetRight, insetBottom, capped.fontScale) {
                    CalendarStage(
                        width,
                        height,
                        insetLeft,
                        insetRight,
                        insetBottom,
                        capped.fontScale,
                    )
                }
            // Before anything reads it: the state has no positions until it has a stage.
            remember(state, stage) { state.resize(stage) }
            val strings = pageStrings()
            val fonts = punchedCalendarFonts()
            val announcer = remember { Announcer() }
            Announcements(state, announcer, strings.words, time)
            FrameLoop(state)
            BackToOpenPage(state, onTouch = { touched() })

            val shown =
                Page(state, stage, colors, strings.print, fonts, reducedMotion) { touched() }
            SwipeGuard(state, stage)
            PageSemantics(state, stage, strings.words, shown) { touched() }
            Words(state, stage, shown, fonts, strings.words, title, time, reducedMotion) {
                touched()
            }
            Controls(state, stage, shown, fonts, reducedMotion) { touched() }
            LiveRegion(announcer)
        }
    }
}

@Composable
private fun FrameLoop(state: PunchedCalendarState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (state.settled) {
                    snapshotFlow { state.settled }.first { !it }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the page.
                    val dt = if (last == 0L) 0f else (now - last) / 1e9f
                    last = now
                    state.step(dt)
                }
            }
        }
    }
}

@Composable
private fun BackToOpenPage(state: PunchedCalendarState, onTouch: () -> Unit) {
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.folded,
        onBackCancelled = { state.backCancelled() },
        onBackCompleted = {
            onTouch()
            state.backDone()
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
                state.backTo(it)
            }
    }
}

@Composable
private fun Page(
    state: PunchedCalendarState,
    stage: CalendarStage,
    colors: PunchedCalendarColors,
    print: PageText,
    fonts: PunchedCalendarFonts,
    reducedMotion: Boolean,
    onTouch: () -> Unit,
): PunchedCalendarColors {
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val lit = rememberLitPainter()
    val plain = remember { PlainPainter() }
    val art = rememberArt(stage, density, colors, lit != null, measurer, fonts, print)
    val cut = rememberCutPages(state, stage, art?.plain)
    val inspection = LocalInspectionMode.current
    val printShown = remember { mutableFloatStateOf(if (inspection) 1f else 0f) }
    LaunchedEffect(art != null) {
        if (art == null) return@LaunchedEffect
        if (reducedMotion) printShown.floatValue = 1f
        else {
            animate(printShown.floatValue, 1f, animationSpec = tween(PrintInMillis)) { value, _ ->
                printShown.floatValue = value
            }
        }
    }
    val drawn = art?.colors ?: colors
    val pixel = 1 / density
    Canvas(
        Modifier.fillMaxSize().pointerInput(state) {
            awaitPointerEventScope {
                val held = mutableSetOf<Long>()
                try {
                    while (true) {
                        for (change in awaitPointerEvent().changes) {
                            val id = change.id.value
                            val x = change.position.x / this@pointerInput.density
                            val y = change.position.y / this@pointerInput.density
                            when {
                                change.changedToDown() -> {
                                    onTouch()
                                    if (!state.stage.onSheet(x, y)) continue
                                    held += id
                                    state.down(x, y, id)
                                }
                                id !in held -> continue
                                change.changedToUpIgnoreConsumed() -> {
                                    held -= id
                                    // A cancelled pointer comes as a release already consumed.
                                    if (change.isConsumed) state.cancel(id) else state.up(x, y, id)
                                }
                                change.positionChanged() -> state.move(x, y, id)
                                else -> continue
                            }
                            change.consume()
                        }
                    }
                } finally {
                    held.forEach(state::cancel)
                }
            }
        },
    ) {
        // The state is plain data: this is what says it moved.
        state.frame
        val scene = state.scene
        scene.printShown = printShown.floatValue
        // Here and not behind the canvas, so it changes theme with the pictures.
        drawRect(drawn.background)
        scale(density, Offset.Zero) {
            if (lit != null) {
                with(lit) { draw(stage, scene, art?.lit, drawn, pixel) }
            } else {
                with(plain) { draw(stage, scene, art?.plain, drawn, pixel, cut.value) }
            }
        }
    }
    return drawn
}

// On its own, so that folding doesn't compose the whole page again.
@Composable
private fun SwipeGuard(state: PunchedCalendarState, stage: CalendarStage) {
    if (!state.stacked) return
    // A punch or a rub near the screen's edge is the page's, not the system's swipe back.
    val kept = stage.keptFromSwipes(state.stackedSet)
    Box(
        Modifier.absoluteOffset(kept.left.dp, kept.top.dp)
            .size(kept.width.dp, kept.height.dp)
            .keepSystemGesturesOff(),
    )
}

internal fun CalendarStage.keptFromSwipes(set: FoldSet): Rect {
    val top = stackTop(set) - 10
    return Rect(sheetLeft, top, sheetRight, top + min(stackBottom(set) + 8 - top, StackReach))
}

@Composable
private fun rememberArt(
    stage: CalendarStage,
    density: Float,
    colors: PunchedCalendarColors,
    shaded: Boolean,
    measurer: TextMeasurer,
    fonts: PunchedCalendarFonts,
    print: PageText,
): Art? {
    val key =
        ArtKey(
            stage.width,
            stage.height,
            stage.insetLeft,
            stage.insetRight,
            stage.insetBottom,
            stage.fontScale,
            density,
            colors.dark,
            shaded,
            fonts,
            print,
        )
    fun bake(): () -> Art {
        if (shaded) {
            val scale = min(density, MaxPrintScale)
            val ink = bakePageInk(stage, scale, measurer, fonts, print)
            return {
                Art(key, colors, PageArt(ink, scale, bakeTool(density), bakeDotSheet()), null)
            }
        }
        val pages = bakePlainPages(stage, density, measurer, fonts, print, colors)
        return { Art(key, colors, null, bakePlainArt(stage, density, pages, colors)) }
    }
    // A preview draws once and runs no effects.
    if (LocalInspectionMode.current) return remember(key) { bake()() }
    var art by remember { mutableStateOf<Art?>(null) }
    LaunchedEffect(key) {
        // A frame first, so the controls are there while the pictures are painted.
        withFrameNanos {}
        val paint = bake()
        art = withContext(Dispatchers.Default) { paint() }
    }
    // Pictures of another size don't fit the stage; in the old colours they stay until repainted.
    return art?.takeIf { it.key.samePlace(key) }
}

// The plain page's settled holes go into its paper, which saves a clip for them on every frame.
@Composable
private fun rememberCutPages(
    state: PunchedCalendarState,
    stage: CalendarStage,
    art: PlainArt?,
): State<CutPages?> {
    val cut =
        remember(art, stage.week, stage.header, stage.pageWidth) {
            mutableStateOf<CutPages?>(null)
        }
    LaunchedEffect(cut) {
        if (art == null) return@LaunchedEffect
        snapshotFlow {
            state.frame
            settledKey(state.scene.holes)
        }
            .collect {
                val down = settledHoles(state.scene.holes)
                cut.value =
                    if (down.all { it.isNaN() }) null
                    else withContext(Dispatchers.Default) { bakeCutPages(stage, art, down) }
            }
    }
    return cut
}

@Composable
private fun PageSemantics(
    state: PunchedCalendarState,
    stage: CalendarStage,
    words: CalendarWords,
    colors: PunchedCalendarColors,
    onTouch: () -> Unit,
) {
    val page =
        stringResource(
            Res.string.punchedcalendar_page,
            stringResource(Res.string.punchedcalendar_month),
            stringResource(Res.string.punchedcalendar_year),
        )
    val clear = stringResource(Res.string.punchedcalendar_clear_rule)
    val rule = state.rule
    Box(
        Modifier.absoluteOffset(stage.pageLeft.dp, stage.top.dp)
            .size(stage.pageWidth.dp, stage.header.dp)
            .semantics {
                contentDescription = page
                if (!rule.isEmpty) {
                    customActions =
                        listOf(
                            CustomAccessibilityAction(clear) {
                                onTouch()
                                state.clearRule()
                                true
                            },
                        )
                }
            },
    )
    val left = stage.pageLeft + PagePad
    val holes = state.holes.associateBy { it.cell.index }
    // Every day keeps its spot and only turns on and off, since composing them all at the end of
    // a fold drops frames.
    val stacked = state.stacked
    val top = stage.stackTop(state.stackedSet)
    for (day in 0 until January2027.Days) {
        val name = words.days[day]
        val punched = holes.keys.any { it % January2027.Days == day }
        val clearDay = stringResource(Res.string.punchedcalendar_clear_day, name)
        Spot(
            enabled = stacked,
            label = stringResource(Res.string.punchedcalendar_punch_day, name),
            x = left + day * stage.cellWidth,
            y = top,
            width = stage.cellWidth,
            height = stage.week,
            ring = colors.ink,
            actions =
                if (!punched) emptyList()
                else
                    listOf(
                        CustomAccessibilityAction(clearDay) {
                            onTouch()
                            state.clearDay(day)
                            true
                        },
                    ),
        ) {
            onTouch()
            state.punchDay(day)
        }
    }
    val open = state.open
    for (index in 0 until January2027.Cells) {
        val cell = CalendarCell.of(index)
        val hole = holes[index]
        val day = words.days[cell.day]
        val date = dateOf(cell, words)
        Spot(
            enabled = open && (hole != null || rule.isEmpty),
            label =
                stringResource(
                    if (hole != null) Res.string.punchedcalendar_skip_date
                    else Res.string.punchedcalendar_move_to,
                    day,
                    date,
                ),
            x = left + cell.day * stage.cellWidth,
            y = stage.y0 + cell.week * stage.week,
            width = stage.cellWidth,
            height = stage.week,
            ring = colors.ink,
            skipped = hole?.skipped,
        ) {
            onTouch()
            if (hole != null) state.toggleSkip(cell) else state.select(cell)
        }
    }
}

@Composable
private fun Spot(
    enabled: Boolean,
    label: String,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    ring: Color,
    skipped: Boolean? = null,
    actions: List<CustomAccessibilityAction> = emptyList(),
    act: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // No pointer input of its own, so a drag starts on the page as if nothing were here.
    val reach =
        Modifier.focusRing(interaction, ring)
            .onKeyEvent {
                val pressed =
                    it.type == KeyEventType.KeyUp &&
                        (it.key == Key.Enter ||
                            it.key == Key.NumPadEnter ||
                            it.key == Key.Spacebar ||
                            it.key == Key.DirectionCenter)
                if (pressed) act()
                pressed
            }
            .focusable(interactionSource = interaction)
            .semantics {
                contentDescription = label
                role = Role.Button
                skipped?.let { toggleableState = ToggleableState(it) }
                if (actions.isNotEmpty()) customActions = actions
                onClick {
                    act()
                    true
                }
            }
    Box(
        Modifier.absoluteOffset(x.dp, y.dp)
            .size(width.dp, height.dp)
            .then(if (enabled) reach else Modifier),
    )
}

@Composable
private fun Modifier.focusRing(interaction: InteractionSource, color: Color): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    val input = LocalInputModeManager.current
    return drawBehind {
        if (!focused || input.inputMode != InputMode.Keyboard) return@drawBehind
        drawRoundRect(color, cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun Words(
    state: PunchedCalendarState,
    stage: CalendarStage,
    colors: PunchedCalendarColors,
    fonts: PunchedCalendarFonts,
    words: CalendarWords,
    title: String,
    time: String,
    reducedMotion: Boolean,
    onTouch: () -> Unit,
) {
    val width = stage.textRight - stage.textLeft
    val footRight = footRight(stage)
    val line = TextLine * stage.fontScale
    BasicText(
        stringResource(Res.string.punchedcalendar_new_event),
        Modifier.absoluteOffset(stage.textLeft.dp, (stage.topBarTop + 12).dp),
        style = TextStyle(colors.muted, 14.sp, FontWeight.Bold, fontFamily = fonts.body),
        maxLines = 1,
    )
    SaveButton(state, stage, colors, fonts, reducedMotion, onTouch)
    BasicText(
        title,
        Modifier.absoluteOffset(stage.textLeft.dp, stage.titleTop.dp)
            .size(width.dp, (TitleLine * stage.fontScale).dp),
        style =
            TextStyle(
                colors.ink,
                25.sp,
                FontWeight.Bold,
                fontFamily = fonts.display,
                letterSpacing = (-.015f).em,
                lineHeight = TitleLine.sp,
            ),
        maxLines = 1,
    )
    val whenText = whenLine(state.rule, state.selected, time, words)
    RollingLine(
        whenText,
        TextStyle(colors.muted, 14.5f.sp, FontWeight.Medium, fontFamily = fonts.body),
        reducedMotion,
        Modifier.absoluteOffset(stage.textLeft.dp, stage.whenTop.dp).size(width.dp, line.dp),
    )
    val ruleStyle = TextStyle(colors.ink, 14.5f.sp, FontWeight.Bold, fontFamily = fonts.body)
    RollingLine(
        ruleSentence(state.rule, words, ruleFits(width, ruleStyle)),
        ruleStyle,
        reducedMotion,
        Modifier.absoluteOffset(stage.textLeft.dp, stage.ruleTop.dp).size(width.dp, line.dp),
    )
    val hint =
        stringResource(
            when (state.hint) {
                CalendarHint.FoldUp -> Res.string.punchedcalendar_hint_fold_up
                CalendarHint.TapHole -> Res.string.punchedcalendar_hint_tap_hole
                CalendarHint.PressDay -> Res.string.punchedcalendar_hint_press_day
                CalendarHint.PullDown -> Res.string.punchedcalendar_hint_pull_down
                CalendarHint.NextEveryWeek -> Res.string.punchedcalendar_hint_next_week
                CalendarHint.NextEveryOther -> Res.string.punchedcalendar_hint_next_two_weeks
            },
        )
    RollingLine(
        hint,
        TextStyle(colors.muted, 13.sp, FontWeight.Medium, fontFamily = fonts.body),
        reducedMotion,
        Modifier.absoluteOffset(stage.textLeft.dp, stage.hintTop.dp)
            .size((footRight - stage.textLeft).dp, line.dp),
        centered = true,
    )
}

@Composable
private fun ruleFits(width: Float, style: TextStyle): (String) -> Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return { sentence ->
        val layout = measurer.measure(sentence, style, softWrap = false, maxLines = 1)
        layout.size.width <= with(density) { width.dp.toPx() }
    }
}

private fun footRight(stage: CalendarStage): Float =
    if (stage.wide) stage.textRight else stage.textRight - 6

@Composable
private fun SaveButton(
    state: PunchedCalendarState,
    stage: CalendarStage,
    colors: PunchedCalendarColors,
    fonts: PunchedCalendarFonts,
    reducedMotion: Boolean,
    onTouch: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.absoluteOffset((stage.textRight - SaveWidth).dp, (stage.topBarTop - 2).dp)
            .size(SaveWidth.dp, FootHeight.dp)
            .focusRing(interaction, colors.ink)
            .clickable(interaction, indication = null, role = Role.Button) {
                onTouch()
                state.save()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(66.dp, 32.dp).drawBehind {
                drawRoundRect(colors.ink, cornerRadius = CornerRadius(16.dp.toPx()))
            },
        ) {
            RollingLine(
                stringResource(
                    if (state.saved) Res.string.punchedcalendar_saved
                    else Res.string.punchedcalendar_save,
                ),
                TextStyle(colors.background, 14.sp, FontWeight.Bold, fontFamily = fonts.body),
                reducedMotion,
                Modifier.absoluteOffset(y = 7.dp).size(66.dp, 18.dp),
                centered = true,
            )
        }
    }
}

private fun segmentsWidth(stage: CalendarStage): Float =
    footRight(stage) - stage.textLeft - FoldWidth - FootGap

internal fun CalendarStage.sizeButton(everyOther: Boolean): Offset =
    Offset(
        textLeft + segmentsWidth(this) * if (everyOther) .75f else .25f,
        footTop + FootHeight / 2,
    )

internal fun CalendarStage.foldButton(): Offset =
    Offset(footRight(this) - FoldWidth / 2, footTop + FootHeight / 2)

@Composable
private fun Controls(
    state: PunchedCalendarState,
    stage: CalendarStage,
    colors: PunchedCalendarColors,
    fonts: PunchedCalendarFonts,
    reducedMotion: Boolean,
    onTouch: () -> Unit,
) {
    val width = footRight(stage) - stage.textLeft
    val segments = segmentsWidth(stage)
    val thumb = remember { Animatable(if (state.everyOther) 1f else 0f) }
    LaunchedEffect(state.everyOther) {
        thumb.animateTo(
            if (state.everyOther) 1f else 0f,
            if (reducedMotion) snap() else tween(ThumbMillis),
        )
    }
    Row(
        Modifier.absoluteOffset(stage.textLeft.dp, stage.footTop.dp).size(width.dp, FootHeight.dp),
        horizontalArrangement = Arrangement.spacedBy(FootGap.dp),
    ) {
        Row(
            Modifier.width(segments.dp)
                .fillMaxHeight()
                .drawBehind {
                    val pill = 44.dp.toPx()
                    val top = (size.height - pill) / 2
                    val inset = 3.dp.toPx()
                    val half = size.width / 2 - inset
                    drawRoundRect(
                        colors.segment,
                        Offset(0f, top),
                        Size(size.width, pill),
                        CornerRadius(14.dp.toPx()),
                    )
                    drawRoundRect(
                        colors.selected,
                        Offset(inset + half * thumb.value, top + inset),
                        Size(half, pill - 2 * inset),
                        CornerRadius(11.dp.toPx()),
                    )
                }
                .selectableGroup(),
        ) {
            for (everyOther in listOf(false, true)) {
                val chosen = state.everyOther == everyOther
                val interaction = remember { MutableInteractionSource() }
                Label(
                    stringResource(
                        if (everyOther) Res.string.punchedcalendar_every_two_weeks
                        else Res.string.punchedcalendar_every_week,
                    ),
                    if (chosen) colors.ink else colors.segmentMuted,
                    fonts,
                    Modifier.width((segments / 2).dp)
                        .fillMaxHeight()
                        .focusRing(interaction, colors.ink)
                        .selectable(
                            selected = chosen,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton,
                        ) {
                            onTouch()
                            state.chooseEveryOther(everyOther)
                        },
                )
            }
        }
        val interaction = remember { MutableInteractionSource() }
        Label(
            stringResource(
                if (state.folded) Res.string.punchedcalendar_unfold
                else Res.string.punchedcalendar_fold,
            ),
            colors.ink,
            fonts,
            Modifier.width(FoldWidth.dp)
                .fillMaxHeight()
                .drawBehind {
                    val pill = 44.dp.toPx()
                    drawRoundRect(
                        colors.segment,
                        Offset(0f, (size.height - pill) / 2),
                        Size(size.width, pill),
                        CornerRadius(14.dp.toPx()),
                    )
                }
                .focusRing(interaction, colors.ink)
                .clickable(interaction, indication = null, role = Role.Button) {
                    onTouch()
                    state.toggleFold()
                },
        )
    }
}

@Composable
private fun Label(
    text: String,
    color: Color,
    fonts: PunchedCalendarFonts,
    modifier: Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        BasicText(
            text,
            Modifier.padding(horizontal = 6.dp),
            style =
                TextStyle(
                    color,
                    fontWeight = FontWeight.Bold,
                    fontFamily = fonts.body,
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.5f.sp),
        )
    }
}

@Composable
private fun Announcements(
    state: PunchedCalendarState,
    announcer: Announcer,
    words: CalendarWords,
    time: String,
) {
    val folded = stringResource(Res.string.punchedcalendar_said_folded)
    val tall = stringResource(Res.string.punchedcalendar_said_tall_folds)
    val weekly = stringResource(Res.string.punchedcalendar_said_week_folds)
    val skipped = stringResource(Res.string.punchedcalendar_said_skipped)
    val back = stringResource(Res.string.punchedcalendar_said_back)
    val already = stringResource(Res.string.punchedcalendar_said_already)
    val saved = stringResource(Res.string.punchedcalendar_said_saved)
    val say by
        rememberUpdatedState<(CalendarSpeech) -> Unit> { speech ->
            // The whole sentence: nothing has to fit on a line to be heard.
            fun sentence() = ruleSentence(state.rule, words) { true }
            announcer.say(
                when (speech) {
                    CalendarSpeech.Folded -> folded
                    CalendarSpeech.Rule -> sentence()
                    CalendarSpeech.When -> whenLine(state.rule, state.selected, time, words)
                    CalendarSpeech.Saved -> saved.fill(sentence())
                    is CalendarSpeech.Folds -> if (speech.everyOther) tall else weekly
                    is CalendarSpeech.Skip ->
                        (if (speech.skipped) skipped else back).fill(
                            words.days[speech.cell.day],
                            dateOf(speech.cell, words),
                        )
                    is CalendarSpeech.AlreadyPunched -> already.fill(words.days[speech.day])
                },
            )
        }
    SideEffect { state.onSpeech = { say(it) } }
}

@Composable
private fun LiveRegion(announcer: Announcer) {
    LaunchedEffect(announcer) {
        snapshotFlow { announcer.sayings }
            .collectLatest {
                if (it == 0) return@collectLatest
                // Emptied first, so the same words said twice are heard twice.
                announcer.said = ""
                delay(30)
                announcer.said = announcer.pending
            }
    }
    BasicText(
        announcer.said,
        Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = TextStyle(color = Color.Transparent),
    )
}
