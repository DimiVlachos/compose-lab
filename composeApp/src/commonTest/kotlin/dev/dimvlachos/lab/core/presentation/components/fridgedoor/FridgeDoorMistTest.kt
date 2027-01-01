package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Side = 256
private const val Across = MistColumns + 1
private const val White = 0xffffff

private class Misty(override val angle: Float, override val mist: Float) : FridgeDoorPose {
    override val pull = 0f
    override val seal = 0f
    override val light = 1f
    override val fall = 1.4f
    override val mistTime = 2f
}

@OptIn(ExperimentalTestApi::class)
class FridgeDoorMistTest {
    private val sizes = listOf(411f to 790f, 360f to 640f, 640f to 270f, 780f to 270f)

    @Test
    fun theTileRepeatsWithoutASeam() {
        val tile = mistTile()
        fun at(x: Int, y: Int) = tile[y * Side + x]

        var inner = 0f
        var across = 0f
        var down = 0f
        for (i in 0 until Side) {
            for (j in 0 until Side - 1) {
                inner = maxOf(inner, abs(at(j + 1, i) - at(j, i)), abs(at(i, j + 1) - at(i, j)))
            }
            across = maxOf(across, abs(at(0, i) - at(Side - 1, i)))
            down = maxOf(down, abs(at(i, 0) - at(i, Side - 1)))
        }

        assertTrue(across <= inner * 1.1f, "across $across, inside $inner")
        assertTrue(down <= inner * 1.1f, "down $down, inside $inner")
        assertTrue(tile.all { it in 0f..1f })
        assertTrue(tile.max() > .9f && tile.min() < .1f)
    }

    @Test
    fun thereIsNoMistWhenTheDoorIsShut() {
        val shape = FridgeDoorMistShape(411f, 790f)

        shape.shape(gap = 411f, amount = 0f, time = 3f, fall = 0f, tint = White)

        assertTrue(shape.curtain.colours.all { it ushr 24 == 0 })
        assertTrue(shape.pool.colours.all { it ushr 24 == 0 })
    }

    @Test
    fun noEdgeOfAMeshCutsTheMistInsideTheStage() {
        for ((width, height) in sizes) {
            val layout = FridgeDoorLayout(width, height)
            val shape = FridgeDoorMistShape(width, height)
            for (angle in floatArrayOf(3f, 10f, 30f, 64f)) {
                for (time in floatArrayOf(0f, 1.3f, 7.7f, 40f)) {
                    for (fall in floatArrayOf(.1f, .8f, 1.4f)) {
                        val gap = layout.screenX(layout.doorWidth, angle)
                        shape.shape(gap, amount = 1f, time = time, fall = fall, tint = White)
                        val where = "$width x $height at $angle, $time, $fall"

                        with(shape.curtain) {
                            assertEquals(0f, positions[1], .01f)
                            assertEquals(height, positions[positions.size - 1], .01f)
                            for (i in colours.indices step Across) {
                                assertTrue(colours[i] ushr 24 <= 2, "left, $where")
                                assertTrue(colours[i + MistColumns] ushr 24 <= 2, "right, $where")
                            }
                        }
                        with(shape.pool) {
                            assertEquals(0f, positions[0], .01f)
                            assertEquals(height, positions[positions.size - 1], .01f)
                            for (i in 0..MistColumns) {
                                assertTrue(colours[i] ushr 24 <= 2, "top, $where")
                            }
                            for (i in MistColumns until colours.size step Across) {
                                assertTrue(colours[i] ushr 24 <= 2, "side, $where")
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aWideShortStageStaysFinite() {
        val shape = FridgeDoorMistShape(640f, 270f)

        shape.shape(gap = 120f, amount = 1f, time = 3600f, fall = 1.4f, tint = White)

        for (mesh in listOf(shape.curtain, shape.pool)) {
            assertTrue(mesh.positions.all { it.isFinite() })
            assertTrue(mesh.texels.all { it.isFinite() })
        }
        assertTrue(shape.curtain.colours.any { it ushr 24 > 40 })
    }

    @Test
    fun theMistShowsInTheGapAndNowhereWhenThereIsNone() = runComposeUiTest {
        var pose by mutableStateOf(Misty(angle = 30f, mist = 1f))
        val tile = fridgeMistImage()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(
                    Modifier.size(411.dp, 740.dp)
                        .testTag("mist")
                        .fridgeMist(FridgeDoorColors.Light, pose) { tile }
                        .background(Color.Black),
                )
            }
        }
        val layout = FridgeDoorLayout(411f, 740f)
        val gap = layout.screenX(layout.doorWidth, 30f).toInt()

        val misty = onNodeWithTag("mist").captureToImage().toPixelMap()

        assertTrue(misty.brightest(gap - 40 until gap + 40, 200 until 740) > .2f)
        assertEquals(0f, misty.brightest(390 until 411, 0 until 200))

        pose = Misty(angle = 30f, mist = 0f)
        val clear = onNodeWithTag("mist").captureToImage().toPixelMap()

        assertEquals(0f, clear.brightest(0 until 411, 0 until 740))
    }

    private fun PixelMap.brightest(across: IntRange, down: IntRange): Float {
        var most = 0f
        for (y in down) for (x in across) most = maxOf(most, this[x, y].red)
        return most
    }
}
