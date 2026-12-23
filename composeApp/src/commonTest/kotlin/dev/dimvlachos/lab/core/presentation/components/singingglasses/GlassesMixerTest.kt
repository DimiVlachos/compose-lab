package dev.dimvlachos.lab.core.presentation.components.singingglasses

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val Rate = 44100
private const val RampSeconds = 10

private fun controls(
    gains: FloatArray = FloatArray(BandCount),
    rimHz: FloatArray = FloatArray(BandCount),
    rimGain: FloatArray = FloatArray(BandCount),
    songGain: Float = 1f,
    songAt: Float = 0f,
) = MixerControls(gains, rimHz, rimGain, songGain, songAt)

private fun only(band: Int, value: Float) = FloatArray(BandCount).also { it[band] = value }

private fun seconds(s: Double): Int = (s * Rate).roundToInt()

private fun GlassesMixer.pull(frames: Int, block: Int = 882): FloatArray {
    val all = FloatArray(frames)
    val out = FloatArray(block)
    var at = 0
    while (at < frames) {
        val n = min(block, frames - at)
        render(out, n)
        out.copyInto(all, at, 0, n)
        at += n
    }
    return all
}

private fun mixer(
    song: FloatArray?,
    controls: MixerControls = controls(),
    leadFrames: Int = 0,
): GlassesMixer =
    GlassesMixer().also {
        it.song = song
        it.controls = controls
        it.opened(leadFrames)
    }

private fun sine(hz: Double, amplitude: Float = .2f, length: Int = Rate) =
    FloatArray(length) { (amplitude * sin(2 * PI * hz * it / Rate)).toFloat() }

// Each sample tells where in the song it is from.
private fun ramp() = FloatArray(Rate * RampSeconds) { .8f * it / (Rate * RampSeconds) }

private fun heardAt(sample: Float): Double = sample / .5 / .8 * RampSeconds

private fun rms(samples: FloatArray): Double =
    sqrt(samples.sumOf { it.toDouble() * it } / samples.size)

private fun maxStep(samples: FloatArray): Float {
    var worst = 0f
    for (i in 1 until samples.size) worst = max(worst, abs(samples[i] - samples[i - 1]))
    return worst
}

// The size of the signal's component at [hz], as a sine's amplitude.
private fun component(samples: FloatArray, hz: Double, window: Boolean = false): Double {
    var re = 0.0
    var im = 0.0
    var total = 0.0
    for (i in samples.indices) {
        val w = if (window) .5 - .5 * cos(2 * PI * i / samples.size) else 1.0
        val phase = 2 * PI * hz * i / Rate
        re += w * samples[i] * cos(phase)
        im += w * samples[i] * sin(phase)
        total += w
    }
    return 2 * sqrt(re * re + im * im) / total
}

class GlassesMixerTest {
    @Test
    fun eachBandPlaysAsLoudAsItsWaterLineSays() {
        for (band in 0 until BandCount) {
            val song = sine(BandHz[band].toDouble())
            fun level(db: Float): Double {
                val m = mixer(song, controls(gains = only(band, db)))
                m.pull(Rate)
                return rms(m.pull(Rate))
            }
            val flat = level(0f)
            assertEquals(.2 * .5 / sqrt(2.0), flat, 1e-4)
            for (db in -12..12 step 3) {
                val heard = 20 * log10(level(db.toFloat()) / flat)
                assertEquals(db.toDouble(), heard, .1, "${BandHz[band]} Hz at $db dB")
            }
        }
    }

    @Test
    fun aBandThatJumpsMakesNoClick() {
        for (band in listOf(0, 3)) {
            val hz = BandHz[band].toDouble()
            val song = sine(hz)
            val loud = mixer(song, controls(gains = only(band, 12f)))
            loud.pull(Rate)
            val steady = maxStep(loud.pull(Rate))
            for (eighth in 0 until 8) {
                val m = mixer(song, controls(gains = only(band, -12f)))
                m.pull(Rate + (Rate / hz * eighth / 8).roundToInt())
                val before = m.pull(64)
                m.controls = controls(gains = only(band, 12f))
                val after = m.pull(Rate / 2)
                val worst = maxStep(before + after)
                assertTrue(worst <= steady * 1.01f, "$hz Hz, eighth $eighth: $worst over $steady")
            }
        }
    }

