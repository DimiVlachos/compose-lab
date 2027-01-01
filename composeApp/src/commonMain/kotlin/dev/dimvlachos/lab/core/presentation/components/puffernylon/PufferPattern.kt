package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Chambers are laid on each other in order of their number, so each hides the seams below it.
internal object PufferChamberId {
    const val Yoke = 0
    const val Sky = 1
    const val Ring = 2
    const val Sun = 3
    const val Hill = 4
    const val Label = 7
    const val Seek = 8
    const val Previous = 9
    const val Next = 10
    const val VolumeDown = 11
    const val Volume = 12
    const val VolumeUp = 20
    const val Hem = 21
    const val Play = 22
    const val Count = 23
}

internal const val VolumeChambers = 8
internal const val IconChambers = 18

// x, y, angle, length, width.
internal const val StitchStride = 5
// x, y, angle.
internal const val IconStride = 3
// x0, x1, top at x0, top at x1, bottom at x0, bottom at x1, chamber.
internal const val QuadStride = 7

private const val Beyond = 14.0
private const val LikeWidth = 62f
private const val SeekInset = 40f
private const val CoverRoom = 90.0
private const val SmallestCover = 48.0
private const val SmallestRow = 48.0
private const val WideHem = 6.0
private const val WideTransport = 56.0
private const val ShortestLabelRow = 44.0

internal enum class PufferControl {
    Like,
    Seek,
    Previous,
    Play,
    Next,
    VolumeDown,
    Volume,
    VolumeUp,
}

internal class PufferChamber(val id: Int, val outline: FloatArray, val seams: List<FloatArray>) {
    fun contains(x: Float, y: Float): Boolean {
        var inside = false
        var j = outline.size - 2
        var i = 0
        while (i < outline.size) {
            val x0 = outline[i]
            val y0 = outline[i + 1]
            val x1 = outline[j]
            val y1 = outline[j + 1]
            if ((y0 > y) != (y1 > y) && x < (x1 - x0) * (y - y0) / (y1 - y0) + x0) inside = !inside
            j = i
            i += 2
        }
        return inside
    }
}

internal object PufferIcons {
    val triangle: FloatArray =
        walk(doubleArrayOf(-12.0, -19.0, 20.0, 0.0, -12.0, 19.0), IconChambers)
    val bars: FloatArray = bars(triangle)
    val next: FloatArray =
        walk(doubleArrayOf(-9.0, -11.0, 8.0, 0.0, -9.0, 11.0), 9) +
            walk(doubleArrayOf(12.5, -11.0, 12.5, 11.0), 4, closed = false)
    val minus: FloatArray = walk(doubleArrayOf(-7.0, 0.0, 7.0, 0.0), 2, closed = false)
    val plus: FloatArray = minus + walk(doubleArrayOf(0.0, -7.2, 0.0, 7.2), 2, closed = false)

    private fun walk(points: DoubleArray, count: Int, closed: Boolean = true): FloatArray {
        val path = if (closed) points + points[0] + points[1] else points
        val lengths = DoubleArray(path.size / 2)
        for (i in 1 until lengths.size) {
            lengths[i] =
                lengths[i - 1] +
                    hypot(path[i * 2] - path[i * 2 - 2], path[i * 2 + 1] - path[i * 2 - 1])
        }
        val out = FloatArray(count * IconStride)
        for (i in 0 until count) {
            val s = lengths.last() * (i + .5) / count
            var j = 1
            while (lengths[j] < s && j < lengths.size - 1) j++
            val t = (s - lengths[j - 1]) / (lengths[j] - lengths[j - 1])
            val ax = path[j * 2 - 2]
            val ay = path[j * 2 - 1]
            val bx = path[j * 2]
            val by = path[j * 2 + 1]
            out[i * IconStride] = (ax + (bx - ax) * t).toFloat()
            out[i * IconStride + 1] = (ay + (by - ay) * t).toFloat()
            out[i * IconStride + 2] = atan2(by - ay, bx - ax).toFloat()
        }
        return out
    }

