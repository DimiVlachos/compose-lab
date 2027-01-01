@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class ClothPoint(val u: Float, val v: Float)

internal class BedsheetLamps(val ambient: Color, val sun: Color, val shine: Color)

private const val Fine = 3

// Past this, in dp, a dent changes no colour by as much as one step of 255.
private const val DentReach = 130f

private const val SunX = -.78f
private const val SunY = .26f
private const val SunZ = .62f
private val SunLength = sqrt(SunX * SunX + SunY * SunY + SunZ * SunZ)
internal val SunDirectionX = SunX / SunLength
internal val SunDirectionY = SunY / SunLength
internal val SunDirectionZ = SunZ / SunLength

internal val CastX = -SunDirectionX / SunDirectionZ
internal val CastY = -SunDirectionY / SunDirectionZ

private val Blend =
    Array(Fine) {
        val t = it.toFloat() / Fine
        val q = 1f - t
        floatArrayOf(
            q * q * q / 6f,
            (3f * t * t * t - 6f * t * t + 4f) / 6f,
            (-3f * t * t * t + 3f * t * t + 3f * t + 1f) / 6f,
            t * t * t / 6f,
        )
    }
private val Slope =
    Array(Fine) {
        val t = it.toFloat() / Fine
        val q = 1f - t
        floatArrayOf(
            -q * q / 2f,
            (3f * t * t - 4f * t) / 2f,
            (-3f * t * t + 2f * t + 1f) / 2f,
            t * t / 2f,
        )
    }

private const val Channels = 8
private const val Hollow = 3
private const val Rise = 4
private const val Across = 5

// A colour as a mesh takes it, not premultiplied.
internal inline fun argb(alpha: Float, red: Float, green: Float, blue: Float): Int =
    ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or
        ((red.coerceIn(0f, 1f) * 255f).roundToInt() shl 16) or
        ((green.coerceIn(0f, 1f) * 255f).roundToInt() shl 8) or
        (blue.coerceIn(0f, 1f) * 255f).roundToInt()

private inline fun pane(x: Float, y: Float): Float {
    val qx = (x + y * .34f + 40f) / 118f
    val qy = (y - x * .16f - 40f) / 150f
    val fx = abs(qx - floor(qx) - .5f)
    val fy = abs(qy - floor(qy) - .5f)
    return smooth(.5f, .4f, fx) * smooth(.5f, .42f, fy) * smooth(3.9f, 2.2f, qx)
}

internal class BedsheetSkin(val cloth: BedsheetCloth) {
    val across = (cloth.columns - 1) * Fine + 1
    val down = (cloth.rows - 1) * Fine + 1
    val corners = across * down

    private val outline = IntArray(2 * (across + down) - 4)

    val vertices = corners + outline.size
    val positions = FloatArray(vertices * 2)
    val indices: ShortArray

    val places = FloatArray(vertices * 2)

    val shadow = BedsheetShadow(cloth)

    private val spacingU = cloth.place.sheetWidth / (across - 1)
    private val spacingV = cloth.place.length / (down - 1)

    private val normalX = FloatArray(corners)
    private val normalY = FloatArray(corners)
    private val normalZ = FloatArray(corners)
    private val rise = FloatArray(corners)
    private val openness = FloatArray(corners)
    private val ambient = FloatArray(corners)
    private val sun = FloatArray(corners)
    private val through = FloatArray(corners)
    private val gloss = FloatArray(corners)
    private val window = FloatArray(corners)
    private val restAmbient = FloatArray(corners)
    private val restSun = FloatArray(corners)
    private val restGloss = FloatArray(corners)

    private val hollow = FloatArray(cloth.count)
    private val rows = FloatArray(cloth.rows * across * Channels)
    private val value = FloatArray(Channels)
    private val slope = FloatArray(3)

    private var shapedAt = -1
    private var shapedDensity = 0f
    private var dent = 0f
    private var dentU = 0f
    private var dentV = 0f

    var lit = 0
        private set

    init {
        require(vertices <= 0xffff) { "too many corners: $vertices" }
        var o = 0
        for (x in 0 until across) outline[o++] = x
        for (y in 1 until down) outline[o++] = y * across + across - 1
        for (x in across - 2 downTo 0) outline[o++] = (down - 1) * across + x
        for (y in down - 2 downTo 1) outline[o++] = y * across
        for (i in 0 until vertices) {
            val corner = if (i < corners) i else outline[i - corners]
            places[2 * i] = u(corner)
            places[2 * i + 1] = v(corner)
        }
        indices = sheetIndices()

        eachCorner(cloth.restX, cloth.restY, cloth.fold) { i ->
            face(i)
            light(i)
            restAmbient[i] = ambient[i]
            restSun[i] = sun[i]
            restGloss[i] = gloss[i]
        }
    }

