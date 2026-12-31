package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Sizes =
    listOf(
        LeafSize(320f, 560f),
        LeafSize(360f, 700f),
        LeafSize(411f, 810f),
        LeafSize(427f, 844f),
        LeafSize(480f, 900f),
        LeafSize(460f, 270f, wide = true),
        LeafSize(320f, 560f, fontScale = 2f),
        LeafSize(411f, 900f, fontScale = 2f),
    )

private val shapes by lazy { leafShapes(Sizes) }

private fun eachShape(check: (LeafSize, LeafVeinsShape) -> Unit) {
    Sizes.indices.forEach { check(Sizes[it], shapes[it]) }
}

private fun letters(line: LeafLine): Pair<Float, Float> {
    val em =
        line.height *
            when (line.kind) {
                LeafKind.Body -> 17.5f / 27f
                LeafKind.Heading -> 24f / 32f
                LeafKind.Small -> 13f / 20f
                LeafKind.Title -> 1f / 1.04f
            }
    fun across(y: Float) = (y + line.height * .08f) / (line.height * 1.16f)
    return across(line.baseline - em * .72f) to across(line.baseline + em * .24f)
}

private fun LeafVeinsShape.along(
    index: Int,
    across: Float,
    z: Float,
    steps: Int = 12,
): List<Offset> {
    val line = page.lines[index]
    val strip = line.width + 2 * LeafStripPad
    val out = FloatArray(LeafCorner)
    return (0..steps).map {
        val a = (LeafStripPad + line.width * it / steps) / strip
        lineCorner(index, a, across, out)
        place(out, z, scroll = 0f)
    }
}

