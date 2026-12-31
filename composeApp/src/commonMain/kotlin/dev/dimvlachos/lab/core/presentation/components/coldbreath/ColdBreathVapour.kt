package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal const val VapourCell = 4f

private const val MaxPuffs = 6
private const val PuffLife = 2.4f
private const val LongestStep = .035f
private const val WarmestWithBreath = .02f
private const val MostDensity = 3f

// The furthest one step carries and spreads the cloud, in cells.
private const val Reach = 3

// The noise potential is worked out at every second cell only.
private const val NodeSize = 2 * VapourCell

// The prototype mixes with taps 2.4 dp out. These are 4 dp out, so they mix in (2.4 / 4)² as much.
private const val SpreadShare = .36f

// Past this many squared radii a source adds less than a millionth, and would keep the box large.
private const val SourceReach = 12f

// A push under this many dp a second is left out.
private const val FaintestPush = .05f

// How much shows through a cloud of each density, exp(-1.9 density): working that out at every cell
// is too slow on a phone.
private const val ClearSteps = 256
private const val ClearestDense = 4
private val Clearness = FloatArray(ClearSteps * ClearestDense + 2) { exp(-it * 1.9f / ClearSteps) }

private fun clearness(density: Float): Float {
    if (density >= ClearestDense) return exp(-density * 1.9f)
    val at = density * ClearSteps
    val step = at.toInt()
    return lerp(Clearness[step], Clearness[step + 1], at - step)
}

internal val ColdBreathFilm.lamp: Offset
    get() = Offset(width * .5f, height * .125f + 13f * height / 345f)

// The cloud of breath over the film, on a grid of [VapourCell] dp. It is worked out on the CPU:
// an Android shader can't draw into a bitmap, and in 8 bits the fading would stall.
internal class ColdBreathVapour(private val film: ColdBreathFilm) {
    val columns = ceil(film.width / VapourCell).toInt()
    val rows = ceil(film.height / VapourCell).toInt()

    // One empty cell all round, so that a cell's four neighbours can always be read.
    private val stride = columns + 2
    private val density = FloatArray(stride * (rows + 2))
    private val moved = FloatArray(density.size)
    private val nodes = columns / 2 + 2
    private val potential = FloatArray(nodes * (rows / 2 + 2))
    private val slowNoise = NoiseRow(nodes)
    private val quickNoise = NoiseRow(nodes)
    private val slow = FloatArray(nodes)
    private val quick = FloatArray(nodes)
    private val windX = FloatArray(columns)
    private val windY = FloatArray(columns)
    private val grainNoise = FractalRow(columns)
    private val grain = FloatArray(columns)
    private val inCell = FloatArray(columns)

    // Every cell with any density is inside this.
    private val held = CellBox()
    private val working = CellBox()

    private val puffs = ArrayDeque<Puff>(MaxPuffs)
    private val whirls = Array(MaxPuffs) { Whirl() }

    private val surface by lazy { PixelSurface(columns, rows) }
    private var picture: ImageBitmap? = null
    private var stale = true

    // The cells of the picture with anything in them.
    private val painted = CellBox()
    private val paint = Paint().apply { filterQuality = FilterQuality.Low }

    // The light falls from above, leaning away from the middle.
    private val lightX = FloatArray(columns)
    private val lightY = FloatArray(columns)
    private val lampAcross = FloatArray(columns)
    private val lampDown = FloatArray(rows)
    private val ground = FloatArray(rows)

    var workedCells = 0
        private set

    val boxIsEmpty: Boolean
        get() = held.isEmpty

    init {
        for (column in 0 until columns) {
            val x = (column + .5f) * VapourCell
            val lean = ((x / film.width - .5f) * 2.4f).coerceIn(-.5f, .5f)
            val length = sqrt(lean * lean + 1f)
            lightX[column] = lean / length
            lightY[column] = 1f / length
            val off = (x - film.lamp.x) / film.height
            lampAcross[column] = exp(-off * off * 16f)
        }
        for (row in 0 until rows) {
            val y = (row + .5f) * VapourCell
            val off = (y - film.lamp.y) / film.height
            lampDown[row] = exp(-off * off * 16f)
            ground[row] = 1f - .55f * smooth(.76f, .88f, y / film.height)
        }
    }

    operator fun get(column: Int, row: Int): Float = density[at(column, row)]

    operator fun set(column: Int, row: Int, value: Float) {
        density[at(column, row)] = value
        held.include(column, row, column + 1, row + 1)
        stale = true
    }

