// Helpers inside the loops are inline: a phone that compiles as it goes may leave a small function
// interpreted for the whole run, called once for every cell.
@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.teasteep

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val FlowCell = 7f
private const val StrandCell = 1.5f
private const val StrandsBefore = 110f
private const val PressurePasses = 8
private const val Fastest = 900f
private const val EdgeDrag = .26f
private const val Mixing = 8.5f
private const val MostStrand = 2.6f
private const val FaintestStrand = .002f
private const val FadeIn = 10

// Past this many squared radii a landed drop pushes less than a millionth.
private const val PushReach = 14f

internal inline fun between(value: Float, low: Float, high: Float): Float =
    if (value < low) low else if (value > high) high else value

internal inline fun ramp(from: Float, to: Float, value: Float): Float {
    val t = between((value - from) / (to - from), 0f, 1f)
    return t * t * (3f - 2f * t)
}

private inline fun floored(x: Float): Int {
    val i = x.toInt()
    return if (x < i) i - 1 else i
}

private inline fun lengthOf(x: Float, y: Float): Float = sqrt(x * x + y * y)

private inline fun bagEdge(x: Float, y: Float): Float {
    val across = abs(x) - 23f
    val down = abs(y) - 26f
    return lengthOf(max(across, 0f), max(down, 0f)) + min(max(across, down), 0f)
}

private inline fun sampled(
    values: FloatArray,
    columns: Int,
    rows: Int,
    x: Float,
    y: Float,
): Float {
    val px = between(x, 0f, columns - 1.001f)
    val py = between(y, 0f, rows - 1.001f)
    val column = px.toInt()
    val row = py.toInt()
    val part = px - column
    val at = row * columns + column
    val above = values[at] + (values[at + 1] - values[at]) * part
    val below = values[at + columns] + (values[at + columns + 1] - values[at + columns]) * part
    return above + (below - above) * (py - row)
}

private object TeaNoise {
    val values = FloatArray(65536)

    init {
        var seed = 7L
        for (i in values.indices) {
            seed = seed * 16807L % 2147483647L
            values[i] = seed / 2147483647f
        }
    }
}

private inline fun noise(values: FloatArray, x: Float, y: Float): Float {
    val column = floored(x)
    val row = floored(y)
    var across = x - column
    var down = y - row
    across = across * across * (3f - 2f * across)
    down = down * down * (3f - 2f * down)
    val left = column and 255
    val right = column + 1 and 255
    val top = (row and 255) shl 8
    val bottom = (row + 1 and 255) shl 8
    val above = values[left or top] + (values[right or top] - values[left or top]) * across
    val below = values[left or bottom] + (values[right or bottom] - values[left or bottom]) * across
    return above + (below - above) * down
}

internal class TeaSamples(count: Int, from: Float, span: Float, cells: Int, across: Float) {
    val at = IntArray(count)
    val part = FloatArray(count)

    init {
        for (i in 0 until count) {
            val place = (from + (i + .5f) * span / count) * cells / across - .5f
            val held = between(place, 0f, cells - 1.001f)
            at[i] = held.toInt()
            part[i] = held - at[i]
        }
    }
}

internal fun sampleRow(values: FloatArray, columns: Int, at: Int, part: Float, into: FloatArray) {
    val from = at * columns
    for (i in 0 until columns) {
        val above = values[from + i]
        into[i] = above + (values[from + columns + i] - above) * part
    }
}

// Worked out on the CPU: an Android shader can't draw into a bitmap, and in 8 bits the fading would
// stall.
internal class TeaSteepLiquid(val width: Float, val height: Float, anchor: Float) {
    val columns = max(2, (width / FlowCell).roundToInt())
    val rows = max(2, (height / FlowCell).roundToInt())
    val left = max(0f, round(anchor - StrandsBefore))
    val strandColumns = max(2, ((width - left) / StrandCell).roundToInt())
    val strandRows = max(2, (height / StrandCell).roundToInt())

    var flowX = FloatArray(columns * rows)
        private set

    var flowY = FloatArray(columns * rows)
        private set

    var tint = FloatArray(columns * rows)
        private set

    var steeped = FloatArray(columns * rows)
        private set

    var cleared = FloatArray(columns * rows)
        private set

    var strands = FloatArray(strandColumns * strandRows)
        private set

    var firstStrand = strandRows
        private set

    var lastStrand = -1
        private set