    // Each of the triangle's stitches gets a place on the bars: the nine leftmost go to the left
    // bar, and each half keeps its order round the shape, turned so that the stitches move least.
    private fun bars(triangle: FloatArray): FloatArray {
        val left = (0 until IconChambers).sortedBy { triangle[it * IconStride] }.take(9).toSet()
        val out = FloatArray(IconChambers * IconStride)
        for (side in intArrayOf(-1, 1)) {
            val mine = (0 until IconChambers).filter { (it in left) == (side < 0) }
            val cut = (0 until 9).firstOrNull { (mine[(it + 8) % 9] + 1) % 18 != mine[it] } ?: 0
            val ids = List(mine.size) { mine[(it + cut) % 9] }
            val x = side * 13.0
            val bar =
                walk(
                    doubleArrayOf(x - 4.5, -17.0, x + 4.5, -17.0, x + 4.5, 17.0, x - 4.5, 17.0),
                    9,
                )
            var best = Float.MAX_VALUE
            var turn = 0
            for (r in 0 until 9) {
                var far = 0f
                for ((i, k) in ids.withIndex()) {
                    val b = (i + r) % 9 * IconStride
                    val dx = triangle[k * IconStride] - bar[b]
                    val dy = triangle[k * IconStride + 1] - bar[b + 1]
                    far += dx * dx + dy * dy
                }
                if (far < best) {
                    best = far
                    turn = r
                }
            }
            for ((i, k) in ids.withIndex()) {
                bar.copyInto(
                    out,
                    k * IconStride,
                    (i + turn) % 9 * IconStride,
                    (i + turn) % 9 * IconStride + IconStride,
                )
            }
        }
        return out
    }
}

internal class PufferPattern(
    val width: Float,
    val height: Float,
    // The cover's share of a wide stage; 0 when the controls lie below it.
    val coverWidth: Float,
    val coverTop: Float,
    val labelTop: Float,
    val seekTop: Float,
    val transportTop: Float,
    val volumeTop: Float,
    val hemTop: Float,
    val chambers: List<PufferChamber>,
    // x0, y0, x1, y1 of every length of seam that shows.
    val segments: FloatArray,
    val stitches: FloatArray,
    val seekStitches: FloatArray,
    // x, y of each chamber's middle.
    val centres: FloatArray,
    val label: Rect,
    val seekY: Float,
    val seekStart: Float,
    val seekEnd: Float,
    val playX: Float,
    val playY: Float,
    val playRadius: Float,
    // The width of the volume's - and +, and of each of the chambers between them.
    val sideWidth: Float,
    val volumeStep: Float,
    val iconScale: Float,
) {
    val wide: Boolean = coverWidth > 0f

    val topRowBottom: Float = if (wide) labelTop else coverTop

    val quads: FloatArray by lazy { cut(this) }

    fun bounds(control: PufferControl): Rect =
        when (control) {
            PufferControl.Like -> Rect(width - LikeWidth, 0f, width, topRowBottom)
            PufferControl.Seek ->
                Rect(coverWidth + SeekInset, seekTop, width - SeekInset, transportTop)
            PufferControl.Previous -> Rect(coverWidth, transportTop, playX - playRadius, volumeTop)
            PufferControl.Play ->
                Rect(
                    playX - playRadius,
                    playY - playRadius,
                    playX + playRadius,
                    playY + playRadius,
                )
            PufferControl.Next -> Rect(playX + playRadius, transportTop, width, volumeTop)
            PufferControl.VolumeDown -> Rect(coverWidth, volumeTop, coverWidth + sideWidth, hemTop)
            PufferControl.Volume ->
                Rect(coverWidth + sideWidth, volumeTop, width - sideWidth, hemTop)
            PufferControl.VolumeUp -> Rect(width - sideWidth, volumeTop, width, hemTop)
        }

    fun controlAt(x: Float, y: Float): PufferControl? =
        when {
            x < 0f || x > width || y < 0f -> null
            hypot(x - playX, y - playY) <= playRadius -> PufferControl.Play
            x < coverWidth -> null
            y < topRowBottom -> PufferControl.Like.takeIf { x > width - LikeWidth }
            y >= seekTop && y < transportTop ->
                PufferControl.Seek.takeIf {
                    x > coverWidth + SeekInset && x < width - SeekInset
                }
            y >= transportTop && y < volumeTop ->
                if (x < playX) PufferControl.Previous else PufferControl.Next
            y >= volumeTop && y < hemTop ->
                when {
                    x < coverWidth + sideWidth -> PufferControl.VolumeDown
                    x > width - sideWidth -> PufferControl.VolumeUp
                    else -> PufferControl.Volume
                }
            else -> null
        }

    fun chamberAt(x: Float, y: Float): Int {
        for (i in chambers.indices.reversed()) if (chambers[i].contains(x, y)) return i
        return PufferChamberId.Yoke
    }

    fun volumeAt(x: Float): Float =
        ((x - coverWidth - sideWidth) / (volumeStep * VolumeChambers)).coerceIn(0f, 1f)

    fun seekAt(x: Float): Float = ((x - seekStart) / (seekEnd - seekStart)).coerceIn(0f, 1f)
}

