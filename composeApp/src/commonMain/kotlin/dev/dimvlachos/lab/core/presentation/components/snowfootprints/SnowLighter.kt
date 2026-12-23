@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val SunX = -.75f
private const val SunY = -.48f
private const val SunZ = .455f
private const val SunDrop = .511f

private const val PrintReach = .7f
private const val ShadowSteps = 8
private const val ShadowStep = .15f

private const val BareFrom = .45f

private const val BankReach = 2.4f

private const val ToneFrom = .82f
private const val ToneSteps = 2048

// Further past the knee than this is white to the last bit.
private val Tones =
    FloatArray(ToneSteps * 8 / 5) { 1f - .18f * exp(-(it.toFloat() / ToneSteps) / .18f) }

private const val LipSteps = 256
private const val LipReach = 16f
private val Lips = FloatArray(LipSteps * 16 + 2) { exp(-it.toFloat() / LipSteps) }

// No pixel is deeper inside a boot than this.
private const val EdgeFrom = -.5f
private const val EdgesToOne = 256
private const val EdgeSteps = 310
private const val CrestReach = .34f

private val HollowsAndCrests =
    FloatArray(EdgeSteps * 2) {
        val d = (it / 2) * (1f / EdgesToOne) + EdgeFrom
        if (it % 2 == 0) eased(d * -5f)
        else eased((d + .06f) * (1f / .09f)) * (1f - eased((d - .12f) * (1f / .22f)))
    }

private inline fun between(values: FloatArray, at: Int, share: Float): Float {
    val from = values[at]
    return from + (values[at + 1] - from) * share
}

// smooth(0f, 1f, t), without the division.
private inline fun eased(t: Float) = if (t <= 0f) 0f else if (t >= 1f) 1f else t * t * (3f - 2f * t)

private inline fun bank(c: Float) = -3.2f * c * c * c + 5.4f * c * (1f - c) * (1f - c)

// Bright snow rolls off toward white instead of clipping.
private inline fun tone(value: Float, tones: FloatArray): Float =
    if (value < ToneFrom) {
        value
    } else {
        val i = ((value - ToneFrom) * ToneSteps + .5f).toInt()
        tones[if (i < tones.size) i else tones.size - 1]
    }

private inline fun byte(value: Float): Int {
    val level = (value * 255f + .5f).toInt()
    return if (level < 0) 0 else if (level > 255) 255 else level
}

private fun lip(x: Float): Float {
    if (x >= LipReach) return 0f
    val u = x * LipSteps
    val i = u.toInt()
    return between(Lips, i, u - i)
}

internal class BootStamp(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    // Outside the boot's edge in half boots, negative inside it.
    val distance: FloatArray,
    val rise: FloatArray,
    val tread: FloatArray,
)

// Its scratch serves every print it makes, so each thread needs its own.
internal class BootMaker(private val half: Float, private val scale: Float) {
    private val room = ceil(4.2f * half * scale).toInt() + 2
    private val found = FloatArray(room * room)
    private val along = FloatArray(room * room)
    private val aside = FloatArray(room * room)

    fun stamp(x: Float, y: Float, dx: Float, dy: Float, side: Int): BootStamp {
        val x0 = floor((x - 2.1f * half) * scale).toInt()
        val y0 = floor((y - 2.1f * half) * scale).toInt()
        val across = ceil((x + 2.1f * half) * scale).toInt() - x0
        val down = ceil((y + 2.1f * half) * scale).toInt() - y0
        found.fill(Float.MAX_VALUE)
        var minX = across
        var minY = down
        var maxX = -1
        var maxY = -1
        for (j in 0 until down) {
            for (i in 0 until across) {
                val vx = (x0 + i + .5f) / scale - x
                val vy = (y0 + j + .5f) / scale - y
                val lx = (-vx * dy + vy * dx) / half
                val ly = (vx * dx + vy * dy) / half
                if (abs(lx) > 2.05f || abs(ly) > 2.05f) continue
                val d = boot(lx, ly, side)
                if (d >= PrintReach) continue
                val n = j * across + i
                found[n] = d
                along[n] = ly
                aside[n] = lx
                minX = min(minX, i)
                minY = min(minY, j)
                maxX = max(maxX, i)
                maxY = max(maxY, j)
            }
        }
        val width = max(0, maxX - minX + 1)
        val height = max(0, maxY - minY + 1)
        val distance = FloatArray(width * height)
        val rise = FloatArray(width * height)
        val tread = FloatArray(width * height)
        for (j in 0 until height) {
            for (i in 0 until width) {
                val from = (j + minY) * across + i + minX
                val to = j * width + i
                val d = found[from]
                distance[to] = d
                if (d >= PrintReach) continue
                rise[to] = .9f + .12f * along[from]
                tread[to] =
                    smooth(-.3f, .7f, sin(along[from] * 15.5f + abs(aside[from]) * 3.2f)) *
                        smooth(-.06f, -.18f, d)
            }
        }
        return BootStamp(x0 + minX, y0 + minY, width, height, distance, rise, tread)
    }

