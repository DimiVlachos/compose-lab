package dev.dimvlachos.lab.vanishingglassdemo.presentation.components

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
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.VanishingGlassEraser
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.VanishingGlassSounds
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.VanishingGlassState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.VanishingGlassColors
import dev.dimvlachos.lab.vanishingglassdemo.VanishingGlassHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun rememberVanishingGlass(): VanishingGlassState {
    val run = remember { KeptGlass.take() }
    DisposableEffect(run) { onDispose { KeptGlass.release(run) } }
    return run.glass
}

// Watch starts the demo afresh, and the pictures would be read again, so the next run takes over
// the editor. Watch disposes the old run just as leaving does, but only after the new one has
// taken it, so the one that lets it go is the last to have taken it.
private object KeptGlass {
    class Run(val glass: VanishingGlassState, val number: Int)

    private var kept: VanishingGlassState? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: VanishingGlassState().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun VanishingGlassDemo(
    state: DemoState,
    glass: VanishingGlassState = rememberVanishingGlass(),
    sounds: SoundPlayer = rememberSoundPlayer(VanishingGlassSounds),
) {
    val hand = remember(glass) { VanishingGlassHand(glass) }
    // The script's steps take turns: each waits for the glass and the oil before it.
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

    val colors = if (LabTheme.isDark) VanishingGlassColors.Dark else VanishingGlassColors.Light
    val touch = LabTheme.colors.touch
    Box(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(demoInsets(state)),
    ) {
        VanishingGlassEraser(glass, Modifier.fillMaxSize(), sounds, takeOver)
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = (glass.photoAt + hand.at) * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassDemoLightPreview() = VanishingGlassDemoPreview(dark = false)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun VanishingGlassDemoDarkPreview() = VanishingGlassDemoPreview(dark = true)

// The host that renders previews has no SoundPool.
@Composable
private fun VanishingGlassDemoPreview(dark: Boolean) {
    val glass = remember { VanishingGlassState() }
    LabTheme(darkTheme = dark) { VanishingGlassDemo(DemoState(), glass, SilentSoundPlayer) }
}
