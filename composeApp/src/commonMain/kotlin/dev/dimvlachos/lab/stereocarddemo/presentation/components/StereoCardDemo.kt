package dev.dimvlachos.lab.stereocarddemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoCardState
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoDuplicates
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoPlaces
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.StereoCardColors
import dev.dimvlachos.lab.stereocarddemo.StereoCardHand
import dev.dimvlachos.lab.stereocarddemo.StereoCardPhotos
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun StereoCardDemo(
    state: DemoState,
    cards: StereoCardState = remember { StereoCardState(StereoCardPhotos.all) },
    places: StereoPlaces = remember { StereoPlaces() },
    hand: StereoCardHand = remember(cards, places) { StereoCardHand(cards, places) },
) {
    // The script's steps take turns: each waits for the card to be ready for it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a finger, a key or a screen reader: the rest of the tour stays off.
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

    fun takeOver() {
        hand.stop()
        if (state.replay) state.endReplay()
    }
    // A turn drops the finger's grip and moves the card from under its path.
    LaunchedEffect(state, hand) {
        snapshotFlow { hand.stage() }.collect { if (hand.isOffCourse(it)) takeOver() }
    }

    val colors = if (LabTheme.isDark) StereoCardColors.Dark else StereoCardColors.Light
    val touch = LabTheme.colors.touch
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(demoInsets(state))
            .onSizeChanged { hand.stageWidth = it.width },
    ) {
        StereoDuplicates(
            cards,
            StereoCardPhotos.texts(),
            colors,
            Modifier.fillMaxSize(),
            places,
            // Off while the script runs, so every take is the same.
            tiltEnabled = !state.replay && !state.recording,
            onTouch = ::takeOver,
        )
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
