package dev.dimvlachos.lab.core.presentation.shader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val Flat =
    """
    uniform float3 colour;
    half4 main(float2 p) { return half4(colour, 1.0); }
    """

private const val Picture =
    """
    uniform shader picture;
    uniform float2 shift;
    half4 main(float2 p) { return picture.eval(p + shift); }
    """

private fun opaque(red: Int, green: Int, blue: Int): Int =
    (255 shl 24) or (red shl 16) or (green shl 8) or blue

private fun compiled(source: String): PixelShader =
    assertNotNull(compilePixelShader(source), "the shader compiles")

private fun drawn(width: Int, height: Int, draw: DrawScope.() -> Unit): IntArray {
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
    return IntArray(width * height).also { image.readPixels(it) }
}

private fun DrawScope.fill(shader: PixelShader, x: Int = 0, width: Float = size.width) {
    drawRect(ShaderBrush(shader.shader()), Offset(x.toFloat(), 0f), Size(width, size.height))
}

private fun assertNear(expected: IntArray, actual: IntArray) {
    assertEquals(expected.size, actual.size)
    for (i in expected.indices) {
        val near =
            listOf(0, 8, 16, 24).all { shift ->
                abs((expected[i] shr shift and 255) - (actual[i] shr shift and 255)) <= 1
            }
        assertTrue(
            near,
            "pixel $i is ${actual[i].toUInt().toString(16)}, " +
                "not ${expected[i].toUInt().toString(16)}",
        )
    }
}

class PixelShaderTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun uniformsOfOneToFourFloatsAndAnArrayLandInThePixels() {
        val shader =
            compiled(
                """
                uniform float one;
                uniform float2 two;
                uniform float3 three;
                uniform float4 four;
                uniform float list[3];
                half4 main(float2 p) {
                    if (p.x < 1.0) return half4(one, 0.0, 0.0, 1.0);
                    if (p.x < 2.0) return half4(two, 0.0, 1.0);
                    if (p.x < 3.0) return half4(three, 1.0);
                    if (p.x < 4.0) return half4(four.xyz, 1.0);
                    if (p.x < 5.0) return half4(four.www, 1.0);
                    return half4(list[0], list[1], list[2], 1.0);
                }
                """,
            )
        shader.set("one", 10 / 255f)
        shader.set("two", 20 / 255f, 30 / 255f)
        shader.set("three", 40 / 255f, 50 / 255f, 60 / 255f)
        shader.set("four", 70 / 255f, 80 / 255f, 90 / 255f, 100 / 255f)
        shader.set("list", floatArrayOf(110 / 255f, 120 / 255f, 130 / 255f))

        val pixels = drawn(6, 1) { fill(shader) }