internal fun pufferPattern(width: Float, height: Float, textScale: Float = 1f): PufferPattern =
    Cutter(width.toDouble(), height.toDouble(), textScale.toDouble()).cut()

private class Line(val points: DoubleArray) {
    val size = points.size / 2

    fun x(i: Int) = points[i * 2]

    fun y(i: Int) = points[i * 2 + 1]

    fun at(x: Double): Double {
        for (i in 1 until size) {
            if (x(i) >= x) {
                return y(i - 1) + (y(i) - y(i - 1)) * (x - x(i - 1)) / (x(i) - x(i - 1))
            }
        }
        return y(0)
    }
}

private class Piece(val outline: Line, val seams: MutableList<Line>)

private class Cutter(val w: Double, val h: Double, val textScale: Double) {
    private val wide = isWideStage(w.dp, h.dp)
    private val cover = if (wide) (w * .42).roundToInt().toDouble() else 0.0
    private val coverSpan = if (wide) cover else w
    private val pieces = ArrayList<Piece>(PufferChamberId.Count)

    fun cut(): PufferPattern {
        val labelScale = min(textScale, if (wide) 1.15 else 1.6)
        var tapeHeight = max(46.0, 37 * labelScale + 9)
        var top = if (wide) 0.0 else 56.0
        var hemRow = if (wide) WideHem else 30.0
        var volumeRow = (if (wide) h * .175 else h * .125).coerceIn(if (wide) 48.0 else 72.0, 92.0)
        var transportRow =
            if (wide) h - hemRow - volumeRow - 48 - tapeHeight - 12 - 48
            else (h * .165).coerceIn(94.0, 128.0)
        var tapeGap = if (wide) 12.0 else 22.0
        // Below 1, every row of a stage too short for their smallest shrinks by this.
        var part = 1.0
        if (wide) {
            var short = max(0.0, WideTransport - transportRow)
            transportRow = transportRow.coerceIn(WideTransport, 128.0)
            fun give(most: Double): Double = min(most, short).also { short -= it }
            hemRow -= give(hemRow)
            transportRow -= give(WideTransport - SmallestRow)
            val label = tapeHeight + tapeGap - give(tapeHeight + tapeGap - ShortestLabelRow)
            tapeGap = max(tapeGap / 2, tapeGap - (tapeHeight + tapeGap - label))
            tapeHeight = label - tapeGap
            if (short > 0) part = h / (4 * SmallestRow + ShortestLabelRow)
            volumeRow *= part
            transportRow *= part
            tapeGap *= part
            tapeHeight *= part
        }
        if (!wide) {
            val room = h - hemRow - volumeRow - transportRow - 48 - tapeHeight - tapeGap - top
            val volumeSpare = volumeRow - SmallestRow
            val transportSpare = transportRow - SmallestRow
            val spare = volumeSpare + transportSpare
            val take = (CoverRoom - room).coerceIn(0.0, spare)
            volumeRow -= take * volumeSpare / spare
            transportRow -= take * transportSpare / spare
            val rows = top + tapeHeight + tapeGap + 48 + transportRow + volumeRow + hemRow
            if (h - rows < SmallestCover) {
                part = max(0.0, h - SmallestCover) / rows
                top *= part
                tapeHeight *= part
                tapeGap *= part
                transportRow *= part
                volumeRow *= part
                hemRow *= part
            }
        }
        val hem = h - hemRow
        val volumeTop = hem - volumeRow
        val transportTop = volumeTop - transportRow
        val seekTop = transportTop - 48 * part
        val labelTop = seekTop - tapeHeight - tapeGap

        add(
            Line(
                doubleArrayOf(-20.0, -20.0, w + 20, -20.0, w + 20, h + 20, -20.0, h + 20),
            ),
        )
        if (wide) {
            add(
                Line(
                    doubleArrayOf(-Beyond, -20.0, cover, -20.0, cover, h + 20, -Beyond, h + 20),
                ),
                Line(
                    doubleArrayOf(cover - .5, -20.0, cover - .5, h * .5, cover - .5, h + 20),
                ),
            )
        } else {
            below(wavy(top, 1.6 * part, .6))
        }

        val coverHeight = if (wide) h else labelTop - top
        val sunX = coverSpan * .655
        val sunY = top + coverHeight * .41
        val sunRadius = min(coverHeight * .235, coverSpan * .17)
        circle(sunX, sunY, sunRadius * 1.62, 44)
        circle(sunX, sunY, sunRadius, 36)
        hill { u -> top + coverHeight * (.60 - .17 * sin(u * 3.6 + .25)) }
        hill { u -> top + coverHeight * (.70 + .13 * sin(u * 3.9 + .1)) }
        hill { u -> top + coverHeight * (.875 - .075 * sin(u * 4.4 - .9)) }
        below(wavy(labelTop, 1.8 * part, 2.2))
        below(wavy(seekTop, 1.5 * part, .4))
        val transportSeam = wavy(transportTop, 1.8 * part, 3.1)
        val volumeSeam = wavy(volumeTop, 1.6 * part, 1.2)
        below(transportSeam)
        val playX = (cover + w) / 2
        wall(playX, transportSeam, volumeTop + 4)
        below(volumeSeam)
        val side = max(48.0, (w - cover) * .135)
        val step = (w - cover - 2 * side) / VolumeChambers
        for (i in 0..VolumeChambers) wall(cover + side + step * i, volumeSeam, hem + 4)
        below(wavy(hem, 1.5, 2.4))
        val playRadius = transportRow / 2 + 7 * part
        val playY = transportTop + transportRow / 2
        circle(playX, playY, playRadius, 52)

        val tapeWidth =
            min(
                    w - cover - if (wide || textScale > 1) 56 else 92,
                    300 * max(1.0, min(textScale, 1.3)),
                )
                .coerceAtLeast(1.0)
        val tapeLeft = (cover + w - tapeWidth) / 2
        val tapeTop = labelTop + tapeGap / 2
        val seekY = seekTop + 23.5 * part
        val timeRoom = 42 * min(textScale, 1.3) + 20
        val seekStart = cover + timeRoom
        val seekEnd = w - timeRoom
        // The label is caught by a seam at each end, and the song runs along a line of quilting
        // inside its chamber.
        for (x in doubleArrayOf(tapeLeft + 3.5, tapeLeft + tapeWidth - 3.5)) {
            pieces[PufferChamberId.Label]
                .seams
                .add(Line(doubleArrayOf(x, tapeTop + 2, x, tapeTop + tapeHeight - 2)))
        }
        pieces[PufferChamberId.Seek]
            .seams
            .add(Line(doubleArrayOf(seekStart, seekY, seekEnd, seekY)))

        val centres = FloatArray(PufferChamberId.Count * 2)
        fun put(id: Int, x: Double, y: Double) {
            centres[id * 2] = x.toFloat()
            centres[id * 2 + 1] = y.toFloat()
        }
        val volumeY = volumeTop + volumeRow / 2
        put(PufferChamberId.Yoke, (cover + w) / 2, 42 * part)
        put(PufferChamberId.Sky, coverSpan * .2, top + coverHeight * .25)
        put(PufferChamberId.Ring, sunX, sunY)
        put(PufferChamberId.Sun, sunX, sunY)
        put(PufferChamberId.Hill, coverSpan * .5, top + coverHeight * .55)
        put(PufferChamberId.Hill + 1, coverSpan * .4, top + coverHeight * .75)
        put(PufferChamberId.Hill + 2, coverSpan * .5, top + coverHeight - 16)
        put(PufferChamberId.Label, playX, labelTop + 34 * part)
        put(PufferChamberId.Seek, playX, seekY)
        put(PufferChamberId.Previous, cover + (w - cover) * .15, playY)
        put(PufferChamberId.Next, cover + (w - cover) * .85, playY)
        put(PufferChamberId.VolumeDown, cover + side / 2, volumeY)
        for (i in 0 until VolumeChambers) {
            put(PufferChamberId.Volume + i, cover + side + step * (i + .5), volumeY)
        }
        put(PufferChamberId.VolumeUp, w - side / 2, volumeY)
        put(PufferChamberId.Hem, playX, h - 14)
        put(PufferChamberId.Play, playX, playY)

        val chambers = pieces.mapIndexed { id, piece ->
            PufferChamber(id, piece.outline.floats(), piece.seams.map { it.floats() })
        }
        val sewn = Sewing(chambers)
        pieces.forEachIndexed { id, piece ->
            piece.seams.forEachIndexed { index, line -> sewn.seam(id, index > 0, line) }
        }
        return PufferPattern(
            width = w.toFloat(),
            height = h.toFloat(),
            coverWidth = cover.toFloat(),
            coverTop = top.toFloat(),
            labelTop = labelTop.toFloat(),
            seekTop = seekTop.toFloat(),
            transportTop = transportTop.toFloat(),
            volumeTop = volumeTop.toFloat(),
            hemTop = hem.toFloat(),
            chambers = chambers,
            segments = sewn.segments.toFloatArray(),
            stitches = sewn.stitches.toFloatArray(),
            seekStitches = sewn.seekStitches.toFloatArray(),
            centres = centres,
            label =
                Rect(
                    tapeLeft.toFloat(),
                    tapeTop.toFloat(),
                    (tapeLeft + tapeWidth).toFloat(),
                    (tapeTop + tapeHeight).toFloat(),
                ),
            seekY = seekY.toFloat(),
            seekStart = seekStart.toFloat(),
            seekEnd = seekEnd.toFloat(),
            playX = playX.toFloat(),
            playY = playY.toFloat(),
            playRadius = playRadius.toFloat(),
            sideWidth = side.toFloat(),
            volumeStep = step.toFloat(),
            iconScale = ((transportRow / 94).coerceIn(1.0, 1.25) * part).toFloat(),
        )
    }

