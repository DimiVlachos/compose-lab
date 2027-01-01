package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal const val FeltBit = 1

internal fun cardBit(card: Int): Int = 2 shl card

private const val FlatOcclusion = .75f
private const val FlatRise = 1.05f
private const val HairsOut = 6.5f
private const val SeamHalf = .6f
private const val UnderCard = -10f

// The quads of one picture drawn in one call. The arrays are exactly as long as their quads: Skia
// draws the whole of them.
internal class KnitQuads(val quads: Int) {
    val corners = FloatArray(quads * 8)
    val inSprite = FloatArray(quads * 8)
    val colors = IntArray(quads * 4)
    val order = ShortArray(quads * 6)

    init {
        for (quad in 0 until quads) {
            val corner = quad * 4
            val at = quad * 6
            order[at] = corner.toShort()
            order[at + 1] = (corner + 1).toShort()
            order[at + 2] = (corner + 2).toShort()
            order[at + 3] = corner.toShort()
            order[at + 4] = (corner + 2).toShort()
            order[at + 5] = (corner + 3).toShort()
        }
    }

    fun pictureAt(quad: Int, left: Float, top: Float, right: Float, bottom: Float) {
        val at = quad * 8
        inSprite[at] = left
        inSprite[at + 1] = top
        inSprite[at + 2] = right
        inSprite[at + 3] = top
        inSprite[at + 4] = right
        inSprite[at + 5] = bottom
        inSprite[at + 6] = left
        inSprite[at + 7] = bottom
    }

    fun corner(quad: Int, corner: Int, x: Float, y: Float, color: Int) {
        val at = quad * 8 + corner * 2
        corners[at] = x
        corners[at + 1] = y
        colors[quad * 4 + corner] = color
    }
}

// A yarn's colour lit, as ARGB. Where a channel would pass full, all three are held back
// together, so cream keeps its hue.
internal fun knitTint(red: Float, green: Float, blue: Float, brightness: Float): Int {
    val most = max(red, max(green, blue))
    val by = if (most * brightness > 255f) 255f / most else brightness
    return 0xFF000000.toInt() or
        ((red * by + .5f).toInt() shl 16) or
        ((green * by + .5f).toInt() shl 8) or
        (blue * by + .5f).toInt()
}

private class Relief(private val corner: Float, private val rise: Float, private val edge: Float) {
    var centreX = 0f
    var centreY = 0f
    private var halfWidth = 0f
    private var halfHeight = 0f

    fun place(layout: KnitLayout, column: Float, row: Float, width: Float, height: Float): Relief {
        centreX = (column + width / 2) * layout.stitchWidth
        centreY = (row + height / 2) * layout.stitchHeight
        halfWidth = width / 2 * layout.stitchWidth
        halfHeight = height / 2 * layout.stitchHeight
        return this
    }

    val reachX: Float
        get() = halfWidth + edge

    val reachY: Float
        get() = halfHeight + edge

    fun at(x: Float, y: Float): Float {
        val qx = abs(x - centreX) - halfWidth + corner
        val qy = abs(y - centreY) - halfHeight + corner
        if (qx > corner + edge || qy > corner + edge) return 0f
        val outside = if (qx > 0f && qy > 0f) hypot(qx, qy) else max(max(qx, qy), 0f)
        val distance = outside + min(max(qx, qy), 0f) - corner
        return rise * (1 - smooth(-edge, edge * .35f, distance))
    }
}

// Value noise, so no row of stitches lies ruler straight.
private fun wobble(x: Double, y: Double): Float {
    fun hash(a: Double, b: Double): Double {
        val v = sin(a * 127.1 + b * 311.7) * 43758.5
        return v - floor(v)
    }
    val i = floor(x)
    val j = floor(y)
    var a = x - i
    var b = y - j
    a = a * a * (3 - 2 * a)
    b = b * b * (3 - 2 * b)
    val top = hash(i, j) + (hash(i + 1, j) - hash(i, j)) * a
    val bottom = hash(i, j + 1) + (hash(i + 1, j + 1) - hash(i, j + 1)) * a
    return (top + (bottom - top) * b).toFloat()
}

