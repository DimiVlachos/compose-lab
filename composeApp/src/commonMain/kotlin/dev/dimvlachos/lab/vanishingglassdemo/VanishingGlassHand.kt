package dev.dimvlachos.lab.vanishingglassdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.GlassObject
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.ObjectShape
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.OilOff
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.OilRest
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.VanishingGlassState
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The finger that plays the demo, in dp from the photo's corner, through the same calls a real one
// makes.
@Stable
internal class VanishingGlassHand(private val glass: VanishingGlassState) {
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
            VanishingGlassDemos.Circle -> circle()
            VanishingGlassDemos.Pour -> pour()
            VanishingGlassDemos.Bring -> bring()
        }
    }

    fun stop() {
        stopped = true
        if (pressing) glass.cancel(Finger)
        pressing = false
        down = false
        shown = 0f
    }

    private suspend fun circle() {
        if (!waitFor { glass.ready && glass.photoWidth > 0f }) return
        // The tour starts on the photo as it was taken, whatever was left on it.
        if (!glass.asShot) {
            glass.restore()
            if (!waitFor { glass.asShot }) return
        }
        val box = figure().box
        val cx = box.center.x
        val cy = box.center.y
        val rx = min(box.width / 2 + .035f, .965f - cx)
        val ry = box.height / 2 + .035f
        fun round(a: Float) =
            photo(
                cx + rx * cos(a) * (1 + .04f * sin(a * 2)),
                cy + ry * sin(a) * (1 + .03f * cos(a * 3)),
            )
        at = photo(.5f, .8f)
        appearAndMove(round(-1.9f), VanishingGlassDemos.ToFigureMs)
        press()
        delay(VanishingGlassDemos.PressMs)
        animate(VanishingGlassDemos.CircleMs) {
            at = round(-1.9f - 6.35f * (it + (easeInOut(it) - it) * .6f))
            drag()
        }
        release()
        delay(VanishingGlassDemos.AfterCircleMs)
        move(photo(.5f, 1 - OilRest), VanishingGlassDemos.ToRestMs)
        if (!waitFor { glass.rawColour(Figure) >= 1f }) return
        delay(VanishingGlassDemos.OnGlassMs)
    }

    private suspend fun pour() {
        if (!waitFor { glass.ready && glass.isGlass(Figure) && glass.rawColour(Figure) >= 1f })
            return
        val box = figure().box
        press()
        delay(VanishingGlassDemos.GrabMs)
        move(photo(.5f, box.center.y + .02f), VanishingGlassDemos.ToWaistMs)
        delay(VanishingGlassDemos.HoldMs)
        move(photo(.5f, box.top - .05f), VanishingGlassDemos.PastHeadMs)
        release()
        move(at + Offset(20f, 50f), VanishingGlassDemos.AwayMs)
        vanish()
        if (!waitFor { glass.level >= 1f }) return
        delay(VanishingGlassDemos.GoneMs)
    }

    private suspend fun bring() {
        if (!waitFor { glass.ready && glass.level >= 1f }) return
        at = photo(.5f, .2f)
        appearAndMove(photo(.5f, .045f), VanishingGlassDemos.ToTopMs)
        press()
        delay(VanishingGlassDemos.GrabMs)
        move(photo(.5f, 1 - OilRest - .02f), VanishingGlassDemos.PullDownMs)
        release()
        delay(VanishingGlassDemos.RestMs)
        val points = figure().points
        val i = (points.size / 2 * .42f).toInt() * 2
        move(photo(points[i], points[i + 1]), VanishingGlassDemos.ToGlassMs)
        press()
        delay(VanishingGlassDemos.TapMs)
        release()
        delay(VanishingGlassDemos.AfterTapMs)
        move(photo(.62f, .8f), VanishingGlassDemos.PutAwayMs)
        vanish()
        waitFor { glass.rawColour(Figure) <= 0f && glass.level <= OilOff + .001f }
    }

    private fun figure(): ObjectShape = checkNotNull(glass.images).shapes[Figure]

    // A place on the photo, u and v from 0 to 1.
    private fun photo(u: Float, v: Float) = Offset(u * glass.photoWidth, v * glass.photoHeight)

    private suspend fun press() {
        clock = withFrameNanos { it / 1_000_000 }
        if (stopped) return
        // A finger that had left comes back where it is.
        shown = 1f
        down = true
        pressing = true
        glass.down(at.x, at.y, Finger, clock)
    }

    private fun drag() {
        if (pressing) glass.move(at.x, at.y, Finger, clock)
    }

    private fun release() {
        if (stopped || !pressing) return
        down = false
        pressing = false
        glass.up(at.x, at.y, Finger, clock)
    }

    // Polls [ready] for up to 12 s, longer than any of the editor's moves.
    private suspend fun waitFor(ready: () -> Boolean): Boolean {
        var waited = 0L
        while (!ready() && waited < 12_000L && !stopped) {
            delay(40)
            waited += 40
        }
        return !stopped && ready()
    }

    private suspend fun appearAndMove(to: Offset, ms: Long) = coroutineScope {
        val from = shown
        launch { animate(VanishingGlassDemos.FadeMs) { shown = from + (1f - from) * it } }
        move(to, ms)
    }

    private suspend fun vanish() {
        val from = shown
        animate(VanishingGlassDemos.FadeMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = easeInOut(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            drag()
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
        val Figure = GlassObject.PasserBy.ordinal
    }
}

private fun easeInOut(t: Float): Float {
    val back = 2f - 2f * t
    return if (t < .5f) 4f * t * t * t else 1f - back * back * back / 2f
}
