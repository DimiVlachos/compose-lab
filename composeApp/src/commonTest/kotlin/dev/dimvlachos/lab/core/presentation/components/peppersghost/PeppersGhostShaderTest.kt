package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val Width = 107
private const val Height = 150
private const val Scale = .25f

private val Small = tallGhostLayout(Width / Scale, Height / Scale)

private val Lifts = listOf(0f, .24f, .532f, .72f, .85f, 1f)

private fun settled(p: Float, wipe: Float = 1f, to: Velvet = Velvet.Moss) =
    ghostScene(p, phiOf(p) / 2, ChairPlace.Home, Velvet.Moss, to, wipe)

class PeppersGhostShaderTest {
    init {
        registerComposeGraphics()
    }

    private fun compiled(): PixelShader =
        assertNotNull(compilePixelShader(PeppersGhostShaderSource), "the shader compiles")

    private fun PixelShader.frame(art: GhostArt, scene: GhostScene, dark: Boolean): IntArray {
        val image = ImageBitmap(Width, Height)
        CanvasDrawScope().draw(
            Density(Scale),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(Width.toFloat(), Height.toFloat()),
        ) {
            drawGhostShader(this@frame, art, Small, scene, dark)
        }
        return IntArray(Width * Height).also { image.readPixels(it) }
    }

    private fun channel(pixel: Int, c: Int) = pixel shr (16 - 8 * c) and 255

    private fun matches(art: GhostArt, shader: PixelShader, scene: GhostScene, dark: Boolean) {
        val reference = GhostReference(art)
        val frame = shader.frame(art, scene, dark)
        for (row in 0 until 8) {
            for (column in 0 until 5) {
                val x = 10 + column * 21
                val y = 8 + row * 19
                val expected = reference.colour(Small, scene, dark, x, y, Scale)
                val actual = IntArray(3) { channel(frame[y * Width + x], it) }
                for (c in 0 until 3) {
                    assertTrue(
                        abs(expected[c] - actual[c]) <= 4,
                        "phi ${scene.phi} dark $dark at $x, $y: ${actual.toList()}, " +
                            "not ${expected.toList()}",
                    )
                }
            }
        }
    }

    @Test
    fun theShaderMatchesTheSameSceneWorkedOutInKotlin() = runTest {
        val art = loadGhostArt()
        val shader = compiled()
        for (p in Lifts) {
            matches(art, shader, settled(p), dark = false)
        }
        matches(art, shader, settled(.532f), dark = true)
        matches(art, shader, settled(1f, wipe = .5f, to = Velvet.Rust), dark = false)
    }

    @Test
    fun theShaderFollowsALaggingGlassAndAMovedChair() = runTest {
        val art = loadGhostArt()
        val shader = compiled()
        matches(art, shader, LaggingGlass, dark = false)
        matches(art, shader, MovedChair, dark = false)
    }

    @Test
    fun theGhostNeverDarkensTheRoom() = runTest {
        val art = loadGhostArt()
        val shader = compiled()
        for (p in Lifts) {
            val scene = settled(p)
            val with = shader.frame(art, scene, dark = false)
            val without = shader.frame(art, scene.copy(ghost = 0f), dark = false)
            for (i in with.indices) {
                for (c in 0 until 3) {
                    assertTrue(
                        channel(with[i], c) >= channel(without[i], c),
                        "p $p pixel ${i % Width}, ${i / Width}",
                    )
                }
            }
        }
    }

    @Test
    fun aLiftSweptFromEndToEndHasNoJump() = runTest {
        val art = loadGhostArt()
        val shader = compiled()
        var before = shader.frame(art, settled(0f), dark = false)
        for (step in 1..200) {
            val after = shader.frame(art, settled(step / 200f), dark = false)
            var moved = 0L
            for (i in after.indices) {
                for (c in 0 until 3) moved += abs(channel(after[i], c) - channel(before[i], c))
            }
            val mean = moved / (after.size * 3f)
            assertTrue(mean <= 12f, "p ${step / 200f}: $mean")
            before = after
        }
    }
}
