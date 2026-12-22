package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SnowSceneTest {
    init {
        registerComposeGraphics()
    }

    private fun SnowScene.drawn(width: Int, height: Int): IntArray {
        val image = ImageBitmap(width, height)
        CanvasDrawScope().draw(
            Density(2f),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(width.toFloat(), height.toFloat()),
        ) {
            drawRect(Color.Black)
            drawGround(Offset.Zero)
        }
        return IntArray(width * height).also { image.readPixels(it) }
    }

    @Test
    fun aGroundPartWayInShowsNoSquareWhereItsPatchesAre() {
        val state = SnowFootprintsState(testNames, random = Random(7))
        state.layout(427f, 844f)
        val bake = bakeSnowGround(checkNotNull(state.town), SnowFootprintsColors.Light)
        val ground = SnowGround(bake)
        repeat(90) {
            state.advance(1f / 90f)
            ground.update(state, 1f / 90f)
        }
        assertTrue(ground.patches.isNotEmpty())
        val patched = SnowScene(state).also { it.ground = ground }
        val bare = SnowScene(state).also { it.ground = SnowGround(bake) }
        patched.arrival = Animatable(.5f)
        bare.arrival = Animatable(.5f)

        val with = patched.drawn(bake.width, bake.height)
        val without = bare.drawn(bake.width, bake.height)

        var unchanged = 0
        for (patch in ground.patches) {
            for (j in 0 until SnowPatchSize) {
                for (i in 0 until SnowPatchSize) {
                    val x = patch.left + i
                    val y = patch.top + j
                    if (x >= bake.width || y >= bake.height) continue
                    val at = y * bake.width + x
                    val own = patch.pixels[(j + 1) * (SnowPatchSize + 2) + i + 1]
                    if (own != bake.plain[at]) continue
                    unchanged++
                    assertEquals(without[at], with[at], "at $x $y")
                }
            }
        }
        assertTrue(unchanged > 0)
    }
}
