package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toPixelMap
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Side = 280
private const val Scale = 4f

class GlassesMeshTest {
    init {
        registerComposeGraphics()
    }

    private val ink = Paint().apply { color = Color.White }

    private fun drawn(draw: (Canvas) -> Unit): FloatArray {
        val bitmap = ImageBitmap(Side, Side)
        val canvas = Canvas(bitmap)
        canvas.scale(Scale, Scale)
        canvas.translate(Side / Scale / 2, Side / Scale / 2)
        draw(canvas)
        val pixels = bitmap.toPixelMap()
        return FloatArray(Side * Side) { pixels[it % Side, it / Side].alpha }
    }

    private fun meshed(build: InkMesh.() -> Unit): FloatArray = drawn { canvas ->
        val mesh = InkMesh()
        mesh.pixel = 1 / Scale
        mesh.build()
        mesh.draw(canvas, ink)
    }

    private fun stroked(path: Path, width: Float): FloatArray = drawn { canvas ->
        val paint =
            Paint().apply {
                color = Color.White
                style = PaintingStyle.Stroke
                strokeWidth = width
            }
        canvas.drawPath(path, paint)
    }

    private fun filled(path: Path): FloatArray = drawn { it.drawPath(path, ink) }

    // The two soften their edges differently, so a single pixel tells little: a mesh out of place
    // shows in all the ink that is apart.
    private fun assertAlike(name: String, expected: FloatArray, actual: FloatArray) {
        var apart = 0f
        var worst = 0f
        for (k in expected.indices) {
            val d = abs(expected[k] - actual[k])
            apart += d
            worst = max(worst, d)
        }
        val share = apart / expected.sum()
        assertTrue(worst < .51f && share < .045f, "$name: a pixel off by $worst, $share in all")
    }

    private fun path(xs: List<Float>, ys: List<Float>, closed: Boolean): Path =
        Path().apply {
            moveTo(xs[0], ys[0])
            for (k in 1 until xs.size) lineTo(xs[k], ys[k])
            if (closed) close()
        }

    @Test
    fun aLineIsTheStrokeOfItsPoints() {
        val xs = List(25) { 27 * cos(it / 24f * PI.toFloat()) }
        val ys = List(25) { 5 * sin(it / 24f * PI.toFloat()) + 3 * cos(it * .4f) }
        for (width in listOf(.8f, 1.1f, 1.6f)) {
            val mesh = meshed {
                for (k in xs.indices) point(xs[k], ys[k])
                line(width, Color.White)
            }
            assertAlike("$width wide", stroked(path(xs, ys, false), width), mesh)
        }
    }

    @Test
    fun aWideRingIsTheStrokeOfItsOvalAndCoversNothingTwice() {
        val oval = Path().apply { addOval(Rect(-26f, -26 * GlassDepth, 26f, 26 * GlassDepth)) }
        val half = Color.White.copy(alpha = .5f)
        for (width in listOf(1.6f, 3f, 6f)) {
            val mesh = meshed {
                oval(26f, 26 * GlassDepth)
                ring(0f, 0f, width, half)
            }
            assertTrue(mesh.max() < .51f, "$width wide: ${mesh.max()}")
            val whole = FloatArray(mesh.size) { mesh[it] * 2 }
            assertAlike("$width wide", stroked(oval, width), whole)
        }
    }

    @Test
    fun aPinchedRingIsSheared() {
        val xs = List(32) { 24 * (1 + .08f * cos(it * TAU / 8)) * cos(it * TAU / 32) }
        val ys = List(32) { 4 * (1 + .08f * cos(it * TAU / 8)) * sin(it * TAU / 32) }
        val sheared = List(32) { ys[it] + 5 + .2f * xs[it] }
        val mesh = meshed {
            for (k in xs.indices) point(xs[k], ys[k])
            ring(0f, 5f, .9f, Color.White, slope = .2f)
        }
        assertAlike("ring", stroked(path(xs, sheared, true), .9f), mesh)
    }

    @Test
    fun aBandIsItsOutlineDownToItsPoints() {
        val xs = List(9) { it * 7f - 28 }
        val halves =
            List(9) { 1.4f * sin(it / 8f * PI.toFloat()) }
                .mapIndexed { k, h ->
                    if (k == 0 || k == 8) 0f else h
                }
        val outline =
            path(xs + xs.reversed(), halves.map { -it } + halves.reversed(), closed = true)
        val mesh = meshed {
            for (k in xs.indices) point(xs[k], 0f, 0f, 1f, halves[k])
            band(Color.White)
        }
        assertAlike("band", filled(outline), mesh)
    }

