package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SecretMirrorOpticsTest {
    private val radii = listOf(40f, 57f, 78f)
    private val flats = (-22..22).map { MirrorFlat(it) }

    private fun MirrorFlat.across(f: Float) = u0 + (u1 - u0) * f

    // The prototype's page(), for a mirror standing at (0, 0): where a point of the mirror looks.
    private fun prototypePage(u: Double, y: Double, r: Double): Pair<Double, Double> {
        val step = 4.0 * PI / 180.0
        val i = floor(asin(u) / step + .5)
        val a0 = (i - .5) * step
        val a1 = (i + .5) * step
        val f = (u - sin(a0)) / (sin(a1) - sin(a0))
        val bx = sin(a0) + (sin(a1) - sin(a0)) * f
        val by = cos(a0) + (cos(a1) - cos(a0)) * f
        val turn = 2 * i * step
        val h = (.62 * r * by - y) / .62
        return Pair(r * bx + h * sin(turn), .62 * (r * by + h * cos(turn)))
    }

    @Test
    fun theRingMapAndTheMirrorMapAreInverseOnEveryFlat() {
        for (r in radii) for (flat in flats) for (f in listOf(.1f, .5f, .9f)) {
            for (yl in listOf(-.43f, 0f, .34f)) {
                val u = flat.across(f)
                val y = yl * r
                val back = flat.toMirror(flat.toPage(u, y, r), r)
                assertEquals(u * r, back.x * r, .01f, "flat ${flat.index} r $r")
                assertEquals(y, back.y, .01f, "flat ${flat.index} r $r")
            }
        }
    }

    @Test
    fun oneAffineMapPerFlatMatchesThePrototypesPage() {
        for (r in radii) for (flat in flats) {
            val lo = flat.across(.05f)
            val hi = flat.across(.95f)
            val top = -.43f * r
            val bottom = .34f * r
            val origin = flat.toPage(lo, top, r)
            val acrossTo = flat.toPage(hi, top, r)
            val downTo = flat.toPage(lo, bottom, r)
            val points = listOf(.05f to 0f, .3f to 1f, .5f to .5f, .7f to .2f, .95f to 1f)
            for ((f, g) in points) {
                val u = flat.across(f)
                val y = top + (bottom - top) * g
                val s = (u - lo) / (hi - lo)
                val affine = origin + (acrossTo - origin) * s + (downTo - origin) * g
                val (x, py) = prototypePage(u.toDouble(), y.toDouble(), r.toDouble())
                assertEquals(x.toFloat(), affine.x, .01f, "flat ${flat.index} r $r")
                assertEquals(py.toFloat(), affine.y, .01f, "flat ${flat.index} r $r")
            }
        }
    }

    @Test
    fun aPointOfTheMirrorBelongsToTheFlatItFallsOn() {
        for (flat in flats) {
            assertEquals(flat.index, flatAt(flat.across(.5f)))
        }
    }

    @Test
    fun theAssistLooksUpTheRingExactlyWhenTheMirrorStandsOnIt() {
        val ring = Offset(200f, 300f)
        for (r in radii) for (i in -22..22) {
            assertEquals(ring, lookupBase(i, ring, ring, r), "flat $i")
        }
    }

    @Test
    fun theAssistGrowsSteadilyAndWithoutASeam() {
        for (r in radii) for (i in -22..22) {
            var last = focusWeight(i, 0f, r)
            assertEquals(0f, last)
            var distance = 0f
            while (distance < r) {
                distance += r / 2000f
                val now = focusWeight(i, distance, r)
                assertTrue(now >= last, "flat $i falls at $distance")
                assertTrue(now - last < .01f, "flat $i jumps at $distance")
                last = now
            }
            assertEquals(1f, last)
        }
    }

    @Test
    fun farFromARingTheLookupIsTheMirrorsOwn() {
        val ring = Offset(200f, 300f)
        for (r in radii) for (i in -22..22) {
            for (mirror in
                listOf(
                    ring + Offset(.481f * r, 0f),
                    ring + Offset(0f, -.481f * r * .62f),
                    ring + Offset(90f, 140f),
                )) {
                assertEquals(mirror, lookupBase(i, mirror, ring, r), "flat $i")
            }
        }
    }

    @Test
    fun theMiddleFlatsArriveBeforeTheOuterOnes() {
        for (r in radii) {
            var distance = 0f
            while (distance < r * .5f) {
                for (i in 0 until 22) {
                    val inner = focusWeight(i, distance, r)
                    val outer = focusWeight(i + 1, distance, r)
                    assertTrue(inner <= outer, "flat $i at $distance")
                    assertEquals(outer, focusWeight(-i - 1, distance, r))
                }
                distance += r / 100f
            }
            assertTrue(focusWeight(0, .2f * r, r) == 0f && focusWeight(14, .2f * r, r) > 0f)
        }
    }

    @Test
    fun theRingIsNearestByDistanceOnThePage() {
        val rings = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(0f, 90f))
        // 50 across is nearer than 40 down, which the page's foreshortening makes 64.5 deep.
        assertEquals(0, nearestRing(Offset(45f, 40f), rings))
        assertEquals(2, nearestRing(Offset(10f, 60f), rings))
    }

    // The prototype's three looks at each pixel, a third of a screen pixel apart across the flat.
    @Test
    fun eachFlatIsLookedAtAThirdOfAPixelToEitherSide() {
        val foot = Offset(200f, 300f)
        val r = 80f
        val pixel = .5f
        val body = MirrorBodyMesh()
        body.shape(foot, r, foot, r, Offset.Zero, pixel)
        // The top left corner of the flat that faces the viewer.
        val flat = MirrorFlat(0)
        val at = MirrorOptics.BodyFlats * 8
        val inset = .45f * pixel / r
        for ((tap, apart) in listOf(-.33f, 0f, .33f).withIndex()) {
            val u = flat.u0 + inset + apart * pixel / r
            val seen = foot + flat.toPage(u, -MirrorOptics.Height * r, r)
            assertEquals(seen.x, body.taps[tap][at], .001f, "tap $tap")
            assertEquals(seen.y, body.taps[tap][at + 1], .001f, "tap $tap")
        }
    }

    @Test
    fun aMirrorOnItsRingNeverSamplesADecoyPleat() {
        val pixel = 1f / 3f
        val ring = Offset(200f, 300f)
        val origin = Offset(14f, 64f)
        for (r in radii) {
            val body = MirrorBodyMesh()
            body.shape(ring, r, ring, r, origin, pixel)
            val coords = body.mesh.texCoords
            for (n in flats.indices) {
                val flat = flats[n]
                val width = flat.u1 - flat.u0
                val inset = minOf(.45f, .45f * pixel / (r * width)) * width
                for (corner in 0 until 4) {
                    val at = (n * 4 + corner) * 2
                    val page = Offset(coords[at], coords[at + 1]) + origin - ring
                    val u = flat.toMirror(page, r).x
                    assertTrue(
                        u >= flat.u0 + inset - 1e-4f && u <= flat.u1 - inset + 1e-4f,
                        "flat ${flat.index} r $r samples $u outside ${flat.u0}..${flat.u1}",
                    )
                }
            }
        }
    }

    @Test
    fun theMeshStaysInsideTheMirrorsOutline() {
        val foot = Offset(200f, 300f)
        val r = 60f
        val body = MirrorBodyMesh()
        body.shape(foot, r, foot, r, Offset.Zero, 1f / 3f)
        val positions = body.mesh.positions
        for (at in positions.indices step 2) {
            val u = (positions[at] - foot.x) / r
            assertTrue(abs(u) <= 1f - .006f + 1e-5f)
            val rim = foot.y + .62f * r * cos(asin(u))
            assertTrue(positions[at + 1] <= rim - .2f, "$u reaches the foot's rim")
            assertTrue(positions[at + 1] >= foot.y - 1.13f * r - 1e-4f)
        }
    }

    @Test
    fun meshIndicesStayInRange() {
        val body = MirrorBodyMesh().mesh
        assertEquals(45 * 4 * 2, body.positions.size)
        assertEquals(body.positions.size, body.texCoords.size)
        assertEquals(45 * 6, body.indices.size)
        for (mesh in listOf(body, MirrorInkMesh(seed = 1).mesh)) {
            val vertices = mesh.positions.size / 2
            assertEquals(mesh.positions.size, mesh.texCoords.size)
            assertTrue(mesh.indices.all { it >= 0 && it < vertices })
            assertEquals(vertices, mesh.indices.map { it.toInt() }.toSet().size, "unused vertex")
        }
    }

    @Test
    fun theEdgeTwoFlatsShareIsTheSameToTheBit() {
        val body = MirrorBodyMesh()
        body.shape(Offset(213.3f, 301.7f), 57.3f, Offset(213.3f, 301.7f), 57f, Offset.Zero, .4f)
        val p = body.mesh.positions
        // Corners of a flat: top left, top right, bottom left, bottom right.
        for (n in 0 until 44) {
            for ((right, left) in listOf(1 to 0, 3 to 2)) {
                for (axis in 0..1) {
                    assertEquals(
                        p[(n * 4 + right) * 2 + axis].toRawBits(),
                        p[((n + 1) * 4 + left) * 2 + axis].toRawBits(),
                        "flats ${n - 22} and ${n - 21}",
                    )
                }
            }
        }
    }

    @Test
    fun theInkStripsShareTheirEdgesToTheBit() {
        val layout = mirrorLayout(427f, 844f)
        val ink = MirrorInkMesh(seed = 1)
        ink.shape(layout, account = 0, hide = .5f)
        val points =
            ink.mesh.positions.toList().chunked(2) { it[0].toRawBits() to it[1].toRawBits() }
        val shared = points.groupingBy { it }.eachCount()
        // Every edge but the two outermost is a strip's and its pleat's.
        val alone = points.count { shared.getValue(it) == 1 }
        assertTrue(alone <= 2 * 13, "$alone vertices touch no neighbour")
    }

    @Test
    fun everyTriangleOfTheHatchCoversSomeOfItsTexture() {
        val layout = mirrorLayout(427f, 844f)
        for (overlap in listOf(0f, .5f / layout.r)) for (account in 0..2) {
            val ink = MirrorInkMesh(seed = account + 1, overlap)
            ink.shape(layout, account, hide = 1f)
            val lines = ink.lines
            var inked = 0
            for (at in ink.mesh.indices.indices step 3) {
                val (a, b, c) = List(3) { ink.mesh.indices[at + it] * 2 }
                if (maxOf(lines[a], lines[b], lines[c]) <= 0f) continue
                val area =
                    abs(
                        (lines[b] - lines[a]) * (lines[c + 1] - lines[a + 1]) -
                            (lines[c] - lines[a]) * (lines[b + 1] - lines[a + 1]),
                    ) / 2f
                assertTrue(area > 1e-3f, "account $account overlap $overlap triangle $at: $area")
                inked++
            }
            assertTrue(inked > 1_600, "only $inked")
        }
    }

    @Test
    fun aHatchLineLooksTheSameWidthRightAcrossAFlat() {
        val layout = mirrorLayout(427f, 844f)
        // The line profile has a column for every 1.6 / 95 of width.
        val visible = 1.6f / 95f / 4f
        for (overlap in listOf(0f, .5f / layout.r)) for (account in 0..2) {
            val ink = MirrorInkMesh(seed = account + 1, overlap)
            ink.shape(layout, account, hide = 1f)
            for (at in ink.flats.indices step 6) {
                for (left in listOf(ink.flats[at] * 2, ink.flats[at + 2] * 2)) {
                    val apart = abs(ink.lines[left + 2] - ink.lines[left])
                    assertTrue(apart < visible, "account $account overlap $overlap: $apart")
                }
            }
        }
    }

    @Test
    fun hiddenInkLiesWhereTheMirrorLooksForIt() {
        val layout = mirrorLayout(427f, 844f)
        val ink = MirrorInkMesh(seed = 2)
        ink.shape(layout, account = 1, hide = 1f)
        val foot = layout.rings[1] - layout.card.topLeft
        val r = layout.r
        var checked = 0
        for (i in -17..17) {
            val flat = MirrorFlat(i)
            for (column in 0..1) for (row in 0..12) {
                val at = ((i + 17) * 26 + row * 2 + column) * 2
                val u = if (column == 0) flat.u0 else flat.u1
                val y = (-.49f + (.39f + .49f) * row / 12f) * r
                if (r * flat.depth(u) - y / .62f < 0f) continue
                val expected = foot + flat.toPage(u, y, r)
                assertEquals(expected.x, ink.mesh.positions[at], .01f, "strip $i row $row")
                assertEquals(expected.y, ink.mesh.positions[at + 1], .01f, "strip $i row $row")
                checked++
            }
        }
        assertTrue(checked > 600, "only $checked")
    }

    @Test
    fun shownInkStandsUpAsTheList() {
        val layout = mirrorLayout(427f, 844f)
        val ink = MirrorInkMesh(seed = 3)
        ink.shape(layout, account = 2, hide = 0f)
        val r = layout.r
        val scale = layout.textScale
        val rowX = 20f + .86f * r * scale
        val rowY = layout.rowHeight * 2.5f - (-.43f + .34f) / 2f * r * scale
        val coords = ink.mesh.texCoords
        for (vertex in 0 until 35 * 26) {
            val qx = coords[vertex * 2] - .86f * r
            val qy = coords[vertex * 2 + 1] - .43f * r
            assertEquals(rowX + qx * scale, ink.mesh.positions[vertex * 2], .01f)
            assertEquals(rowY + qy * scale, ink.mesh.positions[vertex * 2 + 1], .01f)
        }
    }
}
