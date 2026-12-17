package dev.dimvlachos.lab.core.presentation.components.underdrawing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class UnderDrawingSketchTest {
    private class Recorder : PathSink {
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()

        override fun moveTo(x: Float, y: Float) {
            xs += x
            ys += y
        }

        override fun lineTo(x: Float, y: Float) {
            xs += x
            ys += y
        }

        val length: Float
            get() =
                (1 until xs.size)
                    .sumOf { i -> hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]).toDouble() }
                    .toFloat()
    }

    private val posts =
        listOf(
            UnderDrawingPost(
                PostKind.Hero,
                "MB",
                Color.Red,
                "Maren Brooks",
                "Asheville, NC · 2h",
                "Sunrise at Craggy Pinnacle",
                "A short climb through rhododendron tunnels. Leave by 5:30 and the clouds sit below you.",
                "♡ 214     1.4 mi     Easy",
                PostArt.Ridge,
            ),
            UnderDrawingPost(
                PostKind.Row,
                "DO",
                Color.Blue,
                "Dev Okafor",
                "Black Mountain",
                "Paddle Hollow Lake at dusk",
                null,
                "♡ 98 · Copper Kettle Outfitters",
                PostArt.Lake,
            ),
        )

    private fun layout(measurer: TextMeasurer) =
        layoutUnderDrawing(posts, 380f, 90f, measurer, Density(2.5f)) { _, w, h ->
            ArtOutline(
                listOf(
                    Contour.Poly(floatArrayOf(0f, h * .5f, w * .5f, h * .3f, w, h * .5f)),
                    Contour.Circle(w * .7f, h * .3f, 6f),
                ),
                w * .5f,
                h * .4f,
            )
        }

    @Test
    fun eachRuleIsAsLongAsTheLineWrittenOnIt() = runComposeUiTest {
        lateinit var measurer: TextMeasurer
        setContent { measurer = rememberTextMeasurer() }
        waitForIdle()
        val l = layout(measurer)
        assertEquals(2, l.cards.size)
        assertEquals(100f, l.cards[0].y)
        for (card in l.cards) {
            assertTrue(card.lines.size >= 3, "${card.lines.size}")
            for (ln in card.lines) {
                val b = ln.block
                val measured = ceil((b.getLineRight(ln.line) - b.getLineLeft(ln.line)) / 2.5f) + 3f
                assertEquals(measured, ln.w)
                val rule = ln.rule.line!!
                assertEquals(ln.x + 1f, rule.x0)
                val end = rule.x0 + rule.length
                assertTrue(
                    end >= ln.x + ln.w * .9f - .01f && end <= ln.x + ln.w * 1.02f + .01f,
                    "$end",
                )
                assertTrue(ln.x + ln.w <= card.x + card.w, "${ln.x + ln.w}")
            }
        }
        val last = l.cards.last()
        assertEquals(last.y + last.h + 12f, l.contentHeight)
    }

    @Test
    fun aPartlyDrawnStrokeIsThatPartOfItsLength() {
        val r = SketchRandom(3)
        val strokes =
            listOf(
                sketchLine(r, 10f, 20f, 210f, 24f, 7f),
                sketchCircle(r, 50f, 50f, 16f),
                sketchPoly(r, floatArrayOf(0f, 0f, 40f, 30f, 80f, 10f, 120f, 60f)),
            )
        for (s in strokes) {
            for (q in listOf(.1f, .37f, .5f, .93f, 1f)) {
                val rec = Recorder()
                s.reveal(q, rec)
                assertEquals(q * s.length, rec.length, s.length * 1e-4f)
            }
            val none = Recorder()
            s.reveal(0f, none)
            assertEquals(0, none.xs.size)
        }
    }

    @Test
    fun theMorphStartsOnTheSketchAndEndsOnTheCrispEdge() {
        val r = SketchRandom(9)
        val edge = sketchLine(r, 14f, 100f, 366f, 100f, 7f)
        val o = edge.line!!
        assertTrue(o.ss.first() < 0f && o.ws.any { abs(it) > .05f })
        val start = Recorder()
        edge.morph(0f, CardRadius, start)
        assertEquals(edge.xs.toList(), start.xs)
        assertEquals(edge.ys.toList(), start.ys)
        val end = Recorder()
        edge.morph(1f, CardRadius, end)
        for (k in end.xs.indices) {
            assertEquals(100f, end.ys[k], 1e-4f)
            assertTrue(
                end.xs[k] >= 14f + CardRadius - 1e-3f && end.xs[k] <= 366f - CardRadius + 1e-3f,
            )
        }

        val ring = sketchCircle(r, 40f, 60f, 16f)
        val loop = Recorder()
        ring.morph(0f, 0f, loop)
        assertEquals(ring.xs.toList(), loop.xs)
        assertEquals(ring.ys.toList(), loop.ys)
        val circle = Recorder()
        ring.morph(1f, 0f, circle)
        for (k in circle.xs.indices) {
            assertEquals(16f, hypot(circle.xs[k] - 40f, circle.ys[k] - 60f), 1e-3f)
        }
        assertEquals(circle.xs.first(), circle.xs.last(), 1e-3f)
        assertEquals(circle.ys.first(), circle.ys.last(), 1e-3f)
    }
}