    // The flat sheet on whole pixels across, so that what lies on it at rest is as sharp.
    fun leftPx(density: Float): Int = (cloth.place.left * density).roundToInt()

    fun widthPx(density: Float): Int =
        ((cloth.place.left + cloth.place.sheetWidth) * density).roundToInt() - leftPx(density)

    fun u(corner: Int): Float = corner % across * spacingU

    fun v(corner: Int): Float = corner / across * spacingV

    // Works out only what has changed since the last time: at rest the cloth stays as it is while
    // the band slides, and a dent changes only the light around it.
    fun shape(density: Float, dent: Float = 0f, dentU: Float = 0f, dentV: Float = 0f) {
        val moved = cloth.version != shapedAt || density != shapedDensity
        if (moved) move(density)
        if (moved || dent != this.dent || dentU != this.dentU || dentV != this.dentV) {
            if (!moved && this.dent > 0f) lightAround(this.dentU, this.dentV, 0f)
            if (dent > 0f) lightAround(dentU, dentV, dent)
            this.dent = dent
            this.dentU = dentU
            this.dentV = dentV
            lit++
        }
    }

    private fun move(density: Float) {
        shapedAt = cloth.version
        shapedDensity = density
        val middleX = cloth.place.width / 2
        val middleY = cloth.place.height / 2
        val flat = cloth.place.left
        val left = leftPx(density)
        val stretch = widthPx(density) / cloth.place.sheetWidth
        eachCorner(cloth.x, cloth.y, cloth.z) { i ->
            val h = value[Rise]
            face(i)
            light(i)
            window[i] = pane(value[0] + CastX * h, value[1] + CastY * h)
            positions[2 * i] = left + (seenX(value[0], h, middleX) - flat) * stretch
            positions[2 * i + 1] = seenY(value[1], h, middleY) * density
        }
        rim()
        shadow.cast(density)
    }

    fun indicesBetween(top: Float, foot: Float): IntRange {
        val first = floor(top / spacingV).toInt().coerceIn(0, down - 2)
        val last = (ceil(foot / spacingV).toInt() - 1).coerceIn(first, down - 2)
        val before = (across - 1) * 6
        val row = (across - 1) * 6 + 12
        return before + first * row until before + (last + 1) * row
    }

    fun colours(lamps: BedsheetLamps, headroom: Float, out: IntArray, tint: Color = Color.White) {
        val ar = lamps.ambient.red
        val ag = lamps.ambient.green
        val ab = lamps.ambient.blue
        val sr = lamps.sun.red
        val sg = lamps.sun.green
        val sb = lamps.sun.blue
        val tr = lamps.shine.red
        val tg = lamps.shine.green
        val tb = lamps.shine.blue
        val red = tint.red / headroom
        val green = tint.green / headroom
        val blue = tint.blue / headroom
        for (i in 0 until corners) {
            val a = ambient[i]
            val s = (.6f + .52f * window[i]) * sun[i]
            val t = through[i]
            val p = gloss[i]
            out[i] =
                argb(
                    1f,
                    (ar * a + sr * s + tr * t + p) * red,
                    (ag * a + sg * s + tg * t + p) * green,
                    (ab * a + sb * s + tb * t + p) * blue,
                )
        }
        for (j in outline.indices) out[corners + j] = out[outline[j]] and 0xffffff
    }

    fun ink(lamps: BedsheetLamps, share: Float, out: IntArray) {
        val ar = lamps.ambient.red
        val ag = lamps.ambient.green
        val ab = lamps.ambient.blue
        val sr = lamps.sun.red
        val sg = lamps.sun.green
        val sb = lamps.sun.blue
        val tr = lamps.shine.red
        val tg = lamps.shine.green
        val tb = lamps.shine.blue
        for (i in 0 until corners) {
            val a = ambient[i]
            val k = .6f + .52f * window[i]
            val s = k * sun[i]
            val t = through[i]
            val p = gloss[i]
            val ra = restAmbient[i]
            val rs = k * restSun[i]
            val rp = restGloss[i]
            out[i] =
                argb(
                    1f,
                    1f - share * (1f - (ar * a + sr * s + tr * t + p) / (ar * ra + sr * rs + rp)),
                    1f - share * (1f - (ag * a + sg * s + tg * t + p) / (ag * ra + sg * rs + rp)),
                    1f - share * (1f - (ab * a + sb * s + tb * t + p) / (ab * ra + sb * rs + rp)),
                )
        }
        out.fill(0, corners, vertices)
    }

