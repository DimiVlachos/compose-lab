package dev.dimvlachos.lab.waterglassdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.components.waterglass.Place
import dev.dimvlachos.lab.core.presentation.components.waterglass.WallOverrun
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassPictures
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassRoute
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassSound
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassState
import dev.dimvlachos.lab.core.presentation.components.waterglass.glassPlan
import dev.dimvlachos.lab.core.presentation.components.waterglass.rememberWaterGlassFont
import dev.dimvlachos.lab.core.presentation.components.waterglass.wideGlassPlan
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.waterglass_boston
import dev.dimvlachos.lab.resources.waterglass_boston_airport
import dev.dimvlachos.lab.resources.waterglass_denver
import dev.dimvlachos.lab.resources.waterglass_denver_airport
import dev.dimvlachos.lab.resources.waterglass_title
import dev.dimvlachos.lab.waterglassdemo.Booking
import dev.dimvlachos.lab.waterglassdemo.WaterGlassHand
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

private val WaterGlassSounds =
    setOf(Sound.WaterGlassTouch, Sound.WaterGlassSet, Sound.WaterGlassSlide)

private val WaterGlassSound.clip: Sound
    get() =
        when (this) {
            WaterGlassSound.Touch -> Sound.WaterGlassTouch
            WaterGlassSound.Set -> Sound.WaterGlassSet
        }

// The water's sound at full volume is the glass crossing this much faster than once a second.
private const val SlideGain = .6f

private const val PaneShare = .55f
private const val WideCardCorner = 22f
private const val TitleHeight = 44f
private const val LeastTitleFoot = 52f
// The airports' cap: a larger title would reach the glass.
private const val TitleFontLimit = 1.3f
private const val LeastWidth = 240f
private const val LeastHeight = 200f

// The card's parts around the fares: its date row, the button and the gaps.
private const val AroundFares = 122f
private const val LeastRow = 52f
private const val TallestRow = 64f
private const val Fewest = 2
private const val Most = 6

private class SlideSound(private val sounds: SoundPlayer) {
    private var loop: SoundLoop? = null

    fun at(speed: Float) {
        if (speed <= 0f) return stop()
        val playing = loop ?: sounds.loop(Sound.WaterGlassSlide, 0f).also { loop = it }
        playing.setVolume(min(1f, speed * SlideGain))
    }

    fun stop() {
        loop?.stop()
        loop = null
    }
}

@Composable
private fun rememberWaterGlassPictures(): WaterGlassPictures {
    val run = remember { KeptPictures.take() }
    DisposableEffect(run) { onDispose { KeptPictures.release(run) } }
    return run.pictures
}

// Watch starts the demo afresh, and the glass would be baked again, so the next run takes the
// pictures over. Watch disposes the old run just as leaving does, but only after the new one has
// taken them, so the one that lets them go is the last to have taken them.
private object KeptPictures {
    class Run(val pictures: WaterGlassPictures, val number: Int)

    private var kept: WaterGlassPictures? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: WaterGlassPictures().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun WaterGlassDemo(
    state: DemoState,
    glass: WaterGlassState = remember { WaterGlassState() },
    booking: Booking = remember { Booking() },
    sounds: SoundPlayer = rememberSoundPlayer(WaterGlassSounds),
    pictures: WaterGlassPictures = rememberWaterGlassPictures(),
) {
    val hand = remember(glass) { WaterGlassHand(glass) }
    // The script's steps take turns: each waits for the one before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a finger or a screen reader: the rest of the tour stays off.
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
    val touched by rememberUpdatedState(takeOver)
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val slide = remember(sounds) { SlideSound(sounds) }
    DisposableEffect(slide) { onDispose { slide.stop() } }

    val colors = if (LabTheme.isDark) WaterGlassColors.Dark else WaterGlassColors.Light
    val insets = demoInsets(state)
    val font = rememberWaterGlassFont()
    val boston =
        Place(
            stringResource(Res.string.waterglass_boston),
            stringResource(Res.string.waterglass_boston_airport),
        )
    val denver =
        Place(
            stringResource(Res.string.waterglass_denver),
            stringResource(Res.string.waterglass_denver_airport),
        )

    val touch = LabTheme.colors.touch
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(colors.app)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched()
                }
            },
    ) {
        val density = LocalDensity.current
        val foot = insets.getBottom(density) / density.density
        val wide = isWideStage(maxWidth, maxHeight)
        // Smaller than any real window, but a pass at no size must not turn the sizes negative.
        val width = max(maxWidth.value * if (wide) PaneShare else 1f, LeastWidth)
        val height = max(maxHeight.value - foot, LeastHeight)

        val titled =
            TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Bold,
                fontSize = with(density) { (21 * min(fontScale, TitleFontLimit)).dp.toSp() },
                letterSpacing = (-.015f).em,
            )
        val title = stringResource(Res.string.waterglass_title)
        val measurer = rememberTextMeasurer()
        val titleHigh =
            max(
                TitleHeight,
                measurer.measure(title, titled).size.height / density.density,
            )
        val plan =
            remember(wide, width, height, titleHigh) {
                if (wide) wideGlassPlan(width, height, max(LeastTitleFoot, titleHigh))
                else glassPlan(width, height)
            }
        SideEffect { hand.plan = plan }
        val leftInset = insets.getLeft(density, LocalLayoutDirection.current) / density.density
        // Under the card's corners and the insets, which the strip's own bounds stop short of.
        val overrun =
            if (wide) WallOverrun(left = leftInset, right = WideCardCorner, foot = foot)
            else WallOverrun()

        val cardHigh = if (wide) height else height - plan.cardTop
        val room = cardHigh - AroundFares
        val rows = floor(room / LeastRow).toInt().coerceIn(Fewest, Most)
        val rowHeight = max(0f, min(TallestRow, room / rows)).dp

        val strip: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier) {
                WaterGlassRoute(
                    glass,
                    boston,
                    denver,
                    plan,
                    wide,
                    Modifier.fillMaxSize(),
                    overrun = overrun,
                    pictures = pictures,
                    onSound = { sounds.play(it.clip) },
                    onSwap = { booking.routeSwapped() },
                    onSlide = slide::at,
                    onTouch = takeOver,
                )
                // Over the strip, and after it, so that the strip hides nothing of the title.
                Box(
                    Modifier.padding(horizontal = 20.dp).heightIn(min = TitleHeight.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicText(
                        title,
                        Modifier.semantics { heading() },
                        style = titled.copy(color = pictures.shown(plan, colors).ink),
                    )
                }
            }
        }
        val card: @Composable (Modifier, Shape) -> Unit = { modifier, shape ->
            FareCard(
                glass,
                booking,
                colors,
                font,
                rowHeight,
                shape,
                insets.only(WindowInsetsSides.Bottom),
                takeOver,
                modifier,
            )
        }
        if (wide) {
            val direction = LocalLayoutDirection.current
            // The light falls from one side and the script's finger goes by the stage's left
            // edge, so the panes keep their places and only what is in them mirrors.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        strip(Modifier.width(width.dp).height(height.dp))
                        card(
                            Modifier.weight(1f).fillMaxHeight(),
                            AbsoluteRoundedCornerShape(
                                topLeft = WideCardCorner.dp,
                                bottomLeft = WideCardCorner.dp,
                            ),
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                strip(Modifier.fillMaxWidth().height(plan.cardTop.dp))
                card(
                    Modifier.fillMaxWidth().weight(1f),
                    RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                )
            }
        }

        // The strip stands at the stage's corner, so the finger's place is the same on both.
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density.density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
