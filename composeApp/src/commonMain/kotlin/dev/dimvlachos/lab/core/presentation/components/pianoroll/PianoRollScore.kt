package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.Immutable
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

    companion object {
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
                val tokens = text.split(' ')
                tokens.forEachIndexed { k, token ->
                    val letters = max(1, token.count { it.isLetterOrDigit() })
                    val end = time + .15 + .042 * letters
                    val closes = token.last() in ".?!"
                    val comma = token.last() == ','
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
                            stop = closes || comma,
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

        // A sentence starts high, drifts down and leans up on long words; a question ends rising.
        private fun melody(words: List<RollWord>, sentence: RollSentence, i: Int): Float {
            val word = words[i]
            val u = (i - sentence.first).toDouble() / max(1, sentence.last - sentence.first)
            val question = words[sentence.last].text.endsWith('?')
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
