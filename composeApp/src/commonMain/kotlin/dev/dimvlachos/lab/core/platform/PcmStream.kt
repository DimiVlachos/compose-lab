package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

internal const val PcmSampleRate = 44_100
internal const val PcmBlockFrames = PcmSampleRate / 50
internal const val PcmClosingBlocks = 3
private const val ParkAfterMillis = 500L

// Mono samples from -1 to 1 at 44.1 kHz.
internal interface PcmSource {
    fun opened(leadFrames: Int)

    fun render(out: FloatArray, frames: Int)
}

internal interface PcmStream {
    var awake: Boolean

    fun start()

    fun stop()
}

@Composable internal expect fun PlayPcm(source: PcmSource, awake: () -> Boolean)

@Composable
internal fun RunPcmStream(stream: PcmStream, awake: () -> Boolean) {
    val soundOn = LocalSoundOn.current
    val latestAwake by rememberUpdatedState(awake)
    LifecycleResumeEffect(stream, soundOn) {
        if (soundOn) stream.start()
        onPauseOrDispose { stream.stop() }
    }
    LaunchedEffect(stream) {
        snapshotFlow { latestAwake() }
            .collectLatest { isAwake ->
                if (!isAwake) delay(ParkAfterMillis)
                stream.awake = isAwake
            }
    }
}

internal fun rampDown(block: FloatArray, closingBlock: Int) {
    val total = PcmClosingBlocks * PcmBlockFrames
    val before = closingBlock * PcmBlockFrames
    for (n in 0 until PcmBlockFrames) block[n] *= (total - before - n - 1) / total.toFloat()
}
