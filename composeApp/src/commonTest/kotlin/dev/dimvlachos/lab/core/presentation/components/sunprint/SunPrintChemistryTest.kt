package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

private const val Suns = 14

private fun weight(sunAt: Int, across: Float): Float {
    val s = (sunAt + .5f) / Suns
    val c = .27f + .46f * across
    return .12f + exp(-((s - c) / .25f) * ((s - c) / .25f))
}

// The prototype's sum over fourteen suns, up to where the sun is now.
private fun summed(sun: Float, across: Float, seen: (Int) -> Float): Float {
    var lit = 0f
    var all = 0f
    for (i in 0 until Suns) {
        val w = weight(i, across)
        all += w
        lit += w * (sun * Suns - i).coerceIn(0f, 1f) * seen(i)
    }
    return lit / all
}

class SunPrintChemistryTest {
    @Test
    fun theOpenLightFitsTheSumOfFourteenSuns() {
        var worst = 0f
        for (x in 0..20) {
            for (s in 0..280) {
                val across = x / 20f
                val sun = s / 280f
                worst = maxOf(worst, abs(openLight(across, sun) - summed(sun, across) { 1f }))
            }
        }
        assertTrue(worst <= .004f, "out by $worst")
    }

    // Each pixel of a bubble's edges, and what each of the fourteen suns sees through it.
    private fun edges(): List<FloatArray> {
        fun inside(v: Float) = (v / .5f + .5f).coerceIn(0f, 1f)
        fun box(x: Float, y: Float, w: Float, h: Float) =
            inside(x) * inside(w - x) * inside(y) * inside(h - y)
        return buildList {
            for (xi in -40..440 step 3) {
                for (yi in -30..220 step 3) {
                    add(
                        FloatArray(Suns) { i ->
                            val s = (i + .5f) / Suns
                            val x = xi * .25f + .1f + (s * 2f - 1f) * 5.2f
                            val y = yi * .25f + .07f - (3f - 1.6f * sin(s * PI.toFloat()))
                            val inner = box(x, y, 100f, 40f)
                            val rim = inner - box(x - 2.2f, y - 2.2f, 95.6f, 35.6f)
                            val film = maxOf(inner * 84f, rim * 120f) / 255f
                            (1f - film) * (1f - film) * sqrt(1f - film)
                        },
                    )
                }
            }
        }
    }

    @Test
    fun sixStopsFollowTheSumOfFourteen() {
        val pixels = edges()
        val weights = FloatArray(6)
        val errors = mutableListOf<Float>()
        for (across in listOf(0f, .25f, .5f, .75f, 1f)) {
            for (seen in pixels) {
                val stops =
                    FloatArray(6) { k ->
                        val sun = SunStops[k] / 14f
                        summed(sun, across) { seen[it] } / summed(sun, across) { 1f }
                    }
                for (s in 1..56) {
                    val sun = s / 56f
                    stopWeights(sun, weights)
                    var ratio = 0f
                    for (k in 0 until 6) ratio += weights[k] * stops[k]
                    val exact = exposureOf(summed(sun, across) { seen[it] })
                    errors += abs(exposureOf(openLight(across, sun) * ratio) - exact)
                }
            }
        }
        errors.sort()
        val usual = errors.sum() / errors.size
        val nearlyAll = errors[errors.size * 99 / 100]
        assertTrue(usual < .004f, "usually out by $usual")
        // A hard edge crosses a pixel in one of the fourteen steps, which no stop between two
        // others can follow: the last hundredth is bounded loosely.
        assertTrue(nearlyAll <= .022f, "all but a hundredth out by $nearlyAll")
        assertTrue(errors.last() < .12f, "worst ${errors.last()}")
    }

    @Test
    fun movingTheSunOnNeverLightensThePaper() {
        val weights = FloatArray(6)
        val pixels = edges().filterIndexed { i, _ -> i % 7 == 0 }
        for (seen in pixels) {
            val stops =
                FloatArray(6) { k ->
                    val sun = SunStops[k] / 14f
                    summed(sun, .5f) { seen[it] } / summed(sun, .5f) { 1f }
                }
            var last = 0f
            for (s in 0..200) {
                stopWeights(s / 200f, weights)
                var ratio = 0f
                for (k in 0 until 6) ratio += weights[k] * stops[k]
                val e = exposureOf(openLight(.5f, s / 200f) * ratio)
                assertTrue(e >= last - .004f, "at sun ${s / 200f}: $last to $e")
                last = e
            }
        }
    }
}
