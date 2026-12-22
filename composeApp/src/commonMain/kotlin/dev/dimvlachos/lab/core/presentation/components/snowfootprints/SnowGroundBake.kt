package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import dev.dimvlachos.lab.core.presentation.ui.SnowTownPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val MaxScale = 2f
private const val MaxMapPixels = 2_500_000f
private const val TwoPi = (2 * PI).toFloat()

internal class SnowLamp(house: House, private val colors: SnowFootprintsColors) {
    val x = house.x
    val y = house.y
    private val cos = cos(house.angle)
    private val sin = sin(house.angle)
    private val shiftX = house.w * (house.tone - .5f) * .5f
    private val shiftY = house.h / 2f + 1f
    val reach = hypot(18f + abs(shiftX), shiftY + 15.4f)

    // The map dp outside which this lamp changes nothing, at any scale of one or more.
    val left: Float
    val top: Float
    val right: Float
    val bottom: Float

    init {
        val xs = FloatArray(4)
        val ys = FloatArray(4)
        for (i in 0 until 4) {
            val lx = shiftX + if (i % 2 == 0) -19f else 19f
            val ly = shiftY + if (i < 2) -2f else 15.4f
            xs[i] = x + lx * cos - ly * sin
            ys[i] = y + lx * sin + ly * cos
        }
        left = xs.min()
        top = ys.min()
        right = xs.max()
        bottom = ys.max()
    }

    fun shine(mx: Float, my: Float, scale: Float, rgb: FloatArray) {
        val dx = mx - x
        val dy = my - y
        if (abs(dx) > reach || abs(dy) > reach) return
        val lx = dx * cos + dy * sin - shiftX
        val ly = (-dx * sin + dy * cos - shiftY) / .8f
        if (ly >= 0f && ly <= 18f && abs(lx) <= 18f) pool(sqrt(lx * lx + ly * ly) / 17f, rgb)
        val width = 1f / scale
        val height = width / .8f
        val row = share(ly, -.6f, 1.1f, height)
        if (row <= 0f) return
        val pane = row * max(share(lx, -4.5f, -1.1f, width), share(lx, 1.1f, 4.5f, width))
        if (pane <= 0f) return
        val glass = colors.window
        rgb[0] += (glass.red - rgb[0]) * pane
        rgb[1] += (glass.green - rgb[1]) * pane
        rgb[2] += (glass.blue - rgb[2]) * pane
    }

    private fun pool(t: Float, rgb: FloatArray) {
        if (t >= 1f) return
        val strength = colors.lampStrength
        val inner = t < .35f
        val f = if (inner) t / .35f else (t - .35f) / .65f
        val from = if (inner) SnowTownPaint.LampCore else SnowTownPaint.LampMid
        val to = if (inner) SnowTownPaint.LampMid else SnowTownPaint.LampEdge
        val near = if (inner) strength else strength * .42f
        val far = if (inner) strength * .42f else 0f
        val alpha = near + (far - near) * f
        rgb[0] += (from.red + (to.red - from.red) * f - rgb[0]) * alpha
        rgb[1] += (from.green + (to.green - from.green) * f - rgb[1]) * alpha
        rgb[2] += (from.blue + (to.blue - from.blue) * f - rgb[2]) * alpha
    }

    private fun share(at: Float, from: Float, to: Float, size: Float) =
        ((min(at + size / 2f, to) - max(at - size / 2f, from)) / size).coerceIn(0f, 1f)
}

