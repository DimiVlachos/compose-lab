package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PeppersGhostHeroTest {
    @Test
    fun aDenseScreenDrawsTheSimpleHeroSmallerAndOverTheSamePixels() = runComposeUiTest {
        registerComposeGraphics()
        var density by mutableStateOf(1f)
        var drawn = Size.Zero
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(density)) {
                Box(Modifier.testTag("stage").background(Color.Black).padding(2.dp)) {
                    Box(
                        Modifier.requiredSize(90.dp, 61.dp).cappedPixels().drawBehind {
                            drawn = size
                            drawRect(Color.Red)
                        },
                    )
                }
            }
        }
        // Pixels a dp, and what the 90 x 61 dp hero is then drawn at.
        val cases =
            listOf(
                4f to Size(240f, 163f),
                3f to Size(240f, 163f),
                8f / 3 to Size(240f, 163f),
                2f to Size(180f, 122f),
            )
        for ((screen, expected) in cases) {
            runOnIdle { density = screen }
            waitForIdle()
            assertEquals(expected, drawn, "at $screen")
            val frame = onNodeWithTag("stage").captureToImage().toPixelMap()
            val edge = (2 * screen).toInt()
            val right = frame.width - edge - 1
            val bottom = frame.height - edge - 1
            for ((x, y) in listOf(edge to edge, right to edge, edge to bottom, right to bottom)) {
                assertEquals(Color.Red, frame[x, y], "at $screen, inside $x, $y")
            }
            val outside =
                listOf(
                    edge - 1 to edge,
                    right + 1 to edge,
                    edge to edge - 1,
                    edge to bottom + 1,
                )
            for ((x, y) in outside) {
                assertEquals(Color.Black, frame[x, y], "at $screen, outside $x, $y")
            }
        }
    }
}
