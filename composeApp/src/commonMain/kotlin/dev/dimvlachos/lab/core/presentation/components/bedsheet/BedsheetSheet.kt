package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.bedsheet_close
import dev.dimvlachos.lab.resources.bedsheet_open
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private val log = Logger.withTag("Bedsheet")

private const val Cuff = 62f
private const val Peek = 90f

// The hem is tapped clear of the screen's sides, where the system takes a swipe.
private const val HemCorner = 40f
private const val HemInset = 34f
private const val AboveHem = 8f

// A press near the foot is left to the system.
private const val Foot = 24f
private const val LandscapeFontScale = 1.5f
private const val WeaveIn = 400
private const val TextOut = 90
private const val TextIn = 150
private const val RehearsedFrames = 40

internal data class LinenOrder(
    val width: Float,
    val length: Float,
    val cuff: Float,
    val button: Rect?,
    val bandWidth: Float,
    val bandHeight: Float,
    val colors: BedsheetColors,
)

// Held by whoever shows the sheet, so that the linen is not woven again when the sheet is shown
// again.
@Stable
internal class BedsheetLoom(private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    var linen: BedsheetLinen? by mutableStateOf(null)
        private set

    private var made: LinenOrder? by mutableStateOf(null)
    private var rehearsed = false

    val colors: BedsheetColors?
        get() = made?.colors

    // Whatever its colours: an old theme's linen is better than none until the new one is ready.
    fun fitting(order: LinenOrder?): BedsheetLinen? = linen.takeIf {
        order != null && made?.copy(colors = order.colors) == order
    }

    fun kept(place: SheetPlace, colors: BedsheetColors): LinenOrder? =
        made
            ?.takeIf {
                it.width == place.sheetWidth && it.length == place.length && it.cuff == place.cuff
            }
            ?.copy(colors = colors)

    suspend fun weave(order: LinenOrder) {
        if (order == made) return
        val start = TimeSource.Monotonic.markNow()
        val next =
            weaveBedsheetLinen(
                order.width,
                order.length,
                order.cuff,
                order.button,
                order.bandWidth,
                order.bandHeight,
                order.colors,
                dispatcher,
            )
        log.i { "linen in ${start.elapsedNow().inWholeMilliseconds} ms" }
        linen = next
        made = order
    }

    // Android compiles code only once it has run hot, so the first throw would be the slow one.
    // A throw nobody sees comes before it.
    suspend fun rehearse(place: SheetPlace, colors: BedsheetColors) {
        if (rehearsed) return
        withContext(dispatcher) {
            val apart = Snapshot.takeMutableSnapshot()
            try {
                val sheet = apart.enter { BedsheetState().also { it.place(place) } }
                val skin = BedsheetSkin(sheet.cloth)
                val lamps = BedsheetLamps(colors.ambient, colors.sun, colors.shine)
                val out = IntArray(skin.vertices)
                apart.enter { sheet.tapHem() }
                repeat(RehearsedFrames) {
                    ensureActive()
                    apart.enter { sheet.advance(1f / 60) }
                    skin.shape(1f)
                    skin.colours(lamps, colors.headroom, out)
                    skin.ink(lamps, colors.printShade, out)
                }
            } finally {
                apart.dispose()
            }
        }
        rehearsed = true
    }
}

@Composable
internal fun rememberBedsheetPrint(): BedsheetPrint {
    val layer = rememberGraphicsLayer()
    return remember(layer) { BedsheetPrint(layer) }
}

internal enum class SpotKind {
    Control,
    Band,
    Patch,
}

// In dp from the form's top-left.
internal class SheetSpots(private val state: BedsheetState) {
    private val nodes = mutableListOf<SpotNode>()
    private var marked: SpotNode? = null
    val scroll = ScrollState(0)
    var form: LayoutCoordinates? = null

    // Until it is laid out its farthest place is the largest number there is.
    val scrolls: Boolean
        get() = scroll.maxValue in 1 until Int.MAX_VALUE

    var patch: Rect? by mutableStateOf(null)
        private set

    var row: Size by mutableStateOf(Size.Zero)
        private set

    var bandLeft by mutableFloatStateOf(0f)
        private set

    var ringed: Rect? by mutableStateOf(null)
        private set

    private var focused: SpotNode? = null