    fun clear() {
        density.fill(0f)
        held.clear()
        puffs.clear()
        stale = true
    }

    fun drop() {
        if (!held.isEmpty || puffs.isNotEmpty()) clear()
    }

    // [strength] is 1 for a first syllable, less for a later one or an [idle] breath.
    fun puff(
        speaker: Speaker,
        mouthX: Float,
        mouthY: Float,
        strength: Float,
        cold: Float,
        time: Float,
        idle: Boolean = false,
    ) {
        if (cold < .06f) return
        val facing = film.heads[speaker.ordinal].facing
        val sway = sin(time * 12.9f + speaker.ordinal) * .16f
        val angle = -.26f + sway * 2f + if (idle) .45f else 0f
        val unit = film.faceSize / 78f
        if (puffs.size == MaxPuffs) puffs.removeFirst()
        puffs.addLast(
            Puff(
                x = mouthX + facing * 2f,
                y = mouthY,
                towardX = facing * cos(angle),
                towardY = sin(angle),
                reach = (if (idle) 30f else 52f) * unit,
                force = (if (idle) 60f else 112f) * sqrt(strength) * unit,
                radius = (if (idle) 5f else 8.5f) * unit,
                flow = (if (idle) 11f else 26f) * strength,
                lasts = if (idle) .5f else .24f,
            ),
        )
    }

    // [time] only runs while the film plays. The words are added and eaten after this.
    fun step(dt: Float, time: Float, cold: Float) {
        workedCells = 0
        // Not stepped, a cloud would hang on as it is and come back with the next pull.
        if (cold <= WarmestWithBreath) {
            drop()
            return
        }
        if (dt <= 0f) return
        for (puff in puffs) puff.age += dt
        while (puffs.isNotEmpty() && puffs.first().age > PuffLife) puffs.removeFirst()

        val h = min(dt, LongestStep)
        working.clear()
        if (!held.isEmpty) {
            working.include(
                held.left - Reach,
                held.top - Reach,
                held.right + Reach,
                held.bottom + Reach,
            )
        }
        for (i in puffs.indices) whirls[i].take(puffs[i], h, cold)
        if (working.isEmpty) return
        working.clamp(columns, rows)

        carry(h, time, puffs.size)
        spread(
            share = share(h),
            fade = exp(-h * lerp(3.4f, .95f, smooth(.2f, 1f, cold))),
            loss = h * .02f,
            sources = puffs.size,
        )
    }

    // The mixing part of a step alone, so that how far it spreads can be checked.
    fun blur(dt: Float) {
        if (held.isEmpty) return
        working.clear()
        working.include(held.left - 1, held.top - 1, held.right + 1, held.bottom + 1)
        working.clamp(columns, rows)
        density.copyInto(moved)
        spread(share(min(dt, LongestStep)), fade = 1f, loss = 0f, sources = 0)
    }

    // A word still forming gives off breath where its blurred letters are.
    fun add(
        word: SpokenWord,
        pose: WordPose,
        mask: WordMask,
        dt: Float,
        cold: Float,
        time: Float,
    ) {
        if (dt <= 0f || cold <= WarmestWithBreath) return
        val rate =
            min(dt, LongestStep) *
                3.2f *
                (1f - pose.settled) *
                (1f - .8f * smooth(.3f, 1.2f, pose.age))
        if (rate <= .001f) return
        val amount = rate * smooth(0f, .08f, pose.age) * (1f - thinning(pose, cold))
        if (amount <= 0f) return
        val seed = word.id * .731f
        under(
            pose,
            mask,
            column = { point, x -> grainNoise.place(point, x * .085f + seed) },
            line = { points, y -> grainNoise.read(y * .085f + time * .8f, points, grain) },
        ) { point, column, row, x, y ->
            val value = mask.add(x, y)
            if (value > 0f) {
                density[at(column, row)] += amount * value * (.3f + 1.4f * grain[point])
                held.include(column, row, column + 1, row + 1)
            }
        }
    }

    // Once its letters show, a word clears the cloud where they are. After every word's [add].
    fun eat(pose: WordPose, mask: WordMask, dt: Float, cold: Float) {
        if (dt <= 0f || cold <= WarmestWithBreath) return
        val bite =
            min(1f, min(dt, LongestStep) * 5.5f) *
                smooth(.16f, .34f, pose.age) *
                (1f - pose.settled)
        if (bite < .001f) return
        under(pose, mask) { _, column, row, x, y ->
            density[at(column, row)] *= 1f - min(1f, mask.eat(x, y) * bite)
        }
    }

