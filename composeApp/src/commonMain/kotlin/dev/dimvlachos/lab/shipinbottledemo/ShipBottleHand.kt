package dev.dimvlachos.lab.shipinbottledemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TW
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.ease
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipPlaces
import kotlinx.coroutines.delay

// The script's hand on the reader, in the reader's dp: it taps Save offline, pulls the thread,
// taps Offline to remove the download, saves again and turns the save around partway.
@Stable
internal class ShipBottleHand(
    private val ship: ShipBottleState,
    private val places: ShipPlaces,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var screenW = 0f
    var screenH = 0f

    private var pulling = false

    // Set when a real finger or the script's end takes over: the steps still running do nothing
    // more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            ShipBottleDemos.Save -> save()
            ShipBottleDemos.Pull -> pull()
            ShipBottleDemos.Remove -> remove()
            ShipBottleDemos.Resave -> resave()
            ShipBottleDemos.Turn -> turn()
        }
    }

    private suspend fun save() {
        waitFor { ship.goal == 0f && ship.t == 0f }
        if (ship.goal != 0f || ship.t != 0f) return
        at = Offset(screenW * .62f, screenH * .45f)
        show()
        tapPill(ShipBottleDemos.ToPillMs)
    }

    private suspend fun pull() {
        waitFor { ship.goal == TW && ship.t == TW }
        delay(ShipBottleDemos.SeeHoldMs)
        if (stopped || ship.goal != TW || ship.t != TW) return
        show()
        val tag = places.tag
        move(tag, ShipBottleDemos.ToTagMs)
        if (stopped) return
        down = true
        if (!ship.pressDown(tag.x, tag.y, scripted = true)) {
            down = false
            return
        }
        pulling = true
        delay(ShipBottleDemos.GripMs)
        move(Offset(tag.x - 66f, tag.y + 16f), ShipBottleDemos.PullMs)
        if (stopped) return
        pulling = false
        down = false
        ship.pressUp(scripted = true)
        move(Offset(screenW * .5f, screenH * .5f), ShipBottleDemos.AsideMs)
        hide()
    }

    private suspend fun remove() {
        waitFor { ship.saved }
        delay(ShipBottleDemos.SeeSavedMs)
        if (stopped || !ship.saved) return
        show()
        tapPill(ShipBottleDemos.ToPillBackMs, aside = Offset(screenW * .7f, screenH * .4f))
    }

    private suspend fun resave() {
        waitFor { ship.goal == 0f && ship.t == 0f }
        delay(ShipBottleDemos.SeeArticleMs)
        if (stopped || ship.goal != 0f || ship.t != 0f) return
        show()
        tapPill(ShipBottleDemos.ToPillMs)
    }

    // The finger sets off early enough to tap as the save passes TurnAt seconds, unless the
    // finger before it is still moving aside, as after a resave.
    private suspend fun turn() {
        val approach =
            (ShipBottleDemos.ShowMs + ShipBottleDemos.ToPillMs + ShipBottleDemos.PressMs) / 1000f
        waitFor { ship.goal > 0f && ship.t >= ShipBottleDemos.TurnAt - approach }
        if (stopped || ship.goal == 0f || ship.t >= TE) return
        show()
        tapPill(ShipBottleDemos.ToPillMs)
    }

    private suspend fun tapPill(ms: Long, aside: Offset = Offset(screenW * .8f, screenH * .2f)) {
        move(places.pill, ms)
        if (stopped) return
        down = true
        delay(ShipBottleDemos.PressMs)
        down = false
        if (stopped) return
        ship.tapPill(scripted = true)
        move(aside, ShipBottleDemos.AsideMs)
        hide()
    }

    // Polls [ready] for up to 12 s, longer than any of the ship's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!stopped && !ready() && waited < 12_000L) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun show() {
        if (shown >= 1f) return
        animate(ShipBottleDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(ShipBottleDemos.ShowMs) { shown = from * (1 - it) }
    }

    // Lets go and vanishes at once, when the script is stopped or a real finger comes down; a
    // thread half pulled settles as a release would.
    fun stop() {
        stopped = true
        if (pulling) ship.stopScript()
        pulling = false
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            if (stopped) return@animate
            val p = ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pulling) ship.pressMove(at.x, at.y, scripted = true)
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
