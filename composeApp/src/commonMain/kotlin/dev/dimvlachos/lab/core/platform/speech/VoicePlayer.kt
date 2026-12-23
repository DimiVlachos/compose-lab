package dev.dimvlachos.lab.core.platform.speech

import androidx.compose.runtime.Composable

// Called on the main thread and never blocks it. Its owner calls release.
internal interface VoicePlayer {
    // Seconds into the voice while its clock runs, null otherwise: before a play is heard, once
    // paused and after the end.
    val position: Float?

    // Whether position is what is heard now. Until then it runs ahead by the output's delay.
    val stamped: Boolean

    // Another play while playing moves there.
    fun play(from: Float)

    fun pause()

    // At once, ahead of any play or pause still waiting its turn.
    fun setVolume(v: Float)

    fun release()

    // Unplugged headphones may go unreported while this is off.
    fun watchHeadphones(on: Boolean)

    var onInterrupted: () -> Unit
}

internal interface VoiceFocus {
    fun request(): Boolean

    fun release()

    val screenReader: Boolean
        get() = false

    var onLost: (mayDuck: Boolean) -> Unit
}

internal class PlayClock(
    private val voice: VoicePcm,
    private val joined: Int,
    private val base: Long,
    private val started: Long,
) {
    class Stamp(val frame: Long, val nanos: Long)

    private var stamp: Stamp? = null
    private var asked = 0L

    val stamped: Boolean
        get() = stamp != null

    fun read(now: Long, muted: Boolean, head: () -> Long, ask: () -> Stamp?): Float? {
        // The system asks for this to be rare once the track is under way and has given one.
        if (stamp == null || muted || now - asked >= StampNanos) {
            asked = now
            ask()?.takeIf { it.nanos > started && it.frame > base }?.let { stamp = it }
        }
        val played =
            stamp?.let { it.frame - base + (now - it.nanos) * voice.sampleRate / 1e9 }
                ?: (head() - base).toDouble()
        val at = ((joined + played) / voice.sampleRate).toFloat()
        return at.takeIf { played > 0 && it < voice.seconds }
    }

    private companion object {
        const val StampNanos = 10_000_000_000L
    }
}

@Composable internal expect fun rememberVoicePlayer(voice: VoicePcm): VoicePlayer

@Composable internal expect fun rememberVoiceFocus(): VoiceFocus
