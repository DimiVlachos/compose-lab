package dev.dimvlachos.lab.core.camera

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class FrameGateTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val painter = MirrorFramePainter()
    private val gate = FrameGate(painter)

    private fun frame(): CameraFrame {
        val image = ImageBitmap(1, 1)
        Canvas(image).drawRect(0f, 0f, 1f, 1f, Paint().apply { color = Color.Magenta })
        return CameraFrame(image, width = 1, height = 1, rotationDegrees = 0)
    }

    private fun MirrorFramePainter.paints(): Boolean {
        val target = ImageBitmap(2, 2)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), Size(2f, 2f)) {
            with(this@paints) { draw(size) }
        }
        return target.toPixelMap()[1, 1].alpha > 0f
    }

    @Test
    fun anOpenGateShowsTheFrame() {
        assertFalse(gate.closed)
        assertTrue(gate.offer(frame()))
        assertTrue(painter.hasFrame)
        assertTrue(painter.paints())
    }

    @Test
    fun aClosedGateLetsNothingInButKeepsTheLastFrame() = runTest {
        gate.offer(frame())
        val size = painter.intrinsicSize
        gate.close()

        assertTrue(gate.closed)
        val image = ImageBitmap(3, 3)
        assertFalse(gate.offer(CameraFrame(image, width = 3, height = 3, rotationDegrees = 0)))
        assertTrue(painter.paints())
        assertEquals(size, painter.intrinsicSize)
    }

    @Test
    fun aFrameStillOnItsWayCannotShowAfterItWasForgotten() = runTest {
        gate.offer(frame())
        gate.close()
        painter.show(null)

        assertFalse(gate.offer(frame()))
        assertFalse(painter.hasFrame)
        assertFalse(painter.paints())
    }

    @Test
    fun closingTwiceIsFine() = runTest {
        repeat(2) { gate.close() }
        assertTrue(gate.closed)
        assertFalse(gate.offer(frame()))
    }

    @Test
    fun oneRunsClosedGateLeavesTheNextRunsOpen() = runTest {
        gate.close()
        val next = FrameGate(painter)
        assertFalse(gate.offer(frame()))
        assertTrue(next.offer(frame()))
        assertTrue(painter.paints())
    }

    @Test
    fun aCancelledRunStillCloses() = runTest {
        val run = launch {
            try {
                awaitCancellation()
            } finally {
                gate.close()
            }
        }
        testScheduler.runCurrent()
        run.cancel()
        run.join()
        assertTrue(gate.closed)
    }

    // Probabilistic: it can miss a race, not prove there is none.
    @Test
    fun noFrameOutlivesACloseHoweverTheyRace() = runTest {
        val frame = frame()
        withContext(Dispatchers.Default) {
            repeat(2_000) { round ->
                val painter = MirrorFramePainter()
                val gate = FrameGate(painter)
                val offers = List(4) { launch { repeat(100) { gate.offer(frame) } } }
                var letGo = false
                // Undispatched: cancelled before it began, a run would never reach its gate.
                val run =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            awaitCancellation()
                        } finally {
                            gate.close()
                            letGo = true
                        }
                    }
                while (!painter.hasFrame) yield()
                run.cancelAndJoin()
                painter.show(null)
                offers.joinAll()
                assertTrue(letGo, "a cancelled run got no further than its gate in round $round")
                assertFalse(painter.hasFrame, "a frame came after the close in round $round")
                assertFalse(painter.paints(), "a frame is painted after the close in round $round")
            }
        }
    }

    @Test
    fun aDropoutLastsUntilAFrameReceivedAfterIt() {
        val dropout = CameraDropout()
        assertFalse(dropout.isOut)

        val inFlight = dropout.mark()
        dropout.lost()
        assertTrue(dropout.isOut)
        dropout.recovered(inFlight)
        assertTrue(dropout.isOut, "a frame already on its way says nothing about the camera now")

        dropout.recovered(dropout.mark())
        assertFalse(dropout.isOut)
    }

    @Test
    fun aSecondDropoutNeedsAFrameOfItsOwn() {
        val dropout = CameraDropout()
        dropout.lost()
        val between = dropout.mark()
        dropout.lost()
        dropout.recovered(between)
        assertTrue(dropout.isOut)
        dropout.recovered(dropout.mark())
        assertFalse(dropout.isOut)
    }
}
