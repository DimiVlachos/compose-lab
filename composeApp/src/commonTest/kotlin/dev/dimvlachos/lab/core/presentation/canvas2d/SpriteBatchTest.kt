package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

private const val Side = 160

class SpriteBatchTest {
    init {
        registerComposeGraphics()
    }

    private class Spot(val left: Int, val top: Int, val size: Int, val alpha: Float)

    private val dot =
        imageBitmapOf(
            IntArray(32 * 32) {
                val d = hypot(it % 32 - 15.5f, it / 32 - 15.5f) / 16f
                ((1f - d).coerceIn(0f, 1f) * 255).roundToInt().shl(24) or 0xE8F0FF
            },
            32,
            32,
        )

    private fun spots(count: Int, seed: Int) =
        Random(seed).let { r ->
            List(count) {
                Spot(r.nextInt(-10, Side), r.nextInt(-10, Side), r.nextInt(3, 30), r.nextFloat())
            }
        }

    private fun drawn(draw: DrawScope.() -> Unit): IntArray {
        val image = ImageBitmap(Side, Side)
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(Side.toFloat(), Side.toFloat()),
        ) {
            drawRect(Color.DarkGray, Offset.Zero)
            draw()
        }
        return IntArray(Side * Side).also { image.readPixels(it) }
    }

    private fun SpriteBatch.fill(spots: List<Spot>) = spots.forEach {
        add(it.left, it.top, it.size, it.alpha)
    }

    private fun assertSamePicture(expected: IntArray, actual: IntArray) {
        var worst = 0
        for (i in expected.indices) {
            for (shift in listOf(0, 8, 16)) {
                val off = (expected[i] shr shift and 255) - (actual[i] shr shift and 255)
                worst = max(worst, abs(off))
            }
        }
        // The two round a picture's alpha in different places.
        assertTrue(worst <= 2, "$worst")
    }

    @Test
    fun aBatchLooksLikeItsPicturesDrawnOneByOne() {
        val random = Random(3)
        val spots =
            List(25) {
                Spot(it % 5 * 32 - 5, it / 5 * 32 - 5, random.nextInt(3, 32), random.nextFloat())
            }
        val tints = listOf(null, ColorFilter.tint(Color.Yellow, BlendMode.SrcIn))

        for (tint in tints) {
            val expected = drawn {
                for (spot in spots) {
                    drawImage(
                        dot,
                        dstOffset = IntOffset(spot.left, spot.top),
                        dstSize = IntSize(spot.size, spot.size),
                        alpha = spot.alpha,
                        colorFilter = tint,
                    )
                }
            }
            val batch = SpriteBatch(dot, 30)
            val actual = drawn {
                batch.fill(spots)
                batch.draw(drawContext.canvas, tint)
            }

            assertSamePicture(expected, actual)
        }
    }

    @Test
    fun aShorterBatchLeavesNothingOfTheLongerOneBeforeIt() {
        val batch = SpriteBatch(dot, 80)
        val few = spots(5, seed = 4)
        drawn {
            batch.fill(spots(80, seed = 5))
            batch.draw(drawContext.canvas)
        }

        val after = drawn {
            batch.fill(few)
            batch.draw(drawContext.canvas)
        }

        val alone = SpriteBatch(dot, 80)
        val expected = drawn {
            alone.fill(few)
            alone.draw(drawContext.canvas)
        }
        assertContentEquals(expected, after)
    }
}