private class Points(
    val layout: KnitLayout,
    val card: KnitCard,
    private val shapes: CardShapes,
    private val reliefs: List<Relief>,
) {
    private val across = card.width + 1
    private val count = across * (card.height + 1)
    private val restX = FloatArray(count)
    private val restY = FloatArray(count)
    private val reliefX = FloatArray(count)
    private val reliefY = FloatArray(count)
    private val edgeX = FloatArray(count)
    private val edgeY = FloatArray(count)
    private val pool = FloatArray(count)

    // In px of the screen.
    val x = FloatArray(count)
    val y = FloatArray(count)
    val brightness = FloatArray(count)

    private val here = FloatArray(3)

    init {
        val longer = max(layout.width, layout.height)
        for (n in 0 until count) {
            val atX = materialX(n)
            val atY = materialY(n)
            restX[n] = atX - (wobble(atX * .021, atY * .021) - .5f) * .16f * layout.stitchWidth
            restY[n] =
                atY - (wobble(atX * .019 + 9, atY * .019 + 9) - .5f) * .22f * layout.stitchHeight
            val distance = shapes.distance(atX, atY)
            val edge = smooth(-7f, 1f, distance)
            edgeX[n] = (shapes.distance(atX + 1, atY) - distance) * edge * .55f
            edgeY[n] = (shapes.distance(atX, atY + 1) - distance) * edge * .55f
            pool[n] =
                1.05f -
                    .2f *
                        hypot(
                            (atX - layout.width * .18f) / longer,
                            (atY - layout.height * .12f) / longer,
                        )
            shade(n)
        }
    }

    private fun materialX(n: Int) = (card.column + n % across) * layout.stitchWidth

    private fun materialY(n: Int) = (card.row + n / across) * layout.stitchHeight

    fun at(column: Int, row: Int): Int = (row - card.row) * across + column - card.column

    private fun shade(n: Int) {
        val atX = materialX(n)
        val atY = materialY(n)
        var slopeX = 0f
        var slopeY = 0f
        for (relief in reliefs) {
            slopeX += relief.at(atX + 2, atY) - relief.at(atX - 2, atY)
            slopeY += relief.at(atX, atY + 2) - relief.at(atX, atY - 2)
        }
        reliefX[n] = slopeX / 4
        reliefY[n] = slopeY / 4
    }

    fun reshade(fromX: Float, toX: Float, centreY: Float, reachX: Float, reachY: Float) {
        val left = min(fromX, toX) - reachX - 2
        val right = max(fromX, toX) + reachX + 2
        for (n in 0 until count) {
            val atX = materialX(n)
            if (atX < left || atX > right) continue
            if (abs(materialY(n) - centreY) > reachY + 2) continue
            shade(n)
        }
    }

    fun move(cloth: KnitCloth, density: Float, lightX: Float, lightY: Float, lightZ: Float) {
        val flat = flatLight(FlatRise, FlatOcclusion)
        for (n in 0 until count) {
            val atX = materialX(n)
            val atY = materialY(n)
            var slopeX = reliefX[n]
            var slopeY = reliefY[n]
            var offX = 0f
            var offY = 0f
            var sunk = 0f
            if (cloth.stirs(atX, atY)) {
                cloth.smoothed(atX, atY, here)
                offX = here[0]
                offY = here[1]
                sunk = here[2]
                slopeX += (cloth.smoothedDepth(atX + 3, atY) - sunk) / 3
                slopeY += (cloth.smoothedDepth(atX, atY + 3) - sunk) / 3
            }
            x[n] = (restX[n] + offX) * density
            y[n] = (restY[n] + offY) * density
            val light =
                lit(
                    -slopeX * 1.1f + edgeX[n],
                    -slopeY * 1.1f + edgeY[n],
                    FlatRise,
                    lightX,
                    lightY,
                    lightZ,
                    FlatOcclusion,
                )
            brightness[n] = sqrt(light / flat * pool[n] * (1 + sunk.coerceIn(-10f, 0f) * .022f))
        }
    }
}

