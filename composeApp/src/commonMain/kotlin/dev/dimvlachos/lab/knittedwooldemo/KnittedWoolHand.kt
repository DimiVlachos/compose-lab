package dev.dimvlachos.lab.knittedwooldemo

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitLayout
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitScene
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitTarget
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoomState
import kotlin.math.min
import kotlinx.coroutines.delay

private const val Finger = -1L
private const val PollMs = 40L
private const val PatienceMs = 4000L
private const val Top = .85f
private val InOut = CubicBezierEasing(.645f, .045f, .355f, 1f)

@Stable
internal class KnittedWoolHand(
    private val room: KnittedRoomState,
    private val tour: DemoState,
) {
    // In dp of the stage.
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    // Read afresh at every move, as the stage changes when the screen turns.
    private val layout: KnitLayout
        get() = checkNotNull(room.layout)

    suspend fun play() {
        stopped = false
        await { room.layout != null }
        if (over) return
        room.reset()
        await { room.idle }
        val degrees = room.reading.degrees
        val lamps = room.reading.percent / 100f

        at = Offset(layout.width * .5f, layout.height * .62f)
        show()
        tap(KnitTarget.Raise)
        await { room.reading.degrees > degrees }
        rest(KnittedWoolDemos.SeeRaiseMs)

        sweep(lamps)

        tap(KnitTarget.Night)
        await { room.scene == KnitScene.Night }
        rest(KnittedWoolDemos.SeeNightMs)

        pull()

        tap(KnitTarget.Day)
        await { room.scene == KnitScene.Day }
        rest(KnittedWoolDemos.SeeDayMs)
        tap(KnitTarget.Lower)
        await { room.reading.degrees == degrees }
        rest(KnittedWoolDemos.SeeLowerMs)
        if (!over && room.reading.percent / 100f != lamps) room.setLamps(lamps)

        val away = at + Offset(-30f, 50f)
        move(KnittedWoolDemos.AwayMs) { away }
        hide()
    }

    private suspend fun tap(target: KnitTarget) {
        move(KnittedWoolDemos.ReachMs) { centre(target) }
        press()
        rest(KnittedWoolDemos.TapMs)
        lift()
    }

    private suspend fun sweep(from: Float) {
        move(KnittedWoolDemos.ThumbMs) { thumb(from) }
        press()
        rest(KnittedWoolDemos.GripMs)
        move(KnittedWoolDemos.SweepMs) { thumb(Top) }
        rest(KnittedWoolDemos.TopMs)
        move(KnittedWoolDemos.BackMs) { thumb(from) }
        lift()
        rest(KnittedWoolDemos.LetGoMs)
    }

    private suspend fun pull() {
        move(KnittedWoolDemos.WoolMs) { wool(70f, 12) }
        press()
        rest(KnittedWoolDemos.PinchMs)
        move(KnittedWoolDemos.PullMs) { wool(190f, 7) }
        rest(KnittedWoolDemos.HeldMs)
        lift()
        rest(KnittedWoolDemos.SprungMs)
    }

    private fun centre(target: KnitTarget): Offset {
        val rect = layout.target(target)
        return Offset(rect.left + rect.width / 2, rect.top + rect.height / 2)
    }

    private fun thumb(lamps: Float): Offset =
        Offset(
            (layout.thumbColumn(lamps) + .5f) * layout.stitchWidth,
            centre(KnitTarget.Lamps).y,
        )

    private fun wool(across: Float, rowsDown: Int): Offset {
        val card = layout.cards[0]
        val rect = layout.rect(card.column, card.row, card.width, card.height)
        return Offset(
            rect.left + min(across, rect.width - 24),
            (layout.digits.row + rowsDown) * layout.stitchHeight,
        )
    }

    private fun press() {
        if (over) return
        down = true
        pressing = room.press(at.x, at.y, Finger)
    }

    private fun slide(to: Offset) {
        if (over) return
        at = to
        if (pressing) room.move(to.x, to.y, Finger)
    }

    private fun lift() {
        if (over) return
        down = false
        if (pressing) room.release(at.x, at.y, Finger)
        pressing = false
    }

    private suspend fun show() {
        animate(KnittedWoolDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(KnittedWoolDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) room.cancel(Finger)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun rest(ms: Long) {
        if (!over) delay(ms)
    }

    private suspend fun await(done: () -> Boolean) {
        var waited = 0L
        while (!over && !done()) {
            if (waited >= PatienceMs) {
                stop()
                tour.endReplay()
                return
            }
            delay(PollMs)
            waited += PollMs
        }
    }

    private suspend fun move(ms: Long, to: () -> Offset) {
        val from = at
        animate(ms) {
            val p = InOut.transform(it)
            val end = to()
            slide(Offset(from.x + (end.x - from.x) * p, from.y + (end.y - from.y) * p))
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !over) {
            withFrameNanos { p = ((it - start) / 1e6f / ms).coerceIn(0f, 1f) }
            if (!over) frame(p)
        }
    }
}
