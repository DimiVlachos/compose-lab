package dev.dimvlachos.lab.core.presentation.components.movingstripes

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.movingstripesdemo.BiscuitClip
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

class StripeWeaveTest {
    init {
        registerComposeGraphics()
    }

    private val grid = StripeGrid(widthPx = 1439, stageHeightPx = 2881, density = 3.5f)
    private val w = grid.cw
    private val h = grid.ph
    private val n = grid.moments

    private val travel = grid.momentPx / grid.q

    private val weave = runBlocking { buildStripeWeave(BiscuitClip, grid, dark = false) }
    private val print = weave.print.pixels()

    private val moments: List<IntArray> = buildList {
        drawStripeMoments(BiscuitClip, grid) { _, pixels -> add(pixels.copyOf()) }
    }
    private val lit = moments.map { frame -> IntArray(frame.size) { stripeLit(frame[it]) } }

    private fun ImageBitmap.pixels() =
        IntArray(width * height).also { readPixels(it, width = width, height = height) }

    private fun clear(x: Int, y: Int, sheet: Int) =
        print[y * weave.print.width + (x - sheet).mod(travel * n)] ushr 24 == 0

    private fun covered(sheet: Int): IntArray {
        val c = Canvas2D.create(w, h)
        c.drawImage(weave.lit, 0f, 0f)
        c.drawImage(weave.print, (sheet.mod(travel * n) - travel * n).toFloat(), 0f)
        return c.bitmap.pixels()
    }

    @Test
    fun theWeaveIsTheSizeOfItsGrid() {
        assertEquals(480, w)
        assertEquals(307, h)
        assertEquals(w to h, weave.rest.width to weave.rest.height)
        assertEquals(w to h, weave.lit.width to weave.lit.height)
        assertEquals(w + n * travel to h, weave.print.width to weave.print.height)
        assertEquals(35 to 333, weave.tape.width to weave.tape.height)
    }

    @Test
    fun theLitPictureIsExposedBrighterAndTheStillOneDimmer() {
        val grey = 0xFF808080.toInt()
        assertEquals(0xFFBEBEBE.toInt(), stripeLit(grey))
        assertEquals(0xFF7A7A7A.toInt(), stripeRest(grey, dark = false))
        assertEquals(0xFF6E6E6E.toInt(), stripeRest(grey, dark = true))
    }

    @Test
    fun uncoveredPixelsAreTheWovenMoments() {
        val rest = weave.rest.pixels()
        val woven =
            IntArray(w * h) { stripeRest(moments[grid.momentAt(it % w, it / w)][it], dark = false) }
        assertContentEquals(woven, rest)
    }

    @Test
    fun thePrintIsClearOverOneStripInFourAndDarkElsewhere() {
        for (y in 0 until h) for (x in 0 until weave.print.width) {
            val p = print[y * weave.print.width + x]
            if (grid.strip(x, y) == 0) {
                assertEquals(0, p ushr 24)
            } else {
                assertEquals(0xCC, p ushr 24)
                assertTrue(abs((p shr 16 and 255) - 0x07) <= 1, "red at $x,$y")
                assertTrue(abs((p shr 8 and 255) - 0x09) <= 1, "green at $x,$y")
                assertTrue(abs((p and 255) - 0x0C) <= 1, "blue at $x,$y")
            }
        }
    }

    @Test
    fun atEachWholeMomentOnlyTheNextMomentShows() {
        for (k in 0 until 2 * n) {
            val sheet = -k * travel
            val drawn = covered(sheet)
            var seen = 0
            for (y in 0 until h) for (x in 0 until w) {
                if (!clear(x, y, sheet)) continue
                seen++
                assertEquals(k % n, grid.momentAt(x, y), "at moment $k, $x,$y")
                assertEquals(lit[k % n][y * w + x], drawn[y * w + x], "at moment $k, $x,$y")
            }
            assertEquals((w * h).toFloat() / n, seen.toFloat(), w * h * .01f)
        }
    }

