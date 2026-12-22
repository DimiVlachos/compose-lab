package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class InkMesh(
    val positions: FloatArray,
    val texCoords: FloatArray,
    val indices: ShortArray,
)

private const val Flats = 2 * MirrorOptics.BodyFlats + 1

// drawVertices has no anti-aliasing, so the mesh stops this share of the radius inside the outline,
// about 1 px, for the rim's own drawing to cover.
private const val Rim = .006f

// The prototype looks at each pixel of a flat three times, this far apart in screen pixels, and
// averages them.
private const val TapApart = .33f

// Positions are in stage dp, texture coordinates in dp from the card's top left.
internal class MirrorBodyMesh {
    private val flats = List(Flats) { MirrorFlat(it - MirrorOptics.BodyFlats) }

    // The edges between the flats, in radii. Neighbours read the same entry, so they meet to the
    // bit and no paper shows between them.
    private val edgeAcross = FloatArray(Flats + 1)
    private val edgeDepth = FloatArray(Flats + 1)

    // Where the three looks land; the mesh's own coordinates are the middle one.
    val taps = List(3) { FloatArray(Flats * 8) }

    val mesh = InkMesh(FloatArray(Flats * 8), taps[1], ShortArray(Flats * 6))

    init {
        for (edge in 0..Flats) {
            val angle = (edge - MirrorOptics.BodyFlats - .5f) * MirrorOptics.FlatAngle
            // The last edges would fall past the cylinder's side, at 90 degrees.
            val across = sin(angle.coerceIn(-HalfTurn, HalfTurn))
            val u = across.coerceIn(Rim - 1f, 1f - Rim)
            edgeAcross[edge] = u
            edgeDepth[edge] = if (u == across) cos(angle) else sqrt(1f - u * u)
        }
        for (n in 0 until Flats) quad(mesh.indices, n * 6, n * 4)
    }

    // r is the radius as drawn, ringRadius the one the ring's focus is measured by, and pixel one
    // screen pixel in dp.
    fun shape(foot: Offset, r: Float, ring: Offset, ringRadius: Float, card: Offset, pixel: Float) {
        val top = foot.y - MirrorOptics.Height * r
        for (n in 0 until Flats) {
            val flat = flats[n]
            val width = flat.u1 - flat.u0
            // Looking up short of each edge keeps filtering from pulling in a decoy pleat.
            val inset = min(.45f, .45f * pixel / max(r * width, 1e-3f)) * width
            val base = lookupBase(flat.index, foot, ring, ringRadius)
            for (corner in 0 until 4) {
                val edge = n + (corner and 1)
                val y =
                    if (corner < 2) top
                    else foot.y + r * (MirrorOptics.Squash * edgeDepth[edge] - Rim)
                val at = (n * 4 + corner) * 2
                mesh.positions[at] = foot.x + r * edgeAcross[edge]
                mesh.positions[at + 1] = y
                val u = edgeAcross[edge].coerceIn(flat.u0 + inset, flat.u1 - inset)
                for (tap in taps.indices) {
                    val shifted = u + (tap - 1) * TapApart * pixel / max(r, 1e-3f)
                    val across = shifted.coerceIn(flat.u0, flat.u1)
                    val seen = base + flat.toPage(across, y - foot.y, r) - card
                    taps[tap][at] = seen.x
                    taps[tap][at + 1] = seen.y
                }
            }
        }
    }
}

private val HalfTurn = (PI / 2).toFloat()

// Two triangles for the corners top left, top right, bottom left and bottom right.
private fun quad(indices: ShortArray, at: Int, first: Int) {
    for (i in QuadCorners.indices) indices[at + i] = (first + QuadCorners[i]).toShort()
}

private val QuadCorners = intArrayOf(0, 1, 2, 1, 3, 2)

private const val FanSteps = 60
private const val SoftSteps = 6
internal const val FanEdge = .1f

// Wedges from a ring's foot, clockwise from its near side. solid goes as far as shape's turn, and
// each of soft is one step of the edge ahead of it. A position is its own texture coordinate.
internal class MirrorFanMesh {
    val positions = FloatArray((FanSteps + SoftSteps + 2) * 2)
    val solid = ShortArray(FanSteps * 3)
    val soft = List(SoftSteps) { ShortArray(3) }

    init {
        for (n in 0 until FanSteps) wedge(solid, n * 3, n)
        soft.forEachIndexed { n, wedge -> wedge(wedge, 0, FanSteps + n) }
    }

    fun shape(foot: Offset, reach: Float, squash: Float, turn: Float) {
        positions[0] = foot.x
        positions[1] = foot.y
        for (n in 0..FanSteps + SoftSteps) {
            val ahead = max(0, n - FanSteps) * FanEdge / SoftSteps
            val part = min(1f, n / FanSteps.toFloat())
            val angle = ((turn + ahead).coerceIn(0f, 1f) * part * 4f + 1f) * HalfTurn
            positions[n * 2 + 2] = foot.x + reach * cos(angle)
            positions[n * 2 + 3] = foot.y + reach * squash * sin(angle)
        }
    }