    @Test
    fun theSawAndTheTriangleDoNotAlias() {
        for ((wave, hz) in listOf(Wave.Sawtooth to 370.0, Wave.Triangle to 1109.0)) {
            val tone = TableOscillator(wave, hz)
            val samples = FloatArray(Rate) { tone.next() }
            val left = DoubleArray(Rate) { samples[it].toDouble() }
            var harmonic = 1
            while (harmonic * hz < Rate / 2) {
                var re = 0.0
                var im = 0.0
                for (i in 0 until Rate) {
                    val phase = 2 * PI * harmonic * hz * i / Rate
                    re += samples[i] * cos(phase)
                    im += samples[i] * sin(phase)
                }
                for (i in 0 until Rate) {
                    val phase = 2 * PI * harmonic * hz * i / Rate
                    left[i] -= 2 * (re * cos(phase) + im * sin(phase)) / Rate
                }
                harmonic++
            }
            val fundamental = component(samples, hz) / sqrt(2.0)
            val rest = sqrt(left.sumOf { it * it } / Rate)
            val below = 20 * log10(rest / fundamental)
            assertTrue(fundamental > .1, "$wave is silent")
            assertTrue(below <= -60, "$wave at $hz Hz leaves $below dB")
        }
    }

    @Test
    fun aPausedSongHoldsItsPlaceWhileARimSings() {
        val m = mixer(ramp(), controls(songAt = 1f))
        val playing = m.pull(seconds(.5))
        assertEquals(1.5, heardAt(playing.last()), .001)
        m.controls =
            controls(songGain = 0f, songAt = 1.5f, rimHz = only(2, 880f), rimGain = only(2, .1f))
        val fading = m.pull(seconds(.1))
        val held = m.position
        val rim = m.pull(Rate)
        assertEquals(held, m.position)
        assertEquals(seconds(1.56).toFloat(), held.toFloat(), 2f)
        assertTrue(rms(fading) > .05 && rms(rim) > .05)
        m.controls = controls(songAt = 1.7f)
        m.pull(seconds(.5))
        assertEquals(seconds(2.2).toFloat(), m.position.toFloat(), 1f)
    }

    @Test
    fun noSongAndNoRimIsSilence() {
        val m = mixer(ramp(), controls(gains = only(1, 12f), songGain = 0f, songAt = 3f))
        assertTrue(m.pull(Rate).all { it == 0f })
        m.controls = controls(rimHz = only(0, 440f), rimGain = only(0, .1f), songAt = 3f)
        assertTrue(rms(m.pull(Rate)) > .05)
        m.controls = controls(rimHz = only(0, 440f), songGain = 0f, songAt = 4f)
        m.pull(Rate)
        assertTrue(m.pull(Rate).all { it == 0f })
    }

    @Test
    fun theRimsSingBeforeTheSongIsReady() {
        val m = mixer(null, controls(rimHz = only(1, 600f), rimGain = only(1, .1f), songAt = 2f))
        assertTrue(rms(m.pull(Rate)) > .05)
        m.controls = controls(songAt = 2f)
        m.pull(Rate)
        assertTrue(m.pull(Rate).all { it == 0f })
        m.song = ramp()
        val first = m.pull(seconds(.06))
        assertTrue(abs(first.first()) < .001f)
        val later = m.pull(seconds(.44))
        assertEquals(2.5, heardAt(later.last()), .001)
    }

    @Test
    fun aReopenedOutputStartsFromSongAt() {
        val song = sine(1000.0, length = Rate * RampSeconds)
        val steady = maxStep(mixer(song).also { it.pull(Rate) }.pull(Rate))
        val m = mixer(song)
        m.pull(Rate)
        m.controls = controls(songAt = 1.1f)
        m.pull(882)
        m.opened(0)
        val after = m.pull(seconds(.5))
        assertEquals(seconds(1.6).toFloat(), m.position.toFloat(), 1f)
        assertTrue(abs(after.first()) < .001f)
        assertTrue(maxStep(after) <= steady * 1.01f)
    }

    @Test
    fun aSongLeftBehindByThePictureGoesBackToItQuietly() {
        val song = sine(1000.0, length = Rate * RampSeconds)
        val steady = maxStep(mixer(song).also { it.pull(Rate) }.pull(Rate))
        val m = mixer(song)
        val before = m.pull(Rate)
        m.controls = controls(songAt = 4f)
        val after = m.pull(seconds(.5))
        assertEquals(seconds(4.44).toFloat(), m.position.toFloat(), 2f)
        val worst = maxStep(before.copyOfRange(before.size - 64, before.size) + after)
        assertTrue(worst <= steady * 1.01f, "$worst over $steady")
        assertTrue(abs(after[seconds(.06)]) < .001f)
    }

