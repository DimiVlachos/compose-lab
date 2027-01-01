package dev.dimvlachos.lab.peppersghostdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.peppersghost.GhostPictures
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostProduct
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostSounds
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostSpots
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostState
import dev.dimvlachos.lab.core.presentation.components.peppersghost.peppersGhostText
import dev.dimvlachos.lab.core.presentation.components.peppersghost.rememberPeppersGhostState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PeppersGhostColors
import dev.dimvlachos.lab.peppersghostdemo.PeppersGhostHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Watch starts the demo afresh, and reading and baking the pictures again would leave the chair out
// for its first moments. So the next run takes them over, and leaving the demo lets them go.
private object KeptPictures {
    private var pictures = GhostPictures()
    private var holders = 0

    class Hold : RememberObserver {
        val pictures: GhostPictures = KeptPictures.pictures

        // Counted while composing, so a new run is holding before the old one lets go.
        init {
            holders++
        }

        override fun onRemembered() = Unit

        override fun onForgotten() = release()

        override fun onAbandoned() = release()
    }

    private fun release() {
        if (--holders == 0) pictures = GhostPictures()
    }
}

@Composable
internal fun PeppersGhostDemo(
    state: DemoState,
    room: PeppersGhostState = rememberPeppersGhostState(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(PeppersGhostSounds)
    val kept = remember { KeptPictures.Hold() }
    val spots = remember { PeppersGhostSpots() }
    val hand = remember(room, sounds) { PeppersGhostHand(room, spots, sounds) }
    // The script's steps take turns: each waits for the page before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by back, a key or a screen reader: the rest of the tour stays off.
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

    val colors = if (LabTheme.isDark) PeppersGhostColors.Dark else PeppersGhostColors.Light
    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
    ) {
        PeppersGhostProduct(
            state = room,
            pictures = kept.pictures,
            text = peppersGhostText(),
            colors = colors,
            sounds = sounds,
            modifier = Modifier.fillMaxSize(),
            // The sheet reaches the screen's foot and keeps its controls above the bar there.
            bottomInset = insets.asPaddingValues().calculateBottomPadding(),
            reducedMotion = reducedMotion,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
            spots = spots,
        )
        Canvas(Modifier.fillMaxSize()) {
            val shown = hand.shown
            if (shown <= 0f) return@Canvas
            val at = hand.at * density
            val size = if (hand.down) .82f else 1f
            scale(size, size, pivot = at) { drawTouch(touch, at, shown) }
        }
    }
}
