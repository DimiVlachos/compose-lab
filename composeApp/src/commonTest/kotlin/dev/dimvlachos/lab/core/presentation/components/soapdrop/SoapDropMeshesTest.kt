package dev.dimvlachos.lab.core.presentation.components.soapdrop

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SoapDropMeshesTest {

    private val crop = SoapCrop(0f, 260f, 1080f, 2111f)

    private fun meshes(width: Float = 411f, height: Float = 803f) =
        SoapMeshes(width, height).also { it.crop = crop }

    private val SoapMeshes.all
        get() =
            listOf(photo, chipPhoto, filmRect, filmStrip, filmGrid, shadow, rimDark, rimLight) +
                ringPhoto +
                soapDark +
                soapLight +
                ringDark +
                ringLight

    private val SoapMeshes.photographs
        get() = listOf(photo, chipPhoto) + ringPhoto + soapLight

    // No hole, one, two, three, and hidden with every chip parked.
    private fun states(): List<SoapDropState> {
        fun state(touches: Int, run: Float = .15f) =
            testState().also { state ->
                val points = listOf(205f to 350f, 40f to 700f, 400f to 20f, 100f to 500f, 2f to 2f)
                repeat(touches) {
                    state.toggle(points[it].first, points[it].second)
                    state.run(run)
                }
            }
        return listOf(state(0), state(1), state(3), state(5, .03f), state(1, 2f))
    }

    @Test
    fun `every mesh is whole in every state`() {
        val meshes = meshes()
        val states = states()
        assertEquals(listOf(0, 1, 2, 3, 1), states.map { it.holes.size })
        assertTrue(states.last().pieces.filter { it.chip }.all { it.parked })

        for (state in states) {
            meshes.fill(state)
            for (mesh in meshes.all) {
                assertTrue(mesh.vertices <= 65_535)
                assertEquals(mesh.vertices, mesh.colours.size)
                assertEquals(mesh.vertices * 2, mesh.positions.size)
                mesh.texCoords?.let { assertEquals(mesh.vertices * 2, it.size) }
                assertEquals(0, mesh.indices.size % 3)
                assertTrue(mesh.indices.all { (it.toInt() and 0xffff) < mesh.vertices })
                assertTrue(mesh.positions.all { it.isFinite() })
            }
            for (mesh in meshes.photographs) {
                val places = mesh.texCoords!!
                for (v in 0 until mesh.vertices) {
                    if (mesh.colours[v] ushr 24 == 0) continue
                    assertTrue(places[v * 2] in crop.left..crop.left + crop.width)
                    assertTrue(places[v * 2 + 1] in crop.top..crop.top + crop.height)
                }
            }
        }
    }

    @Test
    fun `the film is clear inside the hole and full outside it`() {
        val meshes = meshes()
        val state = testState()
        meshes.fill(state)
        assertEquals(1f, alphaAt(meshes.film!!, 205f, 350f), .01f)

        state.toggle(205f, 350f)
        state.run(.15f)
        meshes.fill(state)
        val radius = state.holes.single().radius
        assertTrue(radius in 60f..250f, "radius $radius")

        assertSame(meshes.filmStrip, meshes.film)
        assertEquals(0f, alphaAt(meshes.filmStrip, 205f, 350f))
        assertEquals(0f, alphaAt(meshes.filmStrip, 205f + radius * .5f, 350f))
        assertEquals(1f, alphaAt(meshes.filmStrip, 205f, 350f + radius + 70f), .01f)
        assertEquals(1f, alphaAt(meshes.filmStrip, 5f, 798f), .01f)

        state.run(2f)
        meshes.fill(state)
        assertNull(meshes.film)
        assertEquals(0, meshes.rings)
    }

    @Test
    fun `the film round one hole and the film on the grid agree`() {
        val one = testState()
        one.toggle(205f, 350f)
        one.run(.2f)
        // The same first hole, with a second one too small to matter far away from it.
        val two = testState()
        two.toggle(205f, 350f)
        two.run(.2f)
        two.toggle(205f, 350f)
        two.toggle(400f, 795f)

        val strip = meshes().also { it.fill(one) }
        val grid = meshes().also { it.fill(two) }
        assertSame(grid.filmGrid, grid.film)

        val hole = one.holes.single()
        var difference = 0f
        var points = 0
        for (x in 3..400 step 13) {
            for (y in 3..700 step 13) {
                if (abs(hypot(x - hole.x, y - hole.y) - hole.radius) > 60f) continue
                difference +=
                    abs(
                        alphaAt(strip.film!!, x.toFloat(), y.toFloat()) -
                            alphaAt(grid.filmGrid, x.toFloat(), y.toFloat()),
                    )
                points++
            }
        }
        assertTrue(points > 100)
        assertTrue(difference / points < .02f, "the two differ by ${difference / points}")
    }

    @Test
    fun `600 frames fill the same arrays`() {
        val meshes = meshes()
        val state = testState()
        meshes.fill(state)
        val arrays = meshes.all.map { Triple(it.positions, it.texCoords, it.colours) }

        repeat(600) { frame ->
            if (frame % 47 == 0) state.toggle((frame % 400).toFloat(), (frame * 3 % 790).toFloat())
            state.advance(1f / 60f)
            meshes.fill(state)
        }

        assertNotNull(state.water)
        meshes.all.zip(arrays).forEach { (mesh, was) ->
            assertSame(was.first, mesh.positions)
            assertSame(was.second, mesh.texCoords)
            assertSame(was.third, mesh.colours)
        }
    }

    // What the triangles would paint there: 0 where none of them is.
    private fun alphaAt(mesh: SoapMesh, x: Float, y: Float): Float {
        val p = mesh.positions
        for (t in mesh.indices.indices step 3) {
            val a = mesh.indices[t].toInt() and 0xffff
            val b = mesh.indices[t + 1].toInt() and 0xffff
            val c = mesh.indices[t + 2].toInt() and 0xffff
            val area =
                (p[b * 2] - p[a * 2]) * (p[c * 2 + 1] - p[a * 2 + 1]) -
                    (p[c * 2] - p[a * 2]) * (p[b * 2 + 1] - p[a * 2 + 1])
            if (abs(area) < 1e-3f) continue
            val u =
                ((x - p[a * 2]) * (p[c * 2 + 1] - p[a * 2 + 1]) -
                    (p[c * 2] - p[a * 2]) * (y - p[a * 2 + 1])) / area
            val v =
                ((p[b * 2] - p[a * 2]) * (y - p[a * 2 + 1]) -
                    (x - p[a * 2]) * (p[b * 2 + 1] - p[a * 2 + 1])) / area
            if (u < -1e-4f || v < -1e-4f || u + v > 1.0001f) continue
            val alphaA = mesh.colours[a] ushr 24
            val alphaB = mesh.colours[b] ushr 24
            val alphaC = mesh.colours[c] ushr 24
            return (alphaA + (alphaB - alphaA) * u + (alphaC - alphaA) * v) / 255f
        }
        return 0f
    }
}
