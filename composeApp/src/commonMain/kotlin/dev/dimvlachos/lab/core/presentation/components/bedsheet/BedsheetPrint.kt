package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred

// Recorded only in the draw that follows an ask: a recording made earlier could be in the size or
// theme it had before.
@Stable
internal class BedsheetPrint(private val layer: GraphicsLayer) {
    // None where one could not be made, so that a stale one is never shown.
    var image: ImageBitmap? by mutableStateOf(null)
        private set

    private var asked by mutableIntStateOf(0)
    private var taken = 0
    private var waiting: CompletableDeferred<Unit>? = null

    suspend fun take() {
        val done = waiting ?: CompletableDeferred<Unit>().also { waiting = it }
        asked++
        done.await()
        // The wait can end in the middle of a draw, which records a changed layer inside an
        // unchanged one only after all the rest.
        withFrameNanos {}
        image =
            try {
                layer.toImageBitmap().also {
                    it.freeze()
                    // The host that renders previews gives a picture with nothing in it: this
                    // throws there, before anything draws it.
                    it.prepareToDraw()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: Exception) {
                null
            }
    }

    fun ContentDrawScope.drawAndTake(show: Boolean) {
        val ask = asked
        if (ask == taken) {
            if (show) drawContent()
            return
        }
        layer.record { this@drawAndTake.drawContent() }
        if (show) drawLayer(layer)
        taken = ask
        waiting?.complete(Unit)
        waiting = null
    }
}