    private var nextFlowX = FloatArray(columns * rows)
    private var nextFlowY = FloatArray(columns * rows)
    private var nextTint = FloatArray(columns * rows)
    private var nextSteeped = FloatArray(columns * rows)
    private var nextCleared = FloatArray(columns * rows)
    private var nextStrands = FloatArray(strandColumns * strandRows)
    private var pressure = FloatArray(columns * rows)
    private var nextPressure = FloatArray(columns * rows)
    private val curl = FloatArray(columns * rows)
    private val divergence = FloatArray(columns * rows)

    private val acrossStrands = TeaSamples(strandColumns, left, width - left, columns, width)
    private val downStrands = TeaSamples(strandRows, 0f, height, rows, height)
    private val rowFlowX = FloatArray(columns)
    private val rowFlowY = FloatArray(columns)

    private val cellWidth = width / columns
    private val cellHeight = height / rows
    private val strandsPerDp = strandColumns / (width - left)
    private val strandRowsPerDp = strandRows / height

    fun step(input: TeaInput) {
        flow(input)
        if (input.wipe) wipe(input.strength)
        for (row in 0 until rows) spreadRow(row, input)
        tint = nextTint.also { nextTint = tint }
        steeped = nextSteeped.also { nextSteeped = steeped }
        cleared = nextCleared.also { nextCleared = cleared }
        carryStrands(input)
    }

    private fun wipe(strength: Float) {
        tint.fill(strength)
        steeped.fill(0f)
        cleared.fill(0f)
        strands.fill(0f)
        firstStrand = strandRows
        lastStrand = -1
    }

    private fun flow(input: TeaInput) {
        for (row in 0 until rows) curlRow(row)
        for (row in 0 until rows) pushRow(row, input)
        flowX = nextFlowX.also { nextFlowX = flowX }
        flowY = nextFlowY.also { nextFlowY = flowY }
        for (row in 0 until rows) divergeRow(row)
        for (pass in 0 until PressurePasses) {
            for (row in 0 until rows) pressRow(row)
            pressure = nextPressure.also { nextPressure = pressure }
        }
        for (row in 0 until rows) settleRow(row)
    }

    private fun curlRow(row: Int) {
        val columns = columns
        val flowX = flowX
        val flowY = flowY
        val curl = curl
        val up = if (row > 0) columns else 0
        val down = if (row < rows - 1) columns else 0
        val from = row * columns
        for (i in 0 until columns) {
            val at = from + i
            val before = if (i > 0) at - 1 else at
            val after = if (i < columns - 1) at + 1 else at
            curl[at] = flowY[after] - flowY[before] - flowX[at + down] + flowX[at - up]
        }
    }

    private fun pushRow(row: Int, input: TeaInput) {
        val columns = columns
        val rows = rows
        val flowX = flowX
        val flowY = flowY
        val nextX = nextFlowX
        val nextY = nextFlowY
        val curl = curl
        val strands = strands
        val strandColumns = strandColumns
        val strandRows = strandRows
        val strandsPerDp = strandsPerDp
        val left = left
        val grain = TeaNoise.values
        val cellWidth = cellWidth
        val dt = input.dt
        val time = input.time
        val stir = input.stir
        val bagX = input.bagX
        val bagY = input.bagY
        val bagSpeedX = input.bagSpeedX * .55f
        val bagSpeedY = input.bagSpeedY * .55f
        val hits = input.hitCount
        val hitX = input.hitX
        val hitY = input.hitY
        val carryX = dt / cellWidth
        val carryY = dt / cellHeight
        val follow = 1f - exp(-dt * 14f)
        val drag = exp(-dt * .85f) * if (row == 0 || row == rows - 1) EdgeDrag else 1f
        val up = if (row > 0) columns else 0
        val down = if (row < rows - 1) columns else 0
        val y = (row + .5f) * cellHeight
        val strandRow = y * strandRowsPerDp - .5f
        val from = row * columns
        for (i in 0 until columns) {
            val at = from + i
            val before = if (i > 0) at - 1 else at
            val after = if (i < columns - 1) at + 1 else at
            val x = (i + .5f) * cellWidth
            val backX = i - flowX[at] * carryX
            val backY = row - flowY[at] * carryY
            var u = sampled(flowX, columns, rows, backX, backY)
            var v = sampled(flowY, columns, rows, backX, backY)
            var slopeX = abs(curl[after]) - abs(curl[before])
            var slopeY = abs(curl[at + down]) - abs(curl[at - up])
            val steep = lengthOf(slopeX, slopeY) + 1e-3f
            slopeX /= steep
            slopeY /= steep
            u += slopeY * curl[at] * 9f * dt
            v -= slopeX * curl[at] * 9f * dt

            if (x >= left) {
                val strandColumn = (x - left) * strandsPerDp - .5f
                val strand = sampled(strands, strandColumns, strandRows, strandColumn, strandRow)
                if (strand > .001f) {
                    v += strand * 260f * dt
                    val sway = min(strand, 1f) * 520f * dt
                    u += (noise(grain, x * .018f + time * .35f, y * .018f) - .5f) * sway
                    v += (noise(grain, x * .018f + 7.3f, y * .018f + time * .31f) - .5f) * sway
                }
            }

            if (stir > 0f) {
                val across = (x - bagX) / 36f
                val along = (y - bagY) / 44f
                val off = across * across + along * along
                if (off < 5f) {
                    val share = stir * exp(-off * 1.6f) * follow
                    u += (bagSpeedX - u) * share
                    v += (bagSpeedY - v) * share
                }
            }

            for (hit in 0 until hits) {
                val awayX = x - hitX[hit]
                val awayY = y - hitY[hit]
                val length = lengthOf(awayX, awayY) + 1f
                val off = length * length / 900f
                if (off < PushReach) {
                    val push = exp(-off) * dt * 900f / length
                    u += awayX * push
                    v += awayY * push
                }
            }

            val slowed = if (i == 0 || i == columns - 1) drag * EdgeDrag else drag
            nextX[at] = between(u * slowed, -Fastest, Fastest)
            nextY[at] = between(v * slowed, -Fastest, Fastest)
        }
    }

