package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class SunPrintArtTest {
    init {
        registerComposeGraphics()
    }

    private val measurer =
        TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
    private val body = TextStyle(fontSize = 15.5.sp, lineHeight = 20.5.sp)
    private val quote =
        measurer.letters("It’s beautiful. Keep one small thing from every good day", body, 230f)
    private val bubble by lazy { bubbleArt(quote, mine = false, SunPrintColors.Light) }
    private val fern by lazy { fernArt(SunPrintColors.Light, dark = false) }

    private fun ImageBitmap.alpha(x: Int, y: Int): Int = pixels()[y * width + x] ushr 24

    @Test
    fun paintedPicturesAreFrozenSoThatSkiaNeverCopiesThem() {
        val label = measurer.dateLetters("Saturday 10:24 AM", body.copy(fontSize = 12.sp))
        val date = dateArt(label, SunPrintColors.Light)

        for (art in listOf(bubble, fern, date)) {
            assertTrue(art.colour.asSkiaBitmap().isImmutable)
        }
    }

    @Test
    fun theFernRepeatsFromItsSeed() {
        val again = fernArt(SunPrintColors.Light, dark = false)

        assertContentEquals(fern.stencil!!.fern, again.stencil!!.fern)
        assertContentEquals(fern.colour.pixels(), again.colour.pixels())
        val leafy = fern.stencil!!.fern!!.count { (it.toInt() and 255) > 60 }
        assertTrue(leafy > fern.stencil!!.fern!!.size / 12, "a fern covers a good part of its box")
    }

    @Test
    fun aBubbleIsAsLargeAsItsWordsNeed() {
        assertTrue(quote.width in 150f..258f, "width ${quote.width}")
        assertTrue(abs(quote.height - (2 * 20.5f + 18f)) <= 1.5f, "two lines: ${quote.height}")
        val label = measurer.dateLetters("Saturday 10:24 AM", body.copy(fontSize = 12.sp))
        assertTrue(label.height == 22f)
    }

    // Pearson's r of two equally long runs of numbers.
    private fun related(a: FloatArray, b: FloatArray): Float {
        val ma = a.average().toFloat()
        val mb = b.average().toFloat()
        var both = 0f
        var aa = 0f
        var bb = 0f
        for (i in a.indices) {
            both += (a[i] - ma) * (b[i] - mb)
            aa += (a[i] - ma) * (a[i] - ma)
            bb += (b[i] - mb) * (b[i] - mb)
        }
        return both / sqrt(aa * bb)
    }

    @Test
    fun filmWordsAndShadowStayTogetherAtEveryPose() {
        for ((scale, rotation) in listOf(1f to 0f, 1.24f to .12f, .7f to -.3f)) {
            val placed = Placed(150f, 100f, scale, rotation)
            val drawn = draw(300, 200) { message(bubble, placed.x, placed.y, scale, rotation) }
            val shadow =
                draw(300, 200) {
                    drawRect(androidx.compose.ui.graphics.Color.White)
                    messageShadow(bubble, placed.x, placed.y, scale, rotation, strength = 1f)
                }
            val occluder = Occluder(1, placed, bubble.width, bubble.height, bubble.stencil!!)
            val film = ByteArray(600 * 400)
            coverage(film, 600, 400, 2f, listOf(occluder)) { it.film }
            val words = ByteArray(600 * 400)
            coverage(words, 600, 400, 2f, listOf(occluder)) { it.words }

            val colours = drawn.pixels()
            val dark = shadow.pixels()
            val inBubble = FloatArray(300 * 200) { if (colours[it] and 0xFFFFFF != 0) 1f else 0f }
            val inFilm =
                FloatArray(300 * 200) {
                    val x = it % 300 * 2 + 1
                    val y = it / 300 * 2 + 1
                    if (film[y * 600 + x] != 0.toByte()) 1f else 0f
                }
            val inShadow = FloatArray(300 * 200) { 1f - (dark[it] and 255) / 255f }
            assertTrue(related(inBubble, inFilm) > .97f, "film: ${related(inBubble, inFilm)}")
            assertTrue(related(inBubble, inShadow) > .9f, "shadow: ${related(inBubble, inShadow)}")

            // Every printed word lies under ink: dark letters on their white bubble.
            var under = 0
            var all = 0
            for (i in 0 until 300 * 200) {
                val x = i % 300 * 2 + 1
                val y = i / 300 * 2 + 1
                if ((words[y * 600 + x].toInt() and 255) < 200) continue
                all++
                if ((colours[i] shr 16 and 255) < 170) under++
            }
            assertTrue(all > 50, "words in the stencil: $all")
            assertTrue(under > all * 3 / 4, "$under of $all word pixels under ink")
        }
    }

    @Test
    fun thePrintIsPaleWhereTheMessagesLay() {
        val stage = SunPrintStage(427f, 800f)
        val wall =
            bubbleArt(
                measurer.letters("Okay, that is going on my wall", body, 230f),
                false,
                SunPrintColors.Light,
            )
        val fernHigh = 188f
        val places =
            compose(
                stage,
                listOf(
                    SheetBlock(3, fernHigh * FernAspect, fernHigh, fern = true, mine = true),
                    SheetBlock(5, bubble.width, bubble.height, fern = false, mine = false),
                    SheetBlock(6, wall.width, wall.height, fern = false, mine = true),
                ),
            )
        val arts = mapOf(3 to fern, 5 to bubble, 6 to wall)
        val occluders = places.map { (index, at) ->
            val art = arts.getValue(index)
            val units = if (art === fern) fernHigh / art.height else 1f
            Occluder(index, at.copy(scale = at.scale * units), art.width, art.height, art.stencil!!)
        }
        val noise = bakeNoise()
        val width = stage.paperWidth
        val height = stage.paperHeight
        val maps = bakeMaps(width, height, occluders, noise)
        val look =
            PaperLook(width, height).also {
                it.sun = .8f
                it.front = frontAt(1f, height)
                it.dry = 1f
            }
        // What each place was covered from the light by, as the prototype checks its own print.
        val laid = ByteArray(width.toInt() * height.toInt())
        for (channel in listOf<(Stencil) -> ByteArray?>({ it.film }, { it.words }, { it.fern })) {
            coverage(laid, width.toInt(), height.toInt(), 1f, occluders, channel)
        }

        val print = mutableListOf<Float>()
        val covered = mutableListOf<Float>()
        val out = FloatArray(4)
        for (y in 40 until height.toInt() - 40 step 2) {
            for (x in 30 until width.toInt() - 30 step 2) {
                paperAt(x + .5f, y + .5f, look, maps, noise, out)
                print += .2126f * out[0] + .7152f * out[1] + .0722f * out[2]
                covered += (laid[y * width.toInt() + x].toInt() and 255) / 255f
            }
        }

        val r = related(print.toFloatArray(), covered.toFloatArray())
        assertTrue(r > .8f, "related by $r")
    }
}