    @Test
    fun aSmallGapIsLeftAloneEvenAcrossTheSeam() {
        val m = mixer(ramp())
        m.pull(Rate)
        m.controls = controls(songAt = 1.2f)
        m.pull(882)
        assertEquals(seconds(1.0) + 882, m.position)
        m.controls = controls(songAt = .8f)
        m.pull(882)
        assertEquals(seconds(1.0) + 1764, m.position)

        val end = mixer(ramp(), controls(songAt = 9.9f))
        end.pull(seconds(.05))
        end.controls = controls(songAt = .05f)
        end.pull(882)
        assertEquals(seconds(9.95) + 882, end.position)
    }

    @Test
    fun aLongOutputBufferIsNotTakenForAStalledPicture() {
        val m = mixer(ramp(), leadFrames = seconds(.3))
        m.pull(Rate * 2)
        m.controls = controls(songAt = 1.4f)
        m.pull(882)
        m.pull(seconds(.2))
        assertEquals(seconds(2.2) + 882, m.position)
        m.controls = controls(songAt = 1.5f)
        m.pull(seconds(.5))
        assertEquals(seconds(1.94).toFloat(), m.position.toFloat(), 2f)
    }

    @Test
    fun aRimBendsWithItsWaterWithoutAClick() {
        for (band in 0 until BandCount) {
            fun rim(db: Float) =
                controls(
                    songGain = 0f,
                    rimHz = only(band, glassPitch(band, db)),
                    rimGain = only(band, .095f),
                )
            val steady =
                listOf(-12f, 12f).maxOf { db ->
                    val m = mixer(null, rim(db))
                    m.pull(Rate)
                    maxStep(m.pull(Rate * 3))
                }
            val m = mixer(null, rim(-12f))
            var moving = m.pull(Rate)
            for (frame in 1..30) {
                m.controls = rim(-12f + 24f * frame / 30)
                moving += m.pull(Rate / 60)
            }
            val worst = maxStep(moving)
            assertTrue(worst <= steady * 1.01f, "band $band: $worst over $steady")

            m.pull(Rate / 2)
            val held = m.pull(Rate * 4)
            val want = glassPitch(band, 12f).toDouble()
            val found =
                (-60..60).map { want + it * .1 }.maxBy { component(held, it, window = true) }
            assertEquals(want, found, 1.0, "band $band")
        }
    }

    @Test
    fun nothingLeavesTheRange() = runTest {
        val all = FloatArray(BandCount) { 12f }
        val m =
            mixer(
                renderSong(),
                controls(
                    gains = all,
                    rimHz = FloatArray(BandCount) { glassPitch(it, 12f) },
                    rimGain = FloatArray(BandCount) { .1f },
                ),
            )
        assertTrue(m.pull(seconds(12.0)).all { it in -1f..1f })
        val loud = mixer(sine(60.0, amplitude = 1f), controls(gains = all))
        val out = loud.pull(Rate)
        assertTrue(out.all { it in -1f..1f })
        assertTrue(out.max() > .9f)
    }

    @Test
    fun theSizeOfTheBlocksChangesNothing() {
        val song = sine(230.0)
        val busy =
            controls(
                gains = floatArrayOf(9f, 4f, -3f, -5f, -5f),
                rimHz = FloatArray(BandCount) { glassPitch(it, 0f) },
                rimGain = FloatArray(BandCount) { .05f },
                songAt = .3f,
            )
        val small = mixer(song, busy).pull(Rate * 2, block = 64)
        val large = mixer(song, busy).pull(Rate * 2, block = 1000)
        assertContentEquals(small, large)
    }

    @Test
    fun theSongLoopsWithoutASeam() = runTest {
        val song = renderSong()
        assertEquals(504_000, song.size)
        assertContentEquals(song, renderSong())
        // Nothing starts in the first millisecond, so what sounds there wrapped round from the end.
        assertTrue(rms(song.copyOfRange(0, 44)) > 1e-4)
        val near = song.copyOfRange(song.size - 200, song.size)
        assertTrue(abs(song.first() - song.last()) <= maxStep(near))
        assertTrue(song.all { it in -1f..1f })
    }

    @Test
    fun theEnvelopesFollowTheSongRoundItsLoop() {
        val out = FloatArray(BandCount)
        val again = FloatArray(BandCount)
        songEnvelopes(.05, out)
        songEnvelopes(.05 + 80.0 / 7, again)
        assertTrue(out[0] > 1f, "the kick and the bass: ${out[0]}")
        out.zip(again).forEach { (a, b) -> assertEquals(a, b, 1e-4f) }
    }
}
