@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.soapdrop

import kotlin.jvm.JvmField
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// The shapes are fixed with the stage's size, so that a frame allocates nothing.

private const val Angles = 144
private const val PillEnd = 10
private const val PillColumns = PillEnd * 2 + 2
private const val Chips = 9
private const val PhotoCell = 8f
private const val SwellCell = 32f
private const val HoleSlots = 3
private const val LightX = -.53f
private const val LightY = -.85f
private const val Beyond = 1800f
private const val WidestWobble = 30f

private val RingUs =
    floatArrayOf(
        -3f,
        -2.2f,
        -1.7f,
        -1.3f,
        -1f,
        -.7f,
        -.35f,
        0f,
        .35f,
        .7f,
        1f,
        1.3f,
        1.7f,
        2.2f,
        3f,
    )
private val ShadeUs = floatArrayOf(-2.4f, -1.7f, -1.2f, -.8f, -.4f, 0f, .4f, .8f, 1.2f, 1.7f, 2.4f)
private val FilmRows = floatArrayOf(-.45f, -.1f, .2f, .5f, .8f, 1.15f, 1.5f)
private val PillPhotoRows = floatArrayOf(-3f, 0f, 2.5f, 5f, 8f, 12f, 17f, 24f)
private val ShadowRows = floatArrayOf(-9f, -4f, 0f, 3f, 6f, 9.5f, 13f)
private val RimRows = floatArrayOf(0f, 2.5f, 5f, 7f, 9f, 12f, 17f)
private const val SoapRows = 16
private const val White = 0x00ffffff

private val AngleCos = FloatArray(Angles) { cos(it * 2.0 * PI / Angles).toFloat() }
private val AngleSin = FloatArray(Angles) { sin(it * 2.0 * PI / Angles).toFloat() }

internal class SoapCrop(val left: Float, val top: Float, val width: Float, val height: Float)

internal class SoapMesh(
    @JvmField val vertices: Int,
    @JvmField val indices: ShortArray,
    textured: Boolean,
) {
    @JvmField val positions = FloatArray(vertices * 2)
    @JvmField val texCoords = if (textured) FloatArray(vertices * 2) else null
    @JvmField val colours = IntArray(vertices)

    inline fun place(vertex: Int, x: Float, y: Float) {
        positions[vertex * 2] = x
        positions[vertex * 2 + 1] = y
    }
}

private fun strips(
    strips: Int,
    rows: Int,
    columns: Int,
    closed: Boolean,
    textured: Boolean,
): SoapMesh {
    val across = columns + if (closed) 0 else 1
    val indices = ShortArray(strips * (rows - 1) * columns * 6)
    var i = 0
    repeat(strips) { strip ->
        val base = strip * rows * across
        for (row in 0 until rows - 1) {
            for (column in 0 until columns) {
                val next = (column + 1) % across
                val a = base + row * across + column
                val e = base + row * across + next
                indices[i++] = a.toShort()
                indices[i++] = e.toShort()
                indices[i++] = (a + across).toShort()
                indices[i++] = e.toShort()
                indices[i++] = (e + across).toShort()
                indices[i++] = (a + across).toShort()
            }
        }
    }
    return SoapMesh(strips * rows * across, indices, textured)
}

// Inline: on some phones a small function in a hot loop stays interpreted all process long.
internal inline fun soapColour(
    alpha: Float,
    red: Float = 1f,
    green: Float = 1f,
    blue: Float = 1f,
): Int = soapAlpha(alpha) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)

// A colour's alpha alone, to go on a colour that a loop worked out once.
internal inline fun soapAlpha(alpha: Float): Int = channel(alpha) shl 24

internal inline fun channel(value: Float): Int = (value.coerceIn(0f, 1f) * 255f + .5f).toInt()

private class Ring {
    var hole: SoapHole? = null
    val large = FloatArray(Angles)
    val small = FloatArray(Angles)
    @JvmField val wobble = FloatArray(Angles)
    @JvmField var x = 0f
    @JvmField var y = 0f
    @JvmField var radius = 0f
    @JvmField var strength = 0f
    @JvmField var width = 0f

    fun follow(of: SoapHole) {
        if (hole !== of) {
            hole = of
            x = of.x
            y = of.y
            for (a in 0 until Angles) {
                val nx = AngleCos[a]
                val ny = AngleSin[a]
                large[a] = noise(nx * 2.3f + x * .013f + 4f, ny * 2.3f + y * .013f + 4f) - .5f
                small[a] = noise(nx * 6f + x * .02f + 9f, ny * 6f + y * .02f + 9f) - .5f
            }
        }
        radius = of.radius
        strength = of.strength
        width = 8f + 9f * soapRamp(10f, 130f, radius)
        val broad = min(radius * .26f, 46f)
        val fine = min(radius * .07f, 12f)
        for (a in 0 until Angles) wobble[a] = large[a] * broad + small[a] * fine
    }

