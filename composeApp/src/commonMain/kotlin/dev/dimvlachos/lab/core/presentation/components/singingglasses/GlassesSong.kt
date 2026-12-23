package dev.dimvlachos.lab.core.presentation.components.singingglasses

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal const val SampleRate = 44100
private const val Beat = 60.0 / 84
internal const val SongSeconds = Beat * 16

private enum class Voice(val trembleFall: Double, val attack: Double, val release: Double) {
    Pad(1.6, .5, .5),
    Bass(.35, .015, .28),
    Kick(.16, .004, .09),
    Brush(.1, .003, .07),
    Hat(.055, .003, .035),
    Keys(.34, .005, .32),
}

private class Note(
    val at: Double,
    val voice: Voice,
    val hz: Double,
    val amp: Float,
    val length: Double,
    val bands: FloatArray,
)

private fun midi(n: Int): Double = 440 * 2.0.pow((n - 69) / 12.0)

private val Notes: List<Note> = buildList {
    fun add(beat: Double, voice: Voice, hz: Double, amp: Float, length: Double, bands: FloatArray) {
        add(Note(beat * Beat, voice, hz, amp, length, bands))
    }

    val roots = intArrayOf(38, 35, 43, 45)
    val chords =
        listOf(
            intArrayOf(54, 57, 61, 66),
            intArrayOf(54, 57, 62, 66),
            intArrayOf(55, 59, 62, 66),
            intArrayOf(57, 61, 64, 66),
        )
    val tune = listOf(74 to 0.0, 78 to .75, 81 to 1.5, 78 to 2.5, 76 to 3.0, 73 to 3.5)
    val answer = listOf(74 to 0.0, 76 to .5, 78 to 1.5, 81 to 2.0, 85 to 2.75, 81 to 3.5)
    for (bar in 0 until 4) {
        val start = bar * 4.0
        for (n in chords[bar]) {
            add(start, Voice.Pad, midi(n), .05f, Beat * 4, floatArrayOf(0f, .3f, .16f, 0f, 0f))
        }
        for ((beat, accent) in listOf(0.0 to 1f, 1.5 to .6f, 2.5 to .8f)) {
            add(
                start + beat,
                Voice.Bass,
                midi(roots[bar]),
                .3f * accent,
                Beat * 1.1,
                floatArrayOf(.55f * accent, .5f * accent, 0f, 0f, 0f),
            )
        }
        for (beat in intArrayOf(0, 2)) {
            add(start + beat, Voice.Kick, 52.0, .6f, .3, floatArrayOf(1f, .15f, 0f, 0f, 0f))
        }
        for (beat in intArrayOf(1, 3)) {
            add(start + beat, Voice.Brush, 2600.0, .12f, .18, floatArrayOf(0f, .1f, .3f, .7f, .3f))
        }
        for (eighth in 0 until 8) {
            val off = eighth % 2 == 1
            add(
                start + eighth / 2.0,
                Voice.Hat,
                9000.0,
                if (off) .07f else .04f,
                .06,
                floatArrayOf(0f, 0f, 0f, .25f, if (off) .85f else .5f),
            )
        }
        for ((n, beat) in if (bar % 2 == 1) answer else tune) {
            add(
                start + beat,
                Voice.Keys,
                midi(n),
                .12f,
                1.1,
                floatArrayOf(0f, .06f, .75f, .3f, .06f),
            )
        }
    }
}

internal fun songEnvelopes(seconds: Double, out: FloatArray) {
    out.fill(0f)
    val t = seconds.mod(SongSeconds)
    for (note in Notes) {
        var since = t - note.at
        if (since < 0) since += SongSeconds
        if (since > 3) continue
        val loud = (min(1.0, since / .02) * exp(-since / note.voice.trembleFall)).toFloat()
        if (loud > .01f) for (i in 0 until BandCount) out[i] += note.bands[i] * loud
    }
}

internal enum class Wave {
    Sawtooth,
    Triangle,
}

private const val TableSize = 4096
private val SineTable = FloatArray(TableSize) { sin(2 * PI * it / TableSize).toFloat() }

// WebAudio's own way of playing a saw or a triangle without aliasing: one cycle summed from the
// harmonics below Nyquist, scaled to a peak of 1.
internal class TableOscillator(wave: Wave, hz: Double) {
    private val table = FloatArray(TableSize)
    private val advance = hz * TableSize / SampleRate
    private var at = 0.0

