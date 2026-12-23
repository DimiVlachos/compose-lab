package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.Immutable
import dev.dimvlachos.lab.core.platform.speech.SpokenSentence
import dev.dimvlachos.lab.core.platform.speech.sentenceStarts
import dev.dimvlachos.lab.core.platform.speech.words
import kotlin.math.max
import kotlin.math.sin

internal data class RollWord(
    val index: Int,
    val text: String,
    val letters: Int,
    val paragraph: Int,
    val sentence: Int,
    val start: Float,
    val end: Float,
    val pitch: Float,
    val stop: Boolean,
)

internal data class RollSentence(val first: Int, val last: Int)

internal enum class RollSource {
    Estimated,
    Voice,
}

@Immutable
internal class RollScore(
    val words: List<RollWord>,
    val sentences: List<RollSentence>,
    val total: Float,
    val source: RollSource,
) {
    fun wordAt(time: Float): Int {
        var low = 0
        var high = words.lastIndex
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (words[middle].start <= time) low = middle else high = middle - 1
        }
        return low
    }

    fun spokenAt(time: Float): Int {
        val word = words[wordAt(time)]
        return if (time >= word.start && time < word.end) word.index else -1
    }

    fun sentenceText(word: Int): String {
        val sentence = sentences[words[word].sentence]
        return words.subList(sentence.first, sentence.last + 1).joinToString(" ") { it.text }
    }

    fun carry(time: Float, to: RollScore): Float {
        val i = wordAt(time)
        val word = words[i]
        val other = to.words[i]
        return when {
            time <= -RollLead -> time
            time < word.start -> across(time, -RollLead, word.start, -RollLead, other.start)
            time < word.end -> across(time, word.start, word.end, other.start, other.end)
            time >= total -> time - total + to.total
            else -> {
                val next = words.getOrNull(i + 1)?.start ?: total
                val otherNext = to.words.getOrNull(i + 1)?.start ?: to.total
                across(time, word.end, next, other.end, otherNext)
            }
        }
    }

    private fun across(time: Float, a: Float, b: Float, toA: Float, toB: Float): Float =
        lerp(toA, toB, (time - a) / (b - a))

    fun pauses(): List<Float> = sentences.map { sentence ->
        val next = words.getOrNull(sentence.last + 1)
        if (next?.paragraph == words[sentence.last].paragraph) SentencePause
        else SentencePause + ParagraphPause
    }

    companion object {
        private const val SentencePause = .42f
        private const val ParagraphPause = .35f

        fun voiced(paragraphs: List<String>, clips: List<SpokenSentence>): RollScore {
            val plain = estimated(paragraphs)
            require(clips.size == plain.sentences.size) {
                "${clips.size} of ${plain.sentences.size} sentences came back"
            }
            val rate = clips[0].wave.sampleRate.toFloat()
            val starts = sentenceStarts(clips, plain.pauses())
            val words =
                plain.sentences.flatMapIndexed { i, sentence ->
                    val frames = clips[i].words(plain.sentenceText(sentence.first))
                    (sentence.first..sentence.last).mapIndexed { k, word ->
                        plain.words[word].copy(
                            start = (starts[i] + frames.starts[k]) / rate,
                            end = (starts[i] + frames.ends[k]) / rate,
                        )
                    }
                }
            return RollScore(words, plain.sentences, words.last().end + .6f, RollSource.Voice)
        }

        private val Blank = Regex("\\s+")

        private val ClosingQuotes = charArrayOf('"', '\'', '\u201d', '\u2019', '\u00bb')

        private val SmallWords =
            "the a an in to by and it is he of on for with that this was at his but had one as"
                .split(' ')
                .toSet()

        fun estimated(paragraphs: List<String>): RollScore {
            val words = mutableListOf<RollWord>()
            val sentences = mutableListOf<RollSentence>()
            var time = 0.0
            var first = 0
            paragraphs.forEachIndexed { paragraph, text ->
                val tokens = text.split(Blank).filter { it.isNotEmpty() }
                tokens.forEachIndexed { k, token ->
                    val letters = max(1, token.count { it.isLetterOrDigit() })
                    val end = time + .15 + .042 * letters
                    val mark = token.trimEnd(*ClosingQuotes).lastOrNull()
                    val full = mark != null && mark in ".?!"
                    val comma = mark == ','
                    val closes = full || k == tokens.lastIndex
                    words +=
                        RollWord(
                            index = words.size,
                            text = token,
                            letters = letters,
                            paragraph = paragraph,
                            sentence = sentences.size,
                            start = time.toFloat(),
                            end = end.toFloat(),
                            pitch = 0f,
                            stop = full || comma,
                        )
                    time = end + .045
                    if (closes) time += .42 else if (comma) time += .2
                    if (k == tokens.lastIndex) time += .35
                    if (closes) {
                        sentences += RollSentence(first, words.lastIndex)
                        first = words.size
                    }
                }
            }
            for (sentence in sentences) {
                for (i in sentence.first..sentence.last) {
                    words[i] = words[i].copy(pitch = melody(words, sentence, i))
                }
            }
            return RollScore(words, sentences, words.last().end + .6f, RollSource.Estimated)
        }

        private fun melody(words: List<RollWord>, sentence: RollSentence, i: Int): Float {
            val word = words[i]
            val u = (i - sentence.first).toDouble() / max(1, sentence.last - sentence.first)
            val question = words[sentence.last].text.trimEnd(*ClosingQuotes).endsWith('?')
            val bare = word.text.lowercase().filter { it in 'a'..'z' }
            val pitch =
                .7 - .42 * u +
                    (if (question) .75 * u * u else 0.0) +
                    (if (word.letters > 5) .13 else 0.0) - (if (bare in SmallWords) .1 else 0.0) +
                    .1 * sin(i * 1.9)
            return pitch.toFloat().coerceIn(.07f, .93f)
        }
    }
}
