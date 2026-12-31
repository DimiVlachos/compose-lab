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
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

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

    private fun rendered(painter: SunPrintPaperPainter, look: PaperLook): ImageBitmap =
        draw((width + 2 * PaperMargin).toInt(), (height + 2 * PaperMargin).toInt()) {
            drawContext.transform.translate(PaperMargin, PaperMargin)
            with(painter) { paper(look, maps) }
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
