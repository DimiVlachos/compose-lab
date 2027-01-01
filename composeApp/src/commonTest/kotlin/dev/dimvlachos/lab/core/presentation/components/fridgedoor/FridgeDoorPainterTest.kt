package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue

private const val Width = 200
private const val Height = 400
private val Behind = Color.Magenta

private class Posed(
    override val angle: Float,
    override val seal: Float,
    override val pull: Float = 0f,
    override val light: Float = 0f,
) : FridgeDoorPose

@OptIn(ExperimentalTestApi::class)
class FridgeDoorPainterTest {
    private val colors = FridgeDoorColors.Light

    @Test
    fun atZeroDegreesThePageIsDrawnUnchanged() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Row {
                    Stage("plain") { Box(Modifier.fillMaxSize().fridgeDoorPage(colors)) { Bars() } }
                    Stage("door") { Door(Posed(angle = 0f, seal = 1f)) { Bars() } }
                }
            }
        }

        val plain = pixels("plain")
        val door = pixels("door")

        var worst = 0f
        for (y in 0 until Height) {
            for (x in 8 until Width) {
                worst = maxOf(worst, difference(plain[x, y], door[x, y]))
            }
        }
        assertTrue(worst <= 1.5f / 255f, "differs by ${worst * 255f}")
    }

    @Test
    fun noGapOpensBetweenThePageTheEdgeAndTheGasket() = runComposeUiTest {
        var pose by mutableStateOf(Posed(0f, 1f))
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Stage("door") { Door(pose) {} }
            }
        }
        val layout = FridgeDoorLayout(Width.toFloat(), Height.toFloat())

        for (angle in floatArrayOf(1f, 10f, 30f, 64f)) {
            for (seal in floatArrayOf(1f, 0f)) {
                pose = Posed(angle, seal)
                val drawn = pixels("door")
                val front = layout.screenX(layout.doorWidth - .4f, angle)
                val back = layout.screenX(layout.doorWidth - .4f, angle, DoorDepth)
                val free = min(min(front, back), layout.screenX(layout.doorWidth, angle))
                val from = if (seal == 1f) 0 else ceil(free).toInt() + 1

                for (x in from until Width) {
                    assertTrue(!drawn[x, Height / 2].isBehind(), "a gap at $x, $angle, seal $seal")
                }
                if (seal == 0f) {
                    val before = floor(free).toInt() - 1
                    assertTrue(drawn[before, Height / 2].isBehind(), "too far left at $angle")
                }
            }
        }
    }

    @Test
    fun theFreeCornersAreRound() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Stage("door") { Door(Posed(angle = 0f, seal = 0f)) {} }
            }
        }

        val drawn = pixels("door")

        assertTrue(drawn[9, 0].isBehind(), "${drawn[9, 0]}")
        assertTrue(drawn[9, Height - 1].isBehind(), "${drawn[9, Height - 1]}")
        assertTrue(!drawn[9, Height / 2].isBehind(), "${drawn[9, Height / 2]}")
        assertTrue(!drawn[30, 0].isBehind(), "${drawn[30, 0]}")
    }

    @Composable
    private fun Stage(tag: String, content: @Composable () -> Unit) {
        Box(Modifier.size(Width.dp, Height.dp).testTag(tag).background(Behind)) { content() }
    }

    @Composable
    private fun Door(pose: FridgeDoorPose, content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().fridgeDoor(colors, pose)) {
            Box(Modifier.fillMaxSize().fridgeDoorPage(colors)) { content() }
        }
    }

    @Composable
    private fun Bars() {
        Box(
            Modifier.fillMaxSize().drawBehind {
                for (i in 0 until 40) {
                    drawRect(
                        if (i % 2 == 0) Color.Black else Color.White,
                        Offset(i * 5f, 100f + i),
                        Size(3f, 120f),
                    )
                }
            },
        )
    }

    private fun ComposeUiTest.pixels(tag: String): PixelMap =
        onNodeWithTag(tag).captureToImage().toPixelMap()

    private fun Color.isBehind(): Boolean = red > .8f && blue > .8f && green < .2f

    private fun difference(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))
}
