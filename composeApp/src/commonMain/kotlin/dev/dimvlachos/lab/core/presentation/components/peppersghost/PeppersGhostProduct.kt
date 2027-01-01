package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.PeppersGhostColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.peppersghost_about
import dev.dimvlachos.lab.resources.peppersghost_add
import dev.dimvlachos.lab.resources.peppersghost_added
import dev.dimvlachos.lab.resources.peppersghost_brand
import dev.dimvlachos.lab.resources.peppersghost_chair
import dev.dimvlachos.lab.resources.peppersghost_drag_chair
import dev.dimvlachos.lab.resources.peppersghost_in_cart
import dev.dimvlachos.lab.resources.peppersghost_in_cart_count
import dev.dimvlachos.lab.resources.peppersghost_in_your_room
import dev.dimvlachos.lab.resources.peppersghost_keep_lifting
import dev.dimvlachos.lab.resources.peppersghost_made
import dev.dimvlachos.lab.resources.peppersghost_midnight
import dev.dimvlachos.lab.resources.peppersghost_moss
import dev.dimvlachos.lab.resources.peppersghost_move_back
import dev.dimvlachos.lab.resources.peppersghost_move_forward
import dev.dimvlachos.lab.resources.peppersghost_move_left
import dev.dimvlachos.lab.resources.peppersghost_move_right
import dev.dimvlachos.lab.resources.peppersghost_name
import dev.dimvlachos.lab.resources.peppersghost_oat
import dev.dimvlachos.lab.resources.peppersghost_price
import dev.dimvlachos.lab.resources.peppersghost_put_back
import dev.dimvlachos.lab.resources.peppersghost_rust
import dev.dimvlachos.lab.resources.peppersghost_said_back
import dev.dimvlachos.lab.resources.peppersghost_said_ghost
import dev.dimvlachos.lab.resources.peppersghost_said_lit
import dev.dimvlachos.lab.resources.peppersghost_said_placed
import dev.dimvlachos.lab.resources.peppersghost_said_placed_back
import dev.dimvlachos.lab.resources.peppersghost_said_placed_close
import dev.dimvlachos.lab.resources.peppersghost_save
import dev.dimvlachos.lab.resources.peppersghost_see
import dev.dimvlachos.lab.resources.peppersghost_turn_down
import dev.dimvlachos.lab.resources.peppersghost_turn_up
import dev.dimvlachos.lab.resources.peppersghost_velvet_picked
import dev.dimvlachos.lab.resources.peppersghost_velvets
import dev.dimvlachos.lab.resources.young_serif_regular
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal data class PeppersGhostText(
    val brand: String,
    val name: String,
    val price: String,
    val made: String,
    val keepLifting: String,
    val dragChair: String,
    val about: String,
    val velvetGroup: String,
    val velvets: List<String>,
    val velvetPicked: List<String>,
    val add: String,
    val inCart: String,
    val inCartMore: (Int) -> String,
    val added: String,
    val save: String,
    val inYourRoom: String,
    val see: String,
    val putBack: String,
    val turnUp: String,
    val turnDown: String,
    val chair: String,
    val moveBack: String,
    val moveForward: String,
    val moveLeft: String,
    val moveRight: String,
    val saidGhost: String,
    val saidLit: String,
    val saidBack: String,
    val saidPlaced: String,
    val saidPlacedBack: String,
    val saidPlacedClose: String,
)

