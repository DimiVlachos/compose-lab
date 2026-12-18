package dev.dimvlachos.lab.core.presentation.components.treering

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TreeRingGeometryTest {
    // The prototype's two years of message counts, one a month.
    private val counts =
        intArrayOf(
            24,
            18,
            46,
            63,
            120,
            186,
            142,
            88,
            52,
            97,
            70,
            131,
            40,
            22,
            75,
            58,
            104,
            205,
            160,
            66,
            49,
            112,
            83,
            31,
        )

    // The prototype at 360 × 744: R 152 round a centre under the bar.
    private val slice = SliceGeometry.of(cx = 180f, cy = 270f, r = 152f, counts = counts)

    @Test
    fun theRingsGrowOutwardAndFillTheWood() {
        val e = slice.edges
        assertEquals(counts.size + 1, e.size)
        for (m in counts.indices) assertTrue(e[m + 1] > e[m], "ring $m")
        assertEquals(slice.r * .03f, e[0], .001f)
        assertEquals(slice.wood, e[counts.size], .01f)
    }

    @Test
    fun busyMonthsGrowWideRingsAndQuietOnesNarrow() {
        for (a in counts.indices) for (b in counts.indices) {
            if (counts[a] > counts[b]) {
                assertTrue(slice.ringThick(a) > slice.ringThick(b), "$a against $b")
            }
        }
        assertTrue(slice.ringThick(5) > slice.ringThick(1) * 2.5f)
        assertTrue(slice.ringThick(17) > slice.ringThick(13) * 2.5f)
    }

    @Test
    fun hitMonthFindsTheRingUnderAPointAndNothingOutside() {
        for (m in counts.indices) {
            for (th in listOf(-2.6f, -.4f, 1.1f, 2.9f)) {
                val p = slice.ringPoint(m, th)
                assertEquals(m, slice.hitMonth(p.x, p.y), "month $m at $th")
            }
        }
        assertEquals(-1, slice.hitMonth(24f, 270f + 152f + 60f))
        assertEquals(-1, slice.hitMonth(180f, 270f - 152f - 30f))
        assertEquals(counts.size - 1, slice.hitMonth(180f, 270f - 152f * .95f))
    }

    @Test
    fun atRestABubblesCentrelineIsItsStraightChatLine() {
        val c = curlPath(x = 40f, y = 410f, w = 220f, h = 54f, month = 9, slice, 66f, 600f)
        val pts = centreline(c, slice, 0f)
        val l0 = 40f + 18f
        val l1 = 40f + 220f - 18f
        pts.forEachIndexed { k, p ->
            val s = k.toFloat() / (pts.size - 1)
            assertEquals(l0 + (l1 - l0) * s, p.x, .5f, "x at $k")
            assertEquals(410f + 27f, p.y, .5f, "y at $k")
        }
    }

    @Test
    fun curledABubbleLiesOnItsMonthsRing() {
        val c = curlPath(x = 120f, y = 180f, w = 200f, h = 36f, month = 17, slice, 66f, 600f)
        val pts = centreline(c, slice, 1f)
        pts.forEachIndexed { k, p ->
            val s = k.toFloat() / (pts.size - 1)
            val t2 = c.a0 + s * c.span
            val r2 = slice.ringMid(17) * warp(t2)
            assertEquals(slice.cx + cos(t2) * r2, p.x, .5f, "x at $k")
            assertEquals(slice.cy + sin(t2) * r2, p.y, .5f, "y at $k")
        }
    }

    @Test
    fun lettersCurlInTheirReadingOrder() {
        val c = curlPath(x = 30f, y = 330f, w = 240f, h = 36f, month = 5, slice, 66f, 600f)
        val xs = (0..20).map { 30f + 20f + it * 9.5f }
        for (e in listOf(0f, .3f, .6f, 1f)) {
            val places = xs.map { glyphPlace(c, slice, e, it, 0f, 1f) }
            // Along the arc the letters keep moving the way the bubble turns, never back.
            val along = places.map { (atan2(it.y - slice.cy, it.x - slice.cx) - c.a0) * c.dir }
            val unwrapped = along.map {
                ((it % (2 * PI).toFloat()) + 2 * PI.toFloat()) % (2 * PI).toFloat()
            }
            val straight = places.map { it.x }
            if (e == 0f) {
                for (i in 1 until straight.size) assertTrue(
                    straight[i] > straight[i - 1],
                    "x $i at 0",
                )
            } else if (e == 1f) {
                for (i in 1 until unwrapped.size) {
                    assertTrue(unwrapped[i] > unwrapped[i - 1], "arc $i at 1")
                }
            }
            for (i in 1 until places.size) {
                val step = hypot(places[i].x - places[i - 1].x, places[i].y - places[i - 1].y)
                assertTrue(step > 0f && step < 30f, "step $i at $e: $step")
            }
        }
    }

    @Test
    fun theSettleStartsAtTheFingersSpeed() {
        val v = settleVelocity(from = .47f, to = 1f, v0 = .9f, duration = .9f)
        assertEquals(.9f, v, .0001f)
        val dt = .0005f
        val p1 = hermite(.47f, 1f, v, .9f, dt / .9f)
        assertEquals(.9f, (p1 - .47f) / dt, .01f)
    }

    @Test
    fun theSettleNeverOvershootsNorRunsPastTheEnds() {
        for (from in listOf(.05f, .3f, .5f, .7f, .95f)) {
            for (to in listOf(0f, 1f)) {
                for (v0 in listOf(-40f, -6f, -1f, -.2f, 0f, .2f, 1f, 6f, 40f)) {
                    val t = .3f + abs(to - from) * 1.69f
                    val v = settleVelocity(from, to, v0, t)
                    val lo = if (v * (to - from) >= 0f) minOf(from, to) else 0f
                    val hi = if (v * (to - from) >= 0f) maxOf(from, to) else 1f
                    for (i in 0..200) {
                        val p = hermite(from, to, v, t, i / 200f)
                        assertTrue(p >= lo - 1e-4f && p <= hi + 1e-4f, "$from→$to at $v0: $p")
                    }
                    assertEquals(to, hermite(from, to, v, t, 1f), 1e-5f)
                }
            }
        }
    }
}
