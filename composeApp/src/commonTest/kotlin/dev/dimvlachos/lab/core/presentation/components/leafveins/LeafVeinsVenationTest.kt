package dev.dimvlachos.lab.core.presentation.components.leafveins

import co.touchlab.kermit.Logger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.measureTime

// The lace's own two widths: an edge no cell drains through, and one out to the margin.
private const val Thin = .35f
private const val Margin = .34f

private fun LeafEdges.end(edge: Int, which: Int): Pair<Float, Float> =
    ends[4 * edge + 2 * which] to ends[4 * edge + 2 * which + 1]

// What thickened edges reach from the main veins, and each such edge's width beside that of the
// one it drains into.
private class Drain(val points: Set<Pair<Float, Float>>, val steps: List<Pair<Float, Float>>)

private fun drain(leaf: Venation): Drain {
    val lace = leaf.lace
    val from = mutableMapOf<Pair<Float, Float>, MutableList<Pair<Pair<Float, Float>, Float>>>()
    for (edge in 0 until lace.count) {
        val width = lace.widths[edge]
        if (width <= Thin) continue
        for (which in 0..1) {
            from.getOrPut(lace.end(edge, which)) { mutableListOf() } +=
                lace.end(edge, 1 - which) to width
        }
    }
    val widths = mutableMapOf<Pair<Float, Float>, Float>()
    for (major in leaf.majors) {
        for (i in 0 until major.points.size / 2) {
            widths[major.points[2 * i] to major.points[2 * i + 1]] = Float.MAX_VALUE
        }
    }
    val waiting = ArrayDeque(widths.keys)
    val steps = mutableListOf<Pair<Float, Float>>()
    while (waiting.isNotEmpty()) {
        val at = waiting.removeFirst()
        for ((next, width) in from[at].orEmpty()) {
            if (next in widths) continue
            steps += width to widths.getValue(at)
            widths[next] = width
            waiting += next
        }
    }
    return Drain(widths.keys, steps)
}

class LeafVeinsVenationTest {
    @Test
    fun noPointLiesInsideATrianglesCircle() {
        val random = LeafRandom(7)
        val points = DoubleArray(1000) { random.next() * 500 }
        val triangles = triangulate(points)
        var checked = 0
        for (t in 0 until triangles.count) {
            if ((0 until 3).any { triangles.vertices[t * 3 + it] >= triangles.points }) continue
            checked++
            val x = triangles.centres[2 * t]
            val y = triangles.centres[2 * t + 1]
            for (p in 0 until triangles.points) {
                val dx = points[2 * p] - x
                val dy = points[2 * p + 1] - y
                assertTrue(
                    dx * dx + dy * dy > triangles.radii[t] - 1e-6,
                    "point $p is inside the circle of triangle $t",
                )
            }
        }
        assertTrue(checked > 900, "only $checked triangles")
    }

    @Test
    fun everyCellInsideDrainsToAMainVein() = eachLeaf { _, leaf ->
        val drained = drain(leaf)
        val lace = leaf.lace
        for (edge in 0 until lace.count) {
            // The margin's second end lies on the outline, which is no cell's.
            val ends = if (lace.widths[edge] == Margin) 0..0 else 0..1
            for (end in ends) {
                val point = lace.end(edge, end)
                assertTrue(point in drained.points, "no thick way from $point to a main vein")
            }
        }
    }

    @Test
    fun veinsNeverShrinkTowardsTheRoot() = eachLeaf { _, leaf ->
        for ((width, towards) in drain(leaf).steps) assertTrue(width <= towards)
        for (major in leaf.majors) assertTrue(major.from >= major.to)
    }

    @Test
    fun theMainVeinsAreTheMidribOneForEachSectionAndThinnerOnes() = eachLeaf { _, leaf ->
        assertEquals(-1, leaf.majors.first().section)
        assertEquals(
            (0 until LeafSections).toList(),
            leaf.majors.map { it.section }.filter { it >= 0 },
        )
        assertTrue(leaf.majors.count { it.section == -2 } > 3)
    }

    @Test
    fun theSameSeedGrowsTheSameLeaf() = eachLeaf { shape, leaf ->
        val again = growLeafVeins(shape)

        assertEquals(leaf.cells.count, again.cells.count)
        assertContentEquals(leaf.cells.corners, again.cells.corners)
        assertContentEquals(leaf.cells.washes, again.cells.washes)
        assertContentEquals(leaf.cells.sap, again.cells.sap)
        assertContentEquals(leaf.lace.ends, again.lace.ends)
        assertContentEquals(leaf.lace.widths, again.lace.widths)
    }

    @Test
    fun theCellsStayWithinTheirBounds() = eachLeaf { _, leaf ->
        val cells = leaf.cells
        assertTrue(cells.count > 500)
        assertTrue(cells.washes.all { it in 0f..1f })
        assertTrue(cells.sap.all { it in 0f..1f })
        assertTrue(cells.depth.all { it in 0f..1f })
        assertTrue(cells.across.all { it in 0f..1f })
        assertTrue(cells.section.all { it in -1 until LeafSections })
        assertEquals(cells.corners.size / 2, cells.starts[cells.count])
    }

    @Test
    fun aTabletHasNoMoreThanNineThousandCells() {
        val shape = leafShapes(listOf(LeafSize(800f, 1280f))).single()

        val count = growLeafVeins(shape).cells.count

        assertTrue(count in 6_000..MostCells, "$count cells")
    }

    @Test
    fun cancellationStopsTheBake() {
        val shape = leafShapes(listOf(LeafSize(427f, 844f))).single()
        var stages = 0

        assertFailsWith<CancellationException> {
            growLeafVeins(shape) { if (++stages == 3) throw CancellationException("gone") }
        }

        assertEquals(3, stages)
    }

    @Test
    fun aPhonesLeafGrowsQuickly() {
        val shape = leafShapes(listOf(LeafSize(427f, 844f))).single()
        repeat(3) { growLeafVeins(shape) }

        var cells = 0
        val took = measureTime { cells = growLeafVeins(shape).cells.count }

        Logger.withTag("LeafVeins").i { "baked $cells cells at 427 x 844 in $took" }
        assertTrue(took.inWholeSeconds < 3, "took $took")
    }

    private fun eachLeaf(check: (LeafVeinsShape, Venation) -> Unit) {
        val sizes = listOf(LeafSize(427f, 844f), LeafSize(460f, 270f, wide = true))
        for (shape in leafShapes(sizes)) check(shape, growLeafVeins(shape))
    }
}
