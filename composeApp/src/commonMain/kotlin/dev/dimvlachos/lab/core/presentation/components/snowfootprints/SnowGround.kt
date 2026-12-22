package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelTile
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.TimeSource

internal const val MaxLitPixels = 24_000

// The same work each second on a fast screen as on a slow one.
private const val PixelsPerSecond = 1_440_000f

private const val RecentFrames = 32

// A resting processor needs a few frames to reach its speed, so sudden work is let in by thirds.
private const val WarmUpFrames = 3

// Prints growing old take at most this share of a frame's pixels: a burst of them would be sudden
// work of its own.
private const val AgeingShare = 10

// How much of a frame's time may go to lighting, whatever its pixels cost: a phone clocked down
// takes two or three times as long over each.
private const val LightShare = .22f

// Changed ground waits no longer than this, 6 frames at 90 Hz.
private const val LongestWaitSeconds = 6f / 90f
private const val MostWaitFrames = 16

internal const val SnowPatchSize = 64

// Each patch carries a pixel of its neighbours, so that scaling it leaves no seam.
private const val TileSize = SnowPatchSize + 2

private const val Unseen = .004f

private const val Never = Int.MAX_VALUE

// Room a print's change needs past its own box, down and right, for the shadow it casts.
private const val ShadowRoomX = .842f * 1.2f
private const val ShadowRoomY = .539f * 1.2f

// Settling is snow whitening where it was swept, whose every wait makes a bigger step to see.
internal enum class SnowWork {
    Urgent,
    Settling,
    Ageing,
}

private class Due {
    val all = LitArea()

    // Where the snow itself changed. In the rest only the prints did, so what they don't touch
    // stays as it was lit.
    val fresh = LitArea()
    var since = 0

    val empty
        get() = all.empty

    fun add(l: Int, t: Int, r: Int, b: Int, frame: Int, snow: Boolean) {
        if (empty) since = frame
        all.add(l, t, r, b)
        if (snow) fresh.add(l, t, r, b)
    }

    fun holds(other: Due) = all.holds(other.all) && fresh.holds(other.fresh)

    fun done() {
        all.clear()
        fresh.clear()
    }
}

// left and top are the map pixel the patch starts at; in its picture that pixel is one in from each
// edge.
internal class SnowPatch(val left: Int, val top: Int, internal val tile: PixelTile) {
    val pixels
        get() = tile.pixels

    var image: ImageBitmap? = null
        internal set

    private val urgentDue = Due()
    private val slowDue = Due()
    private var settles = false

    internal var litAt = 0

    internal fun ask(
        l: Int,
        t: Int,
        r: Int,
        b: Int,
        frame: Int,
        work: SnowWork,
        snow: Boolean,
    ) {
        (if (work == SnowWork.Urgent) urgentDue else slowDue).add(l, t, r, b, frame, snow)
        if (work == SnowWork.Settling) settles = true
    }

    internal fun since(work: SnowWork): Int {
        val due = if (work == SnowWork.Urgent) urgentDue else slowDue
        if (due.empty) return Never
        if (work != SnowWork.Urgent && settles != (work == SnowWork.Settling)) return Never
        return due.since
    }

    internal fun urgentArea() = urgentDue.all.area

    internal val idle
        get() = urgentDue.empty && slowDue.empty

    internal fun lightUrgent(lighter: SnowLighter, dents: List<Dent>, grid: SweepGrid): Int {
        val worked = light(lighter, dents, grid, urgentDue, urgentDue.all.bottom)
        if (!slowDue.empty && urgentDue.holds(slowDue)) slowDone()
        urgentDue.done()
        return worked
    }

    internal fun slowRows(room: Int) = min(slowDue.all.bottom - slowDue.all.top, room / slowWidth())

    internal fun slowWidth() = slowDue.all.right - slowDue.all.left

    internal fun lightSlow(
        lighter: SnowLighter,
        dents: List<Dent>,
        grid: SweepGrid,
        rows: Int,
    ): Int {
        val area = slowDue.all
        val worked = light(lighter, dents, grid, slowDue, area.top + rows)
        area.top += rows
        if (area.empty) slowDone()
        return worked
    }

