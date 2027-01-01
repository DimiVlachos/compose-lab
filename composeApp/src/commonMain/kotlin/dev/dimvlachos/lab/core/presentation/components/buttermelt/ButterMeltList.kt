package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.buttermelt_back
import dev.dimvlachos.lab.resources.buttermelt_delete
import dev.dimvlachos.lab.resources.buttermelt_deleted
import dev.dimvlachos.lab.resources.buttermelt_empty
import dev.dimvlachos.lab.resources.buttermelt_gone
import dev.dimvlachos.lab.resources.buttermelt_list
import dev.dimvlachos.lab.resources.buttermelt_paused
import dev.dimvlachos.lab.resources.buttermelt_restore
import dev.dimvlachos.lab.resources.buttermelt_restored
import dev.dimvlachos.lab.resources.buttermelt_saved
import dev.dimvlachos.lab.resources.buttermelt_status_deleted
import dev.dimvlachos.lab.resources.buttermelt_title
import dev.dimvlachos.lab.resources.buttermelt_undo
import dev.dimvlachos.lab.resources.buttermelt_undo_name
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.stringResource

internal const val ButterNameSlot = "{name}"

private const val LifeMs = 6000L

internal class ButterMeltText(
    val words: ButterWords,
    val list: String,
    val delete: String,
    val undo: String,
    val deleted: String,
    val back: String,
    val gone: String,
    val empty: String,
    val restore: String,
    val restored: String,
)

@Composable
internal fun rememberButterMeltText(recipes: Int): ButterMeltText {
    val words =
        ButterWords(
            stringResource(Res.string.buttermelt_title),
            List(recipes + 1) { stringResource(Res.string.buttermelt_saved, it) },
            stringResource(Res.string.buttermelt_undo),
            stringResource(Res.string.buttermelt_status_deleted),
            stringResource(Res.string.buttermelt_paused),
        )
    val list = stringResource(Res.string.buttermelt_list)
    val delete = stringResource(Res.string.buttermelt_delete)
    val undo = stringResource(Res.string.buttermelt_undo_name, ButterNameSlot)
    val deleted = stringResource(Res.string.buttermelt_deleted, ButterNameSlot)
    val back = stringResource(Res.string.buttermelt_back, ButterNameSlot)
    val gone = stringResource(Res.string.buttermelt_gone, ButterNameSlot)
    val empty = stringResource(Res.string.buttermelt_empty)
    val restore = stringResource(Res.string.buttermelt_restore)
    val restored = stringResource(Res.string.buttermelt_restored, recipes)
    // Made once for the strings, so the pictures of the writing aren't made again.
    return remember(
        words.title,
        words.saved,
        words.undo,
        words.deleted,
        words.paused,
        list,
        delete,
        undo,
        deleted,
        back,
        gone,
        empty,
        restore,
        restored,
    ) {
        ButterMeltText(words, list, delete, undo, deleted, back, gone, empty, restore, restored)
    }
}

// Until a row's picture is made the one before it serves, so a turn or a theme change blanks none.
internal class ButterPictures(
    private var before: ButterPictures?,
    rows: Int,
    private val shoot: (ButterRow) -> ButterRowShot,
) {
    private val made = arrayOfNulls<ButterRowArt>(rows)
    private val making = Mutex()

    init {
        before?.before = null
    }

    operator fun get(row: ButterRow): ButterRowArt =
        made[row.index]
            ?: before?.made?.get(row.index)
            ?: butterFinishRow(shoot(row)).also { made[row.index] = it }

    suspend fun prepare(rows: List<ButterRow>) = making.withLock {
        for (row in rows) {
            if (made[row.index] != null) continue
            val shot = shoot(row)
            val art = withContext(Dispatchers.Default) { butterFinishRow(shot) }
            if (made[row.index] == null) made[row.index] = art
            yield()
        }
        before = null
    }
}

internal fun ButterMeltState.butterToPrepare(): List<ButterRow> {
    val layout = layout ?: return emptyList()
    val inView = rows.filter {
        !it.gone && rowTop(it) < layout.height && rowTop(it) + layout.rowHeight > layout.listTop
    }
    return (bodies.map { it.row } + inView).distinct()
}

@Composable
internal fun ButterMeltList(
    state: ButterMeltState,
    text: ButterMeltText,
    colors: ButterMeltColors,
    modifier: Modifier = Modifier,
    kept: ButterMeltKept = rememberButterMeltKept(),
    insets: WindowInsets = WindowInsets(0),
    reducedMotion: Boolean = rememberReducedMotion(),
    onSound: (ButterSound) -> Unit = {},
    onTouch: () -> Unit = {},
) {
    // Everything is drawn left to right in any language, so its nodes are placed that way too.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        ButterStage(
            state,
            text,
            colors,
            modifier,
            kept,
            insets,
            reducedMotion,
            onSound,
            onTouch,
        )
    }
}

