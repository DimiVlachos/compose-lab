package dev.dimvlachos.lab.coldbreathdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathScript
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathSpots
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathState
import dev.dimvlachos.lab.core.presentation.components.coldbreath.FullPullOfFilm
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ScrubInset
import dev.dimvlachos.lab.core.presentation.components.coldbreath.lerp
import dev.dimvlachos.lab.core.presentation.components.coldbreath.smooth
import kotlinx.coroutines.delay

// The tour's finger. It does what a hand would to the film, and draws nothing itself.
@Stable
internal class ColdBreathHand(
    private val film: ColdBreathState,
    private val spots: ColdBreathSpots,
    private val tour: DemoState,
) {
    // In pixels from the player's top left.
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var held = Held.Nothing
    private var frameMillis = 0L

    // How far the drag has gone, in full pulls below [top], and the film it took hold of. Its
    // moves count in that one, so a stage turned under the finger leaves the pull as it was.
    private var reach = 0f
    private var gripTop = 0f
    private var gripPull = 0f

    // From the tour's first tap to its end, waits included.
    private var touring = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    private val filmWidth: Float
        get() = spots.film.width / spots.density

    private val filmHeight: Float
        get() = spots.film.height / spots.density

    private val fullPull: Float
        get() = FullPullOfFilm * filmHeight

    private val top: Float
        get() = .30f * filmHeight

    suspend fun play(control: String) {
        stopped = false
        touring = true
        if (spots.film.isEmpty) return
        when (control) {
            ColdBreathDemos.Play -> start()
            ColdBreathDemos.Pull -> pull()
            ColdBreathDemos.Push -> push()
            ColdBreathDemos.Rewind -> rewind()
        }
    }

    // Lets go of everything, and says whether a tour was under way.
    fun stop(): Boolean {
        val was = touring
        touring = false
        stopped = true
        release(cancelled = true)
        down = false
        shown = 0f
        return was
    }

    private suspend fun start() {
        if (over) return
        at = Offset(spots.player.width * .8f, spots.player.height * .75f)
        show()
        move(spots.play.center - spots.player.topLeft, ColdBreathDemos.ToButtonMs)
        press()
        if (over) return
        if (!film.playing) film.togglePlay()
        hide()
        awaitFilm { film.position >= SecondWord }
    }

    private suspend fun pull() {
        if (over) return
        at = onFilm(filmWidth / 2 + 30, top + 60)
        show()
        move(pulled(0f), ColdBreathDemos.ReachMs)
        grab(0f)
        delay(ColdBreathDemos.GripMs)
        drag(.55f, ColdBreathDemos.PullMs)
        delay(ColdBreathDemos.LookMs)
        drag(.28f, ColdBreathDemos.BackMs)
        drag(1.06f, ColdBreathDemos.DownMs)
        release()
        hide()
        awaitFilm { film.cold == 1f && film.position >= ThirdLineSettled }
    }

    private suspend fun push() {
        if (over) return
        at = pulled(1.06f)
        show()
        delay(ColdBreathDemos.TakeMs)
        grab(1.06f)
        delay(ColdBreathDemos.TakeGripMs)
        drag(-.02f, ColdBreathDemos.PushMs)
        release()
        awaitFilm { film.cold == 0f }
        move(spots.play.center - spots.player.topLeft, ColdBreathDemos.ToButtonMs)
        press()
        if (over) return
        if (film.playing) film.togglePlay()
    }

    private suspend fun rewind() {
        if (over) return
        val from = film.position / ColdBreathScript.duration
        val to = ColdBreathState.StartPosition / ColdBreathScript.duration
        show()
        move(onScrubber(from), ColdBreathDemos.ToScrubberMs)
        if (over) return
        down = true
        held = Held.Scrubber
        film.scrubStart(from)
        move(onScrubber(to), ColdBreathDemos.ScrubMs) { film.scrubTo(lerp(from, to, it)) }
        release()
        hide()
        if (!over) touring = false
    }

    private fun onFilm(x: Float, y: Float): Offset =
        spots.film.topLeft - spots.player.topLeft + Offset(x, y) * spots.density

    private fun pulled(part: Float): Offset = onFilm(filmWidth / 2, top + part * fullPull)

    private fun onScrubber(part: Float): Offset {
        val inset = ScrubInset * spots.density
        val x = spots.scrubber.left + inset + part * (spots.scrubber.width - 2 * inset)
        return Offset(x, spots.scrubber.top + 15 * spots.density) - spots.player.topLeft
    }

    private suspend fun grab(part: Float) {
        if (over) return
        val millis = withFrameNanos { it } / 1_000_000
        if (over) return
        frameMillis = millis
        down = true
        held = Held.Film
        reach = part
        gripTop = top
        gripPull = fullPull
        val y = gripTop + part * gripPull
        film.pointerDown(filmWidth / 2, y, HandId, millis, gripPull, mute = true)
    }

    private suspend fun drag(to: Float, ms: Long) {
        val from = reach
        animate(ms) {
            reach = lerp(from, to, smooth(0f, 1f, it))
            at = pulled(reach)
            film.pointerMove(gripTop + reach * gripPull, HandId, frameMillis)
        }
    }

    private fun release(cancelled: Boolean = false) {
        when (held) {
            Held.Film -> film.pointerUp(filmWidth / 2, HandId, frameMillis, cancelled = cancelled)
            Held.Scrubber -> film.scrubEnd()
            Held.Nothing -> Unit
        }
        held = Held.Nothing
        down = false
    }

    private suspend fun press() {
        if (over) return
        down = true
        delay(ColdBreathDemos.PressMs)
        down = false
    }

    private suspend fun show() {
        val from = shown
        animate(ColdBreathDemos.ShowMs) { shown = lerp(from, 1f, it) }
    }

    private suspend fun hide() {
        val from = shown
        animate(ColdBreathDemos.ShowMs) { shown = from * (1 - it) }
    }

    private suspend fun move(to: Offset, ms: Long, also: (Float) -> Unit = {}) {
        val from = at
        animate(ms) {
            val part = smooth(0f, 1f, it)
            at = from + (to - from) * part
            also(part)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var part = 0f
        while (part < 1f && !over) {
            withFrameNanos { now ->
                frameMillis = now / 1_000_000
                part = ((now - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!over) frame(part)
        }
    }

    private suspend fun awaitFilm(shows: () -> Boolean) {
        var waited = 0L
        while (!over && !shows()) {
            if (waited >= LongestWaitMs) {
                tour.endReplay()
                stop()
                film.reset()
                return
            }
            delay(PollMs)
            waited += PollMs
        }
    }

    private enum class Held {
        Nothing,
        Film,
        Scrubber,
    }

    private companion object {
        const val HandId = -1L
        const val PollMs = 40L
        const val LongestWaitMs = 30_000L

        // A word's forming, holding and falling.
        const val SettleSeconds = .36f + .52f + 1.35f

        val SecondWord: Float
            get() =
                ColdBreathScript.words.filter { it.start >= ColdBreathState.StartPosition }[1].start

        val ThirdLineSettled: Float
            get() = ColdBreathScript.lines[2].words.last().start + SettleSeconds
    }
}
