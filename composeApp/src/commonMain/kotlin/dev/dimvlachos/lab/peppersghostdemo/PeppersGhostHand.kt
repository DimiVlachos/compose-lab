package dev.dimvlachos.lab.peppersghostdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.components.peppersghost.GhostLayout
import dev.dimvlachos.lab.core.presentation.components.peppersghost.GhostStage
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostSpots
import dev.dimvlachos.lab.core.presentation.components.peppersghost.PeppersGhostState
import dev.dimvlachos.lab.core.presentation.components.peppersghost.TiltShare
import dev.dimvlachos.lab.core.presentation.components.peppersghost.Velvet
import dev.dimvlachos.lab.core.presentation.components.peppersghost.mix
import kotlin.math.max
import kotlinx.coroutines.delay

// Positions are in the page's own dp.
@Stable
internal class PeppersGhostHand(
    private val room: PeppersGhostState,
    private val spots: PeppersGhostSpots,
    private val sounds: SoundPlayer,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        waitFor { spots.layout != null && room.pictured }
        val layout = spots.layout ?: return
        if (stopped) return
        when (control) {
            PeppersGhostDemos.Lift -> liftUp(layout)
            PeppersGhostDemos.Move -> carry(layout)
            PeppersGhostDemos.Velvets -> recolour()
            PeppersGhostDemos.Lower -> lower(layout)
        }
    }

    fun stop() {
        stopped = true
        if (down) room.cancelDrag()
        down = false
        shown = 0f
    }

    private suspend fun liftUp(layout: GhostLayout) {
        at = Offset(layout.width * .55f, layout.height * .7f)
        show()
        val x = layout.gripX - 8
        move(Offset(x, layout.gripFrom), PeppersGhostDemos.ToPillMs)
        val drag = press(layout) ?: return
        drag.to(Offset(x, gripY(layout, TiltShare + .02f)), PeppersGhostDemos.ToGhostMs)
        delay(PeppersGhostDemos.SeeGhostMs)
        if (stopped) return
        drag.to(Offset(x, layout.gripTo - 2), PeppersGhostDemos.ToLightMs)
        release(PeppersGhostDemos.HeldMs)
        delay(PeppersGhostDemos.SeeLitMs)
    }

    private suspend fun carry(layout: GhostLayout) {
        waitFor { room.stage == GhostStage.Lit }
        show()
        val box = layout.chairBox(room.place)
        val floor = layout.screenOfFloor(room.place.x, room.place.z)
        move(Offset(floor.x + 6, floor.y - 70), PeppersGhostDemos.ToChairMs)
        if (stopped || !box.contains(at) || !room.holdChair()) return hide()
        down = true
        val anchor = floor - at
        val follow = { _: Long ->
            val foot = at + anchor
            room.dragChair(layout.placeUnder(foot.x, max(layout.horizon + 40, foot.y)))
        }
        sounds.play(Sound.GhostGrab)
        delay(PeppersGhostDemos.PressMs)
        move(Offset(layout.width * .5f + 52, at.y - 66), PeppersGhostDemos.CarryMs, follow)
        delay(PeppersGhostDemos.HeldMs)
        move(Offset(layout.width * .5f - 34, at.y + 50), PeppersGhostDemos.CarryMs, follow)
        if (stopped) return
        down = false
        room.releaseChair()
        sounds.play(Sound.GhostThud)
        delay(PeppersGhostDemos.SeeMovedMs)
    }

    private suspend fun recolour() {
        show()
        for (velvet in listOf(Velvet.Rust, Velvet.Moss)) {
            val swatch = spots.swatch(velvet) ?: break
            move(swatch, PeppersGhostDemos.ToSwatchMs)
            if (stopped) return
            down = true
            delay(PeppersGhostDemos.PressMs)
            if (stopped) return
            down = false
            room.pick(velvet)
            sounds.play(Sound.GhostBrush)
            delay(PeppersGhostDemos.SeeVelvetMs)
            if (stopped) return
        }
        hide()
    }

    private suspend fun lower(layout: GhostLayout) {
        show()
        val x = layout.gripX - 2
        move(Offset(x, layout.gripTo), PeppersGhostDemos.BackToPillMs)
        val drag = press(layout) ?: return
        drag.to(Offset(x, gripY(layout, TiltShare + .06f)), PeppersGhostDemos.DownToGhostMs)
        delay(PeppersGhostDemos.SeeAgainMs)
        if (stopped) return
        drag.to(Offset(x, layout.gripFrom + 2), PeppersGhostDemos.DownMs)
        release(PeppersGhostDemos.LiftMs)
        hide()
        waitFor { room.stage == GhostStage.Photo }
    }

    private fun gripY(layout: GhostLayout, p: Float) = mix(layout.gripFrom, layout.gripTo, p)

    // A finger down on the photo, lifting it by how far it has gone since.
    private inner class Drag(private val layout: GhostLayout) {
        private val from = at.y
        private val lift = room.p

        suspend fun to(target: Offset, ms: Long) {
            move(target, ms) { time ->
                val span = layout.gripFrom - layout.gripTo
                room.dragLift(lift + (from - at.y) / span, time)
            }
        }
    }

    private suspend fun press(layout: GhostLayout): Drag? {
        if (stopped) return null
        down = room.holdLift(now())
        if (!down) {
            hide()
            return null
        }
        val drag = Drag(layout)
        sounds.play(Sound.GhostGrab)
        delay(PeppersGhostDemos.PressMs)
        return drag.takeUnless { stopped }
    }

    private suspend fun release(after: Long) {
        delay(after)
        // Read before letting go: a finger landing in that frame must find the lift still the
        // hand's to cancel.
        val time = now()
        if (stopped) return
        down = false
        room.releaseLift(time)
    }

    private suspend fun now(): Long = withFrameNanos { it / 1_000_000 }

    // Polls [ready] for up to 12 s, longer than any of the page's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun show() {
        if (shown >= 1f) return
        val from = shown
        animate(PeppersGhostDemos.ShowMs) { p, _ -> shown = from + (1 - from) * p }
    }

    private suspend fun hide() {
        val from = shown
        animate(PeppersGhostDemos.ShowMs) { p, _ -> shown = from * (1 - p) }
    }

    private suspend fun move(to: Offset, ms: Long, moved: (Long) -> Unit = {}) {
        val from = at
        animate(ms) { p, time ->
            at = lerp(from, to, ease(p))
            moved(time)
        }
    }

    private fun ease(t: Float): Float {
        val back = 2 - 2 * t
        return if (t < .5f) 4 * t * t * t else 1 - back * back * back / 2
    }

    private suspend fun animate(ms: Long, frame: (Float, Long) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        var time = start
        while (p < 1f && !stopped) {
            withFrameNanos { time = it }
            p = ((time - start) / 1e6f / ms).coerceIn(0f, 1f)
            if (!stopped) frame(p, time / 1_000_000)
        }
    }
}
