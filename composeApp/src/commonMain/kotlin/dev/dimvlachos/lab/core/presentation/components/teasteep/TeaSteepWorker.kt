package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import co.touchlab.kermit.Logger
import kotlin.coroutines.CoroutineContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LemonPause = .25f

internal class TeaBrew(val place: TeaPlace) {
    val liquid = TeaSteepLiquid(place.width, place.height, place.anchor)
    val picture = TeaSteepPicture(liquid)
}

// From start to done the worker alone touches the brew, the input and the times; from done to the
// next start only the main thread does. The two channels pass them over and order the memory.
@Stable
internal class TeaSteepWorker(
    private val state: TeaSteepState,
    private val scope: CoroutineScope,
    private val work: CoroutineContext = Dispatchers.Default,
    log: (String) -> Unit = { Logger.withTag("TeaSteep").i(it) },
    private val brewed: (TeaPlace) -> TeaBrew = ::TeaBrew,
) {
    private val starts = Channel<Unit>(Channel.CONFLATED)
    private val ends = Channel<Unit>(Channel.CONFLATED)
    private var loop: Job? = null

    private val input = TeaInput()
    private var brew: TeaBrew? = null
    private var ready: TeaBrew? = null
    private var liquidMs = 0f
    private var pictureMs = 0f

    private val times = TeaTimes(log)
    private var abandoned = false

    private var shown: TeaSteepPicture? by mutableStateOf(null, neverEqualPolicy())

    // The strength the first picture after a wipe was started from, until that picture is here.
    private var awaited by mutableFloatStateOf(Float.NaN)

    var busy = false
        private set

    val picture: TeaSteepPicture?
        get() = if (brew?.place === state.place) shown else null

    val evenStrength: Float
        get() = if (awaited.isNaN() || brew?.place !== state.place) state.evenStrength else awaited

    // Megabytes and two bitmaps: made as soon as the size is known, so that no touch waits for
    // them.
    suspend fun prepare(place: TeaPlace) {
        ready = withContext(work) { brewed(place) }
    }

    fun frame(dark: Boolean) {
        if (busy) {
            if (ends.tryReceive().isFailure) return
            busy = false
            land()
        }
        if (!state.awake) {
            rest()
            return
        }
        val place = state.place ?: return
        if (brew?.place !== place) {
            val next = ready?.takeIf { it.place === place } ?: return
            shown = null
            awaited = Float.NaN
            brew = next
        }
        if (state.take(input)) start(dark)
    }

    fun reset() {
        state.reset()
        times.drop()
        shown = null
        awaited = Float.NaN
        abandoned = busy
    }

    private fun start(dark: Boolean) {
        input.dark = dark
        if (input.wipe) {
            shown = null
            awaited = input.strength
        }
        times.start(input, state.held)
        if (loop == null) loop = scope.launch(work) { for (start in starts) steep() }
        busy = true
        starts.trySend(Unit)
    }

    private fun steep() {
        val brew = checkNotNull(brew)
        val started = TimeSource.Monotonic.markNow()
        brew.liquid.step(input)
        val stepped = TimeSource.Monotonic.markNow()
        brew.picture.paint(input)
        liquidMs = (stepped - started).inWholeMicroseconds / 1000f
        pictureMs = stepped.elapsedNow().inWholeMicroseconds / 1000f
        ends.trySend(Unit)
    }

    private fun land() {
        val brew = brew
        if (abandoned || brew == null || brew.place !== state.place) {
            abandoned = false
            return
        }
        times.end(liquidMs, pictureMs)
        if (!state.awake) return
        brew.picture.commit()
        shown = brew.picture
        awaited = Float.NaN
    }

    private fun rest() {
        if (shown != null) shown = null
        awaited = Float.NaN
        times.write()
    }
}

private class TeaTimes(private val log: (String) -> Unit) {
    private var counting = false
    private var counted = false
    private var strength = 0f
    private var mode = TeaMode.Steep
    private var held = false
    private var sinceChange = 0f

    private var steps = 0
    private var liquidSum = 0f
    private var liquidWorst = 0f
    private var pictureSum = 0f
    private var pictureWorst = 0f
    private var worst = 0f

    fun start(input: TeaInput, held: Boolean) {
        sinceChange += input.dt
        if (!input.wipe && input.strength != strength) {
            if (!goesOn(input.mode)) {
                write()
                counting = true
            }
            mode = input.mode
            this.held = held
            sinceChange = 0f
        } else {
            this.held = this.held && held
        }
        strength = input.strength
        counted = counting && input.quiet == 0f
    }

    fun end(liquid: Float, picture: Float) {
        if (!counted) return
        steps++
        liquidSum += liquid
        pictureSum += picture
        liquidWorst = max(liquidWorst, liquid)
        pictureWorst = max(pictureWorst, picture)
        worst = max(worst, liquid + picture)
    }

    fun write() {
        if (steps > 0) {
            val mean = (liquidSum + pictureSum) / steps
            log(
                "steep $steps steps, ${tenths(mean)} ms mean, ${tenths(worst)} ms worst " +
                    "(liquid ${tenths(liquidSum / steps)} and ${tenths(liquidWorst)}, " +
                    "pictures ${tenths(pictureSum / steps)} and ${tenths(pictureWorst)})",
            )
        }
        drop()
    }

    fun drop() {
        counting = false
        counted = false
        steps = 0
        liquidSum = 0f
        pictureSum = 0f
        liquidWorst = 0f
        pictureWorst = 0f
        worst = 0f
    }

    // One pull changes the strength many times while the bag is held, one squeeze 11 times a
    // second.
    private fun goesOn(mode: TeaMode): Boolean =
        counting &&
            mode == this.mode &&
            (if (mode == TeaMode.Steep) held else sinceChange < LemonPause)

    private fun tenths(ms: Float): Float = (ms * 10f).roundToInt() / 10f
}