    // The scene's warmth is left to draw's alpha, so that warming a paused film clears the cloud
    // too.
    fun shade(): ImageBitmap {
        picture?.let { if (!stale) return it }
        val pixels = surface.pixels
        pixels.fill(0)
        var left = columns
        var top = rows
        var right = 0
        var bottom = 0
        for (row in held.top until held.bottom) {
            var i = at(held.left, row)
            for (column in held.left until held.right) {
                val here = density[i]
                if (here >= .004f) {
                    // The slope over 2.2 dp each way, which is .55 of a cell.
                    val slopeX = .55f * (density[i + 1] - density[i - 1])
                    val slopeY = .55f * (density[i + stride] - density[i - stride])
                    val facing = slopeX * lightX[column] + slopeY * lightY[column]
                    val lit = (.42f + facing * 2.6f).coerceIn(0f, 1f)
                    val alpha = (1f - clearness(here)) * .66f * ground[row]
                    val warmth = lampAcross[column] * lampDown[row]
                    pixels[row * columns + column] =
                        argb(
                            alpha,
                            lerp(.50f, .95f, lit) + .16f * warmth,
                            lerp(.63f, .975f, lit) + .06f * warmth,
                            lerp(.78f, 1f, lit) - .05f * warmth,
                        )
                    left = min(left, column)
                    top = min(top, row)
                    right = max(right, column + 1)
                    bottom = row + 1
                }
                i++
            }
        }
        painted.clear()
        painted.include(left, top, right, bottom)
        stale = false
        return surface.commit().also { picture = it }
    }

    // The canvas is in film dp.
    fun draw(canvas: Canvas, cold: Float) {
        val shown = smooth(.04f, .6f, cold)
        if (shown <= 0f || held.isEmpty) return
        val image = shade()
        if (painted.isEmpty) return
        paint.alpha = shown
        // Only where there is cloud, with a clear cell round it for the smoothing: the rest of the
        // grid covers the film, and would be blended for nothing.
        val left = max(0, painted.left - 1)
        val top = max(0, painted.top - 1)
        val size =
            IntSize(
                min(columns, painted.right + 1) - left,
                min(rows, painted.bottom + 1) - top,
            )
        val cell = VapourCell.toInt()
        canvas.drawImageRect(
            image = image,
            srcOffset = IntOffset(left, top),
            srcSize = size,
            dstOffset = IntOffset(left * cell, top * cell),
            dstSize = IntSize(size.width * cell, size.height * cell),
            paint = paint,
        )
    }

    private fun at(column: Int, row: Int): Int = (row + 1) * stride + column + 1

    private fun share(h: Float): Float = (1f - exp(-h * 16f)) * SpreadShare

    private fun argb(alpha: Float, red: Float, green: Float, blue: Float): Int {
        fun byte(value: Float) = (value.coerceIn(0f, 1f) * 255f + .5f).toInt()
        return (byte(alpha) shl 24) or (byte(red) shl 16) or (byte(green) shl 8) or byte(blue)
    }

    // The noise whose curl stirs the cloud, at the nodes round the box.
    private fun stir(time: Float) {
        val first = working.left / 2
        val points = (working.right - 1) / 2 + 2 - first
        for (point in 0 until points) {
            val x = (first + point) * NodeSize
            slowNoise.place(point, x * .030f)
            quickNoise.place(point, x * .075f + time * .5f)
        }
        for (j in working.top / 2..(working.bottom - 1) / 2 + 1) {
            val y = j * NodeSize
            slowNoise.read(y * .030f + time * .35f, points, slow)
            quickNoise.read(y * .075f + 9f, points, quick)
            for (point in 0 until points) {
                potential[j * nodes + first + point] = slow[point] * 420f + quick[point] * 230f
            }
        }
    }

