package dev.dimvlachos.lab.core.presentation.components.stereocard

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal val TestPhotos =
    listOf(
        StereoPhoto("dock", StereoScene.Dock, 46),
        StereoPhoto("barn", StereoScene.Barn, 39),
        StereoPhoto("light", StereoScene.Lighthouse, 52),
        StereoPhoto("saguaros", StereoScene.Saguaros, 41),
    )

private class Table(width: Float = 427f, height: Float = 800f, reducedMotion: Boolean = false) {
    val events = mutableListOf<StereoCardEvent>()
    val state =
        StereoCardState(TestPhotos).also {
            it.reducedMotion = reducedMotion
            it.layout(width, height)
            it.onEvent = events::add
        }
    var time = 0L

    val item
        get() = state.items[0]

    val u
        get() = state.geometry!!.u

    val half
        get() = state.geometry!!.s / 2

    fun run(seconds: Float) {
        repeat((seconds * 120).toInt()) {
            state.step(1 / 120f)
            time += 8
        }
    }

    fun settle() {
        var steps = 0
        while (!state.settled && steps++ < 120 * 40) {
            state.step(1 / 120f)
            time += 8
        }
        assertTrue(state.settled, "never settled")
    }

    fun down(x: Float, id: Long = 1L) = state.down(id, x, time)

    fun moveTo(from: Float, to: Float, id: Long = 1L, moves: Int = 5) {
        for (i in 1..moves) {
            run(.028f)
            state.move(id, from + (to - from) * i / moves, time)
        }
    }

    // A finger held still past 90 ms lets go with no velocity.
    fun lift(id: Long = 1L, still: Boolean = true) {
        if (still) run(.15f)
        state.up(id, time)
    }

    fun drag(from: Float, to: Float, moves: Int = 5) {
        down(from)
        moveTo(from, to, moves = moves)
        lift()
    }

    fun lock() {
        state.merge()
        settle()
        assertEquals(u, item.u)
    }

    fun locks() = events.count { it is StereoCardEvent.Locked }

    fun snapshot() =
        state.items.map {
            listOf(it.open, it.u, it.v, it.d, it.kp, it.target, if (it.kept) 1f else 0f)
        }
}

class StereoCardStateTest {
    @Test
    fun aDragSlidesThePrintsAndLettingGoEarlyBringsThemBack() {
        val table = Table()
        val before = separation(0f, table.state.geometry!!.s)

        table.down(-90f)
        table.moveTo(-90f, -40f)

        assertEquals(50f, table.item.u, .01f)
        assertEquals(before - 100f, separation(table.item.u, table.state.geometry!!.s), .01f)

        table.moveTo(-40f, -70f)
        assertEquals(20f, table.item.u, .01f)
        table.lift()
        table.settle()

        assertEquals(0f, table.item.u)
        assertEquals(0, table.locks())
    }

    @Test
    fun pastTheThresholdItLocksAndSaysSoOnce() {
        val table = Table()

        table.drag(90f, 20f)
        table.settle()

        assertEquals(table.u, table.item.u)
        assertEquals(1f, table.item.d)
        assertEquals(
            listOf(StereoCardEvent.Locked(0)),
            table.events.filterIsInstance<StereoCardEvent.Locked>(),
        )
    }

    @Test
    fun oneLongSwipeLocksAndStaysLocked() {
        val table = Table()

        table.down(-92f)
        table.moveTo(-92f, 148f, moves = 8)
        assertEquals(table.u, table.item.u, .6f)
        table.lift()
        table.settle()

        assertEquals(table.u, table.item.u)
        assertEquals(1f, table.item.d)
        assertEquals(1, table.locks())
    }

    @Test
    fun aNewDragEitherWayPullsALockedPairApart() {
        for (by in listOf(125f, -125f)) {
            val table = Table()
            table.lock()

            table.down(0f)
            table.moveTo(0f, by, moves = 6)
            assertTrue(table.item.u < table.u - 20, "$by: ${table.item.u}")
            table.lift()
            table.settle()

            assertEquals(0f, table.item.u, "$by")
            assertEquals(1, table.events.count { it == StereoCardEvent.Apart(0) }, "$by")
        }
    }

