@file:OptIn(ExperimentalAtomicApi::class)
@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.CornersPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.IndicesPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelTile
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

// Inline on purpose: a JIT-only phone can leave small functions in hot loops interpreted.

internal const val PufferStripTiles = 32
internal const val PufferPoolSize = 20 * PufferStripTiles
internal const val FewestTiles = 8
internal const val MostTiles = 96

// A cover's songs in the light theme, then in the dark one. Cloth outside the cover is the same in
// every song and always takes the first.
internal const val PufferDyeCount = 2 * Songs

private const val Workers = 3
// Measured on the OnePlus 7T Pro with three workers, for the first job.
private const val FirstNanosPerPixel = 251f
private const val FrameShare = .8f
private const val Learning = .3f
private const val RecentFrames = 32
private const val UsualFrame = 1f / 60f
private const val LongestFrame = .15f

// A change smaller than this is not worth lighting a tile for.
private const val Least = .015f
private const val Waiting = .006f
private const val New = 9f
private const val NewDye = 5f
private const val IconMoved = 3f
// How far, in dp, the cloth that shades a tile may move before the tile is lit again for it.
private const val Shaded = .04f
// Pressures this close to the last job's count as unchanged, so that the loop can sleep.
private const val SameAir = .002f
private const val Gone = .004f
private const val IconReach = 30f

private const val Across = 3
private const val Points = 5
private const val FingerFloats = 3
private const val AirAt = Across * Across * 2
private const val FingersAt = AirAt + Points
private const val IconAt = FingersAt + FingerSlots * FingerFloats
private const val KeptFloats = IconAt + 1

private val started = TimeSource.Monotonic.markNow()

private fun nanosSinceStart() = started.elapsedNow().inWholeNanoseconds

internal fun pufferTilesAllowed(
    frameNanos: Float,
    spentNanos: Float,
    nanosPerPixel: Float,
    tilePixels: Int,
): Int =
    ((frameNanos * FrameShare - spentNanos) / (max(nanosPerPixel, 1f) * tilePixels))
        .toInt()
        .coerceIn(FewestTiles, MostTiles)

// How a worker lights one tile: column, row, touch, kept, crossing.
internal typealias PufferLighting = (PufferTile, Int, Int, PufferTouch, ByteArray?, Boolean) -> Unit

// Which slot holds which tile in which dye. Changed on the main thread, and only while no job is in
// flight, so that a job can read it.
internal class PufferPool(tiles: Int) {
    val slots = IntArray(tiles * PufferDyeCount) { -1 }
    val tileOf = IntArray(PufferPoolSize) { -1 }
    val dyeOf = IntArray(PufferPoolSize)
    val inStrip = IntArray(PufferPoolSize / PufferStripTiles)

    inline fun slotOf(tile: Int, dye: Int): Int = slots[tile * PufferDyeCount + dye]

    // A bit for each song the tile is held in, from [first], the theme's first dye.
    inline fun songsOf(tile: Int, first: Int): Int {
        var songs = 0
        for (song in 0 until Songs) if (slotOf(tile, first + song) >= 0)
            songs = songs or (1 shl song)
        return songs
    }

    fun give(slot: Int, tile: Int, dye: Int) {
        if (tileOf[slot] == tile && dyeOf[slot] == dye) return
        free(slot)
        slots[tile * PufferDyeCount + dye] = slot
        tileOf[slot] = tile
        dyeOf[slot] = dye
        inStrip[slot / PufferStripTiles]++
    }

    fun free(slot: Int) {
        val tile = tileOf[slot]
        if (tile < 0) return
        slots[tile * PufferDyeCount + dyeOf[slot]] = -1
        tileOf[slot] = -1
        inStrip[slot / PufferStripTiles]--
    }
}