    private fun boot(px: Float, py: Float, side: Int): Float {
        val x = px - side * .07f * smooth(-.4f, .8f, py)
        val sole = lengthOf(x, (py - .45f) * .8f) - .39f
        val heel = lengthOf(x, py + .62f) - .31f
        val fromHeel = py + .6f
        val waist = lengthOf(x, fromHeel - fromHeel.coerceIn(0f, 1f)) - .25f
        return smoothMin(smoothMin(sole, heel, .14f), waist, .14f)
    }

    private fun smoothMin(a: Float, b: Float, k: Float): Float {
        val h = (.5f + .5f * (b - a) / k).coerceIn(0f, 1f)
        return b + (a - b) * h - k * h * (1f - h)
    }
}

internal class Dent(val stamp: BootStamp, var depth: Float, var age: Float) {
    private val wallsAndLips = FloatArray(EdgeSteps * 2)
    private var shapedAt = Float.NaN

    fun wallsAndLips(): FloatArray {
        if (age == shapedAt) return wallsAndLips
        shapedAt = age
        // Fresh snow rounds an old print: wider, shallower walls and a softer rim.
        val soft = softened()
        val wallFrom = -.2f - soft * .22f
        val wallRate = 1f / (.05f + soft * .2f - wallFrom)
        val rimAt = .14f + soft * .06f
        val rimRate = 1f / (.11f + soft * .08f)
        for (i in 0 until EdgeSteps) {
            val d = i * (1f / EdgesToOne) + EdgeFrom
            val off = (d - rimAt) * rimRate
            wallsAndLips[2 * i] = 1f - eased((d - wallFrom) * wallRate)
            wallsAndLips[2 * i + 1] = .17f * lip(off * off)
        }
        return wallsAndLips
    }

    fun softened() = (1f - exp(-age / 10f)).coerceIn(0f, 1f)
}

internal class LitArea {
    var left = 0
    var top = 0
    var right = 0
    var bottom = 0

    val empty
        get() = right <= left || bottom <= top

    val area
        get() = (right - left) * (bottom - top)

    fun add(l: Int, t: Int, r: Int, b: Int) {
        if (empty) {
            left = l
            top = t
            right = r
            bottom = b
        } else {
            left = min(left, l)
            top = min(top, t)
            right = max(right, r)
            bottom = max(bottom, b)
        }
    }

    fun holds(other: LitArea) =
        other.empty ||
            left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    fun clear() {
        right = left
    }
}