    fun lookup(x: Float, y: Float): ClothPoint? {
        var k = indices.size - 3
        while (k >= 0) {
            val a = indices[k].toInt() and 0xffff
            val b = indices[k + 1].toInt() and 0xffff
            val c = indices[k + 2].toInt() and 0xffff
            k -= 3
            if (a >= corners || b >= corners || c >= corners) continue
            val ax = positions[2 * a]
            val ay = positions[2 * a + 1]
            val bx = positions[2 * b] - ax
            val by = positions[2 * b + 1] - ay
            val cx = positions[2 * c] - ax
            val cy = positions[2 * c + 1] - ay
            val area = bx * cy - by * cx
            if (area == 0f) continue
            val s = ((x - ax) * cy - (y - ay) * cx) / area
            val t = (bx * (y - ay) - by * (x - ax)) / area
            if (s < -1e-4f || t < -1e-4f || s + t > 1.0001f) continue
            return ClothPoint(
                u(a) + (u(b) - u(a)) * s + (u(c) - u(a)) * t,
                v(a) + (v(b) - v(a)) * s + (v(c) - v(a)) * t,
            )
        }
        return null
    }

    private inline fun face(i: Int) {
        val ux = value[Across]
        val uy = value[Across + 1]
        val uz = value[Across + 2]
        val vx = slope[0]
        val vy = slope[1]
        val vz = slope[2]
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        if (nz < 0f) {
            nx = -nx
            ny = -ny
            nz = -nz
        }
        // The folds are lit as half again as deep as they are.
        nx *= 1.9f
        ny *= 1.9f
        var length = sqrt(nx * nx + ny * ny + nz * nz)
        if (length == 0f) {
            nz = 1f
            length = 1f
        }
        normalX[i] = nx / length
        normalY[i] = ny / length
        normalZ[i] = nz / length
        rise[i] = value[Rise]
        openness[i] = (1f + value[Hollow] * .02f).coerceIn(.5f, 1.1f)
    }

    private inline fun light(i: Int) = light(i, normalX[i], normalY[i], normalZ[i])

    private inline fun light(i: Int, nx: Float, ny: Float, nz: Float) {
        val h = rise[i]
        val open = openness[i]
        val facing = nx * SunDirectionX + ny * SunDirectionY + nz * SunDirectionZ
        ambient[i] = (.8f + .2f * nz) * (1f - .1f * smooth(3f, 70f, h)) * open
        sun[i] = max(facing, 0f) / SunDirectionZ * (1f + (open - 1f) * .5f)
        through[i] = smooth(.62f, -.5f, facing / SunDirectionZ) * smooth(3f, 46f, h)
        val flat = 1f - nz.coerceIn(0f, 1f)
        gloss[i] = flat * flat * flat * .1f
    }

    private fun lightAround(dentU: Float, dentV: Float, dent: Float) {
        val left = ((dentU - DentReach) / spacingU).toInt().coerceIn(0, across - 1)
        val right = ((dentU + DentReach) / spacingU).toInt().coerceIn(0, across - 1)
        val top = ((dentV - DentReach) / spacingV).toInt().coerceIn(0, down - 1)
        val foot = ((dentV + DentReach) / spacingV).toInt().coerceIn(0, down - 1)
        for (y in top..foot) {
            for (x in left..right) {
                val i = y * across + x
                val fromU = x * spacingU - dentU
                val fromV = y * spacingV - dentV
                val near = exp(-(fromU * fromU + fromV * fromV) / 1500f) * dent * .5f
                val nx = normalX[i] - fromU / 24f * near
                val ny = normalY[i] - fromV / 24f * near
                val nz = normalZ[i]
                val length = sqrt(nx * nx + ny * ny + nz * nz)
                light(i, nx / length, ny / length, nz / length)
            }
        }
    }

    private inline fun eachCorner(
        x: FloatArray,
        y: FloatArray,
        z: FloatArray,
        action: (corner: Int) -> Unit,
    ) {
        hollows(z)
        alongRows(x, y, z)
        var i = 0
        for (fineY in 0 until down) {
            val row = fineY / Fine
            val f = fineY % Fine
            for (fineX in 0 until across) {
                downRows(row, f, fineX)
                action(i)
                i++
            }
        }
    }

    private fun hollows(z: FloatArray) {
        val columns = cloth.columns
        for (r in 0 until cloth.rows) {
            val above = max(0, r - 3) * columns
            val below = min(cloth.rows - 1, r + 3) * columns
            for (c in 0 until columns) {
                val around =
                    z[above + c] +
                        z[below + c] +
                        z[r * columns + max(0, c - 3)] +
                        z[r * columns + min(columns - 1, c + 3)]
                hollow[r * columns + c] = z[r * columns + c] - .25f * around
            }
        }
    }

