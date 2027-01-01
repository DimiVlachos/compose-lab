@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.CornersPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.IndicesPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Inline on purpose: a JIT-only phone can leave small functions in hot loops interpreted.

private const val QuadFloats = CornersPerQuad * 2
// Above 1 because creases grow faster than the air leaves.
private const val CreaseGrowth = 1.6f
private const val Half = PufferStitchSpan / 2
private const val SeekHalo = 2.5f
private const val Pi = PI.toFloat()

private inline fun alphaByte(alpha: Float): Int = (alpha * 255f + .5f).toInt()

private inline fun channel(v: Float): Int {
    val i = (v * 255f + .5f).toInt()
    return if (i > 255) 255 else i
}

private inline fun opaque(red: Float, green: Float, blue: Float): Int =
    (255 shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)

// Stitches are sewn to the cloth, so they draw together under a finger.
private inline fun pulled(
    x: Float,
    y: Float,
    fingers: PufferFingers,
    use: (Float, Float) -> Unit,
) {
    var px = x
    var py = y
    val weights = fingers.weight
    val strengths = fingers.strength
    val xs = fingers.x
    val ys = fingers.y
    for (f in 0 until FingerSlots) {
        val weight = weights[f]
        if (weight <= 0f) continue
        val dx = px - xs[f]
        val dy = py - ys[f]
        val pull = .13f * weight * strengths[f] * exp(-(dx * dx + dy * dy) / 1800f)
        px -= dx * pull
        py -= dy * pull
    }
    use(px, py)
}

// The 18 stitches of the play icon as they lie now, for the painter and for the cloth they pucker.
internal fun PufferPattern.playStitches(
    air: Float,
    iconAt: Float,
    fingers: PufferFingers,
    into: FloatArray,
) {
    val triangle = PufferIcons.triangle
    val bars = PufferIcons.bars
    val swell = iconScale * (1f + (air - 1f) * .22f)
    for (n in 0 until IconChambers) {
        val i = n * IconStride
        val e = easeInOut((iconAt * 1.6f - .6f * n / (IconChambers - 1)).coerceIn(0f, 1f))
        var turn = bars[i + 2] - triangle[i + 2]
        turn -= Pi * (turn / Pi).roundToInt()
        pulled(
            playX + lerp(triangle[i], bars[i], e) * swell,
            playY + (lerp(triangle[i + 1], bars[i + 1], e) - sin(e * Pi) * 2f) * swell,
            fingers,
        ) { x, y ->
            val at = n * StitchStride
            into[at] = x
            into[at + 1] = y
            into[at + 2] = triangle[i + 2] + turn * e
            into[at + 3] = lerp(5f, 6.2f, e) * iconScale
            into[at + 4] = 2.9f * iconScale
        }
    }
}