    private fun wedge(indices: ShortArray, at: Int, step: Int) {
        indices[at] = 0
        indices[at + 1] = (step + 1).toShort()
        indices[at + 2] = (step + 2).toShort()
    }
}

private const val SheenColumns = 46
internal const val SheenStops = 11
internal const val SheenRows = 4

// The glint's band down the mirror's side, between the two machined bands. Its texture is a stop of
// light a pixel across, and down it nothing, full, full and nothing, so the first and last rows of
// the mesh, one screen pixel high, soften its edges.
internal class MirrorSheenMesh {
    val mesh =
        InkMesh(
            FloatArray(SheenColumns * SheenRows * 2),
            FloatArray(SheenColumns * SheenRows * 2),
            ShortArray((SheenColumns - 1) * (SheenRows - 1) * 6),
        )

    init {
        var at = 0
        for (column in 0 until SheenColumns - 1) {
            for (row in 0 until SheenRows - 1) {
                val first = column * SheenRows + row
                val corners = intArrayOf(first, first + 1, first + SheenRows, first + SheenRows + 1)
                for (n in QuadCorners) mesh.indices[at++] = corners[n].toShort()
            }
        }
    }

    fun shape(foot: Offset, r: Float, glint: Float, pixel: Float) {
        val top = foot.y - .945f * MirrorOptics.Height * r
        val bottom = foot.y - .03f * MirrorOptics.Height * r
        val soft = min(pixel, bottom - top) / 2f
        for (column in 0 until SheenColumns) {
            val angle = (column * 2f / (SheenColumns - 1) - 1f) * HalfTurn
            val u = sin(angle)
            val deep = MirrorOptics.Squash * r * cos(angle)
            for (row in 0 until SheenRows) {
                val at = (column * SheenRows + row) * 2
                val edge = if (row < 2) top else bottom
                mesh.positions[at] = foot.x + r * u
                mesh.positions[at + 1] = edge + deep + if (row % 2 == 0) -soft else soft
                mesh.texCoords[at] = (u - glint) * (SheenStops - 1) / SheenWidth + SheenStops / 2f
                mesh.texCoords[at + 1] = row + .5f
            }
        }
    }
}

// In radii, from the first stop to the last.
private const val SheenWidth = .45f

private const val Rows = 13
private const val Strips = 2 * MirrorOptics.InkFlats + 1

internal fun rowProgress(hide: Float, account: Int): Float =
    (hide * 1.16f - account * .08f).coerceIn(0f, 1f)

internal fun inkGrowth(row: Float): Float = smoothstep(.3f, 1f, row)

internal const val Pitch = .0372f

// Android 12's software canvas skips a triangle that has no area in its texture, and the resting
// page is baked with it. So a strip's two sides differ by at least this much in line width, and the
// brush takes a width this small for none.
internal const val HatchLean = .002f

// Positions are in dp from the card's top left. Texture coordinates are dp from the top left of the
// text block: the account's for flats, the decoy's for pleats. lines holds each vertex's own hatch:
// its width, and how many hatch pitches down it is.
//
// With an overlap, in radii, the mesh is instead the slivers just past each flat's two edges. The
// mirror samples a little inside an edge, and filtering there would otherwise take in the paper or
// the decoy next to it.
internal class MirrorInkMesh(private val seed: Int, private val overlap: Float = 0f) {
    private val columns: List<Column> = buildList {
        for (i in -MirrorOptics.InkFlats..MirrorOptics.InkFlats) {
            if (overlap > 0f) {
                add(Column(asin(sin(edge(i)) - overlap), i, i))
                add(Column(edge(i), i, i))
                add(Column(edge(i + 1), i, i))
                add(Column(asin(sin(edge(i + 1)) + overlap), i, i))
            } else {
                add(Column(edge(i), i, i))
                add(Column(edge(i + 1), i, i))
            }
        }
        if (overlap > 0f) return@buildList
        for (i in -MirrorOptics.InkFlats until MirrorOptics.InkFlats) {
            val cell = i + MirrorOptics.InkFlats + 1
            val angle = edge(i + 1)
            val first = slice(cell * 2)
            val second = slice(cell * 2 + 1)
            add(Column(angle, i, i, first))
            add(Column(angle, i, i + 1, first + Slice))
            add(Column(angle, i, i + 1, second))
            add(Column(angle, i + 1, i + 1, second + Slice))
        }
    }

    val mesh: InkMesh
    val lines: FloatArray
    val flats: ShortArray
    val pleats: ShortArray

    private var texturedFor = 0f

    init {
        val vertices = columns.size * Rows
        val pairs = columns.size / 2
        val indices = ShortArray(pairs * (Rows - 1) * 6)
        var at = 0
        for (pair in 0 until pairs) {
            for (row in 0 until Rows - 1) {
                val corner = pair * Rows * 2 + row * 2
                quad(indices, at, corner)
                at += 6
            }
        }
        mesh = InkMesh(FloatArray(vertices * 2), FloatArray(vertices * 2), indices)
        lines = FloatArray(vertices * 2)
        val strips = if (overlap > 0f) indices.size else Strips * (Rows - 1) * 6
        flats = indices.copyOf(strips)
        pleats = indices.copyOfRange(strips, indices.size)
    }

