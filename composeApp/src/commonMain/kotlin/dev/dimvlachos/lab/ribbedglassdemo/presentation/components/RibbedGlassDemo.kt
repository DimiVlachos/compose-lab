package dev.dimvlachos.lab.ribbedglassdemo.presentation.components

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.GlassSound
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassApp
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassPictures
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.ribbedglassdemo.RibbedGlassContent
import dev.dimvlachos.lab.ribbedglassdemo.RibbedGlassHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val RibbedGlassSounds =
    setOf(Sound.RibbedGlassTick, Sound.RibbedGlassSlide, Sound.RibbedGlassMelt)

private val GlassSound.clip: Sound
    get() =
        when (this) {
            GlassSound.Tick -> Sound.RibbedGlassTick
            GlassSound.Slide -> Sound.RibbedGlassSlide
            GlassSound.Melt -> Sound.RibbedGlassMelt
        }

@Composable
private fun rememberRibbedGlassPictures(): RibbedGlassPictures {
    val run = remember { KeptPictures.take() }
    DisposableEffect(run) { onDispose { KeptPictures.release(run) } }
    return run.pictures
}

// Watch starts the demo afresh, and the pictures would be decoded again, so the next run takes
// them over. Watch disposes the old run just as leaving does, but only after the new one has
// taken them, so the one that lets them go is the last to have taken them.
private object KeptPictures {
    class Run(val pictures: RibbedGlassPictures, val number: Int)

    private var kept: RibbedGlassPictures? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: RibbedGlassPictures().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun RibbedGlassDemo(
    state: DemoState,
    glass: RibbedGlassState = remember {
        RibbedGlassState(RibbedGlassContent.photos.map { it.author })
    },
    sounds: SoundPlayer = rememberSoundPlayer(RibbedGlassSounds),
    pictures: RibbedGlassPictures = rememberRibbedGlassPictures(),
) {
    val hand = remember(glass, pictures) { RibbedGlassHand(glass, pictures) }
    // The script's steps take turns: each waits for the glass before it.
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

    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        RibbedGlassApp(
            RibbedGlassContent.photos,
            state = glass,
            pictures = pictures,
            insets = demoInsets(state),
            onSound = { sounds.play(it.clip) },
            onTouch = takeOver,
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

// The host that renders previews has no SoundPool.
@Composable
private fun RibbedGlassDemoPreview(dark: Boolean) {
    LabTheme(darkTheme = dark) { RibbedGlassDemo(DemoState(), sounds = SilentSoundPlayer) }
}

@Preview @Composable private fun RibbedGlassDemoDarkPreview() = RibbedGlassDemoPreview(dark = true)

@Preview
@Composable
private fun RibbedGlassDemoLightPreview() = RibbedGlassDemoPreview(dark = false)