@Composable
private fun ButterStage(
    state: ButterMeltState,
    text: ButterMeltText,
    colors: ButterMeltColors,
    modifier: Modifier,
    kept: ButterMeltKept,
    insets: WindowInsets,
    reducedMotion: Boolean,
    onSound: (ButterSound) -> Unit,
    onTouch: () -> Unit,
) {
    val density = LocalDensity.current
    val foot = insets.getBottom(density) / density.density
    val fonts = rememberButterFonts()
    val measurer = rememberTextMeasurer()
    val painter = remember { ButterPainter() }
    var said by remember { mutableStateOf("") }
    // The region is cleared before it is set, so the same words twice are announced twice.
    var pending by remember { mutableStateOf("") }
    var sayings by remember { mutableIntStateOf(0) }
    LaunchedEffect(sayings) {
        if (sayings == 0) return@LaunchedEffect
        said = ""
        delay(30)
        said = pending
    }

    val rowFocus = remember(state) { List(state.rows.size) { FocusRequester() } }
    val undoFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    var undoFocused by remember { mutableStateOf(false) }
    var focusNext by remember { mutableStateOf<FocusRequester?>(null) }
    // An effect, so it runs once what is to be focused has been composed.
    LaunchedEffect(focusNext) {
        focusNext?.requestFocus()
        focusNext = null
    }

    val life =
        LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
            LifeMs,
            containsIcons = false,
            containsText = true,
            containsControls = true,
        ) ?: LifeMs
    val sound by rememberUpdatedState(onSound)
    val touched by rememberUpdatedState(onTouch)
    SideEffect { state.lifeSeconds = max(LifeMs, life) / 1000f }
    DisposableEffect(state, text) {
        fun say(words: String, row: ButterRow) {
            pending = words.replace(ButterNameSlot, row.recipe.name)
            sayings++
        }
        state.onSound = { sound(it) }
        state.onNews = { news, row ->
            when (news) {
                ButterNews.Deleted -> say(text.deleted, row)
                ButterNews.Undone -> {
                    say(text.back, row)
                    if (undoFocused) focusNext = rowFocus[row.index]
                }
                ButterNews.Gone -> say(text.gone, row)
                ButterNews.Lapsed ->
                    if (undoFocused) {
                        val place = state.rows.take(row.index).count { !it.gone }
                        val left = state.rows.filter { !it.gone }
                        val next = left.getOrNull(place) ?: left.lastOrNull()
                        focusNext = next?.let { rowFocus[it.index] } ?: restoreFocus
                    }
                ButterNews.Returned -> Unit
            }
        }
        onDispose {
            state.onSound = null
            state.onNews = null
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.cancel() }

    BoxWithConstraints(
        modifier
            .background(colors.ground)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        val wide = isWideStage(maxWidth, maxHeight)
        val layout =
            remember(width, height, density, foot) {
                ButterLayout(
                    width,
                    height,
                    density.density,
                    wide,
                    butterRowHeight(density),
                    butterListTop(density, wide),
                    foot,
                )
            }
        // Laid out before anything below reads where things are.
        remember(state, layout, reducedMotion) {
            state.also {
                it.reducedMotion = reducedMotion
                it.arrange(layout)
            }
        }
        val recipes = remember(state) { state.rows.map { it.recipe } }
        val texts =
            remember(layout, text, colors, fonts) {
                butterTexts(measurer, density, layout, recipes, text.words, colors, fonts)
            }
        val before = remember { arrayOfNulls<ButterPictures>(1) }
        val pictures =
            remember(texts) {
                ButterPictures(before[0], texts.rows.size) {
                        butterShootRow(texts.rows[it.index], layout, colors)
                    }
                    .also { before[0] = it }
            }
        var art by remember(kept) { mutableStateOf(kept.art) }
        LaunchedEffect(kept) {
            if (art == null) {
                art = withContext(Dispatchers.Default) { bakeButterArt() }.also { kept.art = it }
            }
        }
        // The pan of the other theme serves until this one's is read.
        val theme = if (colors.warm) 1 else 0
        var pan by remember(kept) { mutableStateOf(kept.pans[theme]) }
        LaunchedEffect(kept, theme) {
            pan =
                kept.pans[theme]
                    ?: withContext(Dispatchers.Default) { loadButterPan(colors.warm) }
                        .also { kept.pans[theme] = it }
        }
        LaunchedEffect(pictures) { pictures.prepare(state.butterToPrepare()) }
        val kit =
            remember(texts, art, pan, pictures) {
                ButterKit(colors, texts, art, pan) { pictures[it] }
            }

        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val latest by rememberUpdatedState(pictures)
        LaunchedEffect(state, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var last = 0L
                while (true) {
                    if (state.settled) {
                        val seen = state.wake
                        painter.flush()
                        launch { latest.prepare(state.butterToPrepare()) }
                        snapshotFlow { state.wake }.first { it != seen }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        val seconds = if (last == 0L) 0f else (now - last) / 1e9f
                        last = now
                        state.step(seconds)
                    }
                }
            }
        }

        Box(
            Modifier.fillMaxSize().pointerInput(state) { butterGesture(state) { touched() } },
        ) {
            Canvas(Modifier.fillMaxSize()) { with(painter) { draw(state, kit) } }
            ButterHeading(state, text.words, texts, layout)
            ButterRows(state, text, colors, layout, rowFocus, undoFocus) { focusNext = it }
            ButterEmpty(state, text, colors, fonts, layout, restoreFocus) {
                state.restoreAll()
                pending = text.restored
                sayings++
                focusNext = rowFocus[0]
            }
            ButterUndo(state, text, undoFocus) { undoFocused = it }
            Box(
                Modifier.size(1.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                    if (said.isNotEmpty()) contentDescription = said
                },
            )
        }
    }
}

