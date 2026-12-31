package dev.dimvlachos.lab.core.presentation.components.leafveins

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

internal const val MostCells = 9_000

// The Voronoi cells of the blade: cell i has the corners starts[i] until starts[i + 1].
internal class LeafCells(
    val count: Int,
    val starts: IntArray,
    val corners: FloatArray,
    val centres: FloatArray,
    val tone: FloatArray,
    val washes: FloatArray,
    // How far the green travels to each cell from each of the side veins, six to a cell.
    val sap: FloatArray,
    val section: IntArray,
    val depth: FloatArray,
    val across: FloatArray,
)

// The fine veins, each from (x, y) to (x, y).
internal class LeafEdges(val count: Int, val ends: FloatArray, val widths: FloatArray)

// A main vein: [section] is a side vein's, -1 the midrib's and -2 one without a heading.
internal class LeafMajor(
    val points: FloatArray,
    val from: Float,
    val to: Float,
    val section: Int,
)

internal class Venation(
    val cells: LeafCells,
    val lace: LeafEdges,
    val majors: List<LeafMajor>,
)

// mulberry32, so that a seed gives the prototype's leaf.
internal class LeafRandom(private var state: Int) {
    fun next(): Double {
        state += 0x6D2B79F5
        var t = (state xor (state ushr 15)) * (1 or state)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return (t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0
    }
}

// Triangle t has the corners vertices[3t] to vertices[3t + 2], and past its edge e, from corner e
// to the next, lies neighbours[3t + e], or -1. Corners from [points] on belong to the frame.
internal class LeafTriangles(
    val count: Int,
    val points: Int,
    val vertices: IntArray,
    val neighbours: IntArray,
    val centres: DoubleArray,
    val radii: DoubleArray,
)

private const val Frame = 1e5

internal fun triangulate(xy: DoubleArray, check: () -> Unit = {}): LeafTriangles {
    val n = xy.size / 2
    val x = DoubleArray(n + 3)
    val y = DoubleArray(n + 3)
    for (i in 0 until n) {
        x[i] = xy[2 * i]
        y[i] = xy[2 * i + 1]
    }
    x[n] = -Frame
    y[n] = -Frame
    x[n + 1] = Frame
    y[n + 1] = -Frame
    y[n + 2] = Frame
    val most = 2 * n + 8
    val v = IntArray(most * 3)
    val a = IntArray(most * 3) { -1 }
    val centres = DoubleArray(most * 2)
    val radii = DoubleArray(most)

    fun circle(t: Int) {
        val i = v[t * 3]
        val j = v[t * 3 + 1]
        val k = v[t * 3 + 2]
        val bx = x[j] - x[i]
        val by = y[j] - y[i]
        val cx = x[k] - x[i]
        val cy = y[k] - y[i]
        var d = 2 * (bx * cy - by * cx)
        if (d == 0.0) d = 1e-12
        val b = bx * bx + by * by
        val c = cx * cx + cy * cy
        val ux = (cy * b - by * c) / d
        val uy = (bx * c - cx * b) / d
        centres[2 * t] = x[i] + ux
        centres[2 * t + 1] = y[i] + uy
        radii[t] = ux * ux + uy * uy
    }

    v[0] = n
    v[1] = n + 1
    v[2] = n + 2
    circle(0)
    var count = 1
    var last = 0
    val mark = IntArray(most)
    val bad = IntArray(most)
    val edges = IntArray(most * 3)
    val ids = IntArray(most)
    val from = IntArray(n + 3)
    val to = IntArray(n + 3)
    for (i in 0 until n) {
        if (i % 512 == 0) check()
        val px = x[i]
        val py = y[i]
        var t = last
        var guard = 0
        walk@ while (guard++ < 5_000) {
            for (e in 0 until 3) {
                val p = v[t * 3 + e]
                val q = v[t * 3 + (e + 1) % 3]
                if (
                    (x[q] - x[p]) * (py - y[p]) - (y[q] - y[p]) * (px - x[p]) < 0 &&
                        a[t * 3 + e] >= 0
                ) {
                    t = a[t * 3 + e]
                    continue@walk
                }
            }
            break
        }
        var bads = 1
        var rim = 0
        bad[0] = t
        mark[t] = i + 1
        var at = 0
        while (at < bads) {
            val b = bad[at++]
            for (e in 0 until 3) {
                val o = a[b * 3 + e]
                if (o >= 0 && mark[o] == i + 1) continue
                val holds =
                    o >= 0 &&
                        (px - centres[2 * o]).let { dx -> dx * dx } +
                            (py - centres[2 * o + 1]).let { dy -> dy * dy } < radii[o]
                if (holds) {
                    mark[o] = i + 1
                    bad[bads++] = o
                } else {
                    edges[rim * 3] = v[b * 3 + e]
                    edges[rim * 3 + 1] = v[b * 3 + (e + 1) % 3]
                    edges[rim * 3 + 2] = o
                    rim++
                }
            }
        }
        for (k in 0 until rim) {
            val id = if (bads > 0) bad[--bads] else count++
            ids[k] = id
            from[edges[k * 3]] = id
            to[edges[k * 3 + 1]] = id
        }
        for (k in 0 until rim) {
            val p = edges[k * 3]
            val q = edges[k * 3 + 1]
            val o = edges[k * 3 + 2]
            val id = ids[k]
            if (o >= 0) {
                for (e in 0 until 3) {
                    if (v[o * 3 + e] == q && v[o * 3 + (e + 1) % 3] == p) a[o * 3 + e] = id
                }
            }
            v[id * 3] = p
            v[id * 3 + 1] = q
            v[id * 3 + 2] = i
            a[id * 3] = o
            a[id * 3 + 1] = from[q]
            a[id * 3 + 2] = to[p]
            circle(id)
            last = id
        }
    }
    return LeafTriangles(count, n, v, a, centres, radii)
}

// Ways between nodes, kept in the order they were added.
private class Ways(nodes: Int, capacity: Int) {
    private val head = IntArray(nodes) { -1 }
    private val tail = IntArray(nodes) { -1 }
    private var next = IntArray(capacity) { -1 }
    private var target = IntArray(capacity)
    private var cost = DoubleArray(capacity)
    private var size = 0

