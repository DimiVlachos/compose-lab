package dev.dimvlachos.lab.core.presentation.components.waterglass

import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val Themes = listOf(WaterGlassColors.Light, WaterGlassColors.Dark)

private fun Int.alpha() = this ushr 24

private fun Int.channels() = intArrayOf(this shr 16 and 255, this shr 8 and 255, this and 255)

class WaterGlassBakeTest {
    // Half the usual size and one pixel to a dp, so that the bake takes little time.
    private val plan = glassPlan(200f, 500f)

    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun theGlassIsOpaqueInsideItsOutlineAndClearOutsideIt() = runTest {
        val light = traceTableLight(coroutineContext)
        for (colors in Themes) {
            for (picture in bakeGlasses(plan, 200f, 1f, colors, light, coroutineContext)) {
                val middle =
                    picture.pixels[picture.width * (picture.height / 2) + picture.width / 2]
                assertEquals(255, middle.alpha())
                assertEquals(0, picture.pixels[0].alpha())
                assertEquals(0, picture.pixels[picture.pixels.size - 1].alpha())
                val edge = picture.pixels.count { it.alpha() in 1..254 }
                assertTrue(edge > 40, "a smooth edge: $edge")
            }
        }
    }

    @Test
    fun clearPixelsByTheOutlineCarryItsColour() = runTest {
        val light = traceTableLight(coroutineContext)
        val pictures =
            bakeGlasses(plan, 200f, 1f, WaterGlassColors.Light, light, coroutineContext) +
                bakeTable(plan, 200f, WaterGlassColors.Light, light, coroutineContext)
        for (picture in pictures.take(2)) {
            var checked = 0
            val w = picture.width
            for (y in 0 until picture.height) for (x in 0 until w) {
                val pixel = picture.pixels[y * w + x]
                if (pixel.alpha() != 0) continue
                val near = mutableListOf<Int>()
                for (dy in -2..2) for (dx in -2..2) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx !in 0 until w || ny !in 0 until picture.height) continue
                    val other = picture.pixels[ny * w + nx]
                    if (other.alpha() != 0) near += other and 0xFFFFFF
                }
                if (near.isEmpty()) continue
                checked++
                assertTrue(pixel and 0xFFFFFF in near, "at $x, $y")
            }
            assertTrue(checked > 100, "$checked")
        }
    }

    @Test
    fun noiseMovesNoValueByMoreThanOneLevel() {
        var moved = 0
        for (i in 0..2000) {
            val value = i / 2000f
            val plain = (value * 255).roundToInt()
            val noisy = dithered(value, i % 61, i % 53)
            assertTrue(abs(noisy - plain) <= 1, "$value: $noisy")
            assertTrue(noisy in 0..255)
            if (noisy != plain) moved++
        }
        assertTrue(moved > 200, "$moved")
    }

    @Test
    fun theWallKeepsItsGradientUnderTheNoise() = runTest {
        for (colors in Themes) {
            val wall = bakeWall(200f, 2f, colors)
            assertEquals(400, wall.width)
            assertEquals(64, wall.height)
            var worst = 0f
            for (x in 0 until wall.width) {
                val sum = FloatArray(3)
                for (y in 0 until wall.height) {
                    val pixel = wall.pixels[y * wall.width + x]
                    assertEquals(255, pixel.alpha())
                    val channels = pixel.channels()
                    for (c in 0 until 3) sum[c] += channels[c].toFloat()
                }
                val truth = wallColour(colors, (x + .5f) / wall.width)
                for (c in 0 until 3) {
                    worst = max(worst, abs(sum[c] / wall.height - truth[c] * 255))
                }
            }
            assertTrue(worst < .25f, "$worst")
        }
    }

    @Test
    fun theTablePictureIsClearAtItsEdgesAndDarkensOrLightsWhereItShows() = runTest {
        val light = traceTableLight(coroutineContext)
        for (colors in Themes) {
            val table = bakeTable(plan, 200f, colors, light, coroutineContext)
            assertEquals(0, table.pixels[0].alpha())
            val shown = table.pixels.count { it.alpha() > 40 }
            assertTrue(shown > 300, "$shown")
        }
    }

    @Test
    fun theMirrorMapSeesTheOtherSideOfTheRow() {
        val map = bakeMirror(plan, WaterGlassColors.Light)

        assertEquals(37, map.columns)
        assertEquals(21, map.rows)
        var seen = 0
        var mirrored = 0
        for (i in 0 until map.columns * map.rows) {
            if (map.ink[i] == 0) continue
            assertEquals(255, map.ink[i].alpha())
            seen++
            val x = map.at[i * 2]
            if (abs(x) > plan.radius * .15f && abs(x) < plan.radius * .6f) {
                if (x * map.sees[i * 2] < 0) mirrored++
            }
        }
        assertTrue(seen > 200, "$seen")
        assertTrue(mirrored > 50, "$mirrored")
    }

    @Test
    fun theBakeMakesEveryPictureForItsSize() = runTest {
        val light = traceTableLight(coroutineContext)
        val art = bakeWaterGlass(plan, 200f, 5f, WaterGlassColors.Dark, light, coroutineContext)

        assertEquals(3f, art.scale)
        assertEquals(art.left.width, art.right.width)
        assertTrue(art.left.width >= 2.1f * plan.radius * 3)
        assertTrue(art.left.height >= 4.02f * plan.radius * 3)
        assertEquals(1000, art.wall.width)
        assertTrue(art.table.width >= 8.5f * plan.radius * 2)
    }
}
