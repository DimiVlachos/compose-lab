package dev.dimvlachos.lab.core.platform.speech

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import kotlin.concurrent.Volatile
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.outputLatency
import platform.AVFAudio.setActive
import platform.Foundation.NSData
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.create
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

@Composable
internal actual fun rememberVoicePlayer(voice: VoicePcm): VoicePlayer =
    remember(voice) { WaveVoicePlayer(voice) }

@Composable internal actual fun rememberVoiceFocus(): VoiceFocus = remember { AmbientVoiceFocus() }

// The ambient session mixes with whatever else plays, so there is nothing to ask for.
private class AmbientVoiceFocus : VoiceFocus {
    override fun request() = true

    override fun release() = Unit

    override var onLost: (mayDuck: Boolean) -> Unit = {}
}

// Seeks, plays and pauses block for tens of milliseconds, so they take their turn on a queue of
// their own; everything else, the clock included, stays on the main thread.
@OptIn(ExperimentalForeignApi::class)
private class WaveVoicePlayer(private val voice: VoicePcm) : VoicePlayer {
    private class Clock(val from: Double, val latency: Double)

    private val queue = dispatch_queue_create("dev.dimvlachos.lab.voice", null)
    private val session = AVAudioSession.sharedInstance()

    @Volatile private var player: AVAudioPlayer? = null
    private var clock: Clock? = null
    private var turn = 0
    private var released = false
    private val observers: List<NSObjectProtocol>

    override var onInterrupted: () -> Unit = {}

    init {
        observers =
            listOf(
                observe(
                    AVAudioSessionInterruptionNotification,
                    AVAudioSessionInterruptionTypeKey,
                    AVAudioSessionInterruptionTypeBegan,
                ),
                observe(
                    AVAudioSessionRouteChangeNotification,
                    AVAudioSessionRouteChangeReasonKey,
                    AVAudioSessionRouteChangeReasonOldDeviceUnavailable,
                ),
            )
        inTurn {
            session.setCategory(AVAudioSessionCategoryAmbient, error = null)
            player =
                AVAudioPlayer(data = encodeWave(voice).toData(), error = null).apply {
                    volume = 0f
                    if (!prepareToPlay()) {
                        Logger.withTag("SoundPlayer").w("The voice's player failed")
                    }
                }
        }
    }

    private fun observe(name: String?, key: String?, value: ULong): NSObjectProtocol =
        NSNotificationCenter.defaultCenter.addObserverForName(
            name,
            session,
            NSOperationQueue.mainQueue,
        ) { note ->
            val told = note?.userInfo?.get(key) as? NSNumber
            if (told?.unsignedIntegerValue == value) onInterrupted()
        }

    override val position: Float?
        get() {
            val clock = clock ?: return null
            val player = player ?: return null
            val at = player.currentTime
            return if (player.playing && at > clock.from) (at - clock.latency).toFloat() else null
        }

    // The latency is taken off from the start.
    override val stamped: Boolean
        get() = position != null

    override fun play(from: Float) {
        clock = null
        val turn = ++turn
        inTurn {
            val player = player ?: return@inTurn
            session.setActive(true, error = null)
            player.currentTime = from.toDouble()
            val clock = Clock(player.currentTime, session.outputLatency)
            player.play()
            dispatch_async(dispatch_get_main_queue()) {
                if (turn == this.turn) this.clock = clock
            }
        }
    }

    override fun pause() {
        clock = null
        turn++
        inTurn { player?.pause() }
    }

    override fun setVolume(v: Float) {
        player?.volume = v
    }

    override fun release() {
        if (released) return
        released = true
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        setVolume(0f)
        clock = null
        turn++
        inTurn {
            player?.stop()
            player = null
        }
    }

    // The observers are there from the start.
    override fun watchHeadphones(on: Boolean) = Unit

    private fun inTurn(work: () -> Unit) =
        dispatch_async(queue) {
            // An initializer that returns nil throws here, and nothing above would catch it.
            try {
                work()
            } catch (e: Exception) {
                Logger.withTag("SoundPlayer").w(e) { "The voice's player failed" }
            }
        }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}
