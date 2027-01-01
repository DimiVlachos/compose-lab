package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

// Three, so that a core is left for the frames.
internal val PufferBakers = Dispatchers.Default.limitedParallelism(3)

private val log = Logger.withTag("PufferNylon")

private const val FadeSeconds = .3f
private const val ThinSeconds = .15f
private const val DyeRate = 7f
private const val CoverChambers = PufferChamberId.Label - PufferChamberId.Sky

internal class PufferCut(
    val pattern: PufferPattern,
    val textScale: Float,
    context: CoroutineContext,
    slopes: Deferred<FloatArray>,
    makeTouched: (PufferMaps, CoroutineScope) -> PufferTouched,
) {
    val scope = CoroutineScope(context + SupervisorJob(context.job))
    val maps = scope.async { bakePufferMaps(pattern, pufferScale(pattern), slopes.await()) }
    // Its strips and tables are too much to make in a frame.
    val making = scope.async { makeTouched(maps.await(), scope).also { touched = it } }

    @Volatile
    var touched: PufferTouched? = null
        private set
}

// A bake writes only into its own set, so one that finishes late is never drawn.
internal class PufferSet(
    cut: PufferCut,
    val dark: Boolean,
    val song: Int,
    val volume: Float,
    // What to bake, as [PufferLit.held] has it. Only the main thread changes it.
    @Volatile var asks: Int,
) {
    val colors = if (dark) PufferNylonColors.Dark else PufferNylonColors.Light
    val pattern = cut.pattern

    // Null once let go: a state may still hold the set, and the cut holds the maps and the tiles.
    var cut: PufferCut? = cut
        private set

    @Volatile private var dropped = false

    // Not a state itself: a state holds on to its last value but one, and these are megabytes.
    @Volatile private var pictures: PufferLit? = null
    private var published by mutableIntStateOf(0)

    var lit: PufferLit?
        get() {
            published
            return pictures
        }
        set(value) {
            pictures = value
            // Read after the write, as a worker may be in here while the set is let go.
            if (dropped) pictures = null else published++
        }

    var job: Job? = null
    var lowIn = 0f
    val highIn = FloatArray(Songs)

    private var thinning: Thinning? = null
    // Asked for while a bake ran, which may have looked for the last time.
    var askedLate = false
        private set

    // The same pictures on their way out: of what is not on show nothing is left, and of the other
    // pressures, once they have faded, only the chambers that rest there.
    fun leaving(songs: Int, volume: Float): PufferSet {
        val thinning = Thinning()
        val cut = checkNotNull(cut)
        val out = PufferSet(cut, dark, song, volume, asks = 0)
        lit?.let { lit ->
            val row = ((1 shl VolumeChambers) - 1) shl PufferChamberId.Volume
            val rest = pufferFirstPieces(song, volume).associate { it.level to it.chambers }
            fun kept(level: Int, first: Int, allIn: Boolean): Int {
                val wanted = (rest[level] ?: 0) or row
                return if (allIn) wanted else wanted and first
            }
            val few =
                lit.keeping(
                    songs,
                    kept(PufferLevel.Low, lit.firstLow, lowIn >= 1f),
                    kept(PufferLevel.High, lit.firstHigh, highIn[song] >= 1f),
                )
            out.lit = few
            out.job = cut.scope.launch { thinning.lit = few.thin(cut.maps.await()) }
        }
        out.lowIn = lowIn
        highIn.copyInto(out.highIn)
        out.thinning = thinning
        return out
    }

    fun stay() {
        thinning = null
    }

    fun letGo() {
        job?.cancel()
        thinning = null
        dropped = true
        cut = null
        // Untold: a composition that lets go would clash with a worker that has just told.
        pictures = null
    }

    // True when a bake has to run for what is now wanted.
    fun ask(wanted: Int): Boolean {
        val lit = lit ?: return false
        val done = job?.isCompleted != false
        if (wanted and asks.inv() != 0) {
            asks = asks or wanted
            if (!done) askedLate = true
        }
        if (asks and lit.held.inv() == 0) askedLate = false
        else if (done) {
            askedLate = false
            return true
        }
        return false
    }

    // True while the other pressures are on their way in or out.
    fun fade(dt: Float): Boolean {
        val lit = lit ?: return false
        val out = thinning
        if (out != null) {
            val step = dt / ThinSeconds
            lowIn = max(0f, lowIn - step)
            var most = lowIn
            for (s in highIn.indices) {
                highIn[s] = max(0f, highIn[s] - step)
                most = max(most, highIn[s])
            }
            val thin = out.lit
            if (most > 0f || thin == null) return lit !== thin
            if (lit !== thin) this.lit = thin
            return false
        }
        val step = dt / FadeSeconds
        var moving = false
        // All the songs share this one, so none may be short of its low picture.
        if (lowIn < 1f && lit.songs and lit.held.inv() == 0) {
            lowIn = min(1f, lowIn + step)
            moving = true
        }
        for (s in highIn.indices) {
            if (highIn[s] >= 1f || !lit.whole(PufferLevel.High, s)) continue
            highIn[s] = min(1f, highIn[s] + step)
            moving = true
        }
        return moving
    }

    private class Thinning {
        @Volatile var lit: PufferLit? = null
    }
}

