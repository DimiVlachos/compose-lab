package dev.dimvlachos.lab.puffernylondemo

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPattern
import dev.dimvlachos.lab.core.presentation.components.puffernylon.VolumeChambers
import dev.dimvlachos.lab.puffernylondemo.presentation.components.PufferNylonRoom
import kotlinx.coroutines.delay

private const val Finger = -1L
private const val PollMs = 40L
private const val PatienceMs = 4000L
// A slow phone may take this long to bake its first picture.
private const val BakeMs = 15000L
// Where on the volume the drag turns back, in chambers.
private const val Loudest = 7.5f
private const val VolumeDown = 38f
private val InOut = CubicBezierEasing(.645f, .045f, .355f, 1f)

@Stable
internal class PufferNylonHand(
    private val room: PufferNylonRoom,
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
    private val pattern: PufferPattern
        get() = checkNotNull(room.jacket.wanted).pattern

    suspend fun play() {
        stopped = false
        await(BakeMs) { room.jacket.shown != null }
        if (over) return
        val player = room.state
        player.reset()
        val position = player.position
        val volume = player.volume

        at = Offset(pattern.width * .72f, pattern.playY + 70)
        show()
        move(PufferNylonDemos.ToPlayMs) { onPlay() }
        tap(PufferNylonDemos.PlayHeldMs)
        await { player.playing }
        rest(PufferNylonDemos.ListenMs)

        sweep(volume)
        if (!over && player.volume != volume) player.turnVolume(volume)

        swipe()

        move(PufferNylonDemos.ToPauseMs) { onPlay() }
        tap(PufferNylonDemos.PauseHeldMs)
        await { !player.playing }
        if (!over) player.glideBack(position)
        rest(PufferNylonDemos.GlideMs)
        move(PufferNylonDemos.AwayMs) { Offset(pattern.playX + 60, pattern.playY + 70) }
        await { player.position == position }
        hide()
    }

    private suspend fun tap(held: Long) {
        press()
        rest(held)
        lift()
    }

    private suspend fun sweep(from: Float) {
        move(PufferNylonDemos.ToVolumeMs) { onVolume(from * VolumeChambers) }
        press()
        rest(PufferNylonDemos.GripMs)
        move(PufferNylonDemos.SweepMs) { onVolume(Loudest) }
        rest(PufferNylonDemos.TopMs)
        move(PufferNylonDemos.BackMs) { onVolume(from * VolumeChambers) }
        lift()
        rest(PufferNylonDemos.LetGoMs)
    }

    private suspend fun swipe() {
        move(PufferNylonDemos.ToCoverMs) { onCover(.18f, 34f) }
        press()
        rest(PufferNylonDemos.PinchMs)
        move(PufferNylonDemos.SwipeMs) { onCover(.74f, 0f) }
        lift()
        rest(PufferNylonDemos.SeeCreasesMs)
    }

    private fun onPlay() = Offset(pattern.playX + 4, pattern.playY + 6)

    private fun onVolume(chambers: Float) =
        Offset(
            pattern.coverWidth + pattern.sideWidth + pattern.volumeStep * chambers,
            pattern.volumeTop + VolumeDown,
        )

    // The cover is the stage above the label, or its left side on a wide stage.
    private fun onCover(across: Float, below: Float): Offset {
        val width = if (pattern.wide) pattern.coverWidth else pattern.width
        val foot = if (pattern.wide) pattern.height else pattern.labelTop
        val y = pattern.coverTop + (foot - pattern.coverTop) * .36f
        return Offset(width * across, y + below)
    }

    private fun press() {
        if (over) return
        down = true
        pressing = room.state.down(Finger, at.x, at.y, pattern)
    }

    private fun slide(to: Offset) {
        if (over) return
        at = to
        if (pressing) room.state.move(Finger, to.x, to.y, pattern)
    }

    private fun lift() {
        if (over) return
        down = false
        if (pressing) room.state.up(Finger, at.x, at.y, pattern)
        pressing = false
    }

    private suspend fun show() {
        animate(PufferNylonDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(PufferNylonDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) room.state.cancel()
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun rest(ms: Long) {
        if (!over) delay(ms)
    }

    private suspend fun await(patience: Long = PatienceMs, done: () -> Boolean) {
        var waited = 0L
        while (!over && !done()) {
            if (waited >= patience) {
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
