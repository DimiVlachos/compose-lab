package dev.dimvlachos.lab.core.presentation.components.pianoroll

import dev.dimvlachos.lab.pianorolldemo.PianoRollArticle
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PianoRollStateTest {
    private val phone = RollStage(427f, 844f)
    // Short enough for the article to scroll a long way.
    private val small = RollStage(360f, 500f)
    private val score = RollScore.estimated(PianoRollArticle.Paragraphs)
    private val events = mutableListOf<PianoRollEvent>()
    private var clock = 0L

    private class FakeVoice(var says: Boolean = false) : RollVoice {
        var hushes = 0
        val asked = mutableListOf<Int>()

        override fun hush() {
            hushes++
        }

        override fun speaks(word: Int): Boolean {
            asked += word
            return says
        }
    }

    private fun roll(
        voice: RollVoice = RollVoice.Silent,
        stage: RollStage = phone,
    ): PianoRollState =
        PianoRollState(score).also {
            it.voice = voice
            it.onEvent = events::add
            it.layout(testLayout(stage, score))
        }

    private fun PianoRollState.run(seconds: Float, each: () -> Unit = {}) {
        repeat((seconds * 60).toInt()) {
            step(1f / 60)
            clock += 16
            each()
        }
    }

    private fun PianoRollState.listening(seconds: Float) {
        listen()
        run(seconds)
    }

    private fun PianoRollState.restingAt(seconds: Float) {
        listening(seconds)
        toggle(false)
        run(3f)
    }

    private fun PianoRollState.drag(from: Float, to: Float, holdMs: Long = 0) {
        pointerDown(200f, from, clock)
        clock += 100
        pointerMove(to, clock)
        clock += holdMs
        pointerUp(clock)
    }

    private fun PianoRollState.flick(from: Float, perMove: Float, moves: Int = 4) {
        pointerDown(200f, from, clock)
        for (i in 1..moves) {
            clock += 16
            pointerMove(from + i * perMove, clock)
        }
        pointerUp(clock)
    }

    private fun PianoRollState.tap(y: Float = 300f) {
        pointerDown(200f, y, clock)
        clock += 100
        pointerUp(clock)
    }

    @Test
    fun `the demo opens on a settled article`() {
        val state = roll()
        assertEquals(PianoRollMode.Article, state.mode)
        assertEquals(-RollLead, state.pos)
        assertEquals(0f, state.m)
        assertFalse(state.playing)
        assertTrue(state.settled)
    }

    @Test
    fun `Listen from the top morphs into a roll that plays`() {
        val state = roll()
        state.listen()
        assertEquals(PianoRollMode.Roll, state.mode)
        assertEquals(-RollLead, state.pos)
        assertFalse(state.settled)
        state.run(5f)
        assertEquals(1f, state.m)
        assertEquals(1f, state.pauseIcon)
        assertEquals(1f, state.speed, .01f)
        assertTrue(state.pos > 0f)
        assertEquals(score.wordAt(state.pos), state.word)
        assertTrue(events.first() is PianoRollEvent.Listening)
    }

    @Test
    fun `150 dp of drag is 1_63 s`() {
        val state = roll()
        state.listening(10f)
        val from = state.pos
        state.pointerDown(200f, 300f, clock)
        state.pointerMove(450f, clock + 100)
        assertEquals(150 / RollPace, from - state.pos, .001f)
        assertEquals(1.63f, from - state.pos, .01f)
        state.run(.5f)
        assertEquals(1.63f, from - state.pos, .01f)
    }

    @Test
    fun `past an end the paper gives a third and springs back`() {
        val state = roll()
        state.listening(2f)
        state.toggle(false)
        state.pointerDown(200f, 200f, clock)
        val from = state.pos
        state.pointerMove(200f + (from + RollLead + 1) * RollPace, clock + 100)
        assertEquals(-RollLead - .3f, state.pos, .001f)
        clock += 400
        state.pointerUp(clock)
        state.run(3f)
        assertEquals(-RollLead, state.pos, .01f)
    }

    @Test
    fun `a finger that stopped leaves no speed`() {
        val state = roll()
        state.listening(10f)
        state.drag(300f, 450f, holdMs = 120)
        assertEquals(0f, state.speed)
        val from = state.pos
        state.run(2f)
        assertTrue(state.playing)
        assertTrue(state.pos > from + 1f)
        assertEquals(1f, state.speed, .01f)
    }

    @Test
    fun `a flick glides and then settles to playing speed`() {
        val state = roll()
        state.listening(5f)
        val from = state.pos
        state.flick(500f, -30f)
        val released = state.speed
        assertTrue(released > 3f, "$released")
        assertTrue(released <= 26f)
        state.run(5f)
        assertEquals(1f, state.speed, .01f)
        assertTrue(state.pos > from + 5 + released * .15f)
    }

    @Test
    fun `a tap stops a gliding roll without pausing it`() {
        val state = roll()
        state.listening(5f)
        state.flick(500f, -30f)
        state.tap()
        assertTrue(state.playing)
        state.run(2f)
        assertEquals(1f, state.speed, .01f)
    }

    @Test
    fun `the morph stays under one per second and turns round midway`() {
        val state = roll()
        var last = 0f
        var fastest = 0f
        val watch = {
            fastest = max(fastest, abs(state.m - last) * 60)
            last = state.m
        }
        state.listen()
        while (state.m < .5f) state.run(1f / 60, watch)
        state.done()
        state.run(1f / 60, watch)
        while (state.m > .3f) state.run(1f / 60, watch)
        state.listen()
        state.run(3f, watch)
        assertEquals(1f, state.m)
        assertTrue(fastest < 1f, "$fastest")
        assertTrue(fastest > .5f, "$fastest")
    }

    @Test
    fun `a tap on the paper rests the roll and another plays it`() {
        val state = roll()
        state.listening(8f)
        state.tap()
        assertFalse(state.playing)
        assertTrue(events.last() is PianoRollEvent.Paused)
        state.run(3f)
        assertTrue(state.settled)
        val rest = state.pos
        state.run(1f)
        assertEquals(rest, state.pos)
        state.tap()
        assertTrue(state.playing)
        assertEquals(PianoRollEvent.Playing, events.last())
        assertFalse(state.settled)
    }

    @Test
    fun `the button rewinds 10 seconds and twice is 20`() {
        val state = roll()
        state.restingAt(35f)
        var from = state.pos
        state.rewind()
        state.run(5f)
        assertEquals(from - 10, state.pos, .3f)
        from = state.pos
        state.rewind()
        state.rewind()
        state.run(5f)
        assertEquals(from - 20, state.pos, .3f)
        assertEquals(3, events.count { it == PianoRollEvent.Rewound })
    }

    @Test
    fun `arrow keys step a word and rest the roll`() {
        val state = roll()
        state.listening(8f)
        val word = state.word
        state.stepWord(1)
        state.stepWord(1)
        assertFalse(state.playing)
        state.run(3f)
        assertEquals(word + 2, score.spokenAt(state.pos))
        state.stepWord(-1)
        state.run(3f)
        assertEquals(word + 1, score.spokenAt(state.pos))
    }

    @Test
    fun `stepping onto a very short word lands inside it`() {
        for (length in listOf(.02f, .03f)) {
            val short = 40
            val words = score.words.toMutableList()
            words[short] = words[short].copy(end = words[short].start + length)
            words[short + 1] = words[short + 1].copy(start = words[short].end)
            val tight = RollScore(words, score.sentences, score.total, score.source)
            val state = PianoRollState(tight)
            state.layout(testLayout(phone, tight))
            state.listening(3f)
            state.seekWord(short - 1)
            state.run(3f)
            for (by in listOf(1, 1, -1, -1)) {
                val from = tight.wordAt(state.pos)
                state.stepWord(by)
                state.run(3f)
                assertEquals(from + by, tight.spokenAt(state.pos), "$length by $by from $from")
                assertEquals(from + by, state.word)
            }
        }
    }

    @Test
    fun `a step forward before the first word goes to it`() {
        for (by in listOf(1, -1)) {
            val state = roll()
            state.listening(.5f)
            assertTrue(state.pos < score.words[0].start)
            state.stepWord(by)
            state.run(3f)
            assertEquals(0, score.spokenAt(state.pos), "by $by")
            state.stepWord(1)
            state.run(3f)
            assertEquals(1, score.spokenAt(state.pos))
        }
    }

    @Test
    fun `the paper holds still through a back swipe and carries on when it is called off`() {
        for (reduced in listOf(false, true)) {
            val state = roll()
            state.reducedMotion = reduced
            state.listening(12f)
            state.backProgress(.5f)
            val at = state.pos
            val notes = events.count { it is PianoRollEvent.Reached }
            state.run(2f)
            assertEquals(at, state.pos, "reduced $reduced")
            assertEquals(notes, events.count { it is PianoRollEvent.Reached })
            state.backCancelled()
            state.run(.02f)
            assertEquals(at, state.pos, .02f)
            state.run(3f)
            assertTrue(state.playing)
            assertTrue(state.pos > at + 1, "${state.pos} from $at")
        }
    }

    @Test
    fun `a rewind waits for a back swipe to be called off`() {
        val state = roll()
        state.listening(20f)
        val to = state.pos - 10
        state.rewind()
        state.run(.1f)
        state.backProgress(.5f)
        val at = state.pos
        state.run(1f)
        assertEquals(at, state.pos)
        state.backCancelled()
        var lowest = state.pos
        state.run(5f) { lowest = minOf(lowest, state.pos) }
        assertEquals(to, lowest, .3f)
    }

    @Test
    fun `Done lands at the reached word`() {
        val state = roll(stage = small)
        state.listening(30f)
        val reached = score.wordAt(state.pos)
        state.done()
        val layout = testLayout(small, score)
        assertEquals(PianoRollMode.Article, state.mode)
        assertFalse(state.playing)
        assertTrue(state.resumed)
        assertEquals(layout.scrollFor(reached), state.scroll)
        assertTrue(state.scroll > 0f)
        assertEquals(
            PianoRollEvent.Closed(score.sentenceText(reached)),
            events.last(),
        )
        state.run(3f)
        assertEquals(0f, state.m)
        assertTrue(state.settled)
        assertTrue(score.wordAt(state.pos) - reached in 0..1)
    }

    @Test
    fun `Done before the first word reaches nothing`() {
        val state = roll()
        state.listening(.5f)
        state.done()
        assertFalse(state.resumed)
        assertEquals(PianoRollEvent.Closed(null), events.last())
    }

    @Test
    fun `the roll stops at the end and Play winds it back`() {
        val state = roll()
        state.listening(score.total + 8)
        assertFalse(state.playing)
        assertEquals(score.total, state.pos, .02f)
        assertEquals(1, events.count { it == PianoRollEvent.Ended })
        assertTrue(state.settled)
        state.toggle()
        assertTrue(state.playing)
        var lowest = state.pos
        state.run(8f) { lowest = minOf(lowest, state.pos) }
        assertEquals(-.6f, lowest, .2f)
        assertTrue(state.playing)
        assertTrue(state.pos < 6f)
    }

    @Test
    fun `Listen at the end starts from the top`() {
        val state = roll()
        state.listening(score.total + 8)
        state.done()
        state.run(3f)
        state.listen()
        assertEquals(-RollLead, state.pos)
    }

    @Test
    fun `Listen at the end while the page folds back winds back first`() {
        val state = roll()
        state.listening(score.total + 8)
        state.done()
        state.run(.3f)
        assertTrue(state.m > 0f)
        state.listen()
        assertEquals(score.total, state.pos, .02f)
        var lowest = state.pos
        state.run(8f) { lowest = minOf(lowest, state.pos) }
        assertEquals(-.6f, lowest, .2f)
        assertTrue(state.playing)
        assertTrue(state.pos < 6f)
    }

    @Test
    fun `leaving the app rests a playing roll`() {
        val state = roll()
        state.listening(5f)
        state.leave()
        assertFalse(state.playing)
        assertTrue(events.last() is PianoRollEvent.Paused)
        events.clear()
        state.leave()
        assertTrue(events.isEmpty())
    }

    @Test
    fun `Listen resumes when the reached word is still in view`() {
        val state = roll()
        state.listening(20f)
        state.done()
        state.run(3f)
        val reached = state.pos
        state.listen()
        assertEquals(reached, state.pos)
    }

    @Test
    fun `Listen after scrolling picks the first visible sentence`() {
        val state = roll(stage = small)
        state.drag(450f, 150f, holdMs = 120)
        assertEquals(300f, state.scroll)
        state.listen()
        val layout = testLayout(small, score)
        val visible =
            score.sentences.first { layout.places[it.first].articleY - 300f > small.top + 10 }
        assertNotEquals(0, visible.first)
        assertEquals(score.words[visible.first].start - .5f, state.pos, .001f)
    }

    @Test
    fun `a flicked article glides and stays inside its ends`() {
        val state = roll(stage = small)
        val end = testLayout(small, score).articleHeight
        state.flick(400f, -40f)
        val released = state.scroll
        assertFalse(state.settled)
        state.run(3f)
        assertTrue(state.scroll > released)
        assertTrue(state.scroll <= end)
        assertTrue(state.settled)
        state.flick(200f, 80f, moves = 6)
        state.run(3f)
        assertEquals(0f, state.scroll)
    }

    @Test
    fun `a word reaching the bar asks for a note unless the voice says it`() {
        val voice = FakeVoice()
        val state = roll(voice)
        state.listening(8f)
        val notes = events.filterIsInstance<PianoRollEvent.Reached>()
        assertEquals(voice.asked.size, notes.size)
        assertEquals(List(state.word + 1) { it }, voice.asked)
        assertEquals(voice.asked.map { score.words[it].pitch }, notes.map { it.pitch })
        voice.says = true
        events.clear()
        state.run(5f)
        assertTrue(events.none { it is PianoRollEvent.Reached })
    }

    @Test
    fun `a finger or seek or pause or Done mutes the voice at once`() {
        val voice = FakeVoice()
        val state = roll(voice)
        state.listening(12f)
        fun mutes(action: () -> Unit) {
            val before = voice.hushes
            action()
            assertTrue(voice.hushes > before)
        }
        mutes { state.pointerDown(200f, 300f, clock) }
        state.pointerUp(clock + 200)
        mutes { state.rewind() }
        state.run(3f)
        mutes { state.stepWord(1) }
        state.run(3f)
        state.toggle()
        mutes { state.toggle(false) }
        state.toggle()
        mutes { state.done() }
    }

    @Test
    fun `the back swipe mutes and drives the morph until cancelled or completed`() {
        val voice = FakeVoice()
        val state = roll(voice)
        state.listening(20f)
        val hushes = voice.hushes
        state.backProgress(.25f)
        assertTrue(voice.hushes > hushes)
        assertEquals(.75f, state.m)
        assertTrue(state.held)
        state.backProgress(.5f)
        state.run(.5f)
        assertEquals(.5f, state.m)
        state.backCancelled()
        assertFalse(state.held)
        state.run(3f)
        assertEquals(1f, state.m)
        assertEquals(PianoRollMode.Roll, state.mode)

        val reached = score.wordAt(state.pos)
        state.backProgress(.4f)
        assertEquals(testLayout(phone, score).scrollFor(reached), state.scroll)
        state.backCompleted()
        assertEquals(PianoRollMode.Article, state.mode)
        state.run(3f)
        assertEquals(0f, state.m)
        assertTrue(state.settled)
    }

    @Test
    fun `back without a swipe is Done`() {
        val state = roll()
        state.listening(5f)
        state.backCompleted()
        assertEquals(PianoRollMode.Article, state.mode)
    }

    @Test
    fun `with reduced motion the morph is instant and the paper still moves`() {
        val state = roll()
        state.reducedMotion = true
        state.listen()
        assertEquals(1f, state.m)
        state.run(5f)
        assertEquals(1f, state.m)
        assertTrue(state.pos > 0f)
        state.backProgress(.5f)
        assertEquals(1f, state.m)
        state.backCompleted()
        assertEquals(0f, state.m)
        state.run(.1f)
        assertEquals(0f, state.m)
    }

    @Test
    fun `a new layout keeps the place and ends a drag`() {
        val state = roll()
        state.listening(10f)
        state.pointerDown(200f, 300f, clock)
        val pos = state.pos
        state.layout(testLayout(RollStage(850f, 270f), score))
        assertFalse(state.held)
        assertEquals(pos, state.pos)
        state.pointerMove(600f, clock + 100)
        assertEquals(pos, state.pos)
    }

    @Test
    fun `on a wide stage only the paper takes a drag`() {
        val state = roll()
        state.layout(testLayout(RollStage(850f, 270f), score))
        state.listening(3f)
        state.pointerDown(700f, 100f, clock)
        assertFalse(state.held)
        state.pointerUp(clock + 50)
        assertTrue(state.playing)
        state.pointerDown(200f, 100f, clock + 100)
        assertTrue(state.held)
    }

    @Test
    fun `reset puts the article back at the top`() {
        val voice = FakeVoice()
        val state = roll(voice)
        state.listening(30f)
        state.done()
        state.run(3f)
        val hushes = voice.hushes
        state.reset()
        assertTrue(voice.hushes > hushes)
        assertEquals(PianoRollMode.Article, state.mode)
        assertEquals(-RollLead, state.pos)
        assertEquals(0f, state.scroll)
        assertEquals(0f, state.m)
        assertFalse(state.resumed)
        assertTrue(state.settled)
    }
}
