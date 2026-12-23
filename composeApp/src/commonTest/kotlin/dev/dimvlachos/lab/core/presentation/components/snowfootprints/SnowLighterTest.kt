package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import dev.dimvlachos.lab.core.presentation.ui.SnowTownPaint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

private class Scene(val dents: List<Dent>, val grid: SweepGrid)

class SnowLighterTest {
    private companion object {
        val phone by lazy { snowTown(427f, 844f, testNames) }
        val tablet by lazy { snowTown(800f, 1200f, testNames) }
        val day by lazy { bake(phone, SnowFootprintsColors.Light) }
        val night by lazy { bake(phone, SnowFootprintsColors.Dark) }

        fun bake(town: SnowTown, colors: SnowFootprintsColors): SnowGroundBake {
            registerComposeGraphics()
            return bakeSnowGround(town, colors)
        }
    }

    // Prints of every age on and off swept snow, strokes of every strength and direction, and
    // swept snow under each lamp.
    private fun scene(bake: SnowGroundBake, width: Float, height: Float): Scene {
        val state = SnowFootprintsState(testNames, random = Random(7))
        state.layout(width, height)
        val random = Random(11)
        val dents =
            state.prints.map {
                Dent(
                    bake.stamp(it.x, it.y, it.dx, it.dy, it.side),
                    state.pressedDepthOf(it),
                    it.age,
                )
            } +
                bake.town.trees.take(12).map {
                    Dent(bake.stamp(it.x + it.r, it.y + it.r, .6f, -.8f, 1), 1f, 0f)
                } +
                List(40) {
                    Dent(
                        bake.stamp(
                            random.nextFloat() * bake.town.mapWidth,
                            random.nextFloat() * bake.town.mapHeight,
                            .28f,
                            .96f,
                            -1,
                        ),
                        random.nextFloat(),
                        random.nextFloat() * 30f,
                    )
                }
        state.sweepTrail()
        repeat(360) { state.advance(1f / 90f) }
        val grid = state.grid!!
        fun blob(x: Float, y: Float, radius: Float, most: Float, angle: Float, length: Float) {
            for (cy in 0 until grid.height) {
                for (cx in 0 until grid.width) {
                    val d = hypot(cx * 3f - x, cy * 3f - y)
                    if (d >= radius) continue
                    val cell = cy * grid.width + cx
                    grid.amount[cell] =
                        max(grid.amount[cell], most * (1f - smooth(radius * .42f, radius, d)))
                    grid.dirX[cell] = cos(angle) * length
                    grid.dirY[cell] = sin(angle) * length
                }
            }
        }
        for ((i, lamp) in bake.lamps.withIndex()) {
            blob(lamp.x, lamp.y + 8f, 14f + i % 4 * 5f, .3f + i % 5 * .18f, i * 1.3f, 1f)
        }
        repeat(30) { i ->
            blob(
                random.nextFloat() * bake.town.mapWidth,
                random.nextFloat() * bake.town.mapHeight,
                10f + random.nextFloat() * 30f,
                random.nextFloat(),
                random.nextFloat() * 6.3f,
                if (i % 6 == 0) 0f else .2f + random.nextFloat(),
            )
        }
        // Out to the map's own edges.
        blob(0f, 0f, 40f, 1f, .5f, 1f)
        blob(bake.town.mapWidth.toFloat(), bake.town.mapHeight.toFloat(), 40f, .7f, 2.5f, 1f)
        return Scene(dents, grid)
    }

    private fun assertAlike(expected: IntArray, actual: IntArray, what: String) {
        var worst = 0
        var at = 0
        for (i in expected.indices) {
            for (shift in listOf(0, 8, 16, 24)) {
                val off = abs((expected[i] shr shift and 255) - (actual[i] shr shift and 255))
                if (off > worst) {
                    worst = off
                    at = i
                }
            }
        }
        assertTrue(worst <= 1, "$what: $worst/255 at pixel $at")
    }

    private fun SnowGroundBake.assertLitAsBefore(
        scene: Scene?,
        left: Int = 0,
        top: Int = 0,
        right: Int = width,
        bottom: Int = height,
        covered: Boolean = false,
    ) {
        val across = right - left
        val expected = IntArray(across * (bottom - top))
        val actual = IntArray(expected.size)
        val dents = scene?.dents.orEmpty()
        ReferenceLighter(this)
            .light(left, top, right, bottom, dents, scene?.grid, expected, covered)
        SnowLighter(this)
            .light(left, top, right, bottom, dents, scene?.grid, actual, 0, across, covered)
        assertAlike(expected, actual, "$left $top $right $bottom")
    }