@Composable
internal fun peppersGhostText(): PeppersGhostText {
    val velvets =
        listOf(
            stringResource(Res.string.peppersghost_moss),
            stringResource(Res.string.peppersghost_rust),
            stringResource(Res.string.peppersghost_midnight),
            stringResource(Res.string.peppersghost_oat),
        )
    // The count is only known when it is shown, so its place in the line is held until then.
    val more = stringResource(Res.string.peppersghost_in_cart_count, CountMark)
    return PeppersGhostText(
        brand = stringResource(Res.string.peppersghost_brand),
        name = stringResource(Res.string.peppersghost_name),
        price = stringResource(Res.string.peppersghost_price),
        made = stringResource(Res.string.peppersghost_made),
        keepLifting = stringResource(Res.string.peppersghost_keep_lifting),
        dragChair = stringResource(Res.string.peppersghost_drag_chair),
        about = stringResource(Res.string.peppersghost_about),
        velvetGroup = stringResource(Res.string.peppersghost_velvets),
        velvets = velvets,
        velvetPicked = velvets.map { stringResource(Res.string.peppersghost_velvet_picked, it) },
        add = stringResource(Res.string.peppersghost_add),
        inCart = stringResource(Res.string.peppersghost_in_cart),
        inCartMore = { more.replace(CountMark.toString(), it.toString()) },
        added = stringResource(Res.string.peppersghost_added),
        save = stringResource(Res.string.peppersghost_save),
        inYourRoom = stringResource(Res.string.peppersghost_in_your_room),
        see = stringResource(Res.string.peppersghost_see),
        putBack = stringResource(Res.string.peppersghost_put_back),
        turnUp = stringResource(Res.string.peppersghost_turn_up),
        turnDown = stringResource(Res.string.peppersghost_turn_down),
        chair = stringResource(Res.string.peppersghost_chair),
        moveBack = stringResource(Res.string.peppersghost_move_back),
        moveForward = stringResource(Res.string.peppersghost_move_forward),
        moveLeft = stringResource(Res.string.peppersghost_move_left),
        moveRight = stringResource(Res.string.peppersghost_move_right),
        saidGhost = stringResource(Res.string.peppersghost_said_ghost),
        saidLit = stringResource(Res.string.peppersghost_said_lit),
        saidBack = stringResource(Res.string.peppersghost_said_back),
        saidPlaced = stringResource(Res.string.peppersghost_said_placed),
        saidPlacedBack = stringResource(Res.string.peppersghost_said_placed_back),
        saidPlacedClose = stringResource(Res.string.peppersghost_said_placed_close),
    )
}

private const val CountMark = 987654

// The state, with the velvet it had brought back after the process was gone.
@Composable
internal fun rememberPeppersGhostState(): PeppersGhostState {
    var velvet by rememberSaveable { mutableStateOf(Velvet.Moss) }
    // Read here unobserved, or the first pick would recompose whoever asked for the state.
    val state = remember { PeppersGhostState(Snapshot.withoutReadObservation { velvet }) }
    LaunchedEffect(state) { snapshotFlow { state.velvet }.collect { velvet = it } }
    return state
}

private class Fonts(val serif: FontFamily, val sans: FontFamily)

@Composable
private fun peppersGhostFonts(): Fonts =
    Fonts(
        serif = FontFamily(Font(Res.font.young_serif_regular)),
        sans =
            FontFamily(
                Font(Res.font.instrument_sans_medium, FontWeight.Medium),
                Font(Res.font.instrument_sans_bold, FontWeight.Bold),
            ),
    )

internal val PeppersGhostSounds =
    setOf(
        Sound.GhostGrab,
        Sound.GhostTing,
        Sound.GhostTingLow,
        Sound.GhostSet,
        Sound.GhostFlat,
        Sound.GhostThud,
        Sound.GhostBrush,
        Sound.GhostSlide,
    )

// The chair's speed, in metres a second, at which its slide is loudest.
private const val LoudestSlide = 1.36f
private const val QuietSlide = .02f

// Where the page has put what a tour's finger goes to, in its own dp.
@Stable
internal class PeppersGhostSpots {
    var layout: GhostLayout? = null
    var origin = Offset.Zero
    val swatches = mutableMapOf<Velvet, Offset>()

    fun swatch(velvet: Velvet): Offset? = swatches[velvet]?.let { it - origin }
}

private const val Touch = 48
private const val SheetCorner = 20
private const val DescribedAbove = 1.42f
private val NarrowSheet = 240.dp

