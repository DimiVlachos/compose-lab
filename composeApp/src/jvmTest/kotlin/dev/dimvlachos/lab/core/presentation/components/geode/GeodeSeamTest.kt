package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.test.Test
import kotlin.test.assertTrue

private val Closed = geodePose(0f, PixelLayout)
private val Wideopen = geodePose(1f, PixelLayout)

private val Traced =
    GeodeTrace(
        from = -.7f,
        to = .4f,
        glow = 1f,
        finger = Closed.center + Offset(30f, 0f),
        print = 1f,
        printGlow = 1f,
    )

class GeodeSeamTest {
    init {
        registerComposeGraphics()
    }

    private val seam = GeodeSeam(GeodeSeamArt())

    private fun drawn(pixels: IntArray) = pixels.count { it.alpha() > 8 }

    private fun assertPremultiplied(pixels: IntArray) {
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = p.alpha()
            assertTrue(p.red() <= a && p.green() <= a && p.blue() <= a, "pixel $i: $a")
        }
    }

    @Test
    fun theSeamAndThePrintNeverPassTheirAlpha() {
        val pixels = rendered { with(seam) { drawTrace(Closed, Traced) } }

        assertTrue(drawn(pixels) > 500, "${drawn(pixels)} px of light")
        assertPremultiplied(pixels)
    }

    @Test
    fun thePrintSweepsInUnderTheThumb() {
        val part = rendered {
            with(seam) { drawTrace(Closed, Traced.copy(glow = 0f, print = .4f)) }
        }
        val whole = rendered { with(seam) { drawTrace(Closed, Traced.copy(glow = 0f)) } }

        assertTrue(drawn(part) > 0)
        assertTrue(drawn(part) < drawn(whole) * .7f, "${drawn(part)} of ${drawn(whole)}")
    }

    @Test
    fun nothingIsDrawnWithoutATrace() {
        val pixels = rendered { with(seam) { drawTrace(Closed, GeodeTrace()) } }

        assertTrue(drawn(pixels) == 0)
    }

    @Test
    fun noThumbLeavesNoPrint() {
        val pixels = rendered {
            with(seam) { drawTrace(Closed, GeodeTrace(print = 1f, printGlow = 1f)) }
        }

        assertTrue(drawn(pixels) == 0, "${drawn(pixels)} px of print")
    }

    @Test
    fun sparklesShowOnlyOnAnOpenLitStone() {
        val open = rendered { with(seam) { drawSparkles(Wideopen, GeodeLight.Rest, 1f, 0f) } }
        val dark = rendered { with(seam) { drawSparkles(Wideopen, GeodeLight.Rest, 0f, 0f) } }
        val shut = rendered { with(seam) { drawSparkles(Closed, GeodeLight.Rest, 1f, 0f) } }

        assertTrue(drawn(open) > 100, "${drawn(open)} px of glints")
        assertTrue(drawn(dark) == 0)
        assertTrue(drawn(shut) == 0)
        assertPremultiplied(open)
    }
}
