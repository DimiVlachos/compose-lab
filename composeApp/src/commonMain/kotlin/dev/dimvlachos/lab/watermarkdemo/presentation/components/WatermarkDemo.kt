package dev.dimvlachos.lab.watermarkdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkInfo
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkMessage
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkSounds
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.WatermarkColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.watermark_delivered_at
import dev.dimvlachos.lab.resources.watermark_read_at
import dev.dimvlachos.lab.resources.watermark_reader
import dev.dimvlachos.lab.resources.watermark_sent_at
import dev.dimvlachos.lab.watermarkdemo.WatermarkHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

// Watch composes the demo afresh; the next run takes over the message as it was, and lowers it
// with the normal tween if it was left up.
private object KeptWatermark {
    var state: WatermarkState? = null
}

@Composable
internal fun rememberWatermark(): WatermarkState = remember {
    KeptWatermark.state ?: WatermarkState().also { KeptWatermark.state = it }
}

@Composable
internal fun WatermarkDemo(
    state: DemoState,
    message: WatermarkState = rememberWatermark(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(WatermarkSounds)
    SideEffect { message.reducedMotion = reducedMotion }
    LaunchedEffect(message) { message.lowerFirst() }
    val hand = remember(message) { WatermarkHand(message) }
    // The script's moves take turns: on a slow device one can run past its slot, and the next
    // waits for it rather than moving the finger at the same time.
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
        state.setFeedResetHandler { turn.withLock { hand.handBack() } }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    // A script the user takes over leaves no fingertip behind.
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val dark = LabTheme.isDark
    val colors = if (dark) WatermarkColors.Dark else WatermarkColors.Light
    val info =
        WatermarkInfo(
            sent = stringResource(Res.string.watermark_sent_at),
            delivered = stringResource(Res.string.watermark_delivered_at),
            readBy = stringResource(Res.string.watermark_reader),
            readAt = stringResource(Res.string.watermark_read_at),
        )
    val touch = LabTheme.colors.touch
    val insets =
        if (state.recording) WindowInsets(0)
        else
            WindowInsets.systemBars
                .union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    Box(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
        WatermarkMessage(message, info, colors, sounds, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
