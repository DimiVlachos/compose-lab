package dev.dimvlachos.lab.core.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation

/**
 * A camera that shows one solid [color] frame while it runs (none while it is still [starting]), or
 * throws [failure] instead; [nobodyThere], its frames come with a mask that keeps nothing. While it
 * runs it can [breakDown], or [dropOut] and [recover]. Counts how often it was started and how many
 * runs are live.
 */
internal class FakeMirrorCamera(
    private val color: Color = Color.Magenta,
    private val failure: Throwable? = null,
    private val starting: Boolean = false,
    private val nobodyThere: Boolean = false,
) : MirrorCamera {
    private val painter = MirrorFramePainter()
    private val broken = CompletableDeferred<Throwable>()
    var starts = 0
        private set

    var running = 0
        private set

    override val mirror = painter
    override val showing: Boolean
        get() = painter.hasFrame

    override var droppedOut by mutableStateOf(false)
        private set

    override fun forget() = painter.show(null)

    var outOfRecents = false
        private set

    override fun keepOutOfRecents(keep: Boolean) {
        outOfRecents = keep
    }

    fun breakDown() {
        broken.complete(IllegalStateException("broke down"))
    }

    fun dropOut() {
        droppedOut = true
    }

    fun recover() {
        droppedOut = false
    }

    override suspend fun run() {
        starts++
        failure?.let { throw it }
        running++
        val gate = FrameGate(painter)
        try {
            if (starting) awaitCancellation()
            val image = ImageBitmap(4, 4)
            Canvas(image)
                .drawRect(0f, 0f, 4f, 4f, Paint().apply { color = this@FakeMirrorCamera.color })
            val mask = if (nobodyThere) ImageBitmap(4, 4) else null
            gate.offer(
                CameraFrame(image, width = 4, height = 4, rotationDegrees = 0, mask = mask),
            )
            // As the real one: the next frame after a dropout ends it.
            droppedOut = false
            throw broken.await()
        } finally {
            gate.close()
            // Stopped, it keeps its last frame, as the real one does.
            running--
        }
    }
}