@Composable
internal fun PeppersGhostProduct(
    state: PeppersGhostState,
    pictures: GhostPictures,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    sounds: SoundPlayer,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    reducedMotion: Boolean = rememberReducedMotion(),
    onTouch: () -> Unit = {},
    spots: PeppersGhostSpots? = null,
) {
    val density = LocalDensity.current.density
    SideEffect { state.reducedMotion = reducedMotion }
    var said by remember { mutableStateOf("") }
    // Only a change is read out: a space, which isn't spoken, tells a repeat apart.
    val say: (String) -> Unit = { said = if (it == said) "$it\u00A0" else it }
    // A preview is a still of the state it was given.
    if (!LocalInspectionMode.current) FrameLoop(state, text, sounds, say)
    val touched by rememberUpdatedState(onTouch)
    BackSwingsDown(state, onTouch = { touched() })
    var inCart by rememberSaveable { mutableIntStateOf(0) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val fonts = peppersGhostFonts()

    @Composable
    fun sheet(roomForAbout: Float, narrow: Boolean, modifier: Modifier) {
        Sheet(
            state = state,
            text = text,
            colors = colors,
            fonts = fonts,
            roomForAbout = roomForAbout,
            narrow = narrow,
            inCart = inCart,
            bottomInset = bottomInset,
            onSwatchPlaced = { velvet, centre -> spots?.swatches?.put(velvet, centre / density) },
            onPick = {
                touched()
                if (it != state.velvet) {
                    say(text.velvetPicked[it.ordinal])
                    sounds.play(Sound.GhostBrush)
                }
                state.pick(it)
            },
            onAdd = {
                touched()
                inCart++
                say(text.added)
                sounds.play(Sound.GhostSet)
            },
            modifier = modifier,
        )
    }

    @Composable
    fun hero(layout: GhostLayout) {
        SideEffect { spots?.layout = layout }
        Hero(
            state = state,
            pictures = pictures,
            layout = layout,
            text = text,
            colors = colors,
            fonts = fonts,
            sounds = sounds,
            saved = saved,
            onSave = {
                touched()
                saved = it
            },
            onTouch = { touched() },
            onSay = say,
        )
    }

    SubcomposeLayout(
        modifier.background(colors.background).onGloballyPositioned {
            spots?.origin = it.positionInRoot() / density
        },
    ) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // One call site each, whatever the shape, so turning the screen keeps what they hold: the
        // compiled shader, the scroll and the focus.
        fun heroOf(layout: GhostLayout) = subcompose("hero") { hero(layout) }.first()
        fun sheetOf(roomForAbout: Float, narrow: Boolean) =
            subcompose("sheet") {
                    sheet(roomForAbout, narrow, Modifier.verticalScroll(rememberScrollState()))
                }
                .first()
        if (isWideStage(width.toDp(), height.toDp())) {
            val layout = wideGhostLayout(width.toDp().value, height.toDp().value)
            val heroWidth = layout.width.dp.roundToPx()
            val stage = heroOf(layout).measure(Constraints.fixed(heroWidth, height))
            val side =
                sheetOf(roomForAbout = 0f, narrow = (width - heroWidth).toDp() < NarrowSheet)
                    .measure(Constraints.fixed(width - heroWidth, height))
            layout(width, height) {
                stage.place(0, 0)
                side.place(heroWidth, 0)
            }
        } else {
            val overlap = SheetOverlap.dp.roundToPx()
            // The description is shown only where the hero stays tall without it.
            val roomForAbout = height + overlap - width * DescribedAbove
            // A large font makes the sheet taller, until the hero is at its least; then it scrolls.
            val least = minHeroHeight(width.toDp().value).dp.roundToPx()
            val tallest = (height - least + overlap).coerceIn(0, height)
            val bottom =
                sheetOf(roomForAbout, narrow = false).measure(Constraints(width, width, 0, tallest))
            val heroHeight = height - bottom.height + overlap
            val layout = tallGhostLayout(width.toDp().value, heroHeight.toDp().value)
            val stage = heroOf(layout).measure(Constraints.fixed(width, heroHeight))
            layout(width, height) {
                stage.place(0, 0)
                bottom.place(0, height - bottom.height)
            }
        }
    }

    // Read out on a change only, without showing.
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = said
        },
    )
}

@Composable
private fun FrameLoop(
    state: PeppersGhostState,
    text: PeppersGhostText,
    sounds: SoundPlayer,
    say: (String) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val words by rememberUpdatedState(text)
    val speak by rememberUpdatedState(say)
    LaunchedEffect(state, lifecycle, sounds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val slide = sounds.loop(Sound.GhostSlide, volume = 0f)
            try {
                var last = 0L
                while (true) {
                    if (state.idle) {
                        slide.setVolume(0f)
                        snapshotFlow { state.idle }.first { !it }
                        last = 0L
                    }
                    withFrameNanos { now ->
                        val seconds = if (last == 0L) 0f else (now - last) / 1e9f
                        last = now
                        state.advance(seconds) { event ->
                            when (event) {
                                GhostEvent.Stood -> {
                                    sounds.play(Sound.GhostTing)
                                    speak(words.saidGhost)
                                }
                                GhostEvent.Unstood -> sounds.play(Sound.GhostTingLow)
                                GhostEvent.Lit -> {
                                    sounds.play(Sound.GhostSet)
                                    speak(words.saidLit)
                                }
                                GhostEvent.Flat -> {
                                    sounds.play(Sound.GhostFlat)
                                    speak(words.saidBack)
                                }
                            }
                        }
                        val speed = state.slideSpeed
                        slide.setVolume(
                            if (speed > QuietSlide) min(1f, speed / LoudestSlide) else 0f,
                        )
                    }
                }
            } finally {
                slide.stop()
            }
        }
    }
}

