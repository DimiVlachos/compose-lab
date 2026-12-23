package dev.dimvlachos.lab.core.platform.speech

import dev.dimvlachos.lab.core.platform.WaveClip
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withTimeoutOrNull

internal data class SpeechMark(val startChar: Int, val endChar: Int, val frame: Int)

internal class SpokenSentence(val wave: WaveClip, val marks: List<SpeechMark>) {
    val soundEnd: Int by lazy { wave.lastSound(0, wave.frames) + 1 }
}

internal class VoicePcm(val sampleRate: Int, val samples: ShortArray) {
    val seconds: Float
        get() = samples.size / sampleRate.toFloat()
}

internal class WordFrames(val starts: List<Int>, val ends: List<Int>, val marked: Int)

private const val AudibleLevel = .01f

private fun WaveClip.sounds(frame: Int): Boolean =
    (0 until channels).any { abs(samples[frame * channels + it]) > AudibleLevel }

private fun WaveClip.lastSound(from: Int, until: Int): Int =
    (until - 1 downTo from).firstOrNull(::sounds) ?: -1

private fun List<SpeechMark>.usable(frames: Int): Boolean =
    all { it.frame in 0..frames } && zipWithNext().all { (a, b) -> a.frame <= b.frame }

// Some Android engines send a file render's marks as (frame, start, end), not (start, end, frame).
internal fun List<SpeechMark>.inDocumentedOrder(length: Int, frames: Int): List<SpeechMark> {
    fun List<SpeechMark>.fit() = all {
        it.startChar in 0 until it.endChar && it.endChar <= length && it.frame in 0..frames
    }
    if (fit()) return this
    val turned = map {
        SpeechMark(startChar = it.endChar, endChar = it.frame, frame = it.startChar)
    }
    return if (turned.fit()) turned else emptyList()
}

internal fun SpokenSentence.words(text: String): WordFrames {
    val tokens = text.split(' ')
    val from = tokens.runningFold(0) { at, token -> at + token.length + 1 }
    val starts = IntArray(tokens.size) { -1 }
    var lastWord = 0
    var lastFrame = 0
    for (mark in if (marks.usable(wave.frames)) marks else emptyList()) {
        val word = tokens.indices.firstOrNull { mark.startChar in from[it] until from[it + 1] }
        if (word == null || starts[word] >= 0 || word < lastWord) continue
        // Every word needs a frame of its own.
        if (mark.frame - lastFrame < word - lastWord) continue
        if (soundEnd - mark.frame < tokens.size - word) continue
        starts[word] = mark.frame
        lastWord = word
        lastFrame = mark.frame
    }
    val marked = starts.count { it >= 0 }

    val letters = tokens.map { token -> max(1, token.count { it.isLetterOrDigit() }) }
    if (starts[0] < 0) {
        val next = starts.indexOfFirst { it >= 0 }
        val sound = (0 until wave.frames).firstOrNull(wave::sounds) ?: 0
        starts[0] = if (next < 0 || starts[next] - sound >= next) sound else 0
    }
    var word = 0
    while (word < tokens.size) {
        val next = (word + 1 until tokens.size).firstOrNull { starts[it] >= 0 } ?: tokens.size
        val begin = starts[word]
        val span = (if (next < tokens.size) starts[next] else soundEnd) - begin
        val sum = letters.subList(word, next).sum()
        var before = 0
        for (i in word until next) {
            starts[i] = begin + (span.toLong() * before / sum).toInt()
            before += letters[i]
        }
        word = next
    }
    val ends =
        starts.indices.map { i ->
            val until = if (i < starts.lastIndex) starts[i + 1] else soundEnd
            val sound = wave.lastSound(starts[i], until) + 1
            max(starts[i] + 1, if (sound > 0) sound else until)
        }
    return WordFrames(starts.toList(), ends, marked)
}

internal fun sentenceStarts(clips: List<SpokenSentence>, pauses: List<Float>): List<Int> {
    require(clips.all { it.wave.sampleRate == clips[0].wave.sampleRate }) {
        "The sentences differ in sample rate"
    }
    require(clips.all { it.soundEnd > 0 }) { "A sentence came back silent" }
    var at = 0
    return clips.mapIndexed { i, clip ->
        at.also { at += clip.soundEnd + (pauses[i] * clip.wave.sampleRate).roundToInt() }
    }
}

