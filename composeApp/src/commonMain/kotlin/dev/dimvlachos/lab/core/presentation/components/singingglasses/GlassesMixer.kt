package dev.dimvlachos.lab.core.presentation.components.singingglasses

import dev.dimvlachos.lab.core.platform.PcmBlockFrames
import dev.dimvlachos.lab.core.platform.PcmSource
import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

// Read by the audio thread, so its arrays are never changed once it is published.
internal class MixerControls(
    val gains: FloatArray,
    val rimHz: FloatArray,
    val rimGain: FloatArray,
    val songGain: Float,
    val songAt: Float,
)

// Direct form I: direct form II clicks when a low band's gain moves.
internal class Biquad {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    // WebAudio reads Q in decibels for its low and high passes, and as it is for the others.
    fun lowPass(hz: Double, qDb: Double) {
        val w = omega(hz)
        val alpha = sin(w) / (2 * 10.0.pow(qDb / 20))
        val c = cos(w)
        set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun highPass(hz: Double, qDb: Double) {
        val w = omega(hz)
        val alpha = sin(w) / (2 * 10.0.pow(qDb / 20))
        val c = cos(w)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun bandPass(hz: Double, q: Double) {
        val w = omega(hz)
        val alpha = sin(w) / (2 * q)
        set(alpha, 0.0, -alpha, 1 + alpha, -2 * cos(w), 1 - alpha)
    }

    fun peaking(cosine: Double, alpha: Double, gainDb: Double) {
        val a = 10.0.pow(gainDb / 40)
        set(1 + alpha * a, -2 * cosine, 1 - alpha * a, 1 + alpha / a, -2 * cosine, 1 - alpha / a)
    }

    private fun set(n0: Double, n1: Double, n2: Double, d0: Double, d1: Double, d2: Double) {
        b0 = n0 / d0
        b1 = n1 / d0
        b2 = n2 / d0
        a1 = d1 / d0
        a2 = d2 / d0
    }

    fun process(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }

    fun clear() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
    }

    companion object {
        fun omega(hz: Double): Double = 2 * PI * hz / SampleRate
    }
}

private const val BandQ = .95
private const val SongLevel = .5f
private const val RefreshEvery = 64
private const val SongFadeStep = 1f / (.06f * SampleRate)
private const val MaxApartSeconds = .25
private const val LimitKnee = .8f

private fun smoothing(samples: Int, seconds: Double): Double =
    1 - exp(-samples / (seconds * SampleRate))

private val GainSmoothing = smoothing(RefreshEvery, .015).toFloat()
private val RimGainSmoothing = smoothing(1, .03)
private val RimPitchSmoothing = smoothing(1, .02)

private class Rim {
    private var hz = 0.0
    private var gain = 0.0
    private var first = 0.0
    private var second = 0.0
    private var third = 0.0

    fun silence() {
        gain = 0.0
    }

    fun next(targetHz: Float, targetGain: Float): Double {
        if (gain == 0.0) {
            if (targetGain == 0f) return 0.0
            hz = targetHz.toDouble()
        }
        hz += (targetHz - hz) * RimPitchSmoothing
        gain += (targetGain - gain) * RimGainSmoothing
        if (targetGain == 0f && gain < 1e-5) {
            gain = 0.0
            return 0.0
        }
        val y = gain * (sin(2 * PI * first) + .5 * sin(2 * PI * second) + .09 * sin(2 * PI * third))
        first = (first + hz / SampleRate) % 1
        second = (second + hz * 1.0025 / SampleRate) % 1
        third = (third + hz * 2.32 / SampleRate) % 1
        return y
    }
}

// Only song and controls may be set from another thread than the one that renders.
internal class GlassesMixer : PcmSource {
    @Volatile var song: FloatArray? = null

    @Volatile
    var controls =
        MixerControls(
            FloatArray(BandCount),
            FloatArray(BandCount),
            FloatArray(BandCount),
            songGain = 0f,
            songAt = 0f,
        )

    private val cosines = DoubleArray(BandCount) { cos(Biquad.omega(BandHz[it].toDouble())) }
    private val alphas =
        DoubleArray(BandCount) { sin(Biquad.omega(BandHz[it].toDouble())) / (2 * BandQ) }
    private val filters = Array(BandCount) { Biquad() }
    private val gains = FloatArray(BandCount)
    private val rims = Array(BandCount) { Rim() }
    private var untilRefresh = 0
    private var heard: MixerControls? = null
    private var loaded: FloatArray? = null
    private var fade = 0f
    private var returning = false
    private var mostApart = MaxApartSeconds * SampleRate

    var position = 0
        private set

    override fun opened(leadFrames: Int) {
        // The buffer lets the sound run that far ahead of the picture with nothing stalled.
        mostApart = max(MaxApartSeconds * SampleRate, 2.0 * leadFrames + PcmBlockFrames)
        fade = 0f
        returning = false
        for (i in 0 until BandCount) rims[i].silence()
    }

    override fun render(out: FloatArray, frames: Int) {
        val now = controls
        val loop = song
        if (loop !== loaded) {
            loaded = loop
            fade = 0f
            returning = false
        }
        if (now !== heard) {
            heard = now
            // A stalled frame leaves the picture behind the sound.
            if (loop != null && fade > 0f && now.songGain > 0f && farFrom(now.songAt, loop.size)) {
                returning = true
            }
        }
        for (n in 0 until frames) {
            if (untilRefresh == 0) {
                refresh(now)
                untilRefresh = RefreshEvery
            }
            untilRefresh--
            var mix = if (loop == null) 0.0 else songSample(now, loop)
            for (i in 0 until BandCount) mix += rims[i].next(now.rimHz[i], now.rimGain[i])
            out[n] = limit(mix.toFloat())
        }
    }

    private fun refresh(now: MixerControls) {
        for (i in 0 until BandCount) {
            val target = now.gains[i]
            gains[i] += (target - gains[i]) * GainSmoothing
            if (abs(target - gains[i]) < 1e-4f) gains[i] = target
            filters[i].peaking(cosines[i], alphas[i], gains[i].toDouble())
        }
    }

    private fun sampleAt(seconds: Float, length: Int): Int =
        (seconds.toDouble() * SampleRate).roundToInt().mod(length)

    private fun farFrom(seconds: Float, length: Int): Boolean {
        val apart = abs(position - sampleAt(seconds, length))
        return min(apart, length - apart) > mostApart
    }

    private fun songSample(now: MixerControls, loop: FloatArray): Double {
        if (returning && fade == 0f) returning = false
        val target = if (returning) 0f else now.songGain
        if (fade == 0f) {
            if (target <= 0f) return 0.0
            position = sampleAt(now.songAt, loop.size)
            for (i in 0 until BandCount) filters[i].clear()
        }
        fade =
            if (fade < target) min(target, fade + SongFadeStep)
            else max(target, fade - SongFadeStep)
        var x = (loop[position] * SongLevel).toDouble()
        position = if (position + 1 == loop.size) 0 else position + 1
        for (i in 0 until BandCount) x = filters[i].process(x)
        // Faded after the filters, so that a stopped song leaves no ringing behind.
        return x * fade
    }

    private fun limit(x: Float): Float {
        val size = abs(x)
        if (size <= LimitKnee) return x
        val room = 1 - LimitKnee
        return sign(x) * (LimitKnee + room * tanh((size - LimitKnee) / room))
    }
}