// Nothing in it changes once made, so it can be built off the main thread.
internal class SnowGroundBake(
    val town: SnowTown,
    val colors: SnowFootprintsColors,
    // Map pixels to a dp.
    val scale: Float,
    val width: Int,
    val height: Int,
    // One entry a dp, a byte each from the lowest: the two slopes, the sun reaching it, how open.
    val field: IntArray,
    val snowPaint: IntArray,
    val mapPaint: IntArray,
) {
    val fieldWidth = town.mapWidth
    val fieldHeight = town.mapHeight
    val lamps = town.houses.filter { it.lit }.map { SnowLamp(it, colors) }

    val speckle = speckleOf(width, height, scale)

    val streaks: NoiseLattice

    init {
        // A stroke may run any way, so the streaks reach the map's diagonal each way from nothing.
        val reach = hypot(width / scale, height / scale)
        streaks = NoiseLattice(reach * 1.15f, reach * .05f)
    }

    val plain: IntArray = wholeMap(covered = false)

    val clear: ImageBitmap = imageBitmapOf(plain, width, height)

    val printStamps: List<BootStamp>

    init {
        val maker = BootMaker(town.halfBoot, scale)
        printStamps =
            List(town.printCount(town.trail.length)) {
                val spot = town.printAt(it)
                maker.stamp(spot.x, spot.y, spot.dx, spot.dy, spot.side)
            }
    }

    fun covered(): ImageBitmap = imageBitmapOf(wholeMap(covered = true), width, height)

    fun sunAt(x: Float, y: Float): Float {
        val column = x.toInt().coerceIn(0, fieldWidth - 1)
        val row = y.toInt().coerceIn(0, fieldHeight - 1)
        return (field[row * fieldWidth + column] ushr 16 and 255) / 255f
    }

    private fun wholeMap(covered: Boolean): IntArray {
        val pixels = IntArray(width * height)
        SnowLighter(this, plain = null)
            .light(0, 0, width, height, emptyList(), null, pixels, 0, width, covered)
        return pixels
    }
}

// check is run between the stages, to give up a bake that is no longer wanted.
internal fun bakeSnowGround(
    town: SnowTown,
    colors: SnowFootprintsColors,
    check: () -> Unit = {},
): SnowGroundBake {
    // A tablet's map is painted coarser, so that it stays within the memory a phone's takes.
    val scale = min(MaxScale, sqrt(MaxMapPixels / (town.mapWidth.toFloat() * town.mapHeight)))
    val width = floor(town.mapWidth * scale).toInt()
    val height = floor(town.mapHeight * scale).toInt()
    val field = bakeField(town)
    check()
    val snowPaint = paintSnow(town, scale, width, height)
    check()
    val mapPaint = paintMap(town, colors, scale, width, height)
    check()
    return SnowGroundBake(
        town = town,
        colors = colors,
        scale = scale,
        width = width,
        height = height,
        field = field,
        snowPaint = snowPaint,
        mapPaint = mapPaint,
    )
}

private class ValueNoise(width: Int, height: Int, private val cell: Int, seed: Int) {
    private val across = ceil(width / cell.toFloat()).toInt() + 3
    private val values: FloatArray

    init {
        val down = ceil(height / cell.toFloat()).toInt() + 3
        val random = ParkMiller(seed)
        values = FloatArray(across * down) { (random() * 2 - 1).toFloat() }
    }

    fun at(x: Int, y: Int): Float {
        val ix = x / cell
        val iy = y / cell
        val fx = ease(x / cell.toFloat() - ix)
        val fy = ease(y / cell.toFloat() - iy)
        val i = iy * across + ix
        val a = values[i]
        val c = values[i + across]
        val top = a + (values[i + 1] - a) * fx
        val bottom = c + (values[i + across + 1] - c) * fx
        return top * (1f - fy) + bottom * fy
    }

    private fun ease(t: Float) = t * t * (3f - 2f * t)
}