    private fun Line.floats() = FloatArray(points.size) { points[it].toFloat() }

    private fun add(outline: Line, vararg seams: Line) {
        pieces.add(Piece(outline, seams.toMutableList()))
    }

    private fun curve(from: Double, to: Double, count: Int, y: (Double) -> Double): Line {
        val points = DoubleArray((count + 1) * 2)
        for (i in 0..count) {
            val x = from + (to - from) * i / count
            points[i * 2] = x
            points[i * 2 + 1] = y(x)
        }
        return Line(points)
    }

    private fun wavy(y: Double, by: Double, phase: Double): Line =
        curve(if (wide) cover else -Beyond, w + Beyond, 15) { x ->
            y + by * sin((x - cover) / (w - cover) * 2 * PI + phase)
        }

    private fun below(seam: Line) {
        val foot = doubleArrayOf(seam.x(seam.size - 1), h + 20, seam.x(0), h + 20)
        add(Line(seam.points + foot), seam)
    }

    private fun hill(y: (Double) -> Double) {
        below(curve(-Beyond, if (wide) cover - 1 else w + Beyond, 22) { x -> y(x / coverSpan) })
    }

    private fun circle(x: Double, y: Double, radius: Double, count: Int) {
        val points = DoubleArray((count + 1) * 2)
        for (i in 0..count) {
            points[i * 2] = x + radius * cos(i.toDouble() / count * 2 * PI)
            points[i * 2 + 1] = y + radius * sin(i.toDouble() / count * 2 * PI)
        }
        val ring = Line(points)
        add(ring, ring)
    }

