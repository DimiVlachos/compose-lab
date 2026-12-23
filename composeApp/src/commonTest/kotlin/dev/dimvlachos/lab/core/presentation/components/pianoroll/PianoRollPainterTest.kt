package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.PianoRollColors
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class PianoRollPainterTest {
    private val stage = RollStage(427f, 844f)
    private val score = RollScore.estimated(TestArticle.Paragraphs)

    private val labels =
        RollLabels("Lamplight Reader", "Done", "10", "%1\$s of %2\$s", "Warming up")
    private val voices = listOf("Device voice", "Notes", "Sound off")

    private class Roll(val type: RollType, val layout: RollLayout, val painter: PianoRollPainter) {
        fun draw(
            pos: Float,
            layout: RollLayout = this.layout,
            m: Float = 1f,
            voice: String = "Notes",
        ): Canvas2D {
            val stage = layout.stage
            val canvas =
                Canvas2D.create(
                    (stage.width * Density).roundToInt(),
                    (stage.height * Density).roundToInt(),
                )
            val frame = RollFrame(m, pos, 0f, 0f, false, "Listen", voice)
            painter.draw(canvas, layout, frame)
            return canvas
        }
    }

    private fun ComposeUiTest.roll(): Roll = rolls(score).single()

    // A painter for each article, as if it were the first one its page was given.
    private fun ComposeUiTest.rolls(vararg articles: RollScore): List<Roll> {
        lateinit var measurer: TextMeasurer
        lateinit var fonts: Map<String, FontFamily>
        setContent {
            measurer = rememberTextMeasurer()
            fonts = rememberPianoRollFonts()
        }
        waitForIdle()
        return runOnIdle {
            val head = RollHead(TestArticle.Kicker, TestArticle.Title, TestArticle.Byline)
            val colors = PianoRollColors.Light
            articles.map { own ->
                val words = own.words.map { it.text }
                val type = RollType(measurer, fonts, Density, stage, head, words)
                val painter = PianoRollPainter(type, labels, colors, bakeRollSprites(type, colors))
                type.playerTexts(labels, voices, own.total).count()
                Roll(type, type.layout(own), painter)
            }
        }
    }

    // Just inside the left end of the word's underline, with its line at the caption's middle.
    private fun Roll.underlined(word: Int, pos: Float): Boolean {
        val place = layout.places[word]
        val line = place.captionLine - layout.captionLineAt(pos)
        val x = stage.captionLeft + place.captionX + 1
        val y = stage.captionTop + 10 + (line + 1) * 23 + 10 + 1.2f
        val pixel =
            draw(pos).bitmap.toPixelMap()[(x * Density).roundToInt(), (y * Density).roundToInt()]
        return pixel.orange
    }

    private val Color.orange: Boolean
        get() = red > .8f && green in .4f..0.75f && blue < .4f

    @Test
    fun aWordThatHasNotStartedHasNoDotUnderIt() = runComposeUiTest {
        val roll = roll()
        val another = score.words.first { it.text == "another," }
        val chairs = score.words.first { it.text == "chairs," }
        // The rewound reference: two seconds back lands on the start of "chairs,".
        val rewound = (another.start + another.end) / 2 - 2
        runOnIdle {
            assertFalse(roll.underlined(chairs.index, rewound))
            assertTrue(roll.underlined(chairs.index, (chairs.start + chairs.end) / 2))
        }
    }

    @Test
    fun aMovingRollMeasuresNoText() = runComposeUiTest {
        val roll = roll()
        runOnIdle {
            roll.draw(0f)
            val measured = roll.type.cached
            assertNotEquals(0, measured)
            for (pos in listOf(1f, 17.3f, 44f, score.total, score.total + 3)) roll.draw(pos)
            assertEquals(measured, roll.type.cached)
        }
    }

    // A state swapped for one with a longer article keeps the painter, on the same stage.
    @Test
    fun aPainterDrawsAnArticleLongerThanItsFirstOne() = runComposeUiTest {
        val (short, long) = rolls(RollScore.estimated(listOf("A kite got loose.")), score)
        runOnIdle {
            fun Canvas2D.pixels() = bitmap.toPixelMap().buffer
            assertContentEquals(
                long.draw(0f, m = 0f).pixels(),
                short.draw(0f, long.layout, m = 0f).pixels(),
            )
            for (pos in listOf(1f, 17.3f, 44f, score.total)) short.draw(pos, long.layout)
        }
    }

    @Test
    fun theFirstFrameOfAVoicesScoreMeasuresNoText() = runComposeUiTest {
        val roll = roll()
        val voiced = measuredVoiceScore()
        runOnIdle {
            roll.draw(-RollLead, m = 0f)
            roll.type.playerTexts(labels, voices, voiced.total).count()
            val measured = roll.type.cached
            val layout = roll.type.layout(voiced)
            for (m in listOf(.02f, .5f, 1f)) {
                roll.draw(-RollLead, layout, m, "Device voice")
            }
            assertEquals(measured, roll.type.cached)
        }
    }

    @Test
    fun aLayoutMadeAheadIsTheOneTheRollOpensWith() = runComposeUiTest {
        val roll = roll()
        val voiced = measuredVoiceScore()
        runOnIdle { assertSame(roll.type.layout(voiced), roll.type.layout(voiced)) }
    }

    @Test
    fun thePlayersTextsAreMeasuredAFewAFrameAndOnlyWhenTheyMayBe() = runComposeUiTest {
        val roll = roll()
        runOnIdle {
            val clock = BroadcastFrameClock()
            var may = true
            val total = measuredVoiceScore().total
            val job =
                CoroutineScope(Dispatchers.Unconfined + clock).launch {
                    roll.type.measureAhead(roll.type.playerTexts(labels, voices, total)) { may }
                }
            var last = roll.type.cached
            fun measured(): Int {
                clock.sendFrame(0)
                return (roll.type.cached - last).also { last = roll.type.cached }
            }
            assertEquals(last, roll.type.cached)
            repeat(5) { assertTrue(measured() in 1..4) }
            may = false
            repeat(5) { assertEquals(0, measured()) }
            may = true
            var frames = 0
            while (job.isActive) {
                assertTrue(measured() <= 4)
                assertTrue(frames++ < 1000)
            }
            val all = roll.type.cached
            roll.type.playerTexts(labels, voices, total).count()
            assertEquals(all, roll.type.cached)
        }
    }

    @Test
    fun headsWithTheSameWordsAreTheSame() {
        assertEquals(
            RollHead("Long read", listOf("One", "Two"), "By"),
            RollHead("Long read", listOf("One", "Two"), "By"),
        )
    }

    private companion object {
        const val Density = 2f
    }
}