    // Moves the cloud along the curl of the noise, its own slow rise and each puff's two whirls.
    private fun carry(h: Float, time: Float, count: Int) {
        stir(time)
        for (row in working.top until working.bottom) {
            val downBlock = if (row % 2 == 0) .25f else .75f
            for (column in working.left until working.right) {
                val acrossBlock = if (column % 2 == 0) .25f else .75f
                val node = row / 2 * nodes + column / 2
                val topLeft = potential[node]
                val topRight = potential[node + 1]
                val bottomLeft = potential[node + nodes]
                val bottomRight = potential[node + nodes + 1]
                windX[column] =
                    lerp(bottomLeft - topLeft, bottomRight - topRight, acrossBlock) / NodeSize
                windY[column] =
                    -lerp(topRight - topLeft, bottomRight - bottomLeft, downBlock) / NodeSize - 7f
            }
            for (k in 0 until count) whirls[k].blow(row, working.left, working.right)
            var i = at(working.left, row)
            for (column in working.left until working.right) {
                val fromX = (column - windX[column] * h / VapourCell).coerceIn(-1f, columns - .001f)
                val fromY = (row - windY[column] * h / VapourCell).coerceIn(-1f, rows - .001f)
                val left = floor(fromX).toInt()
                val top = floor(fromY).toInt()
                val from = at(left, top)
                moved[i] =
                    lerp(
                        lerp(density[from], density[from + 1], fromX - left),
                        lerp(density[from + stride], density[from + stride + 1], fromX - left),
                        fromY - top,
                    )
                i++
            }
        }
        // What an earlier step left just outside must not be mixed in.
        val box = working
        moved.fill(0f, at(box.left - 1, box.top - 1), at(box.right, box.top - 1) + 1)
        moved.fill(0f, at(box.left - 1, box.bottom), at(box.right, box.bottom) + 1)
        for (row in box.top until box.bottom) {
            moved[at(box.left - 1, row)] = 0f
            moved[at(box.right, row)] = 0f
        }
    }

    private fun spread(share: Float, fade: Float, loss: Float, sources: Int) {
        var left = columns
        var top = rows
        var right = 0
        var bottom = 0
        for (row in working.top until working.bottom) {
            var i = at(working.left, row)
            for (column in working.left until working.right) {
                val here = moved[i]
                val around =
                    .25f * (moved[i - 1] + moved[i + 1] + moved[i - stride] + moved[i + stride])
                density[i] = max(0f, (here + (around - here) * share) * fade - loss)
                i++
            }
            for (k in 0 until sources) whirls[k].feed(row, working.left, working.right)
            i = at(working.left, row)
            var first = -1
            var last = -1
            for (column in working.left until working.right) {
                val value = min(density[i], MostDensity)
                density[i] = value
                if (value > 0f) {
                    if (first < 0) first = column
                    last = column
                }
                i++
            }
            if (first >= 0) {
                left = min(left, first)
                top = min(top, row)
                right = max(right, last + 1)
                bottom = row + 1
            }
        }
        workedCells = working.cells
        held.clear()
        held.include(left, top, right, bottom)
        stale = true
    }

    // Calls [cell] for every grid cell under a word's atlas cell, with the point of the atlas cell
    // it falls on. [column] is told where each column falls first, and [line] each row.
    private inline fun under(
        pose: WordPose,
        mask: WordMask,
        column: (point: Int, x: Float) -> Unit = { _, _ -> },
        line: (points: Int, y: Float) -> Unit = { _, _ -> },
        cell: (point: Int, column: Int, row: Int, x: Float, y: Float) -> Unit,
    ) {
        val left = pose.x - CellPadding * pose.scaleX
        val top = pose.y - (film.hangSize + CellPadding) * pose.scaleY
        val firstColumn = max(0, ceil(left / VapourCell - .5f).toInt())
        val firstRow = max(0, ceil(top / VapourCell - .5f).toInt())
        val lastColumn =
            min(columns - 1, floor((left + mask.width * pose.scaleX) / VapourCell - .5f).toInt())
        val lastRow =
            min(rows - 1, floor((top + mask.height * pose.scaleY) / VapourCell - .5f).toInt())
        val points = max(0, lastColumn - firstColumn + 1)
        for (point in 0 until points) {
            inCell[point] = ((firstColumn + point + .5f) * VapourCell - left) / pose.scaleX
            column(point, inCell[point])
        }
        for (row in firstRow..lastRow) {
            val y = ((row + .5f) * VapourCell - top) / pose.scaleY
            line(points, y)
            for (point in 0 until points) {
                cell(point, firstColumn + point, row, inCell[point], y)
            }
        }
        stale = true
    }

    private class Puff(
        val x: Float,
        val y: Float,
        val towardX: Float,
        val towardY: Float,
        val reach: Float,
        val force: Float,
        val radius: Float,
        val flow: Float,
        val lasts: Float,
    ) {
        var age = 0f
    }

