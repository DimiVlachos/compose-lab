package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

internal fun draw(width: Int, height: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(image),
        Size(width.toFloat(), height.toFloat()),
    ) {
        drawRect(Color.Black)
        draw()
    }
    return image
}

internal fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }

internal fun ImageBitmap.save(name: String) {
    val data =
        Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG) ?: error("no PNG")
    File("build/sunprint").apply { mkdirs() }.resolve("$name.png").writeBytes(data.bytes)
}

// Over black, as the shader lands on a black canvas.
internal fun referencePixels(
    width: Int,
    height: Int,
    at: (Float, Float, FloatArray) -> Unit,
): IntArray {
    val colour = FloatArray(4)
    return IntArray(width * height) {
        at(it % width + .5f, it / width + .5f, colour)
        argb(colour[0], colour[1], colour[2], 1f)
    }
}

internal fun furthest(a: IntArray, b: IntArray): Int {
    var worst = 0
    for (i in a.indices) {
        for (shift in listOf(0, 8, 16)) {
            worst = maxOf(worst, abs((a[i] shr shift and 255) - (b[i] shr shift and 255)))
        }
    }
    return worst
}

class SunPrintShaderTest {
    private val width = 200f
    private val height = 240f
    private val noise by lazy { bakeNoise() }
    private val maps by lazy { bakeMaps(width, height, testBlocks(), noise) }

    init {
        registerComposeGraphics()
    }

    private fun rendered(
        painter: SunPrintPaperPainter,
        look: PaperLook,
        laid: LightMaps = maps,
    ): ImageBitmap =
        draw((width + 2 * PaperMargin).toInt(), (height + 2 * PaperMargin).toInt()) {
            drawContext.transform.translate(PaperMargin, PaperMargin)
            with(painter) { paper(look, laid) }
        }

    private fun referenced(look: PaperLook): IntArray =
        referencePixels(
            (width + 2 * PaperMargin).toInt(),
            (height + 2 * PaperMargin).toInt(),
        ) { x, y, out ->
            paperAt(x - PaperMargin, y - PaperMargin, look, maps, noise, out)
        }

    private fun check(look: PaperLook, name: String) {
        val shader = assertNotNull(compilePixelShader(PaperShaderSource), "the shader compiles")
        val image = rendered(SunPrintPaperPainter(shader, noise), look)
        image.save(name)
        val off = furthest(image.pixels(), referenced(look))
        assertTrue(off <= 4, "$name: $off of 255 from the reference")
    }

    @Test
    fun theDryPaperMatchesTheReferenceAsTheSunCrosses() {
        for (sun in listOf(0f, .3f, .62f, 1f)) {
            check(PaperLook(width, height).also { it.sun = sun }, "dry-${(sun * 100).toInt()}")
        }
    }

    @Test
    fun aSheetStillRollingDownMatchesTheReference() {
        check(
            PaperLook(width, height).also {
                it.lay = .6f
                it.awake = false
            },
            "rolling",
        )
    }

    @Test
    fun aMessageOnItsWayOffMatchesTheReference() {
        check(
            PaperLook(width, height).also {
                it.sun = .8f
                it.covers[4] = .4f
                it.moving = true
                it.dark = true
            },
            "left-out",
        )
    }

    private fun rinsed(rinse: Float, dry: Float, dark: Boolean = false, time: Float = 1.3f) =
        PaperLook(width, height).also {
            it.sun = .8f
            it.front = frontAt(rinse, height)
            it.dry = dry
            it.dark = dark
            it.time = time
        }

    @Test
    fun theRinsedPaperMatchesTheReferenceWetAndDry() {
        for (rinse in listOf(.25f, .5f, .75f, 1f)) {
            val name = "rinse-${(rinse * 100).toInt()}"
            check(rinsed(rinse, 0f), "$name-wet")
            check(rinsed(rinse, 1f), "$name-dry")
        }
    }

    @Test
    fun thePrintOnItsCardMatchesTheReference() {
        for (dark in listOf(false, true)) {
            check(rinsed(1f, 1f, dark).also { it.card = 1f }, if (dark) "print-dark" else "print")
        }
    }

    @Test
    fun theWaterNeverFlashes() {
        val shader = assertNotNull(compilePixelShader(PaperShaderSource))
        val painter = SunPrintPaperPainter(shader, noise)
        val bare = bakeMaps(width, height, emptyList(), noise)
        for (dark in listOf(false, true)) {
            for (laid in listOf(bare, maps)) {
                var rinse = 0f
                var dry = 0f
                var time = 0f
                var last = rinsed(rinse, dry, dark, time)
                var before = rendered(painter, last, laid).pixels()
                while (dry < 1f) {
                    // The fastest the rinse and then the drying ever move, in a 1/60 s frame.
                    if (rinse < 1f) {
                        rinse = minOf(1f, rinse + .62f / 60f)
                    } else {
                        dry = minOf(1f, dry + .42f / 60f)
                    }
                    time += 1f / 60f
                    val look = rinsed(rinse, dry, dark, time)
                    val after = rendered(painter, look, laid).pixels()
                    assertNoJumpOnTheWhole(before, after, look)
                    if (laid === bare) assertOpenCoatStill(before, after, last, look)
                    before = after
                    last = look
                }
            }
        }
    }

    private fun assertNoJumpOnTheWhole(before: IntArray, after: IntArray, look: PaperLook) {
        var sum = 0f
        for (i in before.indices) {
            for (shift in listOf(0, 8, 16)) {
                sum += (after[i] shr shift and 255) - (before[i] shr shift and 255)
            }
        }
        val mean = abs(sum) / 3f / before.size
        assertTrue(mean <= 12f, "at front ${look.front}: the sheet jumped $mean")
    }

