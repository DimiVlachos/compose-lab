@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.bedsheet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal object BedsheetBillow {
    const val Tilt = .52f
    const val Distance = 2000f
    const val Height = 1f
    const val Leak = .5f
}

// Inline, though small: these run for every corner of the cloth in every frame, and Android now and
// then leaves one of them uncompiled for as long as the app runs, which makes each frame miss.
internal inline fun seenScale(rise: Float): Float =
    BedsheetBillow.Distance / (BedsheetBillow.Distance - rise)

internal inline fun seenX(x: Float, rise: Float, middle: Float): Float =
    middle + (x - middle) * seenScale(rise)

internal inline fun seenY(y: Float, rise: Float, middle: Float): Float =
    middle + (y - rise * BedsheetBillow.Tilt - middle) * seenScale(rise)

internal fun underY(seen: Float, rise: Float, middle: Float): Float =
    middle + (seen - middle) / seenScale(rise) + rise * BedsheetBillow.Tilt

internal inline fun smooth(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private const val Spacing = 14.3f
private const val Gravity = 980f
private const val Passes = 2
private const val Reach = 1.25f
private const val BellSteps = 256

private val Bell =
    FloatArray(BellSteps + 1) {
        val along = (it.toFloat() / BellSteps).pow(.72f)
        max(0f, sin(PI.toFloat() * along)).pow(.85f)
    }

private inline fun bell(q: Float): Float {
    val at = (q / Reach).coerceIn(0f, 1f) * BellSteps
    val i = min(at.toInt(), BellSteps - 1)
    return Bell[i] + (Bell[i + 1] - Bell[i]) * (at - i)
}

internal class BedsheetCloth(val place: SheetPlace) {
    val columns = (place.sheetWidth / Spacing).roundToInt() + 1
    val rows = (place.length / Spacing).roundToInt() + 1
    val count = columns * rows

    val x = FloatArray(count)
    val y = FloatArray(count)
    val z = FloatArray(count)

    var version = 0
        private set

    // Where the threads have got to, and where they were a step before: a frame that falls
    // between two steps is seen between the two, or the cloth would stutter.
    private val atX = FloatArray(count)
    private val atY = FloatArray(count)
    private val atZ = FloatArray(count)
    private val wasX = FloatArray(count)
    private val wasY = FloatArray(count)
    private val wasZ = FloatArray(count)
    private val px = FloatArray(count)
    private val py = FloatArray(count)
    private val pz = FloatArray(count)

    val restX = FloatArray(count)
    val restY = FloatArray(count)
    val fold = FloatArray(count)

    private val lag = FloatArray(rows)
    private val sides =
        FloatArray(columns) { 1f - .93f * abs(it.toFloat() / (columns - 1) * 2f - 1f).pow(2.1f) }
    private val from: IntArray
    private val to: IntArray
    private val length: FloatArray
    private val stiffness: FloatArray

    init {
        val across = place.sheetWidth / (columns - 1)
        val down = place.length / (rows - 1)
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                val i = r * columns + c
                val u = c * across
                val v = r * down
                restX[i] = place.left + u
                restY[i] = v
                val wave = sin(u * .021f + v * .013f) * sin(v * .024f - u * .008f + 1.7f)
                fold[i] = max(0f, 1.5f + 2.2f * wave) * smooth(0f, 40f, v)
            }
        }
        val a = ArrayList<Int>()
        val b = ArrayList<Int>()
        val k = ArrayList<Float>()
        fun thread(i: Int, j: Int, strength: Float) {
            a += i
            b += j
            k += strength
        }
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                val i = r * columns + c
                if (c < columns - 1) thread(i, i + 1, .9f)
                if (r < rows - 1) thread(i, i + columns, .9f)
                if (c < columns - 1 && r < rows - 1) {
                    thread(i, i + columns + 1, .35f)
                    thread(i + 1, i + columns, .35f)
                }
                if (c < columns - 2) thread(i, i + 2, .1f)
                if (r < rows - 2) thread(i, i + 2 * columns, .1f)
            }
        }
        from = a.toIntArray()
        to = b.toIntArray()
        stiffness = k.toFloatArray()
        length =
            FloatArray(from.size) {
                val i = from[it]
                val j = to[it]
                hypot(hypot(restX[i] - restX[j], restY[i] - restY[j]), fold[i] - fold[j])
            }
    }

    fun lay(hemY: Float) {
        lag.fill(hemY)
        for (i in 0 until count) {
            atX[i] = restX[i]
            atY[i] = hemY + restY[i]
            atZ[i] = fold[i]
        }
        atX.copyInto(px)
        atY.copyInto(py)
        atZ.copyInto(pz)
        keep()
        show(1f)
    }

    fun keep() {
        atX.copyInto(wasX)
        atY.copyInto(wasY)
        atZ.copyInto(wasZ)
    }

    fun show(along: Float) {
        for (i in 0 until count) {
            x[i] = wasX[i] + (atX[i] - wasX[i]) * along
            y[i] = wasY[i] + (atY[i] - wasY[i]) * along
            z[i] = wasZ[i] + (atZ[i] - wasZ[i]) * along
        }
        version++
    }

    fun farthest(hemY: Float): Float {
        var most = 0f
        for (i in 0 until count) {
            most = max(most, abs(atZ[i] - fold[i]))
            most = max(most, abs(atX[i] - restX[i]))
            most = max(most, abs(atY[i] - hemY - restY[i]))
        }
        return most
    }

    fun step(
        h: Float,
        hemY: Float,
        hemV: Float,
        hemZ: Float,
        air: Float,
        fingerX: Float,
        time: Float,
    ) {
        follow(h, hemY)
        fall(h, hemY, hemV, air, time)
        hold(hemY, hemV, hemZ, air, fingerX)
        repeat(Passes) { pull() }
        land()
    }

    private fun follow(h: Float, hemY: Float) {
        val down = place.length / (rows - 1)
        var above = hemY
        for (r in 0 until rows) {
            val old = lag[r]
            var now = old + (hemY - old) * (1f - exp(-h / (.004f + .034f * r / rows)))
            now = if (r == 0) hemY else now.coerceIn(above - .3f * down, above + .05f * down)
            lag[r] = now
            above = now
            val moved = now - old
            for (i in r * columns until (r + 1) * columns) {
                atY[i] += moved
                py[i] += moved
            }
        }
    }

    private fun fall(h: Float, hemY: Float, hemV: Float, air: Float, time: Float) {
        val visible = max(120f, place.height - hemY + 20f)
        // No higher than the stage is narrow or short, or a wide one would throw it out of sight.
        val lift = min(place.width, place.height) * BedsheetBillow.Height
        val h2 = h * h
        val dragZ = exp(-h * (2.6f + 5f * (1f - min(1f, air * 3f))))
        val drag = exp(-h * 5f)
        val hold = 1f - exp(-h * if (air > .02f) 2.5f else 13f)
        val flung = if (hemV > 200f) min(1f, hemV / 1600f) * 2600f else 0f
        for (r in 1 until rows) {
            for (c in 0 until columns) {
                val i = r * columns + c
                val v = restY[i]
                val q = v / visible
                val u = c.toFloat() / (columns - 1) * 2f - 1f
                val fromX = atX[i]
                val fromY = atY[i]
                val fromZ = atZ[i]
                val vx = (fromX - px[i]) * drag
                val vy = (fromY - py[i]) * drag
                val vz = (fromZ - pz[i]) * dragZ
                var az = -Gravity
                if (air > .002f && q < Reach) {
                    val ripple =
                        1f +
                            .12f * sin(u * 3.1f + time * 6f + q * 4f) +
                            .1f * sin(q * 11f - time * 12f + u * 2f) +
                            .17f * (1f - q * .6f) * sin(u * (8.5f - 3f * q) + 1f + time * 1.5f)
                    val wanted = air * lift * bell(q) * sides[c] * ripple
                    if (wanted > fromZ) az += Gravity + (wanted - fromZ) * 190f
                    else az *= 1f - .55f * air
                }
                if (flung > 0f) {
                    az += flung * max(0f, sin(v * .085f + u * 1.3f)) * smooth(0f, 60f, v)
                }
                px[i] = fromX
                py[i] = fromY
                pz[i] = fromZ
                atX[i] = fromX + vx + (restX[i] - fromX) * hold
                atY[i] = fromY + vy + (lag[r] + v - fromY) * hold
                atZ[i] = fromZ + vz + az * h2
            }
        }
    }

    private fun hold(hemY: Float, hemV: Float, hemZ: Float, air: Float, fingerX: Float) {
        val middle = place.width / 2
        val gather = 1f - .09f * min(1f, air)
        val sag = (-hemV * .012f).coerceIn(-16f, 20f)
        for (c in 0 until columns) {
            val away = abs(restX[c] - fingerX) / place.width
            atX[c] = middle + (restX[c] - middle) * gather
            atY[c] = hemY + sag * smooth(.12f, .8f, away)
            atZ[c] = max(0f, hemZ * (1f - .45f * smooth(.1f, .8f, away)))
            px[c] = atX[c]
            py[c] = atY[c]
            pz[c] = atZ[c]
        }
    }

    private fun pull() {
        for (k in from.indices) {
            val i = from[k]
            val j = to[k]
            val held = i < columns
            val heldToo = j < columns
            if (held && heldToo) continue
            val a = atX[j] - atX[i]
            val b = atY[j] - atY[i]
            val c = atZ[j] - atZ[i]
            val d = max(sqrt(a * a + b * b + c * c), 1e-4f)
            val share = if (held || heldToo) 1f else 2f
            val f = (d - length[k]) / d * stiffness[k] / share
            if (!held) {
                atX[i] += a * f
                atY[i] += b * f
                atZ[i] += c * f
            }
            if (!heldToo) {
                atX[j] -= a * f
                atY[j] -= b * f
                atZ[j] -= c * f
            }
        }
    }

    private fun land() {
        for (i in columns until count) {
            if (atZ[i] >= fold[i]) continue
            atZ[i] = fold[i]
            pz[i] = fold[i]
            px[i] += (atX[i] - px[i]) * .5f
            py[i] += (atY[i] - py[i]) * .5f
        }
    }
}
