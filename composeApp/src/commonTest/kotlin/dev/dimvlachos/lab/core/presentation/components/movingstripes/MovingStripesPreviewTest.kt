package dev.dimvlachos.lab.core.presentation.components.movingstripes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class MovingStripesPreviewTest {
    private class Flat(private val color: String) : MovingStripesClip {
        override fun backdrop(g: Canvas2D, w: Float, h: Float) {
            g.fillStyle = color
            g.fillRect(0f, 0f, w, h)
        }

        override fun moment(g: Canvas2D, w: Float, h: Float, phase: Float) {}
    }

    private fun MovingStripesState.pictureIsBlue(): Boolean {
        val rest = weave?.rest ?: return false
        val pixel = IntArray(1)
        rest.readPixels(pixel, width = 1, height = 1)
        return pixel[0] and 0xFF > 200
    }

    @Test
    fun anotherClipAtTheSameSizeIsWovenAfresh() = runComposeUiTest {
        val state = MovingStripesState()
        val grid = StripeGrid(widthPx = 360, stageHeightPx = 640, density = 1f)
        var clip by mutableStateOf(Flat("#ff0000"))
        setContent {
            MovingStripesPreview(
                state = state,
                clip = clip,
                grid = grid,
                dark = false,
                onTouch = {},
                reducedMotion = false,
            )
        }
        waitUntil(timeoutMillis = 10_000) { state.weave != null }
        clip = Flat("#0000ff")
        waitUntil(timeoutMillis = 10_000) { state.pictureIsBlue() }
    }
}