// The air's own shares would leave a hole where a song has no picture yet, so these wait for it.
internal class PufferShares {
    val of = FloatArray(CoverChambers * Songs)
    private val behind = BooleanArray(CoverChambers)

    fun showOnly(song: Int) {
        for (i in of.indices) of[i] = if (i % Songs == song) 1f else 0f
        behind.fill(true)
    }

    // [ready] has a bit for each song that can be drawn. True while the cover is still changing.
    fun advance(dt: Float, air: PufferAir, ready: Int): Boolean {
        val part = 1f - exp(-dt * DyeRate)
        var moving = false
        for (cover in 0 until CoverChambers) {
            val chamber = PufferChamberId.Sky + cover
            var offered = 0f
            var all = true
            for (song in 0 until Songs) {
                val goal = air.share(chamber, song)
                if (ready shr song and 1 != 0) offered += goal else if (goal > 0f) all = false
            }
            if (!all) behind[cover] = true
            if (!behind[cover]) {
                for (song in 0 until Songs) of[cover * Songs + song] = air.share(chamber, song)
                continue
            }
            if (offered <= 0f) continue
            var far = 0f
            for (song in 0 until Songs) {
                val goal = if (ready shr song and 1 != 0) air.share(chamber, song) / offered else 0f
                val at = cover * Songs + song
                of[at] += (goal - of[at]) * part
                far = max(far, abs(goal - of[at]))
            }
            if (far >= .003f) {
                moving = true
                continue
            }
            for (song in 0 until Songs) {
                of[cover * Songs + song] =
                    if (ready shr song and 1 != 0) air.share(chamber, song) / offered else 0f
            }
            if (all) behind[cover] = false
        }
        return moving
    }
}

