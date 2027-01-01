package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Tick = 1f / 120f
private const val Frame = 1f / 60f

private val names =
    listOf(
        "Sunday pot roast",
        "Skillet cornbread",
        "Lemon icebox pie",
        "Clam chowder",
        "Peach cobbler",
        "Maple granola",
        "Smoked brisket",
        "Buttermilk biscuits",
        "Corn and tomato salad",
        "Apple cider donuts",
    )

internal fun butterRecipes() = names.map { Recipe(it, "Ruth Calloway", "35 min") }

private class Bench(reduced: Boolean = false) {
    val state = ButterMeltState(butterRecipes())
    var now = 0L

    init {
        state.reducedMotion = reduced
        state.arrange(ButterLayout(360f, 690f, density = 2f))
    }

    val layout
        get() = checkNotNull(state.layout)

    val rows
        get() = state.rows

    val body
        get() = state.bodies.single()

    fun run(seconds: Float) {
        var left = seconds
        while (left > 1e-4f) {
            state.step(minOf(left, Frame))
            now += (minOf(left, Frame) * 1000).toLong()
            left -= Frame
        }
    }

    fun until(limit: Float = 30f, done: () -> Boolean): Float {
        var passed = 0f
        while (!done() && passed < limit) {
            state.step(Tick)
            passed += Tick
        }
        assertTrue(done(), "never happened within $limit s")
        return passed
    }

    fun middle(row: ButterRow) = state.rowTop(row) + layout.rowHeight / 2

    fun swipe(
        row: ButterRow,
        dx: Float,
        dy: Float = 0f,
        samples: Int = 5,
        gap: Long = 24,
        hold: Long = 150,
        lift: Boolean = true,
    ) {
        val x = if (dx < 0) 300f else 60f
        val y = middle(row)
        state.down(x, y, now)
        for (i in 1..samples) {
            run(gap / 1000f)
            now += gap - (gap / 1000f * 1000).toLong()
            state.move(x + dx * i / samples, y + dy * i / samples, now)
        }
        if (hold > 0) run(hold / 1000f)
        if (lift) state.up(x + dx, y + dy, now)
    }

    fun panPoint() = layout.panLeft + 60f to state.panY

    fun undoCentre() = state.undoLeft + UndoWidth / 2 to state.undoTop + UndoHeight / 2

    fun tap(at: Pair<Float, Float>, ms: Long = 60) {
        state.down(at.first, at.second, now)
        now += ms
        state.up(at.first, at.second, now)
    }

    fun melting(row: Int = 1) {
        assertTrue(state.delete(rows[row]))
        until { state.bodies.any { it.phase == ButterPhase.Melting } }
    }

    val quiet
        get() = state.bodies.isEmpty() && state.settled
}

class ButterMeltStateTest {
    @Test
    fun aRowLetGoPast104dpIsDeletedAndShortOfItGoesHome() {
        for (side in listOf(-1f, 1f)) {
            val short = Bench()
            short.swipe(short.rows[1], 103f * side)
            assertEquals(ButterPhase.Back, short.body.phase, "103 to side $side")
            assertFalse(short.rows[1].gone)

            val far = Bench()
            far.swipe(far.rows[1], 105f * side)
            assertEquals(ButterPhase.Falling, far.body.phase, "105 to side $side")
            assertTrue(far.rows[1].gone)
        }
    }

    @Test
    fun aFlickDeletesOnlyPast24dp() {
        for (side in listOf(-1f, 1f)) {
            val short = Bench()
            short.swipe(short.rows[1], 24f * side, samples = 1, gap = 8, hold = 0)
            assertEquals(ButterPhase.Back, short.body.phase)

            val far = Bench()
            far.swipe(far.rows[1], 25f * side, samples = 1, gap = 8, hold = 0)
            assertEquals(ButterPhase.Falling, far.body.phase)
        }
    }

    @Test
    fun aRowThrownBackStays() {
        val bench = Bench()
        bench.swipe(bench.rows[1], -170f, lift = false)
        val y = bench.middle(bench.rows[1])
        for (x in listOf(150f, 180f)) {
            bench.now += 16
            bench.state.move(x, y, bench.now)
        }
        bench.state.up(180f, y, bench.now)

        assertEquals(ButterPhase.Back, bench.body.phase)
        assertFalse(bench.rows[1].gone)
    }

    @Test
    fun fiveSparseSamplesAreASwipe() {
        val bench = Bench()
        bench.swipe(bench.rows[1], -150f, samples = 5, gap = 60, hold = 0)

        assertEquals(ButterPhase.Falling, bench.body.phase)
    }