    private fun alongRows(x: FloatArray, y: FloatArray, z: FloatArray) {
        val columns = cloth.columns
        for (r in 0 until cloth.rows) {
            val start = r * columns
            for (fineX in 0 until across) {
                val c = fineX / Fine
                val f = fineX % Fine
                val out = (r * across + fineX) * Channels
                val blend = Blend[f]
                val tilt = Slope[f]
                var vx = 0f
                var vy = 0f
                var vz = 0f
                var vh = 0f
                var vr = 0f
                var sx = 0f
                var sy = 0f
                var sz = 0f
                for (k in 0 until 4) {
                    val at = c + k - 1
                    val near: Int
                    val far: Int
                    val reach: Float
                    if (at < 0) {
                        near = start
                        far = start + 1
                        reach = -at.toFloat()
                    } else if (at >= columns) {
                        near = start + columns - 1
                        far = start + columns - 2
                        reach = (at - columns + 1).toFloat()
                    } else {
                        near = start + at
                        far = near
                        reach = 0f
                    }
                    val px = x[near] + (x[near] - x[far]) * reach
                    val py = y[near] + (y[near] - y[far]) * reach
                    val pz = z[near] + (z[near] - z[far]) * reach
                    val ph = hollow[near] + (hollow[near] - hollow[far]) * reach
                    val up = z[near] - cloth.fold[near]
                    val pr = up + (up - (z[far] - cloth.fold[far])) * reach
                    vx += blend[k] * px
                    vy += blend[k] * py
                    vz += blend[k] * pz
                    vh += blend[k] * ph
                    vr += blend[k] * pr
                    sx += tilt[k] * px
                    sy += tilt[k] * py
                    sz += tilt[k] * pz
                }
                rows[out] = vx
                rows[out + 1] = vy
                rows[out + 2] = vz
                rows[out + Hollow] = vh
                rows[out + Rise] = vr
                rows[out + Across] = sx
                rows[out + Across + 1] = sy
                rows[out + Across + 2] = sz
            }
        }
    }

    private inline fun downRows(row: Int, f: Int, fineX: Int) {
        val stride = across * Channels
        val here = row * stride + fineX * Channels
        val last = cloth.rows - 1
        val blend = Blend[f]
        val tilt = Slope[f]
        for (k in 0 until Channels) {
            val p1 = rows[here + k]
            val p2 = if (row < last) rows[here + stride + k] else 2f * p1 - rows[here - stride + k]
            val p0 = if (row > 0) rows[here - stride + k] else 2f * p1 - p2
            val p3 = if (row < last - 1) rows[here + 2 * stride + k] else 2f * p2 - p1
            value[k] = blend[0] * p0 + blend[1] * p1 + blend[2] * p2 + blend[3] * p3
            if (k < 3) slope[k] = tilt[0] * p0 + tilt[1] * p1 + tilt[2] * p2 + tilt[3] * p3
        }
    }

    // A last row of corners a pixel out from the edge: meshes are not anti-aliased.
    private fun rim() {
        for (j in outline.indices) {
            val corner = outline[j]
            val inward = inward(corner)
            var dx = positions[2 * corner] - positions[2 * inward]
            var dy = positions[2 * corner + 1] - positions[2 * inward + 1]
            val length = sqrt(dx * dx + dy * dy)
            if (length > 0f) {
                dx /= length
                dy /= length
            }
            positions[2 * (corners + j)] = positions[2 * corner] + dx
            positions[2 * (corners + j) + 1] = positions[2 * corner + 1] + dy
        }
    }

    private fun outwardX(corner: Int): Int =
        when (corner % across) {
            0 -> -1
            across - 1 -> 1
            else -> 0
        }

    private fun outwardY(corner: Int): Int =
        when (corner / across) {
            0 -> -1
            down - 1 -> 1
            else -> 0
        }

    private fun inward(corner: Int): Int = corner - outwardX(corner) - outwardY(corner) * across

    // Hem to foot, so that a nearer row covers one behind it, each row with its bit of the rim.
    private fun sheetIndices(): ShortArray {
        val cells = (across - 1) * (down - 1)
        val out = ShortArray((cells + outline.size) * 6)
        var k = 0
        fun triangle(a: Int, b: Int, c: Int) {
            out[k++] = a.toShort()
            out[k++] = b.toShort()
            out[k++] = c.toShort()
        }
        fun rimOn(j: Int) {
            val next = (j + 1) % outline.size
            triangle(outline[j], outline[next], corners + next)
            triangle(outline[j], corners + next, corners + j)
        }
        val right = across - 1
        val foot = right + down - 1
        val left = foot + across - 1
        for (j in 0 until right) rimOn(j)
        for (y in 0 until down - 1) {
            rimOn(left + down - 2 - y)
            for (x in 0 until across - 1) {
                val i = y * across + x
                triangle(i, i + 1, i + across)
                triangle(i + 1, i + across + 1, i + across)
            }
            rimOn(right + y)
        }
        for (j in foot until left) rimOn(j)
        return out
    }
}
