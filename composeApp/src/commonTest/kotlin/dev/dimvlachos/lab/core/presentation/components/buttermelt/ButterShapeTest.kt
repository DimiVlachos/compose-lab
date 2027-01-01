package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal val butterNoise by lazy { ButterNoise() }

internal val testLayout = ButterLayout(360f, 690f, density = 2f)

internal val testName =
    ButterName(
        width = 140f,
        centreX = -86f,
        centreY = 10f,
        pictureWidth = 160f,
        pictureHeight = 36f,
        inkWidth = 320,
        inkHeight = 72,
        smallWidth = 688,
        smallHeight = 124,
    )

internal fun posed(
    f: Float = 0f,
    m: Float = 0f,
    dx: Float = 0f,
    thin: Float = 0f,
    row: Int = 1,
    time: Float = 2f,
    cool: Float = 0f,
    reduced: Boolean = false,
    shape: ButterShape = ButterShape(),
): ButterShape {
    val body = ButterBody(ButterRow(row, butterRecipes()[row]))
    body.f = f
    body.m = m
    body.dx = dx
    body.thin = thin
    shape.set(
        body,
        testLayout,
        rowTop = 130f,
        panY = testLayout.panRest,
        time,
        cool,
        testName,
        reduced,
    )
    shape.outline(butterNoise)
    return shape
}

class ButterShapeTest {
    @Test
    fun atRestTheShapeIsTheRowsRectangle() {
        val shape = posed()

        assertEquals(testLayout.rowCentre, shape.cx, .001f)
        assertEquals(130f + 31f, shape.cy, .001f)
        assertEquals(344f / 2, shape.hw, .001f)
        assertEquals(31f, shape.hd, .001f)
        for (i in 0 until ButterColumns) {
            val x = abs(shape.outline[i * 6])
            val y = abs(shape.outline[i * 6 + 1])
            assertTrue(x <= shape.hw + .5f && y <= shape.hd + .5f)
            assertTrue(x >= shape.hw - .5f || y >= shape.hd - .5f, "$x, $y is inside")
        }
    }

    @Test
    fun aRowBecomesButterOnItsWay() {
        assertEquals(0f, posed().s)
        assertEquals(.5f, posed(dx = 150f).s, .001f)
        val landed = posed(f = 1f)
        assertEquals(1f, landed.s)
        assertEquals(91f, landed.hw, .001f)
        assertEquals(29f, landed.hd, .001f)
        assertEquals(24f, landed.hh, .001f)
        assertEquals(testLayout.patX, landed.cx, .001f)
    }

    @Test
    fun meltedThereIsNoPat() {
        val gone = posed(f = 1f, m = 1f, thin = 1f)

        assertEquals(0f, gone.hh)
        assertTrue(!gone.live)
        assertEquals(0f, gone.bubbles)
    }

    @Test
    fun theOutlineIsWrittenIntoTheSameArray() {
        val shape = posed(f = 1f, m = .2f)
        val outline = shape.outline
        val blobs = shape.blobs

        posed(f = 1f, m = .6f, shape = shape)

        assertSame(outline, shape.outline)
        assertSame(blobs, shape.blobs)
    }
}