    private fun slowDone() {
        slowDue.done()
        settles = false
    }

    private fun light(
        lighter: SnowLighter,
        dents: List<Dent>,
        grid: SweepGrid,
        due: Due,
        bottom: Int,
    ): Int {
        val area = due.all
        return lighter.light(
            area.left,
            area.top,
            area.right,
            bottom,
            dents,
            grid,
            pixels,
            (area.top - top + 1) * TileSize + area.left - left + 1,
            TileSize,
            fresh = due.fresh,
        )
    }
}

private class PrintRecord(val print: BootPrint, val dent: Dent) {
    var pressing = false
}

private val started = TimeSource.Monotonic.markNow()

private fun nanosSinceStart() = started.elapsedNow().inWholeNanoseconds

// Belongs to the main thread.
internal class SnowGround(
    val bake: SnowGroundBake,
    private val nanos: () -> Long = ::nanosSinceStart,
) {
    private val lighter = SnowLighter(bake)
    private val columns = (bake.width + SnowPatchSize - 1) / SnowPatchSize
    private val rows = (bake.height + SnowPatchSize - 1) / SnowPatchSize
    private val places = arrayOfNulls<SnowPatch>(columns * rows)
    private val shown = ArrayList<SnowPatch>()
    private val spare = ArrayList<PixelTile>()
    private val records = ArrayList<PrintRecord>()
    private val dents = ArrayList<Dent>()
    private val lit = ArrayList<SnowPatch>()

    private var askedAmount = FloatArray(0)
    private var askedDirX = FloatArray(0)
    private var askedDirY = FloatArray(0)
    private var epoch = -1
    private var frame = 0
    private var stateFrame = -1
    private val recentFrames = FloatArray(RecentFrames) { Float.MAX_VALUE }
    private var warmth = 0
    private val waiting = IntArray(MostWaitFrames + 1)
    private var nanosPerPixel = 0f
    private var nanosLeft = 0f
    private var sharing = true

    private var runRow = 0
    private var runFrom = 0
    private var runTo = -1
    private var runWork = SnowWork.Urgent

    val patches: List<SnowPatch>
        get() = shown

    var longestWait = 0

    var litPixels = 0L
        private set

    // Everything a still state shows is lit, so there is nothing left to draw anew.
    var rested = false
        private set

    fun update(state: SnowFootprintsState, dt: Float): Int {
        val town = state.town ?: return 0
        val grid = state.grid ?: return 0
        if (
            town.width != bake.town.width ||
                town.height != bake.town.height ||
                town.cardRoom != bake.town.cardRoom
        ) {
            return 0
        }
        frame++
        // At rest, what the thresholds have held back is lit too.
        val exact = state.frame == stateFrame && allIdle()
        stateFrame = state.frame

        if (state.gridEpoch != epoch) {
            // Only a new ground can find snow swept before its time: a new epoch begins level.
            val late = epoch < 0
            startOver(grid)
            epoch = state.gridEpoch
            if (late) for (cell in grid.amount.indices) askCell(grid, cell, exact = false)
        }
        state.drainChangedCells { askCell(grid, it, exact = false) }
        if (exact) for (cell in grid.amount.indices) askCell(grid, cell, exact = true)
        askRun()
        askPrints(state, exact)

        dents.clear()
        for (i in records.indices) {
            val dent = records[i].dent
            if (dent.depth > 0f) dents += dent
        }
        recentFrames[frame % RecentFrames] = if (dt > 0f) dt else Float.MAX_VALUE
        // The frame of a tap on Stop or Share again has the card to lay out anew as well.
        val tapped = state.sharing != sharing
        sharing = state.sharing
        val pixels = light(grid, recentFrames.min(), onlyUrgent = tapped)
        rested = exact && allIdle()
        return pixels
    }

    private fun allIdle(): Boolean {
        for (i in shown.indices) if (!shown[i].idle) return false
        return true
    }

    private fun budgetFor(frameSeconds: Float): Int {
        val pixels =
            if (frameSeconds == Float.MAX_VALUE) 0
            else (frameSeconds * PixelsPerSecond).roundToInt()
        return pixels.coerceIn(TileSize * TileSize, MaxLitPixels)
    }

    // What this frame has to light for the work that waits longest to be done in time.
    private fun owed(frameSeconds: Float): Int {
        val longest = (LongestWaitSeconds / frameSeconds).roundToInt().coerceIn(1, MostWaitFrames)
        waiting.fill(0)
        for (i in shown.indices) {
            val since = shown[i].since(SnowWork.Urgent)
            if (since != Never) waiting[min(frame - since, longest)] += shown[i].urgentArea()
        }
        var due = 0
        var most = 0
        for (waited in longest downTo 0) {
            due += waiting[waited]
            val frames = longest - waited + 1
            most = max(most, (due + frames - 1) / frames)
        }
        return most
    }

    private inline fun timed(pixels: Int, light: () -> Int): Int {
        val from = nanos()
        val worked = light()
        litPixels += worked
        val took = (nanos() - from).toFloat()
        nanosLeft -= took
        val now = took / pixels
        // A sliver of a patch says little about a pixel's own cost.
        val weight = min(.5f, pixels / (TileSize * TileSize).toFloat())
        nanosPerPixel = if (nanosPerPixel == 0f) now else lerp(nanosPerPixel, now, weight)
        return worked
    }

    private fun startOver(grid: SweepGrid) {
        for (i in shown.indices) spare += shown[i].tile
        shown.clear()
        places.fill(null)
        records.clear()
        if (askedAmount.size == grid.amount.size) {
            askedAmount.fill(0f)
            askedDirX.fill(0f)
            askedDirY.fill(0f)
        } else {
            askedAmount = FloatArray(grid.amount.size)
            askedDirX = FloatArray(grid.amount.size)
            askedDirY = FloatArray(grid.amount.size)
        }
    }

    private fun askCell(grid: SweepGrid, cell: Int, exact: Boolean) {
        val amount = grid.amount[cell]
        val dirX = grid.dirX[cell]
        val dirY = grid.dirY[cell]
        val rise = amount - askedAmount[cell]
        val sameWay = dirX == askedDirX[cell] && dirY == askedDirY[cell]
        val urgent =
            rise > .008f ||
                (!sameWay &&
                    amount > .45f &&
                    turned(askedDirX[cell], askedDirY[cell], dirX, dirY) > .06f)
        val due =
            urgent ||
                // Settling snow is asked for early: waiting its turn adds to the step it shows.
                rise < -.004f ||
                (exact && (rise != 0f || !sameWay))
        if (!due) return
        askedAmount[cell] = amount
        askedDirX[cell] = dirX
        askedDirY[cell] = dirY
        val column = cell % grid.width
        val row = cell / grid.width
        val work = if (urgent) SnowWork.Urgent else SnowWork.Settling
        if (row != runRow || column != runTo + 1 || work != runWork) {
            askRun()
            runRow = row
            runFrom = column
            runWork = work
        }
        runTo = column
    }

    // Cells side by side are asked for as one: settling snow is thousands of them at a time.
    private fun askRun() {
        if (runTo < runFrom) return
        // The pixels that read these cells, the banks' samples included.
        ask(
            pixelFrom((runFrom - .5f) * SnowCell - 2.4f),
            pixelFrom((runRow - .5f) * SnowCell - 2.4f),
            pixelTo((runTo + 1.5f) * SnowCell + 2.4f),
            pixelTo((runRow + 1.5f) * SnowCell + 2.4f),
            runWork,
            snow = true,
        )
        runTo = -1
        runFrom = 0
    }

    private fun turned(fromX: Float, fromY: Float, toX: Float, toY: Float): Float {
        val a = max(lengthOf(fromX, fromY), .05f)
        val b = max(lengthOf(toX, toY), .05f)
        return lengthOf(toX / b - fromX / a, toY / b - fromY / a)
    }

    private fun pixelFrom(dp: Float) = floor(dp * bake.scale - .5f).toInt()

    private fun pixelTo(dp: Float) = ceil(dp * bake.scale - .5f).toInt() + 1

    private fun askPrints(state: SnowFootprintsState, exact: Boolean) {
        val prints = state.prints
        while (records.size > prints.size) forget(records.removeAt(records.size - 1))
        for (i in prints.indices) {
            val print = prints[i]
            if (i == records.size) records += recordOf(print)
            if (records[i].print !== print) {
                forget(records[i])
                records[i] = recordOf(print)
            }
            val record = records[i]
            val dent = record.dent
            val pressed = if (state.cover >= 1f) 0f else state.pressedDepthOf(print)
            val depth = if (pressed < Unseen) 0f else pressed
            val active = print.clear || print.press < 1f
            val finished = record.pressing && print.press >= 1f
            val appears = (depth == 0f) != (dent.depth == 0f)
            val due =
                appears ||
                    finished ||
                    abs(depth - dent.depth) > (if (active) .02f else .03f) ||
                    (exact && depth > 0f && (depth != dent.depth || print.age != dent.age))
            if (!due) continue
            // Younger than when it was lit: swept, which reduced motion does with no brush to see.
            val swept = print.age < dent.age
            val urgent = active || finished || swept || (appears && depth > 0f)
            dent.depth = depth
            dent.age = print.age
            record.pressing = print.press < 1f
            // Of a print that is gone nothing is left to tell which pixels it touched.
            ask(
                dent.stamp,
                if (urgent) SnowWork.Urgent else SnowWork.Ageing,
                snow = depth == 0f,
            )
        }
    }

    private fun recordOf(print: BootPrint) =
        PrintRecord(print, Dent(bake.printStamps[print.index], 0f, 0f))

    private fun forget(record: PrintRecord) {
        if (record.dent.depth > 0f) ask(record.dent.stamp, SnowWork.Urgent, snow = true)
    }

    private fun ask(stamp: BootStamp, work: SnowWork, snow: Boolean) {
        ask(
            stamp.left - 1,
            stamp.top - 1,
            right(stamp),
            bottom(stamp),
            work,
            snow,
        )
    }

    private fun right(stamp: BootStamp) =
        stamp.left + stamp.width + ceil(ShadowRoomX * bake.town.halfBoot * bake.scale).toInt() + 1

    private fun bottom(stamp: BootStamp) =
        stamp.top + stamp.height + ceil(ShadowRoomY * bake.town.halfBoot * bake.scale).toInt() + 1

    private fun ask(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        work: SnowWork,
        snow: Boolean,
    ) {
        // A change at the map's edge is repeated in the gutter past it.
        val l = if (left <= 0) -1 else left
        val t = if (top <= 0) -1 else top
        val r = if (right >= bake.width) bake.width + TileSize else right
        val b = if (bottom >= bake.height) bake.height + TileSize else bottom
        val firstColumn = max(0, (l - TileSize + 1).floorDiv(SnowPatchSize) + 1)
        val lastColumn = min(columns - 1, r.floorDiv(SnowPatchSize))
        val firstRow = max(0, (t - TileSize + 1).floorDiv(SnowPatchSize) + 1)
        val lastRow = min(rows - 1, b.floorDiv(SnowPatchSize))
        for (row in firstRow..lastRow) {
            for (column in firstColumn..lastColumn) {
                val x = column * SnowPatchSize - 1
                val y = row * SnowPatchSize - 1
                val cl = max(l, x)
                val ct = max(t, y)
                val cr = min(r, x + TileSize)
                val cb = min(b, y + TileSize)
                if (cr <= cl || cb <= ct) continue
                val index = row * columns + column
                val patch = places[index] ?: newPatch(column, row).also { places[index] = it }
                patch.ask(cl, ct, cr, cb, frame, work, snow)
            }
        }
    }

    // A new patch starts as the baked ground, so only what differs needs lighting.
    private fun newPatch(column: Int, row: Int): SnowPatch {
        val tile = spare.removeLastOrNull() ?: PixelTile(TileSize, TileSize)
        val patch = SnowPatch(column * SnowPatchSize, row * SnowPatchSize, tile)
        val plain = bake.plain
        val x = patch.left - 1
        val before = max(0, -x)
        val after = min(TileSize, bake.width - x)
        for (j in 0 until TileSize) {
            val from = (patch.top - 1 + j).coerceIn(0, bake.height - 1) * bake.width + x
            val to = j * TileSize
            plain.copyInto(tile.pixels, to + before, from + before, from + after)
            for (i in 0 until before) tile.pixels[to + i] = plain[from + before]
            for (i in after until TileSize) tile.pixels[to + i] = plain[from + after - 1]
        }
        shown += patch
        return patch
    }

    // frameSeconds is the shortest of the recent frames, which is the screen's own: a late frame's
    // length would hand it more to light and make the next one late too.
    private fun light(grid: SweepGrid, frameSeconds: Float, onlyUrgent: Boolean): Int {
        val budget = budgetFor(frameSeconds)
        val step = budget / WarmUpFrames
        val allowed = min(budget, warmth + step)
        val owed = owed(frameSeconds)
        nanosLeft = if (frameSeconds == Float.MAX_VALUE) 0f else frameSeconds * 1e9f * LightShare
        var urgent = 0
        var asked = 0
        var held = false
        lit.clear()
        while (true) {
            val patch = longestDue(SnowWork.Urgent) ?: break
            val area = patch.urgentArea()
            val late = asked >= owed && area * nanosPerPixel > nanosLeft
            if (asked > 0 && (late || urgent + area > allowed)) {
                held = true
                break
            }
            longestWait = max(longestWait, frame - patch.since(SnowWork.Urgent))
            urgent += timed(area) { patch.lightUrgent(lighter, dents, grid) }
            asked += area
            markLit(patch)
        }
        // Slow work waits for a quiet frame: it never takes more than half of one.
        val room = if (onlyUrgent) 0 else min(allowed, budget / 2) - urgent
        val ageing = lightSlow(SnowWork.Ageing, grid, min(room, budget / AgeingShare))
        val settling = lightSlow(SnowWork.Settling, grid, room - ageing)
        warmth = max(warmth - step, if (held) allowed else urgent + settling)
        for (i in lit.indices) {
            val patch = lit[i]
            patch.image = patch.tile.commit()
            if (patch.idle && !reached(patch, grid)) release(patch)
        }
        return urgent + ageing + settling
    }

    private fun lightSlow(work: SnowWork, grid: SweepGrid, room: Int): Int {
        var used = 0
        while (used < room) {
            val patch = longestDue(work) ?: break
            val inTime = if (nanosPerPixel == 0f) room else (nanosLeft / nanosPerPixel).toInt()
            // As many rows as there is room for, so slow work fills its whole share.
            val rows = patch.slowRows(min(room - used, inTime))
            if (rows <= 0) break
            val area = rows * patch.slowWidth()
            used += timed(area) { patch.lightSlow(lighter, dents, grid, rows) }
            markLit(patch)
        }
        return used
    }

    private fun longestDue(work: SnowWork): SnowPatch? {
        var longest: SnowPatch? = null
        var since = Never
        for (i in shown.indices) {
            val asked = shown[i].since(work)
            if (asked < since) {
                since = asked
                longest = shown[i]
            }
        }
        return longest
    }

    private fun markLit(patch: SnowPatch) {
        if (patch.litAt == frame) return
        patch.litAt = frame
        lit += patch
    }

    private fun reached(patch: SnowPatch, grid: SweepGrid): Boolean {
        val x = patch.left - 1
        val y = patch.top - 1
        for (i in dents.indices) {
            val s = dents[i].stamp
            if (
                s.left - 1 < x + TileSize &&
                    right(s) > x &&
                    s.top - 1 < y + TileSize &&
                    bottom(s) > y
            ) {
                return true
            }
        }
        fun first(pixel: Int) = max(0, floor((pixel / bake.scale - 2.4f) / SnowCell - 1.5f).toInt())
        fun last(pixel: Int) = ceil((pixel / bake.scale + 2.4f) / SnowCell + .5f).toInt()
        for (row in first(y)..min(grid.height - 1, last(y + TileSize))) {
            for (column in first(x)..min(grid.width - 1, last(x + TileSize))) {
                if (grid.amount[row * grid.width + column] > 0f) return true
            }
        }
        return false
    }

    private fun release(patch: SnowPatch) {
        shown -= patch
        places[patch.top / SnowPatchSize * columns + patch.left / SnowPatchSize] = null
        spare += patch.tile
    }
}