private fun distance(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val length = ab.x * ab.x + ab.y * ab.y
    val t =
        if (length == 0f) 0f
        else (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / length).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

private fun turn(a: Offset, b: Offset, c: Offset) =
    (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

private fun cross(a: Offset, b: Offset, c: Offset, d: Offset): Boolean =
    turn(a, b, c) * turn(a, b, d) < 0f && turn(c, d, a) * turn(c, d, b) < 0f

private fun crosses(first: List<Offset>, second: List<Offset>): Boolean =
    (1 until first.size).any { i ->
        (1 until second.size).any { j -> cross(first[i - 1], first[i], second[j - 1], second[j]) }
    }

private fun gap(first: List<Offset>, second: List<Offset>): Float {
    if (crosses(first, second)) return 0f
    var least = Float.MAX_VALUE
    for ((points, segments) in listOf(first to second, second to first)) {
        for (p in points) {
            for (i in 1 until segments.size) {
                least = min(least, distance(p, segments[i - 1], segments[i]))
            }
        }
    }
    return least
}

private fun inside(point: Offset, ring: List<Offset>): Boolean {
    var inside = false
    var j = ring.lastIndex
    for (i in ring.indices) {
        val a = ring[i]
        val b = ring[j]
        if (
            (a.y > point.y) != (b.y > point.y) &&
                point.x < (b.x - a.x) * (point.y - a.y) / (b.y - a.y) + a.x
        ) {
            inside = !inside
        }
        j = i
    }
    return inside
}

private fun LeafVeinsShape.sheetRing(z: Float): List<Offset> {
    val out = FloatArray(LeafCorner)
    fun at(s: Float, t: Float): Offset {
        sheetCorner(s, t, out)
        return place(out, z, scroll = 0f)
    }
    val down = (0..96).map { it / 96f }
    val over = (1 until 26).map { it / 13f - 1f }
    return down.map { at(1f, it) } +
        over.reversed().map { at(it, 1f) } +
        down.reversed().map { at(-1f, it) } +
        over.map { at(it, 0f) }
}

private fun LeafVeinsShape.headingPoints(section: Int, z: Float): List<List<Offset>> =
    page.lines.indices
        .filter { page.lines[it].kind == LeafKind.Heading && page.lines[it].section == section }
        .flatMap { index ->
            val (top, bottom) = letters(page.lines[index])
            listOf(along(index, top, z, 20), along(index, bottom, z, 20))
        }

class LeafVeinsShapeTest {
    @Test
    fun theArticleIsLaidOutInItsColumn() {
        eachShape { size, shape ->
            val page = shape.page
            assertTrue(
                page.lines.all { it.x >= 19.5f && it.x + it.width <= size.width - 19f },
                "$size",
            )
            assertEquals(6, page.sectionTops.size)
            assertEquals(
                listOf("Saving Seeds", "for Next Spring"),
                page.lines.filter { it.kind == LeafKind.Title }.map { it.text },
                "$size",
            )
            for (i in 1 until 6) {
                assertTrue(page.sectionTops[i] > page.sectionBottoms[i - 1], "$size")
            }
            assertTrue(page.length > page.sectionBottoms[5], "$size")
        }
    }

    @Test
    fun headingsSitOnTheBladeInReadingOrderClearOfEachOtherAndTheEdges() {
        eachShape { size, shape ->
            for (i in 1 until 6) {
                assertTrue(shape.veins[i].t > shape.veins[i - 1].t, "$size: order at $i")
            }
            val headings = (0 until 6).map { shape.headingPoints(it, z = 0f) }
            for ((section, rows) in headings.withIndex()) {
                for (p in rows.flatten()) {
                    val y = p.y - shape.top
                    assertTrue(
                        abs(p.x - shape.mx(y)) <= shape.hw(y) + 1f,
                        "$size: heading $section off the blade at $p",
                    )
                    assertTrue(p.x > 14f && p.x < size.width - 14f, "$size: $section at $p")
                    assertTrue(
                        p.y > shape.top - 34f && p.y < shape.bottom - 6f,
                        "$size: $section at $p",
                    )
                }
                for (other in 0 until section) {
                    val apart = rows.minOf { row -> headings[other].minOf { gap(row, it) } }
                    assertTrue(apart >= 10f, "$size: $section is $apart from $other")
                }
            }
        }
    }

    @Test
    fun veinsOnOneSideAreFarEnoughApartToTap() {
        eachShape { size, shape ->
            val least = if (size.wide) 34f else 44f
            for (i in 2 until 6) {
                val apart = shape.veins[i].t - shape.veins[i - 2].t
                assertTrue(apart >= least, "$size: vein $i is $apart below the one above")
            }
            for (i in 0 until 6) assertEquals(if (i % 2 == 0) -1 else 1, shape.veins[i].side)
        }
    }

    @Test
    fun noRowOfTextTouchesAHeading() {
        eachShape { size, shape ->
            val headings = (0 until 6).flatMap { shape.headingPoints(it, z = 0f) }
            for ((index, line) in shape.page.lines.withIndex()) {
                if (line.kind != LeafKind.Body) continue
                val (top, bottom) = letters(line)
                for (row in
                    listOf(shape.along(index, top, 0f, 20), shape.along(index, bottom, 0f, 20))) {
                    val apart = headings.minOf { gap(row, it) }
                    assertTrue(apart >= 1f, "$size: \"${line.text}\" is $apart from a heading")
                }
            }
        }
    }

    @Test
    fun theMappingIsThePageExactlyWhereItStarts() {
        eachShape { size, shape ->
            val out = FloatArray(LeafCorner)
            for (index in shape.page.lines.indices) {
                for (a in listOf(0f, .5f, 1f)) {
                    for (q in listOf(0f, 1f)) {
                        shape.lineCorner(index, a, q, out)
                        val line = shape.page.lines[index]
                        val page =
                            Offset(
                                line.x - LeafStripPad + a * (line.width + 2 * LeafStripPad),
                                line.y - line.height * .08f + q * line.height * 1.16f - 30f,
                            )
                        val at = shape.place(out, z = 1f, scroll = 30f)
                        assertTrue((at - page).getDistance() < .01f, "$size: $at, not $page")
                    }
                }
            }
        }
    }

    @Test
    fun noTwoLinesCrossOnTheWay() {
        eachShape { size, shape ->
            for (step in 0..50) {
                val z = step * .02f
                val shown = shape.page.lines.indices.filter { shape.lineAlpha(it, z) > 0f }
                val rows = shown.map { it to shape.along(it, .5f, z) }
                val boxes = rows.map { (_, row) ->
                    floatArrayOf(
                        row.minOf { it.x },
                        row.minOf { it.y },
                        row.maxOf { it.x },
                        row.maxOf { it.y },
                    )
                }
                for (i in rows.indices) {
                    for (j in 0 until i) {
                        val a = boxes[i]
                        val b = boxes[j]
                        if (a[0] > b[2] || b[0] > a[2] || a[1] > b[3] || b[1] > a[3]) continue
                        assertTrue(
                            !crosses(rows[i].second, rows[j].second),
                            "$size at z $z: \"${shape.page.lines[rows[i].first].text}\" crosses " +
                                "\"${shape.page.lines[rows[j].first].text}\"",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun thePageTitleNeverLeavesTheSheetWhileItShows() {
        eachShape { size, shape ->
            for (step in 0..100) {
                val z = step * .01f
                val ring = shape.sheetRing(z)
                for ((index, line) in shape.page.lines.withIndex()) {
                    if (line.kind != LeafKind.Title || shape.lineAlpha(index, z) <= 0f) continue
                    val (top, bottom) = letters(line)
                    for (p in shape.along(index, top, z) + shape.along(index, bottom, z)) {
                        assertTrue(
                            inside(p, ring),
                            "$size at z ${(z * 100).roundToInt()}: ${line.text} at $p",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theLeafsTitleKeepsOnePlaceClearOfTheTip() {
        eachShape { size, shape ->
            val titles =
                shape.page.lines.indices.filter { shape.page.lines[it].kind == LeafKind.Title }
            val out = FloatArray(LeafCorner)
            if (size.wide) return@eachShape
            var lowest = 0f
            var left = size.width
            var right = 0f
            for (index in titles) {
                val (_, bottom) = letters(shape.page.lines[index])
                for (a in listOf(0f, 1f)) {
                    shape.leafTitleCorner(index, a, bottom, out)
                    lowest = max(lowest, out[1])
                    left = min(left, out[0])
                    right = max(right, out[0])
                }
            }
            assertTrue(lowest <= shape.top - 2f, "$size: the title reaches $lowest")
            assertTrue(left >= 0f && right <= size.width, "$size: the title spans $left to $right")
        }
    }

    @Test
    fun aFingerPicksTheVeinItIsOn() {
        eachShape { size, shape ->
            for ((i, vein) in shape.veins.withIndex()) {
                val at = shape.pt(vein.side, vein.t - shape.headingSize * .4f, vein.mid)
                assertEquals(i, shape.vein(at.x, at.y), "$size: the heading of $i")
                val midrib = shape.top + vein.stop
                assertEquals(i, shape.vein(shape.mx(vein.stop) + 2f, midrib), "$size: stop $i")
            }
            assertEquals(-1, shape.vein(2f, shape.top + shape.length / 2))
            assertEquals(-1, shape.vein(shape.mx(0f), shape.top - 30f))
        }
    }

    @Test
    fun theGeometryEndsEarlyAndTheWashStartsLate() {
        assertEquals(1f, zOf(0f), 1e-5f)
        assertEquals(0f, zOf(.62f), 1e-5f)
        assertEquals(0f, zOf(1f), 1e-5f)
        assertEquals(0f, washOf(.53f), 1e-5f)
        assertEquals(1f, washOf(1f), 1e-5f)
        val skeleton = leafLook(1f, FloatArray(6), chosen = -1)
        assertEquals(1f, skeleton.green)
        assertEquals(1f, skeleton.lace)
        assertEquals(0f, leafLook(0f, FloatArray(6), chosen = -1).green)
        val held = leafLook(.7f, FloatArray(6).also { it[2] = .5f }, chosen = 2)
        assertEquals(1f, held.wash)
        assertEquals(0f, held.dim)
        assertEquals(1f, leafLook(1f, FloatArray(6).also { it[2] = .4f }, chosen = -1).dim)
    }
}
