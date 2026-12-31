package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun scaled(rect: Rect) = Rect(rect.topLeft * Dpr, rect.size * Dpr)

internal val PixelLayout =
    with(ReferenceLayout) {
        GeodeLayout(
            cell = scaled(cell),
            area = scaled(area),
            restUnit = restUnit * Dpr,
            openUnit = openUnit * Dpr,
            cellRadius = cellRadius * Dpr,
            areaRadius = areaRadius * Dpr,
        )
    }

private val FlatFace by lazy { solid(190, 170, 200, 672, 948) }

private fun flatSimple(sand: ImageBitmap) =
    GeodeSimpleMaps(
        faces = List(5) { FlatFace },
        skin = GeodeSkin(solid(150, 150, 150, 512, 512), Color(.5f, .5f, .5f)),
        sand = sand,
    )

private fun flatStill(open: Float) =
    GeodeStoneFrame(geodePose(open, PixelLayout), sandDim = .46f, lit = 0f, spill = 0f)

// The shader's sand has pebbles the version without shaders leaves out.
private class NoPebbles(private val real: PixelShader) : PixelShader by real {
    override fun set(name: String, values: FloatArray) =
        real.set(name, if (name == "pebbles") FloatArray(values.size) { 100f } else values)
}

private val Bare by lazy {
    GeodeStoneShader(NoPebbles(assertNotNull(compilePixelShader(GeodeStoneSource))))
}

private fun shaded(frame: GeodeStoneFrame, maps: GeodeMaps): IntArray = rendered {
    with(Bare) { drawStone(frame, maps, Photos) }
}

private fun simple(frame: GeodeStoneFrame, maps: GeodeSimpleMaps): IntArray {
    val stone = GeodeStoneSimple(maps)
    return rendered { with(stone) { drawStone(frame) } }
}

class GeodeStoneSimpleRenderTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun theOutlineIsTheShadersWithNoGapInside() {
        val green = solid(0, 255, 0, 256, 256)
        val flat = flatMaps(sand = solid(0, 255, 0))
        for (open in listOf(0f, .12f, .3f, .6f, 1f)) {
            val frame = flatStill(open)
            val theirs = shaded(frame, flat)
            val mine = simple(frame, flatSimple(green))
            val inside = frame.pose.tile.deflate(4f)

            fun isStone(pixels: IntArray, x: Int, y: Int): Boolean {
                val p = pixels[y * Wide + x]
                return !(p.green() > p.red() + 8 && p.green() > p.blue() + 8)
            }
            // 1.5 dp, in whole pixels.
            val near = 2
            var off = 0
            var stones = 0
            for (y in inside.top.toInt() + near..inside.bottom.toInt() - near) {
                for (x in inside.left.toInt() + near..inside.right.toInt() - near) {
                    if (isStone(theirs, x, y)) stones++
                    if (isStone(theirs, x, y) == isStone(mine, x, y)) continue
                    var onTheEdge = false
                    for (dy in -near..near) {
                        for (dx in -near..near) {
                            if (isStone(theirs, x + dx, y + dy) != isStone(theirs, x, y)) {
                                onTheEdge = true
                            }
                        }
                    }
                    if (!onTheEdge) off++
                }
            }

            assertTrue(stones > 5000, "o $open: a stone of $stones px")
            assertTrue(off == 0, "o $open: $off px more than 1.5 dp off the outline")
        }
    }

    @Test
    fun theClosedSeamBendsAsTheShadersDoes() {
        val frame = flatStill(0f)
        val theirs = shaded(frame, flatMaps(sand = solid(0, 0, 0)))
        val mine = simple(frame, flatSimple(solid(0, 0, 0, 256, 256)))
        val pose = frame.pose

        // The middle of the darkness within 3 dp of where the seam should be.
        fun seamAt(pixels: IntArray, x: Int, about: Float): Float {
            val reach = (3f * Dpr).toInt()
            val rows = (about.toInt() - reach)..(about.toInt() + reach)
            val lights = rows.map { pixels[it * Wide + x].light() }
            val from = lights.first()
            val to = lights.last()
            var sum = 0f
            var weight = 0f
            rows.forEachIndexed { i, y ->
                val surround = from + (to - from) * i / (lights.size - 1f)
                val dark = maxOf(0f, surround - lights[i] - 6f)
                sum += dark * (y + .5f)
                weight += dark
            }
            assertTrue(weight > 10f, "a seam at $x, $about")
            return sum / weight
        }

        for (step in -8..8 step 2) {
            val along = step / 10f
            val bend = -geodeBend(along)
            val at =
                pose.center +
                    Offset(
                        cos(pose.tilt) * along - sin(pose.tilt) * bend,
                        sin(pose.tilt) * along + cos(pose.tilt) * bend,
                    ) * pose.unit
            val apart = abs(seamAt(theirs, at.x.toInt(), at.y) - seamAt(mine, at.x.toInt(), at.y))

            assertTrue(apart <= .5f * Dpr, "$along of a unit along: $apart px apart")
        }
    }
}
