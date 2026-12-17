package dev.dimvlachos.lab.treeringdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingPhase
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingPlaces
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingState
import dev.dimvlachos.lab.core.presentation.components.treering.ease
import kotlinx.coroutines.delay

@Stable
internal class TreeRingHand(private val rings: TreeRingState, private val places: TreeRingPlaces) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var screenW = 0f
    var screenH = 0f

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            TreeRingDemos.Calendar -> calendar(TreeRingDemos.ToButtonMs)
            TreeRingDemos.Scrub -> scrub()
            TreeRingDemos.Ring -> ring()
            TreeRingDemos.Reopen -> reopen()
            TreeRingDemos.Back -> back()
        }
    }

    private suspend fun calendar(toButton: Long) {
        waitFor { rings.phase == TreeRingPhase.Chat && rings.slice != null }
        if (stopped || rings.phase != TreeRingPhase.Chat) return
        at = Offset(screenW * .62f, screenH * .42f)
        show()
        move(places.calendar, toButton)
        press()
        if (stopped) return
        rings.calendar()
        delay(TreeRingDemos.AfterPressMs)
        hide()
    }

    private suspend fun scrub() {
        waitFor { rings.phase == TreeRingPhase.Slice }
        delay(TreeRingDemos.SeeSliceMs)
        val slice = rings.slice ?: return
        if (stopped || rings.phase != TreeRingPhase.Slice) return
        val th = -.42f
        at = Offset(screenW * .8f, screenH * .9f)
        show()
        move(slice.ringPoint(rings.count - 2, th), TreeRingDemos.ToRingsMs)
        if (stopped) return
        down = true
        pressing = true
        rings.pointerDown(at.x, at.y)
        for ((m, t) in listOf(14 to th - .05f, 8 to th + .02f, June2025 to th)) {
            move(slice.ringPoint(m, t), TreeRingDemos.LegMs)
            if (stopped) return
            delay(TreeRingDemos.RestMs)
        }
        delay(TreeRingDemos.HoldMs)
        if (stopped) return
        down = false
        pressing = false
        rings.pointerUp(at.x, at.y)
    }

    private suspend fun ring() {
        waitFor { rings.phase == TreeRingPhase.Slice }
        delay(TreeRingDemos.SeeScrubMs)
        if (stopped || rings.phase != TreeRingPhase.Slice) return
        if (shown < 1f) {
            rings.slice?.let { at = it.ringPoint(June2025, -.42f) }
            show()
        }
        down = true
        pressing = true
        rings.pointerDown(at.x, at.y)
        delay(TreeRingDemos.PressMs)
        if (stopped) return
        down = false
        pressing = false
        rings.pointerUp(at.x, at.y)
        move(Offset(screenW * .8f, screenH * .9f), TreeRingDemos.AsideMs)
        hide()
    }

    private suspend fun reopen() {
        waitFor { rings.phase == TreeRingPhase.Chat }
        delay(TreeRingDemos.SeeChatMs)
        calendar(TreeRingDemos.ToButtonMs)
    }

    private suspend fun back() {
        waitFor { rings.phase == TreeRingPhase.Slice }
        delay(TreeRingDemos.SeeSliceMs)
        if (stopped || rings.phase != TreeRingPhase.Slice) return
        at = Offset(screenW * .5f, screenH * .5f)
        show()
        move(places.back, TreeRingDemos.ToButtonMs)
        press()
        if (stopped) return
        rings.backButton()
        move(Offset(screenW * .3f, screenH * .3f), TreeRingDemos.AsideMs)
        hide()
    }

    private suspend fun press() {
        down = true
        delay(TreeRingDemos.PressMs)
        down = false
    }

    // Polls [ready] for up to 12 s, longer than any of the slice's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun show() {
        animate(TreeRingDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(TreeRingDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) rings.pointerUp(at.x, at.y, cancel = true)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            if (stopped) return@animate
            val p = ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) rings.pointerMove(at.x, at.y)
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

    private companion object {
        const val June2025 = 5
    }
}