internal fun stitch(
    clips: List<SpokenSentence>,
    starts: List<Int>,
    lead: Float,
    total: Float,
): VoicePcm {
    val rate = clips[0].wave.sampleRate
    val samples = ShortArray(((lead + total) * rate).roundToInt())
    val first = (lead * rate).roundToInt()
    clips.forEachIndexed { i, clip ->
        val wave = clip.wave
        val at = first + starts[i]
        val until = if (i < clips.lastIndex) first + starts[i + 1] else samples.size
        for (frame in 0 until min(wave.frames, until - at)) {
            var sum = 0f
            for (c in 0 until wave.channels) sum += wave.samples[frame * wave.channels + c]
            samples[at + frame] =
                (sum / wave.channels * 32768).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }
    return VoicePcm(rate, samples)
}

internal fun encodeWave(voice: VoicePcm): ByteArray {
    val data = voice.samples.size * 2
    val bytes = ByteArray(WaveHeader + data)
    var at = 0
    fun text(s: String) = s.forEach { bytes[at++] = it.code.toByte() }
    fun int16(v: Int) {
        bytes[at++] = v.toByte()
        bytes[at++] = (v shr 8).toByte()
    }
    fun int32(v: Int) {
        int16(v)
        int16(v shr 16)
    }
    text("RIFF")
    int32(WaveHeader - 8 + data)
    text("WAVEfmt ")
    int32(16)
    int16(1)
    int16(1)
    int32(voice.sampleRate)
    int32(voice.sampleRate * 2)
    int16(2)
    int16(16)
    text("data")
    int32(data)
    for (sample in voice.samples) int16(sample.toInt())
    return bytes
}

private const val WaveHeader = 44

internal sealed interface SpeechEvent {
    val utterance: String

    data class Mark(
        override val utterance: String,
        val startChar: Int,
        val endChar: Int,
        val offset: Int,
    ) : SpeechEvent

    class Audio(override val utterance: String, val wave: WaveClip, val bytesPerFrame: Int) :
        SpeechEvent

    // Nothing to keep, but the engine is still at work on it.
    data class Alive(override val utterance: String) : SpeechEvent

    data class End(override val utterance: String) : SpeechEvent

    data class Failed(override val utterance: String, val cause: String) : SpeechEvent
}

internal class SpeechFailure(message: String) : Exception(message)

internal class Utterance(
    val marks: List<SpeechEvent.Mark>,
    val audio: List<SpeechEvent.Audio>,
)

// Marks count bytes from the start of the utterance.
internal fun Utterance.spoken(): SpokenSentence? {
    val first = audio.firstOrNull() ?: return null
    val format = first.wave
    if (
        audio.any { it.wave.sampleRate != format.sampleRate || it.wave.channels != format.channels }
    ) {
        throw SpeechFailure("the voice changed its format")
    }
    val samples = FloatArray(audio.sumOf { it.wave.samples.size })
    var at = 0
    for (piece in audio) {
        piece.wave.samples.copyInto(samples, at)
        at += piece.wave.samples.size
    }
    return SpokenSentence(
        WaveClip(format.sampleRate, format.channels, samples),
        marks.map { SpeechMark(it.startChar, it.endChar, it.offset / first.bytesPerFrame) },
    )
}

// An engine may end an utterance with an empty buffer, an End or both, and may report an earlier
// one late.
internal suspend fun ReceiveChannel<SpeechEvent>.awaitUtterance(id: String): Utterance {
    val marks = mutableListOf<SpeechEvent.Mark>()
    val audio = mutableListOf<SpeechEvent.Audio>()
    while (true) {
        val event =
            withTimeoutOrNull(SilenceLimit) { receiveFrom(id) } ?: throw SpeechFailure("timeout")
        when (event) {
            is SpeechEvent.Mark -> marks += event
            is SpeechEvent.Audio ->
                if (event.wave.frames > 0) audio += event else return Utterance(marks, audio)
            is SpeechEvent.Alive -> Unit
            is SpeechEvent.End -> return Utterance(marks, audio)
            is SpeechEvent.Failed -> throw SpeechFailure(event.cause)
        }
    }
}

internal val SilenceLimit = 10.seconds

private suspend fun ReceiveChannel<SpeechEvent>.receiveFrom(id: String): SpeechEvent {
    while (true) {
        val event = receive()
        if (event.utterance == id) return event
    }
}
