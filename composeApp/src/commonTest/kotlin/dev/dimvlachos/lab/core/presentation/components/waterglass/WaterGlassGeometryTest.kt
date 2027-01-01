package dev.dimvlachos.lab.core.presentation.components.waterglass

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A character is about this much of its size wide, in Instrument Sans Bold.
private const val CharacterWidth = .56f

class WaterGlassGeometryTest {
    private val cities = listOf("Boston" to "Denver", "San Francisco" to "Philadelphia")

    private val plans =
        listOf(
            glassPlan(360f, 588f),
            glassPlan(411f, 803f),
            glassPlan(320f, 488f),
            wideGlassPlan(352f, 270f, 52f),
            wideGlassPlan(490f, 330f, 52f),
        )

    @Test
    fun portraitKeepsThePrototypesSizesLessItsStatusBar() {
        val plan = glassPlan(411f, 857f)

        assertNear(43.38f, plan.radius)
        assertNear(151.84f, plan.height)
        // The prototype's own 253.8, less the 34 of its status bar.
        assertNear(219.84f, plan.foot)
        assertNear(61.38f, plan.first)
        assertNear(288.23f, plan.travel)
        assertNear(116.77f, plan.rowFrom)
        assertNear(18f, plan.rowTo)
        assertNear(276.23f, plan.rowWidth)
        assertNear(289f, plan.cardTop)
    }

    @Test
    fun onAWideStageTheGlassFitsItsHeightToo() {
        for (titleFoot in listOf(52f, 60f)) {
            val plan = wideGlassPlan(352f, 270f, titleFoot)

            assertTrue(plan.radius >= 24f, "${plan.radius}")
            val rim = plan.foot - 3.77f * plan.radius
            val light = plan.foot + 1.32f * plan.radius
            assertTrue(rim >= titleFoot, "rim at $rim under a title ending at $titleFoot")
            assertTrue(plan.foot < 270f)
            assertTrue(light <= 270f, "the light ends at $light")
        }
        assertNear(37.16f, wideGlassPlan(352f, 270f, 52f).radius)
        assertTrue(abs(wideGlassPlan(352f, 270f, 52f).foot + 1.32f * 37.16f - 247f) < 1f)
    }

    @Test
    fun theRowTheGlassAndTheArrowNeverOverlap() {
        for (plan in plans + glassPlan(640f, 700f)) {
            assertTrue(plan.first + plan.radius <= plan.rowFrom)
            assertTrue(plan.first + plan.travel - plan.radius >= plan.rowTo + plan.rowWidth)
            for ((a, b) in cities) for (fontScale in listOf(1f, 2f)) {
                val size = CharacterWidth * plan.nameSize * fontScale
                val fit = rowFit(plan, a.length * size, b.length * size)
                val gap = 7.9f * plan.scale
                val where = "$a at ${plan.width}, font scale $fontScale"
                assertTrue(fit.scale in .6f..1f, "$where: ${fit.scale}")
                val arrow = plan.arrowLeft(fit.leftWidth, fit.rightWidth)
                assertTrue(fit.leftWidth + gap <= arrow, where)
                assertTrue(arrow + plan.arrowWidth + gap <= plan.rowWidth - fit.rightWidth, where)
            }
        }
    }

    @Test
    fun shortNamesKeepThePrototypesSizeAndLongOnesShareASmallerOne() {
        val plan = glassPlan(411f, 803f)

        val short = rowFit(plan, 97f, 100f)
        assertEquals(1f, short.scale)
        assertEquals(97f, short.leftWidth)
        // The prototype's own: halfway between the names.
        val halfway = (97f + plan.rowWidth - 100f) / 2
        assertNear(halfway - plan.arrowWidth / 2, plan.arrowLeft(97f, 100f))

        val long = rowFit(plan, 180f, 160f)
        assertTrue(long.scale < 1f && long.scale > .6f)
        assertNear(180f * long.scale, long.leftWidth)
        assertNear(160f * long.scale, long.rightWidth)
    }

    @Test
    fun atEitherEndEveryLetterIsOpenAndOnWholePixels() {
        val density = 3.5f
        for (plan in plans) {
            for (q in listOf(0f, 1f)) {
                for (x in listOf(0f, 1f, 40.3f, plan.rowWidth - 24f)) {
                    val left = plan.rowAt(q) + x
                    val side = q.roundToInt()
                    assertEquals(1f, plan.opened(side, left + 12f, 24f, q), "$x at $q")
                    assertEquals(0f, plan.opened(1 - side, left + 12f, 24f, q), "$x at $q")
                    val pixel = snapped(left, density, q)
                    assertEquals(pixel.roundToInt().toFloat(), pixel)
                }
            }
        }
        assertEquals(10.15f * 2, snapped(10.15f, 2f, .5f))
    }

    @Test
    fun theWaterLooksAtTheFarEndOfTheRow() {
        val plan = glassPlan(411f, 803f)

        for (q in listOf(0f, .3f, 1f)) {
            val middle = plan.rowAt(q) + plan.rowWidth / 2
            assertNear(2 * middle - plan.glassAt(q), plan.aim(q))
        }
    }

    @Test
    fun eachTextRollsOverItsOwnPartOfTheWay() {
        for (delay in listOf(.05f, .18f, .34f, .55f, .95f)) {
            assertEquals(0f, rollProgress(delay / 1.42f - .001f, delay))
            assertEquals(1f, rollProgress((delay + .42f) / 1.42f + .001f, delay))
            assertNear(.5f, rollProgress((delay + .21f) / 1.42f, delay))
        }
        assertEquals(0f, rollProgress(-.05f, .05f))
        assertEquals(1f, rollProgress(1.05f, .95f))
    }

    @Test
    fun aFingerFindsTheGlassWhereItIsDrawn() {
        val plan = glassPlan(411f, 803f)
        val y = plan.foot - plan.height / 2
        val middle = plan.glassAt(.5f)

        assertTrue(plan.onGlass(middle + plan.radius + 13f, y, .5f))
        assertTrue(!plan.onGlass(middle + plan.radius + 15f, y, .5f))
        assertTrue(!plan.onGlass(plan.first, y, .5f))
        assertTrue(!plan.onGlass(middle, plan.top - 15f, .5f))
        assertTrue(!plan.onGlass(middle, plan.foot + 19f, .5f))
        // Where it rests it reaches to the screen's edge.
        assertTrue(plan.onGlass(1f, y, 0f))
        assertTrue(plan.onGlass(410f, y, 1f))
        assertTrue(!plan.onGlass(410f, y, 0f))
    }

    @Test
    fun theRestingBoxesReachTheirEdgesAndAreShortEnoughForTheSystem() {
        for (plan in plans + glassPlan(800f, 1200f)) {
            val left = plan.restingBox(0)
            val right = plan.restingBox(1)

            assertEquals(0f, left.left)
            assertNear(plan.first + plan.radius, left.right)
            assertNear(plan.first + plan.travel - plan.radius, right.left)
            assertNear(plan.width, right.right)
            assertTrue(left.height <= 194f && right.height <= 194f, "${left.height}")
            assertTrue(left.top >= plan.top - 14f && left.bottom <= plan.foot + 18.01f)
        }
    }

    private fun assertNear(expected: Float, actual: Float) =
        assertTrue(abs(expected - actual) < .05f, "expected $expected, was $actual")
}
