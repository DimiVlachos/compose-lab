package dev.dimvlachos.lab.amberpindemo.presentation.components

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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import dev.dimvlachos.lab.amberpindemo.AmberPinHand
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPhase
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinChat
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinLayout
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinSounds
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.AmberPinColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun rememberAmberPin(): AmberPinState = remember {
    KeptAmber.take() ?: AmberPinState().also { KeptAmber.keep(it) }
}

// Each Watch run takes over the last run's amber, so the chat doesn't flash as it is made again.
private object KeptAmber {
    private var state: AmberPinState? = null

    fun take(): AmberPinState? {
        val kept = state ?: return null
        if (kept.phase != AmberPhase.Idle || kept.pinned || kept.menuOpen) kept.reset()
        return kept
    }

    fun keep(state: AmberPinState) {
        this.state = state
    }
}

@Composable
internal fun AmberPinDemo(
    state: DemoState,
    amber: AmberPinState = rememberAmberPin(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(AmberPinSounds)
    SideEffect { amber.reducedMotion = reducedMotion }
    val layout = remember { AmberPinLayout() }
    val hand = remember(amber, layout) { AmberPinHand(amber, layout) }
    // The script's moves take turns: each waits for the amber before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
            }
        }
        // Back to unpinned if a stopped run left the amber anywhere else, so the clip loops.
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                if (amber.phase != AmberPhase.Idle || amber.pinned || amber.menuOpen) amber.reset()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    // A script the user takes over leaves no fingertip behind.
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val touch = LabTheme.colors.touch
    val density = LocalDensity.current
    Box(
        Modifier.fillMaxSize()
            .background(
                if (LabTheme.isDark) AmberPinColors.Dark.background
                else AmberPinColors.Light.background,
            )
            .windowInsetsPadding(demoInsets(state))
            .pointerInput(state, amber, hand) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
                    // DemoScreen's stage ends the replay before this sees the touch, so the
                    // hand says whether the script is still on.
                    if (!hand.running) return@awaitEachGesture
                    state.endReplay()
                    hand.stop()
                    val at = down.position / density.density
                    if (!(layout.message.contains(at) && amber.takeOverPour())) {
                        amber.reversePour()
                        return@awaitEachGesture
                    }
                    try {
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = e.changes.firstOrNull { it.id == down.id }
                        } while (ch != null && ch.pressed)
                    } finally {
                        amber.takeOverEnd()
                    }
                }
            },
    ) {
        AmberPinChat(amber, layout, sounds, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density.density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
