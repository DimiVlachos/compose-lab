package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val Scale = 2f

private val Style = TextStyle(color = Color.Black, fontSize = 22.sp)

@OptIn(ExperimentalTestApi::class)
private fun withMeasurer(block: (TextMeasurer) -> Unit) = runComposeUiTest {
    var measurer: TextMeasurer? = null
    setContent { measurer = rememberTextMeasurer() }
    waitForIdle()
    block(measurer!!)
}

private fun TextMeasurer.lay(text: String): TextLayoutResult =
    measure(text, Style, softWrap = false, maxLines = 1, density = Density(Scale))

private fun cut(text: String): List<String> = cutPieces(text).map { it.text }

class SinkPlugLettersTest {
    @Test
    fun aCharacterAsAReaderSeesItIsOnePiece() {
        for (one in
            listOf(
                "👨‍👩‍👧",
                "🇺🇸",
                "👍🏽",
                "1️⃣",
                "é",
                "🏴󠁧󠁢󠁥󠁮󠁧󠁿",
                "🏳️‍🌈",
                "한",
                "ก้",
            )) {
            assertEquals(listOf(one), cut(one))
        }
        assertEquals(listOf("🇺🇸", "🇨🇦", "a"), cut("🇺🇸🇨🇦a"))
        assertEquals(listOf("👍", " ", "é", "x"), cut("👍 éx"))
        assertEquals(listOf("가", "나"), cut("가나"))
    }

    @Test
    fun joinedScriptsGoByTheWord() {
        assertEquals(listOf("مرحبا", " ", "بكم"), cut("مرحبا بكم"))
        assertEquals(listOf("नमस्ते", " ", "a", "b"), cut("नमस्ते ab"))
        assertEquals(listOf("a", "مَرْ", "b"), cut("aمَرْb"))
    }

    @Test
    fun eachPieceKnowsItsPlaceInTheText() {
        val pieces = cutPieces("a👍b")

        assertEquals(listOf(0, 1, 3), pieces.map { it.start })
        assertEquals(listOf(1, 3, 4), pieces.map { it.end })
    }

    @Test
    fun unchangedPiecesAtBothEndsKeepTheirLetters() = withMeasurer { measurer ->
        val state = SinkPlugState(FakeText("sea glass"))
        state.resize(379f)
        state.follow(measurer.lay("sea glass"), Scale, quiet = true)
        val before = state.letters

        state.follow(measurer.lay("sea green glass"), Scale)

        val after = state.letters
        assertEquals("sea green glass", after.joinToString("") { it.piece.text })
        for (i in 0 until 5) assertSame(before[i], after[i])
        for (i in 1..4) assertSame(before[before.size - i], after[after.size - i])
        assertEquals((0 until 15).toList(), after.map { it.piece.start })
        assertTrue(after[5].drop < 1f)
    }

    @Test
    fun aPieceThatGrowsOrShrinksKeepsItsLetterAndItsPlace() = withMeasurer { measurer ->
        for (typed in
            listOf(
                listOf("م", "مر", "مرح", "مرحب", "مرح", "مر"),
                listOf("ㅎ", "하", "한", "하", "ㅎ"),
                listOf("न", "नम", "नमस", "नमस्", "नमस्त"),
            )) {
            val state = SinkPlugState(FakeText(typed.first()))
            state.resize(379f)
            state.follow(measurer.lay(typed.first()), Scale, quiet = true)
            val letter = state.letters.single()

            for (text in typed.drop(1)) {
                state.follow(measurer.lay(text), Scale)

                assertSame(letter, state.letters.single(), "another letter for $text")
                assertEquals(text, letter.piece.text)
                assertEquals(1f, letter.drop, "$text drops in anew")
                assertEquals(letter.home.x, letter.x, "$text is not in its place")
                assertTrue(state.dying.isEmpty())
            }
        }
    }

    @Test
    fun aGrownPieceIsClearedAsItReads() = withMeasurer { measurer ->
        val text = FakeText("مرح")
        val state = SinkPlugState(text)
        state.resize(379f)
        state.follow(measurer.lay(text.text), Scale, quiet = true)
        state.clear()
        state.follow(measurer.lay(""), Scale)
        state.bringBack()
        state.follow(measurer.lay(text.text), Scale)
        text.text = "مرحبا"
        state.follow(measurer.lay(text.text), Scale)

        state.clear()

        assertEquals("مرحبا", state.rememberedText)
    }

    @Test
    fun homesAreTheLayoutsPlacesAndTheScrollComesOffAtDrawTime() = withMeasurer { measurer ->
        val state = SinkPlugState(FakeText("sea glass"))
        state.resize(379f)
        val layout = measurer.lay("sea glass")

        state.follow(layout, Scale, quiet = true)

        state.letters.forEachIndexed { i, letter ->
            assertEquals(layout.getBoundingBox(i).center.x / Scale, letter.home.x, .5f)
        }
        val pose = LetterPose()
        state.scroll = 20f
        for (letter in state.letters) {
            state.pose(letter, pose)
            assertEquals(state.geometry.textStart + letter.home.x - 20f, pose.x, .01f)
        }
    }