// Back swings the photo down first, along with the gesture where the system reports it.
@Composable
private fun BackSwingsDown(state: PeppersGhostState, onTouch: () -> Unit) {
    val lifted by remember(state) { derivedStateOf { state.lifted } }
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = back,
        isBackEnabled = lifted,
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

private const val Slop = 6f

private fun onPill(
    state: PeppersGhostState,
    layout: GhostLayout,
    width: Float,
    at: Offset,
): Boolean {
    val left = layout.gripX + PillRest / 2 - width
    return at.x > left - 6 &&
        at.x < layout.gripX + 32 &&
        kotlin.math.abs(at.y - gripY(layout, state.p)) < 34
}

private fun gripY(layout: GhostLayout, p: Float): Float = mix(layout.gripFrom, layout.gripTo, p)

private fun pillWidth(layout: GhostLayout, p: Float, resting: Float): Float =
    if (layout.pillRests) PillRest else mix(resting, PillRest, smoothStep(.015f, .16f, p))

private fun onChair(state: PeppersGhostState, layout: GhostLayout, at: Offset): Boolean {
    if (!state.chairSolid) return false
    val box = layout.chairBox(state.place)
    return at.x > box.left && at.x < box.right && at.y > box.top - 6 && at.y < box.bottom + 8
}

// A finger anywhere on the hero lifts and lowers it; on the lit chair it moves the chair.
private suspend fun PointerInputScope.heroGestures(
    state: PeppersGhostState,
    layout: () -> GhostLayout,
    pill: () -> Float,
    onTouch: () -> Unit,
    onGrab: () -> Unit,
    onPlaced: (ChairSpot) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val hero = layout()
        val start = down.position / density
        // The header and, where it lies over the photo, the sheet's edge are not the photo.
        val covered = if (hero.wide) 0f else SheetOverlap
        if (down.isConsumed || start.y < HeaderHeight || start.y > hero.height - covered) {
            return@awaitEachGesture
        }
        onTouch()
        val grip = onPill(state, hero, pill(), start)
        val chair = !grip && onChair(state, hero, start)
        val held = if (chair) state.holdChair() else state.holdLift(down.uptimeMillis)
        if (!held) return@awaitEachGesture
        val anchor = hero.screenOfFloor(state.place.x, state.place.z) - start
        var moved = false
        var at = 0f
        var finished = false
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                // A cancelled touch arrives as a finger-up that is already consumed.
                if (change == null || change.isConsumed) break
                val point = change.position / density
                if (!change.pressed) {
                    finished = true
                    when {
                        chair -> {
                            val spot = state.releaseChair()
                            if (moved) onPlaced(spot)
                        }
                        !moved && grip -> {
                            onGrab()
                            state.tapLift()
                        }
                        else -> state.releaseLift(change.uptimeMillis)
                    }
                    change.consume()
                    break
                }
                if (!moved) {
                    val away = point - start
                    if (hypot(away.x, away.y) < Slop) continue
                    moved = true
                    at = state.p
                    onGrab()
                }
                if (chair) {
                    val foot = point + anchor
                    state.dragChair(hero.placeUnder(foot.x, max(hero.horizon + 40, foot.y)))
                } else {
                    val span = hero.gripFrom - hero.gripTo
                    state.dragLift(at + (start.y - point.y) / span, change.uptimeMillis)
                }
                change.consume()
            }
        } finally {
            if (!finished) state.cancelDrag()
        }
    }
}

