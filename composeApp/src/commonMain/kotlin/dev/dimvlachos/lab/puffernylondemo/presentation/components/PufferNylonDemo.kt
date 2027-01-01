package dev.dimvlachos.lab.puffernylondemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferJacket
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPlayer
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPlayerState
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferSound
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.puffernylondemo.PufferNylonHand
import kotlin.coroutines.cancellation.CancellationException

private fun PufferSound.clip(): Sound =
    when (this) {
        PufferSound.Press -> Sound.PufferPress
        PufferSound.Refill -> Sound.PufferRefill
        PufferSound.Wave -> Sound.PufferWave
        PufferSound.Rustle -> Sound.PufferRustle
    }

private val Clips =
    PufferSound.entries.map { it.clip() }.toSet() + Sound.PufferNoteLow + Sound.PufferNoteHigh

@Stable
internal class PufferNylonRoom(val jacket: PufferJacket = PufferJacket()) {
    val state = PufferPlayerState()
}

// Watch starts the demo afresh: the room is kept, so the jacket is not sewn again, and is let go
// on leaving.
private object KeptRoom {
    class Run(val room: PufferNylonRoom, val number: Int)

    private var kept: PufferNylonRoom? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: PufferNylonRoom().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number != runs) return
        kept = null
        run.room.jacket.close()
    }
}

@Composable
internal fun rememberKeptRoom(): PufferNylonRoom {
    val run = remember { KeptRoom.take() }
    DisposableEffect(run) { onDispose { KeptRoom.release(run) } }
    return run.room
}

@Composable
internal fun PufferNylonDemo(
    state: DemoState,
    room: PufferNylonRoom = rememberKeptRoom(),
    sounds: SoundPlayer = rememberSoundPlayer(Clips),
) {
    val hand = remember(room, state) { PufferNylonHand(room, state) }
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
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing. Keep
    // it above the player: a pause is told to the last added first, so the player lets go quietly
    // before this does.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        PufferPlayer(
            room.state,
            Modifier.fillMaxSize(),
            room.jacket,
            insets = insets,
            onSound = { sounds.play(it.clip()) },
            onNote = { high, rate, volume ->
                sounds.play(if (high) Sound.PufferNoteHigh else Sound.PufferNoteLow, volume, rate)
            },
            onTouch = takeOver,
        )
        Canvas(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * this.density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