    private fun SnowGroundBake.assertWholeMapAsBefore() {
        val expected = IntArray(width * height)
        ReferenceLighter(this).light(0, 0, width, height, emptyList(), null, expected, false)
        val actual = IntArray(expected.size)
        clear.readPixels(actual)
        assertAlike(expected, actual, "clear")
        ReferenceLighter(this).light(0, 0, width, height, emptyList(), null, expected, true)
        covered().readPixels(actual)
        assertAlike(expected, actual, "covered")
    }

    @Test
    fun theUntouchedAndTheCoveredDayGroundLookAsBefore() {
        day.assertWholeMapAsBefore()
    }

    @Test
    fun theUntouchedAndTheCoveredNightGroundLookAsBefore() {
        night.assertWholeMapAsBefore()
    }

    @Test
    fun printsSweepsTheBaredRoadAndLampsLookAsBeforeByDay() {
        val scene = scene(day, 427f, 844f)

        day.assertLitAsBefore(scene)
    }

    @Test
    fun printsSweepsTheBaredRoadAndLampsLookAsBeforeByNight() {
        val scene = scene(night, 427f, 844f)

        night.assertLitAsBefore(scene)
    }

    @Test
    fun printsAloneOnUntouchedSnowLookAsBefore() {
        val dents = scene(day, 427f, 844f).dents
        val empty = SweepGrid((phone.mapWidth + 2) / 3 + 1, (phone.mapHeight + 2) / 3 + 1)

        day.assertLitAsBefore(Scene(dents, empty))
    }

    @Test
    fun sweptSnowKeepsItsBankAndItsStreaks() {
        val grid = SweepGrid((phone.mapWidth + 2) / 3 + 1, (phone.mapHeight + 2) / 3 + 1)
        val band = 60 until 70
        fun lit(dirX: Float, dirY: Float): IntArray {
            for (cell in band.first * grid.width until (band.last + 1) * grid.width) {
                grid.amount[cell] = 1f
                grid.dirX[cell] = dirX
                grid.dirY[cell] = dirY
            }
            val out = IntArray(day.width * day.height)
            SnowLighter(day)
                .light(0, 0, day.width, day.height, emptyList(), grid, out, 0, day.width)
            return out
        }
        fun rowOf(cell: Float) = ((cell + .5f) * 3f * day.scale).toInt()
        fun IntArray.apartFrom(other: IntArray, row: Int): Double =
            (row * day.width until (row + 1) * day.width)
                .map { abs((this[it] shr 8 and 255) - (other[it] shr 8 and 255)) }
                .average()
        val plain = IntArray(day.width * day.height)
        day.clear.readPixels(plain)

        val sideways = lit(1f, 0f)
        val down = lit(0f, 1f)

        // Too little is swept here for the map to show, so only the bank can change it.
        val bank = sideways.apartFrom(plain, rowOf(band.first - .75f))
        assertTrue(bank > 4.0, "bank $bank")
        val streaks = sideways.apartFrom(down, rowOf(band.first + 5f))
        assertTrue(streaks > 4.0, "streaks $streaks")
    }

    @Test
    fun aMapPaintedCoarserLooksAsBefore() {
        val bake = bake(tablet, SnowFootprintsColors.Light)
        assertTrue(bake.scale < 1.9f, "${bake.scale}")

        bake.assertLitAsBefore(scene(bake, 800f, 1200f))
    }

    @Test
    fun smallRectanglesAndTheGuttersPastTheEdgesLookAsBefore() {
        val scene = scene(night, 427f, 844f)
        val random = Random(3)

        night.assertLitAsBefore(scene, -1, -1, 65, 65)
        night.assertLitAsBefore(
            scene,
            night.width - 40,
            night.height - 40,
            night.width + 26,
            night.height + 26,
        )
        repeat(300) {
            val left = random.nextInt(night.width - 70)
            val top = random.nextInt(night.height - 70)
            night.assertLitAsBefore(
                scene,
                left,
                top,
                left + 1 + random.nextInt(66),
                top + 1 + random.nextInt(8),
            )
        }
    }
}