    var measured by mutableStateOf(false)
        private set

    val texts = mutableStateListOf<TurningText<*>>()

    fun add(node: SpotNode) {
        nodes += node
    }

    fun remove(node: SpotNode) {
        nodes -= node
        if (focused === node) focus(node, false)
        measure()
    }

    fun focus(node: SpotNode, on: Boolean) {
        if (on) focused = node else if (focused === node) focused = null else return
        ringed = focused?.bounds
    }

    fun measure() {
        measured = true
        patch = nodes.firstOrNull { it.kind == SpotKind.Patch }?.bounds
        var width = 0f
        var height = 0f
        for (node in nodes) {
            if (node.kind != SpotKind.Band) continue
            val bounds = node.bounds ?: continue
            width = max(width, bounds.width)
            height = max(height, bounds.height)
            if (node.chosen()) {
                bandLeft = bounds.left
                if (node === marked) state.shiftBand(bounds.center.y)
                else state.bandTo(bounds.center.y)
                marked = node
            }
        }
        row = Size(width, height)
        ringed = focused?.bounds
    }

    fun tap(at: ClothPoint) {
        val hit = Offset(at.u, at.v)
        nodes
            .lastOrNull {
                it.kind == SpotKind.Control && it.enabled() && it.bounds?.contains(hit) == true
            }
            ?.onClick
            ?.invoke()
    }
}

private class SpotElement(
    val spots: SheetSpots,
    val kind: SpotKind,
    val chosen: () -> Boolean = { false },
    val enabled: () -> Boolean = { true },
    val onClick: (() -> Unit)? = null,
) : ModifierNodeElement<SpotNode>() {
    override fun create() = SpotNode(spots, kind, chosen, enabled, onClick)

    override fun update(node: SpotNode) {
        node.enabled = enabled
        node.onClick = onClick
        node.chosen = chosen
        node.onObservedReadsChanged()
    }

    override fun equals(other: Any?): Boolean =
        other is SpotElement &&
            spots === other.spots &&
            kind == other.kind &&
            chosen === other.chosen &&
            enabled === other.enabled &&
            onClick === other.onClick

    override fun hashCode(): Int = listOf(spots, kind, chosen, enabled, onClick).hashCode()
}

internal class SpotNode(
    private val spots: SheetSpots,
    val kind: SpotKind,
    var chosen: () -> Boolean,
    var enabled: () -> Boolean,
    var onClick: (() -> Unit)?,
) : Modifier.Node(), GlobalPositionAwareModifierNode, FocusEventModifierNode, ObserverModifierNode {
    private var wasChosen = false

    var bounds: Rect? = null
        private set

    override fun onAttach() {
        spots.add(this)
        onObservedReadsChanged()
    }

    override fun onDetach() = spots.remove(this)

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val form = spots.form?.takeIf { it.isAttached } ?: return
        // A control scrolled out of sight must not be tapped; the band slides out of sight itself.
        val found = form.localBoundingBoxOf(coordinates, clipBounds = kind == SpotKind.Control)
        val density = requireDensity().density
        val now =
            Rect(
                found.left / density,
                found.top / density,
                found.right / density,
                found.bottom / density,
            )
        // Every frame of a throw comes by here, as the form moves with the hem.
        if (now == bounds) return
        bounds = now
        spots.measure()
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (kind == SpotKind.Control) spots.focus(this, focusState.hasFocus)
    }

    override fun onObservedReadsChanged() {
        if (kind != SpotKind.Band) return
        var now = false
        observeReads { now = chosen() }
        val picked = now && !wasChosen
        wasChosen = now
        if (picked && bounds != null) spots.measure()
    }
}

// A clickable takes its enabled state as a value, so a change would have to be composed and the
// control's modifiers set anew. Here the clickable's own node is told of it instead.
private class PressElement(
    val enabled: () -> Boolean,
    val role: Role,
    val onClick: () -> Unit,
) : ModifierNodeElement<PressNode>() {
    override fun create() = PressNode(enabled, role, onClick)

    override fun update(node: PressNode) = node.update(enabled, role, onClick)

    override fun equals(other: Any?): Boolean =
        other is PressElement &&
            enabled === other.enabled &&
            role == other.role &&
            onClick === other.onClick

    override fun hashCode(): Int = listOf(enabled, role, onClick).hashCode()
}

