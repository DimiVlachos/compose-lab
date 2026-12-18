package dev.dimvlachos.lab.marblecropdemo.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleChiselCrop
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropPlaces
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropSounds
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.MarbleCropColors
import dev.dimvlachos.lab.marblecropdemo.MarbleCropHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable internal fun rememberMarbleCrop(): MarbleCropState = remember { KeptCrop.take() }

// Watch starts the demo afresh, and a new crop would bake its stone again behind a blank frame: a
// flash. So the next run takes over the crop already laid out, back to the whole photo.
private object KeptCrop {
    private var state: MarbleCropState? = null

    fun take(): MarbleCropState {
        val kept = state ?: return MarbleCropState().also { state = it }
        kept.onEvent = null
        kept.onWake = null
        kept.clear()
        return kept
    }
}

@Composable
internal fun MarbleCropDemo(
    state: DemoState,
    crop: MarbleCropState = rememberMarbleCrop(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(MarbleCropSounds)
    SideEffect { crop.reducedMotion = reducedMotion }
    val places = remember { MarbleCropPlaces() }
    val hand = remember(crop) { MarbleCropHand(crop, places) }
    // The script's moves take turns: each waits for the stone before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
            }
        }
        // Back to the whole photo with nothing to undo, so the clip loops.
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                if (!crop.crop.isFull || crop.canUndo) crop.clear()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    // A script the user takes over leaves no fingertip behind.
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val touch = LabTheme.colors.touch
    val screen =
        if (LabTheme.isDark) MarbleCropColors.Dark.screen else MarbleCropColors.Light.screen
    // Shown at the script's pace, but faded out softly when a finger takes over.
    val shown by
        animateFloatAsState(
            hand.shown,
            if (hand.shown > 0f) snap() else tween(200, easing = FastOutSlowInEasing),
        )
    Box(Modifier.fillMaxSize().background(screen).windowInsetsPadding(demoInsets(state))) {
        MarbleChiselCrop(crop, sounds, Modifier.fillMaxSize(), places, onTouch = { hand.stop() })
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val a = shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