    @Test
    fun lettersScrolledOutOfViewDoNotFly() = withMeasurer { measurer ->
        val text = "a much longer search for a color"
        val state = SinkPlugState(FakeText(text))
        state.resize(328f)
        val layout = measurer.lay(text)
        state.follow(layout, Scale, quiet = true)
        val geometry = state.geometry
        val scroll = layout.size.width / Scale - geometry.textWidth
        assertTrue(scroll > 30f, "the text fits: $scroll")
        state.scroll = scroll

        state.clear()

        val letters = state.batches.single().letters
        val pose = LetterPose()
        assertTrue(!letters.first().flies && letters.last().flies)
        for (letter in letters) {
            val x = geometry.textStart + letter.home.x - scroll
            assertEquals(x > 13f, letter.flies, "'${letter.piece.text}' at $x")
            state.pose(letter, pose)
            if (!letter.flies) assertEquals(0f, pose.alpha)
        }
    }

    @Test
    fun aWideWordShowsForAsLongAsPartOfItIsInView() = withMeasurer { measurer ->
        val word = "مرحبابالعالم".repeat(4)
        val state = SinkPlugState(FakeText(word))
        state.resize(328f)
        val layout = measurer.lay(word)
        state.follow(layout, Scale, quiet = true)
        val geometry = state.geometry
        val wide = layout.size.width / Scale
        assertTrue(wide > geometry.textWidth + 120f, "$wide dp is not wider than the field")
        val letter = state.letters.single()
        val pose = LetterPose()

        for (scroll in listOf(0f, wide / 2f, wide - geometry.textWidth)) {
            state.scroll = scroll
            state.pose(letter, pose)
            assertEquals(1f, pose.alpha, "faded at $scroll of $wide")
        }
        state.clear()
        assertTrue(letter.flies, "left behind")
    }

    @Test
    fun theComposingLineRunsUnderThePiecesBeingWritten() {
        val places = cutPieces("hi there").map { PiecePlace(it, it.start * 10f, it.end * 10f) }

        fun line(range: TextRange?, scroll: Float = 0f) =
            composingLine(places, range, textStart = 22f, textWidth = 200f, scroll = scroll)?.let {
                it.left to it.right
            }

        assertNull(line(null))
        assertNull(line(TextRange(3, 3)))
        assertEquals(52f to 102f, line(TextRange(3, 8)))
        assertEquals(52f to 82f, line(TextRange(3, 6)))
        assertEquals(22f to 42f, line(TextRange(0, 2)))
        assertEquals(22f to 72f, line(TextRange(3, 8), scroll = 30f))
        assertEquals(22f to 32f, line(TextRange(0, 8), scroll = 70f))
        assertNull(line(TextRange(0, 2), scroll = 40f))
    }

    @Test
    fun aRangeEndingInsideAPieceTakesTheWholePiece() {
        val places = cutPieces("مرحبا").map { PiecePlace(it, 4f, 60f) }

        val line = composingLine(places, TextRange(0, 2), 22f, 200f, 0f)!!

        assertEquals(26f to 82f, line.left to line.right)
    }

    private fun sprites(measurer: TextMeasurer) =
        SinkPlugSprites(
            measurer,
            Style,
            Density(Scale),
            lip = Color.White,
            shade = .3f,
            rim = Color.White,
        )

    @Test
    fun whatAWordWasBeforeItGrewIsLetGoUnlessItIsWrittenElsewhere() = withMeasurer { measurer ->
        val sprites = sprites(measurer)
        val state = SinkPlugState(FakeText())
        state.resize(379f)

        fun write(text: String): Piece {
            state.follow(measurer.lay(text), Scale)
            state.letters.forEach { sprites.of(it.piece) }
            sprites.letGo(state)
            return state.letters.last().piece
        }

        val first = write("مر")
        val second = write("مرح")
        assertTrue(!sprites.has(first) && sprites.has(second))
        write("مرح مر")
        write("مرح مرح")
        assertTrue(sprites.has(second))
        write("مرح مر")
        assertTrue(sprites.has(second), "let go while it is still written")
    }

    @Test
    fun aPieceIsPicturedOnceAsInkAndAsShadow() = withMeasurer { measurer ->
        val sprites = sprites(measurer)

        val sprite = sprites.of(Piece("a", 0, 1))

        assertSame(sprite, sprites.of(Piece("a", 0, 1)))
        val ink = IntArray(sprite.ink.width * sprite.ink.height)
        sprite.ink.readPixels(ink)
        assertTrue(ink.any { it ushr 24 > 200 && it and 0xFFFFFF == 0 })
        val shadow = IntArray(sprite.shadow.width * sprite.shadow.height)
        sprite.shadow.readPixels(shadow)
        assertTrue(shadow.any { it ushr 24 > 10 && it and 0xFF < 100 }, "no dark core")
        assertTrue(shadow.any { it ushr 24 > 0 && it and 0xFF > 150 }, "no light rim")
        assertEquals(0, shadow.first() ushr 24)
    }
}