// The lighting as it was first written, kept plain: the measure the faster one is held to.
private class ReferenceLighter(private val bake: SnowGroundBake) {
    private val half = bake.town.halfBoot
    private val scale = bake.scale
    private val colors = bake.colors

    private val sunX = -.75f
    private val sunY = -.48f
    private val sunZ = .455f
    private val shadowX = IntArray(8)
    private val shadowY = IntArray(8)

    private var heights = FloatArray(0)
    private var hollow = FloatArray(0)
    private var rim = FloatArray(0)
    private var pressed = BooleanArray(0)
    private var regionLeft = 0
    private var regionTop = 0
    private var regionWidth = 0
    private var regionHeight = 0

    private class Lamp(val house: House) {
        val cos = cos(house.angle)
        val sin = sin(house.angle)
        val shiftX = house.w * (house.tone - .5f) * .5f
        val shiftY = house.h / 2f + 1f
        val reach = hypot(18f + abs(shiftX), shiftY + 15.4f)
    }

    private val lamps = bake.town.houses.filter { it.lit }.map { Lamp(it) }
    private val rgb = FloatArray(3)

    init {
        val flat = hypot(sunX, sunY)
        for (i in 0 until 8) {
            val out = (i + 1) * .15f * half * scale
            shadowX[i] = (sunX / flat * out).roundToInt()
            shadowY[i] = (sunY / flat * out).roundToInt()
        }
    }

    fun light(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        dents: List<Dent>,
        grid: SweepGrid?,
        out: IntArray,
        covered: Boolean,
    ) {
        regionLeft = left.coerceIn(0, bake.width - 1) - 1 + shadowX[7]
        regionTop = top.coerceIn(0, bake.height - 1) - 1 + shadowY[7]
        regionWidth = (right - 1).coerceIn(0, bake.width - 1) + 2 - regionLeft
        regionHeight = (bottom - 1).coerceIn(0, bake.height - 1) + 2 - regionTop
        heights = FloatArray(regionWidth * regionHeight)
        hollow = FloatArray(heights.size)
        rim = FloatArray(heights.size)
        pressed = BooleanArray(heights.size)
        for (dent in dents) stamp(dent)
        var at = 0
        for (ty in top until bottom) {
            for (tx in left until right) {
                out[at++] =
                    shade(
                        tx.coerceIn(0, bake.width - 1),
                        ty.coerceIn(0, bake.height - 1),
                        grid,
                        if (covered) 1f else 0f,
                    )
            }
        }
    }

    private fun stamp(dent: Dent) {
        val s = dent.stamp
        val k = dent.depth * .56f
        val soft = (1f - exp(-dent.age / 10f)).coerceIn(0f, 1f)
        val wallFrom = -.2f - soft * .22f
        val wallTo = .05f + soft * .2f
        val rimAt = .14f + soft * .06f
        val rimWidth = .11f + soft * .08f
        val treadDepth = .17f * (1f - soft)
        for (y in max(s.top, regionTop) until min(s.top + s.height, regionTop + regionHeight)) {
            for (x in
                max(s.left, regionLeft) until min(s.left + s.width, regionLeft + regionWidth)) {
                val n = (y - s.top) * s.width + x - s.left
                val d = s.distance[n]
                if (d >= .7f) continue
                val inside = 1f - smooth(wallFrom, wallTo, d)
                val off = (d - rimAt) / rimWidth
                val at = (y - regionTop) * regionWidth + x - regionLeft
                heights[at] +=
                    k *
                        (-inside * (1f - treadDepth * s.tread[n]) * s.rise[n] +
                            .17f * exp(-off * off))
                pressed[at] = true
                hollow[at] = max(hollow[at], smooth(0f, -.2f, d) * min(1f, k * 1.7f))
                rim[at] =
                    max(
                        rim[at],
                        smooth(-.06f, .03f, d) * (1f - smooth(.12f, .34f, d)) * min(1f, k * 1.8f),
                    )
            }
        }
    }

