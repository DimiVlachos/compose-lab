package dev.dimvlachos.lab.geodedemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeLayout
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeShape
import dev.dimvlachos.lab.core.presentation.components.geode.GeodeState
import dev.dimvlachos.lab.core.presentation.components.geode.geodePose
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The finger that plays the demo, in px on the stage, through the same calls a real one makes.
@Stable
internal class GeodeHand(private val geode: GeodeState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private var clock = 0L

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            GeodeDemos.Open -> open()
            GeodeDemos.Light -> light()
            GeodeDemos.Photo -> photo()
            GeodeDemos.Shut -> shut()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) geode.cancel(Finger)
        pressing = false
        down = false
        shown = 0f
    }

    // A point of the page, by its share of the width and how far under the middle it is, in
    // the page's heights.
    private fun GeodeLayout.on(across: Float, under: Float) =
        Offset(area.left + area.width * across, area.center.y + area.height * under)

    private suspend fun open() {
        waitFor { geode.ready && geode.layout != null && !geode.opened && geode.open == 0f }
        val layout = geode.layout ?: return
        if (stopped || geode.opened) return
        val pose = geodePose(0f, layout)
        fun seam(x: Float) = pose.center + Offset(cos(pose.tilt), sin(pose.tilt)) * (x * pose.unit)
        at = layout.on(.5f, .3f)
        appearAndMove(seam(-.72f), GeodeDemos.ToSeamMs)
        delay(GeodeDemos.SettleMs)
        if (stopped) return
        press()
        delay(GeodeDemos.PressMs)
        move(seam(.66f), GeodeDemos.TraceMs)
        delay(GeodeDemos.SettleMs)
        release()
        vanish()
        waitFor { geode.open >= 1f && geode.photosReady }
    }

    private suspend fun light() {
        val layout = geode.layout ?: return
        if (stopped || !geode.opened) return
        appearAndMove(layout.on(.66f, -.24f), GeodeDemos.ToStoneMs)
        if (stopped) return
        press()
        delay(GeodeDemos.GrabMs)
        move(layout.on(.24f, -.27f), GeodeDemos.FirstSweepMs)
        move(layout.on(.8f, -.2f), GeodeDemos.SecondSweepMs)
        release()
        delay(GeodeDemos.RestMs)
    }

    private suspend fun photo() {
        val layout = geode.layout ?: return
        if (stopped || !geode.opened) return
        val crystal = GeodeShape.crystals[GeodeContent.Canoe]
        move(geodePose(1f, layout).toScreen(crystal.center), GeodeDemos.ToCrystalMs)
        tap()
        if (stopped) return
        vanish()
        delay(GeodeDemos.LookMs)
        if (stopped || !geode.lifted) return
        appearAndMove(layout.on(.5f, 40f * geode.dp / layout.area.height), GeodeDemos.ToPhotoMs)
        tap()
        delay(GeodeDemos.BackMs)
    }

    private suspend fun shut() {
        val layout = geode.layout ?: return
        if (stopped || !geode.opened) return
        appearAndMove(layout.on(.5f, -.36f), GeodeDemos.ToTopMs)
        if (stopped) return
        press()
        move(layout.on(.5f, -.02f), GeodeDemos.PushMs)
        release()
        vanish()
        waitFor { geode.open == 0f }
    }

    private suspend fun tap() {
        if (stopped) return
        press()
        delay(SettleTap)
        release()
    }

    private suspend fun press() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped) return
        down = true
        pressing = true
        geode.down(Finger, at, clock)
    }

    private fun release() {
        if (stopped || !pressing) return
        down = false
        pressing = false
        geode.up(Finger, at, clock)
    }

    // Polls [ready] for up to 12 s, longer than any of the stone's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        val from = shown
        launch { animate(FadeMs) { shown = from + (1f - from) * it } }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(FadeMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = it * it * (3f - 2f * it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) geode.move(Finger, at, clock)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (stopped) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { now ->
                clock = now / 1_000_000
                p = ((now - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!stopped) frame(p)
        }
    }

    private companion object {
        // No real pointer has a negative id.
        const val Finger = -1L
        const val FadeMs = 200L
        const val SettleTap = 140L
    }
}
