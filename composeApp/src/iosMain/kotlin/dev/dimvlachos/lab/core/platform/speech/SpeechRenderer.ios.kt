package dev.dimvlachos.lab.core.platform.speech

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.WaveClip
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.ShortVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.pointed
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioBuffer
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisMarker
import platform.AVFAudio.AVSpeechSynthesisMarkerMark
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechSynthesizerDelegateProtocol
import platform.AVFAudio.AVSpeechUtterance
import platform.darwin.NSObject
import platform.posix.memcpy

@Composable
internal actual fun rememberSpeechRenderer(): SpeechRenderer = remember {
    SynthesizerSpeechRenderer()
}

@OptIn(ExperimentalForeignApi::class)
private class SynthesizerSpeechRenderer : SpeechRenderer {
    // Held here because a synthesizer let go goes quiet, and it holds its delegate weakly.
    private var synthesizer: AVSpeechSynthesizer? = null
    private var ends: Ends? = null

    override suspend fun render(sentences: List<String>): List<SpokenSentence>? =
        withContext(SpeechWork) {
            val voice = AVSpeechSynthesisVoice.voiceWithLanguage("en-US")
            ensureActive()
            if (voice == null) return@withContext missing("no en-US voice")
            val render = ++renders
            val events = Channel<SpeechEvent>(Channel.UNLIMITED)
            val utterances = sentences.map { text ->
                AVSpeechUtterance(string = text).also { it.voice = voice }
            }
            fun idOf(utterance: AVSpeechUtterance) = "$render-${utterances.indexOf(utterance)}"
            val ends =
                Ends(
                    finished = { events.trySend(SpeechEvent.End(idOf(it))) },
                    cancelled = {
                        events.trySend(SpeechEvent.Failed(idOf(it), "the synthesizer was stopped"))
                    },
                )
            val synthesizer = AVSpeechSynthesizer()
            synthesizer.delegate = ends
            this@SynthesizerSpeechRenderer.ends = ends
            this@SynthesizerSpeechRenderer.synthesizer = synthesizer
            try {
                utterances.mapIndexed { i, utterance ->
                    ensureActive()
                    val id = "$render-$i"
                    synthesizer.writeUtterance(
                        utterance,
                        toBufferCallback = { buffer -> events.trySend(audio(id, buffer)) },
                        toMarkerCallback = { markers ->
                            markers?.forEach { marker ->
                                events.trySend(mark(id, marker as AVSpeechSynthesisMarker))
                            }
                        },
                    )
                    events.awaitUtterance(id).spoken()
                        ?: return@withContext missing("the voice made no sound")
                }
            } finally {
                synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
                synthesizer.delegate = null
                this@SynthesizerSpeechRenderer.synthesizer = null
                this@SynthesizerSpeechRenderer.ends = null
            }
        }

    // Nothing is left to let go: a render does that itself, off the main thread.
    override fun close() = Unit

    private fun mark(id: String, marker: AVSpeechSynthesisMarker): SpeechEvent {
        if (marker.mark != AVSpeechSynthesisMarkerMark.AVSpeechSynthesisMarkerMarkWord) {
            return SpeechEvent.Alive(id)
        }
        return marker.textRange.useContents {
            val start = location.toInt()
            SpeechEvent.Mark(id, start, start + length.toInt(), marker.byteSampleOffset.toInt())
        }
    }

    // Copied at once: the buffer is the synthesizer's to use again.
    private fun audio(id: String, buffer: AVAudioBuffer?): SpeechEvent {
        if (buffer !is AVAudioPCMBuffer) return SpeechEvent.Failed(id, "not a PCM buffer")
        val format = buffer.format
        val channels = format.channelCount.toInt()
        val stride = buffer.stride.toInt()
        val floats = buffer.floatChannelData
        val shorts = buffer.int16ChannelData
        if (floats == null && shorts == null) {
            return SpeechEvent.Failed(id, "an unknown sample format")
        }
        val frames = buffer.frameLength.toInt()
        val samples =
            if (channels == 1 && stride == 1 && frames > 0) {
                floats?.get(0)?.copy(frames) ?: shorts?.get(0)!!.copy(frames)
            } else {
                FloatArray(frames * channels) { i ->
                    val at = i / channels * stride
                    floats?.get(i % channels)?.get(at)
                        ?: ((shorts?.get(i % channels)?.get(at) ?: 0) / 32768f)
                }
            }
        return SpeechEvent.Audio(
            id,
            WaveClip(format.sampleRate.toInt(), channels, samples),
            format.streamDescription?.pointed?.mBytesPerFrame?.toInt() ?: 1,
        )
    }

    // In one go: these callbacks come on the main thread.
    private fun CPointer<FloatVar>.copy(frames: Int): FloatArray {
        val samples = FloatArray(frames)
        samples.usePinned {
            memcpy(it.addressOf(0), this, (frames * Float.SIZE_BYTES).convert())
        }
        return samples
    }

    private fun CPointer<ShortVar>.copy(frames: Int): FloatArray {
        val samples = ShortArray(frames)
        samples.usePinned {
            memcpy(it.addressOf(0), this, (frames * Short.SIZE_BYTES).convert())
        }
        return FloatArray(frames) { samples[it] / 32768f }
    }

    private fun missing(cause: String): Nothing? {
        Logger.withTag("SoundPlayer").i("voice missing: $cause")
        return null
    }

    private companion object {
        // Looking up a voice blocks while the system loads them, for a minute on a new simulator.
        val SpeechWork = Dispatchers.Default.limitedParallelism(1)

        // Only touched on SpeechWork.
        var renders = 0
    }
}

private class Ends(
    private val finished: (AVSpeechUtterance) -> Unit,
    private val cancelled: (AVSpeechUtterance) -> Unit,
) : NSObject(), AVSpeechSynthesizerDelegateProtocol {
    @ObjCSignatureOverride
    override fun speechSynthesizer(
        synthesizer: AVSpeechSynthesizer,
        didFinishSpeechUtterance: AVSpeechUtterance,
    ) = finished(didFinishSpeechUtterance)

    @ObjCSignatureOverride
    override fun speechSynthesizer(
        synthesizer: AVSpeechSynthesizer,
        didCancelSpeechUtterance: AVSpeechUtterance,
    ) = cancelled(didCancelSpeechUtterance)
}
