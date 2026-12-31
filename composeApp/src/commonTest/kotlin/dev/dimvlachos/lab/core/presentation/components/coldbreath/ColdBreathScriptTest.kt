package dev.dimvlachos.lab.core.presentation.components.coldbreath

import dev.dimvlachos.lab.resources.Res
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.decodeToImageBitmap

private fun film(textScale: Float = 1f) =
    ColdBreathFilm(411f, 385f, textScale) { text, size -> text.length * size * .52f }

private fun ColdBreathFilm.values(word: SpokenWord, position: Float): FloatArray? {
    val pose = WordPose()
    if (!poseOf(word, position, pose)) return null
    return with(pose) {
        floatArrayOf(x, y, scaleX, scaleY, forming, alpha, settled, flight, gone, age, row)
    }
}

class ColdBreathScriptTest {
    private val script = ColdBreathScript

    @Test
    fun theTwelveLinesRunInOrderForFortyPointNineSixSeconds() {
        assertEquals(
            listOf(
                "Smell that? Snow by morning.",
                "You said that last week.",
                "I was early, not wrong.",
                "The lake is still open.",
                "Give it one more night.",
                "Then I owe you a pie.",
                "Apple, with good cheddar.",
                "My mother's recipe, then.",
                "She made it on this porch.",
                "Every first snow, yes.",
                "So put the kettle on.",
                "Listen. It has started.",
            ),
            script.lines.map { line -> line.words.joinToString(" ") { it.text } },
        )
        assertEquals(
            List(12) { if (it % 2 == 0) Speaker.Her else Speaker.Him },
            script.lines.map { it.speaker },
        )
        assertEquals(58, script.words.size)
        assertTrue(script.words.zipWithNext().all { (a, b) -> a.start < b.start })
        assertEquals(40.96f, script.duration, .001f)
        assertEquals(.7f, script.lines.first().start, .001f)
        assertEquals(3.44f, script.lines.first().end, .001f)
    }

    // A tenth of a 1/120 s frame, so that the fastest honest move is under 1 dp and a jump is not.
    @Test
    fun noWordEverJumps() {
        val film = film()
        val pose = WordPose()
        for (word in script.words) {
            var x = 0f
            var y = 0f
            var seen = false
            for (step in (word.start * 1200).toInt()..(script.duration * 1200).toInt()) {
                if (!film.poseOf(word, step / 1200f, pose)) {
                    seen = false
                    continue
                }
                if (seen) {
                    val moved = max(abs(pose.x - x), abs(pose.y - y))
                    assertTrue(moved <= 1f, "${word.text} moved $moved at ${step / 1200f}")
                }
                x = pose.x
                y = pose.y
                seen = true
            }
        }
    }

    @Test
    fun aPoseDependsOnThePositionAlone() {
        val film = film()
        val reused = WordPose()
        val positions = List(400) { it * script.duration / 400 }
        for (word in script.words) {
            val forward = positions.map { film.values(word, it) }
            for (at in positions.indices.reversed()) {
                val visible = film.poseOf(word, positions[at], reused)
                val expected = forward[at]
                assertEquals(expected != null, visible)
                if (expected != null) {
                    assertContentEquals(
                        expected,
                        with(reused) {
                            floatArrayOf(
                                x,
                                y,
                                scaleX,
                                scaleY,
                                forming,
                                alpha,
                                settled,
                                flight,
                                gone,
                                age,
                                row,
                            )
                        },
                    )
                }
            }
        }
    }

    @Test
    fun settledWordsInOneRowNeverOverlap() {
        val film = film()
        var compared = 0
        for (step in 0..(script.duration * 30).toInt()) {
            val position = step / 30f
            val settled =
                script.words.mapNotNull { word ->
                    val pose = WordPose()
                    if (film.poseOf(word, position, pose) && pose.settled >= 1f) word to pose
                    else null
                }
            for ((i, a) in settled.withIndex()) {
                for (b in settled.drop(i + 1)) {
                    if (abs(a.second.y - b.second.y) >= 1f) continue
                    compared++
                    val (left, right) = listOf(a, b).sortedBy { it.second.x }
                    val end = left.second.x + film.wordWidth(left.first) * left.second.scaleX
                    assertTrue(
                        end <= right.second.x + .01f,
                        "${left.first.text} runs into ${right.first.text} at $position",
                    )
                }
            }
        }
        assertTrue(compared > 1000, "rows were compared")
    }

    @Test
    fun theMouthIsShutOutsideWords() {
        for (speaker in Speaker.entries) {
            var open = 0
            for (step in 0..(script.duration * 240).toInt()) {
                val position = step / 240f
                val speaking =
                    script.words.any {
                        it.speaker == speaker && position > it.start && position < it.end
                    }
                val mouth = script.mouthOpen(speaker, position)
                if (speaking) open += if (mouth > 0f) 1 else 0
                else assertEquals(0f, mouth, "$position")
                assertTrue(mouth in 0f..1f)
            }
            assertTrue(open > 500, "$speaker speaks")
        }
    }

    @Test
    fun snowFallsOnlyOnAColdEveningAtTheEnd() {
        val last = script.lines.last().start
        assertEquals(0f, script.snow(1f, last))
        assertEquals(0f, script.snow(0f, last + 3.5f))
        assertEquals(1f, script.snow(1f, last + 3.5f), .001f)
        assertEquals(0f, script.snow(1f, script.duration))
    }

    @Test
    fun largeTextGrowsTheCaptionsUntilTheLongestLineMeetsTheMargins() {
        val base = film()
        val larger = film(textScale = 1.3f)
        val huge = film(textScale = 4f)

        assertEquals(base.captionSize * 1.3f, larger.captionSize, .001f)
        val widest = List(script.lines.size) { huge.captionWidth(it) }.max()
        assertEquals(411f - 32f, widest, .5f)
    }

    @Test
    fun withMotionReducedAWordStandsInItsRowAtOnce() {
        val film = film()
        val word = script.words[4]
        val moving = WordPose()
        val still = WordPose()

        assertTrue(film.poseOf(word, word.start, still, still = true))
        assertTrue(film.poseOf(word, word.start + 2.4f, moving))

        assertEquals(1f, still.forming)
        assertEquals(1f, still.settled)
        assertEquals(moving.x, still.x, .001f)
        assertFalse(film.poseOf(word, word.start - .01f, still, still = true))
    }

    @Test
    fun theArtDecodesAtItsSize() = runTest {
        val sizes =
            mapOf(
                "portrait_warm" to (854 to 800),
                "portrait_cold" to (854 to 800),
                "wide_warm" to (1280 to 800),
                "wide_cold" to (1280 to 800),
                "people_warm" to (2048 to 786),
                "people_cold" to (2048 to 786),
                "next" to (624 to 372),
            )
        for ((name, size) in sizes) {
            val art = Res.readBytes("drawable/coldbreath_$name.webp").decodeToImageBitmap()
            assertEquals(size, art.width to art.height, name)
        }
    }
}