    @Test
    fun upAndDownWinsAtOnePointThreeToOne() {
        val steep = Bench()
        val y = steep.middle(steep.rows[3])
        steep.state.down(200f, y, 0)
        steep.state.move(190f, y - 14f, 16)
        steep.state.move(190f, y - 60f, 32)
        assertTrue(steep.state.bodies.isEmpty())
        assertTrue(steep.state.scroll > 0f)

        val flat = Bench()
        flat.state.down(200f, y, 0)
        flat.state.move(190f, y - 12f, 16)
        flat.state.move(190f, y - 60f, 32)
        assertEquals(ButterPhase.Drag, flat.body.phase)
        assertEquals(0f, flat.state.scroll)
    }

    @Test
    fun aClaimedSwipeNeverScrolls() {
        val bench = Bench()
        bench.swipe(bench.rows[3], -150f, dy = -30f)

        assertEquals(0f, bench.state.scroll)
        assertEquals(ButterPhase.Falling, bench.body.phase)
    }

    @Test
    fun anUpAndDownDragScrollsAndMakesNoButter() {
        val bench = Bench()
        bench.swipe(bench.rows[5], 0f, dy = -120f)

        assertTrue(bench.state.bodies.isEmpty())
        bench.run(3f)
        assertTrue(bench.state.settled)
        assertEquals(96f, bench.state.scroll, .5f)
    }

    @Test
    fun aThrownListCoastsToAStop() {
        val bench = Bench()
        bench.swipe(bench.rows[5], 0f, dy = -40f, samples = 4, gap = 10, hold = 0)
        val released = bench.state.scroll
        bench.run(.3f)
        assertTrue(bench.state.scroll > released + 5f)
        bench.run(3f)
        assertTrue(bench.state.settled)
    }

    @Test
    fun theButterIsGoneSixSecondsAfterLanding() {
        val bench = Bench()
        bench.melting()

        val life = bench.until { bench.body.phase == ButterPhase.Film }

        assertEquals(6f, life, .3f)
        bench.until(4f) { bench.state.bodies.isEmpty() }
    }

    @Test
    fun aLongerMessageTimeStretchesTheMelt() {
        val bench = Bench()
        bench.state.lifeSeconds = 12f
        bench.melting()

        assertEquals(12f, bench.until { bench.body.phase == ButterPhase.Film }, .4f)
    }

    @Test
    fun aHeldPanStopsTheMeltAndLettingGoDoesNotUndo() {
        val bench = Bench()
        bench.melting()
        bench.run(1f)
        val (x, y) = bench.panPoint()
        bench.state.down(x, y, bench.now)
        bench.run(2f)
        assertTrue(bench.state.paused)
        val held = bench.body.m
        val drawn = bench.state.frame
        bench.run(6f)
        assertEquals(held, bench.body.m)
        assertEquals(drawn, bench.state.frame, "a held pan redraws for nothing")

        bench.state.up(x, y, bench.now)

        assertEquals(ButterPhase.Melting, bench.body.phase)
        bench.run(1f)
        assertTrue(bench.body.m > held)
    }

    @Test
    fun aTapOnTheButterUndoes() {
        val bench = Bench()
        bench.melting()

        bench.tap(bench.panPoint())

        assertEquals(ButterPhase.Returning, bench.body.phase)
        bench.until { bench.quiet }
        assertTrue(bench.rows.none { it.gone })
    }

    @Test
    fun slidingOffUndoDoesNot() {
        val bench = Bench()
        bench.melting()
        val (x, y) = bench.undoCentre()
        bench.state.down(x, y, bench.now)
        bench.state.move(x - 80f, y, bench.now + 16)
        bench.state.move(x, y, bench.now + 32)
        bench.state.up(x, y, bench.now + 48)
        assertEquals(ButterPhase.Melting, bench.body.phase)

        bench.tap(bench.undoCentre(), ms = 500)

        assertEquals(ButterPhase.Returning, bench.body.phase)
    }

    private fun jumps(bench: Bench) {
        val body = bench.body
        var x = bench.state.centreX(body)
        var y = bench.state.centreY(body)
        assertTrue(bench.state.undo())
        bench.until {
            if (bench.state.bodies.isNotEmpty()) {
                val nx = bench.state.centreX(body)
                val ny = bench.state.centreY(body)
                assertTrue(abs(nx - x) <= 16f && abs(ny - y) <= 16f, "${nx - x}, ${ny - y}")
                x = nx
                y = ny
            }
            bench.quiet
        }
        assertTrue(bench.rows.none { it.gone })
    }

    @Test
    fun undoInTheAirTurnsRoundWithoutAJump() {
        val bench = Bench()
        bench.state.delete(bench.rows[1])
        bench.until { bench.body.f >= .5f }
        jumps(bench)
    }

