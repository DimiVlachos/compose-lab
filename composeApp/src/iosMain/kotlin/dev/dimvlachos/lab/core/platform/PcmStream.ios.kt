package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeCompletionCallbackType
import platform.AVFAudio.AVAudioPlayerNodeCompletionDataConsumed
import platform.AVFAudio.AVAudioPlayerNodeCompletionDataPlayedBack
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.setActive
import platform.Foundation.NSNotificationCenter
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_SEC
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_attr_make_with_qos_class
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_time
import platform.posix.QOS_CLASS_USER_INTERACTIVE

@Composable
internal actual fun PlayPcm(source: PcmSource, awake: () -> Boolean) {
    val stream = remember(source) { EnginePcmStream(source) }
    RunPcmStream(stream, awake)
}

// Everything but the calls of PcmStream runs on the queue.
@OptIn(ExperimentalForeignApi::class)
internal class EnginePcmStream(
    private val source: PcmSource,
    // An engine rendered by hand, as in a test without an audio output, never reports this one.
    private val rampEnd: AVAudioPlayerNodeCompletionCallbackType =
        AVAudioPlayerNodeCompletionDataPlayedBack,
) : PcmStream {
    enum class Phase {
        Closed,
        Playing,
        Parked,
        Closing,
    }

    val engine = AVAudioEngine()
    val queue =
        dispatch_queue_create(
            "PcmStream",
            dispatch_queue_attr_make_with_qos_class(null, QOS_CLASS_USER_INTERACTIVE, 0),
        )
    var phase = Phase.Closed
        private set

    private val node = AVAudioPlayerNode()
    private val block = FloatArray(PcmBlockFrames)
    private var buffers = emptyList<AVAudioPCMBuffer>()
    private var observers = emptyList<NSObjectProtocol>()
    private var wanted = false
    private var mayPlay = true
    private var run = 0
    private var ramped = 0
    private var warned = false

    override var awake = true
        set(value) {
            field = value
            dispatch_async(queue) {
                mayPlay = value
                if (value && phase == Phase.Parked) play()
                if (!value && phase == Phase.Playing) park()
            }
        }

    override fun start() =
        dispatch_async(queue) {
            wanted = true
            if (phase == Phase.Closed) open()
        }

    override fun stop() =
        dispatch_async(queue) {
            wanted = false
            when (phase) {
                Phase.Playing -> close()
                Phase.Parked -> finish()
                Phase.Closed,
                Phase.Closing -> Unit
            }
        }

    private fun open() {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryAmbient, error = null)
        val center = NSNotificationCenter.defaultCenter
        observers =
            listOf(
                center.addObserverForName(
                    AVAudioEngineConfigurationChangeNotification,
                    engine,
                    null,
                ) { _ ->
                    dispatch_async(queue) { recover() }
                },
                center.addObserverForName(AVAudioSessionInterruptionNotification, session, null) { _
                    ->
                    dispatch_async(queue) { recover() }
                },
            )
        if (buffers.isEmpty()) wire()
        if (mayPlay) play() else phase = Phase.Parked
    }

    private fun wire() {
        val format =
            AVAudioFormat(
                standardFormatWithSampleRate = PcmSampleRate.toDouble(),
                channels = 1u,
            )
        engine.attachNode(node)
        engine.connect(node, to = engine.mainMixerNode, format = format)
        buffers =
            List(QueuedBlocks) {
                checkNotNull(
                        AVAudioPCMBuffer(
                            pCMFormat = format,
                            frameCapacity = PcmBlockFrames.toUInt(),
                        ),
                    )
                    .apply { frameLength = PcmBlockFrames.toUInt() }
            }
    }

    private fun play() {
        phase = Phase.Playing
        // Stopping the node calls back for all that was queued: a new run lets those go.
        run++
        node.stop()
        AVAudioSession.sharedInstance().setActive(true, error = null)
        engine.prepare()
        if (!engine.startAndReturnError(null)) {
            if (!warned) log.w { "Could not start the audio stream" }
            warned = true
            return
        }
        source.opened(QueuedBlocks * PcmBlockFrames)
        buffers.forEach { schedule(it) }
        // Playing on an engine that a route change has just stopped would throw.
        if (engine.running) node.play()
    }

    private fun park() {
        phase = Phase.Parked
        run++
        node.stop()
        engine.pause()
    }

    private fun recover() {
        if (engine.running) return
        when (phase) {
            Phase.Playing -> play()
            Phase.Closing -> finish()
            Phase.Closed,
            Phase.Parked -> Unit
        }
    }

    private fun close() {
        if (!engine.running) return finish()
        phase = Phase.Closing
        ramped = 0
        val closing = run
        // An interruption can keep the ramp from ever being played back.
        dispatch_after(
            dispatch_time(DISPATCH_TIME_NOW, ClosingLimitSeconds * NSEC_PER_SEC.toLong()),
            queue,
        ) {
            if (closing == run) finish()
        }
    }

    private fun finish() {
        run++
        phase = Phase.Closed
        node.stop()
        engine.stop()
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observers = emptyList()
        if (wanted) open()
    }

    private fun schedule(buffer: AVAudioPCMBuffer) {
        if (phase == Phase.Closing && ramped == PcmClosingBlocks) return
        source.render(block, PcmBlockFrames)
        if (phase == Phase.Closing) rampDown(block, ramped++)
        val samples = checkNotNull(checkNotNull(buffer.floatChannelData)[0])
        for (n in 0 until PcmBlockFrames) samples[n] = block[n]
        val scheduled = run
        if (phase == Phase.Closing && ramped == PcmClosingBlocks) {
            node.scheduleBuffer(buffer, rampEnd) {
                dispatch_async(queue) { if (scheduled == run) finish() }
            }
        } else {
            node.scheduleBuffer(buffer, AVAudioPlayerNodeCompletionDataConsumed) {
                dispatch_async(queue) { if (scheduled == run) schedule(buffer) }
            }
        }
    }

    private companion object {
        const val QueuedBlocks = 6
        const val ClosingLimitSeconds = 1L
        val log = Logger.withTag("SoundPlayer")
    }
}
