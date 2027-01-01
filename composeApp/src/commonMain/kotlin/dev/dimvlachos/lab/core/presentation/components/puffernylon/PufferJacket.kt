package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

// Three, so that a core is left for the frames.
internal val PufferBakers = Dispatchers.Default.limitedParallelism(3)

private val log = Logger.withTag("PufferNylon")

private const val FadeSeconds = .3f
private const val DyeRate = 7f
private const val CoverChambers = PufferChamberId.Label - PufferChamberId.Sky

internal class PufferCut(
    val pattern: PufferPattern,
    val textScale: Float,
    context: CoroutineContext,
) {
    val scope = CoroutineScope(context + SupervisorJob(context.job))
    val maps = scope.async { bakePufferMaps(pattern, pufferScale(pattern)) }
}

// A bake writes only into its own set, so one that finishes late is never drawn.
internal class PufferSet(val cut: PufferCut, val dark: Boolean, val song: Int, val volume: Float) {
    val colors = if (dark) PufferNylonColors.Dark else PufferNylonColors.Light
    val pattern: PufferPattern
        get() = cut.pattern

    var lit by mutableStateOf<PufferLit?>(null)
    var job: Job? = null
    var lowIn = 0f
    var highIn = 0f

    fun keeping(songs: Int): PufferSet =
        PufferSet(cut, dark, song, volume).also {
            it.lit = lit?.keeping(songs)
            it.lowIn = lowIn
            it.highIn = highIn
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
internal class PufferJacket(dispatcher: CoroutineDispatcher = PufferBakers) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val atlas =
        scope.async(start = CoroutineStart.LAZY) {
            SpritePen(imageBitmapOf(pufferAtlas(), PufferAtlasWidth, PufferAtlasHeight))
        }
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
            shown = null
            val fresh =
                PufferCut(
                    pufferPattern(width, height, textScale),
                    textScale,
                    scope.coroutineContext,
                )
            cut = fresh
            want(PufferSet(fresh, dark, song, volume))
            return fresh.pattern
        }
        if (wanted?.dark != dark) {
            wanted?.job?.cancel()
            val old = shown
            if (old != null && old.dark == dark) {
                want(old)
            } else {
                if (old != null) {
                    old.job?.cancel()
                    shown = old.keeping(onShow(song))
                }
                want(PufferSet(current, dark, song, volume))
            }
        }
        return current.pattern
    }

    // A false answer may let the loop sleep, so a picture arriving later has to wake it.
    fun advance(dt: Float, air: PufferAir, song: Int): Boolean {
        val next = wanted ?: return false
        if (next !== shown && ready(next, song)) take(next)
        val set = shown ?: return false
        val lit = set.lit ?: return false
        var moving = shares.advance(dt, air, lit.songs)
        val step = dt.coerceAtLeast(0f) / FadeSeconds
        if (appear < 1f) {
            appear = min(1f, appear + step)
            moving = true
            if (appear == 1f) log.i { "shown" }
        }
        if (set.lowIn < 1f && lit.whole(PufferLevel.Low, lit.song)) {
            set.lowIn = min(1f, set.lowIn + step)
            moving = true
        }
        if (set.highIn < 1f && lit.whole(PufferLevel.High, lit.song)) {
            set.highIn = min(1f, set.highIn + step)
            moving = true
        }
        return moving
    }

    fun close() {
        scope.cancel()
        cut = null
        wanted = null
        shown = null
    }

    private fun onShow(song: Int): Int {
        var songs = 1 shl song
        for (i in shares.of.indices) if (shares.of[i] > 0f) songs = songs or (1 shl i % Songs)
        return songs
    }

    private fun ready(set: PufferSet, song: Int): Boolean {
        val lit = set.lit ?: return false
        if (shown == null) return true
        val needed = onShow(song) or (1 shl set.song)
        return (0 until Songs).all { needed shr it and 1 == 0 || lit.whole(it) }
    }

    private fun take(set: PufferSet) {
        if (shown == null) {
            shares.showOnly(set.song)
            appear = 0f
        } else {
            set.lowIn = 1f
            set.highIn = 1f
        }
        shown = set
    }

    private fun want(set: PufferSet) {
        wanted = set
        bake(set)
    }

    private fun bake(set: PufferSet) {
        atlas.start()
        set.job =
            set.cut.scope.launch {
                val started = TimeSource.Monotonic.markNow()
                val maps = set.cut.maps.await()
                val first = pufferFirstPieces(set.song, set.volume)
                val before = set.lit
                var lit =
                    before
                        ?: PufferLit(
                            PufferJacketPainter(maps, set.colors, atlas.await()),
                            set.song,
                            first,
                        )
                val later = pufferLaterPieces(set.song).filterNot { lit.holds(it) }
                if (before != null && later.isEmpty()) return@launch
                val heights = FloatArray(maps.width * maps.height)
                suspend fun add(piece: PufferPiece) {
                    val picture = bakePufferPicture(maps, heights, piece, set.song, set.colors)
                    lit = lit.with(piece.level, piece.song, picture)
                }
                if (before == null) {
                    for (piece in first) add(piece)
                    set.lit = lit
                    log.i {
                        "baked first ${maps.width}x${maps.height} in " +
                            "${started.elapsedNow().inWholeMilliseconds} ms"
                    }
                }
                for (piece in later) {
                    add(piece)
                    set.lit = lit
                }
                log.i { "baked all in ${started.elapsedNow().inWholeMilliseconds} ms" }
            }
    }
}
