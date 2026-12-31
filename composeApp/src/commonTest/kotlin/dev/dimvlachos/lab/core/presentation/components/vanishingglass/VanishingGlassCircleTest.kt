package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class VanishingGlassCircleTest {
    @Test
    fun eachFiguresBoundsAreThoseOfItsCover() = runTest {
        val shapes = loadVanishingGlassImages().shapes

        // As the reference drawing has them.
        val expected =
            listOf(
                Rect(.7355555f, .3816666f, .9222222f, .6583333f),
                Rect(.0066666f, .3383333f, .2511111f, .5716666f),
                Rect(.0155555f, .6216666f, .2111111f, .8716666f),
            )
        expected.zip(shapes).forEach { (box, shape) ->
            assertNear(box.left, shape.box.left)
            assertNear(box.top, shape.box.top)
            assertNear(box.right, shape.box.right)
            assertNear(box.bottom, shape.box.bottom)
        }
    }

    @Test
    fun anOutlineRunsClockwiseRoundItsFigureInEvenSteps() = runTest {
        for (shape in loadVanishingGlassImages().shapes) {
            val line = shape.outline
            assertEquals(OutlinePoints * 2, line.size)
            var twiceArea = 0f
            val steps = mutableListOf<Float>()
            for (i in 0 until OutlinePoints) {
                val j = (i + 1) % OutlinePoints
                val u = line[2 * i]
                val v = line[2 * i + 1]
                assertTrue(u in shape.box.left - .01f..shape.box.right + .01f, "u $u")
                assertTrue(v in shape.box.top - .01f..shape.box.bottom + .01f, "v $v")
                twiceArea += u * line[2 * j + 1] - line[2 * j] * v
                steps += hypot((line[2 * j] - u) * .75f, line[2 * j + 1] - v)
            }
            assertTrue(twiceArea > 0, "not clockwise")
            assertTrue(steps.max() < steps.average() * 2, "uneven: ${steps.max()}")
        }
    }

    @Test
    fun ofTwoObjectsTheOneWithMoreOfItselfInsideIsPicked() {
        val left = shape(.1f, .2f, .3f, .4f)
        val right = shape(.5f, .6f, .7f, .8f)

        // All of the second, and three quarters of the first.
        val loop = square(.15f, .0f, 1f, 1f)

        assertEquals(1, pick(loop, listOf(left, right)) { true })
        assertEquals(0, pick(loop, listOf(left, right)) { it == 0 })
    }

    @Test
    fun lessThanHalfOfAnObjectPicksNothing() {
        val shapes = listOf(shape(.1f, .2f, .3f, .4f))

        assertNull(pick(square(.35f, 0f, 1f, 1f), shapes) { true })
        assertEquals(0, pick(square(.2f, 0f, 1f, 1f), shapes) { true })
    }

    @Test
    fun aTapFindsTheObjectUnderItAndNoneInTheSky() = runTest {
        val shapes = loadVanishingGlassImages().shapes

        shapes.forEachIndexed { i, shape ->
            val middle = shape.points.size / 4
            assertEquals(i, hit(shape.points[2 * middle], shape.points[2 * middle + 1], shapes))
        }
        assertNull(hit(.5f, .1f, shapes))
    }

    @Test
    fun aCircleTurnsOntoTheOutlineStartingNearestItsOwnStart() {
        val outline = resample(square(.2f, .2f, .6f, .6f), OutlinePoints)

        // Drawn from the bottom right corner, against the clock.
        val morph = morphOnto(floatArrayOf(.6f, .6f, .6f, .2f, .2f, .2f, .2f, .6f), outline)

        assertNear(.6f, morph.to[0], .03f)
        assertNear(.6f, morph.to[1], .03f)
        assertNear(morph.from[0], morph.to[0], .05f)
        assertNear(.75f, morph.seconds)
    }

    @Test
    fun aMissShrinksTowardsItsMiddle() {
        val morph = morphAway(square(.2f, .2f, .6f, .6f))

        assertTrue(morph.miss)
        assertNear(.45f, morph.seconds)
        assertNear(.4f + (morph.from[0] - .4f) * .55f, morph.to[0], .01f)
    }

    private fun assertNear(expected: Float, actual: Float, by: Float = .0001f) =
        assertTrue(abs(expected - actual) <= by, "$actual, not $expected")

    private fun square(left: Float, top: Float, right: Float, bottom: Float) =
        floatArrayOf(left, top, right, top, right, bottom, left, bottom)

    // Ten by ten points spread over a box.
    private fun shape(left: Float, top: Float, right: Float, bottom: Float): ObjectShape {
        val points = FloatArray(200)
        for (i in 0 until 100) {
            points[2 * i] = left + (right - left) * (i % 10 + .5f) / 10
            points[2 * i + 1] = top + (bottom - top) * (i / 10 + .5f) / 10
        }
        return ObjectShape(Rect(left, top, right, bottom), points, FloatArray(0))
    }
}
