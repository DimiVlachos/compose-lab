package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private fun jump(a: Color, b: Color): Float =
    maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)) * 255

class GlassesArtTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun aFullGlassHasNoHardBandDownItsMiddle() = runTest {
        for (dark in listOf(false, true)) {
            val art = assertNotNull(bakeGlassesArt(427f, 759f, 2f, dark))
            val l = art.layout
            art.glasses.forEachIndexed { band, sprite ->
                val pixels = sprite.full.toPixelMap()
                val s = sprite.fullScale
                val x = ((l.radius + 5) * s).roundToInt()
                val top = ((SpriteTop + l.bowlHeight * .14f) * s).roundToInt()
                val apart = (4 * s).roundToInt()
                var worst = 0f
                for (y in top + apart until top + (l.bowlHeight * .5f * s).roundToInt()) {
                    worst = max(worst, jump(pixels[x, y], pixels[x, y - apart]))
                }
                assertTrue(worst <= 14f, "glass $band, dark $dark: a jump of $worst")
            }
        }
    }

    @Test
    fun aFullGlassLooksUnlikeAnEmptyOneBelowTheWaterLine() = runTest {
        val art = assertNotNull(bakeGlassesArt(427f, 759f, 2f, false))
        val l = art.layout
        val warm = assertNotNull(GlassPreset.Warm.db)
        art.glasses.forEachIndexed { band, sprite ->
            val s = sprite.fullScale
            val x = ((l.radius + 5 + 8) * s).roundToInt()
            val y = ((SpriteTop + l.levelY(warm[band].toFloat()) + 15) * s).roundToInt()
            val apart = jump(sprite.full.toPixelMap()[x, y], sprite.empty.toPixelMap()[x, y])
            assertTrue(apart > 8f, "glass $band differs by $apart")
        }
    }

    @Test
    fun theSceneIsOpaqueSoThatNothingNeedBeDrawnUnderIt() = runTest {
        for (dark in listOf(false, true)) {
            val scene = assertNotNull(bakeGlassesArt(361f, 701f, 1.3f, dark)).scene.toPixelMap()
            for (y in 0 until scene.height) {
                for (x in 0 until scene.width) assertEquals(1f, scene[x, y].alpha, "$x, $y")
            }
        }
    }

    @Test
    fun theShineIsClearUnderItsLastRow() = runTest {
        for ((width, height) in listOf(427f to 759f, 360f to 640f, 800f to 270f)) {
            val art = assertNotNull(bakeGlassesArt(width, height, 1.5f, true))
            for (sprite in art.glasses) {
                val shine = sprite.shine.toPixelMap()
                assertTrue(sprite.shineRows < shine.height, "$width x $height")
                for (y in sprite.shineRows until shine.height) {
                    for (x in 0 until shine.width) assertEquals(0f, shine[x, y].alpha, "$x, $y")
                }
            }
        }
    }

    @Test
    fun aStageWithNoRoomBakesNothing() = runTest {
        assertNull(bakeGlassesArt(0f, 0f, 2f, false))
        assertNull(bakeGlassesArt(100f, 100f, 2f, false))
    }
}
