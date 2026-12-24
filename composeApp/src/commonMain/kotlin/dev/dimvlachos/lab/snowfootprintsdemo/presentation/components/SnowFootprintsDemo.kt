package dev.dimvlachos.lab.snowfootprintsdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFootprintsMap
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFootprintsSounds
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFootprintsState
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowScene
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowSoundBoard
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.snowfootprintsdemo.SnowFootprintsDemos
import dev.dimvlachos.lab.snowfootprintsdemo.SnowFootprintsHand
import dev.dimvlachos.lab.snowfootprintsdemo.SnowFootprintsWalk
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Watch starts the demo afresh, and baking the ground again would leave the stage plain for its
// first moments, so the next run takes the scene over. Closing the demo drops it: the ground is
// large.
private object KeptSnow {
    var scene: SnowScene? = null
}

@Composable
internal fun rememberSnowScene(): SnowScene {
    val scene = remember {
        KeptSnow.scene?.also { it.state.reset() }
            ?: SnowScene(SnowFootprintsState(SnowFootprintsWalk.names))
    }
    // A restart disposes the old run before this one's effects, so the scene is kept again.
    DisposableEffect(scene) {
        KeptSnow.scene = scene
        onDispose { KeptSnow.scene = null }
    }
    return scene
}

@Composable
internal fun SnowFootprintsDemo(
    state: DemoState,
    scene: SnowScene = rememberSnowScene(),
    bakeOn: CoroutineContext = Dispatchers.Default,
) {
    val hand = remember(scene) { SnowFootprintsHand(scene.state) { scene.toggleAt } }
    // The script's steps take turns: each waits for the one before it.
    val turn = remember { Mutex() }
    // Ben walks from the first frame, and a clip must open silent: a sound there means something
    // else was playing on the phone.
    var hushed by remember(state) { mutableStateOf(state.recording) }
    var rehearsed by remember(state) { mutableStateOf(false) }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a touch, a key or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                hushed = false
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
                // A recording plays the script twice and keeps the second: only the first puts the
                // trail back, or the clip would show it.
                if (state.recording && !rehearsed && control == SnowFootprintsDemos.Share) {
                    rehearsed = true
                    hushed = true
                    scene.startOver()
                }
            }
        }
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val player = rememberSoundPlayer(SnowFootprintsSounds)
    val sounds = remember(player) { SnowSoundBoard(player) }
    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        SnowFootprintsMap(
            scene,
            SnowFootprintsWalk.friend,
            insets = insets,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
            onEvent = { if (!hushed) sounds.hear(it) },
            bakeOn = bakeOn,
        )
        Canvas(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
            val alpha = hand.shown
            if (alpha <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, alpha) }
        }
    }
}
