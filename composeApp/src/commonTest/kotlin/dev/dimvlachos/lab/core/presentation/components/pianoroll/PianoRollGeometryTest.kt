package dev.dimvlachos.lab.core.presentation.components.pianoroll

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PianoRollGeometryTest {
    private val phone = RollStage(427f, 844f)
    private val small = RollStage(360f, 600f)
    private val sideways = RollStage(850f, 270f, insetRight = 24f)

    @Test
    fun `the phone stage keeps the prototype's measures`() {
        assertEquals(false, phone.wide)
        assertEquals(48f, phone.top)
        assertEquals(34f, phone.paperLeft)
        assertEquals(393f, phone.paperRight)
        assertEquals(73f, phone.paperTop)
        assertEquals(644f, phone.cardTop)
        assertEquals(621f, phone.paperBottom)
        assertEquals(336f, phone.bar)
        assertEquals(779f, phone.controlsY)
        assertEquals(40, phone.columns)
        assertEquals(3, phone.captionLines)
        assertEquals(2, small.captionLines)
    }

    @Test
    fun `the controls sit above the bottom inset`() {
        val inset = RollStage(427f, 844f, insetBottom = 24f)
        assertEquals(phone.controlsY - 24, inset.controlsY)
        assertEquals(phone.cardTop - 24, inset.cardTop)
    }

    @Test
    fun `a wide stage puts the roll on the left and the caption and controls on the right`() {
        val stage = sideways
        assertTrue(stage.wide)
        assertEquals(850 * .58f, stage.cardLeft, .01f)
        assertEquals(stage.cardLeft - 34, stage.paperRight, .01f)
        assertEquals(270f - 23, stage.paperBottom)
        assertTrue(stage.captionLeft >= stage.cardLeft)
        assertTrue(stage.captionLeft + stage.captionWidth <= 850 - 24)
        assertTrue(stage.rewindX - 24 >= stage.cardLeft)
        assertTrue(stage.rewindX + 28 <= stage.playX - 29)
        assertTrue(stage.playX + 29 <= stage.doneX - 38)
        assertTrue(stage.doneX + 38 <= 850 - 24)
        assertEquals(560f, stage.articleWidth)
        assertEquals((850 - 24 - 560) / 2f, stage.articleLeft, .01f)
    }

    @Test
    fun `article words stay inside the margins`() {
        for (stage in listOf(phone, small, sideways)) {
            val layout = testLayout(stage)
            val left = stage.articleLeft + 22
            val right = stage.articleLeft + stage.articleWidth - 22
            layout.places.forEach {
                assertTrue(it.articleX - it.width / 2 >= left - .01f, "$it")
                assertTrue(it.articleX + it.width / 2 <= right + .01f, "$it")
            }
            assertTrue(layout.articleHeight >= 0f)
        }
    }

    @Test
    fun `a word has one hole per letter and they span its duration on the paper`() {
        val layout = testLayout(phone)
        for (word in layout.score.words) {
            val holes = word.text.indices.map { letterHole(word, it) }.distinct()
            assertEquals(word.letters, holes.size, word.text)
            val top = layout.rollY(word.start, 0f)
            val bottom = layout.rollY(word.end, 0f)
            val middle = (top + bottom) / 2
            val step = (bottom - top) / word.letters
            val shapes = holes.map {
                holeShape(middle + holeOffset(word, it), 1f, step, top, bottom)!!
            }
            assertEquals(top, shapes.first().top, .01f)
            assertEquals(bottom, shapes.last().bottom, .01f)
            assertEquals((word.end - word.start) * RollPace, bottom - top, .01f)
        }
    }

    @Test
    fun `a letter never jumps on its way to its hole`() {
        val layout = testLayout(phone)
        val word = layout.score.words[20]
        val first = slotHalf(word) / word.letters
        var previous: Float? = null
        var pos = word.start - 1.2f
        while (pos < word.end + .3f) {
            val q = punched(layout.rollY(word.start, pos) + first - phone.bar)
            previous?.let { assertTrue(abs(q - it) < .02f, "$it to $q at $pos") }
            previous = q
            pos += 1f / 240
        }
        assertEquals(1f, previous)
    }

    @Test
    fun `a word pulled back past the near line is whole again`() {
        assertEquals(0f, punched(RollNear))
        assertEquals(0f, punched(RollNear + 200))
        assertEquals(1f, punched(RollGone))
    }

    @Test
    fun `the bar and the voice and the caption agree on the word`() {
        val layout = testLayout(phone)
        val score = layout.score
        val random = Random(77)
        repeat(60) {
            val word = score.words[random.nextInt(score.words.size)]
            val pos = lerp(word.start + .06f, word.end - .06f, random.nextFloat())
            val atBar =
                score.words.indices.filter {
                    val pose = layout.pose(it, 1f, pos, 0f)
                    val half = slotHalf(score.words[it])
                    pose.y - half <= phone.bar && pose.y + half > phone.bar
                }
            assertEquals(listOf(word.index), atBar)
            assertEquals(word.index, score.spokenAt(pos))
            assertEquals(
                listOf(word.index),
                score.words.indices.filter {
                    val fill = captionFill(score.words[it], pos)
                    fill > 0f && fill < 1f
                },
            )
            val line = layout.places[word.index].captionLine
            assertTrue(abs(layout.captionLineAt(pos) - line) < 1f)
        }
    }

    @Test
    fun `the estimated score keeps every word and hole in its pitch column`() {
        for (stage in listOf(phone, small, sideways)) {
            val layout = testLayout(stage)
            layout.places.forEachIndexed { i, place ->
                val pitch = layout.score.words[i].pitch
                assertEquals((pitch * (stage.columns - 1)).roundToInt(), place.column)
                assertEquals(layout.homeX(i), place.printX)
            }
        }
    }

    @Test
    fun `with a voice's times no printed words overlap and no slots touch`() {
        val score = measuredVoiceScore()
        val starts = score.words.zipWithNext { a, b -> b.start - a.start }.sorted()
        assertEquals(.049f, starts.first(), .001f)
        assertEquals(.26f, starts[starts.size / 2], .02f)

        for (stage in listOf(phone, small, sideways)) {
            val layout = testLayout(stage, score)
            val places = layout.places
            fun middle(i: Int) = layout.rollY((score.words[i].start + score.words[i].end) / 2, 0f)
            fun overlap(i: Int, j: Int, xi: Float, xj: Float) =
                abs(middle(i) - middle(j)) < stage.fontSize &&
                    abs(xi - xj) < (places[i].width + places[j].width) / 2

            var crowded = 0
            var touching = 0
            for (i in places.indices) {
                for (j in 0 until i) {
                    if (overlap(i, j, layout.homeX(i), layout.homeX(j))) crowded++
                    assertTrue(
                        !overlap(i, j, places[i].printX, places[j].printX),
                        "${score.words[j].text} and ${score.words[i].text} overlap on $stage",
                    )
                    if (places[i].column == places[j].column) {
                        val gap = (score.words[i].start - score.words[j].end) * RollPace
                        if (gap <= 1.2f) touching++
                    }
                }
                assertTrue(
                    abs(places[i].printX - layout.homeX(i)) <= 40f,
                    "${score.words[i].text} moved ${places[i].printX - layout.homeX(i)} on $stage",
                )
                val margin = 12 + places[i].width / 2
                assertTrue(places[i].printX >= stage.paperLeft + margin - .01f)
                assertTrue(places[i].printX <= stage.paperRight - margin + .01f)
            }
            assertTrue(crowded > 0, "the fixture crowds no words")
            assertEquals(0, touching)
        }
    }

    @Test
    fun `a word's pose runs from its article place to the roll`() {
        val layout = testLayout(phone)
        val place = layout.places[30]
        val word = layout.score.words[30]
        val article = layout.pose(30, 0f, 3f, 50f)
        assertEquals(place.articleX, article.x)
        assertEquals(place.articleY - 50f, article.y)
        assertEquals(place.articleX, article.holeX)
        val roll = layout.pose(30, 1f, 3f, 50f)
        assertEquals(place.printX, roll.x, .01f)
        assertEquals(layout.rollY((word.start + word.end) / 2, 3f), roll.y, .01f)
        assertEquals(place.holeX, roll.holeX, .01f)
    }
}