internal class PufferJacketPainter(
    maps: PufferMaps,
    colors: PufferNylonColors,
    private val atlas: SpritePen,
) {
    private val pattern = maps.pattern
    private val dark = colors === PufferNylonColors.Dark
    private val quads = pattern.quads.size / QuadStride
    private val corners = FloatArray(quads * QuadFloats)
    private val inWhole = FloatArray(corners.size)
    private val inCover = FloatArray(corners.size)
    private val chamberOf = IntArray(quads)
    private val chamberStart = IntArray(PufferChamberId.Count + 1)
    private val chamberQuads = IntArray(quads)

    val pictureTints = Array(PufferPictureCount) { IntArray(quads * CornersPerQuad) }
    private val orders = Array(PufferPictureCount) { ShortArray(quads * IndicesPerQuad) }
    private val showing = IntArray(PufferPictureCount)
    private val written = IntArray(PufferChamberId.Count * PufferPictureCount)
    private val asked = IntArray(PufferPictureCount)

    private val seams = pattern.stitches.size / StitchStride
    private val sewn =
        seams +
            pattern.seekStitches.size / StitchStride +
            (2 * PufferIcons.next.size + PufferIcons.minus.size + PufferIcons.plus.size) /
                IconStride +
            IconChambers
    private val stitchCorners = FloatArray(sewn * QuadFloats)
    private val inAtlas = FloatArray(stitchCorners.size)
    val stitchTints = IntArray(sewn * CornersPerQuad)
    private val stitchOrder = ShortArray(sewn * IndicesPerQuad)
    private val playing = FloatArray(IconChambers * StitchStride)

    private val cellCos = FloatArray(PufferAtlasAngles) { cos(it * Pi / PufferAtlasAngles) }
    private val cellSin = FloatArray(PufferAtlasAngles) { sin(it * Pi / PufferAtlasAngles) }

    // A thread takes the window's light as the cloth does, which is not linear in a colour.
    private val gain = colors.key.pow(1 / 2.2f)
    private val seekColor = thread(colors.seek)
    private val iconColor = thread(colors.icon)
    private val seekLinear = linear(colors.seek)
    private val iconLinear = linear(colors.icon)

    init {
        cut(maps.scale, pufferCoverRegion(pattern, maps.scale).top)
        for (quad in 0 until sewn) {
            order(stitchOrder, quad, quad)
        }
        val still = pattern.stitches
        val color = thread(colors.thread)
        for (i in 0 until seams) {
            val at = i * StitchStride
            stitch(
                i,
                still[at],
                still[at + 1],
                still[at + 2],
                still[at + 3],
                still[at + 4],
                PufferThread.Seam,
                color,
            )
        }
    }

    fun draw(
        canvas: Canvas,
        lit: PufferLit,
        lowIn: Float,
        highIn: FloatArray,
        pressure: FloatArray,
        shares: FloatArray,
        iconAt: Float,
        sung: Float,
        fingers: PufferFingers,
        touched: PufferTouched?,
        song: Int,
    ) {
        pictures(canvas, lit, lowIn, highIn, pressure, shares)
        touched?.draw(canvas, song, shares, dark)
        stitches(canvas, pressure, iconAt, sung, fingers)
    }

    private fun pictures(
        canvas: Canvas,
        lit: PufferLit,
        lowIn: Float,
        highIn: FloatArray,
        pressure: FloatArray,
        shares: FloatArray,
    ) {
        val base = lit.song
        var changed = 0
        for (chamber in 0 until PufferChamberId.Count) {
            ask(lit, chamber, pressure[chamber], lowIn, highIn, shares)
            val at = chamber * PufferPictureCount
            for (k in 0 until PufferPictureCount) {
                val alpha = asked[k]
                val was = written[at + k]
                if (alpha == was) continue
                if ((alpha == 0) != (was == 0)) changed = changed or (1 shl k)
                written[at + k] = alpha
                tint(k, chamber, alpha)
            }
        }
        for (k in 0 until PufferPictureCount) if (changed shr k and 1 != 0) reorder(k)
        for (level in 0 until PufferLevel.Count) {
            for (i in 0 until Songs) {
                val song = (base + i) % Songs
                val k = level * Songs + song
                if (showing[k] == 0) continue
                val picture = lit[level, song] ?: continue
                picture.pen.draw(
                    canvas,
                    corners,
                    picture.places ?: if (song == base) inWhole else inCover,
                    pictureTints[k],
                    orders[k],
                    quads,
                    null,
                )
            }
        }
    }

    private fun ask(
        lit: PufferLit,
        chamber: Int,
        air: Float,
        lowIn: Float,
        highIn: FloatArray,
        shares: FloatArray,
    ) {
        asked.fill(0)
        val base = lit.song
        var full = 1f
        if (air < 1f && lit.has(PufferLevel.Low, base, chamber)) {
            val gone = min(1f, (1f - air) / (1f - LowPressure))
            val there = if (lit.firstLow shr chamber and 1 != 0) 1f else lowIn
            full = 1f - gone.pow(CreaseGrowth) * there
        }
        // Under an opaque picture the low one is hidden, and would cost the GPU all the same.
        val low = if (alphaByte(full) < 255) 1f else 0f
        layer(PufferLevel.Low, base, chamber, shares) { low }
        layer(PufferLevel.Full, base, chamber, shares) { full }
        if (air <= 1f) return
        val high = min(1f, (air - 1f) / (HighPressure - 1f))
        layer(PufferLevel.High, base, chamber, shares) { song ->
            when {
                !lit.has(PufferLevel.High, song, chamber) -> 0f
                song == base && lit.firstHigh shr chamber and 1 != 0 -> high
                else -> high * highIn[song]
            }
        }
    }

    // The songs of the cover are laid one over the other, [base] lowest, so that each ends with
    // its own share of its [alpha].
    private inline fun layer(
        level: Int,
        base: Int,
        chamber: Int,
        shares: FloatArray,
        alpha: (song: Int) -> Float,
    ) {
        if (chamber < PufferChamberId.Sky || chamber >= PufferChamberId.Label) {
            asked[level * Songs + base] = alphaByte(alpha(base))
            return
        }
        val cover = (chamber - PufferChamberId.Sky) * Songs
        var left = 1f
        for (i in Songs - 1 downTo 0) {
            val song = (base + i) % Songs
            val own = alpha(song) * shares[cover + song]
            if (own <= 0f) continue
            asked[level * Songs + song] = if (left > 1e-4f) alphaByte(min(1f, own / left)) else 0
            left -= own
        }
    }

    private fun tint(picture: Int, chamber: Int, alpha: Int) {
        val color = (alpha shl 24) or 0xFFFFFF
        val tints = pictureTints[picture]
        for (i in chamberStart[chamber] until chamberStart[chamber + 1]) {
            val corner = chamberQuads[i] * CornersPerQuad
            tints.fill(color, corner, corner + CornersPerQuad)
        }
    }

    // A quad left out draws nothing, so it costs the GPU nothing; past the last one every
    // triangle is empty.
    private fun reorder(picture: Int) {
        val order = orders[picture]
        var shown = 0
        for (quad in 0 until quads) {
            if (written[chamberOf[quad] * PufferPictureCount + picture] == 0) continue
            order(order, shown++, quad)
        }
        if (showing[picture] > shown) {
            order.fill(0, shown * IndicesPerQuad, showing[picture] * IndicesPerQuad)
        }
        showing[picture] = shown
    }

    private fun order(into: ShortArray, slot: Int, quad: Int) {
        val at = slot * IndicesPerQuad
        val corner = quad * CornersPerQuad
        into[at] = corner.toShort()
        into[at + 1] = (corner + 1).toShort()
        into[at + 2] = (corner + 2).toShort()
        into[at + 3] = corner.toShort()
        into[at + 4] = (corner + 2).toShort()
        into[at + 5] = (corner + 3).toShort()
    }

    private fun cut(scale: Float, coverTop: Int) {
        val all = pattern.quads
        for (quad in 0 until quads) {
            val at = quad * QuadStride
            val x0 = all[at]
            val x1 = all[at + 1]
            chamberOf[quad] = all[at + 6].toInt()
            chamberStart[chamberOf[quad] + 1]++
            corner(quad * QuadFloats, x0, all[at + 2], scale, coverTop)
            corner(quad * QuadFloats + 2, x1, all[at + 3], scale, coverTop)
            corner(quad * QuadFloats + 4, x1, all[at + 5], scale, coverTop)
            corner(quad * QuadFloats + 6, x0, all[at + 4], scale, coverTop)
        }
        for (chamber in 0 until PufferChamberId.Count) {
            chamberStart[chamber + 1] += chamberStart[chamber]
        }
        val next = chamberStart.copyOf()
        for (quad in 0 until quads) chamberQuads[next[chamberOf[quad]]++] = quad
    }

    private fun corner(at: Int, x: Float, y: Float, scale: Float, coverTop: Int) {
        corners[at] = x
        corners[at + 1] = y
        inWhole[at] = x * scale
        inWhole[at + 1] = y * scale
        inCover[at] = x * scale
        inCover[at + 1] = y * scale - coverTop
    }

    private fun stitches(
        canvas: Canvas,
        pressure: FloatArray,
        iconAt: Float,
        sung: Float,
        fingers: PufferFingers,
    ) {
        var at = seekLine(seams, sung)
        val scale = pattern.iconScale
        at =
            icon(
                at,
                PufferChamberId.Previous,
                PufferIcons.next,
                -1f,
                scale,
                4.7f,
                2.5f,
                pressure,
                fingers,
            )
        at =
            icon(
                at,
                PufferChamberId.Next,
                PufferIcons.next,
                1f,
                scale,
                4.7f,
                2.5f,
                pressure,
                fingers,
            )
        at =
            icon(
                at,
                PufferChamberId.VolumeDown,
                PufferIcons.minus,
                1f,
                1f,
                5.6f,
                2.3f,
                pressure,
                fingers,
            )
        at =
            icon(
                at,
                PufferChamberId.VolumeUp,
                PufferIcons.plus,
                1f,
                1f,
                5.4f,
                2.3f,
                pressure,
                fingers,
            )
        play(at, pressure[PufferChamberId.Play], iconAt, fingers)
        atlas.draw(canvas, stitchCorners, inAtlas, stitchTints, stitchOrder, sewn, null)
    }

    private fun seekLine(from: Int, sung: Float): Int {
        val stitches = pattern.seekStitches
        val reached = lerp(pattern.seekStart, pattern.seekEnd, sung.coerceIn(0f, 1f))
        var at = from
        for (i in stitches.indices step StitchStride) {
            val x = stitches[i]
            val t = ((reached + SeekHalo - x) / (2 * SeekHalo)).coerceIn(0f, 1f)
            val past = t * t * (3f - 2f * t)
            val width = lerp(1.9f, 2.9f, past)
            val color = if (past <= 0f) seekColor else if (past >= 1f) iconColor else between(past)
            stitch(
                at++,
                x,
                stitches[i + 1],
                stitches[i + 2],
                stitches[i + 3],
                width,
                if (width < 2.6f) PufferThread.Seek else PufferThread.Thick,
                color,
            )
        }
        return at
    }

    private fun icon(
        from: Int,
        chamber: Int,
        places: FloatArray,
        flip: Float,
        grow: Float,
        long: Float,
        width: Float,
        pressure: FloatArray,
        fingers: PufferFingers,
    ): Int {
        val x = pattern.centres[chamber * 2]
        val y = pattern.centres[chamber * 2 + 1]
        val swell = grow * (1f + (pressure[chamber] - 1f) * .22f)
        var at = from
        for (i in places.indices step IconStride) {
            drawn(
                at++,
                x + places[i] * flip * swell,
                y + places[i + 1] * swell,
                if (flip < 0f) Pi - places[i + 2] else places[i + 2],
                long * grow,
                width,
                fingers,
            )
        }
        return at
    }

    private fun play(from: Int, air: Float, iconAt: Float, fingers: PufferFingers) {
        pattern.playStitches(air, iconAt, fingers, playing)
        for (n in 0 until IconChambers) {
            val i = n * StitchStride
            stitch(
                from + n,
                playing[i],
                playing[i + 1],
                playing[i + 2],
                playing[i + 3],
                playing[i + 4],
                PufferThread.Thick,
                iconColor,
            )
        }
    }

    private fun drawn(
        at: Int,
        x: Float,
        y: Float,
        angle: Float,
        length: Float,
        width: Float,
        fingers: PufferFingers,
    ) {
        pulled(x, y, fingers) { px, py ->
            stitch(at, px, py, angle, length, width, PufferThread.Thick, iconColor)
        }
    }

    private fun stitch(
        at: Int,
        x: Float,
        y: Float,
        angle: Float,
        length: Float,
        width: Float,
        thread: Int,
        color: Int,
    ) {
        var turned = angle % Pi
        if (turned < 0f) turned += Pi
        val step = (turned / Pi * PufferAtlasAngles + .5f).toInt()
        val cell = step % PufferAtlasAngles
        val rest = turned - step * Pi / PufferAtlasAngles
        val ca = cos(rest)
        val sa = sin(rest)
        val cb = cellCos[cell]
        val sb = cellSin[cell]
        val along = length / PufferThread.length[thread]
        val across = width / PufferThread.width[thread]
        val u = (cell * PufferAtlasCell).toFloat()
        val v = (thread * PufferAtlasCell).toFloat()
        val far = PufferAtlasCell.toFloat()
        val o = at * QuadFloats
        vertex(o, x, y, -Half, -Half, cb, sb, ca, sa, along, across, u, v)
        vertex(o + 2, x, y, Half, -Half, cb, sb, ca, sa, along, across, u + far, v)
        vertex(o + 4, x, y, Half, Half, cb, sb, ca, sa, along, across, u + far, v + far)
        vertex(o + 6, x, y, -Half, Half, cb, sb, ca, sa, along, across, u, v + far)
        stitchTints.fill(color, at * CornersPerQuad, (at + 1) * CornersPerQuad)
    }

    private inline fun vertex(
        o: Int,
        x: Float,
        y: Float,
        ex: Float,
        ey: Float,
        cb: Float,
        sb: Float,
        ca: Float,
        sa: Float,
        along: Float,
        across: Float,
        u: Float,
        v: Float,
    ) {
        val lx = (cb * ex + sb * ey) * along
        val ly = (-sb * ex + cb * ey) * across
        val tx = cb * lx - sb * ly
        val ty = sb * lx + cb * ly
        stitchCorners[o] = x + ca * tx - sa * ty
        stitchCorners[o + 1] = y + sa * tx + ca * ty
        inAtlas[o] = u
        inAtlas[o + 1] = v
    }

    private fun thread(color: Color): Int =
        opaque(color.red * gain, color.green * gain, color.blue * gain)

    private fun linear(color: Color) =
        floatArrayOf(color.red.pow(2.2f), color.green.pow(2.2f), color.blue.pow(2.2f))

    private fun between(past: Float): Int =
        opaque(
            lerp(seekLinear[0], iconLinear[0], past).pow(1 / 2.2f) * gain,
            lerp(seekLinear[1], iconLinear[1], past).pow(1 / 2.2f) * gain,
            lerp(seekLinear[2], iconLinear[2], past).pow(1 / 2.2f) * gain,
        )
}

internal fun DrawScope.drawPufferJacket(jacket: PufferJacket, state: PufferPlayerState) {
    val set = jacket.shown
    val lit = set?.lit
    // Right after a resize, what is here was made for the old size for a frame.
    if (
        lit == null ||
            abs(set.pattern.width * density - size.width) > 1f ||
            abs(set.pattern.height * density - size.height) > 1f
    ) {
        jacket.ground?.let { drawRect(it) }
        return
    }
    val sung = state.position / state.length
    val iconAt = state.iconAt
    scale(density, density, Offset.Zero) {
        drawIntoCanvas {
            lit.painter.draw(
                it,
                lit,
                set.lowIn,
                set.highIn,
                state.air.pressure,
                jacket.shares.of,
                iconAt,
                sung,
                state.fingers,
                set.cut?.touched,
                state.song,
            )
        }
    }
    val hidden = 1f - jacket.appear
    if (hidden > 0f) drawRect(set.colors.app, alpha = hidden)
}
