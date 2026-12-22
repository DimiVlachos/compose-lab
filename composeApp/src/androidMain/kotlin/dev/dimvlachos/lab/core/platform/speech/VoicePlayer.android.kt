package dev.dimvlachos.lab.core.platform.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Composable
internal actual fun rememberVoicePlayer(voice: VoicePcm): VoicePlayer {
    val context = LocalContext.current.applicationContext
    return remember(context, voice) { TrackVoicePlayer(context, voice) }
}

@Composable
internal actual fun rememberVoiceFocus(): VoiceFocus {
    val context = LocalContext.current.applicationContext
    return remember(context) { SystemVoiceFocus(context) }
}

private val SpeechAttributes: AudioAttributes =
    AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

// Seeks, plays and pauses take their turn on a thread of their own; everything else, the clock
// included, stays on the main thread.
private class TrackVoicePlayer(private val context: Context, private val voice: VoicePcm) :
    VoicePlayer {
    private val thread = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var track: AudioTrack? = null
    private var clock: PlayClock? = null
    private val timestamp = AudioTimestamp()
    private var turn = 0
    private var volume = 0f
    private var released = false
    private var listening = false

    override var onInterrupted: () -> Unit = {}

    private val unplugged =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onInterrupted()
        }

    init {
        inTurn { track = staticTrack() }
    }

    override val position: Float?
        get() {
            val track = track ?: return null
            return clock?.read(System.nanoTime(), muted = volume == 0f, { track.head() }) {
                if (track.getTimestamp(timestamp)) {
                    PlayClock.Stamp(timestamp.framePosition, timestamp.nanoTime)
                } else {
                    null
                }
            }
        }

    override val stamped: Boolean
        get() = clock?.stamped == true

    override fun play(from: Float) {
        clock = null
        val turn = ++turn
        inTurn {
            val track = track ?: return@inTurn
            track.pause()
            track.settle()
            val frame = (from * voice.sampleRate).roundToInt().coerceIn(0, voice.samples.size - 1)
            track.setPlaybackHeadPosition(frame)
            val clock = PlayClock(voice, frame, track.head(), System.nanoTime())
            track.play()
            main.post { if (turn == this.turn) this.clock = clock }
        }
    }

    override fun pause() {
        clock = null
        turn++
        inTurn { track?.pause() }
    }

    override fun setVolume(v: Float) {
        volume = v
        track?.setVolume(v)
    }

    override fun release() {
        if (released) return
        setVolume(0f)
        clock = null
        turn++
        watchHeadphones(false)
        inTurn {
            track?.release()
            track = null
        }
        released = true
        thread.shutdown()
    }

    override fun watchHeadphones(on: Boolean) = inTurn { listenForUnplugging(on) }

    private fun inTurn(work: () -> Unit) {
        if (released) return
        thread.execute {
            try {
                work()
            } catch (e: Exception) {
                Logger.withTag("SoundPlayer").w(e) { "The voice's track failed" }
            }
        }
    }

    private fun staticTrack(): AudioTrack {
        val track =
            AudioTrack.Builder()
                .setAudioAttributes(SpeechAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(voice.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(voice.samples.size * 2)
                .build()
        track.setVolume(0f)
        val written = track.write(voice.samples, 0, voice.samples.size)
        check(written == voice.samples.size) { "Wrote $written of ${voice.samples.size}" }
        return track
    }

    private fun AudioTrack.head(): Long = playbackHeadPosition.toLong() and 0xffffffffL

    // The mixer may still take a buffer after a pause, also one made a moment before this play, and
    // it would count towards the play.
    private fun AudioTrack.settle() {
        var last = head()
        repeat(5) {
            Thread.sleep(10)
            val now = head()
            if (now == last) return
            last = now
        }
    }

    private fun listenForUnplugging(on: Boolean) {
        if (on == listening) return
        if (on) {
            ContextCompat.registerReceiver(
                context,
                unplugged,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        } else {
            context.unregisterReceiver(unplugged)
        }
        listening = on
    }
}

private class SystemVoiceFocus(context: Context) : VoiceFocus {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)

    override val screenReader: Boolean
        get() = accessibility.isTouchExplorationEnabled

    override var onLost: (mayDuck: Boolean) -> Unit = {}

    private val focus =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(SpeechAttributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(
                { change ->
                    if (change < 0) {
                        onLost(change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
                    }
                },
                Handler(Looper.getMainLooper()),
            )
            .build()

    override fun request(): Boolean =
        audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    override fun release() {
        audio.abandonAudioFocusRequest(focus)
    }
}