    inline fun outside(dx: Float, dy: Float, distance: Float): Float {
        var turn = atan2(dy, dx) / (2f * PI.toFloat())
        if (turn < 0f) turn += 1f
        val at = turn * Angles
        val whole = at.toInt()
        val a = whole % Angles
        val b = (whole + 1) % Angles
        return distance - radius - (wobble[a] + (wobble[b] - wobble[a]) * (at - whole))
    }

    inline fun film(atX: Float, atY: Float): Float {
        val dx = atX - x
        val dy = atY - y
        val distance = sqrt(dx * dx + dy * dy) + 1e-3f
        if (distance - radius - WidestWobble > width * 1.5f) return 1f
        if (distance - radius + WidestWobble < -width * .45f) return 0f
        return soapRamp(-width * .45f, width * 1.5f, outside(dx, dy, distance))
    }
}

internal class SoapMeshes(val width: Float, val height: Float) {
    private val photoColumns = ceil(width / PhotoCell).toInt()
    private val photoRows = ceil(height / PhotoCell).toInt()

    val photo = strips(1, photoRows + 1, photoColumns, closed = false, textured = true)
    val ringPhoto =
        List(HoleSlots) { strips(1, RingUs.size, Angles, closed = true, textured = true) }
    val chipPhoto = strips(Chips, PillPhotoRows.size, PillColumns, closed = true, textured = true)
    val filmRect = strips(1, 2, 1, closed = false, textured = true)
    val filmStrip = strips(1, FilmRows.size + 1, Angles, closed = true, textured = true)
    val filmGrid = strips(1, photoRows + 1, photoColumns, closed = false, textured = true)
    val shadow = strips(Chips, ShadowRows.size, PillColumns, closed = true, textured = false)
    val rimDark = strips(Chips, RimRows.size, PillColumns, closed = true, textured = false)
    val rimLight = strips(Chips, RimRows.size, PillColumns, closed = true, textured = false)
    val soapDark = List(HoleSlots) { strips(1, SoapRows, Angles, closed = true, textured = false) }
    val soapLight = List(HoleSlots) { strips(1, SoapRows, Angles, closed = true, textured = true) }
    val ringDark =
        List(HoleSlots) { strips(1, ShadeUs.size, Angles, closed = true, textured = false) }
    val ringLight =
        List(HoleSlots) { strips(1, ShadeUs.size, Angles, closed = true, textured = false) }

    var film: SoapMesh? = null
        private set

    var rings = 0
        private set

    var crop = SoapCrop(0f, 0f, width, height)

    private val slots = Array(HoleSlots) { Ring() }
    private var holes = 0

    private val swellColumns = ceil(width / SwellCell).toInt() + 1
    private val swellRows = ceil(height / SwellCell).toInt() + 1
    private val swellX = FloatArray(swellColumns * swellRows)
    private val swellY = FloatArray(swellColumns * swellRows)
    private var water: SoapWater? = null
    private var swell = 0f
    private var shiftX = 0f
    private var shiftY = 0f
    private var chipAlpha = 0f
    private var turnCos = 1f
    private var turnSin = 0f
    private var atX = 0f
    private var atY = 0f
    private var normalX = 0f
    private var normalY = 0f

    fun fill(state: SoapDropState) {
        water = state.water?.takeIf { it.moving }
        swell = state.bob
        if (swell > 0f) fillSwell(state.time)
        holes = min(state.holes.size, HoleSlots)
        for (i in 0 until holes) {
            val hole = state.holes[i]
            keepRing(i, hole)
            slots[i].follow(hole)
        }
        for (i in holes until HoleSlots) slots[i].hole = null

        fillGrid(photo)
        fillRingPhoto()
        val opaque = soapColour(1f)
        val clear = soapColour(0f)
        fillChips(state, chipPhoto, PillPhotoRows, 0f) { vertex, outside, last ->
            val bend = exp(-max(outside, 0f) / 5.5f) * chipAlpha * 9f
            photograph(
                chipPhoto,
                vertex,
                atX,
                atY,
                normalX * bend,
                normalY * bend,
                if (last) clear else opaque,
            )
        }
        fillFilm(state)
        fillChips(state, shadow, ShadowRows, 1f) { vertex, outside, _ ->
            shadow.place(vertex, atX, atY)
            shadow.colours[vertex] = soapAlpha(soapRamp(13f, -7f, outside) * chipAlpha * .46f)
        }
        fillChips(state, rimDark, RimRows, 0f) { vertex, outside, _ ->
            val away = max(-(normalX * LightX + normalY * LightY), 0f)
            rimDark.place(vertex, atX, atY)
            rimDark.colours[vertex] = soapAlpha(.22f * away * exp(-outside / 5.5f) * chipAlpha)
        }
        val silver = soapColour(0f, .74f, .78f, .81f)
        fillChips(state, rimLight, RimRows, 0f) { vertex, outside, _ ->
            val facing = normalX * LightX + normalY * LightY
            val band = (outside - 7f) / 3.2f
            val glint =
                exp(-band * band) * max(-facing, 0f) * .13f +
                    max(facing, 0f) * exp(-outside / 5.5f) * .1f
            rimLight.place(vertex, atX, atY)
            rimLight.colours[vertex] = soapAlpha(glint * chipAlpha) or silver
        }
        fillSoap()
    }