    private fun shade(px: Int, py: Int, grid: SweepGrid?, cover: Float): Int {
        val mx = (px + .5f) / scale
        val my = (py + .5f) / scale

        val u = (mx - .5f).coerceIn(0f, bake.fieldWidth - 1f)
        val v = (my - .5f).coerceIn(0f, bake.fieldHeight - 1f)
        val x0 = u.toInt()
        val y0 = v.toInt()
        val x1 = min(x0 + 1, bake.fieldWidth - 1)
        val y1 = min(y0 + 1, bake.fieldHeight - 1)
        val fx = u - x0
        val fy = v - y0
        val a = bake.field[y0 * bake.fieldWidth + x0]
        val b = bake.field[y0 * bake.fieldWidth + x1]
        val c = bake.field[y1 * bake.fieldWidth + x0]
        val d = bake.field[y1 * bake.fieldWidth + x1]
        val keep = 1f - .55f * cover
        var slopeX = (channel(a, b, c, d, 0, fx, fy) - 127.5f) / 63f * keep
        var slopeY = (channel(a, b, c, d, 8, fx, fy) - 127.5f) / 63f * keep
        var sun = 1f + (channel(a, b, c, d, 16, fx, fy) / 255f - 1f) * (1f - .35f * cover)
        var open = 1f + (channel(a, b, c, d, 24, fx, fy) / 255f - 1f) * keep

        val paint = bake.snowPaint[py * bake.width + px]
        var red = (paint shr 16 and 255) / 255f
        var green = (paint shr 8 and 255) / 255f
        var blue = (paint and 255) / 255f
        red += (1f - red) * .45f * cover
        green += (1f - green) * .45f * cover
        blue += (1f - blue) * .45f * cover

        var swept = 0f
        if (grid != null) {
            val gu = mx / 3 - .5f
            val gv = my / 3 - .5f
            swept = sample(grid, grid.amount, gu, gv)
            val step = 2.4f / 3
            val east = sample(grid, grid.amount, gu + step, gv)
            val west = sample(grid, grid.amount, gu - step, gv)
            val south = sample(grid, grid.amount, gu, gv + step)
            val north = sample(grid, grid.amount, gu, gv - step)
            if (east > 0f || west > 0f || south > 0f || north > 0f) {
                slopeX += (bank(east) - bank(west)) / 4.8f
                slopeY += (bank(south) - bank(north)) / 4.8f
            }
            if (swept > .45f) {
                var dirX = sample(grid, grid.dirX, gu, gv)
                var dirY = sample(grid, grid.dirY, gu, gv)
                val length = sqrt(dirX * dirX + dirY * dirY)
                if (length > .05f) {
                    dirX /= length
                    dirY /= length
                } else {
                    dirX = 1f
                    dirY = 0f
                }
                val across = -mx * dirY + my * dirX
                val along = mx * dirX + my * dirY
                val streak = noise(across * 1.15f, along * .05f) - .5f
                val bare = smooth(.45f, .95f, swept)
                slopeX += -dirY * streak * .34f * bare
                slopeY += dirX * streak * .34f * bare
                val shown = bare * (.86f + .2f * streak).coerceIn(0f, 1f)
                val map = bake.mapPaint[py * bake.width + px]
                val gain = colors.mapGain
                red += ((map shr 16 and 255) / 255f * gain - red) * shown
                green += ((map shr 8 and 255) / 255f * gain - green) * shown
                blue += ((map and 255) / 255f * gain - blue) * shown
            }
        }

        var rimGain = 1f
        val w = regionWidth
        val at = (py - regionTop) * w + px - regionLeft
        val perPixel = scale * half / 2f
        slopeX += (heights[at + 1] - heights[at - 1]) * perPixel
        slopeY += (heights[at + w] - heights[at - w]) * perPixel
        if (pressed[at]) {
            val here = heights[at]
            var cast = 1f
            for (i in 0 until 8) {
                val above =
                    heights[at + shadowY[i] * w + shadowX[i]] - here - (i + 1) * .15f * .511f
                cast = min(cast, 1f - smooth(-.03f, .07f, above))
            }
            sun *= cast
            open *= 1f - .34f * hollow[at]
            rimGain = 1f + 1.1f * smooth(.45f, .95f, swept) * rim[at]
        }

        val unit = 1f / sqrt(slopeX * slopeX + slopeY * slopeY + 1f)
        val direct = max(0f, (-slopeX * sunX - slopeY * sunY + sunZ) * unit) * sun
        val sky = open * (.88f + .14f * slopeY * unit)
        red *= (colors.ambient[0] * sky + colors.sunlight[0] * direct) * rimGain
        green *= (colors.ambient[1] * sky + colors.sunlight[1] * direct) * rimGain
        blue *= (colors.ambient[2] * sky + colors.sunlight[2] * direct) * rimGain

        val spark = hash(floor(mx * 1.5f), floor(my * 1.5f))
        if (spark >= .9965f) {
            val glint = sun * (.35f + .4f * fract(spark * 997f)) * (1f - .5f * swept)
            red += colors.sunlight[0] * glint
            green += colors.sunlight[1] * glint
            blue += colors.sunlight[2] * glint
        }
        val dither = (hash(mx * 2.7f + 3f, my * 2.7f + 3f) - .5f) * .012f
        rgb[0] = tone(red + dither)
        rgb[1] = tone(green + dither)
        rgb[2] = tone(blue + dither)
        for (lamp in lamps) shine(lamp, mx, my)
        return (0xFF shl 24) or (byte(rgb[0]) shl 16) or (byte(rgb[1]) shl 8) or byte(rgb[2])
    }

