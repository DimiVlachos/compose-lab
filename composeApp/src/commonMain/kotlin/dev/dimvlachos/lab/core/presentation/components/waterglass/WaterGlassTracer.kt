package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// The glass, in radii of its rim: the foot of it is at height 0.
private const val GlassHeight = 3.56f
private const val BaseRadius = .83f
private const val Flare = (1 - BaseRadius) / GlassHeight
private const val Thickness = .065f
private const val Bottom = .36f
internal const val WaterLine = 2.72f

// How far we look down at the glass.
internal val SinLift = sin(.2f)
internal val CosLift = cos(.2f)

internal const val SunElevation = .66f
internal const val SunAzimuth = .5f
private val SunX = sin(SunAzimuth) * cos(SunElevation)
private val SunY = -sin(SunElevation)
private val SunZ = -cos(SunAzimuth) * cos(SunElevation)

private const val MostBounces = 11
private const val SunBounces = 9
private const val Air = 0
private const val GlassBody = 1
private const val Water = 2

private const val SunColumns = 96
private const val SunRows = 150
private const val LightSize = 256
private const val LightLeft = -1.7f
private const val LightNear = -6.6f
private const val LightWide = 7.4f
private const val LightDeep = 7.9f
private val LightTint = floatArrayOf(.97f, .985f, .975f)

internal fun glassRadius(height: Float): Float = BaseRadius + Flare * height