    // A hole keeps its ring, and so its noise, as older holes are dropped.
    private fun keepRing(at: Int, hole: SoapHole) {
        for (i in at + 1 until HoleSlots) {
            if (slots[i].hole !== hole) continue
            val kept = slots[i]
            slots[i] = slots[at]
            slots[at] = kept
            return
        }
    }

    private fun fillGrid(mesh: SoapMesh) {
        var vertex = 0
        val opaque = soapColour(1f)
        for (row in 0..photoRows) {
            val y = row * height / photoRows
            for (column in 0..photoColumns) {
                photograph(mesh, vertex++, column * width / photoColumns, y, 0f, 0f, opaque)
            }
        }
    }

    private fun fillRingPhoto() {
        val cosines = AngleCos
        val sines = AngleSin
        rings = 0
        for (i in 0 until holes) {
            val ring = slots[i]
            if (ring.strength < .002f) continue
            val mesh = ringPhoto[rings]
            var vertex = 0
            for (row in RingUs.indices) {
                val out = ring.width * (.9f + RingUs[row])
                val colour = soapColour(if (row == 0 || row == RingUs.lastIndex) 0f else 1f)
                for (a in 0 until Angles) {
                    val distance = max(0f, ring.radius + ring.wobble[a] + out)
                    val x = ring.x + cosines[a] * distance
                    val y = ring.y + sines[a] * distance
                    photograph(mesh, vertex++, x, y, 0f, 0f, colour)
                }
            }
            rings++
        }
    }

    private inline fun fillChips(
        state: SoapDropState,
        mesh: SoapMesh,
        rows: FloatArray,
        drop: Float,
        paint: (vertex: Int, outside: Float, last: Boolean) -> Unit,
    ) {
        var vertex = 0
        for (i in state.pieces.indices) {
            val piece = state.pieces[i]
            if (!piece.chip) continue
            chipAlpha =
                if (!piece.present || piece.parked) 0f
                else state.pieceAlpha * (1f - .5f * piece.dip)
            if (chipAlpha <= 0f) {
                repeat(rows.size * PillColumns) {
                    mesh.place(vertex, 0f, 0f)
                    mesh.colours[vertex++] = 0
                }
                continue
            }
            turnCos = cos(piece.angle)
            turnSin = sin(piece.angle)
            val reach = .6f + .4f * chipAlpha
            val centreX = piece.x + piece.bobX + drop * 3f * reach
            val centreY = piece.y + piece.bobY + drop * 6f * reach
            val radius = piece.height / 2f
            val half = piece.width / 2f - radius
            for (row in rows.indices) {
                for (column in 0 until PillColumns) {
                    outline(column, rows[row], centreX, centreY, half, radius)
                    paint(vertex++, rows[row], row == rows.lastIndex)
                }
            }
        }
    }

    private inline fun outline(
        column: Int,
        out: Float,
        centreX: Float,
        centreY: Float,
        half: Float,
        radius: Float,
    ) {
        val side = if (column <= PillEnd) 1f else -1f
        val turn =
            if (side > 0f) -.5f + column.toFloat() / PillEnd
            else .5f + (column - PillEnd - 1f) / PillEnd
        val t = turn * PI.toFloat()
        val ex = cos(t)
        val ey = sin(t)
        val grown = max(0f, radius + out)
        val vx = side * half + ex * grown
        val vy = ey * grown
        atX = centreX + vx * turnCos - vy * turnSin
        atY = centreY + vx * turnSin + vy * turnCos
        normalX = ex * turnCos - ey * turnSin
        normalY = ex * turnSin + ey * turnCos
    }

