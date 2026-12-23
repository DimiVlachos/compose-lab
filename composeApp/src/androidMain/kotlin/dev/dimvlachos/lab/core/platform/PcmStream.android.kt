package dev.dimvlachos.lab.core.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import java.util.concurrent.locks.LockSupport
import kotlin.math.max

@Composable
internal actual fun PlayPcm(source: PcmSource, awake: () -> Boolean) {
    val stream = remember(source) { TrackPcmStream(source) }
    RunPcmStream(stream, awake)
}

private const val BufferBlocks = 3
private const val PadBlocks = 2
private const val DrainMillis = 300L
private val log = Logger.withTag("SoundPlayer")

private class TrackPcmStream(private val source: PcmSource) : PcmStream {
    private var current: TrackRun? = null

    override var awake = true
        set(value) {
            field = value
            current?.setAwake(value)
        }

    override fun start() {
        val old = current
        if (old != null && !old.closing) return
        current = TrackRun(source, awake, old).also { it.start() }
    }

    override fun stop() {
        current?.close()
    }
}

// The track belongs to this thread alone, so nothing can touch it once it is released.
private class TrackRun(
    private val source: PcmSource,
    @Volatile private var awake: Boolean,
    private var previous: TrackRun?,
) : Thread("PcmStream") {
    @Volatile
    var closing = false
        private set

    fun setAwake(value: Boolean) {
        awake = value
        LockSupport.unpark(this)
    }

    fun close() {
        closing = true
        LockSupport.unpark(this)
    }

    override fun run() {
        previous?.join()
        previous = null
        if (closing) return
        var track: AudioTrack? = null
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            track = openTrack()
            play(track)
        } catch (e: Exception) {
            log.w(e) { "The audio stream ended" }
        } finally {
            track?.release()
        }
    }

    private fun openTrack(): AudioTrack {
        val format =
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(PcmSampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        val smallest =
            AudioTrack.getMinBufferSize(
                PcmSampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_FLOAT,
            )
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(max(smallest, BufferBlocks * PcmBlockFrames * Float.SIZE_BYTES))
            .build()
    }

    private fun play(track: AudioTrack) {
        val block = FloatArray(PcmBlockFrames)
        var written = 0
        var playing = false
        while (!closing) {
            if (!awake) {
                if (playing) track.pause()
                playing = false
                LockSupport.park(this)
                continue
            }
            if (!playing) {
                track.flush()
                written = 0
                source.opened(track.bufferSizeInFrames)
                track.play()
                playing = true
            }
            source.render(block, PcmBlockFrames)
            write(track, block)
            written += PcmBlockFrames
        }
        if (playing) {
            for (i in 0 until PcmClosingBlocks) {
                source.render(block, PcmBlockFrames)
                rampDown(block, i)
                write(track, block)
                written += PcmBlockFrames
            }
            // The mixer leaves a last part shorter than its own period unplayed until stop, so
            // silence takes that place instead of the end of the ramp.
            block.fill(0f)
            repeat(PadBlocks) { write(track, block) }
        }
        // Read before the buffer drains, which would itself count as an underrun.
        val underruns = track.underrunCount
        log.i { "underrunCount $underruns" }
        if (playing) awaitPlayed(track, written)
        track.stop()
    }

    private fun write(track: AudioTrack, block: FloatArray) {
        var sent = 0
        while (sent < block.size) {
            val n = track.write(block, sent, block.size - sent, AudioTrack.WRITE_BLOCKING)
            check(n > 0) { "AudioTrack.write returned $n" }
            sent += n
        }
    }

    private fun awaitPlayed(track: AudioTrack, frames: Int) {
        val deadline = SystemClock.uptimeMillis() + DrainMillis
        // Subtracted, not compared: the playback head is a counter that wraps.
        while (frames - track.playbackHeadPosition > 0 && SystemClock.uptimeMillis() < deadline) {
            sleep(5)
        }
    }
}