@Composable
private fun Hero(
    state: PeppersGhostState,
    pictures: GhostPictures,
    layout: GhostLayout,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    fonts: Fonts,
    sounds: SoundPlayer,
    saved: Boolean,
    onSave: (Boolean) -> Unit,
    onTouch: () -> Unit,
    onSay: (String) -> Unit,
) {
    val current by rememberUpdatedState(layout)
    val words by rememberUpdatedState(text)
    val touched by rememberUpdatedState(onTouch)
    val say by rememberUpdatedState(onSay)
    val player by rememberUpdatedState(sounds)
    val grab = { player.play(Sound.GhostGrab) }
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontFamily = fonts.sans, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
    val density = LocalDensity.current
    // Wide enough for its words at any font size.
    val resting =
        remember(text.inYourRoom, label, density) {
            with(density) {
                max(162f, measurer.measure(text.inYourRoom, label).size.width.toDp().value + 76)
            }
        }
    val width by rememberUpdatedState(resting)
    Box(
        Modifier.fillMaxSize().clipToBounds().pointerInput(state) {
            heroGestures(
                state = state,
                layout = { current },
                pill = { pillWidth(current, state.p, width) },
                onTouch = { touched() },
                onGrab = grab,
                onPlaced = {
                    player.play(Sound.GhostThud)
                    say(
                        when (it) {
                            ChairSpot.Back -> words.saidPlacedBack
                            ChairSpot.Close -> words.saidPlacedClose
                            ChairSpot.Room -> words.saidPlaced
                        },
                    )
                },
            )
        },
    ) {
        GhostHero(state, pictures, layout, colors.dark, Modifier.fillMaxSize())
        Chair(state, layout, text, colors, onTouch, onSay)
        Header(state, text, colors, fonts, saved, onSave)
        Pill(state, layout, text, colors, label, resting, onTouch, grab)
    }
}

internal fun headerInk(p: Float, colors: PeppersGhostColors): Color =
    when {
        colors.dark -> lerp(colors.headerInk, colors.headerCream, smoothStep(.15f, .30f, p))
        // Over the photo the dark ink fades out as the backdrop dims, and comes back cream once the
        // room's dark top is behind it: part way, neither would read.
        p < .2f -> colors.headerInk.copy(alpha = 1 - smoothStep(0f, .14f, p))
        else -> colors.headerCream.copy(alpha = smoothStep(.26f, .34f, p))
    }

private const val Heart =
    "M12 19.5C5.5 15 4 12 4 9.3A4.2 4.2 0 0 1 12 7.6a4.2 4.2 0 0 1 8 1.7c0 2.7-1.5 5.7-8 10.2z"
private const val Lamp = "M21.5 17.5h9l3.5 10h-16zM26 27.5v8.5M21.5 36h9"
private const val Rays = "M16.5 32l-2.5 2.5M35.5 32l2.5 2.5M19.8 32.5l-1 3.3M32.2 32.5l1 3.3"

private fun pathOf(data: String): Path = PathParser().parsePathString(data).toPath()