        assertNear(
            intArrayOf(
                opaque(10, 0, 0),
                opaque(20, 30, 0),
                opaque(40, 50, 60),
                opaque(70, 80, 90),
                opaque(100, 100, 100),
                opaque(110, 120, 130),
            ),
            pixels,
        )
    }

    @Test
    fun anImageIsReadInPixelsAndClampedPastItsEdge() {
        val corners =
            intArrayOf(
                opaque(200, 0, 0),
                opaque(0, 200, 0),
                opaque(0, 0, 200),
                opaque(90, 90, 90),
            )
        val shader = compiled(Picture)
        val image = imageBitmapOf(corners, 2, 2)

        for (smooth in listOf(true, false)) {
            shader.set("picture", image, smooth)
            shader.set("shift", 0f, 0f)
            assertNear(corners, drawn(2, 2) { fill(shader) })

            fun at(x: Float, y: Float): IntArray {
                shader.set("shift", x - .5f, y - .5f)
                return drawn(1, 1) { fill(shader) }
            }
            assertNear(intArrayOf(corners[0]), at(-7f, -7f))
            assertNear(intArrayOf(corners[1]), at(9f, -7f))
            assertNear(intArrayOf(corners[2]), at(-7f, 9f))
            assertNear(intArrayOf(corners[3]), at(9f, 9f))
        }
    }

    @Test
    fun aSmoothImageBlendsBetweenPixelsAndTheOtherTakesTheNearest() {
        val shader = compiled(Picture)
        val image = imageBitmapOf(intArrayOf(opaque(0, 0, 0), opaque(200, 100, 40)), 2, 1)

        // Three quarters of the way from the first pixel's centre to the second's.
        shader.set("shift", .75f, 0f)
        shader.set("picture", image)
        val blended = drawn(1, 1) { fill(shader) }
        shader.set("picture", image, smooth = false)
        val nearest = drawn(1, 1) { fill(shader) }

        assertNear(intArrayOf(opaque(150, 75, 30)), blended)
        assertNear(intArrayOf(opaque(200, 100, 40)), nearest)
    }

    @Test
    fun opaqueDataComesBackUnchangedWhenNotSmooth() {
        val values = intArrayOf(0, 1, 127, 128, 254, 255)
        val data =
            IntArray(values.size) {
                opaque(values[it], values[(it + 1) % values.size], values[(it + 2) % values.size])
            }
        val shader = compiled(Picture)
        shader.set("shift", 0f, 0f)
        shader.set("picture", imageBitmapOf(data, data.size, 1), smooth = false)

        assertContentEquals(data, drawn(data.size, 1) { fill(shader) })
    }

    @Test
    fun tenDrawsInOneFrameEachKeepTheirOwnColour() {
        val shader = compiled(Flat)

        val pixels =
            drawn(10, 1) {
                for (i in 0 until 10) {
                    shader.set("colour", i * 25 / 255f, (250 - i * 25) / 255f, i / 255f)
                    fill(shader, x = i, width = 1f)
                }
            }

        assertNear(IntArray(10) { opaque(it * 25, 250 - it * 25, it) }, pixels)
    }

    @Test
    fun aFloat4ArraySetFromOneFloatArrayArrivesInOrder() {
        val shader =
            compiled(
                """
                uniform float4 rows[42];
                half4 main(float2 p) {
                    for (int i = 0; i < 42; i++) {
                        if (i == int(p.x)) {
                            return p.y < 1.0 ? half4(rows[i].xyz, 1.0) : half4(rows[i].www, 1.0);
                        }
                    }
                    return half4(0.0);
                }
                """,
            )
        shader.set("rows", FloatArray(42 * 4) { it / 255f })

        val pixels = drawn(42, 2) { fill(shader) }

        assertNear(
            IntArray(42 * 2) {
                val row = it % 42 * 4
                if (it < 42) opaque(row, row + 1, row + 2) else opaque(row + 3, row + 3, row + 3)
            },
            pixels,
        )
    }

    @Test
    fun anImageSetAgainAfterItChangesShowsTheNewPixels() {
        val shader = compiled(Picture)
        shader.set("shift", 0f, 0f)
        val surface = PixelSurface(1, 1)

        val pixels =
            drawn(2, 1) {
                surface.pixels[0] = opaque(200, 0, 0)
                shader.set("picture", surface.commit(), smooth = false)
                fill(shader, x = 0, width = 1f)
                surface.pixels[0] = opaque(0, 200, 0)
                shader.set("picture", surface.commit(), smooth = false)
                fill(shader, x = 1, width = 1f)
            }

        assertNear(intArrayOf(opaque(200, 0, 0), opaque(0, 200, 0)), pixels)
    }

    @Test
    fun oneShaderReadsSevenImages() {
        val colours = IntArray(7) { opaque(30 * it, 200 - 20 * it, 10 + it) }
        val shader =
            compiled(
                """
                uniform shader a;
                uniform shader b;
                uniform shader c;
                uniform shader d;
                uniform shader e;
                uniform shader f;
                uniform shader g;
                half4 main(float2 p) {
                    float2 at = float2(0.5, 0.5);
                    if (p.x < 1.0) return a.eval(at);
                    if (p.x < 2.0) return b.eval(at);
                    if (p.x < 3.0) return c.eval(at);
                    if (p.x < 4.0) return d.eval(at);
                    if (p.x < 5.0) return e.eval(at);
                    if (p.x < 6.0) return f.eval(at);
                    return g.eval(at);
                }
                """,
            )
        listOf("a", "b", "c", "d", "e", "f", "g").forEachIndexed { i, name ->
            shader.set(name, imageBitmapOf(intArrayOf(colours[i]), 1, 1))
        }

        assertNear(colours, drawn(7, 1) { fill(shader) })
    }

    @Test
    fun verticesMultiplyTheShaderReadAtTheirTextureCoordinatesByTheirAlpha() {
        val shader =
            compiled(
                """
                half4 main(float2 p) {
                    return half4((p.x - 0.5) * 20.0 / 255.0, (p.y - 0.5) * 20.0 / 255.0, 0.8, 1.0);
                }
                """,
            )

        fun quad(left: Float, alpha: Float): Vertices {
            fun square(x: Float, y: Float) =
                listOf(Offset(x, y), Offset(x + 2, y), Offset(x + 2, y + 2), Offset(x, y + 2))
            return Vertices(
                VertexMode.Triangles,
                positions = square(left, 0f),
                textureCoordinates = square(5f, 3f),
                colors = List(4) { Color.White.copy(alpha = alpha) },
                indices = listOf(0, 1, 2, 0, 2, 3),
            )
        }

        val pixels =
            drawn(4, 2) {
                val paint = Paint().also { it.shader = shader.shader() }
                drawIntoCanvas {
                    it.drawVertices(quad(0f, 1f), BlendMode.Modulate, paint)
                    it.drawVertices(quad(2f, 128 / 255f), BlendMode.Modulate, paint)
                }
            }

        fun half(value: Int) = (value * 128 + 127) / 255
        assertNear(
            intArrayOf(
                opaque(100, 60, 204),
                opaque(120, 60, 204),
                opaque(half(100), half(60), half(204)),
                opaque(half(120), half(60), half(204)),
                opaque(100, 80, 204),
                opaque(120, 80, 204),
                opaque(half(100), half(80), half(204)),
                opaque(half(120), half(80), half(204)),
            ),
            pixels,
        )
    }

    @Test
    fun aBrokenSourceGivesNull() {
        compiled(Flat)

        assertNull(compilePixelShader("half4 main(float2 p) { return nothing; }"))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aShaderIsRememberedUnlessShadersAreOff() = runComposeUiTest {
        var pass by mutableStateOf(0)
        val on = mutableMapOf<Int, PixelShader?>()
        var off: PixelShader? = null
        var offCompositions = 0
        setContent {
            on[pass] = rememberPixelShader(Flat)
            CompositionLocalProvider(LocalPixelShaders provides false) {
                off = rememberPixelShader(Flat)
                offCompositions++
            }
        }
        waitForIdle()
        runOnIdle { pass = 1 }
        waitForIdle()

        assertNotNull(on[0])
        assertSame(on[0], on[1])
        assertTrue(offCompositions > 0, "the switched-off branch composed")
        assertNull(off)
    }
}