    private fun wall(x: Double, above: Line, foot: Double) {
        val seam = Line(doubleArrayOf(x, above.at(x), x, foot))
        var points = seam.points + doubleArrayOf(w + Beyond, foot)
        for (i in above.size - 1 downTo 0) {
            if (above.x(i) > x) points += doubleArrayOf(above.x(i), above.y(i))
        }
        add(Line(points), seam)
    }

    private inner class Sewing(private val chambers: List<PufferChamber>) {
        val segments = ArrayList<Float>()
        val stitches = ArrayList<Float>()
        val seekStitches = ArrayList<Float>()

        fun seam(chamber: Int, caught: Boolean, line: Line) {
            // The walls of the transport and the volume end on the seams beside them, so they
            // hide none.
            val over =
                if (caught) emptyList()
                else
                    chambers.drop(chamber + 1).filter {
                        it.id != PufferChamberId.Next &&
                            it.id !in PufferChamberId.Volume..PufferChamberId.VolumeUp
                    }
            fun hidden(x: Double, y: Double) = over.any { it.contains(x.toFloat(), y.toFloat()) }
            val seek = caught && chamber == PufferChamberId.Seek
            var run = 3.0
            for (i in 1 until line.size) {
                val ax = line.x(i - 1)
                val ay = line.y(i - 1)
                val dx = line.x(i) - ax
                val dy = line.y(i) - ay
                val length = hypot(dx, dy)
                val parts = max(1, (length / 6).roundToInt())
                val angle = atan2(dy, dx)
                var from = -1
                for (j in 0..parts) {
                    val t = (j + .5) / parts
                    val shows = j < parts && !hidden(ax + dx * t, ay + dy * t)
                    if (shows && from < 0) from = j
                    if (!shows && from >= 0) {
                        segments.add((ax + dx * from / parts).toFloat())
                        segments.add((ay + dy * from / parts).toFloat())
                        segments.add((ax + dx * j / parts).toFloat())
                        segments.add((ay + dy * j / parts).toFloat())
                        from = -1
                    }
                }
                run -= length
                while (run < 0) {
                    val t = ((length + run) / length).coerceIn(0.0, 1.0)
                    val x = ax + dx * t
                    val y = ay + dy * t
                    if ((!caught || seek) && !hidden(x, y) && x > -4 && x < w + 4) {
                        val into = if (seek) seekStitches else stitches
                        into.add(x.toFloat())
                        into.add(y.toFloat())
                        into.add(angle.toFloat())
                        into.add(if (seek) 5f else 4.2f)
                        into.add(1.15f)
                    }
                    run += if (seek) 7.5 else 6.6
                }
            }
        }
    }
}

