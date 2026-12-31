package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.first

// Android takes the app switcher's picture before the frame that shuts the stone is drawn, so it
// is to take none while the stone is not shut, nor after that until a shut one has been drawn.
@Composable
internal fun keptOutOfRecents(state: GeodeState): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val showing by remember(state) { derivedStateOf { state.opened || state.open > 0f } }
    var kept by remember(state) { mutableStateOf(false) }
    LaunchedEffect(state, lifecycle, showing) {
        if (showing) {
            kept = true
        } else if (kept) {
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            // The first frame only starts drawing the shut stone.
            withFrameNanos {}
            withFrameNanos {}
            kept = false
        }
    }
    return showing || kept
}

// On its own, so that only this composes again at the crack and not the whole screen.
@Composable
internal fun HideFromRecents(state: GeodeState) = KeepOutOfRecents(keptOutOfRecents(state))

@Composable internal expect fun KeepOutOfRecents(kept: Boolean)