    private fun divergeRow(row: Int) {
        val columns = columns
        val flowX = flowX
        val flowY = flowY
        val divergence = divergence
        val up = if (row > 0) columns else 0
        val down = if (row < rows - 1) columns else 0
        val from = row * columns
        for (i in 0 until columns) {
            val at = from + i
            val before = if (i > 0) at - 1 else at
            val after = if (i < columns - 1) at + 1 else at
            divergence[at] =
                .5f * (flowX[after] - flowX[before] + flowY[at + down] - flowY[at - up])
        }
    }

    private fun pressRow(row: Int) {
        val columns = columns
        val pressure = pressure
        val next = nextPressure
        val divergence = divergence
        val up = if (row > 0) columns else 0
        val down = if (row < rows - 1) columns else 0
        val from = row * columns
        for (i in 0 until columns) {
            val at = from + i
            val before = if (i > 0) at - 1 else at
            val after = if (i < columns - 1) at + 1 else at
            next[at] =
                (pressure[before] + pressure[after] + pressure[at - up] + pressure[at + down] -
                    divergence[at]) * .25f
        }
    }

    private fun settleRow(row: Int) {
        val columns = columns
        val flowX = flowX
        val flowY = flowY
        val pressure = pressure
        val up = if (row > 0) columns else 0
        val down = if (row < rows - 1) columns else 0
        val from = row * columns
        for (i in 0 until columns) {
            val at = from + i
            val before = if (i > 0) at - 1 else at
            val after = if (i < columns - 1) at + 1 else at
            flowX[at] -= .5f * (pressure[after] - pressure[before])
            flowY[at] -= .5f * (pressure[at + down] - pressure[at - up])
        }
    }