private fun DrawScope.line(path: Path, colour: Color, width: Float, alpha: Float = 1f) {
    drawPath(
        path,
        colour,
        alpha = alpha,
        style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
private fun Header(
    state: PeppersGhostState,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    fonts: Fonts,
    saved: Boolean,
    onSave: (Boolean) -> Unit,
) {
    val heart = remember { pathOf(Heart) }
    Box(Modifier.fillMaxWidth().height(HeaderHeight.dp)) {
        BasicText(
            text.brand,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = Touch.dp),
            style = TextStyle(fontFamily = fonts.serif, fontSize = 16.sp),
            color = ColorProducer { headerInk(state.p, colors) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Canvas(
            Modifier.align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(Touch.dp)
                .toggleable(value = saved, role = Role.Button, onValueChange = onSave)
                .semantics { contentDescription = text.save },
        ) {
            val ink = headerInk(state.p, colors)
            translate24 {
                if (saved) drawPath(heart, ink)
                line(heart, ink, 1.8f)
            }
        }
    }
}

// A 24 unit icon in the middle of its 48 dp target.
private inline fun DrawScope.translate24(draw: DrawScope.() -> Unit) {
    scale(density, pivot = Offset.Zero) {
        drawContext.transform.translate(12f, 12f)
        draw()
    }
}

@Composable
private fun Pill(
    state: PeppersGhostState,
    layout: GhostLayout,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    label: TextStyle,
    resting: Float,
    onTouch: () -> Unit,
    onGrab: () -> Unit,
) {
    val raised by remember(state) { derivedStateOf { state.raised } }
    val lamp = remember { pathOf(Lamp) }
    val rays = remember { pathOf(Rays) }
    val shape = RoundedCornerShape(26.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.layout { measurable, _ ->
                val width = pillWidth(layout, state.p, resting).dp.roundToPx()
                val height = PillRest.dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) {
                    val right = (layout.gripX + PillRest / 2).dp.roundToPx()
                    val middle = gripY(layout, state.p).dp.roundToPx()
                    placeable.place(right - width, middle - height / 2)
                }
            }
            .keepSystemGesturesOff()
            .focusRing(interaction, colors.lamp, corner = PillRest / 2)
            .shadow(6.dp, shape)
            .background(colors.pill)
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionUp,
                    Key.DirectionRight -> state.stepLight(up = true)
                    Key.DirectionDown,
                    Key.DirectionLeft -> state.stepLight(up = false)
                    Key.Enter,
                    Key.NumPadEnter,
                    Key.Spacebar -> {
                        onGrab()
                        state.toggle()
                    }
                    else -> return@onKeyEvent false
                }
                onTouch()
                true
            }
            .focusable(interactionSource = interaction)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                toggleableState = ToggleableState(raised)
                contentDescription = if (raised) text.putBack else text.see
                onClick {
                    onTouch()
                    onGrab()
                    state.toggle()
                    true
                }
                customActions =
                    listOf(
                        CustomAccessibilityAction(text.turnUp) {
                            onTouch()
                            state.stepLight(up = true)
                            true
                        },
                        CustomAccessibilityAction(text.turnDown) {
                            onTouch()
                            state.stepLight(up = false)
                            true
                        },
                    )
            },
    ) {
        if (!layout.pillRests) {
            Text(
                text.inYourRoom,
                modifier =
                    Modifier.align(Alignment.CenterStart)
                        .padding(start = 20.dp)
                        .graphicsLayer {
                            alpha = 1 - smoothStep(0f, .6f, smoothStep(.015f, .16f, state.p))
                        }
                        .clearAndSetSemantics {},
                style = label,
                color = colors.pillInk,
                maxLines = 1,
                softWrap = false,
            )
        }
        Canvas(Modifier.align(Alignment.CenterEnd).size(PillRest.dp)) {
            val light = lampOf(state.p)
            scale(density, pivot = Offset.Zero) {
                line(lamp, colors.pillInk, 1.8f)
                line(rays, colors.lamp, 1.8f, smoothStep(.05f, .7f, light))
                drawArc(
                    colors.lamp,
                    startAngle = -90f,
                    sweepAngle = light * 360,
                    useCenter = false,
                    topLeft = Offset(2.5f, 2.5f),
                    size = Size(47f, 47f),
                    alpha = smoothStep(0f, .03f, light),
                    style = Stroke(3f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

// The chair as something to move without a finger, once the lamp has made it solid enough to hold.
@Composable
private fun Chair(
    state: PeppersGhostState,
    layout: GhostLayout,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    onTouch: () -> Unit,
    onSay: (String) -> Unit,
) {
    val there by remember(state) { derivedStateOf { state.p > .6f } }
    if (!there) return
    fun move(x: Float, z: Float): Boolean {
        onTouch()
        state.nudge(x, z)
        onSay(text.saidPlaced)
        return true
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.layout { measurable, _ ->
                val box = layout.chairBox(state.place)
                val width = box.width.dp.roundToPx()
                val height = box.height.dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) {
                    placeable.place(box.left.dp.roundToPx(), box.top.dp.roundToPx())
                }
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionUp -> move(0f, StepBack)
                    Key.DirectionDown -> move(0f, -StepBack)
                    Key.DirectionLeft -> move(-StepSide, 0f)
                    Key.DirectionRight -> move(StepSide, 0f)
                    else -> false
                }
            }
            .focusRing(interaction, colors.lamp, corner = 14f)
            .focusable(interactionSource = interaction)
            .semantics {
                contentDescription = text.chair
                customActions =
                    listOf(
                        CustomAccessibilityAction(text.moveBack) { move(0f, StepBack) },
                        CustomAccessibilityAction(text.moveForward) { move(0f, -StepBack) },
                        CustomAccessibilityAction(text.moveLeft) { move(-StepSide, 0f) },
                        CustomAccessibilityAction(text.moveRight) { move(StepSide, 0f) },
                    )
            },
    )
}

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

private const val StepBack = .12f
private const val StepSide = .08f

private fun body(fonts: Fonts, size: Float, line: Float, bold: Boolean = false) =
    TextStyle(
        fontFamily = fonts.sans,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        fontSize = size.sp,
        lineHeight = line.sp,
    )

@Composable
private fun Sheet(
    state: PeppersGhostState,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    fonts: Fonts,
    roomForAbout: Float,
    narrow: Boolean,
    inCart: Int,
    bottomInset: Dp,
    onSwatchPlaced: (Velvet, Offset) -> Unit,
    onPick: (Velvet) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val title =
        TextStyle(
            fontFamily = fonts.serif,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            color = colors.ink,
        )
    val side = if (narrow) 12.dp else 20.dp
    val above = if (narrow) 12.dp else 18.dp
    val below = maxOf(if (narrow) 12.dp else 28.dp, bottomInset + 12.dp)
    // A column, but for the description: it is measured after the rest, and left out where they
    // already stand [roomForAbout] pixels tall.
    Layout(
        content = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text.name, modifier = Modifier.weight(1f), style = title)
                Text(text.price, style = title, maxLines = 1)
            }
            Hint(state, text, colors, fonts)
            Text(
                text.about,
                modifier = Modifier.layoutId(About).padding(top = 10.dp),
                style = body(fonts, 14f, 20f),
                color = colors.muted,
            )
            Swatches(state, text, colors, fonts, narrow, onSwatchPlaced, onPick)
            Box(
                Modifier.fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.cta)
                    .clickable(role = Role.Button, onClick = onAdd)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (inCart) {
                        0 -> text.add
                        1 -> text.inCart
                        else -> text.inCartMore(inCart)
                    },
                    style = body(fonts, 15.5f, 20f, bold = true),
                    color = colors.onCta,
                    textAlign = TextAlign.Center,
                )
            }
        },
        modifier =
            Modifier.clip(RoundedCornerShape(topStart = SheetCorner.dp, topEnd = SheetCorner.dp))
                .background(colors.background)
                // Hit testing stops here, so a drag on the sheet's edge never lifts the photo
                // under it.
                .pointerInput(Unit) {}
                .then(modifier)
                .padding(start = side, top = above, end = side, bottom = below),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val rest = measurables.map { if (it.layoutId == About) null else it.measure(loose) }
        val plain = rest.sumOf { it?.height ?: 0 } + above.roundToPx() + below.roundToPx()
        val shown = measurables.mapIndexedNotNull { i, measurable ->
            rest[i] ?: if (plain < roomForAbout) measurable.measure(loose) else null
        }
        layout(
            constraints.constrainWidth(shown.maxOf { it.width }),
            constraints.constrainHeight(shown.sumOf { it.height }),
        ) {
            var y = 0
            for (child in shown) {
                child.place(0, y)
                y += child.height
            }
        }
    }
}

