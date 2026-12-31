package dev.dimvlachos.lab.leafveinsdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsArticle
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsEvent
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsKept
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.leafveinsdemo.LeafVeinsHand
import dev.dimvlachos.lab.leafveinsdemo.SeedSavingArticle
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Watch starts the demo afresh: the art and what was read pass on to the next run.
private val KeptLeaf = LeafVeinsKept()

private val LeafVeinsSounds =
    setOf(
        Sound.LeafVeinsVein,
        Sound.LeafVeinsOpen,
        Sound.LeafVeinsLand,
        Sound.LeafVeinsRustleBright,
        Sound.LeafVeinsRustleDull,
    )

private val Pitches = floatArrayOf(659f, 587f, 494f, 440f, 392f, 330f)

private const val ClipPitch = 440f

@Composable
internal fun LeafVeinsDemo(
    state: DemoState,
    reducedMotion: Boolean = rememberReducedMotion(),
    kept: LeafVeinsKept = KeptLeaf,
    sounds: SoundPlayer = rememberSoundPlayer(LeafVeinsSounds),
    painting: CoroutineContext = Dispatchers.Default,
    leaf: LeafVeinsState = remember { LeafVeinsState(reducedMotion, kept.read) },
) {
    val hand = remember(leaf, state) { LeafVeinsHand(leaf, state) }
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
            turn.withLock { if (state.replay || state.recording) hand.begin() }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }
    LeafRustle(leaf, sounds)

    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        LeafVeinsArticle(
            SeedSavingArticle,
            leaf,
            Modifier.fillMaxSize(),
            insets = insets,
            reducedMotion = reducedMotion,
            kept = kept,
            painting = painting,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
            onEvent = {
                when (it) {
                    is LeafVeinsEvent.Vein ->
                        sounds.play(Sound.LeafVeinsVein, rate = Pitches[it.section] / ClipPitch)
                    is LeafVeinsEvent.Opened ->
                        sounds.play(Sound.LeafVeinsOpen, rate = Pitches[it.section] / ClipPitch)
                    LeafVeinsEvent.Landed -> sounds.play(Sound.LeafVeinsLand)
                    is LeafVeinsEvent.Said -> Unit
                }
            },
        )
        Canvas(
            Modifier.fillMaxSize().windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
        ) {
            for (finger in hand.fingers) {
                val a = finger.shown
                if (a <= 0f) continue
                val at = finger.at * this.density
                val k = if (finger.down) .82f else 1f
                scale(k, k, pivot = at) { drawTouch(touch, at, a) }
            }
        }
    }
}

// Two loops of the dry leaf, the bright one giving way to the dull one as the green drains.
@Composable
private fun LeafRustle(leaf: LeafVeinsState, sounds: SoundPlayer) {
    val bright = remember(sounds) { sounds.loop(Sound.LeafVeinsRustleBright, 0f) }
    val dull = remember(sounds) { sounds.loop(Sound.LeafVeinsRustleDull, 0f) }
    DisposableEffect(bright, dull) {
        onDispose {
            bright.stop()
            dull.stop()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(leaf, bright, dull, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                snapshotFlow { leaf.frame }
                    .collect {
                        bright.setVolume(leaf.rustle * (1f - leaf.p))
                        dull.setVolume(leaf.rustle * leaf.p)
                    }
            } finally {
                bright.setVolume(0f)
                dull.setVolume(0f)
            }
        }
    }
}
