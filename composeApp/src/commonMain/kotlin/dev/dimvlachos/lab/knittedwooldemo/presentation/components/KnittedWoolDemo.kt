package dev.dimvlachos.lab.knittedwooldemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitSound
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoom
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoomPictures
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoomState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.knittedwooldemo.KnittedWoolHand
import kotlin.coroutines.cancellation.CancellationException

private fun KnitSound.clip(): Sound =
    when (this) {
        KnitSound.Press -> Sound.KnittedWoolPress
        KnitSound.Needles -> Sound.KnittedWoolNeedles
        KnitSound.Wave -> Sound.KnittedWoolWave
    }

private val Clips = KnitSound.entries.map { it.clip() }.toSet()

@Stable
internal class KnittedWoolRoom {
    val state = KnittedRoomState()
    val pictures = KnittedRoomPictures()
}

// Watch starts the demo afresh: the room is kept, so it does not vanish and bake again, and is let
// go on leaving.
private object KeptRoom {
    class Run(val room: KnittedWoolRoom, val number: Int)

    private var kept: KnittedWoolRoom? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: KnittedWoolRoom().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
private fun rememberKeptRoom(): KnittedWoolRoom {
    val run = remember { KeptRoom.take() }
    DisposableEffect(run) { onDispose { KeptRoom.release(run) } }
    return run.room
}

@Composable
internal fun KnittedWoolDemo(
    state: DemoState,
    room: KnittedWoolRoom = rememberKeptRoom(),
    sounds: SoundPlayer = rememberSoundPlayer(Clips),
) {
    val hand = remember(room, state) { KnittedWoolHand(room.state, state) }
    SideEffect { room.state.onSound = { sounds.play(it.clip()) } }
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

    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        KnittedRoom(
            room.state,
            Modifier.fillMaxSize(),
            room.pictures,
            insets = insets,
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
