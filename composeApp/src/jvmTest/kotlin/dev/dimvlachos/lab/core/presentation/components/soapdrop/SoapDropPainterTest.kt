package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.SoapDropColors
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.math.min
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

// Writes the canvas in the poses of the reference screenshots into build/soapdrop, to be compared
// by eye. The chips' faces and the words are the overlay's, so they are not in these.
class SoapDropPainterTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val themes = listOf(SoapDropColors.Light, SoapDropColors.Dark)

    private fun render(
        state: SoapDropState,
        painter: SoapDropPainter,
        colours: SoapDropColors,
        wide: Boolean,
    ): ImageBitmap {
        val picture = runBlocking { readSoapPicture(wide) }
        val bitmap = ImageBitmap((state.width * 2).toInt(), (state.height * 2).toInt())
        CanvasDrawScope().draw(
            Density(2f),
            LayoutDirection.Ltr,
            Canvas(bitmap),
            Size(state.width * 2, state.height * 2),
        ) {
            with(painter) { draw(state, picture, pictureHorizon(wide), colours, 1f) }
        }
        return bitmap
    }

    private fun poses(
        width: Float,
        height: Float,
        tap: Pair<Float, Float>,
        second: Pair<Float, Float>,
    ) =
        listOf(
            "rest" to testState(width, height),
            "opening" to
                testState(width, height).also {
                    it.toggle(tap.first, tap.second)
                    it.run(.14f, rate = 100)
                },
            "leaving" to
                testState(width, height).also {
                    it.toggle(tap.first, tap.second)
                    it.run(.25f, rate = 100)
                },
            "hidden" to
                testState(width, height).also {
                    it.toggle(tap.first, tap.second)
                    it.run(3f, rate = 100)
                },
            "closing" to
                testState(width, height).also {
                    it.toggle(tap.first, tap.second)
                    it.run(3f, rate = 100)
                    it.toggle(second.first, second.second)
                    it.run(.48f, rate = 100)
                },
        )

    @Test
    fun `the poses of the reference screenshots are written`() {
        val folder = File("build/soapdrop").apply { mkdirs() }
        val sizes =
            listOf(
                Triple("", 411f to 803f, (205f to 350f) to (290f to 260f)),
                Triple("wide-", 780f to 270f, (351f to 121f) to (500f to 100f)),
            )
        for ((prefix, size, taps) in sizes) {
            val wide = isWidePicture(size.first, size.second)
            for (colours in themes) {
                val theme = if (colours.night) "dark" else "light"
                val painter = SoapDropPainter()
                for ((name, state) in poses(size.first, size.second, taps.first, taps.second)) {
                    val bitmap = render(state, painter, colours, wide)
                    assertTrue(
                        ImageIO.write(
                            bitmap.toAwtImage(),
                            "png",
                            File(folder, "$prefix$name-$theme.png"),
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun `the film leaves no gap between its triangles`() {
        val state = testState()
        state.toggle(205f, 350f)
        state.run(.2f)
        state.toggle(205f, 350f)
        state.toggle(320f, 600f)
        state.run(.1f)
        val meshes = SoapMeshes(411f, 803f).also { it.fill(state) }

        for (mesh in
            listOf(meshes.film!!, SoapMeshes(411f, 803f).also { it.fill(testState()) }.film!!)) {
            val bitmap = ImageBitmap(411, 803)
            val white = Paint().apply { color = Color.White }
            drawTriangles(
                Canvas(bitmap),
                mesh.positions,
                null,
                mesh.colours,
                mesh.vertices,
                mesh.indices,
                mesh.indices.size,
                white,
            )
            val pixels = bitmap.toPixelMap()
            var gaps = 0
            for (y in 0 until 803) {
                for (x in 0 until 411) {
                    val clear = state.holes.none { hypot(x - it.x, y - it.y) < it.radius + 70f }
                    if (clear && pixels[x, y].alpha < .99f) gaps++
                }
            }
            assertTrue(gaps == 0, "$gaps pixels outside the holes have no film")
        }
    }

    @Test
    fun `white words read on the film in both themes`() {
        val state = testState()
        val words =
            testHomes(411f, 803f).withIndex().filter { (index, _) -> !SoapPieces.isChip(index) }
        for (colours in themes) {
            val pixels = render(state, SoapDropPainter(), colours, wide = false).toPixelMap()
            var worst = 21f
            for ((_, home) in words) {
                for (y in (home!!.top * 2).toInt() until (home.bottom * 2).toInt() step 2) {
                    for (x in (home.left * 2).toInt() until (home.right * 2).toInt() step 2) {
                        val behind = pixels[x, y].luminance()
                        worst = min(worst, (colours.text.luminance() + .05f) / (behind + .05f))
                    }
                }
            }
            assertTrue(worst >= 4.5f, "$worst to 1 in ${if (colours.night) "dark" else "light"}")
        }
    }
}