    // A puff as one step sees it. A Gaussian is the product of one along x and one along y, so
    // each is worked out once to a column and once to a row, and only the cells it reaches are
    // visited.
    private inner class Whirl {
        private var x = 0f
        private var y = 0f
        private var towardX = 0f
        private var towardY = 0f
        private var force = 0f
        private var radiusSquared = 1f
        private var flow = 0f
        private val windAcross = Bell(columns)
        private val windDown = Bell(rows)
        private val sourceAcross = Bell(columns)
        private val sourceDown = Bell(rows)

        fun take(puff: Puff, h: Float, cold: Float) {
            val age = puff.age
            val gone = puff.reach * (1f - exp(-age * 3f))
            x = puff.x + puff.towardX * gone
            y = puff.y + puff.towardY * gone - age * age * 3f
            val radius = 15f + 28f * (1f - exp(-age * 2.2f))
            radiusSquared = radius * radius
            force = puff.force * exp(-age * 2.3f)
            towardX = puff.towardX
            towardY = puff.towardY
            // A little past where the push becomes too faint.
            val felt = (ln(max(1f, force / FaintestPush)) + .01f) * radiusSquared
            windAcross.ring(x, radiusSquared, felt)
            windDown.ring(y, radiusSquared, felt)

            flow =
                puff.flow *
                    smooth(0f, .05f, age) *
                    (1f - smooth(puff.lasts * .6f, puff.lasts, age)) *
                    smooth(.08f, .7f, cold) *
                    h
            val sourceX = puff.x + puff.towardX * 6f
            val sourceY = puff.y + puff.towardY * 6f
            val squared = puff.radius * puff.radius
            val furthest = SourceReach * squared
            sourceAcross.ring(sourceX, squared, furthest)
            sourceDown.ring(sourceY, squared, furthest)
            if (flow > 0f) {
                val around = sqrt(furthest)
                working.include(
                    floor((sourceX - around) / VapourCell).toInt(),
                    floor((sourceY - around) / VapourCell).toInt(),
                    floor((sourceX + around) / VapourCell).toInt() + 1,
                    floor((sourceY + around) / VapourCell).toInt() + 1,
                )
            }
        }

        // Adds the puff's two whirls to the wind of one row.
        fun blow(row: Int, left: Int, right: Int) {
            val down = windDown.values[row]
            if (force * down < FaintestPush) return
            val dy = (row + .5f) * VapourCell - y
            for (column in max(left, windAcross.from) until min(right, windAcross.until)) {
                val push = force * windAcross.values[column] * down
                if (push < FaintestPush) continue
                val dx = (column + .5f) * VapourCell - x
                val turn = (towardX * dy - towardY * dx) * 2f / radiusSquared
                windX[column] += push * (towardX - dy * turn)
                windY[column] += push * (towardY + dx * turn)
            }
        }

        // Adds the breath leaving the mouth to one row.
        fun feed(row: Int, left: Int, right: Int) {
            val down = sourceDown.values[row]
            if (flow <= 0f || down <= 0f) return
            val start = max(left, sourceAcross.from)
            var i = at(start, row)
            for (column in start until min(right, sourceAcross.until)) {
                density[i++] += flow * sourceAcross.values[column] * down
            }
        }
    }

    // A Gaussian along one side of the grid, nothing further out than it was asked for.
    private class Bell(size: Int) {
        val values = FloatArray(size)
        var from = 0
            private set

        var until = 0
            private set

        fun ring(centre: Float, squared: Float, furthest: Float) {
            from = values.size
            until = 0
            for (i in values.indices) {
                val off = (i + .5f) * VapourCell - centre
                val away = off * off
                if (away > furthest) {
                    values[i] = 0f
                } else {
                    values[i] = exp(-away / squared)
                    from = min(from, i)
                    until = i + 1
                }
            }
        }
    }

    // [right] and [bottom] are just past the last cell.
    private class CellBox {
        var left = 0
        var top = 0
        var right = 0
        var bottom = 0

        val isEmpty: Boolean
            get() = right <= left || bottom <= top

        val cells: Int
            get() = if (isEmpty) 0 else (right - left) * (bottom - top)

        fun clear() {
            left = 0
            top = 0
            right = 0
            bottom = 0
        }

        fun include(left: Int, top: Int, right: Int, bottom: Int) {
            if (right <= left || bottom <= top) return
            if (isEmpty) {
                this.left = left
                this.top = top
                this.right = right
                this.bottom = bottom
            } else {
                this.left = min(this.left, left)
                this.top = min(this.top, top)
                this.right = max(this.right, right)
                this.bottom = max(this.bottom, bottom)
            }
        }

        fun clamp(columns: Int, rows: Int) {
            left = left.coerceIn(0, columns)
            top = top.coerceIn(0, rows)
            right = right.coerceIn(0, columns)
            bottom = bottom.coerceIn(0, rows)
        }
    }
}
