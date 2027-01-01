package dev.dimvlachos.lab.ribbedglassdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.GlassMark
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.GlassShot
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.GlassTab
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassPictures
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
internal class RibbedGlassHand(
    private val glass: RibbedGlassState,
    private val pictures: RibbedGlassPictures,
) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private var clock = 0L

    suspend fun play(control: String) {
        stopped = false
        when (control) {
            RibbedGlassDemos.Scroll -> scroll()
            RibbedGlassDemos.Lens -> lens()
            RibbedGlassDemos.Door -> door()
            RibbedGlassDemos.Window -> window()
            RibbedGlassDemos.Push -> push()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) glass.cancel()
        pressing = false
        down = false
        shown = 0f
    }

    private fun atHome() = glass.tab == GlassTab.Home && !glass.doorOpen

    private suspend fun scroll() {
        waitFor { pictures.photos != null && glass.layout != null && !glass.moving }
        val stage = glass.layout ?: return
        if (stopped || !atHome()) return
        val low = Offset(stage.width * .6f, stage.height * .72f)
        at = low
        appearAndMove(low, RibbedGlassDemos.ShownMs)
        if (stopped) return
        press()
        move(Offset(stage.width * .58f, stage.height * .3f), RibbedGlassDemos.SwipeMs)
        delay(RibbedGlassDemos.TurnMs)
        move(low, RibbedGlassDemos.SwipeMs)
        delay(RibbedGlassDemos.SettleMs)
        release()
        waitFor { !glass.moving }
    }

    private suspend fun lens() {
        val stage = glass.layout ?: return
        if (stopped || !atHome()) return
        fun tab(tab: GlassTab) =
            Offset(glass.lensX(tab.ordinal.toFloat()), stage.bar.top + stage.bar.height * .46f)
        appearAndMove(tab(GlassTab.Home), RibbedGlassDemos.ToBarMs)
        if (stopped) return
        press()
        delay(RibbedGlassDemos.SettleMs)
        move(tab(GlassTab.Saved), RibbedGlassDemos.ToSavedMs)
        delay(RibbedGlassDemos.OnSavedMs)
        move(tab(GlassTab.Home), RibbedGlassDemos.BackMs)
        delay(RibbedGlassDemos.SetDownMs)
        release()
        delay(RibbedGlassDemos.RestMs)
        waitFor { !glass.moving }
    }

    private suspend fun door() {
        val stage = glass.layout ?: return
        if (stopped || !atHome()) return
        val home = stage.pages[GlassTab.Home.ordinal]
        val first = GlassShot.Citrus.ordinal
        val more = home.marks.first { it.mark == GlassMark.More && it.photo == first }
        val dots = more.rect.center - Offset(0f, glass.scroll(GlassTab.Home))
        if (dots.y < stage.bar.top) {
            appearAndMove(dots, RibbedGlassDemos.ToDotsMs)
            if (stopped) return
            press()
            delay(RibbedGlassDemos.TapMs)
        } else {
            // A short stage has the dots below it, so the finger holds the photo instead.
            val photo = home.photos.first { it.photo == first }.rect
            val middle = Offset(photo.center.x, (stage.top.bottom + stage.bar.top) / 2)
            appearAndMove(middle, RibbedGlassDemos.ToDotsMs)
            if (stopped) return
            press()
            waitFor { glass.doorOpen }
        }
        release()
        delay(RibbedGlassDemos.OpenedMs)
        waitFor { !glass.moving }
    }

    private suspend fun window() {
        val door = glass.layout?.door ?: return
        if (stopped || !glass.doorOpen) return
        fun onDoor(across: Float, under: Float) =
            Offset(door.left + door.width * across, door.top + door.height * under)
        appearAndMove(onDoor(.47f, .48f), RibbedGlassDemos.ToGlassMs)
        if (stopped) return
        press()
        delay(RibbedGlassDemos.HoldMs)
        move(onDoor(.64f, .36f), RibbedGlassDemos.PeekMs)
        delay(RibbedGlassDemos.LookMs)
        release()
        delay(RibbedGlassDemos.LookMs)
        waitFor { !glass.moving }
    }

    private suspend fun push() {
        val stage = glass.layout ?: return
        if (stopped || !glass.doorOpen) return
        fun atGrip(across: Float) = Offset(stage.door.left + stage.door.width * across, stage.grip)
        appearAndMove(atGrip(.25f), RibbedGlassDemos.ToGripMs)
        if (stopped) return
        press()
        move(atGrip(.93f), RibbedGlassDemos.PushMs)
        release()
        vanish()
        waitFor { !glass.doorOpen && !glass.moving }
    }

    private suspend fun press() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped) return
        down = true
        pressing = true
        glass.down(Finger, at, clock)
    }

    private suspend fun release() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped || !pressing) return
        down = false
        pressing = false
        glass.up(Finger, at, clock)
    }

    private suspend fun waitFor(ready: () -> Boolean) {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
    }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        val from = shown
        launch { animate(FadeMs) { shown = from + (1f - from) * it } }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(FadeMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = it * it * (3f - 2f * it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) glass.move(Finger, at, clock)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (stopped) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !stopped) {
            withFrameNanos { now ->
                clock = now / 1_000_000
                p = ((now - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!stopped) frame(p)
        }
    }

    private companion object {
        // No real pointer has a negative id.
        const val Finger = -1L
        const val FadeMs = 200L
    }
}