    // The water's edge is light and shadow that travels, so only the coat clear of it is held
    // still.
    private fun assertOpenCoatStill(
        before: IntArray,
        after: IntArray,
        last: PaperLook,
        look: PaperLook,
    ) {
        val wide = (width + 2 * PaperMargin).toInt()
        var worst = 0
        for (y in 36 until height.toInt() - 36) {
            for (x in 30 until width.toInt() - 30) {
                val at = (y + PaperMargin.toInt()) * wide + x + PaperMargin.toInt()
                val was = last.front + wobble(noise, x + .5f, last.time) - (y + .5f)
                val now = look.front + wobble(noise, x + .5f, look.time) - (y + .5f)
                if (minOf(was, now) <= 14f && maxOf(was, now) >= -20f) continue
                for (shift in listOf(0, 8, 16)) {
                    val change = (after[at] shr shift and 255) - (before[at] shr shift and 255)
                    worst = maxOf(worst, abs(change))
                }
            }
        }
        assertTrue(worst <= 16, "at front ${look.front}, dry ${look.dry}: a pixel jumped $worst")
    }

    @Test
    fun theShadersImagesAreMadeWithTheBake() {
        val baked = bakeMaps(width, height, testBlocks(), noise, images = true)
        for (plane in listOf(baked.lightA, baked.lightB, baked.print)) plane.pixels.fill(0)

        for (image in listOf(baked.lightAImage, baked.lightBImage, baked.printImage)) {
            assertTrue(image.pixels().any { it and 0xFFFFFF != 0 })
        }
    }

    @Test
    fun theSkyOpensRoundTheSunAndEndsWithTheHeader() {
        val shader = assertNotNull(compilePixelShader(SkyShaderSource), "the shader compiles")
        val painter = SunPrintSkyPainter(shader, SunPrintColors.Light)
        val look =
            SkyLook(width = 200f, height = 100f).also {
                it.sunX = 100f
                it.sunY = 60f
                it.radius = 20f
                it.open = 1f
                it.sun = .5f
                it.trackLeft = 56f
                it.trackRight = 144f
                it.arcY = 83f
                it.arcRise = 18f
            }

        val image = draw(200, 140) { with(painter) { sky(look) } }
        image.save("sky")
        val pixels = image.pixels()

        val rim = pixels[60 * 200 + 82]
        assertTrue(furthest(intArrayOf(rim), intArrayOf(0xFFFFD564.toInt())) <= 3, "the sun")
        assertEquals(0xFF000000.toInt(), pixels[135 * 200 + 100], "nothing below the header")
        assertTrue(pixels[10 * 200 + 10] != 0xFF000000.toInt(), "sky above")
    }

    // Android caps a shader's colour at its alpha, which Skia here does not.
    @Test
    fun noShaderColourIsAboveItsAlpha() {
        val paper =
            SunPrintPaperPainter(
                assertNotNull(compilePixelShader(PaperShaderSource), "the shader compiles"),
                noise,
            )
        val rolling =
            PaperLook(width, height).also {
                it.lay = .6f
                it.awake = false
            }
        val looks =
            listOf(rolling, rinsed(1f, 1f).also { it.card = 1f }) +
                listOf(.25f, .5f, .75f).flatMap { rinse ->
                    listOf(rinsed(rinse, 0f), rinsed(rinse, 0f, dark = true))
                }
        for ((n, look) in looks.withIndex()) {
            for (sunX in listOf(0f, width / 2f, width)) {
                look.sunX = sunX
                look.sunOn = 1f
                assertPremultiplied("paper look $n, sun at $sunX") {
                    drawContext.transform.translate(PaperMargin, PaperMargin)
                    with(paper) { paper(look, maps) }
                }
            }
        }

        val sky =
            SunPrintSkyPainter(
                assertNotNull(compilePixelShader(SkyShaderSource), "the shader compiles"),
                SunPrintColors.Light,
            )
        for (open in listOf(0f, .4f, 1f)) {
            val look =
                SkyLook(width = 200f, height = 100f).also {
                    it.sunX = 100f
                    it.sunY = 60f
                    it.radius = 20f
                    it.open = open
                    it.sun = .5f
                }
            assertPremultiplied("sky opened $open") { with(sky) { sky(look) } }
        }
    }

    private fun assertPremultiplied(name: String, content: DrawScope.() -> Unit) {
        val w = (width + 2 * PaperMargin).toInt()
        val h = (height + 2 * PaperMargin).toInt()
        val image = ImageBitmap(w, h)
        CanvasDrawScope()
            .draw(
                Density(1f),
                LayoutDirection.Ltr,
                Canvas(image),
                Size(w.toFloat(), h.toFloat()),
                content,
            )
        val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        val bytes = assertNotNull(image.asSkiaBitmap().readPixels(info, info.minRowBytes, 0, 0))
        var over = 0
        for (i in bytes.indices step 4) {
            val alpha = bytes[i + 3].toInt() and 255
            for (channel in 0..2) over = maxOf(over, (bytes[i + channel].toInt() and 255) - alpha)
        }
        assertEquals(0, over, "$name: colour above alpha")
    }

    @Test
    fun theLightMapBakesInUnderASecond() {
        val stage = SunPrintStage(427f, 800f)
        val blocks =
            listOf(
                block(3, 200f, 150f, 364f, 276f, fern = true),
                block(5, 260f, 370f, 300f, 74f),
                block(6, 160f, 470f, 290f, 48f),
            )
        bakeNoise()
        val start = TimeSource.Monotonic.markNow()

        bakeLight(stage.paperWidth, stage.paperHeight, blocks)

        val ms = start.elapsedNow().inWholeMilliseconds
        assertTrue(ms < 1000, "took $ms ms")
    }
}