internal class KnitCardMesh(
    private val layout: KnitLayout,
    private val card: KnitCard,
    private val stitches: KnitStitches,
    private val atlas: KnitAtlas,
    private val shapes: CardShapes,
) {
    private val slider = Relief(18f, 5.5f, 13f)
    private val knobs = List(2) { Relief(14f, 5f, 11f) }
    private val patch = Relief(16f, 3.2f, 10f)
    private val cardIndex = layout.cards.indexOf(card)
    private val moving: Relief? =
        when (cardIndex) {
            1 -> slider
            2 -> knobs[0]
            3 -> knobs[1]
            4 -> patch
            else -> null
        }
    private var movingAt = Float.NaN
    private lateinit var points: Points

    private val present: IntArray = buildList {
        for (row in card.row until card.row + card.height) {
            for (column in card.column until card.column + card.width) {
                val i = row * layout.columns + column
                if (stitches.shown[i] != NoStitch) add(i)
            }
        }
    }
        .toIntArray()
    private val seams: IntArray =
        present
            .filter {
                val up = it - layout.columns
                up >= 0 &&
                    stitches.shown[up] != NoStitch &&
                    stitches.ribbed[it] != stitches.ribbed[up]
            }
            .toIntArray()
    private val hairs = 2 * card.width + 2 * card.height

    val stitchQuadsFrom = hairs + seams.size
    val quads = KnitQuads(stitchQuadsFrom + present.size)

    private val yarn = FloatArray(3)

    init {
        var quad = 0
        fun hair(at: Int, strip: Int) {
            val top = atlas.fuzzTop(strip)
            quads.pictureAt(
                quad++,
                atlas.fuzzLeft(at),
                top + .5f,
                atlas.fuzzLeft(at) + atlas.fuzzWidth,
                top + atlas.fuzzHeight - .5f,
            )
        }
        for (c in card.column until card.column + card.width) {
            hair(c, 0)
            hair(c + 7, 0)
        }
        for (r in card.row until card.row + card.height) {
            hair(r, 1)
            hair(r + 11, 1)
        }
        for (i in seams.indices) {
            quads.pictureAt(quad++, atlas.whiteX, atlas.whiteY, atlas.whiteX, atlas.whiteY)
        }
        for (i in present) {
            val left = atlas.spriteLeft(i % layout.columns, stitches.ribbed[i])
            val top = atlas.spriteTop(i / layout.columns)
            quads.pictureAt(
                quad++,
                left,
                top,
                left + atlas.spriteWidth,
                top + atlas.spriteHeight,
            )
        }
    }

    fun follow(thumb: Float, music: Float, fireplace: Float, scene: Float): Boolean {
        val shape = moving ?: return false
        val to =
            when (cardIndex) {
                1 -> thumb
                2 -> music
                3 -> fireplace
                else -> scene
            }
        if (to == movingAt) return false
        val before = if (movingAt.isNaN()) null else shape.centreX
        movingAt = to
        when (cardIndex) {
            1 ->
                shape.place(
                    layout,
                    layout.thumbColumn(to) - 2,
                    layout.slider.row.toFloat(),
                    5f,
                    layout.slider.height.toFloat(),
                )
            2,
            3 -> {
                val track = layout.switches[cardIndex - 2].track
                shape.place(
                    layout,
                    track.column + 1 + to * (track.width - 6),
                    track.row + 1f,
                    4f,
                    5f,
                )
            }
            else -> {
                val first = layout.scenes[0]
                val spacing = layout.scenes[1].column - first.column
                shape.place(
                    layout,
                    first.column + to * spacing,
                    first.row.toFloat(),
                    first.width.toFloat(),
                    first.height.toFloat(),
                )
            }
        }
        if (before != null) {
            points.reshade(before, shape.centreX, shape.centreY, shape.reachX, shape.reachY)
        }
        return true
    }

    private fun reliefs(): List<Relief> = buildList {
        fun still(corner: Float, rise: Float, edge: Float, box: KnitBox) =
            Relief(corner, rise, edge)
                .place(
                    layout,
                    box.column.toFloat(),
                    box.row.toFloat(),
                    box.width.toFloat(),
                    box.height.toFloat(),
                )
        when (cardIndex) {
            0 -> {
                add(still(24f, 3.6f, 13f, layout.plus))
                add(still(24f, 3.6f, 13f, layout.minus))
            }
            1 ->
                add(
                    Relief(13f, -2.2f, 6f)
                        .place(
                            layout,
                            layout.slider.column.toFloat(),
                            layout.slider.row + 1f,
                            layout.slider.width.toFloat(),
                            layout.slider.height - 2f,
                        ),
                )
            2,
            3 -> add(still(19f, -2.2f, 6f, layout.switches[cardIndex - 2].track))
            else -> Unit
        }
        moving?.let(::add)
        add(
            Relief(4f, 1.6f, 7f)
                .place(
                    layout,
                    card.column.toFloat(),
                    card.row + card.rib + .3f,
                    card.width.toFloat(),
                    card.height - 2 * card.rib - .6f,
                ),
        )
    }

    fun lay() {
        if (!::points.isInitialized) points = Points(layout, card, shapes, reliefs())
    }

    fun write(cloth: KnitCloth, palette: IntArray, lightX: Float, lightY: Float, lightZ: Float) {
        lay()
        points.move(cloth, atlas.density, lightX, lightY, lightZ)
        var quad = writeHairs(palette)
        quad = writeSeams(palette, quad)
        writeStitches(palette, quad)
    }

    private fun writeHairs(palette: IntArray): Int {
        var quad = 0
        val columns = layout.columns
        val top = card.row
        val bottom = card.row + card.height
        for (c in card.column until card.column + card.width) {
            val head = points.at(c, top)
            hair(palette, quad++, head, points.at(c + 1, top), 0, -1, (top + 1) * columns + c)
            val foot = points.at(c, bottom)
            hair(palette, quad++, foot, points.at(c + 1, bottom), 0, 1, (bottom - 2) * columns + c)
        }
        val left = card.column
        val right = card.column + card.width
        for (r in top until bottom) {
            val row = r.coerceIn(top + 1, bottom - 2) * columns
            val near = points.at(left, r)
            hair(palette, quad++, near, points.at(left, r + 1), -1, 0, row + left)
            val far = points.at(right, r)
            hair(palette, quad++, far, points.at(right, r + 1), 1, 0, row + right - 1)
        }
        return quad
    }

    private fun hair(
        palette: IntArray,
        quad: Int,
        a: Int,
        b: Int,
        dx: Int,
        dy: Int,
        cell: Int,
    ) {
        val out = HairsOut * atlas.density
        blend(palette, cell, .5f)
        val color = knitTint(yarn[0], yarn[1], yarn[2], .95f)
        val ax = points.x[a]
        val ay = points.y[a]
        val bx = points.x[b]
        val by = points.y[b]
        quads.corner(quad, 0, ax, ay, color)
        quads.corner(quad, 1, bx, by, color)
        quads.corner(quad, 2, bx + dx * out, by + dy * out, color)
        quads.corner(quad, 3, ax + dx * out, ay + dy * out, color)
    }

    // Where a ribbed row meets a plain one their stitches do not interlock, so dark yarn lies
    // under the seam.
    private fun writeSeams(palette: IntArray, from: Int): Int {
        var quad = from
        val half = layout.stitchHeight * SeamHalf * atlas.density
        for (i in seams) {
            val column = i % layout.columns
            val row = i / layout.columns
            val a = points.at(column, row)
            val b = points.at(column + 1, row)
            blend(palette, i, .5f)
            val color = knitTint(yarn[0], yarn[1], yarn[2], points.brightness[a] * .6f)
            quads.corner(quad, 0, points.x[a], points.y[a] - half, color)
            quads.corner(quad, 1, points.x[b], points.y[b] - half, color)
            quads.corner(quad, 2, points.x[b], points.y[b] + half, color)
            quads.corner(quad, 3, points.x[a], points.y[a] + half, color)
            quad++
        }
        return quad
    }

    private fun writeStitches(palette: IntArray, from: Int) {
        var quad = from
        val head = -SpriteAbove
        val foot = SpriteRows - SpriteAbove
        for (i in present) {
            val column = i % layout.columns
            val row = i / layout.columns
            val a = points.at(column, row)
            val b = points.at(column + 1, row)
            val d = points.at(column, row + 1)
            val e = points.at(column + 1, row + 1)
            // A stitch at rest is one colour from end to end.
            val knitting = stitches.progress[i] < 1f
            if (!knitting) blend(palette, i, 0f)
            corner(palette, quad, 0, i, 0f, knitting, a, d, head, a)
            corner(palette, quad, 1, i, 1f, knitting, b, e, head, b)
            corner(palette, quad, 2, i, .6f, knitting, b, e, foot, e)
            corner(palette, quad, 3, i, .4f, knitting, a, d, foot, d)
            quad++
        }
    }

    private fun corner(
        palette: IntArray,
        quad: Int,
        corner: Int,
        stitch: Int,
        along: Float,
        knitting: Boolean,
        top: Int,
        bottom: Int,
        part: Float,
        lightAt: Int,
    ) {
        if (knitting) blend(palette, stitch, along)
        quads.corner(
            quad,
            corner,
            mixed(points.x[top], points.x[bottom], part),
            mixed(points.y[top], points.y[bottom], part),
            knitTint(yarn[0], yarn[1], yarn[2], points.brightness[lightAt] * SpriteHeadroom),
        )
    }

    // along runs from 0 at the left end of the stitch to 1 at its right.
    private fun blend(palette: IntArray, stitch: Int, along: Float) {
        val progress = stitches.progress[stitch]
        val to = palette[stitches.shown[stitch]]
        val from = if (progress >= 1f) to else palette[stitches.old[stitch]]
        val part =
            if (progress >= 1f) 1f else smooth(along - .3f, along + .3f, progress * 1.6f - .3f)
        yarn[0] = mixed((from shr 16 and 0xFF).toFloat(), (to shr 16 and 0xFF).toFloat(), part)
        yarn[1] = mixed((from shr 8 and 0xFF).toFloat(), (to shr 8 and 0xFF).toFloat(), part)
        yarn[2] = mixed((from and 0xFF).toFloat(), (to and 0xFF).toFloat(), part)
    }
}

