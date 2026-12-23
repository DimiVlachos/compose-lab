package dev.dimvlachos.lab.core.platform.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.decodeWave
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal actual fun rememberSpeechRenderer(): SpeechRenderer {
    val context = LocalContext.current.applicationContext
    return remember(context) { EngineSpeechRenderer(context) }
}

private class EngineSpeechRenderer(private val context: Context) : SpeechRenderer {
    private var engine: TextToSpeech? = null

    override suspend fun render(sentences: List<String>): List<SpokenSentence>? {
        val started = CompletableDeferred<Int>()
        val engine = TextToSpeech(context) { started.complete(it) }
        this.engine = engine
        val status =
            withTimeoutOrNull(SilenceLimit) { started.await() } ?: throw SpeechFailure("timeout")
        if (status != TextToSpeech.SUCCESS) return missing("no speech engine")
        val render = Renders.incrementAndGet()
        return withContext(Dispatchers.IO) {
            val folder = voiceFolder(context)
            try {
                val voice = offlineVoice(engine)
                if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
                    return@withContext missing("no installed en-US voice")
                }
                val events = Channel<SpeechEvent>(Channel.UNLIMITED)
                engine.setOnUtteranceProgressListener(Posts(events))
                sentences.mapIndexed { i, text ->
                    speak(engine, events, text, "$render-$i", File(folder, "$render-$i.wav"))
                }
            } finally {
                engine.stop()
                folder.listFiles { f -> f.name.startsWith("$render-") }?.forEach { it.delete() }
            }
        }
    }

    private suspend fun speak(
        engine: TextToSpeech,
        events: Channel<SpeechEvent>,
        text: String,
        id: String,
        file: File,
    ): SpokenSentence {
        if (engine.synthesizeToFile(text, null, file, id) != TextToSpeech.SUCCESS) {
            throw SpeechFailure("the speech engine refused a sentence")
        }
        val marks = events.awaitUtterance(id).marks
        val wave = decodeWave(file.readBytes())
        file.delete()
        return SpokenSentence(
            wave,
            marks
                .map { SpeechMark(it.startChar, it.endChar, it.offset) }
                .inDocumentedOrder(text.length, wave.frames),
        )
    }

    override fun close() {
        engine?.shutdown()
        engine = null
    }

    private fun missing(cause: String): Nothing? {
        Logger.withTag("SoundPlayer").i("voice missing: $cause")
        return null
    }
}

private class Posts(private val events: Channel<SpeechEvent>) : UtteranceProgressListener() {
    override fun onStart(utteranceId: String) = alive(utteranceId)

    override fun onBeginSynthesis(utteranceId: String, rate: Int, format: Int, channels: Int) =
        alive(utteranceId)

    override fun onAudioAvailable(utteranceId: String, audio: ByteArray) = alive(utteranceId)

    override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
        events.trySend(SpeechEvent.Mark(utteranceId, start, end, frame))
    }

    override fun onDone(utteranceId: String) {
        events.trySend(SpeechEvent.End(utteranceId))
    }

    override fun onStop(utteranceId: String, interrupted: Boolean) {
        events.trySend(SpeechEvent.Failed(utteranceId, "the speech engine was stopped"))
    }

    @Deprecated("Deprecated in Java")
    override fun onError(utteranceId: String) {
        events.trySend(SpeechEvent.Failed(utteranceId, "the speech engine failed"))
    }

    override fun onError(utteranceId: String, errorCode: Int) {
        events.trySend(SpeechEvent.Failed(utteranceId, "the speech engine failed ($errorCode)"))
    }

    private fun alive(utteranceId: String) {
        events.trySend(SpeechEvent.Alive(utteranceId))
    }
}

private fun offlineVoice(engine: TextToSpeech): Voice? {
    fun fits(voice: Voice): Boolean =
        // Engines spell a locale in two letters or in three.
        runCatching { voice.locale.isO3Language == "eng" && voice.locale.isO3Country == "USA" }
            .getOrDefault(false) &&
            !voice.isNetworkConnectionRequired &&
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty()
    return engine.defaultVoice?.takeIf(::fits)
        ?: engine.voices.orEmpty().filter(::fits).maxByOrNull { it.quality }
}

private val Renders = AtomicInteger()
private var folderSwept = false

// Emptied once, of what a render left behind when the app was killed.
@Synchronized
private fun voiceFolder(context: Context): File {
    val folder = File(context.cacheDir, "voice")
    if (!folderSwept) folder.deleteRecursively()
    folderSwept = true
    folder.mkdirs()
    return folder
}
