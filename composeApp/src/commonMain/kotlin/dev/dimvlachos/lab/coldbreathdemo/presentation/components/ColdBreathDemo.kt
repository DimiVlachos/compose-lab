package dev.dimvlachos.lab.coldbreathdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.coldbreathdemo.ColdBreathContent
import dev.dimvlachos.lab.coldbreathdemo.ColdBreathHand
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathPlayer
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathSpots
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathState
import dev.dimvlachos.lab.core.presentation.components.coldbreath.rememberColdBreathState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun ColdBreathDemo(
    state: DemoState,
    film: ColdBreathState = rememberColdBreathState(),
    reducedMotion: Boolean = rememberReducedMotion(),
    preparing: CoroutineContext = Dispatchers.Default,
) {
    val spots = remember { ColdBreathSpots() }
    val hand = remember(film, state) { ColdBreathHand(film, spots, state) }
    // The script's steps take turns: each waits for the one before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a touch, a key or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
            }
        }
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                film.reset()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        ColdBreathPlayer(
            film,
            ColdBreathContent.Episode,
            Modifier.fillMaxSize(),
            insets = demoInsets(state),
            reducedMotion = reducedMotion,
            onTouch = {
                val tookOver = hand.stop()
                if (state.replay) state.endReplay()
                tookOver
            },
            spots = spots,
            preparing = preparing,
        )
        Canvas(Modifier.fillMaxSize()) {
            val alpha = hand.shown
            if (alpha <= 0f) return@Canvas
            val pressed = if (hand.down) .82f else 1f
            scale(pressed, pressed, pivot = hand.at) { drawTouch(touch, hand.at, alpha) }
        }
    }
}

@Composable
private fun ColdBreathPreview(darkTheme: Boolean, cold: Boolean) {
    LabTheme(darkTheme = darkTheme) {
        ColdBreathDemo(
            remember { DemoState() },
            film = remember { ColdBreathState(ColdBreathState.StartPosition, captions = cold) },
        )
    }
}

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun ColdBreathLightPreview() = ColdBreathPreview(darkTheme = false, cold = false)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun ColdBreathDarkPreview() = ColdBreathPreview(darkTheme = true, cold = true)

@Preview(widthDp = 780, heightDp = 360)
@Composable
private fun ColdBreathWidePreview() = ColdBreathPreview(darkTheme = true, cold = true)
