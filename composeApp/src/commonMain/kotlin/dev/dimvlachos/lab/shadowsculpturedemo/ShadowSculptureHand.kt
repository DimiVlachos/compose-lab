package dev.dimvlachos.lab.shadowsculpturedemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.LaunchPhase
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.Press
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureState
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline
import kotlinx.coroutines.delay

@Stable
internal class ShadowSculptureHand(private val launch: ShadowSculptureState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    // Set when a real finger or the script's end takes over: the steps still running do nothing
    // more.
    private var stopped = false
    private var pressing = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            ShadowSculptureDemos.Open -> open()
            ShadowSculptureDemos.Lamp -> lamp()
            ShadowSculptureDemos.Land -> land()
            ShadowSculptureDemos.Home -> home()
        }
    }

    private suspend fun open() {
        waitFor { launch.phase == LaunchPhase.Home && launch.scene != null }
        val s = launch.scene ?: return
        if (stopped || launch.phase != LaunchPhase.Home) return
        val icon = s.icon.center
        at = Offset(s.width * .72f, s.height * .9f)
        move(icon, ShadowSculptureDemos.ToIconMs, fadeIn = true)
        if (!press(icon, ShadowSculptureDemos.PressMs)) return hide()
        launch.up(icon.x, icon.y, 0f)
        pressing = false
        down = false
        move(Offset(s.width * .82f, s.height * .92f), ShadowSculptureDemos.AsideMs)
        hide()
    }

    private suspend fun lamp() {
        waitFor { launch.direction > 0 && launch.tau >= ShadowSculptureTimeline.LampTo + .7f }
        val s = launch.scene ?: return
        if (stopped || !launch.canGrab()) return
        val lamp = launch.lampOnScreen()
        at = Offset(s.width * .82f, s.height * .92f)
        move(lamp, ShadowSculptureDemos.ToLampMs, fadeIn = true)
        if (stopped || !launch.canGrab()) return hide()
        if (!press(launch.lampOnScreen(), ShadowSculptureDemos.GripMs, Press.Lamp)) return hide()
        move(Offset(lamp.x + s.width * .2f, lamp.y - 22f), ShadowSculptureDemos.DragMs)
        delay(ShadowSculptureDemos.RestMs)
        if (stopped) return
        move(Offset(lamp.x + 2f, lamp.y + 1f), ShadowSculptureDemos.BackMs)
        if (stopped) return
        launch.up(at.x, at.y, 0f)
        pressing = false
        down = false
        move(Offset(s.width * .82f, s.height * .92f), ShadowSculptureDemos.AsideMs)
        hide()
    }

    private suspend fun land() {
        waitFor(20_000L) { launch.tau >= ShadowSculptureTimeline.End && launch.settled }
        delay(ShadowSculptureDemos.SeeLandedMs)
    }

    private suspend fun home() {
        waitFor { launch.tau >= ShadowSculptureTimeline.End && launch.settled }
        val s = launch.scene ?: return
        if (stopped || launch.phase != LaunchPhase.Ready) return
        val bar = Offset(s.width / 2f, s.height - s.barY + 2f)
        at = Offset(s.width * .82f, s.height * .92f)
        move(bar, ShadowSculptureDemos.ToBarMs, fadeIn = true)
        if (!press(bar, ShadowSculptureDemos.BarPressMs, Press.Band)) return hide()
        move(Offset(bar.x, bar.y - ShadowSculptureDemos.PeekUp), ShadowSculptureDemos.PeekMs)
        delay(ShadowSculptureDemos.PeekHoldMs)
        if (stopped) return
        launch.up(at.x, at.y, 0f)
        pressing = false
        down = false
        waitFor { launch.tau >= ShadowSculptureTimeline.End && launch.settled }
        if (stopped || launch.phase != LaunchPhase.Ready) return hide()
        move(bar, ShadowSculptureDemos.PeekMs)
        if (!press(bar, ShadowSculptureDemos.BarPressMs, Press.Band)) return hide()
        move(Offset(bar.x, bar.y - ShadowSculptureDemos.SwipeUp), ShadowSculptureDemos.SwipeMs)
        if (stopped) return
        launch.up(at.x, at.y, 0f)
        pressing = false
        down = false
        move(Offset(s.width * .8f, s.height * .7f), ShadowSculptureDemos.HomeAsideMs)
        hide()
        waitFor { launch.phase == LaunchPhase.Home }
    }

    private suspend fun press(to: Offset, ms: Long, expect: Press = Press.Icon): Boolean {
        if (stopped) return false
        at = to
        down = true
        pressing = true
        if (launch.down(to.x, to.y) != expect) {
            launch.cancel()
            pressing = false
            down = false
            return false
        }
        delay(ms)
        return !stopped
    }

    private suspend fun waitFor(limit: Long = 15_000L, ready: () -> Boolean) {
        var waited = 0L
        while (!stopped && !ready() && waited < limit) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun hide() {
        val from = shown
        animate(ShadowSculptureDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) launch.cancel()
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long, fadeIn: Boolean = false) {
        val from = at
        animate(ms) {
            if (stopped) return@animate
            val p = ShadowSculptureTimeline.ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (fadeIn) shown = (it * ms / ShadowSculptureDemos.ShowMs).coerceAtMost(1f)
            if (pressing) launch.move(at.x, at.y)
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
