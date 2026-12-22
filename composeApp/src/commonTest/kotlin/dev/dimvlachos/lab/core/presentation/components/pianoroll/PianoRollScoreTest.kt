package dev.dimvlachos.lab.core.presentation.components.pianoroll

import dev.dimvlachos.lab.pianorolldemo.PianoRollArticle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PianoRollScoreTest {
    private val score = RollScore.estimated(PianoRollArticle.Paragraphs)

    @Test
    fun `the estimated score counts the article's words and sentences`() {
        assertEquals(184, score.words.size)
        assertEquals(17, score.sentences.size)
        assertEquals(77.275f, score.total, .001f)
        assertEquals(RollSource.Estimated, score.source)
    }

    @Test
    fun `every pitch stays on the paper`() {
        assertTrue(score.words.all { it.pitch in .07f..0.93f })
    }

    @Test
    fun `a word's time comes from its letters and the pause after it from its punctuation`() {
        val (first, second) = score.words
        assertEquals("When", first.text)
        assertEquals(4, first.letters)
        assertEquals(0f, first.start)
        assertEquals(.15f + 4 * .042f, first.end, .0001f)
        assertEquals(first.end + .045f, second.start, .0001f)
        val comma = score.words.first { it.text == "winter," }
        assertEquals(6, comma.letters)
        assertTrue(comma.stop)
        assertEquals(comma.end + .045f + .2f, score.words[comma.index + 1].start, .0001f)
        val closing = score.words.first { it.text == "out." }
        assertEquals(
            closing.end + .045f + .42f + .35f,
            score.words[closing.index + 1].start,
            .0001f,
        )
    }

    @Test
    fun `sentences cover the words in order`() {
        assertEquals(0, score.sentences.first().first)
        assertEquals(score.words.lastIndex, score.sentences.last().last)
        score.sentences.zipWithNext { a, b -> assertEquals(a.last + 1, b.first) }
        score.sentences.forEachIndexed { i, s ->
            assertTrue((s.first..s.last).all { score.words[it].sentence == i })
        }
        assertEquals(
            "Walt smiles.",
            score.sentenceText(score.words.indexOfLast { it.text == "Walt" }),
        )
    }

    @Test
    fun `a paragraph that ends without a stop closes its sentence`() {
        val open = RollScore.estimated(listOf("One two", "Three."))
        assertEquals(listOf(RollSentence(0, 1), RollSentence(2, 2)), open.sentences)
        assertEquals(open.words[1].end + .045f + .42f + .35f, open.words[2].start, .0001f)
        val last = RollScore.estimated(listOf("One.", "Two three"))
        assertEquals(listOf(RollSentence(0, 0), RollSentence(1, 2)), last.sentences)
    }

    @Test
    fun `a closing quote after a stop is part of the stop`() {
        val quoted =
            RollScore.estimated(
                listOf("\"Go.\" \u201cWhy?\u201d \u2018Now!\u2019 \"Well,\" he said."),
            )
        assertEquals(4, quoted.sentences.size)
        val comma = quoted.words[3]
        assertTrue(comma.stop)
        assertEquals(comma.end + .045f + .2f, quoted.words[4].start, .0001f)
        val asked = RollScore.estimated(listOf("\u201cIs it you?\u201d"))
        val bare = RollScore.estimated(listOf("Is it you?"))
        assertEquals(bare.words.map { it.pitch }, asked.words.map { it.pitch })
    }

    @Test
    fun `a run of white space splits as one`() {
        val loose = RollScore.estimated(listOf(" One  two.\n\tThree. "))
        assertEquals(listOf("One", "two.", "Three."), loose.words.map { it.text })
        assertEquals(2, loose.sentences.size)
    }

    @Test
    fun `the word at a time is the last one started and is spoken only while it lasts`() {
        assertEquals(0, score.wordAt(-RollLead))
        val word = score.words[40]
        assertEquals(40, score.wordAt(word.start))
        assertEquals(40, score.spokenAt(word.start))
        assertEquals(40, score.wordAt(word.end + .01f))
        assertEquals(-1, score.spokenAt(word.end + .01f))
        assertEquals(-1, score.spokenAt(-RollLead))
        assertEquals(score.words.lastIndex, score.wordAt(score.total))
    }
}