    @Test
    fun undoAtAnyPointOfTheMeltDoesNotJump() {
        for (at in listOf(.1f, .6f, .95f)) {
            val bench = Bench()
            bench.melting()
            bench.until { bench.body.m >= at }
            jumps(bench)
        }
    }

    @Test
    fun aRowCanBeCaughtOnItsWayHome() {
        val bench = Bench()
        bench.melting()
        bench.state.undo()
        bench.until { bench.body.f < .4f }

        bench.swipe(bench.rows[1], -200f, samples = 5, gap = 12, lift = false)
        assertEquals(ButterPhase.Drag, bench.body.phase)
        bench.state.up(100f, bench.middle(bench.rows[1]), bench.now)

        assertEquals(ButterPhase.Falling, bench.body.phase)
        assertTrue(bench.rows[1].gone)
    }

    @Test
    fun aSecondDeleteLeavesOneUndoable() {
        val bench = Bench()
        bench.melting(1)

        bench.state.delete(bench.rows[0])

        assertEquals(bench.rows[0], bench.state.undoable?.row)
        assertEquals(ButterPhase.Rushed, bench.state.bodies.first { it.row.index == 1 }.phase)
        val rushed = bench.until { bench.state.bodies.none { it.row.index == 1 } }
        assertTrue(rushed < 1.1f, "$rushed")
        assertTrue(bench.rows[1].gone)
    }

    @Test
    fun undoIsTooLateOnceTheFilmIsThin() {
        val bench = Bench()
        bench.melting()
        bench.until { bench.body.thin >= .12f }

        assertNull(bench.state.undoable)
        assertFalse(bench.state.undo())
    }

    @Test
    fun aCancelledTouchDeletesNothing() {
        val bench = Bench()
        bench.swipe(bench.rows[1], -180f, lift = false)
        bench.state.cancel()

        assertEquals(ButterPhase.Back, bench.body.phase)
        bench.until { bench.quiet }
        assertTrue(bench.rows.none { it.gone })

        bench.melting()
        val (x, y) = bench.panPoint()
        bench.state.down(x, y, bench.now)
        bench.state.cancel()
        assertEquals(ButterPhase.Melting, bench.body.phase)
    }

    @Test
    fun everyRecipeCanGoAndComeBack() {
        val bench = Bench()
        for (row in bench.rows) {
            assertTrue(bench.state.delete(row))
            bench.run(.1f)
        }
        assertTrue(bench.state.liveRows.isEmpty())
        assertNotNull(bench.state.undoable)

        bench.state.restoreAll()

        assertEquals(10, bench.state.liveRows.size)
        bench.until { bench.quiet }
        assertTrue(bench.rows.none { it.gone })
        for (row in bench.rows) assertEquals(row.index * 62f, row.y)
    }

    @Test
    fun itSettlesAndSleepsWithTheRowsInPlace() {
        val bench = Bench()
        assertTrue(bench.state.settled)

        bench.state.delete(bench.rows[1])
        assertFalse(bench.state.settled)
        bench.until { bench.quiet }

        assertEquals(0f, bench.state.pan)
        assertEquals(9, bench.state.liveRows.size)
        assertEquals(62f, bench.rows[2].y)
        val drawn = bench.state.frame
        bench.run(1f)
        assertEquals(drawn, bench.state.frame)
    }

    @Test
    fun aRowIsHandedBackOnlyWithinHalfAPixel() {
        val bench = Bench()
        bench.swipe(bench.rows[1], -90f)
        val body = bench.body
        val row = bench.rows[1]

        var last = 0f
        bench.until {
            if (bench.state.bodies.isNotEmpty()) {
                last = abs(bench.state.centreX(body) - bench.layout.rowCentre)
            }
            bench.state.bodies.isEmpty()
        }

        assertTrue(last * 2f < .5f, "handed back ${last * 2f} px off")
        assertFalse(row.gone)
    }

    @Test
    fun aStillFingerOnUndoUndoesWhileThePanRises() {
        for (later in listOf(0f, .05f, .15f)) {
            val bench = Bench()
            bench.state.delete(bench.rows[1])
            bench.until { bench.state.undoTop + 2f < bench.layout.height }
            bench.run(later)
            val x = bench.state.undoLeft + UndoWidth / 2
            val y = bench.state.undoTop + 1f

            bench.state.down(x, y, bench.now)
            bench.run(.3f)
            bench.state.move(x + .5f, y, bench.now)
            bench.state.up(x + .5f, y, bench.now)

            assertEquals(ButterPhase.Returning, bench.body.phase, "$later s after it showed")
        }
    }