private fun blur(a: FloatArray, w: Int, h: Int, r: Int) {
    val t = FloatArray(a.size)
    val n = 2 * r + 1
    repeat(2) {
        for (y in 0 until h) {
            val o = y * w
            var sum = 0f
            for (k in -r..r) sum += a[o + k.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                t[o + x] = sum / n
                sum += a[o + min(w - 1, x + r + 1)] - a[o + max(0, x - r)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (k in -r..r) sum += t[k.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                a[y * w + x] = sum / n
                sum += t[min(h - 1, y + r + 1) * w + x] - t[max(0, y - r) * w + x]
            }
        }
    }
}

private inline fun eachAround(
    cx: Float,
    cy: Float,
    r: Float,
    w: Int,
    h: Int,
    each: (x: Int, y: Int, i: Int) -> Unit,
) {
    var y = max(0, (cy - r).toInt())
    while (y < min(h.toFloat(), cy + r + 1f)) {
        var x = max(0, (cx - r).toInt())
        while (x < min(w.toFloat(), cx + r + 1f)) {
            each(x, y, y * w + x)
            x++
        }
        y++
    }
}

private fun heightsOf(town: SnowTown): FloatArray {
    val w = town.mapWidth
    val h = town.mapHeight
    val heights = FloatArray(w * h)
    val broad = ValueNoise(w, h, 46, 5)
    val fine = ValueNoise(w, h, 15, 6)
    val lengths = town.streets.map { hypot(it.b.x - it.a.x, it.b.y - it.a.y) }
    for (y in 0 until h) {
        for (x in 0 until w) {
            var v = broad.at(x, y) * 2.6f + fine.at(x, y) * .62f
            var d = Float.MAX_VALUE
            for (i in town.streets.indices) {
                val s = town.streets[i]
                val off =
                    abs((x - s.a.x) * (s.b.y - s.a.y) - (y - s.a.y) * (s.b.x - s.a.x)) / lengths[i]
                d = min(d, off)
            }
            if (d < 32f) {
                val street = smooth(21f, 10f, d)
                val bank = (d - 22f) / 5f
                v = v * (1f - street * .75f) - 3.3f * street + .95f * exp(-bank * bank)
            }
            heights[y * w + x] = v
        }
    }
    blur(heights, w, h, 1)
    for (q in town.houses) {
        val c = cos(q.angle)
        val s = sin(q.angle)
        eachAround(q.x, q.y, q.w * .5f + 9f, w, h) { x, y, i ->
            val along = (x - q.x) * c + (y - q.y) * s
            val across = -(x - q.x) * s + (y - q.y) * c
            val ex = q.w / 2f - abs(along)
            val ey = q.h / 2f - abs(across)
            val e = min(ex, ey)
            if (e > -.5f) {
                val pillow = smooth(-.5f, 3.4f, e)
                heights[i] = heights[i] * .3f + 6.5f + pillow * 2.6f + min(ey, q.h / 2f) * .62f
            } else if (e > -8f) {
                heights[i] += 1.3f * smooth(-8f, 0f, e)
            }
            if (q.chimney && abs(along - q.w * .24f) < 2.6f && abs(across + q.h * .16f) < 2.6f) {
                heights[i] = 20f
            }
        }
    }
    for (q in town.trees) {
        eachAround(q.x, q.y, q.r + 1f, w, h) { x, y, i ->
            val dx = x - q.x
            val dy = y - q.y
            val d = hypot(dx, dy)
            val edge = q.r * (.86f + .14f * cos(atan2(dy, dx) * 7f + q.x))
            if (d < edge) {
                val k = d / edge
                val tier = .5f + .5f * cos(k * 15.5f)
                heights[i] =
                    max(
                        heights[i],
                        heights[i] * .3f +
                            (1f - k) * q.r * 1.75f +
                            tier * 1.25f * (1f - k * .4f) +
                            1.2f,
                    )
            }
        }
    }
    eachAround(town.green.x, town.green.y, 17f, w, h) { x, y, i ->
        val dx = x - town.green.x
        val dy = y - town.green.y
        val eighth = (PI / 4).toFloat()
        val turn = ((atan2(dy, dx) / eighth % 1f + 1.5f) % 1f - .5f) * eighth
        val k = hypot(dx, dy) * cos(turn) / 14f
        if (k < 1f) heights[i] = 7f + (1f - k) * 11f + smooth(1f, .8f, k) * 1.6f
    }
    val softened = heights.copyOf()
    blur(softened, w, h, 1)
    for (i in heights.indices) heights[i] = heights[i] * .45f + softened[i] * .55f
    return heights
}

private fun shadowsOf(heights: FloatArray, w: Int, h: Int): FloatArray {
    val shade = FloatArray(w * h)
    val horizon = FloatArray(w * h)
    val k = .48f / .75f
    val drop = hypot(1f, k) * .511f
    for (x in 0 until w) {
        for (y in 0 until h) {
            val i = y * w + x
            val from = y - k
            val y0 = floor(from).toInt()
            if (x == 0 || y0 < 0) {
                horizon[i] = heights[i]
                continue
            }
            val f = from - y0
            val p = y0 * w + x - 1
            val q = min(h - 1, y0 + 1) * w + x - 1
            val c = max(horizon[p], heights[p]) * (1f - f) + max(horizon[q], heights[q]) * f - drop
            horizon[i] = c
            shade[i] = smooth(-.5f, 1.6f, c - heights[i])
        }
    }
    blur(shade, w, h, 1)
    return shade
}

private fun bakeField(town: SnowTown): IntArray {
    val w = town.mapWidth
    val h = town.mapHeight
    val heights = heightsOf(town)
    val shade = shadowsOf(heights, w, h)
    val around = heights.copyOf()
    blur(around, w, h, 6)
    val grain = ValueNoise(w, h, 4, 7)
    val random = ParkMiller(77)
    fun slope(rise: Float) =
        (127.5f + rise * 63f + (random() - .5).toFloat() * 1.6f).coerceIn(0f, 255f).toInt()
    val field = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val i = y * w + x
            val g = grain.at(x, y) * .035f
            val red =
                slope((heights[if (x < w - 1) i + 1 else i] - heights[max(y * w, i - 1)]) * .5f + g)
            val green =
                slope(
                    (heights[if (y < h - 1) i + w else i] - heights[if (y > 0) i - w else i]) *
                        .5f - g,
                )
            val blue = (255f * (1f - shade[i])).toInt()
            val hemmed = max(0f, around[i] - heights[i])
            val alpha = (255f * (1f - hemmed * .055f).coerceIn(.55f, 1f)).toInt()
            field[i] = red or (green shl 8) or (blue shl 16) or (alpha shl 24)
        }
    }
    return field
}

