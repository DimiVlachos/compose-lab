package dev.dimvlachos.lab.soapdropdemo.presentation.components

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
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapDropOverlay
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapDropState
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapPictures
import dev.dimvlachos.lab.core.presentation.components.soapdrop.SoapSound
import dev.dimvlachos.lab.core.presentation.components.soapdrop.rememberSoapPictures
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.demo.presentation.screen.takeOverOnTouch
import dev.dimvlachos.lab.soapdropdemo.SoapDropDemos
import dev.dimvlachos.lab.soapdropdemo.SoapDropHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val SoapDropSounds = setOf(Sound.SoapDropOpen, Sound.SoapDropClose, Sound.SoapDropPlip)

@Composable
internal fun SoapDropDemo(
    state: DemoState,
    drop: SoapDropState = remember { SoapDropState() },
    sounds: SoundPlayer = rememberSoundPlayer(SoapDropSounds),
    pictures: SoapPictures = rememberSoapPictures(),
) {
    val hand = remember(drop) { SoapDropHand(drop, state) }
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            if (control != SoapDropDemos.Tour) return@setControlTapHandler
            turn.withLock {
                // Taken over by a finger or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                try {
                    hand.play()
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
    // Out of the app a tour ends as under a real finger, or it would play on unseen.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize().takeOverOnTouch(state.replay, takeOver)) {
        SoapDropOverlay(
            state = drop,
            insets = demoInsets(state),
            modifier = Modifier.fillMaxSize(),
            onSound = {
                sounds.play(
                    when (it) {
                        SoapSound.Drop -> Sound.SoapDropOpen
                        SoapSound.Wash -> Sound.SoapDropClose
                        SoapSound.Plip -> Sound.SoapDropPlip
                    },
                )
            },
            onTouch = takeOver,
            pictures = pictures,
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

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun SoapDropDemoLightPreview() = SoapDropDemoPreview(dark = false)

@Preview(widthDp = 427, heightDp = 812)
@Composable
private fun SoapDropDemoDarkPreview() = SoapDropDemoPreview(dark = true)

// The host that renders previews has no SoundPool.
@Composable
private fun SoapDropDemoPreview(dark: Boolean) {
    LabTheme(darkTheme = dark) { SoapDropDemo(DemoState(), sounds = SilentSoundPlayer) }
}