    @Test
    fun twoFingersPushTogetherAndSpreadApart() {
        val table = Table()

        table.down(-92f, id = 1)
        table.down(92f, id = 2)
        for (i in 1..6) {
            table.run(.025f)
            table.state.move(1, -92f + i * 17, table.time)
            table.state.move(2, 92f - i * 17, table.time)
        }
        assertTrue(table.item.u > 95, "pushed to ${table.item.u}")
        table.lift(id = 1)
        table.lift(id = 2)
        table.settle()
        assertEquals(table.u, table.item.u)

        table.down(-30f, id = 1)
        table.down(30f, id = 2)
        for (i in 1..5) {
            table.run(.025f)
            table.state.move(1, -30f - i * 12, table.time)
            table.state.move(2, 30f + i * 12, table.time)
        }
        assertTrue(table.item.u < table.u - 20, "spread to ${table.item.u}")
        table.lift(id = 1)
        table.lift(id = 2)
        table.settle()

        assertEquals(0f, table.item.u)
    }

    @Test
    fun aThirdFingerDoesNothing() {
        val table = Table()
        table.down(-92f, id = 1)
        table.down(92f, id = 2)

        table.down(0f, id = 3)
        table.state.move(3, 100f, table.time + 20)

        assertEquals(0f, table.item.u)
    }

    @Test
    fun aFingerHoldsThePrintItWentDownOnNotTheOneItHasReached() {
        val table = Table()

        table.state.down(1, 8f, table.time, pressedAt = -10f)
        table.moveTo(8f, 58f)

        assertEquals(50f, table.item.u, .01f)
    }

    @Test
    fun aDragOnTheLockedPhotoLooksAroundAndSwaysHomeToTheTilt() {
        val table = Table()
        table.lock()
        table.state.tiltTo(.25f)
        table.settle()

        table.down(0f)
        table.moveTo(0f, 40f)

        assertTrue(table.item.v > .5f, "view ${table.item.v}")
        assertEquals(table.u, table.item.u)
        table.lift()
        table.settle()

        assertEquals(.25f, table.item.v)
        assertEquals(table.u, table.item.u)
    }

    @Test
    fun theViewGoesBackToTheMiddleWithNoTilt() {
        val table = Table()
        table.lock()

        table.drag(0f, 40f)
        table.settle()

        assertEquals(0f, table.item.v)
    }

    private fun assertResizeEndsTheDrag(table: Table, ids: List<Long>) {
        val share = table.item.u / table.u
        val old = table.u

        table.state.layout(780f, 270f)

        assertTrue(table.u != old)
        assertNull(table.item.mode)
        assertEquals(share, table.item.u / table.u, 1e-4f)

        val held = table.item.u
        for (id in ids) table.state.move(id, 160f, table.time + 20)
        assertEquals(held, table.item.u)
        assertNull(table.item.mode)

        table.settle()
        assertTrue(table.item.u == 0f || table.item.u == table.u, "stuck at ${table.item.u}")
    }

    @Test
    fun aResizeInMidSlideEndsTheDrag() {
        for (by in listOf(30f, 80f)) {
            val table = Table()
            table.down(-92f)
            table.moveTo(-92f, -92f + by)

            assertResizeEndsTheDrag(table, listOf(1L))
            assertEquals(if (by < 50f) 0f else table.u, table.item.u)
        }
    }

    @Test
    fun aResizeInAHeldLookEndsTheDrag() {
        val table = Table()
        table.lock()
        table.down(0f)
        table.moveTo(0f, 40f)

        assertResizeEndsTheDrag(table, listOf(1L))

        assertEquals(table.u, table.item.u)
        assertEquals(0f, table.item.v)
    }

    @Test
    fun aResizeWithTwoFingersEndsTheDrag() {
        val table = Table()
        table.down(-92f, id = 1)
        table.down(92f, id = 2)
        table.run(.025f)
        table.state.move(1, -52f, table.time)
        table.state.move(2, 52f, table.time)

        assertResizeEndsTheDrag(table, listOf(1L, 2L))
    }

