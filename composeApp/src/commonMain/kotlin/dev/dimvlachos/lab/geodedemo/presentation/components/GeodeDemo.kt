package dev.dimvlachos.lab.geodedemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeAlbums
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePictures
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeSounds
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeState
import dev.dimvlachos.lab.core.presentation.components.geode.rememberGeodeState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.GeodeColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.geodedemo.GeodeContent
import dev.dimvlachos.lab.geodedemo.GeodeHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The fingerprint is simulated: the ring sweeps, and the answer is yes.
private const val RingMs = 450L

// Watch starts the demo afresh, and reading the pictures again would leave the stone flat for its
// first moments, so they are kept. The photos behind the unlock are not among them.
private val KeptPictures by lazy { GeodePictures() }

@Composable
internal fun GeodeDemo(
    state: DemoState,
    geode: GeodeState =
        rememberGeodeState(GeodeContent.photos) {
            delay(RingMs)
            true
        },
    sounds: SoundPlayer = rememberSoundPlayer(GeodeSounds),
) {
    val hand = remember(geode) { GeodeHand(geode) }
    // The script's steps take turns: each waits for the stone before it.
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
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val colors = if (LabTheme.isDark) GeodeColors.Dark else GeodeColors.Light
    val touch = LabTheme.colors.touch
    Box(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(demoInsets(state)),
    ) {
        GeodeAlbums(
            geode,
            GeodeContent.albums,
            GeodeContent.Pebble,
            GeodeContent.photos,
            Modifier.fillMaxSize(),
            pictures = KeptPictures,
            sounds = sounds,
            onTouch = takeOver,
        )
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = hand.at) { drawTouch(touch, hand.at, a) }
        }
    }
}

// The host that renders previews has no SoundPool.
@Composable
private fun GeodeDemoPreview(dark: Boolean) {
    LabTheme(darkTheme = dark) { GeodeDemo(DemoState(), sounds = SilentSoundPlayer) }
}

@Preview @Composable private fun GeodeDemoDarkPreview() = GeodeDemoPreview(dark = true)

@Preview @Composable private fun GeodeDemoLightPreview() = GeodeDemoPreview(dark = false)