// The felt as a coarse mesh, without the squares wholly under a card, which the wool would only
// paint over.
internal class KnitFeltMesh(
    layout: KnitLayout,
    shapes: CardShapes,
    private val density: Float,
    private val reach: FeltReach,
) {
    private val across = ceil((layout.width + reach.left + reach.right) / KnitGap).toInt()
    private val down = ceil((layout.height + reach.top + reach.bottom) / KnitGap).toInt()
    private val x = FloatArray((across + 1) * (down + 1))
    private val y = FloatArray(x.size)
    private val squares: IntArray = buildList {
        for (j in 0 until down) {
            for (i in 0 until across) {
                fun under(a: Int, b: Int) =
                    shapes.distance(a * KnitGap - reach.left, b * KnitGap - reach.top) < UnderCard
                if (!(under(i, j) && under(i + 1, j) && under(i, j + 1) && under(i + 1, j + 1))) {
                    add(j * (across + 1) + i)
                }
            }
        }
    }
        .toIntArray()
    val quads = KnitQuads(squares.size)
    private val here = FloatArray(3)

    init {
        quads.colors.fill(-1)
        squares.forEachIndexed { quad, n ->
            val left = (n % (across + 1)) * KnitGap * FeltPerDp
            val top = (n / (across + 1)) * KnitGap * FeltPerDp
            val side = KnitGap * FeltPerDp
            quads.pictureAt(quad, left, top, left + side, top + side)
        }
    }

    fun write(cloth: KnitCloth) {
        for (n in x.indices) {
            val atX = (n % (across + 1)) * KnitGap - reach.left
            val atY = (n / (across + 1)) * KnitGap - reach.top
            if (cloth.stirs(atX, atY)) {
                cloth.smoothed(atX, atY, here)
                x[n] = (atX + here[0]) * density
                y[n] = (atY + here[1]) * density
            } else {
                x[n] = atX * density
                y[n] = atY * density
            }
        }
        squares.forEachIndexed { quad, n ->
            val below = n + across + 1
            quads.corner(quad, 0, x[n], y[n], -1)
            quads.corner(quad, 1, x[n + 1], y[n + 1], -1)
            quads.corner(quad, 2, x[below + 1], y[below + 1], -1)
            quads.corner(quad, 3, x[below], y[below], -1)
        }
    }
}