    init {
        var n = 1
        while (n * hz < SampleRate / 2) {
            val size =
                when (wave) {
                    Wave.Sawtooth -> (if (n % 2 == 1) 2.0 else -2.0) / (n * PI)
                    Wave.Triangle ->
                        if (n % 2 == 0) 0.0 else (if (n % 4 == 1) 8.0 else -8.0) / (n * PI * n * PI)
                }.toFloat()
            if (size != 0f) {
                for (k in 0 until TableSize) table[k] += size * SineTable[n * k % TableSize]
            }
            n++
        }
        var peak = 0f
        for (v in table) peak = max(peak, abs(v))
        if (peak > 0f) for (k in 0 until TableSize) table[k] /= peak
    }

    fun next(): Float {
        val i = at.toInt()
        val v = table[i] + (table[(i + 1) % TableSize] - table[i]) * (at - i).toFloat()
        at += advance
        if (at >= TableSize) at -= TableSize
        return v
    }
}

private class Sine(private val hz: Double) {
    private var phase = 0.0

    fun next(): Float {
        val v = sin(2 * PI * phase).toFloat()
        phase = (phase + hz / SampleRate) % 1
        return v
    }
}

private fun cents(hz: Double, cents: Int): Double = hz * 2.0.pow(cents / 1200.0)

private fun envelope(note: Note, t: Double): Float {
    val voice = note.voice
    val releaseAt = if (voice == Voice.Pad) note.length * .7 else voice.attack
    return note.amp *
        when {
            t < voice.attack -> t / voice.attack
            t < releaseAt -> 1.0
            else -> exp(-(t - releaseAt) / voice.release)
        }.toFloat()
}

private fun source(note: Note, noise: FloatArray, random: Random): () -> Float =
    when (note.voice) {
        Voice.Kick -> {
            var phase = 0.0
            var i = 0
            val kick = {
                val v = sin(2 * PI * phase).toFloat()
                val t = i++.toDouble() / SampleRate
                val hz = if (t < .07) 130 * (note.hz / 130).pow(t / .07) else note.hz
                phase = (phase + hz / SampleRate) % 1
                v
            }
            kick
        }
        Voice.Bass -> {
            val low = TableOscillator(Wave.Triangle, note.hz)
            val high = Sine(note.hz * 2)
            val bass = { low.next() + .3f * high.next() }
            bass
        }
        Voice.Pad -> {
            val flat = TableOscillator(Wave.Sawtooth, cents(note.hz, -6))
            val sharp = TableOscillator(Wave.Sawtooth, cents(note.hz, 7))
            val soften = Biquad().apply { lowPass(1500.0, 1.0) }
            val pad = { soften.process(.5 * flat.next() + .5 * sharp.next()).toFloat() }
            pad
        }
        Voice.Keys -> {
            val body = TableOscillator(Wave.Triangle, note.hz)
            val octave = Sine(cents(note.hz * 2, 4))
            val chime = Sine(note.hz * 4.01)
            val keys = { .7f * body.next() + .4f * octave.next() + .16f * chime.next() }
            keys
        }
        Voice.Brush,
        Voice.Hat -> {
            val filter =
                Biquad().apply {
                    if (note.voice == Voice.Hat) highPass(note.hz, .6) else bandPass(note.hz, .6)
                }
            var at = (random.nextFloat() * .5f * SampleRate).toInt()
            val burst = { filter.process(noise[at++].toDouble()).toFloat() }
            burst
        }
    }

private const val NoiseSeed = 11

internal suspend fun renderSong(dispatcher: CoroutineDispatcher = Dispatchers.Default): FloatArray =
    withContext(dispatcher) {
        val loop = FloatArray((SongSeconds * SampleRate).roundToInt())
        val random = Random(NoiseSeed)
        val noise = FloatArray(SampleRate) { random.nextFloat() * 2 - 1 }
        for (note in Notes) {
            ensureActive()
            val noisy = note.voice == Voice.Brush || note.voice == Voice.Hat
            val seconds = if (noisy) .4 else note.length * 2.2 + .1
            val start = ((note.at + .001) * SampleRate).roundToInt()
            val next = source(note, noise, random)
            for (i in 0 until (seconds * SampleRate).toInt()) {
                loop[(start + i) % loop.size] += envelope(note, i.toDouble() / SampleRate) * next()
            }
        }
        loop
    }
