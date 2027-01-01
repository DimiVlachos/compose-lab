package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val Width = 328f

private fun ImageBitmap.argb(x: Int, y: Int): Int {
    val one = IntArray(1)
    readPixels(one, x, y, 1, 1)
    return one[0]
}

private fun ImageBitmap.all(): IntArray = IntArray(width * height).also { readPixels(it) }

private fun Int.alpha() = this ushr 24

private fun Int.brightness() = (this shr 16 and 255) + (this shr 8 and 255) + (this and 255)

class SinkPlugBakeTest {
    init {
        registerComposeGraphics()
    }

    private val geometry = SinkPlugGeometry(Width)
    private val light = bakeSinkPlug(Width, 2f, SinkPlugColors.Light)

    // A pixel of the basin picture at a place in the field, in dp.
    private fun SinkPlugPictures.basinAt(x: Float, y: Float): Int =
        basin.argb(((x + BasinLeft) * scale).toInt(), ((y + BasinTop) * scale).toInt())

    @Test
    fun theBasinIsAnOpaqueBowlOnItsShadow() {
        assertEquals((Width.toInt() + 32) * 2, light.basin.width)
        assertEquals(96 * 2, light.basin.height)
        assertEquals(255, light.basinAt(100f, 30f).alpha())
        assertEquals(255, light.basinAt(2f, 30f).alpha())
        assertTrue(light.basinAt(-12f, -10f).alpha() < 40)
        assertTrue(light.basinAt(100f, 62f).alpha() in 20..200, "no shadow below")
        assertTrue(light.basinAt(100f, 30f).brightness() > 600)
    }

    @Test
    fun theDrainIsSunkIntoIt() {
        val hole = light.basinAt(geometry.drainX + 6f, geometry.drainY + 2f)

        assertTrue(hole.brightness() < 450, hole.toUInt().toString(16))
        assertTrue(light.basinAt(geometry.drainX - 13f, geometry.drainY).alpha() == 255)
    }

    @Test
    fun theDarkBasinIsDark() {
        val dark = bakeSinkPlug(Width, 2f, SinkPlugColors.Dark)

        assertTrue(dark.basinAt(100f, 30f).brightness() < 250)
    }

    @Test
    fun theMetalIsRound() {
        assertEquals(64, light.plug.width)
        assertEquals(255, light.plug.argb(32, 32).alpha())
        assertEquals(0, light.plug.argb(0, 0).alpha())
        assertEquals(6, light.bead.width)
        assertEquals(0, light.bead.argb(0, 0).alpha())
        assertTrue(light.bead.argb(2, 2).alpha() > 200)
    }

    @Test
    fun theBakeIsNeverFinerThanThreeToTheDp() {
        assertEquals(3f, bakeSinkPlug(Width, 4f, SinkPlugColors.Light).scale)
    }

    @Test
    fun theSimpleVersionHasWaterLightAndAWhirl() {
        val water = light.water!!

        assertEquals(light.basin.width, water.basin.width)
        val x = ((100f + BasinLeft) * 2).toInt()
        val y = ((30f + BasinTop) * 2).toInt()
        val wet = water.basin.argb(x, y)
        assertEquals(255, wet.alpha())
        assertTrue(wet.brightness() < light.basin.argb(x, y).brightness())
        assertTrue((wet and 255) > (wet shr 16 and 255), "not bluer than the porcelain")
        assertTrue(water.lightA.all().any { it.alpha() > 40 })
        assertTrue(water.lightB.all().any { it.alpha() > 40 })
        assertEquals(0, water.whirl.argb(0, 0).alpha())
        assertTrue(water.whirl.all().any { it.alpha() > 40 })
    }

    @Test
    fun theShaderVersionBakesNoWater() {
        assertNull(bakeSinkPlug(Width, 2f, SinkPlugColors.Light, shaders = true).water)
    }

    @Test
    fun bakedInFourItIsTheSamePicture() = runTest {
        val four = bakeSinkPlugInFour(Width, 2f, SinkPlugColors.Light)

        assertContentEquals(light.basin.all(), four.basin.all())
        assertContentEquals(light.water!!.basin.all(), four.water!!.basin.all())
    }
}