    private fun spreadRow(row: Int, input: TeaInput) {
        val columns = columns
        val rows = rows
        val flowX = flowX
        val flowY = flowY
        val tint = tint
        val steeped = steeped
        val cleared = cleared
        val nextTint = nextTint
        val nextSteeped = nextSteeped
        val nextCleared = nextCleared
        val strands = strands
        val strandColumns = strandColumns
        val strandRows = strandRows
        val strandsPerDp = strandsPerDp
        val left = left
        val grain = TeaNoise.values
        val cellWidth = cellWidth
        val dt = input.dt
        val time = input.time
        val strength = input.strength
        val quiet = input.quiet
        val lemon = input.mode == TeaMode.Lemon
        val bagX = input.bagX
        val bagY = input.bagY
        val fresh = min(1f, input.emit * 3f) * .9f
        val hits = input.hitCount
        val hitX = input.hitX
        val hitY = input.hitY
        val hitLemon = input.hitLemon
        val carryX = dt / cellWidth
        val carryY = dt / cellHeight
        val mixX = Mixing / cellWidth
        val mixY = Mixing / cellHeight
        val mix = 1f - exp(-dt * 52f)
        val steepedLeft = if (lemon) exp(-dt * 3.5f) else 1f
        val clearedLeft = if (lemon) 1f else exp(-dt * 3.5f)
        val steepedEven = if (lemon) 0f else dt * quiet * 1.5f
        val clearedEven = if (lemon) dt * quiet * 1.5f else 0f
        val turning = dt * (7.5f + quiet * 6f)
        val y = (row + .5f) * cellHeight
        val strandRow = y * strandRowsPerDp - .5f
        val from = row * columns
        for (i in 0 until columns) {
            val at = from + i
            val x = (i + .5f) * cellWidth
            val backX = i - flowX[at] * carryX
            val backY = row - flowY[at] * carryY
            var colour = sampled(tint, columns, rows, backX, backY)
            var tea = sampled(steeped, columns, rows, backX, backY)
            var clear = sampled(cleared, columns, rows, backX, backY)
            val here = row.toFloat()
            val teaAround =
                (sampled(steeped, columns, rows, i + mixX, here) +
                    sampled(steeped, columns, rows, i - mixX, here) +
                    sampled(steeped, columns, rows, i.toFloat(), here + mixY) +
                    sampled(steeped, columns, rows, i.toFloat(), here - mixY)) * .25f
            val clearAround =
                (sampled(cleared, columns, rows, i + mixX, here) +
                    sampled(cleared, columns, rows, i - mixX, here) +
                    sampled(cleared, columns, rows, i.toFloat(), here + mixY) +
                    sampled(cleared, columns, rows, i.toFloat(), here - mixY)) * .25f

            var ridge = 0f
            if (teaAround > .0005f && teaAround < .9995f) {
                val bendX = noise(grain, x * .016f + 3f, y * .016f + time * .25f)
                val bendY = noise(grain, x * .013f + 9f, y * .013f + 9f)
                val folds =
                    noise(grain, x * .022f + 4f * bendX, y * .022f + 4f * bendY - time * .4f)
                ridge = 1f - abs(2f * folds - 1f)
                ridge *= ridge * ridge
            }

            tea += (teaAround - tea) * mix * (.35f + .65f * ridge)
            clear += (clearAround - clear) * mix * .85f
            val teaGrows = tea * (1f - tea) * ramp(.0015f, .02f, tea)
            val clearGrows = clear * (1f - clear) * ramp(.0015f, .02f, clear)
            tea += teaGrows * dt * (5f + 17f * ridge) + steepedEven
            clear += clearGrows * dt * 13f + clearedEven
            if (fresh > 0f) {
                tea = max(tea, ramp(18f, -6f, bagEdge(x - bagX, y - bagY)) * fresh)
            }
            for (hit in 0 until hits) {
                if (hitLemon[hit]) {
                    val off = lengthOf(x - hitX[hit], y - hitY[hit])
                    clear = max(clear, ramp(15f, 3f, off))
                }
            }

            clear *= clearedLeft
            tea *= steepedLeft
            val reached = ramp(.12f, .95f, if (lemon) clear else tea)
            colour += (strength - colour) * (1f - exp(-turning * reached))
            if (!lemon && x >= left) {
                val strandColumn = (x - left) * strandsPerDp - .5f
                val strand = sampled(strands, strandColumns, strandRows, strandColumn, strandRow)
                tea = max(tea, min(.8f, strand * .55f))
            }
            nextTint[at] = colour
            nextSteeped[at] = min(tea, 1f)
            nextCleared[at] = min(clear, 1f)
        }
    }

    private fun carryStrands(input: TeaInput) {
        val perDp = strandRowsPerDp
        val reach = 2 + ceil(Fastest * input.dt * perDp).toInt()
        var first = firstStrand - reach
        var last = lastStrand + reach
        if (input.emit > 0f) {
            first = min(first, floor((input.bagY - 40f) * perDp).toInt())
            last = max(last, ceil((input.bagY + 40f) * perDp).toInt())
        }
        for (hit in 0 until input.hitCount) {
            if (input.hitLemon[hit]) continue
            first = min(first, floor((input.hitY[hit] - 16f) * perDp).toInt())
            last = max(last, ceil((input.hitY[hit] + 16f) * perDp).toInt())
        }

        nextStrands.fill(0f)
        var firstHeld = strandRows
        var lastHeld = -1
        for (row in max(0, first)..min(strandRows - 1, last)) {
            if (carryStrandRow(row, input)) {
                if (row < firstHeld) firstHeld = row
                lastHeld = row
            }
        }
        firstStrand = firstHeld
        lastStrand = lastHeld
        strands = nextStrands.also { nextStrands = strands }
    }

