package dev.dimvlachos.lab.cloudsteamdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudPhase
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamPlaces
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamState
import kotlinx.coroutines.delay

// Points are in the library's dp.
@Stable
internal class CloudSteamHand(
    private val library: CloudSteamState,
    private val places: CloudSteamPlaces,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var screenW = 0f
    var screenH = 0f

    private var pressing = false

    // Set when a real finger or the script's end takes over: the moves still running do nothing
    // more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            CloudSteamDemos.Pull -> pull()
            CloudSteamDemos.FreeUp -> freeUp()
            CloudSteamDemos.Restore -> restore()
            CloudSteamDemos.StartOver -> startOver()
        }
    }

    private suspend fun pull() {
        waitFor { library.phase == CloudPhase.Idle && places.cloud != Offset.Zero }
        if (library.phase != CloudPhase.Idle) return
        at = Offset(screenW * .55f, screenH * .62f)
        show()
        val cloud = places.cloud
        move(cloud, CloudSteamDemos.ToCloudMs)
        if (stopped) return
        down = true
        pressing = true
        library.pressStart(cloud.x, cloud.y)
        move(Offset(cloud.x, cloud.y + CloudSteamDemos.PullDp), CloudSteamDemos.PullMs)
        delay(CloudSteamDemos.HoldMs)
        if (stopped) return
        down = false
        pressing = false
        library.pressEnd()
        move(Offset(screenW * .6f, screenH * .86f), CloudSteamDemos.LongAsideMs)
        hide()
    }

    private suspend fun freeUp() {
        waitFor { library.phase == CloudPhase.BackedUp }
        delay(CloudSteamDemos.SeeMs)
        if (library.phase != CloudPhase.BackedUp) return
        at = Offset(screenW * .6f, screenH * .86f)
        show()
        tap(places.pill)
        if (stopped || library.phase != CloudPhase.BackedUp) return
        library.freeUp()
        move(Offset(screenW * .6f, screenH * .86f), CloudSteamDemos.AsideMs)
        hide()
    }

    private suspend fun restore() {
        waitFor { library.phase == CloudPhase.Empty }
        delay(CloudSteamDemos.SeeMs)
        if (library.phase != CloudPhase.Empty) return
        at = Offset(screenW * .6f, screenH * .86f)
        show()
        tap(places.cloud)
        if (stopped || library.phase != CloudPhase.Empty) return
        library.cloudAction()
        move(Offset(screenW * .62f, screenH * .88f), CloudSteamDemos.LongAsideMs)
        hide()
    }

    private suspend fun startOver() {
        waitFor { library.phase == CloudPhase.Restored }
        delay(CloudSteamDemos.SeeRestoredMs)
        if (library.phase != CloudPhase.Restored) return
        at = Offset(screenW * .62f, screenH * .88f)
        show()
        tap(places.pill)
        if (stopped || library.phase != CloudPhase.Restored) return
        library.startOver()
        move(Offset(screenW * .62f, screenH * .9f), CloudSteamDemos.AsideMs)
        hide()
        delay(CloudSteamDemos.RestMs)
    }

    private suspend fun tap(to: Offset) {
        move(to, CloudSteamDemos.ToButtonMs)
        if (stopped) return
        down = true
        delay(CloudSteamDemos.PressMs)
        down = false
    }

    // Polls [ready] for up to 16 s, longer than the backup or the restore takes.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 16_000L) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun show() {
        animate(CloudSteamDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(CloudSteamDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) library.pressCancel()
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = CloudSteamState.ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) library.pressMove(at.x, at.y)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { t -> p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f) }
            frame(p)
        }
    }
}