    @Test
    fun aBluntBandEndsWhereItSays() {
        val mesh = meshed {
            point(-20f, 0f, 0f, 1f, 3f)
            point(20f, 0f, 0f, 1f, 3f)
            band(Color.White)
        }
        assertAlike("band", filled(Path().apply { addRect(Rect(-20f, -3f, 20f, 3f)) }), mesh)
    }

    @Test
    fun aBandThinnerThanAPixelIsAsFaintAsItIsThin() {
        for (half in listOf(.02f, .06f, .1f)) {
            val mesh = meshed {
                point(-20f, -4f, -.1f, 1f, half)
                point(20f, 0f, -.1f, 1f, half)
                band(Color.White)
            }
            val area = 40 * 2 * half * Scale * Scale
            assertEquals(1f, mesh.sum() / area, .08f, "$half")
        }
    }

    @Test
    fun aDiscIsAnOval() {
        for ((rx, ry) in listOf(.7f to .7f, 1.3f to 1.3f, 4.9f to 1.6f)) {
            val oval = Path().apply { addOval(Rect(-rx, -ry, rx, ry)) }
            val mesh = meshed { disc(0f, 0f, rx, ry, Color.White) }
            assertAlike("$rx by $ry", filled(oval), mesh)
        }
    }

    @Test
    fun aMeshGrowsAndIsEmptiedByDrawing() {
        val mesh = InkMesh()
        repeat(200) { mesh.disc(0f, 0f, 3f, 3f, Color.White) }
        assertEquals(200 * (1 + OvalSteps), mesh.vertices)
        assertEquals(mesh.vertices - 1, mesh.indices.take(mesh.corners).maxOf { it.toInt() })
        drawn { mesh.draw(it, ink) }
        assertEquals(0, mesh.vertices)
        assertEquals(0, mesh.corners)
    }

    @Test
    fun theStreamsTintRunsThroughItsColours() {
        val tint = FlowTint(10f, 30f, listOf(Color.Black, Color.White, Color.Red))
        assertEquals(0xFF000000.toInt(), tint.at(-5f))
        assertEquals(0xFF808080.toInt(), tint.at(15f))
        assertEquals(0xFFFFFFFF.toInt(), tint.at(20f))
        assertEquals(0xFFFF0000.toInt(), tint.at(99f))
    }

    // As the painter lays it: the front edge of the water, from right to left.
    private fun surface(slope: Float, bob: Float): Pair<List<Float>, List<Float>> {
        val half = 26f
        fun rise(u: Float) = slope * u * half + bob * (1 - 2.2f * u * u) * .5f
        val turn = List(25) { it / 24f * PI.toFloat() }
        val xs = listOf(33f) + turn.map { cos(it) * (half + 1.4f) } + -33f
        val ys =
            listOf(rise(1f)) + turn.map { sin(it) * half * GlassDepth + rise(cos(it)) } + rise(-1f)
        return xs to ys
    }

    @Test
    fun theWatersEdgeIsItsOutlineHoweverItRocks() {
        val plain = imageBitmapOf(IntArray(70 * 70) { -1 }, 70, 70)
        val paint =
            Paint().apply {
                color = Color.White
                shader = smoothShader(plain)
            }
        for (slope in listOf(-.42f, 0f, .42f)) {
            for (bob in listOf(-4.5f, 0f, 4.5f)) {
                val (xs, ys) = surface(slope, bob)
                val water = WaterMesh(xs.size)
                for (k in xs.indices) water.top(k, xs[k], ys[k])
                water.shape(30f, 1 / Scale)
                val mesh = drawn { water.draw(it, paint, -35f, -35f, 1f, 1f) }
                val outline = path(xs + listOf(-33f, 33f), ys + listOf(30f, 30f), closed = true)
                assertAlike("slope $slope, bob $bob", filled(outline), mesh)
            }
        }
    }

    // Android 12 can drop a triangle of no size.
    @Test
    fun noTriangleOfTheWaterIsEmpty() {
        for (slope in listOf(-.42f, 0f, .42f)) {
            val (xs, ys) = surface(slope, 4.5f)
            val water = WaterMesh(xs.size)
            for (k in xs.indices) water.top(k, xs[k], ys[k])
            water.shape(30f, 1 / Scale)
            val p = water.positions
            for (corner in water.indices.indices step 3) {
                val (a, b, c) = List(3) { 2 * water.indices[corner + it] }
                val area =
                    (p[b] - p[a]) * (p[c + 1] - p[a + 1]) - (p[c] - p[a]) * (p[b + 1] - p[a + 1])
                assertTrue(abs(area) > 1e-3f, "triangle ${corner / 3}: $area")
            }
        }
    }
}