internal fun smooth(from: Float, to: Float, at: Float): Float {
    val t = ((at - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal fun linear(color: Color): FloatArray =
    floatArrayOf(color.red.pow(2.2f), color.green.pow(2.2f), color.blue.pow(2.2f))

// What one ray from the eye meets on its way through the glass.
internal class EyeRay {
    var hit = false
    var floor = false
    var reflections = 0
    val reflectedTo = FloatArray(MostBounces * 3)
    val reflectedShare = FloatArray(MostBounces * 3)
    val through = FloatArray(3)
    var dx = 0f
    var dy = 0f
    var dz = 0f

    // How far forward it still points as it leaves.
    var ahead = 0f
    var floorX = 0f
    var floorZ = 0f
    var wallX = 0f
    var wallY = 0f
}

// One to a thread: its scratch fields keep a ray from allocating.
internal class Tracer {
    private var distance = 0f
    private var nx = 0f
    private var ny = 0f
    private var nz = 0f
    private var ox = 0f
    private var oy = 0f
    private var oz = 0f

    // [x] and [y] are where the ray crosses the glass's middle, in radii from its foot.
    fun eye(x: Float, y: Float, ray: EyeRay) {
        var px = x
        var py = y * CosLift + 8 * SinLift
        var pz = y * SinLift - 8 * CosLift
        var dx = 0f
        var dy = -SinLift
        var dz = CosLift
        var medium = Air
        var last = 0
        ray.hit = false
        ray.reflections = 0
        ray.through.fill(1f)
        for (bounce in 0 until MostBounces) {
            val kind = hit(px, py, pz, dx, dy, dz)
            if (kind == 0) break
            ray.hit = true
            val t = distance
            val qx = px + dx * t
            val qy = py + dy * t
            val qz = pz + dz * t
            val through = ray.through
            if (medium == Water) {
                through[0] *= exp(-t * .085f)
                through[1] *= exp(-t * .03f)
                through[2] *= exp(-t * .022f)
            } else if (medium == GlassBody) {
                through[0] *= exp(-t * .16f)
                through[1] *= exp(-t * .06f)
                through[2] *= exp(-t * .075f)
            }
            val next = region(qx + dx * 2e-3f, qy + dy * 2e-3f, qz + dz * 2e-3f)
            px = qx
            py = qy
            pz = qz
            last = kind
            if (next == medium) continue
            normal(kind, qx, qy, qz)
            var dot = nx * dx + ny * dy + nz * dz
            if (dot > 0) {
                nx = -nx
                ny = -ny
                nz = -nz
                dot = -dot
            }
            val from = if (medium == Air) 1f else if (medium == GlassBody) 1.5f else 1.333f
            val to = if (next == Air) 1f else if (next == GlassBody) 1.5f else 1.333f
            val head = ((from - to) / (from + to)).let { it * it }
            val mirrored = head + (1 - head) * (1 - abs(dot)).pow(5)
            if (refract(dx, dy, dz, from / to)) {
                if (medium == Air) {
                    val at = ray.reflections++ * 3
                    ray.reflectedTo[at] = dx - 2 * dot * nx
                    ray.reflectedTo[at + 1] = dy - 2 * dot * ny
                    ray.reflectedTo[at + 2] = dz - 2 * dot * nz
                    for (c in 0 until 3) {
                        ray.reflectedShare[at + c] = through[c] * mirrored
                        through[c] *= 1 - mirrored
                    }
                }
                medium = next
            }
            val length = sqrt(ox * ox + oy * oy + oz * oz)
            dx = ox / length
            dy = oy / length
            dz = oz / length
        }
        if (!ray.hit) return
        ray.dx = dx
        ray.dy = dy
        ray.dz = dz
        ray.ahead = -dy * SinLift + dz * CosLift
        ray.floor = last == 3 && dy < 0
        if (ray.floor) {
            ray.floorX = px
            ray.floorZ = pz
            return
        }
        // On to the wall, which stands behind the glass.
        val t = (4.5f - (-py * SinLift + pz * CosLift)) / max(ray.ahead, .2f)
        ray.wallX = px + dx * t
        ray.wallY = (py + dy * t) * CosLift + (pz + dz * t) * SinLift
    }

    // One sun ray, [across] and [up] of the beam, in one colour: 0 to 2 are red to blue, and 3 is
    // the shadow. Where it lands on the table goes into [out] from [at], in pixels of the light's
    // picture. False when none of it reaches the table through the glass.
    fun sun(across: Float, up: Float, colour: Int, out: FloatArray, at: Int): Boolean {
        val length = hypot(SunZ, SunX)
        val xx = -SunZ / length
        val xz = SunX / length
        val ux = -xz * SunY
        val uy = xz * SunX - xx * SunZ
        val uz = xx * SunY
        var px = xx * across + ux * up - SunX * 9
        var py = uy * up - SunY * 9
        var pz = xz * across + uz * up - SunZ * 9
        var dx = SunX
        var dy = SunY
        var dz = SunZ
        var medium = Air
        var met = false
        val water = 1.325f + .011f * colour
        val glass = 1.49f + .012f * colour
        for (bounce in 0 until SunBounces) {
            val kind = hit(px, py, pz, dx, dy, dz)
            if (kind == 0) break
            met = true
            // The shadow is every ray that met the glass at all.
            if (colour == 3) break
            val qx = px + dx * distance
            val qy = py + dy * distance
            val qz = pz + dz * distance
            val next = region(qx + dx * 2e-3f, qy + dy * 2e-3f, qz + dz * 2e-3f)
            px = qx
            py = qy
            pz = qz
            if (next == medium) continue
            normal(kind, qx, qy, qz)
            if (nx * dx + ny * dy + nz * dz > 0) {
                nx = -nx
                ny = -ny
                nz = -nz
            }
            val from = if (medium == Air) 1f else if (medium == GlassBody) glass else water
            val to = if (next == Air) 1f else if (next == GlassBody) glass else water
            if (refract(dx, dy, dz, from / to)) medium = next
            val norm = sqrt(ox * ox + oy * oy + oz * oz)
            dx = ox / norm
            dy = oy / norm
            dz = oz / norm
        }
        if (!met || (colour != 3 && dy > -.06f)) return false
        val fall = max(py, 0f) / max(-dy, .06f)
        out[at] = (px + dx * fall - LightLeft) / LightWide * LightSize
        out[at + 1] = (pz + dz * fall - LightNear) / LightDeep * LightSize
        return true
    }

    private fun region(x: Float, y: Float, z: Float): Int {
        if (y < 0 || y > GlassHeight) return Air
        val r = sqrt(x * x + z * z)
        val outer = glassRadius(y)
        if (r > outer) return Air
        if (r < outer - Thickness && y > Bottom) return if (y < WaterLine) Water else Air
        return GlassBody
    }

    // The nearest surface ahead: 1 outside, 2 inside, 3 the foot, 4 the water's floor, 5 the lip,
    // 6 the water's top, 0 none. Its [distance] comes with it.
    private fun hit(px: Float, py: Float, pz: Float, dx: Float, dy: Float, dz: Float): Int {
        var nearest = 1000f
        var kind = 0
        for (wall in 0 until 2) {
            val radius = if (wall == 1) BaseRadius - Thickness else BaseRadius
            val lowest = if (wall == 1) Bottom else 0f
            val q = radius + Flare * py
            val a = dx * dx + dz * dz - Flare * Flare * dy * dy
            val b = px * dx + pz * dz - Flare * dy * q
            val c = px * px + pz * pz - q * q
            val under = b * b - a * c
            if (under < 0) continue
            val root = sqrt(under)
            var u = (-b - root) / a
            var y = py + dy * u
            if (u > 1e-3f && u < nearest && y >= lowest && y <= GlassHeight) {
                nearest = u
                kind = wall + 1
            }
            u = (-b + root) / a
            y = py + dy * u
            if (u > 1e-3f && u < nearest && y >= lowest && y <= GlassHeight) {
                nearest = u
                kind = wall + 1
            }
        }
        for (flat in 3..6) {
            val height =
                when (flat) {
                    3 -> 0f
                    4 -> Bottom
                    5 -> GlassHeight
                    else -> WaterLine
                }
            val u = (height - py) / dy
            if (u > 1e-3f && u < nearest) {
                val x = px + dx * u
                val z = pz + dz * u
                val r = sqrt(x * x + z * z)
                val inside =
                    when (flat) {
                        3 -> r <= BaseRadius
                        4 -> r <= glassRadius(Bottom) - Thickness
                        5 -> r >= 1 - Thickness && r <= 1
                        else -> r <= glassRadius(WaterLine) - Thickness
                    }
                if (inside) {
                    nearest = u
                    kind = flat
                }
            }
        }
        distance = nearest
        return kind
    }

    // The surfaces are rounded where they meet, which their normals make up.
    private fun normal(kind: Int, x: Float, y: Float, z: Float) {
        val r = max(sqrt(x * x + z * z), 1e-4f)
        val ex = x / r
        val ez = z / r
        var a: Float
        var b: Float
        var c: Float
        when (kind) {
            1 -> {
                val s = 1 - smooth(0f, .13f, y)
                a = ex
                b = -Flare - s * s * 1.1f
                c = ez
            }
            2 -> {
                val s = 1 - smooth(Bottom, Bottom + .22f, y)
                a = -ex
                b = Flare + s * s * 1.3f
                c = -ez
            }
            3 -> {
                val s = smooth(.45f, .83f, r)
                a = ex * s * .35f
                b = -1f
                c = ez * s * .35f
            }
            4 -> {
                a = -ex * r * r * .5f
                b = 1f
                c = -ez * r * r * .5f
            }
            5 -> {
                val s = (r - (1 - Thickness * .5f)) / (Thickness * .5f)
                a = ex * s * 1.5f
                b = 1f
                c = ez * s * 1.5f
            }
            else -> {
                val m = smooth(.8f, .93f, r)
                a = -ex * m * m * .9f
                b = 1f
                c = -ez * m * m * .9f
            }
        }
        val length = sqrt(a * a + b * b + c * c)
        nx = a / length
        ny = b / length
        nz = c / length
    }

    // The new direction goes into ox, oy and oz. False when the ray is thrown back instead.
    private fun refract(dx: Float, dy: Float, dz: Float, ratio: Float): Boolean {
        val dot = dx * nx + dy * ny + dz * nz
        val k = 1 - ratio * ratio * (1 - dot * dot)
        if (k < 0) {
            ox = dx - 2 * dot * nx
            oy = dy - 2 * dot * ny
            oz = dz - 2 * dot * nz
            return false
        }
        val s = ratio * dot + sqrt(k)
        ox = ratio * dx - s * nx
        oy = ratio * dy - s * ny
        oz = ratio * dz - s * nz
        return true
    }
}

// The room as the glass shows it: one window on the left and a pale wall on the right.
internal class Room(colors: WaterGlassColors) {
    private val page = linear(colors.app)
    private val dark = colors.dark

    // Everything the ray picked up by reflection, into [out]. [mirrored] is for the ray that went
    // the same way on the other side of the glass.
    fun reflected(ray: EyeRay, mirrored: Boolean, out: FloatArray) {
        out.fill(0f)
        val side = if (mirrored) -1f else 1f
        for (i in 0 until ray.reflections) {
            val at = i * 3
            room(
                side * ray.reflectedTo[at],
                ray.reflectedTo[at + 1],
                ray.reflectedTo[at + 2],
                ray.reflectedShare,
                at,
                out,
            )
        }
    }

    private fun room(x: Float, y: Float, z: Float, share: FloatArray, at: Int, out: FloatArray) {
        val a = atan2(x, -z)
        val b = asin(y.coerceIn(-1f, 1f))
        var window = pane(a, b, -1.06f, .3f, .3f, .46f, .03f)
        window *= 1 - .8f * pane(a, b, -1.06f, .3f, .012f, .6f, .014f)
        window *= 1 - .8f * pane(a, b, -1.06f, .36f, .4f, .014f, .014f)
        val bar = pane(a, b, 1.35f, .25f, .1f, .6f, .1f)
        if (dark) {
            val high = smooth(-.2f, .9f, y)
            out[0] += share[at] * (.016f + .03f * high + window * 2.3f + bar * .5f)
            out[1] += share[at + 1] * (.026f + .045f * high + window * 2.55f + bar * .58f)
            out[2] += share[at + 2] * (.032f + .055f * high + window * 2.75f + bar * .64f)
        } else {
            val pale = lerp(.42f, 1.05f, smooth(-.5f, .7f, y))
            out[0] += share[at] * (page[0] * pale + window * 3.9f + bar * 1.1f)
            out[1] += share[at + 1] * (page[1] * pale + window * 4.05f + bar * 1.1f)
            out[2] += share[at + 2] * (page[2] * pale + window * 4.15f + bar * 1.1f)
        }
    }

    private fun pane(
        a: Float,
        b: Float,
        x: Float,
        y: Float,
        wide: Float,
        high: Float,
        soft: Float,
    ): Float = 1 - smooth(-soft, soft, max(abs(a - x) - wide, abs(b - y) - high))

    // What is seen at a steep slant through the glass: the dark of the room, with bright edges.
    fun limb(x: Float, y: Float, z: Float, out: FloatArray) {
        val az = atan2(x, y * -SinLift + z * CosLift)
        val floor = smooth(-.3f, -.6f, y)
        val bright =
            (bell((az + 1.02f) / .1f) +
                    .55f * bell((az - 1.1f) / .09f) +
                    .5f * bell((abs(az) - 1.75f) / .25f))
                .coerceIn(0f, 1f)
        val above = .35f * smooth(.15f, .9f, y)
        for (c in 0 until 3) {
            val shade = if (dark) DarkShade[c] else LightShade[c]
            val edge = if (dark) DarkEdge[c] else LightEdge[c]
            val low = lerp(shade, page[c] * if (dark) 1.5f else .62f, floor)
            out[c] = lerp(low, edge, bright) + edge * above
        }
    }

    private fun bell(x: Float) = exp(-x * x)

    private companion object {
        val DarkShade = floatArrayOf(.006f, .011f, .014f)
        val LightShade = floatArrayOf(.055f, .105f, .125f)
        val DarkEdge = floatArrayOf(.72f, .88f, .95f)
        val LightEdge = floatArrayOf(.95f, 1f, 1.02f)
    }
}

// The sunlight on the table as the glass gathers and shades it, over a plain table's 1. It is the
// same in both themes.
internal class TableLight(private val levels: Array<FloatArray>) {
    // [x] and [z] are on the table, in radii from under the glass.
    fun at(x: Float, z: Float, out: FloatArray) {
        val u = (x - LightLeft) / LightWide
        val v = (z - LightNear) / LightDeep
        val edge =
            smooth(0f, .05f, u) * smooth(1f, .9f, u) * smooth(0f, .12f, v) * smooth(1f, .95f, v)
        if (edge == 0f) {
            out[0] = 1f
            out[1] = 1f
            out[2] = 1f
            return
        }
        // Blurrier the further it is from the glass.
        val level = (.35f + max(0f, hypot(x, z) - .8f) * .42f).coerceAtMost(levels.size - 1f)
        val first = level.toInt()
        val part = level - first
        val second = min(first + 1, levels.size - 1)
        for (c in 0 until 3) {
            val light = lerp(sample(first, u, v, c), sample(second, u, v, c), part)
            val shade = lerp(sample(first, u, v, 3), sample(second, u, v, 3), part)
            out[c] = max(0f, 1 + (light * LightTint[c] - shade) * edge)
        }
    }

    private fun sample(level: Int, u: Float, v: Float, channel: Int): Float {
        val size = LightSize shr level
        val pixels = levels[level]
        val x = u * size - .5f
        val y = v * size - .5f
        val left = floor(x).toInt()
        val top = floor(y).toInt()
        val fx = x - left
        val fy = y - top
        val x0 = left.coerceIn(0, size - 1)
        val x1 = (left + 1).coerceIn(0, size - 1)
        val y0 = top.coerceIn(0, size - 1) * size
        val y1 = (top + 1).coerceIn(0, size - 1) * size
        val above = lerp(pixels[(y0 + x0) * 4 + channel], pixels[(y0 + x1) * 4 + channel], fx)
        val below = lerp(pixels[(y1 + x0) * 4 + channel], pixels[(y1 + x1) * 4 + channel], fx)
        return lerp(above, below, fy)
    }
}

// Sun rays on a grid, in four colours, each triangle of them as bright as it got smaller on the
// table.
internal suspend fun traceTableLight(context: CoroutineContext): TableLight =
    withContext(context) {
        val light = FloatArray(LightSize * LightSize * 4)
        coroutineScope {
            List(4) { colour ->
                    async {
                        val tracer = Tracer()
                        val row = SunColumns + 1
                        val lands = FloatArray(row * (SunRows + 1) * 2)
                        val reached = BooleanArray(row * (SunRows + 1))
                        for (j in 0..SunRows) {
                            ensureActive()
                            for (i in 0..SunColumns) {
                                val across = (i / SunColumns.toFloat() - .5f) * 2.2f
                                val up = j / SunRows.toFloat() * 4.6f - 1
                                val n = j * row + i
                                reached[n] = tracer.sun(across, up, colour, lands, n * 2)
                            }
                        }
                        for (j in 0 until SunRows) {
                            ensureActive()
                            for (i in 0 until SunColumns) {
                                val a = j * row + i
                                gather(light, colour, lands, reached, a, a + 1, a + row)
                                gather(light, colour, lands, reached, a + 1, a + row + 1, a + row)
                            }
                        }
                    }
                }
                .awaitAll()
        }
        val levels = mutableListOf(light)
        var size = LightSize
        while (size > 4) {
            levels += halved(levels.last(), size)
            size /= 2
        }
        TableLight(levels.toTypedArray())
    }

private fun gather(
    light: FloatArray,
    colour: Int,
    lands: FloatArray,
    reached: BooleanArray,
    a: Int,
    b: Int,
    c: Int,
) {
    if (!reached[a] || !reached[b] || !reached[c]) return
    val x0 = lands[a * 2]
    val y0 = lands[a * 2 + 1]
    val x1 = lands[b * 2]
    val y1 = lands[b * 2 + 1]
    val x2 = lands[c * 2]
    val y2 = lands[c * 2 + 1]
    val signed = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
    val area = abs(signed) / 2
    if (area < 1e-5f) return
    val cell = 2.2f / SunColumns * (4.6f / SunRows) / 2
    val pixel = LightWide * LightDeep / (LightSize * LightSize)
    val bright = min(cell / (area * pixel * -SunY), if (colour == 3) 1.2f else 7f)
    val turn = sign(signed)
    val left = max(0, ceil(minOf(x0, x1, x2) - .5f).toInt())
    val right = min(LightSize - 1, floor(maxOf(x0, x1, x2) - .5f).toInt())
    val top = max(0, ceil(minOf(y0, y1, y2) - .5f).toInt())
    val bottom = min(LightSize - 1, floor(maxOf(y0, y1, y2) - .5f).toInt())
    for (y in top..bottom) {
        val cy = y + .5f
        for (x in left..right) {
            val cx = x + .5f
            if (
                turn * ((x1 - x0) * (cy - y0) - (cx - x0) * (y1 - y0)) >= 0 &&
                    turn * ((x2 - x1) * (cy - y1) - (cx - x1) * (y2 - y1)) > 0 &&
                    turn * ((x0 - x2) * (cy - y2) - (cx - x2) * (y0 - y2)) > 0
            ) {
                light[(y * LightSize + x) * 4 + colour] += bright
            }
        }
    }
}

private fun halved(pixels: FloatArray, size: Int): FloatArray {
    val half = size / 2
    val out = FloatArray(half * half * 4)
    for (y in 0 until half) {
        for (x in 0 until half) {
            for (c in 0 until 4) {
                val at = (2 * y * size + 2 * x) * 4 + c
                out[(y * half + x) * 4 + c] =
                    (pixels[at] +
                        pixels[at + 4] +
                        pixels[at + size * 4] +
                        pixels[at + size * 4 + 4]) / 4
            }
        }
    }
    return out
}