private class PressNode(
    private var enabled: () -> Boolean,
    private var role: Role,
    private var onClick: () -> Unit,
) : DelegatingNode(), ObserverModifierNode {
    private var wasEnabled = enabled()
    private val press: Modifier.Node = delegate(clickable().create())

    // With no indication it is one element, which the cast checks.
    @Suppress("UNCHECKED_CAST")
    private fun clickable() =
        Modifier.clickable(
            interactionSource = null,
            indication = null,
            enabled = wasEnabled,
            role = role,
            onClick = onClick,
        ) as ModifierNodeElement<Modifier.Node>

    fun update(enabled: () -> Boolean, role: Role, onClick: () -> Unit) {
        this.enabled = enabled
        this.role = role
        this.onClick = onClick
        observeReads { wasEnabled = enabled() }
        clickable().update(press)
    }

    override fun onAttach() = onObservedReadsChanged()

    override fun onObservedReadsChanged() {
        var now = false
        observeReads { now = enabled() }
        if (now == wasEnabled) return
        wasEnabled = now
        clickable().update(press)
        // Outside composition the clickable tells of the change before it has made it.
        (press as SemanticsModifierNode).invalidateSemantics()
    }
}

// Lying still, the old text goes before the new one comes, so that two never lie on each other. In
// the air it changes at once: a picture must not catch it half gone.
@Stable
internal class TurningText<T>(private val state: BedsheetState, private val value: () -> T) {
    private var shown by mutableStateOf(Snapshot.withoutReadObservation { value() })
    private val fade = Animatable(1f)
    private var fading by mutableStateOf(false)

    // Compared before it is composed, so that a throw doesn't compose every text again.
    val seen: T by derivedStateOf { if (state.moving) value() else shown }

    val settled: Boolean
        get() = !fading && shown == value()

    val alpha: Float
        get() = if (state.moving) 1f else fade.value

    suspend fun follow() {
        snapshotFlow {
            val next = value()
            next to (shown != next && state.moving)
        }
            .collectLatest { (next, moving) ->
                // Left standing when a newer value cuts this short, as that one ends the fade.
                fading = true
                if (moving) {
                    shown = next
                    fade.snapTo(1f)
                } else {
                    if (shown != next) {
                        fade.animateTo(0f, tween(TextOut))
                        shown = next
                    }
                    if (fade.value < 1f) fade.animateTo(1f, tween(TextIn))
                }
                fading = false
            }
    }
}

@Stable
internal class SheetFormScope(
    private val state: BedsheetState,
    private val spots: SheetSpots,
    // The colours the cloth is in, which lag a change of theme until its linen is woven.
    val colors: BedsheetColors,
) {
    // What a pick changes is handed on as lambdas and read outside composition: Android runs the
    // frame of a pick in its interpreter, where composing the form takes longer than a frame.
    fun Modifier.control(
        enabled: () -> Boolean = { true },
        role: Role = Role.Button,
        onClick: () -> Unit,
    ): Modifier =
        then(SpotElement(spots, SpotKind.Control, enabled = enabled, onClick = onClick))
            .then(PressElement(enabled, role, onClick))

    fun Modifier.band(chosen: () -> Boolean): Modifier =
        then(SpotElement(spots, SpotKind.Band, chosen = chosen))

    fun Modifier.patch(): Modifier = then(SpotElement(spots, SpotKind.Patch))

    fun Modifier.scrolling(): Modifier =
        // Focus rules set outside a scrolling container don't reach what is in it.
        verticalScroll(spots.scroll, overscrollEffect = null, enabled = spots.scrolls)
            .focusProperties { canFocus = state.end == SheetEnd.Open }

    @Composable
    fun <T> Changing(
        value: () -> T,
        modifier: Modifier = Modifier,
        content: @Composable (T) -> Unit,
    ) {
        val latest by rememberUpdatedState(value)
        val text = remember(state) { TurningText(state) { latest() } }
        DisposableEffect(spots, text) {
            spots.texts += text
            onDispose { spots.texts -= text }
        }
        LaunchedEffect(text) { text.follow() }
        Box(modifier.graphicsLayer { alpha = text.alpha }) { Turned(text, content) }
    }
}

