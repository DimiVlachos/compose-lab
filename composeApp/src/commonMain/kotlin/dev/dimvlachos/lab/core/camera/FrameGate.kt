package dev.dimvlachos.lab.core.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.concurrent.Volatile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// One per run. The check and the show are one step under the lock: apart, a frame on the camera's
// thread could pass the check, and show after the run has ended.
internal class FrameGate(private val painter: MirrorFramePainter) {
    private val lock = Mutex()

    @Volatile
    var closed = false
        private set

    fun offer(frame: CameraFrame): Boolean {
        // The camera's thread never waits: a frame that comes while the gate closes is not wanted.
        if (!lock.tryLock()) return false
        return try {
            if (closed) return false
            painter.show(frame)
            true
        } finally {
            lock.unlock()
        }
    }

    // Not cancellable: it is called as a cancelled run ends, with the camera still to be let go.
    suspend fun close() = withContext(NonCancellable) { lock.withLock { closed = true } }
}

// Two counts, each written by one thread only, so a loss on the main thread is never undone by a
// frame the camera's thread is finishing.
internal class CameraDropout {
    private var losses by mutableIntStateOf(0)
    private var madeUpFor by mutableIntStateOf(0)

    val isOut: Boolean
        get() = madeUpFor != losses

    fun lost() {
        losses++
    }

    fun mark(): Int = losses

    fun recovered(mark: Int) {
        madeUpFor = mark
    }
}
