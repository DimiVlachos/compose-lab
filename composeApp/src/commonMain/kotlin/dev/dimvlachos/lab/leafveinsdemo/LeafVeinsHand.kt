package dev.dimvlachos.lab.leafveinsdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafPlaces
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsState
import dev.dimvlachos.lab.core.presentation.components.leafveins.lerp
import dev.dimvlachos.lab.core.presentation.components.leafveins.smooth
import kotlin.math.max
import kotlinx.coroutines.delay

// Real pointers count from 0, so the tour's never meet them.
@Stable
internal class LeafFinger(val id: Long) {
    var at by mutableStateOf(Offset.Zero)
    var shown by mutableFloatStateOf(0f)
    var down by mutableStateOf(false)
    var held = false
}

@Stable
internal class LeafVeinsHand(private val leaf: LeafVeinsState, private val tour: DemoState) {
    val fingers = listOf(LeafFinger(-1), LeafFinger(-2))

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    // What the tour shows does not count as reading.
    fun begin() {
        stop()
        leaf.startTour()
        leaf.scrollTo(0f)
    }

    suspend fun play(control: String) {
        stopped = false
        leaf.startTour()
        val places = awaitArt() ?: return
        when (control) {
            LeafVeinsDemos.Pinch -> pinch(places)
            LeafVeinsDemos.Slide -> slide(places)
            LeafVeinsDemos.Button -> button(places)
            LeafVeinsDemos.Top -> top(places)
        }
    }

    fun stop() {
        stopped = true
        // First, or lifting its fingers would settle the leaf by a release's thresholds.
        leaf.stopTour()
        for (finger in fingers) {
            if (finger.held) leaf.cancel(finger.id)
            finger.held = false
            finger.down = false
            finger.shown = 0f
        }
    }

    private suspend fun awaitArt(): LeafPlaces? {
        var waited = 0L
        while (!over) {
            val places = leaf.places
            if (leaf.ready && places != null) return places
            if (waited >= ArtWaitMs) {
                tour.endReplay()
                return null
            }
            delay(PollMs)
            waited += PollMs
        }
        return null
    }

    private suspend fun pinch(places: LeafPlaces) {
        if (over || leaf.p > 0f) return
        val (first, second) = fingers
        val middle = Offset(places.width / 2f, places.height * .55f)
        val reach = minOf(150f, places.width * .38f, places.height * .4f)
        val apart = Offset(-reach * .62f, reach * .95f)
        val close = Offset(-26f, 38f)
        val half = lerp(apart, close, .66f)
        first.at = middle + apart
        second.at = middle - apart
        show(first, second)
        delay(LeafVeinsDemos.LandMs)
        press(first, second)
        delay(LeafVeinsDemos.PressMs)
        move(LeafVeinsDemos.PinchHalfMs, first to middle + half, second to middle - half)
        delay(LeafVeinsDemos.SeeRowsMs)
        move(LeafVeinsDemos.PinchCloseMs, first to middle + close, second to middle - close)
        delay(LeafVeinsDemos.LiftMs)
        lift(first, second)
        hide(first, second)
        until { leaf.p >= 1f }
        delay(LeafVeinsDemos.SeeOutlineMs)
    }

    private suspend fun slide(places: LeafPlaces) {
        if (over || leaf.p < 1f) return
        val finger = fingers.first()
        finger.at = places.stops[0]
        show(finger)
        delay(LeafVeinsDemos.SettleMs)
        press(finger)
        delay(LeafVeinsDemos.HoldFirstMs)
        for (section in 1..Opened) {
            move(LeafVeinsDemos.SlideMs, finger to places.stops[section])
            delay(if (section == Opened) LeafVeinsDemos.SeeFourthMs else LeafVeinsDemos.SeeVeinMs)
        }
        lift(finger)
        hide(finger)
        until { leaf.p <= 0f }
        delay(LeafVeinsDemos.SeeArticleMs)
    }

    private suspend fun button(places: LeafPlaces) {
        if (over || leaf.p > 0f) return
        val finger = fingers.first()
        finger.at = places.button
        show(finger)
        delay(LeafVeinsDemos.SettleMs)
        press(finger)
        delay(LeafVeinsDemos.GripMs)
        move(LeafVeinsDemos.UpMs, finger to places.button + Offset(14f, -leaf.dragRange * .8f))
        delay(LeafVeinsDemos.SeeUpMs)
        move(LeafVeinsDemos.DownMs, finger to places.button + Offset(0f, 4f))
        lift(finger)
        hide(finger)
        until { leaf.p <= 0f }
    }

    private suspend fun top(places: LeafPlaces) {
        if (over || leaf.p > 0f) return
        val finger = fingers.first()
        finger.at = places.button
        show(finger)
        val from = Offset(places.width * .62f, places.height * .3f)
        val to = Offset(places.width * .6f, places.height * .72f)
        move(LeafVeinsDemos.ReachMs, finger to from)
        // The page scrolls by the platform's own gesture, so the finger only looks to drag it.
        finger.down = true
        val start = leaf.scroll
        var scroll = start
        animate(LeafVeinsDemos.SwipeMs) {
            finger.at = lerp(from, to, smooth(0f, 1f, it))
            scroll = max(0f, start - (finger.at.y - from.y))
            leaf.scrollTo(scroll)
        }
        finger.down = false
        hide(finger)
        val left = scroll
        animate(LeafVeinsDemos.ToTopMs) { leaf.scrollTo(lerp(left, 0f, smooth(0f, 1f, it))) }
        if (!over) leaf.stopTour()
    }

    private fun press(vararg pressed: LeafFinger) {
        if (over) return
        for (finger in pressed) {
            finger.down = true
            finger.held = true
            leaf.down(finger.id, finger.at)
        }
    }

    private fun lift(vararg lifted: LeafFinger) {
        for (finger in lifted) {
            if (!finger.held) continue
            finger.held = false
            finger.down = false
            leaf.up(finger.id)
        }
    }

    private suspend fun show(vararg shown: LeafFinger) {
        animate(LeafVeinsDemos.ShowMs) { for (finger in shown) finger.shown = it }
    }

    private suspend fun hide(vararg hidden: LeafFinger) {
        val from = hidden.map { it.shown }
        animate(LeafVeinsDemos.ShowMs) {
            for ((finger, was) in hidden.zip(from)) finger.shown = was * (1f - it)
        }
    }

    private suspend fun move(ms: Long, vararg moves: Pair<LeafFinger, Offset>) {
        val from = moves.map { it.first.at }
        animate(ms) {
            val t = smooth(0f, 1f, it)
            for ((i, move) in moves.withIndex()) {
                val (finger, to) = move
                finger.at = lerp(from[i], to, t)
                if (finger.held) leaf.move(finger.id, finger.at)
            }
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var t = 0f
        while (t < 1f && !over) {
            withFrameNanos { t = ((it - start) / 1e6f / ms).coerceIn(0f, 1f) }
            if (!over) frame(t)
        }
    }

    private suspend fun until(done: () -> Boolean) {
        var waited = 0L
        while (!over && !done() && waited < SettleWaitMs) {
            delay(PollMs)
            waited += PollMs
        }
    }

    private companion object {
        const val Opened = 3

        const val PollMs = 40L
        const val SettleWaitMs = 6_400L

        // A cold debug build takes several seconds to bake.
        const val ArtWaitMs = 20_000L
    }
}