// Reads the text by itself, so that a change composes nothing around it.
@Composable
private fun <T> Turned(text: TurningText<T>, content: @Composable (T) -> Unit) {
    content(text.seen)
}

internal class ThrowMeter {
    private var open = false
    private var frame = Duration.ZERO
    private var total = Duration.ZERO
    private var worst = Duration.ZERO
    private var frames = 0

    fun begin() {
        end()
        open = true
    }

    fun add(took: Duration) {
        if (open) frame += took
    }

    fun end() {
        if (!open) return
        frames++
        total += frame
        worst = maxOf(worst, frame)
        frame = Duration.ZERO
        open = false
    }

    // The frame it landed in is not drawn yet, and not counted.
    fun take(): String? {
        val counted = frames
        val mean = if (counted == 0) Duration.ZERO else total / counted
        val most = worst
        open = false
        frames = 0
        frame = Duration.ZERO
        total = Duration.ZERO
        worst = Duration.ZERO
        if (counted == 0) return null
        return "throw $counted frames, cloth ${tenths(mean)} ms mean, ${tenths(most)} ms worst"
    }

    private fun tenths(took: Duration) = (took.inWholeMicroseconds / 100f).roundToInt() / 10f
}

private inline fun ThrowMeter.time(work: () -> Unit) {
    val start = TimeSource.Monotonic.markNow()
    work()
    add(start.elapsedNow())
}

// Asked while drawing, so that the change from the form to its print composes nothing.
@Stable
private class Carrier(private val state: BedsheetState, private val print: BedsheetPrint) {
    var wanted: () -> Any? by mutableStateOf({ null })
    var printed: Any? by mutableStateOf(null)
    private var carrying = false

    // Once the cloth carries the print it goes on doing so: a change in the air replaces the
    // picture when the new one is there.
    fun carried(): ImageBitmap? {
        val image = if (state.moving && (carrying || printed == wanted())) print.image else null
        carrying = image != null
        return image
    }
}