    private fun fillFilm(state: SoapDropState) {
        val amount = state.film
        film = null
        if (amount <= 0f) return
        var open = false
        for (i in 0 until holes) if (slots[i].radius >= state.holes[i].reach) open = true
        if (open) return
        film =
            when (holes) {
                0 -> filmRect.also { fillPlainFilm(it, amount) }
                1 -> filmStrip.also { fillRingFilm(it, slots[0], amount) }
                else -> filmGrid.also { fillGridFilm(it, amount) }
            }
    }

    private inline fun shade(mesh: SoapMesh, vertex: Int, x: Float, y: Float, alpha: Float) {
        mesh.place(vertex, x, y)
        mesh.texCoords!![vertex * 2] = .5f
        mesh.texCoords[vertex * 2 + 1] = y / height * FilmShadeHeight
        mesh.colours[vertex] = soapAlpha(alpha) or White
    }

    private fun fillPlainFilm(mesh: SoapMesh, amount: Float) {
        shade(mesh, 0, 0f, 0f, amount)
        shade(mesh, 1, width, 0f, amount)
        shade(mesh, 2, 0f, height, amount)
        shade(mesh, 3, width, height, amount)
    }

    private fun fillRingFilm(mesh: SoapMesh, ring: Ring, amount: Float) {
        val cosines = AngleCos
        val sines = AngleSin
        var vertex = 0
        for (row in 0..FilmRows.size) {
            val out = if (row < FilmRows.size) FilmRows[row] * ring.width else Beyond
            val alpha = amount * soapRamp(-ring.width * .45f, ring.width * 1.5f, out)
            for (a in 0 until Angles) {
                val distance = max(0f, ring.radius + ring.wobble[a] + out)
                shade(
                    mesh,
                    vertex++,
                    ring.x + cosines[a] * distance,
                    ring.y + sines[a] * distance,
                    alpha,
                )
            }
        }
    }

    private fun fillGridFilm(mesh: SoapMesh, amount: Float) {
        var vertex = 0
        for (row in 0..photoRows) {
            for (column in 0..photoColumns) {
                val x = column * PhotoCell
                val y = row * PhotoCell
                var alpha = amount
                for (i in 0 until holes) alpha *= slots[i].film(x, y)
                shade(mesh, vertex++, x, y, alpha)
            }
        }
    }

    private fun fillSoap() {
        var slot = 0
        for (i in 0 until holes) {
            val ring = slots[i]
            if (ring.strength < .002f) continue
            fillColours(ring, soapDark[slot], soapLight[slot])
            fillShading(ring, ringDark[slot], ringLight[slot])
            slot++
        }
    }

    private fun fillColours(ring: Ring, dark: SoapMesh, light: SoapMesh) {
        val edge = ring.width
        val inner = min(ring.radius * .95f, 130f)
        val cosines = AngleCos
        val sines = AngleSin
        var vertex = 0
        for (row in 0 until SoapRows) {
            val out = -inner + (edge * .7f + inner) * row / (SoapRows - 1)
            val amount =
                soapRamp(-inner, edge * .1f, out).pow(1.7f) *
                    soapRamp(edge * .7f, -edge * .4f, out) *
                    ring.strength
            val dim = soapAlpha(amount * .62f * .24f)
            for (a in 0 until Angles) {
                val nx = cosines[a]
                val ny = sines[a]
                val distance = max(0f, ring.radius + ring.wobble[a] + out)
                val x = ring.x + nx * distance
                val y = ring.y + ny * distance
                dark.place(vertex, x, y)
                dark.colours[vertex] = dim
                val thickness =
                    190f +
                        430f * (-out / 150f).coerceIn(0f, 1f) +
                        260f * (noise(x * .021f + nx * 1.3f, y * .021f + ny * 1.3f) - .5f) +
                        90f * noise(x * .06f, y * .06f)
                val colour =
                    soapColour(
                        amount * .62f * .5f,
                        fringe(thickness, 640f),
                        fringe(thickness, 535f),
                        fringe(thickness, 450f),
                    )
                photograph(light, vertex++, x, y, 0f, 0f, colour)
            }
        }
    }

    private fun fillShading(ring: Ring, dark: SoapMesh, light: SoapMesh) {
        val edge = ring.width
        val cosines = AngleCos
        val sines = AngleSin
        val sheen = soapColour(0f, .83f, .87f, .91f)
        var vertex = 0
        for (row in ShadeUs.indices) {
            val u = ShadeUs[row]
            val out = edge * .9f + u * edge
            val slope = u * exp(-u * u) * ring.strength * 1.6f
            for (a in 0 until Angles) {
                val nx = cosines[a]
                val ny = sines[a]
                val distance = max(0f, ring.radius + ring.wobble[a] + out)
                val x = ring.x + nx * distance
                val y = ring.y + ny * distance
                val lit = (nx * LightX + ny * LightY) * slope
                dark.place(vertex, x, y)
                dark.colours[vertex] = soapAlpha((-lit).coerceIn(0f, 1f) * .34f)
                light.place(vertex, x, y)
                light.colours[vertex++] = soapAlpha(lit.coerceIn(0f, 1f) * .36f) or sheen
            }
        }
    }