    @Test
    fun aResizeLeavesAKeptRowKept() {
        for (locked in listOf(true, false)) {
            val table = Table()
            if (locked) table.lock() else table.state.merge()
            table.state.keepOne()
            if (locked) table.settle()
            table.events.clear()

            table.state.layout(780f, 270f)

            assertTrue(table.item.kept)
            assertEquals(46, table.state.freed)
            assertEquals(table.u, table.item.u)
            table.settle()
            assertEquals(emptyList(), table.events)
        }
    }

    @Test
    fun aResizeMidMergeCarriesOnToTheLock() {
        val table = Table()
        table.state.merge()
        table.run(.2f)

        table.state.layout(360f, 700f)
        table.settle()

        assertEquals(table.u, table.item.u)
        assertEquals(1, table.locks())
    }

    @Test
    fun keepOneCountsTheSpaceAndPullApartGivesItBack() {
        val table = Table()
        val start = table.snapshot()
        table.lock()

        table.state.keepOne()
        table.settle()

        assertTrue(table.item.kept)
        assertEquals(-1, table.state.openIndex)
        assertEquals(46, table.state.freed)
        assertEquals(132, table.state.total - table.state.freed)
        assertEquals(46f, table.state.shownFreed)
        assertEquals(0f, table.item.open)
        assertEquals(table.u, table.item.u)
        assertTrue(StereoCardEvent.Kept(0) in table.events)

        table.state.pullApart(0)
        table.settle()

        assertEquals(0, table.state.openIndex)
        assertEquals(0, table.state.freed)
        assertEquals(0f, table.state.shownFreed)
        assertEquals(start, table.snapshot())
        assertTrue(StereoCardEvent.Apart(0) in table.events)
    }

    @Test
    fun keepOneDoesNothingWhileThePhotosAreApart() {
        val table = Table()

        table.state.keepOne()

        assertFalse(table.item.kept)
        assertEquals(0, table.state.openIndex)
    }

    @Test
    fun keepOneIsNotUndoneByTheSlideStillClosing() {
        val table = Table()
        table.state.merge()
        table.run(.05f)

        table.state.keepOne()
        table.settle()

        assertTrue(table.item.kept)
        assertEquals(46, table.state.freed)
        assertEquals(table.u, table.item.u)
    }

    @Test
    fun aMergedRowDoesNotOpenByItself() {
        val table = Table()
        table.lock()
        table.state.keepOne()

        table.state.open(0)

        assertEquals(-1, table.state.openIndex)
        assertTrue(table.item.kept)
    }

    @Test
    fun openingAnotherPairBringsTheFirstApart() {
        val table = Table()
        table.lock()

        table.state.open(2)
        table.settle()

        assertEquals(0f, table.item.u)
        assertEquals(0f, table.item.open)
        assertEquals(1f, table.state.items[2].open)
        assertTrue(StereoCardEvent.Opened(2) in table.events)
    }

    @Test
    fun aPairOpenedWhileOneIsHalfSlidSendsTheFirstBack() {
        val table = Table()
        table.down(-92f)
        table.moveTo(-92f, -40f)

        table.state.open(1)
        table.state.move(1L, 60f, table.time + 20)
        table.settle()

        assertEquals(0f, table.item.u)
        assertNull(table.item.mode)
    }

    @Test
    fun aCancelledPointerLetsGoWithNoVelocity() {
        val table = Table()
        table.down(-92f)
        table.moveTo(-92f, -52f, moves = 2)

        table.state.cancel(1L)
        table.settle()

        assertEquals(0f, table.item.u)
    }