    private fun carryStrandRow(row: Int, input: TeaInput): Boolean {
        val across = strandColumns
        val down = strandRows
        val strands = strands
        val next = nextStrands
        val cleared = cleared
        val columns = columns
        val rows = rows
        val rowFlowX = rowFlowX
        val rowFlowY = rowFlowY
        val cellAt = acrossStrands.at
        val cellPart = acrossStrands.part
        val grain = TeaNoise.values
        val left = left
        val dt = input.dt
        val time = input.time
        val lemon = input.mode == TeaMode.Lemon
        val bagX = input.bagX
        val bagY = input.bagY
        val emit = input.emit
        val hits = input.hitCount
        val hitX = input.hitX
        val hitY = input.hitY
        val hitLemon = input.hitLemon
        val carryX = dt * strandsPerDp
        val carryY = dt * strandRowsPerDp
        val cellsPerDp = 1f / cellWidth
        val y = (row + .5f) / strandRowsPerDp
        val cellRow = y / cellHeight - .5f
        val dpPerStrand = 1f / strandsPerDp
        val pours = emit > 0f && abs(y - bagY) < 36f
        val poured = emit * ramp(-30f, 18f, y - bagY) * dt * 48f
        val fade = exp(-dt * (.5f + input.quiet * 3f))
        val from = row * across
        val flowRow = downStrands.at[row]
        val flowPart = downStrands.part[row]
        sampleRow(flowX, columns, flowRow, flowPart, rowFlowX)
        sampleRow(flowY, columns, flowRow, flowPart, rowFlowY)
        var holds = false
        for (i in 0 until across) {
            val cell = cellAt[i]
            val part = cellPart[i]
            val px = i - (rowFlowX[cell] + (rowFlowX[cell + 1] - rowFlowX[cell]) * part) * carryX
            val py = row - (rowFlowY[cell] + (rowFlowY[cell + 1] - rowFlowY[cell]) * part) * carryY
            val column = floored(px)
            val line = floored(py)
            var strand = 0f
            if (column >= 1 && column < across - 2 && line >= 1 && line < down - 2) {
                val b = line * across + column
                val one = strands[b]
                val two = strands[b + 1]
                val three = strands[b + across]
                val four = strands[b + across + 1]
                val high = max(max(one, two), max(three, four))
                if (high > 0f) {
                    val low = min(min(one, two), min(three, four))
                    val f = px - column
                    val a0 = f * (-.5f + f * (1f - .5f * f))
                    val a1 = 1f + f * f * (-2.5f + 1.5f * f)
                    val a2 = f * (.5f + f * (2f - 1.5f * f))
                    val a3 = f * f * (-.5f + .5f * f)
                    val e = py - line
                    val b0 = e * (-.5f + e * (1f - .5f * e))
                    val b1 = 1f + e * e * (-2.5f + 1.5f * e)
                    val b2 = e * (.5f + e * (2f - 1.5f * e))
                    val b3 = e * e * (-.5f + .5f * e)
                    val a = b - across
                    val c = b + across
                    val d = c + across
                    strand =
                        (strands[a - 1] * a0 +
                            strands[a] * a1 +
                            strands[a + 1] * a2 +
                            strands[a + 2] * a3) * b0 +
                            (strands[b - 1] * a0 + one * a1 + two * a2 + strands[b + 2] * a3) * b1 +
                            (strands[c - 1] * a0 + three * a1 + four * a2 + strands[c + 2] * a3) *
                                b2 +
                            (strands[d - 1] * a0 +
                                strands[d] * a1 +
                                strands[d + 1] * a2 +
                                strands[d + 2] * a3) * b3
                    strand = between(strand, max(0f, low - .05f), high + .05f)
                }
            } else {
                strand = sampled(strands, across, down, px, py)
            }

            val x = left + (i + .5f) * dpPerStrand
            if (pours && abs(x - bagX) < 33f) {
                val skin = ramp(7f, 0f, abs(bagEdge(x - bagX, y - bagY) + 1f))
                if (skin > 0f) {
                    val streaks = noise(grain, x * .17f + y * .03f, time * 1.1f) * .72f
                    val clouds = noise(grain, x * .11f + time * .7f, y * .11f + time * .7f) * .28f
                    strand += poured * skin * ramp(.46f, .70f, streaks + clouds)
                }
            }
            for (hit in 0 until hits) {
                if (!hitLemon[hit]) {
                    val off = lengthOf(x - hitX[hit], y - hitY[hit])
                    strand += ramp(15f, 3f, off) * dt * 4.5f
                }
            }

            if (strand > .0005f) {
                strand *= fade
                if (i < FadeIn) strand *= i.toFloat() / FadeIn
                if (lemon) {
                    val cellColumn = x * cellsPerDp - .5f
                    val clear = sampled(cleared, columns, rows, cellColumn, cellRow)
                    strand *= exp(-dt * 7f * clear)
                }
                if (strand > MostStrand) strand = MostStrand
                if (strand > FaintestStrand) holds = true
                next[from + i] = strand
            }
        }
        return holds
    }
}
