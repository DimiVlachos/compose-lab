package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleGeometry.Companion.TRAVEL_END
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleGeometry.Companion.TRAVEL_START
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TW
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShipBottleGeometryTest {
    // The reader under a 49 dp bar, the 156 dp shelf at the foot and its plank 40 dp up.
    private fun laidOut(w: Float, h: Float) =
        ShipBottleGeometry().also {
            assertTrue(
                it.layout(w, h, readerTop = 49f, readerH = h - 49f - 156f, plankTop = h - 40f),
            )
        }

    private val sizes = listOf(360f to 690f, 360f to 588f, 412f to 820f, 427f to 844f)

    // A phone on its side under the same bar: the OnePlus's short stage, and a taller one.
    private fun laidOutWide(w: Float, h: Float) =
        ShipBottleGeometry().also { assertTrue(it.layoutWide(w, h, readerTop = 49f)) }

    private val wideSizes = listOf(640f to 270f, 915f to 412f)

    private fun ShipBottleGeometry.assertClearsTheNeck(t: Float, label: String): Int {
        val b = dims
        var sampled = 0
        for (p in shipPoints(pose(t))) {
            if (p.x > b2 + 1f && p.x < b2 + b.lip + b.neck && abs(p.y - ay) < b.body * 1.6f) {
                sampled++
                val clearance = b.neckR - b.glass - abs(p.y - ay)
                assertTrue(clearance > 0f, "$label at $t: $clearance")
            }
        }
        return sampled
    }

    @Test
    fun theFoldedShipClearsTheNeckAllTheWayIn() {
        for ((w, h) in sizes) {
            val g = laidOut(w, h)
            val b = g.dims
            var sampled = 0
            var t = TRAVEL_START
            while (t <= TW) {
                for (p in g.shipPoints(g.pose(t))) {
                    if (
                        p.x > g.b2 + 1f &&
                            p.x < g.b2 + b.lip + b.neck &&
                            abs(p.y - g.ay) < b.body * 1.6f
                    ) {
                        sampled++
                        val clearance = b.neckR - b.glass - abs(p.y - g.ay)
                        assertTrue(clearance > 0f, "$w×$h at $t: $clearance")
                    }
                }
                t += .01f
            }
            assertTrue(sampled > 20, "$sampled")
        }
    }

    @Test
    fun withMastsRaisedTheShipFitsInsideTheBottle() {
        for ((w, h) in sizes) {
            val g = laidOut(w, h)
            val b = g.dims
            for (p in g.shipPoints(g.pose(TE))) {
                assertTrue(abs(p.y - g.ay) < b.body - b.glass, "$w×$h $p")
                assertTrue(p.x > g.b2 + b.lip + b.neck && p.x < g.b2 + b.len, "$w×$h $p")
            }
        }
    }

    @Test
    fun bothBottlesFitOnTheShelfWithRoomForTheShipToLineUp() {
        for ((w, h) in sizes) {
            val g = laidOut(w, h)
            assertTrue(g.b1 >= 0f && g.b2 + g.dims.len <= w, "$w")
            assertTrue(g.b1 + g.dims.len < g.entry.x - 41f * g.smallScale, "$w")
        }
    }

    @Test
    fun onAWideStageBothBottlesStandInTheRightColumnBesideAReadableReader() {
        for ((w, h) in wideSizes) {
            val g = laidOutWide(w, h)
            val b = g.dims
            assertTrue(g.k >= .7f, "$w×$h k ${g.k}")
            assertTrue(g.readerW >= 160f, "$w×$h reader ${g.readerW}")
            assertEquals(g.readerW, g.shelfLeft)
            assertEquals(w, g.shelfLeft + g.shelfWidth)
            for ((x0, ay, plank) in
                listOf(Triple(g.b1, g.ay1, g.plank1), Triple(g.b2, g.ay, g.plankTop))) {
                assertTrue(x0 >= g.shelfLeft && x0 + b.len <= w, "$w×$h x $x0")
                assertTrue(ay - b.body >= g.readerTop, "$w×$h top ${ay - b.body}")
                assertEquals(plank, ay + 6f * g.k + b.body, 1e-3f)
            }
            assertTrue(
                g.plank1 + ShipBottleGeometry.CAPTION_DEPTH <= g.ay - b.body,
                "$w×$h overlap",
            )
            assertTrue(g.plankTop + ShipBottleGeometry.CAPTION_DEPTH <= h, "$w×$h foot")
            assertTrue(g.entry.x - 41f * g.smallScale > 0f, "$w×$h")
        }
    }

    @Test
    fun onAWideStageTheShipFliesAcrossIntoTheNeckWithoutTouchingTheGlass() {
        for ((w, h) in wideSizes) {
            val g = laidOutWide(w, h)
            assertTrue(g.stage.x < g.shelfLeft, "$w×$h starts in the reader")
            var sampled = 0
            var t = TRAVEL_START
            while (t <= TW) {
                sampled += g.assertClearsTheNeck(t, "$w×$h")
                val p = g.pose(t)
                assertTrue(p.y in g.readerTop..h && p.x in 0f..w, "$w×$h at $t: ${p.x},${p.y}")
                t += .01f
            }
            assertTrue(sampled > 20, "$w×$h $sampled")
            val b = g.dims
            for (p in g.shipPoints(g.pose(TE))) {
                assertTrue(abs(p.y - g.ay) < b.body - b.glass, "$w×$h $p")
                assertTrue(p.x > g.b2 + b.lip + b.neck && p.x < g.b2 + b.len, "$w×$h $p")
            }
        }
    }

    @Test
    fun theMastsFoldFlatToOneAndAHalfRadiansAndStandBackUp() {
        val g = laidOut(360f, 690f)
        assertEquals(0f, g.foldAngle(0f))
        assertEquals(0f, g.foldAngle(2.1f))
        assertEquals(1.5f, g.foldAngle(TW), 1e-6f)
        assertEquals(0f, g.foldAngle(TE))
        var last = 0f
        var t = 0f
        while (t <= TW) {
            val a = g.foldAngle(t)
            assertTrue(a >= last - 1e-6f && a <= 1.5f + 1e-6f, "$t $a")
            last = a
            t += 1f / 120f
        }
    }

    @Test
    fun thePagesKeepTheCardsCornersAndLoseThemAsTheyBecomeSails() {
        val g = laidOut(360f, 690f)
        val scale = g.readerScale(1f)
        for (page in 0..2) {
            assertEquals(16f * scale, g.pageRadius(page, 1f), 1e-3f)
            var last = 16f
            var t = 1f
            while (t < 2.1f) {
                val r = g.pageRadius(page, t)
                assertTrue(r <= last + 1e-4f, "$page $t $r")
                last = r
                t += 1f / 120f
            }
            assertEquals(0f, g.pageRadius(page, 2.1f), 1e-4f)
        }
    }

    @Test
    fun theThreadsBendReachesOneExactlyAtTheHold() {
        val g = laidOut(360f, 690f)
        assertEquals(0f, g.threadBend(TRAVEL_START))
        assertEquals(1f, g.threadBend(TW))
        var last = 0f
        var t = TRAVEL_START
        while (t <= TW) {
            val b = g.threadBend(t)
            assertTrue(abs(b - last) < .05f, "$t $b $last")
            last = b
            t += 1f / 120f
        }
    }

    @Test
    fun theFlightsEndTangentMatchesTheSlideIntoTheNeck() {
        val g = laidOut(360f, 690f)
        val e = 1e-3f
        val a = ShipBottleGeometry.FLIGHT_SPLIT
        val before = (g.pathAt(a) - g.pathAt(a - e)) / e
        val after = (g.pathAt(a + e) - g.pathAt(a)) / e
        assertTrue(abs(before.x - after.x) < abs(after.x) * .02f, "$before $after")
        assertTrue(abs(before.y) < abs(after.x) * .02f, "$before")
        assertEquals(g.entry, g.pathAt(a))
        assertEquals(g.inside, g.pathAt(1f))
        assertEquals(
            g.inside,
            g.pose(TRAVEL_END).let { androidx.compose.ui.geometry.Offset(it.x, it.y) },
        )
    }

    @Test
    fun theTagRestsByTheNeckAndMovesWithThePull() {
        val g = laidOut(360f, 690f)
        val rest = g.tagAt(TW, g.pose(TW), now = 0f)
        assertEquals(g.tag, rest)
        val pulled = g.tagAt(TW + 1.2f, g.pose(TW + 1.2f), now = 0f)
        assertTrue(pulled.x < rest.x && pulled.y < rest.y)
    }
}