private suspend fun PointerInputScope.butterGesture(state: ButterMeltState, onTouch: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onTouch()
        val id = down.id.value
        state.down(
            down.position.x / density,
            down.position.y / density,
            down.uptimeMillis,
            id,
        )
        var ended = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                // A cancelled touch comes as a lift already consumed.
                if (!change.pressed && change.isConsumed) break
                val x = change.position.x / density
                val y = change.position.y / density
                if (change.positionChanged()) state.move(x, y, change.uptimeMillis, id)
                if (!change.pressed) {
                    ended = true
                    state.up(x, y, change.uptimeMillis, id)
                    break
                }
            }
        } finally {
            if (!ended) state.cancel(id)
        }
    }
}

private fun Modifier.butterPlaced(at: () -> IntOffset, width: () -> Int, height: () -> Int) =
    layout { measurable, _ ->
        val placeable = measurable.measure(Constraints.fixed(max(0, width()), max(0, height())))
        layout(placeable.width, placeable.height) { placeable.place(at()) }
    }

@Composable
private fun ButterHeading(
    state: ButterMeltState,
    words: ButterWords,
    texts: ButterTexts,
    layout: ButterLayout,
) {
    state.listVersion
    val d = layout.density
    val side = (22 * d).roundToInt()
    val top = (butterHeadTop(layout.wide) * d).roundToInt()
    val title = texts.title.size
    val count = texts.counts[state.savedCount].size
    Box(
        Modifier.butterPlaced({ IntOffset(side, top) }, { title.width }, { title.height })
            .semantics {
                heading()
                text = AnnotatedString(words.title)
            },
    )
    val saved = words.saved[state.savedCount]
    Box(
        Modifier.butterPlaced(
                {
                    IntOffset(
                        (layout.listWidth * d).roundToInt() - side - count.width,
                        top + title.height - count.height,
                    )
                },
                { count.width },
                { count.height },
            )
            .semantics { text = AnnotatedString(saved) },
    )
}

private val KeyEvent.isButterPress
    get() =
        type == KeyEventType.KeyDown &&
            (key == Key.Enter || key == Key.Spacebar || key == Key.NumPadEnter)

@Composable
private fun ButterRows(
    state: ButterMeltState,
    text: ButterMeltText,
    colors: ButterMeltColors,
    layout: ButterLayout,
    focus: List<FocusRequester>,
    undoFocus: FocusRequester,
    onFocusNext: (FocusRequester) -> Unit,
) {
    state.listVersion
    val d = layout.density
    val top = (layout.listTop * d).roundToInt()
    // Clipped under the heading: a row scrolled beneath it would otherwise cover its words.
    Box(
        Modifier.butterPlaced(
                { IntOffset(0, top) },
                { (layout.listWidth * d).roundToInt() },
                { (layout.height * d).roundToInt() - top },
            )
            .clipToBounds()
            .semantics {
                isTraversalGroup = true
                contentDescription = text.list
                // The scroll itself isn't state; without reading the frame no change is sent.
                verticalScrollAxisRange =
                    ScrollAxisRange(
                        {
                            state.frame
                            state.scroll * d
                        },
                        {
                            state.frame
                            state.maxScroll * d
                        },
                    )
                scrollBy { _, y -> state.scrollBy(y / d) != 0f }
            },
    ) {
        for (row in state.liveRows) {
            key(row.index) {
                ButterRowNode(
                    state,
                    row,
                    text,
                    colors,
                    layout,
                    focus[row.index],
                    undoFocus,
                    onFocusNext,
                )
            }
        }
    }
}

