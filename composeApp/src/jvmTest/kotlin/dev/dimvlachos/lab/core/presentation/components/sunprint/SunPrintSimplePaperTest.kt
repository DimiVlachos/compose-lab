package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue

class SunPrintSimplePaperTest {
    private val width = 200f
    private val height = 240f
    private val noise by lazy { bakeNoise() }
    private val maps by lazy { bakeMaps(width, height, testBlocks(), noise) }
    private val sheet by lazy { bakeSimpleSheet(width, height, noise) }
    private val patches by lazy { bakeSimplePatches(maps) }
    private val painter by lazy { SunPrintSimplePainter(noise) }
    private val margin = PaperMargin.toInt()
    private val wide = width.toInt() + 2 * margin

    init {
        registerComposeGraphics()
    }

    private fun look(sun: Float, front: Float = -62f, dry: Float = 0f) =
        PaperLook(width, height).also {
            it.sun = sun
            it.front = front
            it.dry = dry
            it.time = 1.3f
        }

    private fun rendered(look: PaperLook, print: ImageBitmap? = null): ImageBitmap =
        draw(wide, height.toInt() + 2 * margin) {
            drawContext.transform.translate(PaperMargin, PaperMargin)
            with(painter) { paper(look, sheet, patches, print) }
        }

    private fun referenced(look: PaperLook): IntArray =
        referencePixels(wide, height.toInt() + 2 * margin) { x, y, out ->
            paperAt(x - PaperMargin, y - PaperMargin, look, maps, noise, out)
        }

    private fun average(a: IntArray, b: IntArray): Float {
        var sum = 0L
        for (i in a.indices) {
            for (shift in listOf(0, 8, 16)) {
                sum += abs((a[i] shr shift and 255) - (b[i] shr shift and 255))
            }
        }
        return sum / 3f / a.size
    }

    private fun IntArray.at(x: Float, y: Float): Int =
        this[(y.roundToInt() + margin) * wide + x.roundToInt() + margin]

    @Test
    fun theDryPaperIsCloseToTheReference() {
        for (sun in listOf(0f, .3f, .62f, 1f)) {
            val look = look(sun)
            val image = rendered(look)
            image.save("simple-dry-${(sun * 100).toInt()}")
            val off = average(image.pixels(), referenced(look))
            assertTrue(off <= 4f, "at sun $sun: $off of 255 on average")
        }
    }

    @Test
    fun theFinishedPrintIsCloseToTheReference() {
        for (card in listOf(0f, 1f)) {
            val look = look(.8f, front = frontAt(1f, height), dry = 1f).also { it.card = card }
            val image = rendered(look, bakeSimplePrint(look, maps, noise))
            image.save("simple-print-${card.toInt()}")
            val off = average(image.pixels(), referenced(look))
            assertTrue(off <= 3f, "card $card: $off of 255 on average")
        }
    }

    @Test
    fun nothingOfThePrintShowsAheadOfTheFrontAndNothingOfThePaperFarBehind() {
        val dry = rendered(look(.8f)).pixels()
        val done = look(.8f, front = frontAt(1f, height), dry = 1f)
        val print = bakeSimplePrint(done, maps, noise)
        val finished = rendered(done, print).pixels()
        val look = look(.8f, front = 120f)
        val image = rendered(look, print)
        image.save("simple-rinse")
        val wet = image.pixels()

        // The wash's own noise reaches a little ahead of the water, in the reference too.
        fun ahead(before: IntArray, after: IntArray): Int {
            var worst = 0
            for (x in 0 until width.toInt()) {
                val edge = look.front + wobble(noise, x + .5f, look.time)
                for (y in 0 until height.toInt()) {
                    if (y > edge + 16f) {
                        worst =
                            maxOf(
                                worst,
                                furthest(intArrayOf(before.at(x, y)), intArrayOf(after.at(x, y))),
                            )
                    }
                }
            }
            return worst
        }
        val shown = ahead(dry, wet)
        val allowed = ahead(referenced(look(.8f)), referenced(look)) + 2
        assertTrue(shown <= allowed, "ahead of the front the paper changed by $shown, not $allowed")

        val rinsed = look(.8f, front = frontAt(1f, height))
        assertTrue(
            average(rendered(rinsed, print).pixels(), finished) <= 4f,
            "behind the front it is the print",
        )
    }

    @Test
    fun twoFrontsThroughTheSameObjectsGiveTwoEdges() {
        val done = look(.8f, front = frontAt(1f, height), dry = 1f)
        val print = bakeSimplePrint(done, maps, noise)
        val dry = rendered(look(1f)).pixels()
        // Down an open column of the coat, the lip is where the water adds the most light.
        fun lip(front: Float, x: Int): Int {
            val wet = rendered(look(1f, front), print).pixels()
            return (20 until height.toInt() - 20).maxBy {
                luminance(wet.at(x, it)) - luminance(dry.at(x, it))
            }
        }

        for (front in listOf(80f, 170f)) {
            for (x in listOf(20, 40, 180)) {
                val expected = front + wobble(noise, x + .5f, 1.3f) - 4f
                val found = lip(front, x)
                assertTrue(
                    abs(found - expected) <= 6f,
                    "front $front, x $x: lip at $found, not $expected",
                )
            }
        }
    }

    private fun IntArray.at(x: Int, y: Int): Int = this[(y + margin) * wide + x + margin]

    private fun luminance(argb: Int): Float {
        fun linear(shift: Int): Float {
            val c = (argb shr shift and 255) / 255f
            return if (c <= .04045f) c / 12.92f else ((c + .055f) / 1.055f).pow(2.4f)
        }
        return .2126f * linear(16) + .7152f * linear(8) + .0722f * linear(0)
    }

    @Test
    fun wordsStandOutOnThePrint() {
        val done = look(1f, front = frontAt(1f, height), dry = 1f)
        val pixels = rendered(done, bakeSimplePrint(done, maps, noise)).pixels()
        // The second stand-in message: its words are 3 dp bars, every 7 dp along its middle.
        val y = 130
        val row = (80..140).map { luminance(pixels.at(it, y)) }
        val contrast = (row.max() + .05f) / (row.min() + .05f)
        assertTrue(contrast >= 4.5f, "words at $contrast to 1")
    }
}
