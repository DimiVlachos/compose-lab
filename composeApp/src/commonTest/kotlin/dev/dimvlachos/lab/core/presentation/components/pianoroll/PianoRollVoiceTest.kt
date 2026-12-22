package dev.dimvlachos.lab.core.presentation.components.pianoroll

import dev.dimvlachos.lab.core.platform.WaveClip
import dev.dimvlachos.lab.core.platform.speech.SpeechEvent
import dev.dimvlachos.lab.core.platform.speech.SpeechMark
import dev.dimvlachos.lab.core.platform.speech.SpeechRenderer
import dev.dimvlachos.lab.core.platform.speech.SpokenSentence
import dev.dimvlachos.lab.core.platform.speech.VoiceFocus
import dev.dimvlachos.lab.core.platform.speech.VoicePlayer
import dev.dimvlachos.lab.core.platform.speech.awaitUtterance
import dev.dimvlachos.lab.core.platform.speech.inDocumentedOrder
import dev.dimvlachos.lab.core.platform.speech.words
import dev.dimvlachos.lab.pianorolldemo.PianoRollArticle
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PianoRollVoiceTest {
    private val paragraphs = PianoRollArticle.Paragraphs
    private val estimated = RollScore.estimated(paragraphs)

    // One millisecond a frame. Quicker than the estimate, with silence after every sentence.
    private val clips: List<SpokenSentence> =
        estimated.sentences.map { sentence ->
            val marks = mutableListOf<SpeechMark>()
            val samples = mutableListOf<Float>()
            var char = 0
            for (i in sentence.first..sentence.last) {
                val word = estimated.words[i]
                marks += SpeechMark(char, char + word.text.length, samples.size)
                char += word.text.length + 1
                repeat(80 + 40 * word.letters) { samples += .5f }
                repeat(20) { samples += 0f }
            }
            repeat(200) { samples += 0f }
            SpokenSentence(WaveClip(1000, 1, samples.toFloatArray()), marks)
        }

    private class FakeRenderer(
        private val result: List<SpokenSentence>?,
        private val engine: Channel<SpeechEvent>?,
    ) : SpeechRenderer {
        val ready = CompletableDeferred<Unit>()
        var renders = 0
        var closes = 0
        var asked = emptyList<String>()

        override suspend fun render(sentences: List<String>): List<SpokenSentence>? {
            renders++
            asked = sentences
            if (engine == null) ready.await() else engine.awaitUtterance("$renders")
            return result
        }

        override fun close() {
            closes++
        }
    }

    private class FakeFocus(var grants: Boolean = true) : VoiceFocus {
        var requests = 0
        var releases = 0

        override fun request(): Boolean {
            requests++
            return grants
        }

        override fun release() {
            releases++
        }

        override var screenReader = false

        override var onLost: (Boolean) -> Unit = {}
    }

    // What is heard comes [delay] after the clock starts, which the clock leaves out until it is
    // stamped, [after] seconds from its start and not before anything is heard.
    private class Output(val delay: Float = 0f, val after: Float = 0f)

    // Its clock starts late, takes a little longer when it was already running, and gains 2%.
    private inner class FakePlayer(
        private val length: Float,
        private val output: Output,
        private val delay: () -> Float,
    ) : VoicePlayer {
        val plays = mutableListOf<Float>()
        var playsInJoin = 0
        var mostPlaysInJoin = 0
        private var loudness = 0f
        var releases = 0
        private var startsAt: Double? = null

        var watching = false

        override val position: Float?
            get() = at(if (stamped) output.delay else 0f)

        override val stamped: Boolean
            get() = startsAt?.let { now - it > maxOf(output.after, output.delay) } == true

        val heard: Float?
            get() = at(output.delay)

        val audible: Boolean
            get() = loudness > 0f && position != null

        private fun at(late: Float): Float? {
            val start = (startsAt ?: return null) + late
            if (now <= start) return null
            return (plays.last() + (now - start) * 1.02).toFloat().takeIf { it < length }
        }

        override fun play(from: Float) {
            startsAt = now + delay() + if (startsAt != null) .013 else .0
            plays += from
            playsInJoin++
            mostPlaysInJoin = maxOf(mostPlaysInJoin, playsInJoin)
        }

        override fun pause() {
            startsAt = null
            playsInJoin = 0
        }

        override fun setVolume(v: Float) {
            loudness = v
        }

        override fun release() {
            releases++
        }

        override fun watchHeadphones(on: Boolean) {
            watching = on
        }

        override var onInterrupted: () -> Unit = {}
    }

    private var now = 0.0

    private inner class Rig(
        private val test: TestScope,
        stage: RollStage = RollStage(427f, 844f),
        recording: Boolean = false,
        kept: SpokenRoll? = null,
        result: List<SpokenSentence>? = clips,
        engine: Channel<SpeechEvent>? = null,
        private val output: Output = Output(),
        private val delay: () -> Float = { .1f },
        val state: PianoRollState =
            PianoRollState(RollScore.estimated(PianoRollArticle.Paragraphs)),
    ) {
        val events = mutableListOf<PianoRollEvent>()
        val renderer = FakeRenderer(result, engine)
        val focus = FakeFocus()
        val logs = mutableListOf<String>()
        val voice =
            PianoRollVoice(
                state,
                paragraphs,
                renderer,
                focus,
                test.backgroundScope,
                recording,
                kept,
                EmptyCoroutineContext,
                logs::add,
            )
        var player: FakePlayer? = null
        private var millis = 0L
        private var seen: RollScore? = null

        init {
            state.onEvent = events::add
            if (state.layout == null) state.layout(testLayout(stage, state.score))
            voice.attach()
            compose()
        }

        val plays: Int
            get() = player?.plays?.size ?: 0

        val audible: Boolean
            get() = player?.audible == true

        val drift: Float
            get() = (player!!.heard ?: 0f) - RollLead - state.pos

        // What the composition does when the voice arrives.
        fun compose() {
            val pcm = voice.spoken?.pcm ?: return
            if (player != null) return
            player = FakePlayer(pcm.samples.size / pcm.sampleRate.toFloat(), output, delay)
            voice.player = player
        }

        fun rendered() {
            renderer.ready.complete(Unit)
            test.runCurrent()
            compose()
        }

        fun ready() {
            voice.sound(true)
            test.runCurrent()
            rendered()
        }

        fun frame(seconds: Double = 1.0 / 60) {
            now += seconds
            millis += (seconds * 1000).toLong()
            state.step(seconds.toFloat().coerceAtMost(.15f))
            test.runCurrent()
            compose()
            if (state.m > 0f)
                seen?.let { assertSame(it, state.score, "The slots changed in sight") }
            seen = state.score.takeIf { state.m > 0f }
        }

        fun assertWaiting() {
            assertTrue(state.warming)
            assertFalse(state.settled)
            assertEquals(PianoRollMode.Article, state.mode)
            assertEquals(0f, state.m)
            assertEquals(-RollLead, state.pos)
            assertEquals(VoiceStatus.Preparing, voice.status)
        }

        fun run(seconds: Float, each: () -> Unit = {}) {
            repeat((seconds * 60).toInt()) {
                frame()
                each()
            }
        }

        fun runUntil(limit: Float = 10f, met: () -> Boolean) {
            var left = (limit * 60).toInt()
            while (!met()) {
                assertTrue(left-- > 0, "Never happened")
                frame()
            }
        }

        fun speaking() {
            ready()
            state.listen()
            runUntil { audible }
        }

        fun press(y: Float = 300f) = state.pointerDown(200f, y, millis)

        fun moveTo(y: Float) = state.pointerMove(y, millis)

        fun lift() {
            millis += 200
            state.pointerUp(millis)
        }

        fun drag(by: Float) {
            press()
            repeat(20) {
                frame()
                moveTo(300f + by * (it + 1) / 20)
            }
            lift()
        }

        fun flick(perMove: Float) {
            press(500f)
            for (i in 1..4) {
                millis += 16
                moveTo(500f + i * perMove)
            }
            state.pointerUp(millis)
        }

        fun notes(): Int = events.count { it is PianoRollEvent.Reached }

        fun missing(cause: String) = "voice missing: $cause"
    }

    private fun delays(): List<() -> Float> {
        val random = Random(7)
        return listOf({ 0f }, { .1f }, { .25f }, { .06f + .08f * random.nextFloat() })
    }

    private class Recorded(val text: String, val frames: Int, val marks: List<SpeechMark>)

    private val recordedFrameFirst =
        listOf(
            Recorded(
                "High notes live on the right.",
                38615,
                listOf(
                    SpeechMark(360, 0, 4),
                    SpeechMark(4559, 5, 10),
                    SpeechMark(12359, 11, 15),
                    SpeechMark(16320, 16, 18),
                    SpeechMark(20399, 19, 22),
                    SpeechMark(21599, 23, 28),
                ),
            ),
            Recorded(
                "Did anyone dance?",
                32173,
                listOf(SpeechMark(360, 0, 3), SpeechMark(5520, 4, 10), SpeechMark(15719, 11, 16)),
            ),
            Recorded(
                "Walt smiles.",
                26412,
                listOf(SpeechMark(360, 0, 4), SpeechMark(6840, 5, 11)),
            ),
            Recorded(
                "Everyone did, he says.",
                47094,
                listOf(
                    SpeechMark(360, 0, 8),
                    SpeechMark(12119, 9, 12),
                    SpeechMark(23519, 14, 16),
                    SpeechMark(27239, 17, 21),
                ),
            ),
            Recorded(
                "Even the dog.",
                24062,
                listOf(SpeechMark(360, 0, 4), SpeechMark(7559, 5, 8), SpeechMark(9719, 9, 12)),
            ),
        )

    private fun Recorded.documented() = marks.map {
        SpeechMark(startChar = it.endChar, endChar = it.frame, frame = it.startChar)
    }

    private fun Recorded.read(marks: List<SpeechMark>) =
        marks.inDocumentedOrder(text.length, frames)

    @Test
    fun `marks sent frame first still start every word where it was recorded`() {
        for (sentence in recordedFrameFirst) {
            val wave = WaveClip(24000, 1, FloatArray(sentence.frames) { .5f })
            val words = SpokenSentence(wave, sentence.read(sentence.marks)).words(sentence.text)
            assertEquals(sentence.marks.size, words.marked, sentence.text)
            assertEquals(sentence.marks.map { it.startChar }, words.starts, sentence.text)
        }
    }

    @Test
    fun `marks in the documented order are left alone`() {
        for (sentence in recordedFrameFirst) {
            assertEquals(sentence.documented(), sentence.read(sentence.documented()))
        }
    }

    @Test
    fun `marks that fit neither order throughout are all dropped`() {
        val sentence = recordedFrameFirst.first()
        val turned = sentence.marks
        val documented = sentence.documented()
        val bad =
            listOf(
                turned.take(3) + documented.drop(3),
                documented.take(1) + turned.drop(1),
                turned.dropLast(1) + turned.last().copy(startChar = sentence.frames + 1),
                turned.dropLast(1) + turned.last().copy(frame = sentence.text.length + 1),
                documented.dropLast(1) + documented.last().copy(frame = sentence.frames + 1),
                documented.dropLast(1) + documented.last().copy(endChar = sentence.text.length + 1),
                documented.drop(1) + documented.first().copy(startChar = -1),
                documented.drop(1) + documented.first().copy(endChar = 0),
            )
        for (marks in bad) assertEquals(emptyList(), sentence.read(marks), "$marks")
    }

    @Test
    fun `a sentence without marks stays without them`() {
        assertEquals(emptyList(), recordedFrameFirst.first().read(emptyList()))
    }

    @Test
    fun `the voiced score takes its times from the clips`() {
        val score = RollScore.voiced(paragraphs, clips)
        assertEquals(RollSource.Voice, score.source)
        assertEquals(estimated.words.map { it.text }, score.words.map { it.text })
        assertEquals(estimated.words.map { it.pitch }, score.words.map { it.pitch })
        assertEquals(estimated.sentences, score.sentences)
        assertEquals(0f, score.words[0].start)
        assertEquals(.24f, score.words[0].end, .0001f)
        assertEquals(.26f, score.words[1].start, .0001f)
        score.sentences.zipWithNext { a, b ->
            val last = score.words[a.last]
            val next = score.words[b.first]
            val pause = if (next.paragraph == last.paragraph) .42f else .77f
            assertEquals(pause, next.start - last.end, .001f)
        }
        assertEquals(score.words.last().end + .6f, score.total, .0001f)
    }

    @Test
    fun `the voice covers the whole roll and every word starts with sound`() {
        val spoken = spokenRoll(paragraphs, clips)
        val score = spoken.score
        assertEquals(184, spoken.marked)
        assertEquals(((RollLead + score.total) * 1000).toInt(), spoken.pcm.samples.size, 2)
        for (word in score.words) {
            val at = ((RollLead + word.start) * 1000 + .5f).toInt()
            assertTrue(spoken.pcm.samples[at + 1] > 0, word.text)
            assertEquals(0, spoken.pcm.samples[((RollLead + word.end) * 1000 + 1.5f).toInt()])
        }
    }

    private fun assertEquals(expected: Int, actual: Int, within: Int) =
        assertTrue(abs(expected - actual) <= within, "$expected but was $actual")

    @Test
    fun `a place carries over by word and fraction`() {
        val voiced = RollScore.voiced(paragraphs, clips)
        assertEquals(-RollLead, estimated.carry(-RollLead, voiced))
        assertEquals(voiced.total, estimated.carry(estimated.total, voiced), .001f)
        for (i in listOf(0, 41, 183)) {
            val from = estimated.words[i]
            val to = voiced.words[i]
            assertEquals(
                lerp(to.start, to.end, .25f),
                estimated.carry(lerp(from.start, from.end, .25f), voiced),
                .001f,
            )
        }
        val gap = (estimated.words[40].end + estimated.words[41].start) / 2
        assertEquals(
            (voiced.words[40].end + voiced.words[41].start) / 2,
            estimated.carry(gap, voiced),
            .001f,
        )
    }

    @Test
    fun `the voice keeps to the paper from its first audible frame`() = runTest {
        for (delay in delays()) {
            val rig = Rig(this, delay = delay)
            rig.ready()
            rig.state.listen()
            var heard = 0
            var last = rig.state.pos
            val watch = {
                val moved = rig.state.pos - last
                assertTrue(moved in -.001f..(1.1f / 60), "$moved")
                last = rig.state.pos
                if (rig.audible) {
                    heard++
                    assertTrue(abs(rig.drift) < .04f, "${rig.drift}")
                }
            }
            rig.run(12f, watch)
            repeat(3) {
                rig.drag(120f)
                last = rig.state.pos
                assertFalse(rig.audible)
                rig.run(6f, watch)
                assertTrue(rig.audible)
            }
            assertTrue(heard > 60 * 15, "$heard")
            assertTrue(rig.player!!.mostPlaysInJoin in 1..2)
            assertEquals(VoiceStatus.Ready, rig.voice.status)
        }
    }

    @Test
    fun `from the top the first word is spoken with every start delay`() = runTest {
        for (delay in delays()) {
            val rig = Rig(this, delay = delay)
            rig.ready()
            rig.state.listen()
            rig.runUntil { rig.state.pos >= 0f }
            assertTrue(rig.audible)
            rig.run(3f)
            assertEquals(0, rig.notes())
        }
    }

    @Test
    fun `one stalled frame is made up within two seconds`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        rig.run(3f)
        val plays = rig.plays
        rig.frame(.22)
        assertTrue(rig.drift > .04f)
        assertTrue(rig.audible)
        rig.run(2f)
        rig.run(3f) { assertTrue(abs(rig.drift) < .04f) }
        assertEquals(plays, rig.plays)
    }

    @Test
    fun `a long stall joins again and the third within ten seconds gives notes`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        repeat(2) {
            rig.run(2f)
            assertTrue(rig.audible)
            val pos = rig.state.pos
            rig.frame(.4)
            assertFalse(rig.audible)
            assertTrue(rig.state.pos - pos < .17f)
        }
        rig.run(2f)
        assertTrue(rig.audible)
        rig.frame(.4)
        val plays = rig.plays
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertEquals(1, rig.focus.releases)
        val notes = rig.notes()
        rig.run(5f)
        assertEquals(plays, rig.plays)
        assertTrue(rig.notes() > notes)
        assertTrue(rig.state.playing)
        assertEquals(1, rig.logs.count { it.startsWith("voice missing") })
    }

    @Test
    fun `stalls far apart and the finger do not add up`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        repeat(4) {
            rig.run(1f)
            rig.drag(60f)
            rig.run(1f)
        }
        repeat(4) {
            rig.run(6f)
            assertTrue(rig.audible)
            rig.frame(.4)
        }
        rig.run(2f)
        assertTrue(rig.audible)
    }

    @Test
    fun `nothing is rendered while sound is off`() = runTest {
        val rig = Rig(this)
        rig.run(1f)
        assertEquals(0, rig.renderer.renders)
        assertEquals(VoiceStatus.Off, rig.voice.status)
        rig.voice.sound(true)
        rig.run(1f)
        assertEquals(1, rig.renderer.renders)
        assertEquals(VoiceStatus.Preparing, rig.voice.status)
        assertEquals(17, rig.renderer.asked.size)
        assertEquals("Even the dog.", rig.renderer.asked.last())
        rig.rendered()
        assertEquals(VoiceStatus.Ready, rig.voice.status)
        rig.voice.sound(false)
        assertEquals(VoiceStatus.Off, rig.voice.status)
        rig.voice.sound(true)
        rig.run(1f)
        assertEquals(1, rig.renderer.renders)
        assertEquals(1, rig.renderer.closes)
        assertEquals(VoiceStatus.Ready, rig.voice.status)
        assertTrue(rig.logs.single().startsWith("voice ready: 184/184 words, "))
    }

    @Test
    fun `a recording has neither the voice nor its slots`() = runTest {
        val rig = Rig(this, recording = true, kept = spokenRoll(paragraphs, clips))
        rig.ready()
        rig.state.listen()
        assertFalse(rig.state.warming)
        rig.run(8f)
        assertEquals(0, rig.renderer.renders)
        assertEquals(0, rig.plays)
        assertEquals(0, rig.focus.requests)
        assertEquals(RollSource.Estimated, rig.state.score.source)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertTrue(rig.notes() > 0)
    }

    @Test
    fun `a phone without a voice plays notes`() = runTest {
        val rig = Rig(this, result = null)
        rig.ready()
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        rig.state.listen()
        assertFalse(rig.state.warming)
        rig.run(8f)
        assertTrue(rig.notes() > 0)
        assertEquals(0, rig.focus.requests)
        assertEquals(1, rig.renderer.closes)
    }

    @Test
    fun `a render that comes back wrong plays notes`() = runTest {
        val rig = Rig(this, result = clips.drop(1))
        rig.ready()
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertTrue(rig.logs.single().startsWith("voice missing: "))
    }

    @Test
    fun `focus is taken once from Listen to rest`() = runTest {
        val rig = Rig(this)
        rig.ready()
        assertEquals(0, rig.focus.requests)
        rig.state.listen()
        rig.runUntil { rig.audible }
        repeat(3) {
            rig.drag(120f)
            rig.run(3f)
        }
        assertEquals(1, rig.focus.requests)
        assertEquals(0, rig.focus.releases)
        rig.state.toggle(false)
        assertFalse(rig.audible)
        assertEquals(1, rig.focus.releases)
        rig.state.done()
        assertEquals(1, rig.focus.releases)
    }

    @Test
    fun `a finger mutes at once and the voice returns at a word start`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        rig.run(4f)
        rig.press()
        assertFalse(rig.audible)
        rig.run(1f) { assertFalse(rig.audible) }
        rig.moveTo(420f)
        rig.lift()
        val notes = rig.notes()
        var before = rig.state.pos
        while (!rig.audible) {
            before = rig.state.pos
            rig.frame()
        }
        val word = rig.state.score.words[rig.state.word]
        assertTrue(word.start > before && word.start <= rig.state.pos)
        assertTrue(rig.notes() >= notes)
        val after = rig.notes()
        rig.run(3f)
        assertEquals(after, rig.notes())
    }

    @Test
    fun `a back swipe mutes and the voice returns when it is cancelled`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        rig.state.backProgress(.1f)
        assertFalse(rig.audible)
        val plays = rig.plays
        rig.run(1f)
        assertEquals(plays, rig.plays)
        rig.state.backCancelled()
        rig.run(4f)
        assertTrue(rig.audible)
        assertEquals(1, rig.focus.requests)
        assertEquals(0, rig.focus.releases)
    }

    @Test
    fun `an interruption rests the roll until it is played again`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        val interruptions = listOf({ rig.focus.onLost(false) }, { rig.player!!.onInterrupted() })
        interruptions.forEachIndexed { i, interrupt ->
            interrupt()
            assertFalse(rig.state.playing)
            assertFalse(rig.audible)
            assertTrue(rig.events.last() is PianoRollEvent.Paused)
            assertEquals(i + 1, rig.focus.releases)
            rig.run(3f)
            assertFalse(rig.state.playing)
            val events = rig.events.size
            interrupt()
            assertEquals(events, rig.events.size)
            rig.state.toggle()
            rig.runUntil { rig.audible }
        }
    }

    @Test
    fun `the voice is not heard before its clock is stamped`() = runTest {
        for (output in listOf(Output(.06f, .3f), Output(.2f, .3f), Output(.3f, .6f))) {
            val rig = Rig(this, output = output)
            rig.ready()
            rig.state.listen()
            var heard = 0
            val watch = {
                if (rig.audible) {
                    heard++
                    assertTrue(rig.player!!.stamped)
                    assertTrue(abs(rig.drift) < .04f, "${rig.drift}")
                }
            }
            rig.run(6f, watch)
            for (by in listOf(60f, 90f, 120f, 150f)) {
                rig.drag(by)
                rig.run(5f, watch)
                assertTrue(rig.audible)
            }
            assertTrue(heard > 60 * 10, "$heard")
            assertTrue(rig.player!!.mostPlaysInJoin in 1..2)
            val joins = rig.logs.filter { it.startsWith("voice joined") }
            assertEquals(5, joins.size)
            assertTrue(joins.all { "clock stamped" in it }, "$joins")
        }
    }

    @Test
    fun `later joins need one play as the start delay is known`() = runTest {
        for (delay in listOf(0f, .06f, .2f, .3f)) {
            val rig = Rig(this, output = Output(delay, delay + .1f))
            rig.speaking()
            rig.run(2f)
            rig.drag(120f)
            rig.player!!.mostPlaysInJoin = 0
            repeat(4) {
                rig.run(5f)
                assertTrue(rig.audible)
                rig.drag(120f)
            }
            assertEquals(1, rig.player!!.mostPlaysInJoin, "$delay")
        }
    }

    @Test
    fun `a clock that is never stamped is waited for once a listening`() = runTest {
        val rig = Rig(this, output = Output(.03f, 1000f))
        rig.ready()
        fun assertSpeaking() {
            assertTrue(rig.audible)
            assertTrue(abs(rig.drift) < .08f, "${rig.drift}")
            assertTrue("clock not stamped" in rig.logs.last(), rig.logs.last())
        }
        fun assertJoinsAtOnce() {
            rig.runUntil { rig.player!!.playsInJoin > 0 }
            val from = rig.state.pos
            rig.runUntil { rig.audible }
            assertTrue(rig.state.pos - from < 1f, "waited ${rig.state.pos - from} s")
            assertSpeaking()
            rig.run(1.5f)
        }
        repeat(2) {
            rig.state.listen()
            rig.runUntil { rig.player!!.playsInJoin > 0 }
            rig.run(.9f) { assertFalse(rig.audible) }
            rig.run(1.5f)
            assertSpeaking()
            rig.drag(120f)
            assertJoinsAtOnce()
            rig.state.toggle(false)
            rig.run(1f)
            rig.state.toggle()
            assertJoinsAtOnce()
            rig.state.done()
            rig.run(3f)
        }
        assertTrue(rig.player!!.mostPlaysInJoin in 1..2)
        assertEquals(VoiceStatus.Ready, rig.voice.status)
    }

    @Test
    fun `a screen reader that speaks does not rest the roll`() = runTest {
        val rig = Rig(this)
        rig.focus.screenReader = true
        rig.speaking()
        rig.focus.onLost(true)
        assertTrue(rig.state.playing)
        assertTrue(rig.audible)
        assertEquals(0, rig.focus.releases)
        rig.focus.onLost(false)
        assertFalse(rig.state.playing)
        assertFalse(rig.audible)
        assertEquals(1, rig.focus.releases)

        rig.focus.screenReader = false
        rig.state.toggle()
        rig.runUntil { rig.audible }
        rig.focus.onLost(true)
        assertFalse(rig.state.playing)
        assertEquals(2, rig.focus.releases)
    }

    @Test
    fun `unplugged headphones rest the roll whenever it plays`() = runTest {
        val meanwhile =
            listOf<Pair<Rig.() -> Unit, Rig.() -> Unit>>(
                Pair({}, {}),
                Pair({ press() }, { lift() }),
                Pair(
                    {
                        press()
                        frame()
                        moveTo(420f)
                    },
                    { lift() },
                ),
                Pair({ state.rewind() }, {}),
                Pair({ state.backProgress(.1f) }, { state.backCancelled() }),
            )
        for ((begin, end) in meanwhile) {
            val rig = Rig(this)
            rig.speaking()
            rig.run(4f)
            rig.begin()
            rig.run(.3f)
            assertTrue(rig.state.playing)
            assertTrue(rig.player!!.watching)
            rig.player!!.onInterrupted()
            assertFalse(rig.state.playing)
            assertFalse(rig.player!!.watching)
            assertEquals(1, rig.focus.releases)
            val plays = rig.plays
            rig.run(.3f)
            rig.end()
            rig.run(4f)
            assertFalse(rig.state.playing)
            assertEquals(plays, rig.plays)
        }
    }

    @Test
    fun `headphones unplugged before the voice has joined rest the roll`() = runTest {
        val rig = Rig(this)
        rig.ready()
        assertFalse(rig.player!!.watching)
        rig.state.listen()
        rig.run(.5f)
        assertTrue(rig.player!!.watching)
        assertEquals(0, rig.plays)
        rig.player!!.onInterrupted()
        assertFalse(rig.state.playing)
        rig.run(4f)
        assertEquals(0, rig.plays)
        assertFalse(rig.player!!.watching)
    }

    @Test
    fun `the headphones are watched until the roll rests or closes or is let go`() = runTest {
        val stops =
            listOf<Rig.() -> Unit>(
                { state.toggle(false) },
                { state.done() },
                { state.leave() },
                { state.reset() },
                { voice.release() },
            )
        for (stop in stops) {
            val rig = Rig(this)
            rig.speaking()
            assertTrue(rig.player!!.watching)
            rig.stop()
            assertFalse(rig.player!!.watching)
            rig.run(2f)
            assertFalse(rig.player!!.watching)
        }
    }

    @Test
    fun `with sound off the voice never plays`() = runTest {
        val rig = Rig(this, kept = spokenRoll(paragraphs, clips))
        rig.state.listen()
        assertEquals(RollSource.Voice, rig.state.score.source)
        rig.run(6f)
        assertEquals(VoiceStatus.Off, rig.voice.status)
        assertEquals(0, rig.plays)
        assertEquals(0, rig.focus.requests)
        rig.voice.sound(true)
        rig.runUntil { rig.audible }
        rig.voice.sound(false)
        assertFalse(rig.audible)
        assertEquals(1, rig.focus.releases)
        assertTrue(rig.state.playing)
        assertEquals(0, rig.renderer.renders)
    }

    @Test
    fun `from the top the page waits for the voice and folds once with its slots`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        rig.state.listen()
        rig.run(1f) { rig.assertWaiting() }
        rig.rendered()
        rig.frame()
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertFalse(rig.state.warming)
        assertEquals(RollSource.Voice, rig.state.score.source)
        assertEquals(VoiceStatus.Ready, rig.voice.status)
        rig.runUntil { rig.state.pos >= 0f }
        assertTrue(rig.audible)
        assertEquals(1, rig.events.count { it is PianoRollEvent.Listening })
    }

    @Test
    fun `from the top the page waits four seconds and then folds with notes`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        rig.run(1f)
        rig.state.listen()
        rig.run(3.9f) { rig.assertWaiting() }
        rig.run(.2f)
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertTrue(rig.state.m > 0f)
        assertFalse(rig.state.warming)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertEquals(listOf(rig.missing("it was not ready in time")), rig.logs)
        rig.run(4f)
        assertTrue(rig.notes() > 0)

        rig.rendered()
        rig.run(3f)
        assertEquals(RollSource.Estimated, rig.state.score.source)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertEquals(0, rig.plays)
        assertEquals(0, rig.focus.requests)

        rig.state.done()
        rig.run(3f)
        val word = rig.state.word
        rig.state.listen()
        assertEquals(RollSource.Voice, rig.state.score.source)
        assertEquals(word, rig.state.word)
        rig.runUntil { rig.audible }
    }

    @Test
    fun `a voice that fails during the wait folds the page with notes`() = runTest {
        for (result in listOf(null, clips.drop(1))) {
            val rig = Rig(this, result = result)
            rig.voice.sound(true)
            rig.state.listen()
            rig.run(1f) { rig.assertWaiting() }
            rig.rendered()
            rig.frame()
            assertEquals(PianoRollMode.Roll, rig.state.mode)
            assertFalse(rig.state.warming)
            assertEquals(VoiceStatus.Missing, rig.voice.status)
            rig.run(6f)
            assertEquals(RollSource.Estimated, rig.state.score.source)
            assertTrue(rig.notes() > 0)
            assertEquals(0, rig.plays)
            assertFalse(rig.logs.any { "in time" in it })
        }
    }

    @Test
    fun `from the top a second tap or a rest or leaving the app cancels the wait`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        val cancels =
            listOf({ rig.state.listen() }, { rig.state.toggle(false) }, { rig.state.leave() })
        for (cancel in cancels) {
            rig.state.listen()
            rig.run(1f) { rig.assertWaiting() }
            cancel()
            assertFalse(rig.state.warming)
            rig.run(5f)
            assertEquals(PianoRollMode.Article, rig.state.mode)
            assertEquals(0f, rig.state.m)
            assertTrue(rig.state.settled)
        }
        assertTrue(rig.events.isEmpty())
        rig.rendered()
        rig.run(1f)
        assertEquals(PianoRollMode.Article, rig.state.mode)
        rig.state.listen()
        assertEquals(RollSource.Voice, rig.state.score.source)
    }

    @Test
    fun `from the top sound off during the wait folds at once and silently`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        rig.state.listen()
        rig.run(1f) { rig.assertWaiting() }
        rig.voice.sound(false)
        rig.frame()
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertTrue(rig.state.m > 0f)
        assertFalse(rig.state.warming)
        assertEquals(VoiceStatus.Off, rig.voice.status)
        rig.run(6f)
        assertEquals(RollSource.Estimated, rig.state.score.source)
        assertEquals(0, rig.plays)
        assertEquals(0, rig.focus.requests)
        assertTrue(rig.logs.isEmpty())
    }

    @Test
    fun `the page folding back from the blank leader turns round with the slots it has`() =
        runTest {
            for (arrives in listOf(0f, .5f, 100f)) {
                val rig = Rig(this)
                rig.state.listen()
                rig.run(.6f)
                rig.state.done()
                rig.run(.1f)
                assertEquals(-RollLead, rig.state.pos)
                assertTrue(rig.state.m > 0f)
                rig.voice.sound(true)
                if (arrives == 0f) rig.rendered()
                rig.state.listen()
                assertEquals(PianoRollMode.Roll, rig.state.mode)
                assertFalse(rig.state.warming)
                assertEquals(VoiceStatus.Missing, rig.voice.status)
                rig.run(arrives.coerceAtMost(1f))
                if (arrives < 1f) rig.rendered()
                rig.run(5f)
                assertEquals(RollSource.Estimated, rig.state.score.source)
                assertEquals(0, rig.plays)
                assertTrue(rig.notes() > 0)
            }
        }

    @Test
    fun `an engine that never answers gives notes and may be tried again`() = runTest {
        val engine = Channel<SpeechEvent>(Channel.UNLIMITED)
        val rig = Rig(this, engine = engine)
        rig.voice.sound(true)
        runCurrent()
        advanceTimeBy(9.seconds)
        rig.state.listen()
        rig.run(.5f) { rig.assertWaiting() }
        advanceTimeBy(1.seconds)
        runCurrent()
        rig.frame()
        assertFalse(rig.voice.preparing)
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertEquals(1, rig.renderer.closes)
        advanceTimeBy(60.seconds)
        rig.run(6f)
        assertEquals(RollSource.Estimated, rig.state.score.source)
        assertTrue(rig.notes() > 0)
        assertEquals(listOf(rig.missing("timeout")), rig.logs)

        rig.state.done()
        rig.run(3f)
        rig.voice.sound(false)
        rig.voice.sound(true)
        runCurrent()
        assertEquals(2, rig.renderer.renders)
        rig.state.listen()
        rig.run(1f)
        engine.trySend(SpeechEvent.End("1"))
        rig.run(1f)
        assertTrue(rig.state.warming)
        engine.trySend(SpeechEvent.End("2"))
        rig.runUntil { rig.audible }
        assertEquals(RollSource.Voice, rig.state.score.source)
        assertEquals(2, rig.renderer.closes)
    }

    private fun Rig.resuming() {
        voice.sound(true)
        state.listen()
        run(10f)
        state.done()
        run(3f)
    }

    @Test
    fun `Resume keeps the article until the voice is ready`() = runTest {
        val rig = Rig(this)
        rig.resuming()
        val word = rig.state.word
        rig.state.listen()
        rig.run(2f)
        assertEquals(PianoRollMode.Article, rig.state.mode)
        assertEquals(0f, rig.state.m)
        assertTrue(rig.state.warming)
        assertFalse(rig.state.settled)
        rig.rendered()
        rig.frame()
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertFalse(rig.state.warming)
        assertEquals(RollSource.Voice, rig.state.score.source)
        assertEquals(word, rig.state.word)
        rig.runUntil { rig.audible }
    }

    @Test
    fun `the button counts the time the voice will take once it is ready`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        runCurrent()
        assertEquals(rig.state.score.total, rig.state.listenLeft)
        rig.rendered()
        val voiced = rig.voice.spoken!!.score.total
        assertTrue(abs(voiced - rig.state.score.total) > 1f)
        assertEquals(voiced, rig.state.listenLeft)
    }

    @Test
    fun `Resume starts from the time its button showed`() = runTest {
        val rig = Rig(this)
        rig.resuming()
        rig.rendered()
        assertEquals(RollSource.Estimated, rig.state.score.source)
        val shown = rig.state.listenLeft
        rig.state.listen()
        assertEquals(RollSource.Voice, rig.state.score.source)
        assertEquals(rig.state.score.total - rig.state.pos, shown, .001f)
    }

    @Test
    fun `Resume waits four seconds and then plays notes`() = runTest {
        val rig = Rig(this)
        rig.resuming()
        rig.state.listen()
        rig.run(3.9f)
        assertEquals(PianoRollMode.Article, rig.state.mode)
        rig.run(.2f)
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertFalse(rig.state.warming)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertEquals(RollSource.Estimated, rig.state.score.source)
    }

    @Test
    fun `a second tap or leaving the app cancels the wait`() = runTest {
        val rig = Rig(this)
        rig.resuming()
        val events = rig.events.size
        for (cancel in listOf({ rig.state.listen() }, { rig.state.leave() })) {
            rig.state.listen()
            rig.run(1f)
            assertTrue(rig.state.warming)
            cancel()
            assertFalse(rig.state.warming)
            rig.run(5f)
            assertEquals(PianoRollMode.Article, rig.state.mode)
        }
        assertEquals(events, rig.events.size)
        assertTrue(rig.state.settled)
    }

    @Test
    fun `sound off ends the wait and starts the silent roll`() = runTest {
        val rig = Rig(this)
        rig.resuming()
        rig.state.listen()
        rig.run(1f)
        rig.voice.sound(false)
        rig.frame()
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertFalse(rig.state.warming)
        assertEquals(VoiceStatus.Off, rig.voice.status)
    }

    @Test
    fun `the first visible sentence is chosen when the morph starts`() = runTest {
        val small = RollStage(360f, 500f)
        val rig = Rig(this, stage = small)
        rig.voice.sound(true)
        rig.press(450f)
        rig.moveTo(250f)
        rig.lift()
        rig.state.listen()
        rig.run(1f)
        assertTrue(rig.state.warming)
        rig.press(450f)
        rig.moveTo(250f)
        rig.lift()
        assertEquals(400f, rig.state.scroll)
        rig.rendered()
        rig.frame()
        val score = rig.state.score
        assertEquals(RollSource.Voice, score.source)
        val first = testLayout(small, score).firstSentenceBelow(400f)!!.first
        assertEquals(score.words[first].start - .5f, rig.state.pos, .02f)
    }

    @Test
    fun `Listen while the page folds back turns round at once with its slots`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        rig.state.listen()
        rig.run(10f)
        rig.state.done()
        rig.run(.3f)
        assertTrue(rig.state.m > 0f)
        rig.rendered()
        rig.state.listen()
        assertEquals(PianoRollMode.Roll, rig.state.mode)
        assertFalse(rig.state.warming)
        assertEquals(RollSource.Estimated, rig.state.score.source)
        rig.run(4f)
        assertEquals(0, rig.plays)
    }

    @Test
    fun `a render cut short closes the renderer once`() = runTest {
        val rig = Rig(this)
        rig.voice.sound(true)
        runCurrent()
        rig.voice.sound(false)
        runCurrent()
        assertEquals(1, rig.renderer.closes)
        rig.voice.sound(true)
        runCurrent()
        assertEquals(2, rig.renderer.renders)
        rig.voice.release()
        rig.voice.release()
        runCurrent()
        assertEquals(2, rig.renderer.closes)
        assertNull(rig.voice.spoken)
    }

    @Test
    fun `nothing joins again at the end of the audio`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        rig.runUntil(90f) { rig.state.pos >= rig.state.score.words.last().start }
        assertTrue(rig.audible)
        val plays = rig.plays
        rig.run(6f)
        assertEquals(plays, rig.plays)
        assertEquals(1, rig.events.count { it == PianoRollEvent.Ended })
        assertEquals(1, rig.focus.releases)
        assertEquals(1, rig.logs.count { it.startsWith("voice drift p95 ") })
        assertTrue(rig.logs.none { it.startsWith("voice missing") })
    }

    @Test
    fun `a refused focus gives notes until the next Listen`() = runTest {
        val rig = Rig(this)
        rig.focus.grants = false
        rig.ready()
        rig.state.listen()
        rig.run(8f)
        assertEquals(0, rig.plays)
        assertEquals(1, rig.focus.requests)
        assertEquals(0, rig.focus.releases)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertTrue(rig.notes() > 0)
        rig.focus.grants = true
        rig.state.done()
        rig.run(3f)
        rig.state.listen()
        rig.runUntil { rig.audible }
    }

    @Test
    fun `a clock that never starts gives notes after a second`() = runTest {
        val rig = Rig(this, delay = { 1000f })
        rig.ready()
        rig.state.listen()
        rig.runUntil { rig.plays == 1 }
        rig.run(.9f)
        assertEquals(VoiceStatus.Ready, rig.voice.status)
        rig.run(.2f)
        assertEquals(VoiceStatus.Missing, rig.voice.status)
        assertEquals(rig.missing("the clock did not start"), rig.logs.last())
        assertEquals(1, rig.focus.releases)
        rig.run(5f)
        assertEquals(1, rig.plays)
    }

    @Test
    fun `a flick on a resting roll never starts the voice`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        rig.state.toggle(false)
        rig.run(2f)
        val plays = rig.plays
        rig.flick(-30f)
        rig.run(6f)
        assertEquals(plays, rig.plays)
        assertEquals(1, rig.focus.requests)
    }

    @Test
    fun `a new run takes over from one that is still speaking`() = runTest {
        val old = Rig(this)
        old.speaking()
        val fresh = Rig(this, kept = old.voice.spoken, state = old.state)
        old.voice.release()
        old.voice.release()
        assertEquals(1, old.player!!.releases)
        assertEquals(1, old.focus.releases)
        assertFalse(old.audible)
        assertSame(fresh.voice, fresh.state.voice)
        fresh.voice.sound(true)
        fresh.state.reset()
        fresh.state.listen()
        fresh.runUntil { fresh.audible }
        assertEquals(0, fresh.renderer.renders)
        fresh.voice.release()
        assertSame(RollVoice.Silent, fresh.state.voice)
    }

    @Test
    fun `drift is logged at each rest and only when something was heard`() = runTest {
        val rig = Rig(this)
        rig.speaking()
        rig.run(5f)
        rig.state.toggle(false)
        val line = rig.logs.last()
        val found = Regex("voice drift p95 (\\d+) ms max (\\d+) ms").find(line.replace(",", ""))
        val (p95, most) = found!!.destructured
        assertTrue(p95.toInt() <= most.toInt())
        assertTrue(most.toInt() < 40)
        val count = rig.logs.size
        rig.state.done()
        assertEquals(count, rig.logs.size)
        assertNotEquals(0, count)
    }
}