// On its own, so a delete or an undo composes and measures only the row that comes or goes.
@Composable
private fun ButterRowNode(
    state: ButterMeltState,
    row: ButterRow,
    text: ButterMeltText,
    colors: ButterMeltColors,
    layout: ButterLayout,
    focus: FocusRequester,
    undoFocus: FocusRequester,
    onFocusNext: (FocusRequester) -> Unit,
) {
    val d = layout.density
    val top = (layout.listTop * d).roundToInt()
    var focused by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    fun delete(): Boolean {
        if (!state.delete(row)) return false
        if (focused) onFocusNext(undoFocus)
        return true
    }
    val recipe = row.recipe
    Box(
        Modifier.butterPlaced(
                {
                    state.frame
                    IntOffset(
                        (layout.rowLeft * d).roundToInt(),
                        (state.rowTop(row) * d).roundToInt() - top,
                    )
                },
                { (layout.rowWidth * d).roundToInt() },
                { (layout.rowHeight * d).roundToInt() },
            )
            .testTag("recipe:${recipe.name}")
            .semantics {
                contentDescription = "${recipe.name}, ${recipe.from}, ${recipe.time}"
                customActions = listOf(CustomAccessibilityAction(text.delete) { delete() })
            }
            .onFocusChanged {
                if (it.isFocused != focused) state.focusChanged(row, it.isFocused)
                focused = it.isFocused
            }
            .onKeyEvent {
                val asked = it.key == Key.Delete || it.key == Key.Backspace
                if (asked && it.type == KeyEventType.KeyDown) delete() else false
            }
            .focusRequester(focus)
            .focusable()
            .drawBehind {
                if (focused && input.showsFocus)
                    butterRing(colors.focus, -2.dp.toPx(), 12.dp.toPx())
            },
    )
}

// A row takes the focus after a finger's tap too: it is kept for the next key, but not shown.
private val InputModeManager.showsFocus: Boolean
    get() = inputMode != InputMode.Touch

private fun DrawScope.butterRing(
    color: Color,
    out: Float,
    radius: Float,
) =
    drawRoundRect(
        color,
        Offset(-out, -out),
        Size(size.width + 2 * out, size.height + 2 * out),
        CornerRadius(radius),
        Stroke(2.dp.toPx()),
    )

@Composable
private fun ButterEmpty(
    state: ButterMeltState,
    text: ButterMeltText,
    colors: ButterMeltColors,
    fonts: ButterFonts,
    layout: ButterLayout,
    focus: FocusRequester,
    onRestore: () -> Unit,
) {
    state.listVersion
    if (state.liveRows.isNotEmpty()) return
    var focused by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    val d = layout.density
    Column(
        Modifier.layout { measurable, constraints ->
                val width = (layout.listWidth * d).roundToInt()
                val placeable =
                    measurable.measure(
                        constraints.copy(minWidth = width, maxWidth = width, minHeight = 0),
                    )
                layout(placeable.width, placeable.height) {
                    placeable.place(0, (layout.listTop * d).roundToInt())
                }
            }
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BasicText(
            text.empty,
            style =
                TextStyle(
                    color = colors.muted,
                    fontFamily = fonts.sans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                ),
        )
        Box(
            Modifier.heightIn(min = 48.dp)
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .drawBehind {
                    if (focused && input.showsFocus)
                        butterRing(colors.focus, 3.dp.toPx(), 27.dp.toPx())
                }
                .background(colors.focus, RoundedCornerShape(percent = 50))
                .clickable(role = Role.Button, onClick = onRestore)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text.restore,
                Modifier.padding(vertical = 12.dp),
                style =
                    TextStyle(
                        color = colors.ground,
                        fontFamily = fonts.sans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
            )
        }
    }
}

@Composable
private fun ButterUndo(
    state: ButterMeltState,
    text: ButterMeltText,
    focus: FocusRequester,
    onFocus: (Boolean) -> Unit,
) {
    state.listVersion
    val body = state.undoable ?: return
    val layout = state.layout ?: return
    var focused by remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    DisposableEffect(Unit) { onDispose { onFocus(false) } }
    val d = layout.density
    val name = body.row.recipe.name
    Box(
        Modifier.butterPlaced(
                {
                    state.frame
                    IntOffset(
                        (state.undoLeft * d).roundToInt(),
                        (state.undoTop * d).roundToInt(),
                    )
                },
                { (UndoWidth * d).roundToInt() },
                { (UndoHeight * d).roundToInt() },
            )
            .testTag("undo")
            .semantics {
                role = Role.Button
                contentDescription = text.undo.replace(ButterNameSlot, name)
                onClick { state.undo() }
            }
            .onFocusChanged {
                focused = it.isFocused
                onFocus(it.isFocused)
            }
            .onKeyEvent { if (it.isButterPress) state.undo() else false }
            .focusRequester(focus)
            .focusable()
            .drawBehind {
                if (focused && input.showsFocus)
                    butterRing(ButterMeltColors.Undo, 3.dp.toPx(), 19.dp.toPx())
            },
    )
}