private fun painted(scale: Float, width: Int, height: Int, paint: Canvas2D.() -> Unit): IntArray {
    val canvas = Canvas2D.create(width, height)
    canvas.scale(scale, scale)
    canvas.paint()
    return IntArray(width * height).also { canvas.bitmap.readPixels(it) }
}

private fun Canvas2D.block(house: House, grow: Float) {
    save()
    translate(house.x, house.y)
    rotate(house.angle)
    fillRect(-house.w / 2f - grow, -house.h / 2f - grow, house.w + 2 * grow, house.h + 2 * grow)
    restore()
}

private fun paintSnow(town: SnowTown, scale: Float, width: Int, height: Int) =
    painted(scale, width, height) {
        fillStyle = SnowTownPaint.Snow
        fillRect(0f, 0f, town.mapWidth.toFloat(), town.mapHeight.toFloat())
        for (q in town.houses) {
            fillStyle = SnowTownPaint.Roofs[(q.tone * 3f).toInt().coerceIn(0, 2)]
            block(q, .6f)
            fillStyle = SnowTownPaint.RoofSnow
            block(q, -1.1f)
            if (q.chimney) {
                save()
                translate(q.x, q.y)
                rotate(q.angle)
                fillStyle = SnowTownPaint.Chimney
                fillRect(q.w * .24f - 3f, -q.h * .16f - 3f, 6f, 6f)
                fillStyle = SnowTownPaint.Snow
                fillRect(q.w * .24f - 1.6f, -q.h * .16f - 1.6f, 3.2f, 3.2f)
                restore()
            }
        }
        val random = ParkMiller(12)
        lineWidth = 1.1f
        for (q in town.trees) {
            var needle = 0
            while (needle < q.r * 5f) {
                val a = (random() * 6.3).toFloat()
                val d = q.r * (.36 + .62 * sqrt(random())).toFloat()
                val x = q.x + cos(a) * d
                val y = q.y + sin(a) * d
                strokeStyle =
                    if (random() < .5) SnowTownPaint.NeedleDeep else SnowTownPaint.NeedlePale
                beginPath()
                moveTo(x, y)
                lineTo(x + cos(a) * 2.6f, y + sin(a) * 2.6f)
                stroke()
                needle++
            }
        }
    }

private fun paintMap(
    town: SnowTown,
    colors: SnowFootprintsColors,
    scale: Float,
    width: Int,
    height: Int,
) =
    painted(scale, width, height) {
        fillStyle = SnowTownPaint.Grass
        fillRect(0f, 0f, town.mapWidth.toFloat(), town.mapHeight.toFloat())
        fun streets() {
            for (s in town.streets) {
                beginPath()
                moveTo(s.a.x, s.a.y)
                lineTo(s.b.x, s.b.y)
                stroke()
            }
        }
        lineCap = "butt"
        for ((width, color) in listOf(41f to colors.kerb, 35f to colors.asphalt)) {
            strokeStyle = color
            lineWidth = width
            streets()
        }
        save()
        setLineDash(floatArrayOf(8f, 8f))
        strokeStyle = colors.lane
        lineWidth = colors.laneWidth
        streets()
        restore()
        fillStyle = SnowTownPaint.MapHouse
        for (q in town.houses) block(q, .4f)
        fillStyle = SnowTownPaint.MapTree
        for (q in town.trees) {
            beginPath()
            arc(q.x, q.y, q.r, 0f, TwoPi)
            fill()
        }
    }