// Not tied to a composition: what it has baked outlives one, until it is closed.
internal class PufferJacket(
    dispatcher: CoroutineDispatcher = PufferBakers,
    private val makeTouched: (PufferMaps, CoroutineScope) -> PufferTouched = { maps, scope ->
        PufferTouched(maps, scope)
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val atlas =
        scope.async(start = CoroutineStart.LAZY) {
            SpritePen(imageBitmapOf(pufferAtlas(), PufferAtlasWidth, PufferAtlasHeight))
        }
    private val slopes = scope.async(start = CoroutineStart.LAZY) { pufferSlopes() }
    private var cut: PufferCut? = null

    var wanted by mutableStateOf<PufferSet?>(null)
        private set

    var shown by mutableStateOf<PufferSet?>(null)
        private set

    var appear by mutableFloatStateOf(0f)
        private set

    val shares = PufferShares()

    val ground: Color?
        get() = (shown ?: wanted)?.colors?.app

    // Main thread only, as advance is.
    fun fit(
        width: Float,
        height: Float,
        textScale: Float,
        dark: Boolean,
        song: Int,
        volume: Float,
    ): PufferPattern {
        val current = cut
        if (
            current == null ||
                current.pattern.width != width ||
                current.pattern.height != height ||
                current.textScale != textScale
        ) {
            current?.scope?.cancel()
            wanted?.letGo()
            shown?.letGo()
            shown = null
            val fresh =
                PufferCut(
                    pufferPattern(width, height, textScale),
                    textScale,
                    scope.coroutineContext,
                    slopes,
                    makeTouched,
                )
            cut = fresh
            want(PufferSet(fresh, dark, song, volume, EverySong or overfull(1 shl song)))
            return fresh.pattern
        }
        if (wanted?.dark != dark) {
            val old = shown
            if (wanted !== old) wanted?.letGo()
            if (old == null) {
                want(PufferSet(current, dark, song, volume, EverySong or overfull(1 shl song)))
            } else if (old.dark == dark) {
                old.stay()
                old.asks = EverySong or overfull(onShow(song))
                want(old)
            } else {
                val songs = onShow(song)
                shown = old.leaving(songs, volume)
                old.letGo()
                want(PufferSet(current, dark, song, volume, songs or overfull(songs)))
            }
        }
        return current.pattern
    }

    // A false answer may let the loop sleep, so a picture arriving later has to wake it.
    fun advance(dt: Float, state: PufferPlayerState): Boolean {
        val next = wanted ?: return false
        val touched = next.cut?.touched
        touched?.land(state.fingers)
        val ready = next !== shown && ready(next, state.song)
        if (ready && (shown == null || touched?.isLit(next.dark) == true)) take(next)
        val set = shown
        val lit = set?.lit
        if (lit == null) {
            // Or its first crease would run from wherever the finger came down.
            state.fingers.seen()
            return false
        }
        var moving = shares.advance(dt, state.air, lit.songs)
        if (next.ask(asks(next, state.song))) bake(next)
        if (next.askedLate) moving = true
        val target = if (ready) next.dark else set.dark
        if (touched?.advance(dt, state, shares.of, set.dark, target) == true) moving = true
        val step = dt.coerceAtLeast(0f) / FadeSeconds
        if (appear < 1f) {
            appear = min(1f, appear + step)
            moving = true
            if (appear == 1f) log.i { "shown" }
        }
        if (set.fade(dt.coerceAtLeast(0f))) moving = true
        return moving
    }

    fun close() {
        scope.cancel()
        wanted?.letGo()
        shown?.letGo()
        cut = null
        wanted = null
        shown = null
    }

    private fun onShow(song: Int): Int {
        var songs = 1 shl song
        for (i in shares.of.indices) if (shares.of[i] > 0f) songs = songs or (1 shl i % Songs)
        return songs
    }

    // Until [set] is on show it needs no more than what is; an overfull cover waits for its song.
    private fun asks(set: PufferSet, song: Int): Int {
        val songs = onShow(song) or (1 shl set.song)
        return overfull(songs) or if (set === shown) EverySong else songs
    }

    private fun ready(set: PufferSet, song: Int): Boolean {
        val lit = set.lit ?: return false
        return shown == null || asks(set, song) and lit.held.inv() == 0
    }

    private fun take(set: PufferSet) {
        val old = shown
        shown = set
        if (old == null) {
            shares.showOnly(set.song)
            appear = 0f
            return
        }
        set.lowIn = 1f
        for (song in set.highIn.indices) {
            if (set.lit?.whole(PufferLevel.High, song) == true) set.highIn[song] = 1f
        }
        old.letGo()
    }

    private fun want(set: PufferSet) {
        wanted = set
        bake(set)
    }

    private fun bake(set: PufferSet) {
        val cut = set.cut ?: return
        atlas.start()
        val first = if (shown == null) pufferFirstPieces(set.song, set.volume) else emptyList()
        set.job =
            cut.scope.launch {
                val started = TimeSource.Monotonic.markNow()
                fun took() = "${started.elapsedNow().inWholeMilliseconds} ms"
                val maps = cut.maps.await()
                val before = set.lit
                var lit =
                    before
                        ?: PufferLit(
                            PufferJacketPainter(maps, set.colors, atlas.await()),
                            set.song,
                            first,
                        )
                val heights = FloatArray(maps.width * maps.height)
                val pixels = IntArray(maps.width * maps.height)
                suspend fun add(piece: PufferPiece) {
                    val picture =
                        bakePufferPicture(maps, heights, piece, set.song, set.colors, pixels)
                    lit = lit.with(piece.level, piece.song, picture)
                }
                suspend fun publish() {
                    cut.making.await()
                    ensureActive()
                    set.lit = lit
                }
                if (before == null && first.isNotEmpty()) {
                    for (piece in first) add(piece)
                    publish()
                    log.i { "baked first ${maps.width}x${maps.height} in ${took()}" }
                }
                while (true) {
                    val piece =
                        pufferPieces(set.song, set.asks).firstOrNull { !lit.holds(it) } ?: break
                    add(piece)
                    publish()
                }
                log.i { "baked all in ${took()}" }
            }
    }
}