private const val About = "about"

// Three lines that roll up as the photo lifts.
@Composable
private fun Hint(
    state: PeppersGhostState,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    fonts: Fonts,
) {
    val lines = listOf(text.made, text.keepLifting, text.dragChair)
    val shown by
        remember(state) {
            derivedStateOf {
                when {
                    state.p < .2f -> 0
                    state.p < .845f -> 1
                    else -> 2
                }
            }
        }
    // As tall as the tallest of the three, so a narrow sheet or large text wraps them, not cuts
    // them.
    Layout(
        content = {
            for (words in lines) {
                Text(words, style = body(fonts, 13.5f, 20f), color = colors.muted)
            }
        },
        modifier =
            Modifier.padding(top = 1.dp).fillMaxWidth().clipToBounds().clearAndSetSemantics {
                contentDescription = lines[shown]
            },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val height = placeables.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { i, line ->
                line.placeWithLayer(0, 0) {
                    val rolled = smoothStep(.06f, .34f, state.p) + smoothStep(.74f, .95f, state.p)
                    translationY = (i - rolled) * height
                }
            }
        }
    }
}

@Composable
private fun Swatches(
    state: PeppersGhostState,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    fonts: Fonts,
    narrow: Boolean,
    onPlaced: (Velvet, Offset) -> Unit,
    onPick: (Velvet) -> Unit,
) {
    // The name drops under the swatches where the sheet is too narrow to hold both.
    FlowRow(
        // The targets reach past the sheet's margin, so the swatches line up with the text.
        Modifier.padding(top = 9.dp, bottom = 11.dp).fillMaxWidth().widen(7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.semantics { contentDescription = text.velvetGroup }.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (narrow) 0.dp else 4.dp),
        ) {
            for (velvet in Velvet.entries) {
                Swatch(state, velvet, text.velvets[velvet.ordinal], colors.ink, onPlaced, onPick)
            }
        }
        VelvetName(state, text, colors, fonts)
    }
}