    private inline fun photograph(
        mesh: SoapMesh,
        vertex: Int,
        x: Float,
        y: Float,
        bendX: Float,
        bendY: Float,
        colour: Int,
    ) {
        shift(x, y)
        mesh.place(vertex, x, y)
        val u = ((x - shiftX - bendX) / width).coerceIn(.001f, .999f)
        val v = ((y - shiftY - bendY) / height).coerceIn(.001f, .999f)
        mesh.texCoords!![vertex * 2] = crop.left + u * crop.width
        mesh.texCoords[vertex * 2 + 1] = crop.top + v * crop.height
        mesh.colours[vertex] = colour
    }

    private fun shift(x: Float, y: Float) {
        var dx = 0f
        var dy = 0f
        water?.let {
            dx = -it.slopeX(x, y) * 15f
            dy = -it.slopeY(x, y) * 15f
        }
        if (swell > 0f) {
            dx += blend(swellX, x, y)
            dy += blend(swellY, x, y)
        }
        for (i in 0 until holes) {
            val ring = slots[i]
            if (ring.strength < .002f) continue
            val fromX = x - ring.x
            val fromY = y - ring.y
            val distance = sqrt(fromX * fromX + fromY * fromY) + 1e-3f
            val apart = distance - ring.radius
            if (
                apart < -ring.width * 2.3f - WidestWobble ||
                    apart > ring.width * 4.1f + WidestWobble
            )
                continue
            val u = (ring.outside(fromX, fromY, distance) - ring.width * .9f) / ring.width
            if (u > 3.2f || u < -3.2f) continue
            val push = u * exp(-u * u) * ring.strength * ring.width * 1.15f
            dx += fromX / distance * push
            dy += fromY / distance * push
        }
        shiftX = dx
        shiftY = dy
    }

    private fun fillSwell(time: Float) {
        val t = time * .5f
        for (row in 0 until swellRows) {
            for (column in 0 until swellColumns) {
                val ax = column * SwellCell * .0145f
                val ay = row * SwellCell * .0145f
                swellX[row * swellColumns + column] =
                    sin(ay * 1.7f + t + sin(ax + t * .6f)) * 1.5f * swell
                swellY[row * swellColumns + column] =
                    cos(ax * 1.5f - t * .8f + sin(ay * .9f - t * .5f)) * 1.5f * swell
            }
        }
    }

    private inline fun blend(values: FloatArray, x: Float, y: Float): Float {
        val gridX = (x / SwellCell).coerceIn(0f, swellColumns - 1.001f)
        val gridY = (y / SwellCell).coerceIn(0f, swellRows - 1.001f)
        val column = gridX.toInt()
        val row = gridY.toInt()
        val k = row * swellColumns + column
        val top = values[k] + (values[k + 1] - values[k]) * (gridX - column)
        val below = k + swellColumns
        val bottom = values[below] + (values[below + 1] - values[below]) * (gridX - column)
        return top + (bottom - top) * (gridY - row)
    }
}

internal const val FilmShadeHeight = 256

private inline fun fringe(thickness: Float, wavelength: Float): Float {
    val wave = sin(thickness * 1.33f * 6.2832f / wavelength)
    return wave * wave
}

// The prototype's hash and value noise, in single precision as its shader works them out.
private inline fun fraction(value: Float) = value - floor(value)

private inline fun hash(x: Float, y: Float): Float {
    var a = fraction(x * 123.34f)
    var b = fraction(y * 456.21f)
    val d = a * (a + 45.32f) + b * (b + 45.32f)
    a += d
    b += d
    return fraction(a * b)
}

private inline fun noise(x: Float, y: Float): Float {
    val i = floor(x)
    val j = floor(y)
    var u = x - i
    var v = y - j
    u = u * u * (3f - 2f * u)
    v = v * v * (3f - 2f * v)
    val topLeft = hash(i, j)
    val bottomLeft = hash(i, j + 1f)
    val top = topLeft + (hash(i + 1f, j) - topLeft) * u
    val bottom = bottomLeft + (hash(i + 1f, j + 1f) - bottomLeft) * u
    return top + (bottom - top) * v
}
