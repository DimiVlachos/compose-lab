package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val Width = 320
private const val Height = 560

private val Unread = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f)

private fun holds(x: FloatArray, y: FloatArray, px: Float, py: Float): Boolean {
    val sides =
        List(3) {
            val next = (it + 1) % 3
            (x[next] - x[it]) * (py - y[it]) - (y[next] - y[it]) * (px - x[it])
        }
    return sides.all { it > .01f } || sides.all { it < -.01f }
}

private class BladeBench {
    val shape = leafShapes(listOf(LeafSize(Width.toFloat(), Height.toFloat()))).single()
    val bake = bakeLeaf(shape)
    val gold = paintLeafGold(bake.maps.box, bake.venation, Unread)
    val shader = assertNotNull(compilePixelShader(LeafVeinsShaderSource), "the shader compiles")
    val blade = LeafBlade(shape, bake.maps, shader)

    fun frame(
        p: Float,
        sap: FloatArray = FloatArray(LeafSections),
        chosen: Int = -1,
        background: Color = LeafVeinsColors.Light.paper,
    ): IntArray {
        val image = ImageBitmap(Width, Height)
        val canvas = Canvas(image)
        canvas.drawRect(
            0f,
            0f,
            Width.toFloat(),
            Height.toFloat(),
            Paint().also { it.color = background },
        )
        blade.draw(
            canvas,
            leafLook(p, sap, chosen),
            sap,
            gold,
            LeafVeinsColors.Light,
            dark = false,
            scroll = 0f,
            density = 1f,
        )
        return IntArray(Width * Height).also { image.readPixels(it) }
    }

    fun green(pixels: IntArray, section: Int? = null): Float {
        val cells = bake.venation.cells
        var all = 0
        var green = 0
        for (cell in 0 until cells.count) {
            if (section != null && cells.section[cell] != section) continue
            val x = cells.centres[2 * cell]
            val y = cells.centres[2 * cell + 1]
            val down = y - shape.top
            if (down < 4f || down > shape.length - 4f) continue
            if (abs(x - shape.mx(down)) > shape.hw(down) - 4f) continue
            val pixel = pixels[y.toInt() * Width + x.toInt()]
            val r = pixel shr 16 and 255
            val g = pixel shr 8 and 255
            val b = pixel and 255
            all++
            if (g - max(r * .92f, b.toFloat()) > 26f && g - b > 52) green++
        }
        assertTrue(all > 20, "only $all cells to look at")
        return green / all.toFloat()
    }

    fun holes(pixels: IntArray, background: Color): Int {
        val under = background.toArgb()
        var holes = 0
        var looked = 0
        val indices = blade.indices
        for (i in indices.indices step 3) {
            val corners = IntArray(3) { indices[i + it].toInt() }
            if (corners.any { blade.vertexColours[it] != -1 }) continue
            val x = FloatArray(3) { blade.positions[2 * corners[it]] }
            val y = FloatArray(3) { blade.positions[2 * corners[it] + 1] }
            val column = floor(x.average()).toInt()
            val row = floor(y.average()).toInt()
            if (column !in 0 until Width || row !in 0 until Height) continue
            // A sliver can pass between pixel centres and rightly paint none.
            if (!holds(x, y, column + .5f, row + .5f)) continue
            looked++
            val pixel = pixels[row * Width + column]
            if (listOf(0, 8, 16).all { abs((pixel shr it and 255) - (under shr it and 255)) < 4 }) {
                holes++
            }
        }
        assertTrue(looked > 2_000, "only $looked triangles to look at")
        return holes
    }
}

private val bench by lazy { BladeBench() }

class LeafVeinsShaderTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun theShaderCompiles() {
        assertNotNull(compilePixelShader(LeafVeinsShaderSource))
    }

    @Test
    fun theMapsAreOpaque() {
        val maps = bench.bake.maps
        for (map in listOf(maps.lace, maps.tone, maps.sapA, maps.sapB, bench.gold)) {
            val pixels = IntArray(map.width * map.height)
            map.readPixels(pixels)
            assertTrue(pixels.all { it ushr 24 == 255 })
        }
    }

    @Test
    fun noLineCutsAcrossTheLaceFromTipToFoot() {
        val shape = bench.shape
        val box = bench.bake.box
        val lace = bench.bake.maps!!.lace
        val pixels = IntArray(lace.width * lace.height).also { lace.readPixels(it) }
        fun red(x: Float, y: Float): Int {
            val column = floor((x - box.x) * LaceScale).toInt()
            val row = floor((y - box.y) * LaceScale).toInt()
            return pixels[row * lace.width + column] shr 16 and 255
        }
        fun lit(top: Float, foot: Float): Int =
            (10..190).count {
                val down = it / 200f
                red(lerp(top, foot, down), shape.top + shape.length * down) > 80
            }

        // Every straight line from end to end of the midrib, which itself bows away from them all.
        val most =
            (-12..12).maxOf { atTip ->
                (-12..12).maxOf { atFoot ->
                    lit(
                        shape.mx(0f) + atTip * .25f,
                        shape.mx(shape.length) + atFoot * .25f,
                    )
                }
            }

        assertTrue(most < 181 * .85f, "$most of 181 places on one straight line are lit")
    }

    @Test
    fun everyStageOfThePinchDrawsWithoutGaps() {
        for (p in listOf(.35f, .6f, .78f, 1f)) {
            val pixels = bench.frame(p, background = Color.Magenta)

            val holes = bench.holes(pixels, Color.Magenta)

            assertTrue(holes == 0, "$holes holes at p $p")
        }
    }

    @Test
    fun theLeafIsGreenAtPointSixAndBareAtOne() {
        val green = bench.green(bench.frame(.6f))
        val bare = bench.green(bench.frame(1f))

        assertTrue(green > .9f, "$green is green at p .6")
        assertTrue(bare < .02f, "$bare is still green at p 1")
    }

    @Test
    fun theSapReachesTheTappedSectionFirst() {
        for (tapped in listOf(0, 3, 4)) {
            val sap = FloatArray(LeafSections).also { it[tapped] = .45f }

            val pixels = bench.frame(1f, sap, chosen = tapped)

            val shares = List(LeafSections) { bench.green(pixels, it) }
            val own = shares[tapped]
            assertTrue(own > .2f, "section $tapped has $own green")
            for (other in 0 until LeafSections) {
                if (other != tapped) {
                    assertTrue(own > shares[other] * 1.5f, "section $tapped tapped: $shares")
                }
            }
        }
    }
}
