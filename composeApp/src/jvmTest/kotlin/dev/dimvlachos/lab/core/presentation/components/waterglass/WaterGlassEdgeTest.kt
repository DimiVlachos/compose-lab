package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.math.max
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class WaterGlassEdgeTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val plan = glassPlan(200f, 500f)

    @Test
    fun noPictureHasADarkRimBetweenItsPixels() = runTest {
        val light = traceTableLight(coroutineContext)
        for (colors in listOf(WaterGlassColors.Light, WaterGlassColors.Dark)) {
            val pictures =
                bakeGlasses(plan, 200f, 1f, colors, light, coroutineContext) +
                    bakeTable(plan, 200f, colors, light, coroutineContext)
            for (picture in pictures) assertNoDarkRim(picture, colors.app)
        }
    }

    // The picture drawn half a pixel off, each pixel then a blend of four, as the glass is while
    // it moves.
    private fun assertNoDarkRim(picture: Picture, wall: Color) {
        val w = picture.width
        val h = picture.height
        val out = ImageBitmap(w, h)
        val canvas = Canvas(out)
        val ground = Paint().apply { color = wall }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), ground)
        val corners =
            floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        val texels = floatArrayOf(.5f, .5f, w + .5f, .5f, w + .5f, h + .5f, .5f, h + .5f)
        val paint =
            Paint().apply {
                shader = smoothImageShader(picture.image())
            }
        drawTriangles(
            canvas,
            corners,
            texels,
            IntArray(4) { -1 },
            4,
            shortArrayOf(0, 1, 2, 0, 2, 3),
            6,
            paint,
        )
        val drawn = IntArray(w * h).also { out.readPixels(it) }
        val under = wall.toArgb()
        var worst = 0f
        var rim = 0
        for (y in 0 until h - 1) for (x in 0 until w - 1) {
            val four =
                intArrayOf(
                    picture.pixels[y * w + x],
                    picture.pixels[y * w + x + 1],
                    picture.pixels[(y + 1) * w + x],
                    picture.pixels[(y + 1) * w + x + 1],
                )
            if (four.none { it ushr 24 == 0 } || four.all { it ushr 24 == 0 }) continue
            rim++
            val alpha = four.sumOf { it ushr 24 } / 4f / 255
            for (shift in intArrayOf(16, 8, 0)) {
                val premultiplied = four.sumOf { (it shr shift and 255) * (it ushr 24) } / 4f / 255
                val right = premultiplied + (under shr shift and 255) * (1 - alpha)
                val shown = drawn[y * w + x] shr shift and 255
                worst = max(worst, right - shown)
            }
        }
        assertTrue(rim > 20, "$rim")
        assertTrue(worst <= 2f, "a rim $worst levels too dark")
    }
}
