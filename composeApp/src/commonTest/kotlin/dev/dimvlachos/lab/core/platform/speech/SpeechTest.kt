package dev.dimvlachos.lab.core.platform.speech

import dev.dimvlachos.lab.core.platform.WaveClip
import dev.dimvlachos.lab.core.platform.decodeWave
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechTest {
    private val text = "One two, three."

    private fun wave(frames: Int, vararg loud: IntRange): WaveClip {
        val samples = FloatArray(frames)
        for (range in loud) for (i in range) samples[i] = .5f
        return WaveClip(1000, 1, samples)
    }

    private val spoken = wave(1000, 100..299, 300..499, 600..899)

    private fun words(vararg marks: SpeechMark, wave: WaveClip = spoken) =
        SpokenSentence(wave, marks.toList()).words(text)

    private val one = SpeechMark(0, 3, 100)
    private val two = SpeechMark(4, 7, 300)
    private val three = SpeechMark(9, 14, 600)

    @Test
    fun `a voice survives a trip through a WAV file`() {
        val samples = shortArrayOf(0, 1, -1, 12345, Short.MAX_VALUE, Short.MIN_VALUE)
        val clip = decodeWave(encodeWave(VoicePcm(22050, samples)))
        assertEquals(22050, clip.sampleRate)
        assertEquals(1, clip.channels)
        assertContentEquals(FloatArray(6) { samples[it] / 32768f }, clip.samples)
    }

    private val second = 1_000_000_000L

    @Test
    fun `a clock asks for its timestamp until there is one and then rarely`() {
        val clock = PlayClock(VoicePcm(1000, ShortArray(60_000)), 5000, 700, started = second)
        var asked = 0
        fun read(millis: Long, stamp: PlayClock.Stamp?, muted: Boolean = false) =
            clock.read(second + millis * 1_000_000, muted, head = { 700 + millis }) {
                asked++
                stamp
            }
        assertNull(read(0, null, muted = true))
        assertEquals(5.1f, read(100, null, muted = true))
        // Left from the play before, or for nothing of this one.
        assertEquals(5.2f, read(200, PlayClock.Stamp(900, second)))
        assertEquals(5.3f, read(300, PlayClock.Stamp(700, second + 1)))
        assertEquals(4, asked)
        assertFalse(clock.stamped)
        // 80 ms behind the head.
        assertEquals(5.32f, read(400, PlayClock.Stamp(1010, second + 390_000_000)))
        assertTrue(clock.stamped)
        assertEquals(5.42f, read(500, null))
        assertEquals(5, asked)
        assertEquals(15.32f, read(10_400, PlayClock.Stamp(11_020, second + 10_400_000_000)))
        assertEquals(6, asked)
        assertNull(read(59_000, null))
    }

    @Test
    fun `marks give each word its start and silence is no part of a word`() {
        val words = words(one, two, three)
        assertEquals(listOf(100, 300, 600), words.starts)
        assertEquals(listOf(300, 500, 900), words.ends)
        assertEquals(3, words.marked)
    }

    @Test
    fun `a word without a mark shares its neighbours time by letters`() {
        val words = words(one, three)
        assertEquals(listOf(100, 350, 600), words.starts)
        assertEquals(2, words.marked)
    }

    @Test
    fun `words without marks are spread over the sounding part of the sentence`() {
        val words = words(wave = wave(1300, 100..1199))
        assertEquals(listOf(100, 400, 700), words.starts)
        assertEquals(listOf(400, 700, 1200), words.ends)
        assertEquals(0, words.marked)
    }

    @Test
    fun `marks that decrease or overrun the sentence are all dropped`() {
        val spread = words()
        for (bad in listOf(three.copy(frame = 250), three.copy(frame = 1001))) {
            val words = words(one, two, bad)
            assertEquals(spread.starts, words.starts)
            assertEquals(spread.ends, words.ends)
            assertEquals(0, words.marked)
        }
    }

    @Test
    fun `every word lasts even when marks fall together`() {
        val words = words(one, two.copy(frame = 100), three)
        assertEquals(listOf(100, 350, 600), words.starts)
        assertTrue(words.starts.indices.all { words.ends[it] > words.starts[it] })
    }

    @Test
    fun `sentences follow each other by the pause after the last sound`() {
        val clips = listOf(SpokenSentence(spoken, emptyList()), SpokenSentence(spoken, emptyList()))
        assertEquals(listOf(0, 1320), sentenceStarts(clips, listOf(.42f, .77f)))
    }

    @Test
    fun `the stitched voice has its lead and its tail and every sentence in place`() {
        val clips = listOf(SpokenSentence(spoken, emptyList()), SpokenSentence(spoken, emptyList()))
        val voice = stitch(clips, listOf(0, 1320), lead = 1.62f, total = 3f)
        assertEquals(1000, voice.sampleRate)
        assertEquals(4620, voice.samples.size)
        val heard = voice.samples.indices.filter { voice.samples[it] != 0.toShort() }
        assertEquals(1720, heard.first())
        assertEquals(1620 + 1320 + 899, heard.last())
        assertEquals(1400, heard.size)
        assertEquals(16384, voice.samples[1720].toInt())
    }

    @Test
    fun `two channels become one`() {
        val stereo = WaveClip(1000, 2, floatArrayOf(.5f, .25f, .5f, .25f))
        val voice = stitch(listOf(SpokenSentence(stereo, emptyList())), listOf(0), 0f, .002f)
        assertContentEquals(shortArrayOf(12288, 12288), voice.samples)
    }

    @Test
    fun `an empty buffer and a finish in either order end a sentence once`() = runTest {
        val empty = SpeechEvent.Audio("a", wave(0), 2)
        val finish = SpeechEvent.End("a")
        for (ends in listOf(listOf(empty, finish), listOf(finish, empty))) {
            val events = Channel<SpeechEvent>(Channel.UNLIMITED)
            events.trySend(SpeechEvent.Mark("a", 0, 3, 200))
            events.trySend(SpeechEvent.Audio("a", wave(10), 2))
            ends.forEach { events.trySend(it) }
            events.trySend(SpeechEvent.Audio("b", wave(20), 2))
            events.trySend(SpeechEvent.End("b"))

            val a = events.awaitUtterance("a")
            assertEquals(listOf(200), a.marks.map { it.offset })
            assertEquals(listOf(10), a.audio.map { it.wave.frames })
            val b = events.awaitUtterance("b")
            assertEquals(emptyList(), b.marks)
            assertEquals(listOf(20), b.audio.map { it.wave.frames })
        }
    }

    @Test
    fun `buffers join into one sentence and byte marks become frames`() {
        val marks = listOf(SpeechEvent.Mark("a", 0, 3, 0), SpeechEvent.Mark("a", 4, 7, 48))
        val audio = listOf(10, 5).map { SpeechEvent.Audio("a", wave(it, 0..<it), 4) }
        val spoken = Utterance(marks, audio).spoken()!!
        assertEquals(15, spoken.wave.frames)
        assertTrue(spoken.wave.samples.all { it == .5f })
        assertEquals(listOf(0, 12), spoken.marks.map { it.frame })
        assertNull(Utterance(marks, emptyList()).spoken())
    }

    @Test
    fun `a late callback from another render is dropped and a failure is thrown`() = runTest {
        val events = Channel<SpeechEvent>(Channel.UNLIMITED)
        events.trySend(SpeechEvent.Failed("old", "stopped"))
        events.trySend(SpeechEvent.Mark("old", 0, 3, 5))
        events.trySend(SpeechEvent.End("new"))
        assertEquals(emptyList(), events.awaitUtterance("new").marks)
        events.trySend(SpeechEvent.Failed("next", "no luck"))
        val failure = assertFailsWith<SpeechFailure> { events.awaitUtterance("next") }
        assertEquals("no luck", failure.message)
    }

    private fun TestScope.awaiting(
        events: Channel<SpeechEvent>,
        id: String,
    ): Deferred<Result<Utterance>> =
        backgroundScope.async(start = CoroutineStart.UNDISPATCHED) {
            runCatching { events.awaitUtterance(id) }
        }

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private suspend fun Deferred<Result<Utterance>>.assertTimedOut() {
        assertTrue(isCompleted, "Still waiting")
        val failure = await().exceptionOrNull()
        assertTrue(failure is SpeechFailure, "$failure")
        assertEquals("timeout", failure.message)
    }

    @Test
    fun `an utterance with no callback for ten seconds fails`() = runTest {
        val events = Channel<SpeechEvent>(Channel.UNLIMITED)
        val spoken = awaiting(events, "a")
        pass(9_999)
        assertFalse(spoken.isCompleted)
        pass(1)
        spoken.assertTimedOut()
    }

    @Test
    fun `every callback of the utterance starts the ten seconds again`() = runTest {
        val events = Channel<SpeechEvent>(Channel.UNLIMITED)
        val spoken = awaiting(events, "a")
        val callbacks =
            listOf(
                SpeechEvent.Alive("a"),
                SpeechEvent.Audio("a", wave(10), 2),
                SpeechEvent.Mark("a", 0, 3, 200),
                SpeechEvent.Audio("a", wave(20), 2),
            )
        for (callback in callbacks) {
            pass(9_000)
            events.trySend(callback)
            runCurrent()
            assertFalse(spoken.isCompleted)
        }
        pass(9_000)
        events.trySend(SpeechEvent.End("a"))
        runCurrent()
        assertEquals(listOf(10, 20), spoken.await().getOrThrow().audio.map { it.wave.frames })
    }

    @Test
    fun `an engine that falls silent halfway fails ten seconds after its last callback`() =
        runTest {
            val events = Channel<SpeechEvent>(Channel.UNLIMITED)
            val spoken = awaiting(events, "a")
            pass(9_000)
            events.trySend(SpeechEvent.Audio("a", wave(10), 2))
            pass(9_999)
            assertFalse(spoken.isCompleted)
            pass(1)
            spoken.assertTimedOut()
        }

    @Test
    fun `callbacks of another utterance do not hold the ten seconds back`() = runTest {
        val events = Channel<SpeechEvent>(Channel.UNLIMITED)
        val spoken = awaiting(events, "a")
        pass(9_000)
        events.trySend(SpeechEvent.Alive("old"))
        pass(1_000)
        spoken.assertTimedOut()
    }

    @Test
    fun `a callback after the timeout is dropped`() = runTest {
        val events = Channel<SpeechEvent>(Channel.UNLIMITED)
        val late = awaiting(events, "a")
        pass(10_000)
        late.assertTimedOut()
        events.trySend(SpeechEvent.Audio("a", wave(10), 2))
        events.trySend(SpeechEvent.End("a"))
        events.trySend(SpeechEvent.Audio("b", wave(20), 2))
        events.trySend(SpeechEvent.End("b"))
        assertEquals(listOf(20), events.awaitUtterance("b").audio.map { it.wave.frames })
    }
}