    fun add(a: Int, b: Int, length: Double) {
        one(a, b, length)
        one(b, a, length)
    }

    private fun one(a: Int, b: Int, length: Double) {
        if (size == target.size) {
            next = next.copyOf(size * 2)
            target = target.copyOf(size * 2)
            cost = cost.copyOf(size * 2)
        }
        next[size] = -1
        target[size] = b
        cost[size] = length
        if (head[a] < 0) head[a] = size else next[tail[a]] = size
        tail[a] = size
        size++
    }

    fun flow(sources: IntRange): Flow {
        val n = head.size
        val distance = DoubleArray(n) { 1e9 }
        val parent = IntArray(n) { -1 }
        val order = IntArray(n)
        var ordered = 0
        val keys = DoubleArray(size + n)
        val nodes = IntArray(size + n)
        var heap = 0

        fun push(d: Double, i: Int) {
            var k = heap++
            while (k > 0) {
                val up = (k - 1) / 2
                if (keys[up] <= d) break
                keys[k] = keys[up]
                nodes[k] = nodes[up]
                k = up
            }
            keys[k] = d
            nodes[k] = i
        }

        for (s in sources) {
            distance[s] = 0.0
            push(0.0, s)
        }
        while (heap > 0) {
            val d = keys[0]
            val i = nodes[0]
            heap--
            if (heap > 0) {
                val lastKey = keys[heap]
                val lastNode = nodes[heap]
                var k = 0
                while (true) {
                    var c = 2 * k + 1
                    if (c >= heap) break
                    if (c + 1 < heap && keys[c + 1] < keys[c]) c++
                    if (keys[c] >= lastKey) break
                    keys[k] = keys[c]
                    nodes[k] = nodes[c]
                    k = c
                }
                keys[k] = lastKey
                nodes[k] = lastNode
            }
            if (d > distance[i]) continue
            order[ordered++] = i
            var way = head[i]
            while (way >= 0) {
                val o = target[way]
                val length = d + cost[way]
                if (length < distance[o] - 1e-9) {
                    distance[o] = length
                    parent[o] = i
                    push(length, o)
                }
                way = next[way]
            }
        }
        return Flow(distance, parent, order, ordered)
    }
}

private class Flow(
    val distance: DoubleArray,
    val parent: IntArray,
    val order: IntArray,
    val ordered: Int,
)

private class Major(val major: LeafMajor, val first: Int, val nodes: Int)

// The nodes from [from] on, in squares of [reach], so that looking for one within reach reads
// nine squares and not every node.
private class NodeBins(
    private val x: DoubleArray,
    private val y: DoubleArray,
    from: Int,
    private val reach: Double,
) {
    private var left = Double.MAX_VALUE
    private var top = Double.MAX_VALUE
    private val across: Int
    private val down: Int
    private val starts: IntArray
    private val nodes = IntArray(x.size - from)

    init {
        var right = -Double.MAX_VALUE
        var bottom = -Double.MAX_VALUE
        for (i in from until x.size) {
            left = min(left, x[i])
            right = max(right, x[i])
            top = min(top, y[i])
            bottom = max(bottom, y[i])
        }
        across = ((right - left) / reach).toInt() + 1
        down = ((bottom - top) / reach).toInt() + 1
        starts = IntArray(across * down + 1)
        for (i in from until x.size) starts[bin(i) + 1]++
        for (b in 1 until starts.size) starts[b] += starts[b - 1]
        val filled = starts.copyOf()
        for (i in from until x.size) nodes[filled[bin(i)]++] = i
    }

    private fun bin(i: Int): Int =
        ((y[i] - top) / reach).toInt() * across + ((x[i] - left) / reach).toInt()

    // The nearest node of the squares round (px, py), the first of equals, or -1. A node within
    // reach is always among them.
    fun nearest(px: Double, py: Double): Int {
        val column = floor((px - left) / reach).toInt()
        val row = floor((py - top) / reach).toInt()
        var least = 1e9
        var found = -1
        for (r in max(0, row - 1)..min(down - 1, row + 1)) {
            for (c in max(0, column - 1)..min(across - 1, column + 1)) {
                for (at in starts[r * across + c] until starts[r * across + c + 1]) {
                    val i = nodes[at]
                    val dx = x[i] - px
                    val dy = y[i] - py
                    val d = dx * dx + dy * dy
                    if (d < least || (d == least && i < found)) {
                        least = d
                        found = i
                    }
                }
            }
        }
        return found
    }
}

private fun seeds(shape: LeafVeinsShape, spacing: Float, random: LeafRandom): DoubleArray {
    var xy = DoubleArray(4096)
    var size = 0
    val pad = spacing * 1.6
    var row = 0
    var y = shape.top - 14.0
    while (y < shape.bottom + 14.0) {
        var x = shape.cx - shape.half - 14.0
        while (x < shape.cx + shape.half + 14.0) {
            val px = x + (row and 1) * spacing / 2 + (random.next() - .5) * spacing * .95
            val py = y + (random.next() - .5) * spacing * .95
            if (shape.holds(px.toFloat(), py.toFloat(), pad.toFloat())) {
                if (size + 2 > xy.size) xy = xy.copyOf(xy.size * 2)
                xy[size++] = px
                xy[size++] = py
            }
            x += spacing
        }
        y += spacing * .9
        row++
    }
    return xy.copyOf(size)
}

private fun LeafVeinsShape.holds(x: Float, y: Float, pad: Float = 0f): Boolean {
    val v = y - top
    return v > -pad && v < length + pad && abs(x - mx(v)) < hw(v) + pad
}

// [check] is called between the stages, to stop a bake nobody waits for.
internal fun growLeafVeins(shape: LeafVeinsShape, check: () -> Unit = {}): Venation {
    var spacing = if (shape.length < 420f) 4.7f else 5.3f
    var random: LeafRandom
    var xy: DoubleArray
    while (true) {
        check()
        random = LeafRandom(41)
        xy = seeds(shape, spacing, random)
        if (xy.size / 2 <= MostCells) break
        spacing *= sqrt(xy.size / 2f / MostCells) * 1.01f
    }
    check()
    val triangles = triangulate(xy, check)
    val n = triangles.points
    val nt = triangles.count
    val corner = triangles.vertices
    val centres = triangles.centres
    val inside =
        BooleanArray(nt) {
            corner[it * 3] < n &&
                corner[it * 3 + 1] < n &&
                corner[it * 3 + 2] < n &&
                shape.holds(centres[2 * it].toFloat(), centres[2 * it + 1].toFloat())
        }

    val majors = mutableListOf<Major>()
    var nodes = nt
    val joins = mutableListOf<Pair<Int, Int>>()
    fun addLine(points: FloatArray, from: Float, to: Float, section: Int, root: Float?) {
        val count = points.size / 2
        val first = nodes
        nodes += count
        if (root != null) {
            val midrib = majors.first()
            joins += midrib.first + min(midrib.nodes - 1, floor(root + .5f).toInt()) to first
        }
        majors += Major(LeafMajor(points, from, to, section), first, count)
    }

    val midrib = mutableListOf<Float>()
    var down = 0f
    while (down <= shape.length * .985f) {
        midrib += shape.mx(down)
        midrib += shape.top + down
        down += 4f
    }
    addLine(midrib.toFloatArray(), 4.6f, .7f, -1, null)

    fun row(side: Int, t: Float, share: Float = 1f): FloatArray {
        val end = shape.extent(t) * share
        val points = mutableListOf<Float>()
        var d = 0f
        while (d <= end) {
            val p = shape.pt(side, t, d)
            points += p.x
            points += p.y
            d += 4f
        }
        val p = shape.pt(side, t, end)
        points += p.x
        points += p.y
        return points.toFloatArray()
    }

    shape.veins.forEachIndexed { i, vein ->
        addLine(row(vein.side, vein.t), 2.7f, .8f, i, vein.t / 4f)
    }
    for (q in 0..1) {
        val own = shape.veins.filterIndexed { i, _ -> i % 2 == q }
        val gaps = listOf(shape.length * .03f to own[0].t - shape.band) + own.map { it.t to it.end }
        gaps.forEachIndexed { gi, (a, b) ->
            val count = floor((b - a) / (shape.length * .088f)).toInt()
            for (j in 1..count) {
                val share = j / (count + if (gi > 0 && gi < own.size) .35f else .9f)
                val t = a + (b - a) * share
                if (t > b - 6f && gi < own.size) continue
                if (shape.extent(t) > 14f) {
                    addLine(row(if (q == 1) 1 else -1, t, .97f), 1.15f, .35f, -2, t / 4f)
                }
            }
        }
    }

    val nx = DoubleArray(nodes)
    val ny = DoubleArray(nodes)
    for (i in 0 until nt) {
        nx[i] = centres[2 * i]
        ny[i] = centres[2 * i + 1]
    }
    val ways = Ways(nodes, nodes * 8)
    for (m in majors) {
        for (i in 0 until m.nodes) {
            val at = m.first + i
            nx[at] = m.major.points[2 * i].toDouble()
            ny[at] = m.major.points[2 * i + 1].toDouble()
            if (i > 0) ways.add(at - 1, at, hypot(nx[at] - nx[at - 1], ny[at] - ny[at - 1]) * .3)
        }
    }
    for ((a, b) in joins) ways.add(a, b, 1.0)

    val reach = spacing * .8
    val near = NodeBins(nx, ny, nt, reach)

    check()
    var edgeNodes = IntArray(nt * 5)
    var edges = 0
    fun edge(a: Int, b: Int) {
        if (2 * edges + 2 > edgeNodes.size) edgeNodes = edgeNodes.copyOf(edgeNodes.size * 2)
        edgeNodes[2 * edges] = a
        edgeNodes[2 * edges + 1] = b
        edges++
    }
    val margin = mutableListOf<Float>()
    for (i in 0 until nt) {
        if (!inside[i]) continue
        if (i % 2048 == 0) check()
        for (e in 0 until 3) {
            val o = triangles.neighbours[i * 3 + e]
            if (o < 0) continue
            if (inside[o]) {
                if (o > i) {
                    val length =
                        hypot(nx[i] - nx[o], ny[i] - ny[o]) * (.55 + random.next() * .9) + .3
                    ways.add(i, o, length)
                    edge(i, o)
                }
            } else {
                var low = 0.0
                var high = 1.0
                repeat(12) {
                    val mid = (low + high) / 2
                    val x = nx[i] + (nx[o] - nx[i]) * mid
                    val y = ny[i] + (ny[o] - ny[i]) * mid
                    if (shape.holds(x.toFloat(), y.toFloat())) low = mid else high = mid
                }
                margin += nx[i].toFloat()
                margin += ny[i].toFloat()
                margin += (nx[i] + (nx[o] - nx[i]) * low).toFloat()
                margin += (ny[i] + (ny[o] - ny[i]) * low).toFloat()
            }
        }
        val k = near.nearest(nx[i], ny[i])
        if (k >= 0) {
            val d = hypot(nx[k] - nx[i], ny[k] - ny[i])
            if (d < reach) {
                ways.add(i, k, d + .2)
                edge(i, k)
            }
        }
    }

    check()
    val root = ways.flow(nt until nodes)
    val carried = FloatArray(nodes)
    for (i in root.ordered - 1 downTo 0) {
        val at = root.order[i]
        if (at < nt) {
            carried[at] += 1f
            if (root.parent[at] >= 0) carried[root.parent[at]] += carried[at]
        }
    }
    fun width(load: Float) = .26f + .15f * sqrt(load)

    val ends = FloatArray(edges * 4 + margin.size)
    val widths = FloatArray(edges + margin.size / 4)
    for (i in 0 until edges) {
        val a = edgeNodes[2 * i]
        val b = edgeNodes[2 * i + 1]
        ends[4 * i] = nx[a].toFloat()
        ends[4 * i + 1] = ny[a].toFloat()
        ends[4 * i + 2] = nx[b].toFloat()
        ends[4 * i + 3] = ny[b].toFloat()
        val tree = root.parent[a] == b || root.parent[b] == a
        widths[i] =
            if (tree) width(min(carried[a], if (b >= nt) carried[a] else carried[b])) else .27f
    }
    for (i in margin.indices) ends[edges * 4 + i] = margin[i]
    widths.fill(.34f, edges)

    val perVein =
        List(LeafSections) { section ->
            check()
            val major = majors.first { it.major.section == section }
            ways.flow(major.first until major.first + major.nodes).distance
        }
    check()
    val cells = cells(shape, triangles, xy, inside, root.distance, perVein, random)
    check()
    return Venation(
        cells = cells,
        lace = LeafEdges(widths.size, ends, widths),
        majors = majors.map { it.major },
    )
}

private fun cells(
    shape: LeafVeinsShape,
    triangles: LeafTriangles,
    xy: DoubleArray,
    inside: BooleanArray,
    toMain: DoubleArray,
    perVein: List<DoubleArray>,
    random: LeafRandom,
): LeafCells {
    val n = triangles.points
    val first = IntArray(n + 1)
    for (t in 0 until triangles.count) {
        for (e in 0 until 3) {
            val p = triangles.vertices[t * 3 + e]
            if (p < n) first[p + 1]++
        }
    }
    for (i in 1..n) first[i] += first[i - 1]
    val filled = first.copyOf()
    val round = IntArray(first[n])
    for (t in 0 until triangles.count) {
        for (e in 0 until 3) {
            val p = triangles.vertices[t * 3 + e]
            if (p < n) round[filled[p]++] = t
        }
    }

    val starts = IntArray(n + 1)
    val corners = FloatArray(first[n] * 2)
    val centres = FloatArray(n * 2)
    val margins = FloatArray(n)
    val way = FloatArray(n)
    val ways = FloatArray(n * LeafSections)
    val tone = FloatArray(n)
    val washes = FloatArray(n)
    val sap = FloatArray(n * LeafSections)
    val section = IntArray(n)
    val depth = FloatArray(n)
    val across = FloatArray(n)
    val grain = FloatArray(n)
    var count = 0
    var size = 0
    var widest = 1f
    var most = 0
    for (i in 0 until n) most = max(most, first[i + 1] - first[i])
    val angles = DoubleArray(most)
    val sorted = IntArray(most)
    for (i in 0 until n) {
        val around = first[i + 1] - first[i]
        if (around < 3) continue
        val px = xy[2 * i]
        val py = xy[2 * i + 1]
        for (k in 0 until around) {
            val t = round[first[i] + k]
            val angle = atan2(triangles.centres[2 * t + 1] - py, triangles.centres[2 * t] - px)
            var j = k
            while (j > 0 && angles[j - 1].compareTo(angle) > 0) {
                angles[j] = angles[j - 1]
                sorted[j] = sorted[j - 1]
                j--
            }
            angles[j] = angle
            sorted[j] = t
        }
        for (k in 0 until around) {
            val t = sorted[k]
            corners[size++] = triangles.centres[2 * t].toFloat()
            corners[size++] = triangles.centres[2 * t + 1].toFloat()
        }
        centres[2 * count] = px.toFloat()
        centres[2 * count + 1] = py.toFloat()
        val v = py.toFloat() - shape.top
        val x = abs(px.toFloat() - shape.mx(v))
        val margin = max(0f, minOf(shape.hw(v) - x, v * .9f + 4f, (shape.length - v) * .55f + 2f))
        margins[count] = margin
        widest = max(widest, margin)

        fun average(distance: DoubleArray): Float {
            var sum = 0.0
            var near = 0
            for (k in first[i] until first[i + 1]) {
                val t = round[k]
                if (!inside[t]) continue
                sum += min(distance[t], 900.0)
                near++
            }
            return if (near > 0) (sum / near).toFloat() else 900f
        }
        way[count] = average(toMain)
        for (k in 0 until LeafSections) ways[count * LeafSections + k] = average(perVein[k])

        val spot = shape.spot(px.toFloat(), py.toFloat())
        section[count] = spot.section
        depth[count] = spot.u
        across[count] = (spot.d / max(1f, shape.extent(spot.t))).coerceIn(0f, 1f)
        grain[count] = random.next().toFloat()
        val shade = random.next().toFloat()
        tone[count] = .5f + .13f * (shade - .5f) - .10f * smooth(24f, 0f, spot.d)
        count++
        starts[count] = size / 2
    }

    var farthest = 0f
    val farthestBy = FloatArray(LeafSections)
    for (c in 0 until count) {
        if (way[c] < 900f) farthest = max(farthest, way[c])
        for (k in 0 until LeafSections) {
            val d = ways[c * LeafSections + k]
            if (d < 900f) farthestBy[k] = max(farthestBy[k], d)
        }
    }
    for (c in 0 until count) {
        washes[c] =
            (.80f * (margins[c] / widest).pow(.8f) +
                    .14f * (1f - min(1f, way[c] / farthest)) +
                    .06f * grain[c])
                .coerceIn(0f, 1f)
        for (k in 0 until LeafSections) {
            val at = c * LeafSections + k
            sap[at] =
                (.76f * min(1f, ways[at] / farthestBy[k]).pow(.75f) +
                        (if (section[c] == k) 0f else .2f) +
                        .04f * grain[c])
                    .coerceIn(0f, 1f)
        }
    }
    return LeafCells(
        count = count,
        starts = starts.copyOf(count + 1),
        corners = corners.copyOf(size),
        centres = centres.copyOf(count * 2),
        tone = tone.copyOf(count),
        washes = washes.copyOf(count),
        sap = sap.copyOf(count * LeafSections),
        section = section.copyOf(count),
        depth = depth.copyOf(count),
        across = across.copyOf(count),
    )
}
