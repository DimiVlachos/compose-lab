package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

internal const val Songs = 3

private const val CoverChambers = PufferChamberId.Label - PufferChamberId.Sky
private const val WaveSeconds = 1.15f
private const val DyeRate = 7f
private const val Flat = .13f
private const val Full = 1.10f

internal class PufferAir(volume: Float) {
    val pressure = FloatArray(PufferChamberId.Count) { restingAt(it, volume) }
    private val speed = FloatArray(PufferChamberId.Count)
    private val dye = FloatArray(CoverChambers * Songs).also { fill(it, 0) }
    private var breath = 0f
    private var beat = 0f
    // From 0 to 1 across the stage, or -1 when there is none.
    private var wave = -1f
    private var waveWay = 1
    private var waveSoft = 1f

    fun startWave(way: Int, soft: Float) {
        wave = 0f
        waveWay = way
        waveSoft = soft
    }

    fun showSong(song: Int) = fill(dye, song)

    fun share(chamber: Int, song: Int): Float = dye[(chamber - PufferChamberId.Sky) * Songs + song]

    fun advance(
        h: Float,
        pattern: PufferPattern,
        fingers: PufferFingers,
        volume: Float,
        song: Int,
        playing: Boolean,
        reducedMotion: Boolean,
    ): Boolean {
        val to = if (playing) 1f else 0f
        breath += (to - breath) * (1 - exp(-h * 3))
        if (abs(breath - to) < .002f) breath = to
        beat += h * breath
        if (wave >= 0f) {
            wave += h / WaveSeconds
            if (wave >= 1f) wave = -1f
        }
        var moving = playing || breath != to || wave >= 0f
        val width = pattern.width
        val centres = pattern.centres
        val dyed = 1 - exp(-h * DyeRate)
        for (j in 0 until PufferChamberId.Count) {
            val volumeChamber = j >= PufferChamberId.Volume && j < PufferChamberId.VolumeUp
            val cx = centres[j * 2]
            val cy = centres[j * 2 + 1]
            var target = restingAt(j, volume)
            val own = if (volumeChamber) target else 1f
            var held = false
            for (i in 0 until FingerSlots) {
                if (!fingers.down[i]) continue
                val force = fingers.press[i] * fingers.strength[i]
                if (fingers.chamber[i] == j) {
                    target -= (if (volumeChamber) .1f else .2f) * force
                    held = true
                } else {
                    val dx = fingers.x[i] - cx
                    val dy = fingers.y[i] - cy
                    val near = exp(-(dx * dx + dy * dy) / 17000f)
                    target += (if (volumeChamber) .10f else .24f) * force * near * own
                }
            }
            if (!reducedMotion) {
                val swell = (.5f + .5f * sin(beat * 8.7f - cy * .006f)).pow(3)
                val part = if (j < PufferChamberId.Label || j == PufferChamberId.Play) 1f else .5f
                target +=
                    breath * (.020f * sin(beat * 1.75f + cy * .012f) + .028f * swell * part) * own
            }
            var dyeing = true
            if (wave >= 0f) {
                val e = easeInOut(wave)
                val front =
                    (if (waveWay > 0) lerp(-.35f, 1.35f, e) else lerp(1.35f, -.35f, e)) * width
                val d = (front - cx) / (width * .16f)
                target -= .42f * exp(-d * d) * waveSoft * own
                dyeing = waveSoft < 1f || (front - cx) * waveWay > -width * .05f
            }
            if (dyeing && j >= PufferChamberId.Sky && j < PufferChamberId.Label) {
                if (dyeTowards(j - PufferChamberId.Sky, song, dyed)) moving = true
            }
            if (reducedMotion) {
                if (pressure[j] != target) moving = true
                pressure[j] = target
                speed[j] = 0f
                continue
            }
            val w = if (held || volumeChamber || wave >= 0f) 15f else 6.5f
            val damping = if (volumeChamber) .72f else .9f
            speed[j] += (w * w * (target - pressure[j]) - 2 * damping * w * speed[j]) * h
            pressure[j] += speed[j] * h
            if (abs(speed[j]) > .002f || abs(target - pressure[j]) > .002f) moving = true
        }
        return moving
    }

    // The three shares move by the same part of the way, so they always add up to one.
    private fun dyeTowards(cover: Int, song: Int, part: Float): Boolean {
        var far = 0f
        for (s in 0 until Songs) {
            val at = cover * Songs + s
            val goal = if (s == song) 1f else 0f
            dye[at] += (goal - dye[at]) * part
            far = maxOf(far, abs(goal - dye[at]))
        }
        if (far >= .003f) return true
        for (s in 0 until Songs) dye[cover * Songs + s] = if (s == song) 1f else 0f
        return false
    }

    private fun fill(into: FloatArray, song: Int) {
        for (i in into.indices) into[i] = if (i % Songs == song) 1f else 0f
    }

    private fun restingAt(chamber: Int, volume: Float): Float =
        when (chamber) {
            in PufferChamberId.Volume until PufferChamberId.VolumeUp -> {
                val filled =
                    (volume * VolumeChambers - (chamber - PufferChamberId.Volume)).coerceIn(0f, 1f)
                lerp(Flat, Full, filled * filled * (3 - 2 * filled))
            }
            PufferChamberId.Yoke -> .8f
            PufferChamberId.Label -> .85f
            else -> 1f
        }
}

internal fun easeInOut(t: Float): Float =
    if (t < .5f) 4 * t * t * t
    else {
        val back = -2 * t + 2
        1 - back * back * back / 2
    }