private class Band(val top: Float, var bottom: Float, val chamber: Int)

private fun column(pattern: PufferPattern, x: Float): List<Band> {
    val edges = ArrayList<Float>()
    edges.add(0f)
    edges.add(pattern.height)
    for (chamber in pattern.chambers) {
        val outline = chamber.outline
        var j = outline.size - 2
        var i = 0
        while (i < outline.size) {
            val ax = outline[j]
            val ay = outline[j + 1]
            val bx = outline[i]
            val by = outline[i + 1]
            if ((ax > x) != (bx > x)) {
                val y = ay + (by - ay) * (x - ax) / (bx - ax)
                if (y > 0f && y < pattern.height) edges.add(y)
            }
            j = i
            i += 2
        }
    }
    edges.sort()
    val bands = ArrayList<Band>()
    var top = 0f
    for (bottom in edges) {
        if (bottom - top < .01f) continue
        val id = pattern.chamberAt(x, (top + bottom) / 2)
        val last = bands.lastOrNull()
        if (last != null && last.chamber == id) last.bottom = bottom
        else bands.add(Band(top, bottom, id))
        top = bottom
    }
    bands.last().bottom = pattern.height
    return bands
}

// The stage in narrow columns cut at the seams, so that no piece overlaps another.
private fun cut(pattern: PufferPattern): FloatArray {
    val quads = ArrayList<Float>()
    fun add(x0: Float, x1: Float, a: Band, b: Band) {
        quads.add(x0)
        quads.add(x1)
        quads.add(a.top)
        quads.add(b.top)
        quads.add(a.bottom)
        quads.add(b.bottom)
        quads.add(a.chamber.toFloat())
    }
    fun span(x0: Float, x1: Float, a: List<Band>, b: List<Band>) {
        if (a.size == b.size && a.indices.all { a[it].chamber == b[it].chamber }) {
            for (i in a.indices) add(x0, x1, a[i], b[i])
        } else if (abs(x1 - x0) < .6f) {
            for (band in column(pattern, (x0 + x1) / 2)) add(x0, x1, band, band)
        } else {
            val middle = (x0 + x1) / 2
            val half = column(pattern, middle)
            span(x0, middle, a, half)
            span(middle, x1, half, b)
        }
    }
    val count = (pattern.width / 6).roundToInt()
    var left = column(pattern, .001f)
    for (i in 0 until count) {
        val x0 = pattern.width * i / count
        val x1 = pattern.width * (i + 1) / count
        val right = column(pattern, min(x1, pattern.width - .001f) + .0007f)
        span(x0, x1, left, right)
        left = right
    }
    return quads.toFloatArray()
}
