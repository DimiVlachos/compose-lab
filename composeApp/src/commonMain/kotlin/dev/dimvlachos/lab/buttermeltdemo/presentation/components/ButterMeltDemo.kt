package dev.dimvlachos.lab.buttermeltdemo.presentation.components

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
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.buttermeltdemo.ButterMeltHand
import dev.dimvlachos.lab.buttermeltdemo.ButterMeltRecipes
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltKept
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltList
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltState
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterSound
import dev.dimvlachos.lab.core.presentation.components.buttermelt.rememberButterMeltKept
import dev.dimvlachos.lab.core.presentation.components.buttermelt.rememberButterMeltText
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.coroutines.cancellation.CancellationException

// Below this the sizzle can't be heard.
private const val Quiet = .02f

private fun ButterSound.clip(): Sound =
    when (this) {
        ButterSound.Drop -> Sound.ButterMeltDrop
        ButterSound.Land -> Sound.ButterMeltLand
        ButterSound.Back -> Sound.ButterMeltBack
    }

private val Clips = ButterSound.entries.map { it.clip() }.toSet() + Sound.ButterMeltSizzle

@Composable
private fun ButterSizzle(list: ButterMeltState, sounds: SoundPlayer) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(list, sounds, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var sizzle: SoundLoop? = null
            try {
                // The heat is no state of its own: it moves only with the frame.
                snapshotFlow {
                    list.frame
                    list.heat
                }
                    .collect { heat ->
                        if (heat > Quiet) {
                            val loop =
                                sizzle
                                    ?: sounds.loop(Sound.ButterMeltSizzle, 0f).also { sizzle = it }
                            loop.setVolume(heat)
                        } else {
                            sizzle?.stop()
                            sizzle = null
                        }
                    }
            } finally {
                sizzle?.stop()
            }
        }
    }
}

@Composable
internal fun ButterMeltDemo(
    state: DemoState,
    list: ButterMeltState = remember { ButterMeltState(ButterMeltRecipes) },
    kept: ButterMeltKept = rememberButterMeltKept(),
    sounds: SoundPlayer = rememberSoundPlayer(Clips),
) {
    val hand = remember(list, kept, state) { ButterMeltHand(list, kept, state) }
    DisposableEffect(state, hand) {
        state.setControlTapHandler {
            // Taken over by a touch, a key or a screen reader: the tour stays off.
            if (!state.replay && !state.recording) return@setControlTapHandler
            try {
                hand.play()
            } catch (e: CancellationException) {
                hand.stop()
                throw e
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
    ButterSizzle(list, sounds)

    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        ButterMeltList(
            list,
            rememberButterMeltText(list.rows.size),
            if (LabTheme.isDark) ButterMeltColors.Dark else ButterMeltColors.Light,
            Modifier.fillMaxSize(),
            kept,
            insets,
            onSound = { sounds.play(it.clip()) },
            onTouch = takeOver,
        )
        Canvas(
            Modifier.fillMaxSize().windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
        ) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * this.density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
