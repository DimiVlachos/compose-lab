package dev.dimvlachos.lab.stereocarddemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.components.stereocard.BoardTop
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoCardState
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoGeometry
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoPlaces
import kotlinx.coroutines.delay

private const val Finger = -1L

// [at] is in dp from the stage's corner.
@Stable
internal class StereoCardHand(
    private val cards: StereoCardState,
    private val places: StereoPlaces,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    var stageWidth by mutableIntStateOf(0)

    // The stage as the finger's path was worked out from it.
    private var readFrom: Pair<StereoGeometry?, Int>? = null

    private var pressing = false

    // The time of the frame being drawn, in ms, as the card's touches are timed.
    private var time = 0L

    // The open card's middle, from which the gesture counts.
    private var middle = 0f

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            StereoCardDemos.Merge -> merge()
            StereoCardDemos.Keep -> keep()
            StereoCardDemos.Undo -> undo()
        }
    }

    private suspend fun merge() {
        val d = StereoCardDemos
        // Until it looks, the stage is free to change: starting the tour can change its insets.
        readFrom = null
        waitFor { places.ready && places.card != Rect.Zero }
        val g = cards.geometry ?: return
        if (stopped || cards.openIndex != 0) return
        readFrom = stage()
        val card = places.card
        middle = card.center.x
        val left = middle - g.s / 2
        val y = card.top + BoardTop + g.ph / 2 + 26
        at = Offset(left + 6, places.stage.height * .8f)
        move(d.ToPrintMs, fadeIn = true) { Offset(left, y) }
        if (stopped) return
        down = true
        pressing = true
        cards.down(Finger, at.x - middle, now())
        delay(d.PressMs)
        move(d.HalfwayMs) { Offset(left + g.s * .4f, y) }
        delay(d.SeeDoubleMs)
        move(d.ToFuseMs) { Offset(middle + 2, y) }
        delay(d.SeeFuseMs)
        move(d.ToLockMs) { Offset(middle + 26, y) }
        delay(d.SeeLockMs)
        move(d.LookRightMs) { Offset(middle + 78, y + 4) }
        move(d.LookLeftMs) { Offset(middle - 28, y + 2) }
        move(d.LookBackMs) { Offset(middle + 26, y) }
        if (stopped) return
        val time = now()
        pressing = false
        down = false
        cards.up(Finger, time)
        delay(d.LiftMs + d.SeeDepthMs)
    }

    private suspend fun keep() {
        waitFor { cards.merged && places.button != Rect.Zero }
        if (stopped || !cards.merged) return
        move(StereoCardDemos.ToButtonMs) {
            val button = places.button
            Offset(button.left + button.width * .72f, button.top + 24)
        }
        tap { cards.keepOne() }
    }

    private suspend fun undo() {
        waitFor { cards.items[0].kept && places.pull != Rect.Zero }
        if (stopped || !cards.items[0].kept) return
        // The row is still forming, so the finger follows its button.
        move(StereoCardDemos.ToRowMs) { places.pull.center }
        delay(StereoCardDemos.SeeRowMs)
        tap { cards.pullApart(0) }
        val from = shown
        animate(StereoCardDemos.FadeMs) { shown = from * (1 - it) }
    }

    private suspend fun tap(action: () -> Unit) {
        if (stopped) return
        down = true
        delay(StereoCardDemos.PressMs)
        if (stopped) return
        down = false
        action()
        delay(StereoCardDemos.LiftMs)
    }

    // A turn can leave the card's size alone and still move its middle, so the width counts too.
    fun stage() = cards.geometry to stageWidth

    fun isOffCourse(stage: Pair<StereoGeometry?, Int>) = readFrom.let { it != null && it != stage }

    fun stop() {
        stopped = true
        if (pressing) cards.cancel(Finger)
        pressing = false
        down = false
        shown = 0f
    }

    // Polls [ready] for up to 12 s, longer than any of the card's moves.
    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun now() = withFrameNanos { it / 1_000_000 }

    private suspend fun move(ms: Long, fadeIn: Boolean = false, to: () -> Offset) {
        val from = at
        animate(ms) {
            if (fadeIn) shown = (it * ms / StereoCardDemos.FadeMs).coerceAtMost(1f)
            val p = easeInOutQuad(it)
            val target = to()
            at = Offset(lerp(from.x, target.x, p), lerp(from.y, target.y, p))
            if (pressing) cards.move(Finger, at.x - middle, time)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { t ->
                p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f)
                time = t / 1_000_000
            }
            if (!stopped) frame(p)
        }
    }

    private fun easeInOutQuad(t: Float) =
        if (t < .5f) 2 * t * t else 1 - (-2 * t + 2) * (-2 * t + 2) / 2
}