@Composable
internal fun BedsheetSheet(
    state: BedsheetState,
    colors: BedsheetColors,
    loom: BedsheetLoom,
    look: () -> Any,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion(),
    foot: Dp = 0.dp,
    stopAt: (open: Float) -> Float = { it },
    print: BedsheetPrint = rememberBedsheetPrint(),
    page: @Composable () -> Unit,
    form: @Composable SheetFormScope.() -> Unit,
) {
    val spots = remember(state) { SheetSpots(state) }
    val meter = remember(state) { ThrowMeter() }
    val carrier = remember(state, print) { Carrier(state, print) }
    var formHeight by remember { mutableFloatStateOf(0f) }
    val hemFocus = remember { FocusRequester() }
    SideEffect { state.reducedMotion = reducedMotion }

    SheetLoop(state, meter)
    SheetBack(state)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .semantics { isTraversalGroup = true }
            .onPreviewKeyEvent {
                val escape =
                    it.key == Key.Escape &&
                        it.type == KeyEventType.KeyDown &&
                        state.end == SheetEnd.Open
                if (escape) {
                    state.close()
                    hemFocus.requestFocus()
                }
                escape
            },
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        // Shown again on a stage of the same size, it lies there from the first frame.
        var placed by remember(state) { mutableStateOf(state.placeOn(width, height)) }
        val sheetWidth = SheetPlace.widthOn(width)
        val place =
            if (formHeight == 0f) {
                null
            } else {
                val below = foot.value
                SheetPlace(
                    width = width,
                    height = height,
                    cuff = Cuff,
                    open = stopAt(max(0f, height - below - formHeight)),
                    shut = height - below - Peek,
                )
            }
        LaunchedEffect(place) {
            if (place != null) {
                state.place(place)
                spots.measure()
                placed = place
            }
        }

        val sheet = placed
        val order = sheet?.let {
            if (spots.measured) {
                LinenOrder(
                    it.sheetWidth,
                    it.length,
                    it.cuff,
                    // Its relief is woven where the button lies, which a scroll would change.
                    if (spots.scrolls) null else spots.patch,
                    spots.row.width,
                    spots.row.height,
                    colors,
                )
            } else {
                loom.kept(it, colors)
            }
        }
        LaunchedEffect(loom, order) {
            if (order == null) return@LaunchedEffect
            loom.weave(order)
            if (!reducedMotion) loom.rehearse(sheet, order.colors)
        }
        val linen = loom.fitting(order)
        val worn = if (linen != null) loom.colors ?: colors else colors
        val weave = remember(loom) { Animatable(if (loom.linen != null) 1f else 0f) }
        LaunchedEffect(weave, order == null, linen == null) {
            if (order == null) return@LaunchedEffect
            if (linen == null) weave.snapTo(0f) else weave.animateTo(1f, tween(WeaveIn))
        }

        val device = LocalDensity.current
        val formDensity =
            if (width > height) {
                Density(device.density, min(device.fontScale, LandscapeFontScale))
            } else {
                device
            }
        val direction = LocalLayoutDirection.current

        Printing(state, spots, print, carrier, look, worn, sheet, formDensity, direction)

        val skin = remember(sheet) { sheet?.let { BedsheetSkin(state.cloth) } }
        // Around the page, the cloth and the form, so that it hears a touch before any of them.
        Box(
            Modifier.fillMaxSize().sheetTouch(state, sheet, skin, spots),
            contentAlignment = AbsoluteAlignment.TopLeft,
        ) {
            ActiveAt(SheetEnd.Shut, state, Modifier.fillMaxSize(), Modifier, page)
            if (sheet != null) CloseArea(state, sheet)
            if (sheet != null && skin != null) {
                val painter = remember(skin, worn) { BedsheetPainter(skin, worn) }
                Canvas(Modifier.fillMaxSize()) {
                    state.frame
                    meter.time {
                        skin.shape(density, state.dent, state.dentU, state.dentV)
                        val scrolls = spots.scrolls
                        with(painter) {
                            drawSheet(
                                linen,
                                weave.value,
                                state.band,
                                spots.bandLeft,
                                carrier.carried(),
                                next = if (state.moving) null else print.image,
                                bandFrom = if (scrolls) sheet.cuff else 0f,
                                bandTo = if (scrolls) formHeight else Float.MAX_VALUE,
                            )
                        }
                    }
                }
                Hem(state, sheet, worn, hemFocus)
            }

            val scope = remember(state, spots, worn) { SheetFormScope(state, spots, worn) }
            ActiveAt(
                SheetEnd.Open,
                state,
                Modifier.onSheet(state, sheet, height)
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .width(sheetWidth.dp)
                    .heightIn(max = max(0f, height - foot.value).dp)
                    .onSizeChanged { formHeight = it.height / device.density }
                    .onPlaced { spots.form = it }
                    .drawWithContent {
                        meter.time {
                            val show = sheet != null && carrier.carried() == null
                            with(print) { drawAndTake(show) }
                        }
                    },
                FormSemantics,
            ) {
                CompositionLocalProvider(LocalDensity provides formDensity) { scope.form() }
            }
            if (sheet != null) {
                Box(
                    Modifier.onSheet(state, sheet, height)
                        .size(sheetWidth.dp, formHeight.dp)
                        .drawBehind {
                            val ring = spots.ringed
                            if (ring != null && !state.moving && state.end == SheetEnd.Open) {
                                ring(ring, worn.focusRing)
                            }
                        },
                )
            }
        }
    }
}

private val FormSemantics = Modifier.semantics {
    isTraversalGroup = true
    traversalIndex = 0f
}

// Reads the sheet's end by itself, or the whole sheet would compose again as a throw begins.
@Composable
private fun ActiveAt(
    end: SheetEnd,
    state: BedsheetState,
    modifier: Modifier,
    semantics: Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .focusProperties { canFocus = state.end == end }
            .then(if (state.end == end) semantics else Modifier.clearAndSetSemantics {}),
    ) {
        content()
    }
}