    @Test
    fun nothingJumps() {
        val table = Table()
        var last = table.snapshot()
        var worst = FloatArray(4)
        fun step(seconds: Float) {
            repeat((seconds * 120).toInt()) {
                table.state.step(1 / 120f)
                table.time += 8
                val now = table.snapshot()
                for (i in now.indices) {
                    for (c in 0 until 4) worst[c] = max(worst[c], abs(now[i][c] - last[i][c]))
                }
                last = now
            }
        }

        table.state.merge()
        step(3f)
        table.state.keepOne()
        step(3f)
        table.state.pullApart(0)
        step(5f)
        table.state.open(1)
        step(3f)
        table.state.open(0)
        step(3f)
        table.state.merge()
        step(3f)
        table.state.pullApart(0)
        step(5f)

        val (open, u, v, d) = worst.toList()
        assertTrue(open < .09f, "open $open")
        assertTrue(u < 9f, "u $u")
        assertTrue(v < .12f, "v $v")
        assertTrue(d < .09f, "d $d")
    }

    @Test
    fun itSettlesAfterEveryEnding() {
        val table = Table()
        table.settle()
        table.drag(-92f, -70f)
        table.settle()
        table.drag(-92f, 40f)
        table.settle()
        table.drag(0f, 30f)
        table.settle()
        table.drag(0f, 140f)
        table.settle()
        table.state.merge()
        table.settle()
        table.state.keepOne()
        table.settle()
        table.state.pullApart(0)
        table.settle()
        table.state.open(3)
        table.settle()

        assertEquals(1f, table.state.items[3].open)
    }

    @Test
    fun reducedMotionLandsAtOnce() {
        val table = Table(reducedMotion = true)

        table.state.merge()

        assertEquals(table.u, table.item.u)
        assertEquals(1f, table.item.d)
        assertEquals(0f, table.item.v)
        assertEquals(1, table.locks())
        assertTrue(table.state.settled)

        table.state.keepOne()
        assertEquals(0f, table.item.open)
        assertEquals(1f, table.item.kp)
        assertEquals(46f, table.state.shownFreed)
        assertTrue(table.state.settled)

        table.state.pullApart(0)
        assertEquals(1f, table.item.open)
        assertEquals(0f, table.item.u)
        assertTrue(table.state.settled)
    }

    @Test
    fun reducedMotionStillLooksAroundAndIgnoresTilt() {
        val table = Table(reducedMotion = true)
        table.state.merge()
        table.state.tiltTo(.5f)
        table.run(1f)
        assertEquals(0f, table.item.v)

        table.down(0f)
        table.moveTo(0f, 40f)
        assertTrue(table.item.v > .5f)
        table.state.up(1L, table.time)
        var lowest = table.item.v
        repeat(600) {
            table.state.step(1 / 120f)
            lowest = minOf(lowest, table.item.v)
        }

        assertEquals(0f, table.item.v)
        assertEquals(0f, lowest)
    }

    @Test
    fun resetPutsEveryPairBack() {
        val table = Table()
        val start = table.snapshot()
        table.lock()
        table.state.keepOne()
        table.settle()

        table.state.reset()

        assertEquals(start, table.snapshot())
        assertEquals(0, table.state.openIndex)
        assertEquals(0f, table.state.shownFreed)
        assertTrue(table.state.settled)
    }

    @Test
    fun thePrintsAreSizedFromTheWidth() {
        for ((width, pw) in listOf(427f to 176f, 411f to 168f, 360f to 142f)) {
            val g = StereoGeometry.of(width, 800f)
            assertEquals(pw, g.pw, "$width")
            assertEquals(width - 24, g.cw, "$width")
            assertEquals(g.pw + 8, g.s, "$width")
            assertEquals(g.s / 2 + 24, g.u, "$width")
            assertTrue(g.roomy)
        }
    }

    @Test
    fun aShortLandscapeStageKeepsTheCardAndItsButtonsWhole() {
        val g = StereoGeometry.of(780f, 270f)

        assertFalse(g.roomy)
        assertEquals(0f, g.tabs)
        assertTrue(g.ch + g.act <= 270f, "${g.ch + g.act}")
        assertEquals(2 * g.pw + 52, g.cw)
        assertEquals(556f, g.column)
    }

    @Test
    fun aWideStageKeepsOneColumn() {
        val g = StereoGeometry.of(900f, 800f)

        assertEquals(556f, g.column)
        assertEquals(240f, g.pw)
        assertEquals(532f, g.cw)
    }
}
