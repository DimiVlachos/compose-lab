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
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassPreset
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassesLayout
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassesState
import kotlinx.coroutines.delay

// Its own pointer: a real finger's id is never negative.
private const val Finger = -1L
private const val LiftedBand = 3
private const val LiftedDb = 7f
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
            SingingGlassesDemos.Lift -> lift(layout)
            SingingGlassesDemos.Rims -> rims(layout)
            SingingGlassesDemos.Flat -> {
                pick(layout, GlassPreset.Flat)
                move(
                    Offset(layout.width * .5f, layout.height * .95f),
                    SingingGlassesDemos.AsideMs,
                )
                delay(SingingGlassesDemos.SeeFlatMs)
            }
            SingingGlassesDemos.Bass -> {
                pick(layout, GlassPreset.Bass)
                delay(SingingGlassesDemos.SeeBassMs)
            }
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

    private suspend fun lift(layout: GlassesLayout) {
        at = Offset(layout.width * .8f, layout.height * .8f)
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