// [look] is read by the effect and while drawing, so that a pick composes nothing of the sheet.
@Composable
private fun Printing(
    state: BedsheetState,
    spots: SheetSpots,
    print: BedsheetPrint,
    carrier: Carrier,
    look: () -> Any,
    colors: BedsheetColors,
    sheet: SheetPlace?,
    density: Density,
    direction: LayoutDirection,
) {
    val scroll = spots.scroll
    val seen by rememberUpdatedState(look)
    val dress = listOf(colors, sheet, density.density, density.fontScale, direction)
    val key = remember(dress, scroll) { { listOf(seen(), dress, scroll.value) } }
    SideEffect { carrier.wanted = key }
    LaunchedEffect(print, key) {
        if (sheet == null) return@LaunchedEffect
        snapshotFlow(key).collectLatest { now ->
            // A frame for the change to reach all the form draws, or the print could show what was
            // there before it, and to start the band.
            withFrameNanos {}
            snapshotFlow {
                state.moving ||
                    (!state.awake && !scroll.isScrollInProgress && spots.texts.all { it.settled })
            }
                .first { it }
            print.take()
            carrier.printed = now
        }
    }
    LaunchedEffect(state, scroll) {
        snapshotFlow { state.moving }.collect { if (it) scroll.stopScroll() }
    }
}

// The place is read while the layer is placed, so that a move redraws nothing.
private fun Modifier.onSheet(
    state: BedsheetState,
    place: SheetPlace?,
    height: Float,
    inset: Float = 0f,
): Modifier =
    if (place == null) {
        absoluteOffset { IntOffset(0, height.dp.roundToPx()) }
    } else {
        absoluteOffset {
            IntOffset((place.left + inset).dp.roundToPx(), place.open.dp.roundToPx())
        }
            .graphicsLayer {
                state.frame
                translationY = ((state.hemSeen - place.open) * density).roundToInt().toFloat()
            }
    }

private fun DrawScope.ring(bounds: Rect, color: Color) {
    val width = 2.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(bounds.left.dp.toPx() + width / 2, bounds.top.dp.toPx() + width / 2),
        size = Size(bounds.width.dp.toPx() - width, bounds.height.dp.toPx() - width),
        cornerRadius = CornerRadius(5.dp.toPx()),
        style = Stroke(width),
    )
}

@Composable
private fun SheetLoop(state: BedsheetState, meter: ThrowMeter) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(state, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.awake) {
                    meter.take()?.let { log.i { it } }
                    snapshotFlow { state.awake }.first { it }
                    last = 0L
                }
                withFrameNanos { now ->
                    if (state.moving) meter.begin() else meter.end()
                    meter.time { state.advance(if (last == 0L) 0f else (now - last) / 1e9f) }
                    last = now
                }
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (state.dragging) state.cancel(Long.MAX_VALUE)
        state.lieDown()
    }
}

@Composable
private fun SheetBack(state: BedsheetState) {
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = state.end == SheetEnd.Open,
        onBackCancelled = { state.cancelBack() },
        onBackCompleted = { state.completeBack() },
    )
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect { state.back(it) }
    }
}

// Keeps a press off the page while the sheet is over it, and is the way out for a screen reader.
@Composable
private fun CloseArea(state: BedsheetState, place: SheetPlace) {
    if (state.end != SheetEnd.Open) return
    val label = stringResource(Res.string.bedsheet_close)
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        Box(
            Modifier.fillMaxWidth().height(max(0f, place.open - AboveHem).dp).semantics {
                contentDescription = label
                role = Role.Button
                traversalIndex = 1f
                onClick {
                    state.step(SheetEnd.Shut)
                    true
                }
            },
        )
    }
}

// The hem as a button: its semantics act at once, its keys throw the sheet as a tap does.
@Composable
private fun Hem(
    state: BedsheetState,
    place: SheetPlace,
    colors: BedsheetColors,
    focus: FocusRequester,
) {
    val open = state.end == SheetEnd.Open
    val label = stringResource(if (open) Res.string.bedsheet_close else Res.string.bedsheet_open)
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.onSheet(state, place, place.height, HemInset)
            .size(max(0f, place.sheetWidth - 2 * HemInset).dp, place.cuff.dp)
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent {
                val press =
                    it.key == Key.Enter ||
                        it.key == Key.NumPadEnter ||
                        it.key == Key.Spacebar ||
                        it.key == Key.DirectionCenter
                if (press && it.type == KeyEventType.KeyUp) state.tapHem()
                press
            }
            .semantics {
                contentDescription = label
                role = Role.Button
                traversalIndex = -1f
                onClick {
                    state.step(if (open) SheetEnd.Shut else SheetEnd.Open)
                    true
                }
                if (open) {
                    collapse {
                        state.step(SheetEnd.Shut)
                        true
                    }
                    dismiss {
                        state.step(SheetEnd.Shut)
                        true
                    }
                } else {
                    expand {
                        state.step(SheetEnd.Open)
                        true
                    }
                }
            }
            .focusable()
            .drawBehind {
                if (focused && !state.moving) {
                    ring(
                        Rect(0f, 0f, size.width / density, size.height / density),
                        colors.focusRing,
                    )
                }
            },
    )
}

