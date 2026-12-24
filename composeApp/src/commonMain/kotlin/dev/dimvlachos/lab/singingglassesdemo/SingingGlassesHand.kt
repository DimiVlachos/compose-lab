package dev.dimvlachos.lab.singingglassesdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.RecordingLog
import dev.dimvlachos.lab.core.presentation.components.singingglasses.BandCount
import dev.dimvlachos.lab.core.presentation.components.singingglasses.CardHeight
import dev.dimvlachos.lab.core.presentation.components.singingglasses.CardY
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassPreset
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassesLayout
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassesState
import kotlinx.coroutines.delay

// Its own pointer: a real finger's id is never negative.
private const val Finger = -1L
private const val LiftedBand = 3
private const val LiftedDb = 7f
private const val TappedBand = 1
private const val TappedDb = -6f
private const val WaitMs = 12_000L

@Stable
internal class SingingGlassesHand(
    private val glasses: GlassesState,
    private val artReady: () -> Boolean,
) {
    // In dp of the stage, as the glasses' layout is.
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    suspend fun play(control: String) {
        stopped = false
        waitFor(control) { artReady() && glasses.layout != null && glasses.still }
        val layout = glasses.layout ?: return
        if (stopped) return
        when (control) {
            SingingGlassesDemos.Play -> startSong(layout)
            SingingGlassesDemos.Lift -> lift(layout)
            SingingGlassesDemos.Rims -> rims(layout)
            SingingGlassesDemos.Tap -> tap(layout)
            SingingGlassesDemos.Flat -> pour(layout, GlassPreset.Flat)
            SingingGlassesDemos.Vocal -> pour(layout, GlassPreset.Vocal)
            SingingGlassesDemos.Custom -> pour(layout, GlassPreset.Custom)
            SingingGlassesDemos.Catch -> catch(layout)
            SingingGlassesDemos.Warm -> {
                pick(layout, GlassPreset.Warm)
                move(
                    Offset(layout.width * .6f, layout.height * .97f),
                    SingingGlassesDemos.LeaveMs,
                )
                hide()
            }
        }
    }

    private suspend fun startSong(layout: GlassesLayout) {
        at = Offset(layout.width * .8f, layout.height * .5f)
        show()
        val button = Offset(layout.columnWidth - 44, CardY + CardHeight / 2)
        move(button, SingingGlassesDemos.ToPlayMs)
        if (stopped) return
        down = true
        delay(SingingGlassesDemos.PressMs)
        down = false
        if (stopped) return
        if (!glasses.playing) glasses.togglePlay()
        delay(SingingGlassesDemos.AfterPlayMs)
    }

    private suspend fun lift(layout: GlassesLayout) {
        show()
        val x = layout.centre(LiftedBand)
        fun below(db: Float) = Offset(x, layout.rimY + layout.levelY(db) + 10)
        move(below(glasses.glasses[LiftedBand].level), SingingGlassesDemos.ToGlassMs)
        if (stopped) return
        press()
        delay(SingingGlassesDemos.GrabMs)
        move(below(LiftedDb), SingingGlassesDemos.LiftMs)
        delay(SingingGlassesDemos.RestMs)
        if (stopped) return
        release()
        delay(SingingGlassesDemos.AfterLiftMs)
    }

    private suspend fun tap(layout: GlassesLayout) {
        show()
        val level = Offset(layout.centre(TappedBand), layout.rimY + layout.levelY(TappedDb))
        move(level, SingingGlassesDemos.ToTapMs)
        if (stopped) return
        press()
        delay(SingingGlassesDemos.TapMs)
        if (stopped) return
        release()
        delay(SingingGlassesDemos.SeeTappedMs)
    }

    private suspend fun pour(layout: GlassesLayout, preset: GlassPreset) {
        pick(layout, preset)
        move(Offset(layout.width * .5f, layout.height * .95f), SingingGlassesDemos.AsideMs)
        delay(SingingGlassesDemos.SeePouredMs)
    }

    // Held longer than a tap, so the glass keeps the water it is caught with.
    private suspend fun catch(layout: GlassesLayout) {
        pick(layout, GlassPreset.Bass)
        val middle = Offset(layout.centre(LiftedBand), layout.rimY + layout.levelY(0f))
        move(middle, SingingGlassesDemos.ToCatchMs)
        if (stopped) return
        press()
        delay(SingingGlassesDemos.CatchMs)
        if (stopped) return
        release()
        delay(SingingGlassesDemos.SeeCaughtMs)
    }

    private suspend fun rims(layout: GlassesLayout) {
        show()
        val y = layout.rimY + 2
        move(Offset(layout.centre(0) - 14, y), SingingGlassesDemos.ToRimMs)
        if (stopped) return
        press()
        move(Offset(layout.centre(BandCount - 1) + 10, y), SingingGlassesDemos.SlideMs)
        if (stopped) return
        release()
        delay(SingingGlassesDemos.AfterSlideMs)
    }

    private suspend fun pick(layout: GlassesLayout, preset: GlassPreset) {
        show()
        val slot = (layout.columnWidth - 34) / GlassPreset.entries.size
        move(
            Offset(17 + slot * (preset.ordinal + .5f), layout.height - 61),
            SingingGlassesDemos.ToPresetMs,
        )
        if (stopped) return
        down = true
        delay(SingingGlassesDemos.PressMs)
        down = false
        if (!stopped) glasses.choose(preset)
    }

    private fun press() {
        down = true
        pressing = true
        glasses.down(at.x, at.y, Finger)
    }

    private fun release() {
        down = false
        pressing = false
        glasses.release(Finger)
    }

    private suspend fun waitFor(step: String, ready: () -> Boolean) {
        var waited = 0L
        while (!stopped && !ready() && waited < WaitMs) {
            delay(40)
            waited += 40
        }
        if (waited >= WaitMs && !stopped && !ready()) {
            RecordingLog.waited(SingingGlassesDemos.Id, step, WaitMs / 1000)
        }
    }

    private suspend fun show() {
        if (shown < 1f) animate(SingingGlassesDemos.ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(SingingGlassesDemos.ShowMs) { shown = from * (1 - it) }
    }

    fun stop() {
        stopped = true
        if (pressing) glasses.release(Finger, cancel = true)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = if (it < .5f) 2 * it * it else 1 - (-2 * it + 2) * (-2 * it + 2) / 2
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) glasses.move(at.x, at.y, Finger)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { t -> p = ((t - start) / 1e6f / ms).coerceIn(0f, 1f) }
            if (!stopped) frame(p)
        }
    }
}