    // hide runs from the list, 0, to the rings, 1.
    fun shape(layout: MirrorLayout, account: Int, hide: Float) {
        val r = layout.r
        if (texturedFor != r) texture(r)
        val m = rowProgress(hide, account)
        val g = inkGrowth(m)
        val foot = layout.rings[account] - layout.card.topLeft
        val scale = layout.textScale
        val rowX = 20f + MirrorOptics.HalfWidth * r * scale
        val rowY =
            layout.rowHeight * (account + .5f) -
                (MirrorOptics.BlockTop + MirrorOptics.BlockBottom) / 2f * r * scale
        val fallen = smoothstep(0f, .62f, m)
        val positions = mesh.positions
        for (pair in 0 until columns.size / 2) {
            for (side in 0..1) {
                val column = columns[pair * 2 + side]
                val facing = (column.from + column.to) / 2f * MirrorOptics.FlatAngle
                for (row in 0 until Rows) {
                    val at = vertex(pair, row, side)
                    val y = height(row) * r
                    // A pleat's middle is halfway between its two sides, as it is when it is flat.
                    val from = place(column.angle, column.from, y, r, m, foot)
                    val to =
                        if (column.to == column.from) from
                        else place(column.angle, column.to, y, r, m, foot)
                    val fallenTo = (from + to) / 2f
                    val listX = rowX + sin(column.angle) * r * scale
                    val listY = rowY + y * scale
                    positions[at] = listX + (fallenTo.x - listX) * fallen
                    positions[at + 1] = listY + (fallenTo.y - listY) * fallen
                    val down = y / (r * Pitch)
                    val width = hatchWidth(facing, height(row), down) * g
                    val beside = if (side == 0) Float.NaN else lines[at - 2]
                    val lean = HatchLean * g
                    lines[at] = if (abs(width - beside) < lean) beside + lean else width
                    lines[at + 1] = down
                }
            }
        }
    }

    private fun hatchWidth(facing: Float, height: Float, down: Float): Float {
        val line = down - .5f
        val wave = sin(facing * 11f + line * .55f) * sin(facing * 11f - line * .55f)
        val middle = smoothstep(-.33f, -.24f, height) * (1f - smoothstep(.08f, .17f, height))
        val ends = 1f - smoothstep(.80f, 1.02f, abs(facing) / MirrorOptics.InkSpread)
        val top = smoothstep(MirrorOptics.InkTop, MirrorOptics.InkTop + .07f, height)
        val foot = 1f - smoothstep(MirrorOptics.InkBottom - .07f, MirrorOptics.InkBottom, height)
        return (.30f + .13f * wave) * (.5f + .5f * middle) * ends * top * foot
    }

    private fun place(angle: Float, flat: Int, y: Float, r: Float, m: Float, foot: Offset): Offset {
        val facing = flat * MirrorOptics.FlatAngle
        val h = max(0f, r * cos(angle) - y / MirrorOptics.Squash)
        val late = .06f * abs(facing / MirrorOptics.InkSpread) * (1f - m)
        val fall = smoothstep(.2f, 1f, m - late) * HalfTurn
        val standing = cos(fall) * h
        val lying = sin(fall) * h
        return Offset(
            foot.x + r * sin(angle) + lying * sin(2 * facing),
            foot.y + MirrorOptics.Squash * (r * cos(angle) - standing + lying * cos(2 * facing)),
        )
    }

    private fun texture(r: Float) {
        texturedFor = r
        val half = MirrorOptics.HalfWidth * r
        for (n in columns.indices) {
            val column = columns[n]
            for (row in 0 until Rows) {
                val at = vertex(n / 2, row, n % 2)
                mesh.texCoords[at] =
                    if (column.slice.isNaN()) sin(column.angle) * r + half
                    else column.slice * 2f * half
                mesh.texCoords[at + 1] = height(row) * r - MirrorOptics.BlockTop * r
            }
        }
    }

    private fun vertex(pair: Int, row: Int, side: Int) = ((pair * Rows + row) * 2 + side) * 2

    private fun height(row: Int): Float =
        MirrorOptics.InkTop +
            (MirrorOptics.InkBottom - MirrorOptics.InkTop) * row / (Rows - 1).toFloat()

    private fun slice(n: Int): Float {
        val x = sin(n * 127.1 + seed * 311.7) * 43758.5453
        return (.03 + .9 * (x - floor(x))).toFloat()
    }

    private fun edge(n: Int): Float = (n - .5f) * MirrorOptics.FlatAngle

    private class Column(
        val angle: Float,
        val from: Int,
        val to: Int,
        val slice: Float = Float.NaN,
    )

    private companion object {
        const val Slice = .041f
    }
}