    @Test
    fun halfWayTwoNeighbouringMomentsShareTheSlits() {
        for (k in 0 until n) {
            val sheet = -k * travel - travel / 2
            val shares = IntArray(n)
            for (y in 0 until h) for (x in 0 until w) {
                if (clear(x, y, sheet)) shares[grid.momentAt(x, y)]++
            }
            val showing = shares.indices.filter { shares[it] > 0 }
            assertEquals(setOf(k, (k + 1) % n), showing.toSet())
            assertEquals(shares[k].toFloat(), shares[(k + 1) % n].toFloat(), w * h * .02f)
        }
    }

    @Test
    fun aCancelledWeaveStopsBeforeTheNextMoment() = runTest {
        var drawn = 0
        var finished = false
        launch {
            val job = coroutineContext.job
            val clip =
                object : MovingStripesClip {
                    override fun backdrop(g: Canvas2D, w: Float, h: Float) {}

                    override fun moment(g: Canvas2D, w: Float, h: Float, phase: Float) {
                        drawn++
                        job.cancel()
                    }
                }
            buildStripeWeave(clip, grid, dark = false)
            finished = true
        }
            .join()
        assertEquals(1, drawn)
        assertFalse(finished)
    }

    // What an eye sees: the drawn picture averaged over one strip period in linear light.
    @Test
    fun toTheEyeItIsThatMomentTooAndBrightEnough() {
        val soft = lit.map { eye(it) }
        val size = soft[0].size
        val mean = FloatArray(size) { i -> soft.sumOf { it[i].toDouble() }.toFloat() / n }
        val moving = (0 until size).filter { i -> soft.maxOf { abs(it[i] - mean[i]) } > .08f }
        assertTrue(moving.size > 1000, "${moving.size} moving pixels")
        var light = 0.0
        val shown = mutableListOf<String>()
        for (k in 0 until n) {
            val seen = eye(covered(-k * travel))
            light += seen.sumOf { it.toDouble() } / size / n
            val scale = moving.sumOf { seen[it].toDouble() } / moving.sumOf { mean[it].toDouble() }
            val correlation = soft.map { moment ->
                var ab = 0.0
                var aa = 0.0
                var bb = 0.0
                for (i in moving) {
                    val a = seen[i] - scale * mean[i]
                    val b = (moment[i] - mean[i]).toDouble()
                    ab += a * b
                    aa += a * a
                    bb += b * b
                }
                ab / sqrt(aa * bb)
            }
            val next = correlation.filterIndexed { i, _ -> i != k }.max()
            shown += "$k: ${correlation[k]} / $next"
            assertTrue(correlation[k] > .7, "$shown")
            assertTrue(correlation[k] - next > .35, "$shown")
        }
        val encoded = if (light <= .0031308) light * 12.92 else 1.055 * light.pow(1 / 2.4) - .055
        assertTrue(encoded >= .47, "brightness $encoded")
    }

    @Test
    fun thePictureItselfNeverChanges() {
        val before = weave.rest.pixels()
        covered(-travel * 3 - 7)
        assertContentEquals(before, weave.rest.pixels())
    }

    private fun eye(pixels: IntArray): FloatArray {
        val period = n * grid.slit
        val linear =
            FloatArray(256) {
                val v = it / 255f
                if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f)
            }

        fun light(x: Int, y: Int): Float {
            val p = pixels[y * w + x]
            return .2126f * linear[p shr 16 and 255] +
                .7152f * linear[p shr 8 and 255] +
                .0722f * linear[p and 255]
        }

        val out = FloatArray(w * max(0, h - period))
        for (x in 0 until w) {
            var sum = 0f
            for (y in 0 until h) {
                sum += light(x, y)
                if (y >= period) sum -= light(x, y - period)
                if (y >= period - 1 && y - period + 1 < h - period) {
                    out[(y - period + 1) * w + x] = sum / period
                }
            }
        }
        return out
    }
}