    private fun shine(lamp: Lamp, mx: Float, my: Float) {
        val dx = mx - lamp.house.x
        val dy = my - lamp.house.y
        if (abs(dx) > lamp.reach || abs(dy) > lamp.reach) return
        val lx = dx * lamp.cos + dy * lamp.sin - lamp.shiftX
        val ly = (-dx * lamp.sin + dy * lamp.cos - lamp.shiftY) / .8f
        if (ly >= 0f && ly <= 18f && abs(lx) <= 18f) pool(hypot(lx, ly) / 17f)
        val width = 1f / scale
        val height = width / .8f
        val row = share(ly, -.6f, 1.1f, height)
        if (row <= 0f) return
        val pane = row * max(share(lx, -4.5f, -1.1f, width), share(lx, 1.1f, 4.5f, width))
        if (pane <= 0f) return
        rgb[0] += (colors.window.red - rgb[0]) * pane
        rgb[1] += (colors.window.green - rgb[1]) * pane
        rgb[2] += (colors.window.blue - rgb[2]) * pane
    }

    private fun pool(t: Float) {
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

    private fun channel(a: Int, b: Int, c: Int, d: Int, shift: Int, fx: Float, fy: Float): Float {
        val p = (a ushr shift and 255).toFloat()
        val q = (c ushr shift and 255).toFloat()
        val upper = p + ((b ushr shift and 255) - p) * fx
        val lower = q + ((d ushr shift and 255) - q) * fx
        return upper + (lower - upper) * fy
    }

    private fun sample(grid: SweepGrid, values: FloatArray, u: Float, v: Float): Float {
        val x = u.coerceIn(0f, grid.width - 1f)
        val y = v.coerceIn(0f, grid.height - 1f)
        val x0 = x.toInt()
        val y0 = y.toInt()
        val x1 = min(x0 + 1, grid.width - 1)
        val y1 = min(y0 + 1, grid.height - 1)
        val fx = x - x0
        val upper = values[y0 * grid.width + x0]
        val lower = values[y1 * grid.width + x0]
        val top = upper + (values[y0 * grid.width + x1] - upper) * fx
        val bottom = lower + (values[y1 * grid.width + x1] - lower) * fx
        return top + (bottom - top) * (y - y0)
    }

    private fun bank(c: Float) = -3.2f * c * c * c + 5.4f * c * (1f - c) * (1f - c)

    private fun noise(x: Float, y: Float): Float {
        val ix = floor(x)
        val iy = floor(y)
        var fx = x - ix
        var fy = y - iy
        fx = fx * fx * (3f - 2f * fx)
        fy = fy * fy * (3f - 2f * fy)
        val a = hash(ix, iy)
        val b = hash(ix, iy + 1f)
        val top = a + (hash(ix + 1f, iy) - a) * fx
        val bottom = b + (hash(ix + 1f, iy + 1f) - b) * fx
        return top + (bottom - top) * fy
    }

    private fun fract(x: Float) = x - floor(x)

    private fun hash(x: Float, y: Float): Float {
        var px = fract(x * .1031f)
        var py = fract(y * .1173f)
        val dot = px * (py + 33.33f) + py * (px + 33.33f)
        px += dot
        py += dot
        return fract((px + py) * px * 7.13f)
    }

    private fun tone(value: Float) =
        if (value < .82f) value else 1f - .18f * exp(-(value - .82f) / .18f)

    private fun byte(value: Float) = (value * 255f + .5f).toInt().coerceIn(0, 255)
}
