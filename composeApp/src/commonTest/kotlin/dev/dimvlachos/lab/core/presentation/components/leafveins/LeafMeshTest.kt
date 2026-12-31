package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun opaque(red: Int, green: Int, blue: Int): Int =
    (255 shl 24) or (red shl 16) or (green shl 8) or blue

private val Corners = shortArrayOf(0, 1, 2, 0, 2, 3)

private fun square(left: Float, top: Float, right: Float, bottom: Float): FloatArray =
    floatArrayOf(left, top, right, top, right, bottom, left, bottom)

private fun white(): Paint = Paint().also { it.color = Color.White }

private fun drawn(width: Int, height: Int, draw: (Canvas) -> Unit): IntArray {
    val image = ImageBitmap(width, height)
    val canvas = Canvas(image)
    canvas.drawRect(
        0f,
        0f,
        width.toFloat(),
        height.toFloat(),
        Paint().also { it.color = Color.Black },
    )
    draw(canvas)
    return IntArray(width * height).also { image.readPixels(it) }
}

private fun Canvas.quad(
    positions: FloatArray,
    texCoords: FloatArray?,
    colour: Int,
    paint: Paint,
) = drawLeafMesh(this, positions, texCoords, IntArray(4) { colour }, 4, Corners, 6, paint)

private fun assertNear(expected: Int, actual: Int, message: String) {
    val near =
        listOf(0, 8, 16, 24).all { abs((expected shr it and 255) - (actual shr it and 255)) <= 2 }
    assertTrue(
        near,
        "$message is ${actual.toUInt().toString(16)}, not ${expected.toUInt().toString(16)}",
    )
}

class LeafMeshTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun theVertexColourMultipliesTheTexture() {
        val texture = imageBitmapOf(intArrayOf(opaque(200, 100, 40), opaque(100, 200, 80)), 2, 1)
        val paint = white().also { it.shader = ImageShader(texture) }

        val pixels =
            drawn(2, 1) {
                it.quad(
                    square(0f, 0f, 2f, 1f),
                    square(0f, 0f, 2f, 1f),
                    opaque(128, 255, 128),
                    paint,
                )
            }

        assertNear(opaque(100, 100, 20), pixels[0], "the first pixel")
        assertNear(opaque(50, 200, 40), pixels[1], "the second pixel")
    }

    @Test
    fun neighbouringCellsLeaveNoSeam() {
        val red = opaque(200, 0, 0)

        val pixels =
            drawn(12, 12) {
                it.quad(square(1.3f, 1.3f, 5.55f, 10.7f), null, red, white())
                it.quad(square(5.55f, 1.3f, 10.7f, 10.7f), null, red, white())
            }

        for (y in 2 until 10) {
            for (x in 2 until 10) assertNear(red, pixels[y * 12 + x], "pixel $x, $y")
        }
    }

    @Test
    fun aCallersShaderGetsTheTextureCoordinates() {
        val shader =
            assertNotNull(
                compilePixelShader(
                    "half4 main(float2 p) { return half4(p.x / 255.0, p.y / 255.0, 0.0, 1.0); }",
                ),
            )
        val paint = white().also { it.shader = shader.shader() }

        val pixels =
            drawn(4, 1) {
                it.quad(
                    square(0f, 0f, 4f, 1f),
                    square(100f, 50f, 140f, 51f),
                    -1,
                    paint,
                )
            }

        for (x in 0 until 4) assertNear(opaque(105 + 10 * x, 50, 0), pixels[x], "pixel $x")
    }

    @Test
    fun withoutAShaderAWhitePaintGivesTheVertexColours() {
        val colour = opaque(200, 100, 50)

        val pixels = drawn(3, 3) { it.quad(square(0f, 0f, 3f, 3f), null, colour, white()) }

        for (pixel in pixels) assertNear(colour, pixel, "a pixel")
    }
}