// The cloth a finger has creased, lit off the main thread in tiles of 16 dp and laid over the
// pictures. All of it belongs to the main thread but [work] and what that calls, and the arrays a
// job uses are left alone until it has completed.
internal class PufferTouched(
    private val maps: PufferMaps,
    private val scope: CoroutineScope,
    private val nanos: () -> Long = ::nanosSinceStart,
    private val light: PufferLighting = PufferTile::light,
) {
    private val pattern = maps.pattern
    private val lighters = Array(Workers) { PufferTile(maps) }
    val size = lighters[0].size
    val side = lighters[0].side
    private val dp = size / maps.scale
    val columns = (maps.width + size - 1) / size
    val rows = (maps.height + size - 1) / size
    private val tiles = columns * rows

    private val fieldColumn = IntArray(columns * Across)
    private val fieldRow = IntArray(rows * Across)
    // The chambers at a tile's corners and its middle: what its pressure and its dyes go by.
    private val chambers = ByteArray(tiles * Points)
    // A chamber of the cover that the tile lies on, or -1.
    private val coverOf = ByteArray(tiles)
    val onIcon = BooleanArray(tiles)

    private val cloth = PufferCloth(pattern.width, pattern.height)
    private val added = ShortArray(maps.width * maps.height)
    private val raised = BooleanArray(tiles)

    val pool = PufferPool(tiles)
    val strips =
        Array(PufferPoolSize / PufferStripTiles) { PixelTile(PufferStripTiles * side, side) }
    private val pens = arrayOfNulls<SpritePen>(strips.size)
    private val dirty = BooleanArray(strips.size)
    private val corners = Array(strips.size) { FloatArray(PufferStripTiles * CornersPerQuad * 2) }
    private val inStrip = Array(strips.size) { FloatArray(PufferStripTiles * CornersPerQuad * 2) }
    private val tints = IntArray(PufferStripTiles * CornersPerQuad)
    private val order = ShortArray(PufferStripTiles * IndicesPerQuad)

    // What each tile was last lit with, in which dye, and how many jobs it has waited since.
    private val kept = FloatArray(tiles * KeptFloats)
    private val keptDye = IntArray(tiles) { -1 }
    private val age = IntArray(tiles)
    // How far the cloth that casts shadows on a tile has moved since the tile was lit, in dp, and
    // the steps in columns and rows from a tile to those its shadows reach.
    private val unseen = FloatArray(tiles)
    private val lee = leeward()

    // A job's own copy of what the main thread goes on changing.
    private val fingers = PufferFingers()
    private val pressure = FloatArray(PufferChamberId.Count)
    private val shareOf = FloatArray(Songs)
    private val icon = FloatArray(IconChambers * StitchStride)
    private var iconAt = -1f
    private var song = 0
    private var dark = false
    private var reducedMotion = false
    private var dt = 0f
    private var frameNanos = 0f

    private val touches =
        Array(PufferDyeCount) { dye ->
            val colors = if (dye < Songs) PufferNylonColors.Light else PufferNylonColors.Dark
            PufferTouch(
                cloth,
                fingers,
                pressure,
                pufferTones(colors, dye % Songs),
                colors.amb,
                colors.key,
                added,
                icon,
            )
        }

    // What a job works out.
    private val now = FloatArray(KeptFloats)
    val alive = BooleanArray(tiles)
    val strength = FloatArray(tiles)
    private val scores = FloatArray(tiles)
    private val todo = IntArray(tiles)
    private val shaded = IntArray(tiles)
    private var asking = 0
    private var missing = 0
    private val reserved = BooleanArray(PufferPoolSize)
    private var firstFree = 0
    private var weakest = 0
    private val litTile = IntArray(MostTiles)
    private val litSlot = IntArray(MostTiles)
    private val litWith = FloatArray(MostTiles * KeptFloats)
    private val litUnseen = FloatArray(MostTiles)
    private val litPixels = IntArray(MostTiles * side * side)
    private val litAdded = ShortArray(MostTiles * size * size)
    private val covered = Array(Workers) { ByteArray(side * side) }
    private val next = AtomicInt(0)
    private var swept = false
    private val began = LongArray(Workers)
    private val ended = LongArray(Workers)
    private var lightNanos = 0L

    private var job: Job? = null
    private var dropped = false
    private var waited = 0f
    private var quiet = false
    private val recentFrames = FloatArray(RecentFrames) { Float.MAX_VALUE }
    private var frame = 0
    private var litTheme: Boolean? = null

    // The last job to land: tiles lit, tiles that had to wait, tiles it was allowed.
    var lit = 0
        private set

    var waiting = 0
        private set

    var allowed = 0
        private set

    var nanosPerPixel = FirstNanosPerPixel
        private set

    var jobNanos = 0L
        private set

    var landed = 0
        private set

    val busy: Boolean
        get() = job != null

    init {
        for (i in fieldColumn.indices) {
            val x = (i / Across + (i % Across) / 2f) * dp
            fieldColumn[i] = min(cloth.columns - 1, (x / ClothSpacing).roundToInt())
        }
        for (i in fieldRow.indices) {
            val y = (i / Across + (i % Across) / 2f) * dp
            fieldRow[i] = min(cloth.rows - 1, (y / ClothSpacing).roundToInt())
        }
        val reach = IconReach * pattern.iconScale
        for (tile in 0 until tiles) {
            val column = tile % columns
            val row = tile / columns
            val points = tile * Points
            chambers[points] = chamberAt(column * size, row * size)
            chambers[points + 1] = chamberAt(column * size + size, row * size)
            chambers[points + 2] = chamberAt(column * size + size / 2, row * size + size / 2)
            chambers[points + 3] = chamberAt(column * size, row * size + size)
            chambers[points + 4] = chamberAt(column * size + size, row * size + size)
            coverOf[tile] = coverIn(tile)
            val x = column * dp
            val y = row * dp
            onIcon[tile] =
                x < pattern.playX + reach &&
                    x + dp > pattern.playX - reach &&
                    y < pattern.playY + reach &&
                    y + dp > pattern.playY - reach
        }
    }

    private fun chamberAt(x: Int, y: Int): Byte =
        maps.chamber[min(y, maps.height - 1) * maps.width + min(x, maps.width - 1)]

    private inline fun isCover(chamber: Int): Boolean =
        chamber >= PufferChamberId.Sky && chamber < PufferChamberId.Label

    private fun leeward(): List<IntArray> {
        val steps = LinkedHashSet<Pair<Int, Int>>()
        for (i in maps.shadowX.indices) {
            val x = maps.shadowX[i]
            val y = maps.shadowY[i]
            for (row in (y - 1).floorDiv(size)..(y + size).floorDiv(size)) {
                for (column in (x - 1).floorDiv(size)..(x + size).floorDiv(size)) {
                    if (row != 0 || column != 0) steps.add(-column to -row)
                }
            }
        }
        return steps.map { (column, row) -> intArrayOf(column, row) }
    }

    private fun coverIn(tile: Int): Byte {
        for (i in 0 until Points) {
            val chamber = chambers[tile * Points + i]
            if (isCover(chamber.toInt())) return chamber
        }
        val left = tile % columns * size
        val top = tile / columns * size
        for (y in top - 1..top + size) {
            for (x in left - 1..left + size) {
                val chamber = chamberAt(max(x, 0), max(y, 0))
                if (isCover(chamber.toInt())) return chamber
            }
        }
        return -1
    }

    // Takes over what a job that has completed lit, or throws it away.
    fun land(live: PufferFingers) {
        if (job?.isCompleted != true) return
        job = null
        if (dropped) {
            quiet = false
            if (!swept) giveBack(live)
            return
        }
        for (k in 0 until lit) place(k)
        for (slot in 0 until PufferPoolSize) {
            val tile = pool.tileOf[slot]
            if (tile >= 0 && !alive[tile]) pool.free(slot)
        }
        for (strip in strips.indices) {
            if (!dirty[strip]) continue
            dirty[strip] = false
            pens[strip] = SpritePen(strips[strip].commit())
        }
        if (lit >= FewestTiles) {
            val measured = lightNanos.toFloat() / (lit * side * side)
            nanosPerPixel = lerp(nanosPerPixel, measured, Learning)
        }
        quiet = lit == 0 && waiting == 0 && cloth.cells == 0
        litTheme = if (missing == 0) dark else null
        landed++
    }

    // Whether the last job left no live tile without its picture in this theme.
    fun isLit(dark: Boolean): Boolean = litTheme == dark

    // [target] is the theme to light for: the one on show until all the other's pictures are ready.
    // True while a job is in flight, whose tiles only a later frame can take over.
    fun advance(
        dt: Float,
        state: PufferPlayerState,
        shares: FloatArray,
        shown: Boolean,
        target: Boolean,
    ): Boolean {
        if (litTheme != shown && litTheme != target) litTheme = null
        recentFrames[frame++ % RecentFrames] = if (dt > 0f) dt else Float.MAX_VALUE
        waited = min(waited + dt, LongestFrame)
        val running = job
        if (running != null) {
            if (dark != shown && dark != target) {
                dropped = true
                running.cancel()
            }
            return true
        }
        release(state.song, shares, shown, target)
        if (quiet && !changed(state, target)) {
            waited = 0f
            state.fingers.seen()
            return false
        }
        start(state, shares, target)
        return true
    }

    private fun changed(state: PufferPlayerState, target: Boolean): Boolean {
        if (dark != target || song != state.song || iconAt != state.iconAt) return true
        if (!state.fingers.settled) return true
        val air = state.air.pressure
        for (i in pressure.indices) if (abs(air[i] - pressure[i]) > SameAir) return true
        return false
    }

    private fun start(state: PufferPlayerState, shares: FloatArray, target: Boolean) {
        copy(state.fingers, fingers)
        state.fingers.seen()
        state.air.pressure.copyInto(pressure)
        shareOf.fill(0f)
        for (i in shares.indices) shareOf[i % Songs] += shares[i] * Songs / shares.size
        iconAt = state.iconAt
        pattern.playStitches(pressure[PufferChamberId.Play], iconAt, fingers, icon)
        song = state.song
        dark = target
        reducedMotion = state.reducedMotion
        dt = waited
        waited = 0f
        val shortest = recentFrames.min()
        frameNanos = (if (shortest == Float.MAX_VALUE) UsualFrame else shortest) * 1e9f
        swept = false
        dropped = false
        job = scope.launch { work() }
    }

    private fun copy(from: PufferFingers, to: PufferFingers) {
        from.x.copyInto(to.x)
        from.y.copyInto(to.y)
        from.fromX.copyInto(to.fromX)
        from.fromY.copyInto(to.fromY)
        from.press.copyInto(to.press)
        from.weight.copyInto(to.weight)
        from.strength.copyInto(to.strength)
    }

    // A job cancelled before it swept the cloth leaves that part of the finger's way to the next.
    private fun giveBack(live: PufferFingers) {
        waited = min(waited + dt, LongestFrame)
        for (i in 0 until FingerSlots) {
            if (live.fromX[i] != fingers.x[i] || live.fromY[i] != fingers.y[i]) continue
            live.fromX[i] = fingers.fromX[i]
            live.fromY[i] = fingers.fromY[i]
        }
    }

    private fun place(k: Int) {
        val tile = litTile[k]
        val slot = litSlot[k]
        val strip = slot / PufferStripTiles
        val place = slot % PufferStripTiles
        pool.give(slot, tile, dyeFor(tile))
        keptDye[tile] = dyeFor(tile)
        age[tile] = 0
        unseen[tile] = max(0f, unseen[tile] - litUnseen[k])
        litWith.copyInto(kept, tile * KeptFloats, k * KeptFloats, (k + 1) * KeptFloats)
        val pixels = strips[strip].pixels
        val across = PufferStripTiles * side
        for (y in 0 until side) {
            val from = (k * side + y) * side
            litPixels.copyInto(pixels, y * across + place * side, from, from + side)
        }
        dirty[strip] = true
        val x0 = tile % columns * dp
        val y0 = tile / columns * dp
        // The last column and row reach past the stage.
        val wide = min(dp, pattern.width - x0)
        val tall = min(dp, pattern.height - y0)
        val at = place * CornersPerQuad * 2
        quad(corners[strip], at, x0, y0, wide, tall)
        quad(inStrip[strip], at, place * side + 1f, 1f, wide * maps.scale, tall * maps.scale)
    }

    private fun quad(into: FloatArray, at: Int, x: Float, y: Float, wide: Float, tall: Float) {
        into[at] = x
        into[at + 1] = y
        into[at + 2] = x + wide
        into[at + 3] = y
        into[at + 4] = x + wide
        into[at + 5] = y + tall
        into[at + 6] = x
        into[at + 7] = y + tall
    }

    // Lets go of the dyes that have faded out and of a theme that is no longer on its way.
    private fun release(song: Int, shares: FloatArray, shown: Boolean, target: Boolean) {
        for (slot in 0 until PufferPoolSize) {
            val tile = pool.tileOf[slot]
            if (tile < 0) continue
            val dye = pool.dyeOf[slot]
            val theme = dye >= Songs
            if (theme != shown && theme != target) {
                pool.free(slot)
                continue
            }
            val own = dye % Songs
            if (coverOf[tile] < 0 || own == song) continue
            var gone = true
            for (i in 0 until Points) if (shareAt(shares, tile, i, own) >= Gone) gone = false
            if (gone) {
                pool.free(slot)
                quiet = false
            }
        }
    }

    private inline fun shareAt(shares: FloatArray, tile: Int, point: Int, song: Int): Float {
        val there = chambers[tile * Points + point].toInt()
        val chamber = if (isCover(there)) there else coverOf[tile].toInt()
        return shares[(chamber - PufferChamberId.Sky) * Songs + song]
    }

    // The songs a tile is held in cross over by the same shares as the pictures below it, with the
    // one coming in on top, so each strip is drawn once for every layer there is.
    fun draw(canvas: Canvas, song: Int, shares: FloatArray, dark: Boolean) {
        val theme = if (dark) Songs else 0
        for (layer in 0 until Songs) {
            for (strip in strips.indices) {
                if (pool.inStrip[strip] == 0) continue
                var quads = 0
                for (place in 0 until PufferStripTiles) {
                    val slot = strip * PufferStripTiles + place
                    val tile = pool.tileOf[slot]
                    val own = pool.dyeOf[slot] - theme
                    if (tile < 0 || own < 0 || own >= Songs) continue
                    if (tint(tile, own, theme, song, layer, shares, place * CornersPerQuad)) {
                        order(quads++, place * CornersPerQuad)
                    }
                }
                if (quads == 0) continue
                order.fill(0, quads * IndicesPerQuad)
                pens[strip]?.draw(
                    canvas,
                    corners[strip],
                    inStrip[strip],
                    tints,
                    order,
                    PufferStripTiles,
                    null,
                )
            }
        }
    }

    // False when the tile has nothing to draw in this layer.
    private fun tint(
        tile: Int,
        own: Int,
        theme: Int,
        song: Int,
        layer: Int,
        shares: FloatArray,
        at: Int,
    ): Boolean {
        if (coverOf[tile] < 0) {
            tints.fill(-1, at, at + CornersPerQuad)
            return layer == 0
        }
        val held = pool.songsOf(tile, theme)
        var below = 0
        for (other in 0 until Songs) {
            if (held shr other and 1 == 0 || other == own || other == song) continue
            if (own == song || other < own) below = below or (1 shl other)
        }
        if (below.countOneBits() != layer) return false
        val alone = held == 1 shl own
        var any = 0
        for (corner in 0 until CornersPerQuad) {
            val point =
                when (corner) {
                    0 -> 0
                    1 -> 1
                    2 -> 4
                    else -> 3
                }
            val share = shareAt(shares, tile, point, own)
            val alpha =
                when {
                    layer > 0 -> {
                        var sum = share
                        for (other in 0 until Songs) {
                            if (below shr other and 1 != 0) {
                                sum += shareAt(shares, tile, point, other)
                            }
                        }
                        if (sum > 1e-4f) share / sum else 0f
                    }
                    alone && own == song -> share
                    // The old dye goes sooner than its share, or its soft edge would leave a ring.
                    else -> min(1f, 2f * share)
                }
            val byte = (alpha * 255f + .5f).toInt()
            any = any or byte
            tints[at + corner] = (byte shl 24) or 0xFFFFFF
        }
        return any != 0
    }

    private inline fun order(quad: Int, corner: Int) {
        val at = quad * IndicesPerQuad
        order[at] = corner.toShort()
        order[at + 1] = (corner + 1).toShort()
        order[at + 2] = (corner + 2).toShort()
        order[at + 3] = corner.toShort()
        order[at + 4] = (corner + 2).toShort()
        order[at + 5] = (corner + 3).toShort()
    }

    private suspend fun work() {
        val from = nanos()
        cloth.advance(dt, fingers, reducedMotion)
        swept = true
        score()
        val spent = nanos() - from
        allowed =
            pufferTilesAllowed(
                frameNanos,
                spent.toFloat(),
                nanosPerPixel,
                side * side,
            )
        choose()
        next.store(0)
        began.fill(-1L)
        // A tile looks up only what was there before the job, so the order of the threads changes
        // nothing.
        coroutineScope {
            for (worker in 0 until min(Workers, lit)) {
                launch {
                    while (true) {
                        ensureActive()
                        val k = next.fetchAndIncrement()
                        if (k >= lit) break
                        if (began[worker] < 0L) began[worker] = nanos()
                        light(worker, k)
                    }
                    if (began[worker] >= 0L) ended[worker] = nanos()
                }
            }
        }
        for (k in 0 until lit) merge(k)
        val done = nanos()
        // Each worker's own time, as it or a sibling may have stood in line behind a bake.
        lightNanos = 0L
        for (worker in 0 until Workers) {
            if (began[worker] >= 0L) lightNanos += (ended[worker] - began[worker]) / Workers
        }
        jobNanos = done - from
    }

    private inline fun dyeFor(tile: Int): Int =
        (if (dark) Songs else 0) + if (coverOf[tile] < 0) 0 else song

    // What the tile would be lit with now. Returns its deepest crease.
    private inline fun sense(tile: Int, into: FloatArray, at: Int): Float {
        val column = tile % columns * Across
        val row = tile / columns * Across
        val dent = cloth.dent
        val crease = cloth.crease
        var most = 0f
        var o = at
        for (b in 0 until Across) {
            val line = fieldRow[row + b] * cloth.columns
            for (a in 0 until Across) {
                val cell = line + fieldColumn[column + a]
                val creased = crease[cell]
                if (creased > most) most = creased
                into[o++] = dent[cell]
                into[o++] = creased
            }
        }
        for (i in 0 until Points) into[o++] = pressure[chambers[tile * Points + i].toInt()]
        for (i in 0 until FingerSlots) {
            into[o++] = fingers.x[i]
            into[o++] = fingers.y[i]
            into[o++] = fingers.weight[i] * fingers.strength[i]
        }
        into[o] = iconAt
        return most
    }

    private fun score() {
        asking = 0
        missing = 0
        var shades = 0
        val theme = if (dark) Songs else 0
        for (tile in 0 until tiles) {
            val most = sense(tile, now, 0)
            strength[tile] = most
            val crossing =
                pool.songsOf(tile, 0).countOneBits() > 1 ||
                    pool.songsOf(tile, Songs).countOneBits() > 1
            val lives = most > CreaseShows || onIcon[tile] || crossing
            alive[tile] = lives
            if (!lives) {
                age[tile] = 0
                unseen[tile] = 0f
                if (raised[tile]) settle(tile)
                continue
            }
            val dye = dyeFor(tile)
            var score =
                when {
                    pool.songsOf(tile, theme) == 0 -> New + most
                    pool.slotOf(tile, dye) < 0 || keptDye[tile] != dye -> NewDye + most
                    else -> difference(tile)
                }
            if (pool.slotOf(tile, dye) < 0) missing++
            if (score < Least) {
                if (unseen[tile] > Shaded) shaded[shades++] = tile
                continue
            }
            score += Waiting * age[tile]++
            scores[tile] = score
            todo[asking++] = tile
        }
        // While a swipe or its healing fills the jobs, these would only hold up what has changed.
        if (asking >= FewestTiles) return
        for (i in 0 until shades) {
            val tile = shaded[i]
            scores[tile] = Least * min(1f, unseen[tile])
            todo[asking++] = tile
        }
    }

    private fun difference(tile: Int): Float {
        val was = tile * KeptFloats
        var most = 0f
        for (i in 0 until AirAt) {
            val d = abs(now[i] - kept[was + i])
            if (d > most) most = d
        }
        for (i in AirAt until FingersAt) {
            val d = 1.2f * abs(now[i] - kept[was + i])
            if (d > most) most = d
        }
        val x = (tile % columns + .5f) * dp
        val y = (tile / columns + .5f) * dp
        for (finger in 0 until FingerSlots) {
            val o = FingersAt + finger * FingerFloats
            val before = kept[was + o + 2]
            val after = now[o + 2]
            if (before < Gone && after < Gone) continue
            val dx = max(abs(now[o] - x) - dp / 2, 0f)
            val dy = max(abs(now[o + 1] - y) - dp / 2, 0f)
            val z = 13 + 8 * fingers.strength[finger]
            val near = exp(-(dx * dx + dy * dy) / (z * z * 5.5f))
            val moved = hypot(now[o] - kept[was + o], now[o + 1] - kept[was + o + 1])
            val d = near * (abs(after - before) + min(before, after) * min(1f, moved / 14f))
            if (d > most) most = d
        }
        if (onIcon[tile]) {
            val moved = abs(now[IconAt] - kept[was + IconAt])
            if (moved > 0f) most += IconMoved + 10f * moved
        }
        return most
    }

    // A tile that has healed adds nothing to the cloth, and its neighbours' shadows must know.
    private fun settle(tile: Int) {
        raised[tile] = false
        val left = tile % columns * size
        val right = min(left + size, maps.width)
        val top = tile / columns * size
        for (y in top until min(top + size, maps.height)) {
            added.fill(0, y * maps.width + left, y * maps.width + right)
        }
    }

    // The tiles that changed most, each with the slot it will lie in.
    private fun choose() {
        reserved.fill(false)
        firstFree = 0
        weakest = -1
        lit = 0
        while (lit < allowed && asking > 0) {
            var best = 0
            for (i in 1 until asking) if (scores[todo[i]] > scores[todo[best]]) best = i
            val tile = todo[best]
            val dye = dyeFor(tile)
            val held = pool.slotOf(tile, dye)
            val slot = if (held >= 0 && !reserved[held]) held else room(tile, dye)
            if (slot < 0) {
                refuse()
                continue
            }
            if (held < 0) missing--
            if (slot == weakest) weakest = -1
            reserved[slot] = true
            todo[best] = todo[--asking]
            litTile[lit] = tile
            litSlot[lit] = slot
            litUnseen[lit] = unseen[tile]
            sense(tile, litWith, lit * KeptFloats)
            lit++
        }
        waiting = asking
    }

    private fun room(tile: Int, dye: Int): Int {
        while (firstFree < PufferPoolSize) {
            if (pool.tileOf[firstFree] < 0 && !reserved[firstFree]) return firstFree
            firstFree++
        }
        if (weakest < 0) {
            var least = Float.MAX_VALUE
            for (slot in 0 until PufferPoolSize) {
                if (reserved[slot]) continue
                val worth = worth(pool.tileOf[slot], pool.dyeOf[slot])
                if (worth >= least) continue
                least = worth
                weakest = slot
            }
        }
        if (weakest < 0) return -1
        val least = worth(pool.tileOf[weakest], pool.dyeOf[weakest])
        return if (worth(tile, dye) > least) weakest else -1
    }

    // What a full pool keeps: the dyes that show most, and among those the deepest creases.
    private fun worth(tile: Int, dye: Int): Float {
        if (onIcon[tile]) return Float.MAX_VALUE
        val share = if (coverOf[tile] < 0) 1f else shareOf[dye % Songs]
        return (share * 255).roundToInt() * 4 + min(strength[tile], 1f)
    }

    // No slot is worth less than these, so for this job the pictures below them have to do.
    private fun refuse() {
        val least =
            if (weakest < 0) Float.MAX_VALUE else worth(pool.tileOf[weakest], pool.dyeOf[weakest])
        var left = 0
        for (i in 0 until asking) {
            val tile = todo[i]
            val dye = dyeFor(tile)
            val held = pool.slotOf(tile, dye)
            if (held >= 0 && !reserved[held] || worth(tile, dye) > least) todo[left++] = tile
            else if (held < 0) missing--
        }
        asking = left
    }

    private fun light(worker: Int, k: Int) {
        val tile = litTile[k]
        val dye = dyeFor(tile)
        val lighter = lighters[worker]
        val before = covered[worker]
        val crossing = cover(tile, dye, before)
        light(
            lighter,
            tile % columns,
            tile / columns,
            touches[dye],
            if (crossing) before else null,
            crossing,
        )
        lighter.pixels.copyInto(litPixels, k * side * side)
        lighter.added.copyInto(litAdded, k * size * size)
    }

    // How opaque the tile already is, when it also lies there in another song's dye.
    private fun cover(tile: Int, dye: Int, into: ByteArray): Boolean {
        val theme = dye - dye % Songs
        if (pool.songsOf(tile, theme) and (1 shl dye % Songs).inv() == 0) return false
        into.fill(0)
        for (held in theme until theme + Songs) {
            val slot = pool.slotOf(tile, held)
            if (slot < 0) continue
            val pixels = strips[slot / PufferStripTiles].pixels
            for (y in 0 until side) {
                val from = y * PufferStripTiles * side + slot % PufferStripTiles * side
                for (x in 0 until side) {
                    val alpha = pixels[from + x] ushr 24
                    val at = y * side + x
                    if (alpha > into[at].toInt() and 255) into[at] = alpha.toByte()
                }
            }
        }
        return true
    }

    private fun merge(k: Int) {
        val tile = litTile[k]
        raised[tile] = true
        val left = tile % columns * size
        val top = tile / columns * size
        val wide = min(size, maps.width - left)
        var moved = 0
        for (y in 0 until min(size, maps.height - top)) {
            val from = (k * size + y) * size
            val to = (top + y) * maps.width + left
            for (x in 0 until wide) {
                val by = abs(litAdded[from + x] - added[to + x])
                if (by > moved) moved = by
            }
            litAdded.copyInto(added, to, from, from + wide)
        }
        if (moved == 0) return
        for ((across, down) in lee) {
            val column = tile % columns + across
            val row = tile / columns + down
            if (column !in 0 until columns || row !in 0 until rows) continue
            unseen[row * columns + column] += moved / HeightSteps
        }
    }
}