    @Test
    fun theUndoPlaceOfATouchFollowsATurn() {
        val bench = Bench()
        bench.melting()
        bench.run(1f)
        val (x, y) = bench.undoCentre()
        bench.state.down(x, y, bench.now)

        bench.state.arrange(ButterLayout(780f, 270f, density = 2f))
        val (turnedX, turnedY) = bench.undoCentre()
        bench.state.up(turnedX, turnedY, bench.now)

        assertEquals(ButterPhase.Returning, bench.body.phase)
    }

    @Test
    fun aFlickOnThePanIsNotATap() {
        val bench = Bench()
        bench.melting()
        bench.run(1f)
        val (x, y) = bench.panPoint()

        bench.state.down(x, y, bench.now)
        bench.state.move(x + 40f, y, bench.now + 40)
        bench.state.up(x + 40f, y, bench.now + 80)
        assertEquals(ButterPhase.Melting, bench.body.phase)

        bench.state.down(x, y, bench.now + 200)
        bench.state.move(x + 40f, y, bench.now + 220)
        bench.state.move(x, y, bench.now + 240)
        bench.state.up(x, y, bench.now + 260)
        assertEquals(ButterPhase.Melting, bench.body.phase)
    }

    @Test
    fun aTurnWhileMeltingKeepsThePanWithReducedMotion() {
        val bench = Bench(reduced = true)
        bench.melting()
        bench.run(.5f)

        bench.state.arrange(ButterLayout(780f, 270f, density = 2f))

        assertEquals(1f, bench.state.panAlpha)
    }

    @Test
    fun theFocusedRowIsRevealedAgainWhenThePanRises() {
        val bench = Bench()
        bench.state.focusChanged(bench.rows[9], true)
        bench.run(1f)

        bench.state.delete(bench.rows[1])
        bench.run(1.5f)

        val bottom = bench.state.rowTop(bench.rows[9]) + 62f
        assertTrue(bottom <= bench.layout.panRest - PanHalfHeight, "$bottom")
    }

    @Test
    fun theFocusedRowIsRevealedAgainAfterATurn() {
        val bench = Bench()
        bench.state.focusChanged(bench.rows[9], true)
        bench.run(1f)

        bench.state.arrange(ButterLayout(780f, 270f, density = 2f))
        bench.run(1.5f)

        val bottom = bench.state.rowTop(bench.rows[9]) + 62f
        assertTrue(bottom <= 270f, "$bottom")
    }

    @Test
    fun aFocusedRowComesAboveTheNavigationBar() {
        val state = ButterMeltState(butterRecipes())
        state.arrange(ButterLayout(780f, 270f, density = 2f, bottomInset = 48f))

        state.focusChanged(state.rows[5], true)
        repeat(180) { state.step(Frame) }

        val bottom = state.rowTop(state.rows[5]) + 62f
        assertTrue(bottom <= 270f - 48f, "$bottom")
    }

    @Test
    fun withReducedMotionThePatIsInThePanAtOnce() {
        val bench = Bench(reduced = true)
        bench.state.delete(bench.rows[1])

        assertEquals(1f, bench.body.f)
        assertEquals(0f, bench.body.alpha)
        bench.run(.3f)
        assertEquals(1f, bench.body.alpha)
        assertEquals(ButterPhase.Melting, bench.body.phase)
        assertEquals(bench.rows[2].index * 62f - 62f, bench.rows[2].y)

        bench.run(1f)
        bench.state.undo()
        bench.run(.05f)
        assertEquals(1f, bench.body.f, "it does not fly")
        bench.until(2f) { bench.quiet }
        assertTrue(bench.rows.none { it.gone })
    }

    @Test
    fun aFocusedRowUnderThePanIsScrolledClearOfIt() {
        val bench = Bench()
        bench.melting()
        bench.run(1f)

        bench.state.reveal(bench.rows[9])
        bench.run(1.5f)

        val bottom = bench.state.rowTop(bench.rows[9]) + 62f
        assertTrue(bottom <= bench.layout.panRest - 66f, "$bottom")
    }

    @Test
    fun aBottomInsetLiftsThePanAndTheListScrollsClearOfIt() {
        val state = ButterMeltState(butterRecipes())
        state.arrange(ButterLayout(360f, 690f, density = 2f, bottomInset = 24f))

        assertEquals(690f - 24f - 82f, checkNotNull(state.layout).panRest)
        state.scrollBy(10_000f)
        val bottom = state.rowTop(state.rows.last()) + 62f
        assertEquals(690f - 24f - 164f, bottom, .5f)
    }
}