// A pixel's colour must not depend on the rectangle asked for, or patches would not meet. It holds
// scratch buffers, so each thread needs its own.
internal class SnowLighter(
    private val bake: SnowGroundBake,
    private val plain: IntArray? = bake.plain,
) {
    private val half = bake.town.halfBoot
    private val scale = bake.scale
    private val mapWidth = bake.width
    private val mapHeight = bake.height
    private val field = bake.field
    private val fieldWidth = bake.fieldWidth
    private val fieldHeight = bake.fieldHeight
    private val snowPaint = bake.snowPaint
    private val mapPaint = bake.mapPaint
    private val speckle = bake.speckle
    private val streaks = bake.streaks

    private val ambientRed = bake.colors.ambient[0]
    private val ambientGreen = bake.colors.ambient[1]
    private val ambientBlue = bake.colors.ambient[2]
    private val sunRed = bake.colors.sunlight[0]
    private val sunGreen = bake.colors.sunlight[1]
    private val sunBlue = bake.colors.sunlight[2]
    private val mapShade = bake.colors.mapGain / 255f

    private val perPixel = scale * half / 2f

    private val shadowX = IntArray(ShadowSteps)
    private val shadowY = IntArray(ShadowSteps)
    private val shadowAt = IntArray(ShadowSteps)
    private val shadowDrop = FloatArray(ShadowSteps) { (it + 1) * ShadowStep * SunDrop }

    private var heights = FloatArray(0)
    private var hollow = FloatArray(0)
    private var rim = FloatArray(0)
    private var pressed = BooleanArray(0)
    private var regionLeft = 0
    private var regionTop = 0
    private var regionWidth = 0
    private var regionHeight = 0

    private var columns = IntArray(0)
    private var columnX = FloatArray(0)
    private var fieldAt = IntArray(0)
    private var fieldShare = FloatArray(0)
    private var cellAt = IntArray(0)
    private var cellShare = FloatArray(0)
    private var eastAt = IntArray(0)
    private var eastShare = FloatArray(0)
    private var westAt = IntArray(0)
    private var westShare = FloatArray(0)
    private var fieldFrom = 0
    private var fieldCount = 0
    private var cellFrom = 0
    private var cellCount = 0

    private var tiltX = FloatArray(0)
    private var tiltY = FloatArray(0)
    private var sunRow = FloatArray(0)
    private var openRow = FloatArray(0)
    private var hereRow = FloatArray(0)
    private var southRow = FloatArray(0)
    private var northRow = FloatArray(0)
    private var wayX = FloatArray(0)
    private var wayY = FloatArray(0)

    private val lamps = ArrayList<SnowLamp>()
    private var rowLamps = arrayOfNulls<SnowLamp>(8)
    private var rowLeft = IntArray(8)
    private var rowRight = IntArray(8)
    private var rowCount = 0
    private val rgb = FloatArray(3)

    init {
        val flat = lengthOf(SunX, SunY)
        for (i in 0 until ShadowSteps) {
            val out = (i + 1) * ShadowStep * half * scale
            shadowX[i] = (SunX / flat * out).roundToInt()
            shadowY[i] = (SunY / flat * out).roundToInt()
        }
    }

    // Pixels off the map repeat its edge. Those that no print touches are left as they are
    // in [out], unless they lie in [fresh]. Returns how many were worked out.
    fun light(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        dents: List<Dent>,
        grid: SweepGrid?,
        out: IntArray,
        offset: Int,
        stride: Int,
        covered: Boolean = false,
        fresh: LitArea? = null,
    ): Int {
        if (right <= left || bottom <= top) return 0
        val relief =
            press(
                left.coerceIn(0, mapWidth - 1),
                top.coerceIn(0, mapHeight - 1),
                (right - 1).coerceIn(0, mapWidth - 1),
                (bottom - 1).coerceIn(0, mapHeight - 1),
                dents,
            )
        gatherLamps(left, top, right, bottom)
        val across = right - left
        aim(left, across, grid)
        val cover = if (covered) 1f else 0f
        var worked = 0
        for (ty in top until bottom) {
            val py = ty.coerceIn(0, mapHeight - 1)
            val my = (py + .5f) / scale
            readField(my)
            val live = if (grid == null) 0f else readGrid(grid, my)
            gatherRowLamps(py)
            val whole = fresh == null || (ty >= fresh.top && ty < fresh.bottom)
            worked +=
                row(
                    py,
                    my,
                    across,
                    live > 0f,
                    relief,
                    cover,
                    out,
                    offset + (ty - top) * stride,
                    freshFrom = if (!whole) across else if (fresh == null) 0 else fresh.left - left,
                    freshTo = if (!whole || fresh == null) across else fresh.right - left,
                )
        }
        return worked
    }

    private fun aim(left: Int, across: Int, grid: SweepGrid?) {
        if (columns.size < across) {
            columns = IntArray(across)
            columnX = FloatArray(across)
            fieldAt = IntArray(across)
            fieldShare = FloatArray(across)
            cellAt = IntArray(across)
            cellShare = FloatArray(across)
            eastAt = IntArray(across)
            eastShare = FloatArray(across)
            westAt = IntArray(across)
            westShare = FloatArray(across)
        }
        val step = BankReach / SnowCell
        for (i in 0 until across) {
            val px = (left + i).coerceIn(0, mapWidth - 1)
            val mx = (px + .5f) / scale
            columns[i] = px
            columnX[i] = mx
            val u = (mx - .5f).coerceIn(0f, fieldWidth - 1f)
            val x0 = u.toInt()
            if (i == 0) fieldFrom = x0
            fieldAt[i] = x0 - fieldFrom
            fieldShare[i] = u - x0
            if (grid == null) continue
            val gu = mx / SnowCell - .5f
            val last = grid.width - 1f
            val west = (gu - step).coerceIn(0f, last)
            if (i == 0) cellFrom = west.toInt()
            westAt[i] = west.toInt() - cellFrom
            westShare[i] = west - west.toInt()
            val here = gu.coerceIn(0f, last)
            cellAt[i] = here.toInt() - cellFrom
            cellShare[i] = here - here.toInt()
            val east = (gu + step).coerceIn(0f, last)
            eastAt[i] = east.toInt() - cellFrom
            eastShare[i] = east - east.toInt()
        }
        fieldCount = fieldAt[across - 1] + 2
        if (tiltX.size < fieldCount) {
            tiltX = FloatArray(fieldCount)
            tiltY = FloatArray(fieldCount)
            sunRow = FloatArray(fieldCount)
            openRow = FloatArray(fieldCount)
        }
        if (grid == null) return
        cellCount = eastAt[across - 1] + 2
        if (hereRow.size < cellCount) {
            hereRow = FloatArray(cellCount)
            southRow = FloatArray(cellCount)
            northRow = FloatArray(cellCount)
            wayX = FloatArray(cellCount)
            wayY = FloatArray(cellCount)
        }
    }

    private fun readField(my: Float) {
        val v = (my - .5f).coerceIn(0f, fieldHeight - 1f)
        val y0 = v.toInt()
        val y1 = min(y0 + 1, fieldHeight - 1)
        val fy = v - y0
        val field = field
        val upper = y0 * fieldWidth
        val lower = y1 * fieldWidth
        val from = fieldFrom
        val last = fieldWidth - 1
        val tiltX = tiltX
        val tiltY = tiltY
        val sunRow = sunRow
        val openRow = openRow
        for (k in 0 until fieldCount) {
            val column = if (from + k < last) from + k else last
            val a = field[upper + column]
            val c = field[lower + column]
            tiltX[k] = (a and 255) + ((c and 255) - (a and 255)) * fy
            tiltY[k] = (a ushr 8 and 255) + ((c ushr 8 and 255) - (a ushr 8 and 255)) * fy
            sunRow[k] = (a ushr 16 and 255) + ((c ushr 16 and 255) - (a ushr 16 and 255)) * fy
            openRow[k] = (a ushr 24) + ((c ushr 24) - (a ushr 24)) * fy
        }
    }

    private fun readGrid(grid: SweepGrid, my: Float): Float {
        val gv = my / SnowCell - .5f
        val step = BankReach / SnowCell
        val here = readRow(grid, grid.amount, gv, hereRow)
        val south = readRow(grid, grid.amount, gv + step, southRow)
        val north = readRow(grid, grid.amount, gv - step, northRow)
        if (here > BareFrom) {
            readRow(grid, grid.dirX, gv, wayX)
            readRow(grid, grid.dirY, gv, wayY)
        }
        return max(here, max(south, north))
    }

    private fun readRow(grid: SweepGrid, values: FloatArray, v: Float, into: FloatArray): Float {
        val y = v.coerceIn(0f, grid.height - 1f)
        val y0 = y.toInt()
        val y1 = min(y0 + 1, grid.height - 1)
        val fy = y - y0
        val upperRow = y0 * grid.width
        val lowerRow = y1 * grid.width
        val from = cellFrom
        val last = grid.width - 1
        var most = 0f
        for (k in 0 until cellCount) {
            val column = if (from + k < last) from + k else last
            val upper = values[upperRow + column]
            val value = upper + (values[lowerRow + column] - upper) * fy
            into[k] = value
            if (value > most) most = value
        }
        return most
    }

    private fun press(left: Int, top: Int, right: Int, bottom: Int, dents: List<Dent>): Boolean {
        val x0 = left - 1 + shadowX[ShadowSteps - 1]
        val y0 = top - 1 + shadowY[ShadowSteps - 1]
        val x1 = right + 2
        val y1 = bottom + 2
        var any = false
        for (i in dents.indices) {
            val dent = dents[i]
            val s = dent.stamp
            if (s.left >= x1 || s.top >= y1 || s.left + s.width <= x0 || s.top + s.height <= y0) {
                continue
            }
            if (!any) {
                clearScratch(x0, y0, x1 - x0, y1 - y0)
                any = true
            }
            stamp(dent)
        }
        return any
    }

    private fun clearScratch(x: Int, y: Int, width: Int, height: Int) {
        regionLeft = x
        regionTop = y
        regionWidth = width
        regionHeight = height
        for (i in 0 until ShadowSteps) shadowAt[i] = shadowY[i] * width + shadowX[i]
        val size = width * height
        if (heights.size < size) {
            heights = FloatArray(size)
            hollow = FloatArray(size)
            rim = FloatArray(size)
            pressed = BooleanArray(size)
        } else {
            heights.fill(0f, 0, size)
            hollow.fill(0f, 0, size)
            rim.fill(0f, 0, size)
            pressed.fill(false, 0, size)
        }
    }

    private fun stamp(dent: Dent) {
        val s = dent.stamp
        val distance = s.distance
        val rise = s.rise
        val tread = s.tread
        val stampWidth = s.width
        val wallsAndLips = dent.wallsAndLips()
        val edges = HollowsAndCrests
        val heights = heights
        val hollow = hollow
        val rim = rim
        val pressed = pressed
        val w = regionWidth
        val k = dent.depth * .56f
        val treadDepth = .17f * (1f - dent.softened())
        val hollowShare = min(1f, k * 1.7f)
        val rimShare = min(1f, k * 1.8f)
        val x0 = max(s.left, regionLeft)
        val x1 = min(s.left + stampWidth, regionLeft + w)
        val y0 = max(s.top, regionTop)
        val y1 = min(s.top + s.height, regionTop + regionHeight)
        for (y in y0 until y1) {
            var n = (y - s.top) * stampWidth + x0 - s.left
            var at = (y - regionTop) * w + x0 - regionLeft
            for (x in x0 until x1) {
                val d = distance[n]
                if (d < PrintReach) {
                    val u = (d - EdgeFrom) * EdgesToOne
                    val step = u.toInt()
                    val share = u - step
                    val e = 2 * step
                    val inside = wallsAndLips[e] + (wallsAndLips[e + 2] - wallsAndLips[e]) * share
                    val lip =
                        wallsAndLips[e + 1] + (wallsAndLips[e + 3] - wallsAndLips[e + 1]) * share
                    heights[at] += k * (lip - inside * (1f - treadDepth * tread[n]) * rise[n])
                    pressed[at] = true
                    if (d < CrestReach) {
                        val floor = (edges[e] + (edges[e + 2] - edges[e]) * share) * hollowShare
                        if (floor > hollow[at]) hollow[at] = floor
                        val crest =
                            (edges[e + 1] + (edges[e + 3] - edges[e + 1]) * share) * rimShare
                        if (crest > rim[at]) rim[at] = crest
                    }
                }
                n++
                at++
            }
        }
    }

    private fun gatherLamps(left: Int, top: Int, right: Int, bottom: Int) {
        lamps.clear()
        val all = bake.lamps
        for (i in all.indices) {
            val lamp = all[i]
            if (lamp.right * scale < left - 1 || lamp.left * scale > right + 1) continue
            if (lamp.bottom * scale < top - 1 || lamp.top * scale > bottom + 1) continue
            lamps += lamp
        }
        if (rowLamps.size < lamps.size) {
            rowLamps = arrayOfNulls(lamps.size)
            rowLeft = IntArray(lamps.size)
            rowRight = IntArray(lamps.size)
        }
    }

    private fun gatherRowLamps(py: Int) {
        rowCount = 0
        for (i in lamps.indices) {
            val lamp = lamps[i]
            if (py + 1 < lamp.top * scale || py > lamp.bottom * scale) continue
            rowLamps[rowCount] = lamp
            rowLeft[rowCount] = floor(lamp.left * scale).toInt() - 1
            rowRight[rowCount] = ceil(lamp.right * scale).toInt()
            rowCount++
        }
    }

    private fun row(
        py: Int,
        my: Float,
        across: Int,
        live: Boolean,
        relief: Boolean,
        cover: Float,
        out: IntArray,
        offset: Int,
        freshFrom: Int,
        freshTo: Int,
    ): Int {
        val plain = if (cover == 0f) plain else null
        val keep = 1f - .55f * cover
        val slopeScale = keep / 63f
        val sunKeep = 1f - .35f * cover
        val paintScale = (1f - .45f * cover) / 255f
        val paintLift = .45f * cover
        val rowStart = py * mapWidth
        val w = regionWidth
        val reliefStart = (py - regionTop) * w - regionLeft
        val heights = heights
        val hollow = hollow
        val rim = rim
        val pressed = pressed
        val shadowAt = shadowAt
        val shadowDrop = shadowDrop
        val columns = columns
        val columnX = columnX
        val fieldAt = fieldAt
        val fieldShare = fieldShare
        val cellAt = cellAt
        val cellShare = cellShare
        val eastAt = eastAt
        val eastShare = eastShare
        val westAt = westAt
        val westShare = westShare
        val tiltX = tiltX
        val tiltY = tiltY
        val sunRow = sunRow
        val openRow = openRow
        val hereRow = hereRow
        val southRow = southRow
        val northRow = northRow
        val wayX = wayX
        val wayY = wayY
        val snowPaint = snowPaint
        val mapPaint = mapPaint
        val mapShade = mapShade
        val speckle = speckle
        val streakValues = streaks.values
        val streaksAcross = streaks.across
        val streaksFrom = streaks.origin
        val perPixel = perPixel
        val ambientRed = ambientRed
        val ambientGreen = ambientGreen
        val ambientBlue = ambientBlue
        val sunRed = sunRed
        val sunGreen = sunGreen
        val sunBlue = sunBlue
        val tones = Tones
        val rgb = rgb
        val lampCount = rowCount
        var at = offset
        var worked = 0
        for (i in 0 until across) {
            val px = columns[i]
            val n = reliefStart + px
            if (i < freshFrom || i >= freshTo) {
                val touched =
                    relief &&
                        (pressed[n] ||
                            pressed[n - 1] ||
                            pressed[n + 1] ||
                            pressed[n - w] ||
                            pressed[n + w])
                if (!touched) {
                    at++
                    continue
                }
            }
            var swept = 0f
            var east = 0f
            var west = 0f
            var south = 0f
            var north = 0f
            if (live) {
                val c = cellAt[i]
                val f = cellShare[i]
                swept = between(hereRow, c, f)
                south = between(southRow, c, f)
                north = between(northRow, c, f)
                east = between(hereRow, eastAt[i], eastShare[i])
                west = between(hereRow, westAt[i], westShare[i])
            }
            val banked = east > 0f || west > 0f || south > 0f || north > 0f
            var riseX = 0f
            var riseY = 0f
            var dented = false
            if (relief) {
                riseX = heights[n + 1] - heights[n - 1]
                riseY = heights[n + w] - heights[n - w]
                dented = pressed[n]
            }
            val pixel = rowStart + px
            if (plain != null && swept == 0f && !banked && !dented && riseX == 0f && riseY == 0f) {
                out[at++] = plain[pixel]
                continue
            }
            worked++

            val mx = columnX[i]
            val f = fieldAt[i]
            val t = fieldShare[i]
            var slopeX = (between(tiltX, f, t) - 127.5f) * slopeScale
            var slopeY = (between(tiltY, f, t) - 127.5f) * slopeScale
            var sun = 1f + (between(sunRow, f, t) * (1f / 255f) - 1f) * sunKeep
            var open = 1f + (between(openRow, f, t) * (1f / 255f) - 1f) * keep

            val paint = snowPaint[pixel]
            var red = (paint shr 16 and 255) * paintScale + paintLift
            var green = (paint shr 8 and 255) * paintScale + paintLift
            var blue = (paint and 255) * paintScale + paintLift

            // The snow pushed aside stands in a soft bank. The prototype draws it only where this
            // pixel is swept too, which leaves a step that jumps as the snow settles back.
            if (banked) {
                slopeX += (bank(east) - bank(west)) * (1f / (2f * BankReach))
                slopeY += (bank(south) - bank(north)) * (1f / (2f * BankReach))
            }
            // Below this the bared map has not begun to show.
            var bare = 0f
            if (swept > BareFrom) {
                val c = cellAt[i]
                val share = cellShare[i]
                var dirX = between(wayX, c, share)
                var dirY = between(wayY, c, share)
                val length = lengthOf(dirX, dirY)
                if (length > .05f) {
                    val unit = 1f / length
                    dirX *= unit
                    dirY *= unit
                } else {
                    dirX = 1f
                    dirY = 0f
                }
                val sideways = -mx * dirY + my * dirX
                val along = mx * dirX + my * dirY
                val streak =
                    latticeAt(
                        streakValues,
                        streaksAcross,
                        streaksFrom,
                        sideways * 1.15f,
                        along * .05f,
                    ) - .5f
                bare = eased((swept - BareFrom) * 2f)
                slopeX += -dirY * streak * .34f * bare
                slopeY += dirX * streak * .34f * bare
                var seen = .86f + .2f * streak
                if (seen < 0f) seen = 0f else if (seen > 1f) seen = 1f
                val shown = bare * seen
                val map = mapPaint[pixel]
                red += ((map shr 16 and 255) * mapShade - red) * shown
                green += ((map shr 8 and 255) * mapShade - green) * shown
                blue += ((map and 255) * mapShade - blue) * shown
            }

            var rimGain = 1f
            slopeX += riseX * perPixel
            slopeY += riseY * perPixel
            if (dented) {
                var highest = -Float.MAX_VALUE
                for (step in 0 until ShadowSteps) {
                    val above = heights[n + shadowAt[step]] - shadowDrop[step]
                    if (above > highest) highest = above
                }
                sun *= 1f - eased((highest - heights[n] + .03f) * 10f)
                open *= 1f - .34f * hollow[n]
                rimGain = 1f + 1.1f * bare * rim[n]
            }

            val unit = 1f / sqrt(slopeX * slopeX + slopeY * slopeY + 1f)
            var direct = (-slopeX * SunX - slopeY * SunY + SunZ) * unit
            direct = if (direct > 0f) direct * sun else 0f
            val sky = open * (.88f + .14f * slopeY * unit)
            red *= (ambientRed * sky + sunRed * direct) * rimGain
            green *= (ambientGreen * sky + sunGreen * direct) * rimGain
            blue *= (ambientBlue * sky + sunBlue * direct) * rimGain

            val speck = speckle[pixel].toInt()
            if (speck < 0) {
                val spark = snowHash(floored(mx * 1.5f).toFloat(), floored(my * 1.5f).toFloat())
                val glint = sun * (.35f + .4f * fract(spark * 997f)) * (1f - .5f * swept)
                red += sunRed * glint
                green += sunGreen * glint
                blue += sunBlue * glint
            }
            val dither = ditherOf(speck)
            red = tone(red + dither, tones)
            green = tone(green + dither, tones)
            blue = tone(blue + dither, tones)
            if (lampCount > 0) {
                rgb[0] = red
                rgb[1] = green
                rgb[2] = blue
                for (l in 0 until lampCount) {
                    if (px < rowLeft[l] || px > rowRight[l]) continue
                    rowLamps[l]!!.shine(mx, my, scale, rgb)
                }
                red = rgb[0]
                green = rgb[1]
                blue = rgb[2]
            }
            out[at++] = (0xFF shl 24) or (byte(red) shl 16) or (byte(green) shl 8) or byte(blue)
        }
        return worked
    }
}
