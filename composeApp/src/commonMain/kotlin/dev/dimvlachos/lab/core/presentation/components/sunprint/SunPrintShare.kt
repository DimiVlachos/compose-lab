package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.touchlab.kermit.Logger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val log = Logger.withTag("SunPrint")

internal interface PictureSharing {
    val folder: PictureFolder

    suspend fun encode(picture: SharedPicture): ByteArray

    // [closed] is called once the sheet has gone; a sheet that cannot open throws instead.
    fun open(name: String, closed: () -> Unit)
}

@Composable internal expect fun rememberPictureSharing(): PictureSharing

internal class PrintShare(
    private val sharing: PictureSharing,
    private val scope: CoroutineScope,
    private val failed: () -> Unit,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val awaitShown: suspend () -> Unit = {},
) {
    var waiting by mutableStateOf(false)
        private set

    private var bake: (suspend () -> ByteArray)? = null
    private var png: ByteArray? = null
    private var baking: Job? = null
    private var sending: Job? = null
    private var sheetOpen = false

    fun clearOld() {
        scope.launch {
            try {
                withContext(worker) { sharing.folder.clearOld(now()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.w(e) { "Couldn't clear old pictures" }
            }
        }
    }

    fun landed(bake: suspend () -> ByteArray) {
        this.bake = bake
        baking?.cancel()
        png = null
        start()
    }

    fun tap() {
        if (sheetOpen || waiting) return
        val ready = png
        if (ready != null) {
            send(ready)
        } else {
            waiting = true
            if (baking?.isActive != true) start()
        }
    }

    fun drop() {
        baking?.cancel()
        sending?.cancel()
        bake = null
        png = null
        waiting = false
    }

    private fun start() {
        val make = bake ?: return
        baking = scope.launch {
            try {
                val bytes = withContext(worker) { make() }
                png = bytes
                if (waiting) {
                    waiting = false
                    send(bytes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.w(e) { "Couldn't make the picture" }
                if (waiting) {
                    waiting = false
                    failed()
                }
            }
        }
    }

    private fun send(bytes: ByteArray) {
        // Taken before the write, so that a second tap cannot slip in while it runs.
        sheetOpen = true
        sending = scope.launch {
            var opened = false
            try {
                // A sheet asked for from the background may open behind the screen, or not at all.
                awaitShown()
                val name =
                    withContext(worker) {
                        val time = now()
                        sharing.folder.clearOld(time)
                        sharing.folder.freshName(time).also { sharing.folder.write(it, bytes) }
                    }
                log.i { "Opening the share sheet" }
                sharing.open(name) { sheetOpen = false }
                opened = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.w(e) { "Couldn't share the picture" }
                failed()
            } finally {
                if (!opened) sheetOpen = false
            }
        }
    }
}
