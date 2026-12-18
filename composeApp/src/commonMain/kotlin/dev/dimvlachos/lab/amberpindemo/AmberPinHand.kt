package dev.dimvlachos.lab.amberpindemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPhase
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinLayout
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState
import kotlinx.coroutines.delay

@Stable
internal class AmberPinHand(
    private val amber: AmberPinState,
    private val layout: AmberPinLayout,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var running = false
        private set

    // Set when a real finger or the script's end takes over: the steps still running do nothing
    // more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        running = true
        when (control) {
            AmberPinDemos.Pin -> pin()
            AmberPinDemos.Tap -> tap()
            AmberPinDemos.Unpin -> unpin()
        }
    }

    private suspend fun pin() {
        waitFor(12_000L) { amber.phase == AmberPhase.Idle && !amber.pinned }
        if (amber.phase != AmberPhase.Idle || amber.pinned || stopped) return
        amber.showMessage()
        waitFor(2_000L) { !amber.scrolling }
        at = Offset(layout.width * .62f, layout.height * .8f)
        show()
        val m = layout.message
        move(Offset(m.left + m.width * .55f, m.top + m.height * .55f), AmberPinDemos.ToMessageMs)
        if (stopped) return
        down = true
        if (!amber.pressDown(at.x - m.left, at.y - m.top, scripted = true)) {
            down = false
            return
        }
        waitFor(AmberPinDemos.PourWaitMs) { amber.phase == AmberPhase.Flow }
        if (stopped) return
        down = false
        move(Offset(layout.width * .7f, layout.height * .78f), AmberPinDemos.AsideMs)
        hide()
    }

    private suspend fun tap() {
        waitFor(9_100L) { amber.phase == AmberPhase.Pinned }
        if (amber.phase != AmberPhase.Pinned || stopped) return
        delay(AmberPinDemos.SeePinnedMs)
        if (amber.phase != AmberPhase.Pinned || stopped) return
        at = Offset(layout.width * .7f, layout.height * .78f)
        show()
        val b = layout.bar
        move(Offset(b.left + b.width * .45f, b.top + b.height * .5f), AmberPinDemos.ToBarMs)
        if (stopped) return
        down = true
        if (!amber.holdDown(at.x - b.left, at.y - b.top, scripted = true)) {
            down = false
            return
        }
        delay(AmberPinDemos.TapMs)
        down = false
        if (stopped) return
        amber.holdEnd(cancel = false)
    }

    private suspend fun unpin() {
        delay(AmberPinDemos.SeeGlowMs)
        if (amber.phase != AmberPhase.Pinned || stopped) return
        if (shown <= 0f) {
            val b = layout.bar
            at = Offset(b.left + b.width * .45f, b.top + b.height * .5f)
            show()
        }
        val b = layout.bar
        down = true
        if (!amber.holdDown(at.x - b.left, at.y - b.top, scripted = true)) {
            down = false
            return
        }
        waitFor(AmberPinDemos.HoldWaitMs) { amber.phase == AmberPhase.Descend }
        if (stopped) return
        down = false
        move(Offset(layout.width * .7f, layout.height * .8f), AmberPinDemos.BarAsideMs)
        hide()
        waitFor(6_500L) { amber.phase == AmberPhase.Idle }
    }

    private suspend fun waitFor(ms: Long, ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < ms && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun show() {
        animate(AmberPinDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(AmberPinDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        running = false
        amber.stopScript()
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            if (stopped) return@animate
            val p = AmberPinState.ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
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
