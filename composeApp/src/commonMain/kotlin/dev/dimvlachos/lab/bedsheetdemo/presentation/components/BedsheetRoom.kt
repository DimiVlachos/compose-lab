package dev.dimvlachos.lab.bedsheetdemo.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetLoom
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetState
import dev.dimvlachos.lab.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val Highest = 22f

@Stable
internal class PageLines {
    private val texts = mutableStateMapOf<String, List<Pair<Float, Float>>>()

    fun put(text: String, lines: List<Pair<Float, Float>>) {
        if (texts[text] != lines) texts[text] = lines
    }

    fun remove(text: String) {
        texts.remove(text)
    }

    // The page is two columns in landscape: out of one column's line can be into the other's.
    fun stop(open: Float): Float {
        var stop = open
        while (true) {
            val top =
                texts.values
                    .flatten()
                    .filter { (top, foot) -> stop > top && stop < foot }
                    .minOfOrNull { it.first }
            if (top == null || open - top > Highest) return stop
            stop = top
        }
    }
}

@Stable
internal class BedsheetRoom {
    val sheet = BedsheetState()
    val loom = BedsheetLoom()
    val lines = PageLines()
    val booking = BookingState()
    var saved by mutableStateOf(false)
    var day: ImageBitmap? by mutableStateOf(null)
        private set

    var night: ImageBitmap? by mutableStateOf(null)
        private set

    suspend fun loadPhotos() {
        if (day != null && night != null) return
        val (light, dark) =
            withContext(Dispatchers.Default) { read("room-day.jpg") to read("room-night.jpg") }
        day = light
        night = dark
    }

    private suspend fun read(name: String): ImageBitmap =
        Res.readBytes("files/bedsheet/$name").decodeToImageBitmap().also { it.prepareToDraw() }
}

@Composable
internal fun rememberBedsheetRoom(): BedsheetRoom {
    val run = remember { KeptRoom.take() }
    DisposableEffect(run) { onDispose { KeptRoom.release(run) } }
    return run.room
}

// Watch starts the demo afresh, and the linen would be woven again, so the next run takes over the
// room. Watch disposes the old run just as leaving does, but only after the new one has taken it,
// so the one that lets it go is the last to have taken it.
private object KeptRoom {
    class Run(val room: BedsheetRoom, val number: Int)

    private var kept: BedsheetRoom? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: BedsheetRoom().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}