// Each swatch, and the name, watches the one thing it shows, so a pick recomposes no more.
@Composable
private fun Swatch(
    state: PeppersGhostState,
    velvet: Velvet,
    name: String,
    ink: Color,
    onPlaced: (Velvet, Offset) -> Unit,
    onPick: (Velvet) -> Unit,
) {
    val selected by remember(state, velvet) { derivedStateOf { state.velvet == velvet } }
    val ring by animateFloatAsState(if (selected) 1f else 0f, tween(durationMillis = 300))
    Box(
        Modifier.size(Touch.dp)
            .selectable(selected = selected, role = Role.RadioButton) { onPick(velvet) }
            .semantics { contentDescription = name }
            .onGloballyPositioned {
                val half = Offset(it.size.width / 2f, it.size.height / 2f)
                onPlaced(velvet, it.positionInRoot() + half)
            }
            .drawBehind {
                val dp = 1.dp.toPx()
                drawCircle(
                    Brush.radialGradient(
                        0f to velvet.swatch[0],
                        .52f to velvet.swatch[1],
                        1f to velvet.swatch[2],
                        center = Offset(8 * dp + 32 * dp * .34f, 8 * dp + 32 * dp * .28f),
                        radius = 32 * dp * .98f,
                    ),
                    radius = 16 * dp,
                )
                if (ring > 0f) {
                    drawCircle(
                        ink,
                        radius = (20.5f * dp - .9f * dp) * mix(.74f, 1f, ring),
                        alpha = ring,
                        style = Stroke(1.8f * dp),
                    )
                }
            },
    )
}

@Composable
private fun VelvetName(
    state: PeppersGhostState,
    text: PeppersGhostText,
    colors: PeppersGhostColors,
    fonts: Fonts,
) {
    val name by remember(state, text) { derivedStateOf { text.velvets[state.velvet.ordinal] } }
    Text(
        name,
        modifier = Modifier.padding(horizontal = 7.dp).clearAndSetSemantics {},
        style = body(fonts, 13.5f, 20f),
        color = colors.ink,
        maxLines = 1,
    )
}

private fun Modifier.widen(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx() * 2
    val placeable =
        measurable.measure(
            constraints.copy(
                minWidth = constraints.minWidth + extra,
                maxWidth = constraints.maxWidth + extra,
            ),
        )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

@Composable
private fun PeppersGhostPreview(p: Float, colors: PeppersGhostColors) {
    val state = remember {
        PeppersGhostState().apply {
            reducedMotion = true
            goTo(p)
            advance(.1f) {}
        }
    }
    val pictures = remember { GhostPictures() }
    PeppersGhostProduct(
        state = state,
        pictures = pictures,
        text = peppersGhostText(),
        colors = colors,
        sounds = SilentSoundPlayer,
        reducedMotion = true,
    )
}

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PeppersGhostPhotoLightPreview() = PeppersGhostPreview(0f, PeppersGhostColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PeppersGhostPhotoDarkPreview() = PeppersGhostPreview(0f, PeppersGhostColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PeppersGhostStoodLightPreview() = PeppersGhostPreview(.532f, PeppersGhostColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PeppersGhostLitDarkPreview() = PeppersGhostPreview(1f, PeppersGhostColors.Dark)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun PeppersGhostWideLightPreview() = PeppersGhostPreview(0f, PeppersGhostColors.Light)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun PeppersGhostWideDarkPreview() = PeppersGhostPreview(1f, PeppersGhostColors.Dark)

@Preview(widthDp = 480, heightDp = 270)
@Composable
private fun PeppersGhostNarrowLightPreview() = PeppersGhostPreview(.532f, PeppersGhostColors.Light)

@Preview(widthDp = 500, heightDp = 270)
@Composable
private fun PeppersGhostNarrowDarkPreview() = PeppersGhostPreview(1f, PeppersGhostColors.Dark)
