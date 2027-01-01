package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Width = 411f
private const val Height = 811f
private const val Anchor = Width - 74f

private fun ImageBitmap.all(): IntArray =
    IntArray(width * height).also { readPixels(it, width = width, height = height) }

private fun channels(argb: Int) = List(4) { argb ushr (24 - 8 * it) and 255 }

private fun apart(a: Int, b: Int): Int =
    channels(a).zip(channels(b)).maxOf { (one, other) -> abs(one - other) }

// What the prototype lays over the page, as its screen blends it: multiplied in light, hard light
// in
// dark.
private fun prototype(page: Float, c: Float, channel: Int, dark: Boolean): Float {
    if (!dark) {
        val thick = listOf(.012f * c + .03f * c * c, .225f * c + .02f * c * c, .6f * c)[channel]
        return page * exp(-thick)
    }
    val m =
        when (channel) {
            0 -> 1f - .5f * exp(-.105f * c * (1f + .22f * c))
            1 -> .5f * exp(-.125f * c)
            else -> .5f * exp(-.66f * c)
        }
    return if (m <= .5f) 2f * m * page else 1f - 2f * (1f - m) * (1f - page)
}

private fun liquidAt(strength: Float) =
    TeaSteepLiquid(Width, Height, Anchor).apply { tint.fill(strength) }

private fun pulled(): Pair<TeaSteepLiquid, TeaInput> {
    val state = TeaSteepState().apply { size(Width, Height) }
    val liquid = TeaSteepLiquid(Width, Height, Anchor)
    val input = TeaInput()
    state.down(Anchor, 120f, 1L)
    for (i in 1..40) {
        state.move(Anchor, 120f + 8f * i, 1L)
        state.step(1f / 60f)
        if (state.take(input)) liquid.step(input)
    }
    return liquid to input
}

class TeaSteepPictureTest {
    @Test
    fun theTintsAreThePrototypes() {
        for (dark in listOf(false, true)) {
            for (i in 0..340) {
                val strength = i * .01f
                val tint = channels(teaTint(strength, dark))
                assertEquals(255, tint[0])
                for (channel in 0..2) {
                    for (page in listOf(0f, .3f, 1f)) {
                        val share = tint[channel + 1] / 255f
                        val added = if (dark && channel == 0) 1f - share else 0f
                        val off = page * share + added - prototype(page, strength, channel, dark)
                        assertTrue(abs(off) < 1.5f / 255f, "$dark $strength $channel: $off")
                    }
                }
            }
        }
    }

    @Test
    fun anEvenLiquidGivesTheFlatColourEverywhere() {
        for (dark in listOf(false, true)) {
            for (step in listOf(0, 1, 17, TeaSteps)) {
                val strength = step.toFloat() / TeaSteps
                val picture = TeaSteepPicture(liquidAt(strength))
                picture.paint(TeaInput().also { it.dark = dark })
                picture.commit()
                val flat = teaTint(strength, dark)

                assertEquals(dark, picture.dark)
                assertNull(picture.column)
                assertEquals((Width / 3f).roundToInt(), picture.page.width)
                assertEquals((Height / 3f).roundToInt(), picture.page.height)
                assertTrue(picture.page.all().all { it == flat })
            }
        }
    }

    @Test
    fun theStrandsColumnIsPaintedWhereItIsShown() {
        val (liquid, input) = pulled()
        val picture = TeaSteepPicture(liquid)
        picture.paint(input)
        picture.commit()
        val column = assertNotNull(picture.column)
        val perRow = Height / liquid.strandRows

        assertEquals(liquid.strandColumns, column.width)
        assertEquals(liquid.strandRows, column.height)
        assertEquals(liquid.left, picture.columnLeft)
        assertTrue(picture.columnTop < liquid.firstStrand * perRow || liquid.firstStrand == 0)
        assertTrue(picture.columnBottom > (liquid.lastStrand + 1) * perRow)

        // One row more than is shown, as enlarging it smoothly reads the next one.
        val pixels = column.all()
        val first = max(0, (picture.columnTop / perRow).roundToInt() - 1)
        val last = (picture.columnBottom / perRow).roundToInt()
        for (row in first..last) {
            for (x in 0 until column.width) {
                assertEquals(255, pixels[row * column.width + x] ushr 24)
            }
        }
    }

    @Test
    fun theTwoPicturesMeetWhereThereAreNoStrands() {
        val (liquid, input) = pulled()
        liquid.strands.fill(0f)
        val picture = TeaSteepPicture(liquid)
        picture.paint(input)
        picture.commit()
        val column = assertNotNull(picture.column)
        val fine = column.all()
        val coarse = picture.page.all()
        val perRow = Height / column.height
        val rows = (picture.columnTop / perRow).toInt()..(picture.columnBottom / perRow).toInt()
        for (row in rows) {
            for (x in 0 until column.width) {
                val across = liquid.left + (x + .5f) * (Width - liquid.left) / column.width
                val down = (row + .5f) * perRow
                val at =
                    (down / Height * picture.page.height).toInt() * picture.page.width +
                        (across / Width * picture.page.width).toInt()
                assertTrue(apart(fine[row * column.width + x], coarse[at]) < 14)
            }
        }
    }

    @Test
    fun strandsShowInTheColumnOnly() {
        val (liquid, input) = pulled()
        val picture = TeaSteepPicture(liquid)
        picture.paint(input)
        picture.commit()
        val withThem = assertNotNull(picture.column).all()
        val page = picture.page.all()
        val strongest = liquid.strands.indices.maxBy { liquid.strands[it] }
        liquid.strands.fill(0f)
        picture.paint(input)
        picture.commit()
        val without = assertNotNull(picture.column).all()

        assertTrue(page.contentEquals(picture.page.all()))
        assertTrue((without[strongest] and 255) > (withThem[strongest] and 255) + 20)
    }

    @Test
    fun aRingBendsTheTintAroundItAndNowhereElse() {
        val strength = .6f
        val picture = TeaSteepPicture(liquidAt(strength))
        val input = TeaInput()
        input.ringCount = 1
        input.ringX[0] = 150f
        input.ringY[0] = 400f
        input.ringAge[0] = .5f
        input.ringReach[0] = 190f
        picture.paint(input)
        picture.commit()
        val pixels = picture.page.all()
        val width = picture.page.width
        val flat = teaTint(strength, false)
        val radius = 190f * (1f - exp(-.95f))
        fun at(x: Float, y: Float) = pixels[(y / 3f).toInt() * width + (x / 3f).toInt()]

        assertTrue(apart(flat, at(150f + radius, 400f)) > 4)
        assertTrue(apart(flat, at(150f, 400f - radius)) > 4)
        assertEquals(flat, at(150f, 700f))
        assertEquals(flat, at(400f, 400f))
    }

    @Test
    fun aPaintedPictureIsNotShownBeforeItIsCommitted() {
        val picture = TeaSteepPicture(liquidAt(.5f))
        picture.paint(TeaInput())
        picture.commit()
        val before = picture.page.all()
        picture.paint(TeaInput().also { it.dark = true })

        assertEquals(false, picture.dark)
        assertEquals(teaTint(.5f, false), before[0])
        assertTrue(before.contentEquals(picture.page.all()))
        picture.commit()
        assertEquals(true, picture.dark)
        assertEquals(teaTint(.5f, true), picture.page.all()[0])
    }
}