@Composable
private fun Modifier.sheetTouch(
    state: BedsheetState,
    place: SheetPlace?,
    skin: BedsheetSkin?,
    spots: SheetSpots,
): Modifier {
    val at by rememberUpdatedState(place)
    val mesh by rememberUpdatedState(skin)
    return pointerInput(state, spots) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val sheet = at ?: return@awaitEachGesture
            val drawn = mesh ?: return@awaitEachGesture
            val x = down.position.x / density
            val y = down.position.y / density
            val moving = state.moving
            val hemY = state.hemSeen
            val across = x - sheet.left
            val within = across >= 0f && across <= sheet.sheetWidth
            val point =
                if (moving) {
                    drawn.lookup(down.position.x, down.position.y)
                } else if (within && y >= hemY) {
                    ClothPoint(across, y - hemY)
                } else {
                    null
                }
            val justAbove = within && y > hemY - AboveHem && y <= hemY
            val onSheet = point != null || justAbove
            val hem =
                x > HemCorner &&
                    x < sheet.width - HemCorner &&
                    (if (point != null) point.v < sheet.cuff + 4f else justAbove)
            // The form lies flat under the cloth in the air, where the cloth may not be drawn, and
            // a shut form must not act.
            val onForm = within && y >= hemY
            val taken = if (moving) onSheet || onForm else onSheet && state.end == SheetEnd.Shut
            if (taken) down.consume()
            if (!onSheet) {
                if (state.end != SheetEnd.Open) return@awaitEachGesture
                var still = true
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    still =
                        still &&
                            (change.position - down.position).getDistance() <=
                                viewConfiguration.touchSlop
                    if (taken) change.consume()
                    if (!change.pressed) {
                        // An edge swipe starts here too, and the system takes it consumed.
                        if (still && !change.isConsumed) state.close()
                        break
                    }
                }
                return@awaitEachGesture
            }
            state.down(x, y, down.uptimeMillis)
            val resting =
                state.end == SheetEnd.Open && abs(state.hemY - sheet.open) < 14f && state.air < .3f
            if (resting && point != null && point.v > sheet.cuff && y < sheet.height - Foot) {
                state.press(point.u, point.v)
            }
            val scrolls =
                !moving &&
                    state.end == SheetEnd.Open &&
                    spots.scrolls &&
                    point != null &&
                    point.v > sheet.cuff
            var still = true
            var over = false
            try {
                while (!over) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    val second = event.changes.any { it.id != down.id && it.pressed }
                    val moved = if (change == null) Offset.Zero else change.position - down.position
                    still = still && moved.getDistance() <= viewConfiguration.touchSlop
                    if (change == null || second) {
                        state.cancel(
                            event.changes.maxOfOrNull { it.uptimeMillis } ?: Long.MAX_VALUE,
                        )
                        event.changes.forEach { it.consume() }
                        over = true
                    } else if (!change.pressed) {
                        over = true
                        // The system took the finger away.
                        if (change.isConsumed) {
                            state.cancel(change.uptimeMillis)
                        } else {
                            val release = state.up(change.uptimeMillis)
                            if (taken || release == SheetRelease.Drag) change.consume()
                            if (release == SheetRelease.Tap && still) {
                                if (hem) {
                                    state.tapHem()
                                } else if (moving && state.end == SheetEnd.Open && point != null) {
                                    spots.tap(point)
                                }
                            }
                        }
                    } else if (
                        scrolls &&
                            abs(moved.y) > SheetSlop * density &&
                            (moved.y < 0f || spots.scroll.value > 0)
                    ) {
                        over = true
                        state.cancel(change.uptimeMillis)
                    } else {
                        state.move(
                            change.position.x / density,
                            change.position.y / density,
                            change.uptimeMillis,
                        )
                        if (taken || state.dragging) change.consume()
                    }
                }
            } finally {
                if (!over) state.cancel(Long.MAX_VALUE)
            }
        }
    }
}
