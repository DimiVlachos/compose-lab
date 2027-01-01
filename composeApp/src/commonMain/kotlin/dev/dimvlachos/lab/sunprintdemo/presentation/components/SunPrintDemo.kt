package dev.dimvlachos.lab.sunprintdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.sunprint.PictureSharing
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintChat
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintEvent
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintState
import dev.dimvlachos.lab.core.presentation.components.sunprint.rememberPictureSharing
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import dev.dimvlachos.lab.sunprintdemo.SunPrintContent
import dev.dimvlachos.lab.sunprintdemo.SunPrintHand
import kotlin.coroutines.cancellation.CancellationException

private val Sounds =
    setOf(
        Sound.SunPrintBrush,
        Sound.SunPrintLift,
        Sound.SunPrintPick,
        Sound.SunPrintDrop,
        Sound.SunPrintWater,
        Sound.SunPrintHum,
    )

// Watch starts the demo afresh; the next run takes the state over, back in the chat.
private object KeptPrint {
    private var state: SunPrintState? = null

    fun take(): SunPrintState? = state?.also { it.reset() }

    fun keep(state: SunPrintState) {
        this.state = state
    }
}

@Composable
private fun rememberSunPrint(): SunPrintState = remember {
    KeptPrint.take() ?: SunPrintState(SunPrintContent.messages).also { KeptPrint.keep(it) }
}

@Composable
internal fun SunPrintDemo(
    state: DemoState,
    print: SunPrintState = rememberSunPrint(),
    sharing: PictureSharing = rememberPictureSharing(),
) {
    val hand = remember(print, state) { SunPrintHand(print, state) }
    DisposableEffect(state, hand) {
        state.setControlTapHandler {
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
    SunPrintSounds(print, rememberSoundPlayer(Sounds))

    val colors = if (LabTheme.colors.isDark) SunPrintColors.Dark else SunPrintColors.Light
    val touch = LabTheme.colors.touch
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(demoInsets(state))
            .pointerInput(state, hand) {
                awaitEachGesture {
                    // Before the chat sees it: the hand's finger must be off first, or the
                    // real one would count as a second finger and be ignored.
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    hand.stop()
                    if (state.replay) state.endReplay()
                }
            },
    ) {
        SunPrintChat(
            print,
            contact = SunPrintContent.Contact,
            status = SunPrintContent.Status,
            initials = SunPrintContent.Initials,
            date = SunPrintContent.Date,
            sharing = sharing,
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

@Composable
private fun SunPrintSounds(print: SunPrintState, sounds: SoundPlayer) {
    DisposableEffect(print, sounds) {
        print.onEvent = { event ->
            when (event) {
                SunPrintEvent.Brush -> sounds.play(Sound.SunPrintBrush)
                SunPrintEvent.Lift -> sounds.play(Sound.SunPrintLift)
                SunPrintEvent.Pick -> sounds.play(Sound.SunPrintPick)
                SunPrintEvent.Drop -> sounds.play(Sound.SunPrintDrop)
                SunPrintEvent.SheetFull,
                SunPrintEvent.Printed,
                SunPrintEvent.Home -> Unit
            }
        }
        onDispose { print.onEvent = {} }
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(print, sounds, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val water = Flowing(sounds, Sound.SunPrintWater)
            val hum = Flowing(sounds, Sound.SunPrintHum)
            try {
                snapshotFlow {
                    print.frame
                    waterVolume(print) to humVolume(print)
                }
                    .collect { (wet, sunny) ->
                        water.at(wet)
                        hum.at(sunny)
                    }
            } finally {
                water.at(0f)
                hum.at(0f)
            }
        }
    }
}

// The prototype's gains, by how fast the water runs and the sun moves.
private fun waterVolume(print: SunPrintState): Float = (print.flow / 700f).coerceIn(0f, 1f) * .055f

private fun humVolume(print: SunPrintState): Float =
    if (print.laying.x > .5f) (print.sweep * 1.6f).coerceIn(0f, 1f) * .022f else 0f

/** A loop that runs only while it can be heard. */
private class Flowing(private val sounds: SoundPlayer, private val sound: Sound) {
    private var loop: SoundLoop? = null

    fun at(volume: Float) {
        if (volume <= 0f) {
            loop?.stop()
            loop = null
        } else {
            val playing = loop ?: sounds.loop(sound, volume).also { loop = it }
            playing.setVolume(volume)
        }
    }
}
