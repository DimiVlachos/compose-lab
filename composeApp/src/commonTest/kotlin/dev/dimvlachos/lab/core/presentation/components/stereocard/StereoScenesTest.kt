package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StereoScenesTest {
    // The prototype's own screen: prints 157 wide at a density of 1.5.
    private val size = StereoArtSize(cw = 366f, pw = 157f, ph = 182f, ch = 238f, density = 1.5f)

    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun theGeneratorGivesParkAndMillersValues() {
        val r = parkMiller(1)
        assertEquals(7.8263693e-6f, r(), 1e-11f)
        assertEquals(.13153779f, r(), 1e-7f)
        assertEquals(.75560534f, r(), 1e-7f)
    }

    @Test
    fun everyPainterRuns() {
        for (scene in StereoScene.entries) {
            for (layer in StereoScenes.layers(scene)) {
                val pixels = pixels(paintedAt(layer, 1))
                assertTrue(pixels.any { it ushr 24 != 0 }, "$scene ${layer.name} painted nothing")
            }
        }
    }

    @Test
    fun aLayersTrimmedBoundsHoldEveryPixelItPaints() {
        val k = 4
        for (scene in StereoScene.entries) {
            for (layer in StereoScenes.layers(scene)) {
                val bounds = paintedBounds(layer)
                val image = paintedAt(layer, k)
                val pixels = pixels(image)
                var outside = 0
                for (i in pixels.indices) {
                    if (pixels[i] ushr 24 == 0) continue
                    val x = (i % image.width + .5f) / k - MarginX
                    val y = (i / image.width + .5f) / k - MarginY
                    if (
                        x < bounds.left || x > bounds.right || y < bounds.top || y > bounds.bottom
                    ) {
                        outside++
                    }
                }
                assertEquals(0, outside, "$scene ${layer.name} paints outside $bounds")
            }
        }
    }

    @Test
    fun betweenTheTwoShotsEveryLayerIsShiftedByItsDisparity() {
        val k = size.photoScale
        val width = (PhotoW * k).roundToInt()
        val height = (PhotoH * k).roundToInt()
        val wrong = mutableListOf<String>()
        for (scene in StereoScene.entries) {
            val pair = bakePair(scene, size)
            for (layer in pair.layers) {
                fun shot(e: Float): IntArray {
                    val canvas = Canvas2D.create(width, height)
                    canvas.stereoView(
                        listOf(layer),
                        0f,
                        0f,
                        width.toFloat(),
                        height.toFloat(),
                        e,
                        0f,
                    )
                    return pixels(canvas.bitmap)
                }
                val left = shot(-.5f)
                val right = shot(.5f)
                val ground = layer.source.b != 0f

                fun detail(y: Int): Long {
                    var sum = 0L
                    for (x in 1 until width) {
                        sum += squared(left[y * width + x], left[y * width + x - 1])
                    }
                    return sum
                }
                val groups =
                    if (ground) {
                        // A ground plane's shift differs from row to row, so it is measured on one.
                        listOf(90f, 104f).map { units ->
                            val at = (units * k).roundToInt()
                            val reach = (4 * k).roundToInt()
                            val row =
                                (at - reach..at + reach)
                                    .filter { it in 0 until height }
                                    .maxBy {
                                        detail(it)
                                    }
                            listOf(row)
                        }
                    } else {
                        listOf(
                            List(24) { ((4 + it * 4.6f) * k).roundToInt() }.filter { it < height },
                        )
                    }
                for (rows in groups) {
                    if (rows.none { detail(it) > 0 }) {
                        wrong += "$scene ${layer.source.name} has nothing to measure"
                        continue
                    }
                    val units = if (ground) (rows[0] + .5f) / k else 0f
                    val want = (layer.source.a + layer.source.b * units) * k
                    var best = Double.MAX_VALUE
                    var found = 0
                    for (shift in -8..50) {
                        var error = 0.0
                        var count = 0
                        for (row in rows) {
                            for (x in maxOf(2, 2 - shift) until minOf(width, width - shift) - 2) {
                                count++
                                error +=
                                    squared(left[row * width + x], right[row * width + x + shift])
                            }
                        }
                        error /= count
                        if (error < best) {
                            best = error
                            found = shift
                        }
                    }
                    if (abs(found - want) > 1.6f) {
                        wrong += "$scene ${layer.source.name}: $found, not $want"
                    }
                }
            }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString())
    }

    @Test
    fun withBothEyesInTheMiddleThePrintsAreIdentical() {
        val pair = bakePair(StereoScene.Dock, size)

        fun print(e: Float): IntArray {
            val canvas = Canvas2D.create(pair.left.width, pair.left.height)
            canvas.stereoView(
                pair.layers,
                0f,
                0f,
                pair.left.width.toFloat(),
                pair.left.height.toFloat(),
                e,
                1f,
            )
            return pixels(canvas.bitmap)
        }
        val v = .3f
        assertContentEquals(print(v - 0f / 2), print(v + 0f / 2))
        assertTrue(!print(-.5f).contentEquals(print(.5f)), "the two shots should differ")
    }

    private fun paintedAt(layer: StereoLayer, k: Int): ImageBitmap {
        val canvas =
            Canvas2D.create(
                ceil((PhotoW + 2 * MarginX) * k).toInt(),
                ceil((PhotoH + 2 * MarginY) * k).toInt(),
            )
        canvas.scale(k.toFloat(), k.toFloat())
        canvas.translate(MarginX, MarginY)
        canvas.lineJoin = "round"
        layer.paint(canvas)
        return canvas.bitmap
    }

    private fun pixels(image: ImageBitmap) =
        IntArray(image.width * image.height).also { image.readPixels(it) }

    private fun squared(a: Int, b: Int): Long {
        var sum = 0L
        for (shift in intArrayOf(0, 8, 16, 24)) {
            val d = (a ushr shift and 0xFF) - (b ushr shift and 0xFF)
            sum += (d * d).toLong()
        }
        return sum
    }
}
