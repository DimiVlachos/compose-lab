package dev.dimvlachos.lab.core.presentation.components.shipinbottle

import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TE
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState.Companion.TW
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShipBottleStateTest {
    private val events = mutableListOf<ShipEvent>()

    private fun ship(reduced: Boolean = false) =
        ShipBottleState().also {
            it.reducedMotion = reduced
            it.onEvent = { e -> events += e }
        }

    private fun ShipBottleState.run(seconds: Float, until: () -> Boolean = { false }): Float {
        var t = 0f
        while (t < seconds && !until()) {
            step(H)
            t += H
        }
        return t
    }

    private fun ShipBottleState.toHold() {
        tapPill()
        run(8f) { t == TW }
    }

    private fun ShipBottleState.toSaved() {
        toHold()
        pull()
        run(4f) { t == TE }
    }

    private fun ShipBottleState.drag(dx: Float, dy: Float, samples: Int = 5) {
        assertTrue(pressDown(100f, 100f))
        for (k in 1..samples) {
            pressMove(100f + dx * k / samples, 100f + dy * k / samples)
            run(.03f)
        }
    }

    @Test
    fun saveRunsAtOnceTheSpeedAndHoldsInTheBottleWithoutAPull() {
        val s = ship()
        s.tapPill()
        assertEquals(TW, s.goal)
        assertEquals(ShipPhase.Folding, s.phase)
        val took = s.run(8f) { s.t == TW }
        assertEquals(TW, s.t)
        assertTrue(abs(took - TW) < .25f, "$took")
        s.run(3f)
        assertEquals(TW, s.t)
        assertEquals(ShipPhase.InBottle, s.phase)
        assertEquals(ShipSay.Bottled, s.said)
        assertTrue(s.tagShown)
        assertTrue(s.hintAlpha > .9f, "${s.hintAlpha}")
    }

    @Test
    fun aFullRemovalTakesAboutFourAndAThirdSeconds() {
        val s = ship()
        s.toSaved()
        assertEquals(ShipPhase.Saved, s.phase)
        assertEquals(ShipSay.Saved, s.said)
        s.tapPill()
        assertEquals(0f, s.goal)
        val took = s.run(8f) { s.t == 0f }
        assertEquals(0f, s.t)
        assertTrue(abs(took - 4.33f) < .25f, "$took")
        assertEquals(ShipSay.Removed, s.said)
        assertEquals(ShipPhase.Article, s.phase)
    }

    @Test
    fun aPullPastFortyPercentSettlesSavedAndAShortOneLiesBackDown() {
        val s = ship()
        s.toHold()
        s.drag(-70f, 20f)
        assertTrue(s.t > TW + .5f, "${s.t}")
        s.pressUp()
        assertEquals(TE, s.goal)
        s.run(4f) { s.t == TE }
        assertEquals(TE, s.t)

        val short = ship()
        short.toHold()
        short.drag(-20f, 2f)
        short.pressUp()
        assertEquals(TW, short.goal)
        short.run(2f)
        assertEquals(TW, short.t)
    }

    @Test
    fun theDragFollowsTheFingerThroughASpringAndKeepsItsSpeedOnRelease() {
        val s = ship()
        s.toHold()
        assertTrue(s.pressDown(100f, 100f))
        s.pressMove(30f, 120f)
        val before = s.t
        s.step(H)
        assertTrue(s.t > before && s.t < before + .2f, "${s.t}")
        s.run(.3f)
        assertTrue(s.dragging)
        val v = s.velocity
        s.pressUp()
        assertEquals(v, s.velocity)
    }

    @Test
    fun aFastFlickUnderFortyPercentNeverReachesTheCork() {
        val s = ship()
        s.toHold()
        events.clear()
        assertTrue(s.pressDown(100f, 100f))
        s.pressMove(62.5f, 100f)
        s.step(H)
        assertTrue(s.velocity > 5f, "${s.velocity}")
        s.pressUp()
        assertEquals(TW, s.goal)
        var highest = s.t
        var everBottled = false
        s.run(4f) {
            highest = max(highest, s.t)
            everBottled = everBottled || s.bottled
            false
        }
        assertTrue(highest < TW + 1f, "$highest")
        assertFalse(everBottled)
        assertFalse(ShipEvent.Cork in events)
        assertEquals(TW, s.t)
    }

    @Test
    fun aFastPullBackReleasedPastFortyPercentNeverDropsBelowTheHold() {
        val s = ship()
        s.toHold()
        assertTrue(s.pressDown(100f, 100f))
        s.pressMove(10f, 100f)
        s.run(.5f)
        s.pressMove(57f, 100f)
        s.step(H)
        assertTrue(s.velocity < -5f, "${s.velocity}")
        s.pressUp()
        assertEquals(TE, s.goal)
        var lowest = s.t
        s.run(4f) {
            lowest = min(lowest, s.t)
            false
        }
        assertTrue(lowest >= TW, "$lowest")
        assertEquals(TE, s.t)
    }

    @Test
    fun aFastReleaseTowardTheGoalBrakesOverSeveralFrames() {
        val s = ship()
        s.toHold()
        assertTrue(s.pressDown(100f, 100f))
        s.pressMove(70f, 100f)
        s.run(.2f)
        s.pressMove(10f, 100f)
        s.step(H)
        val released = s.velocity
        assertTrue(released > 5f, "$released")
        s.pressUp()
        assertEquals(TE, s.goal)
        s.step(H)
        assertTrue(s.velocity >= .8f * released, "${s.velocity} after $released")
        var last = s.velocity
        var worst = 0f
        while (s.t != TE) {
            s.step(H)
            if (s.t != TE) worst = max(worst, last - s.velocity)
            last = s.velocity
        }
        assertTrue(worst <= .25f * released, "$worst of $released")
    }

    @Test
    fun turnaroundsEaseWithNoJumpInSpeed() {
        val s = ship()
        s.tapPill()
        s.run(1.6f)
        s.tapPill()
        var worst = 0f
        var last = s.velocity
        var guard = 0
        while (s.t != 0f && guard++ < 2000) {
            s.step(H)
            worst = max(worst, abs(s.velocity - last))
            last = s.velocity
        }
        assertEquals(0f, s.t)
        assertTrue(worst <= .25f, "$worst")
    }

    @Test
    fun saveDuringARemovalPastTheHoldFinishesTheSave() {
        val s = ship()
        s.toSaved()
        s.tapPill()
        s.run(2f) { s.t < TE - .6f }
        s.tapPill()
        assertEquals(TE, s.goal)
        var lowest = s.t
        s.run(3f) {
            lowest = min(lowest, s.t)
            s.t == TE
        }
        assertEquals(TE, s.t)
        assertTrue(lowest > TW + .3f, "$lowest")
        assertEquals(ShipPhase.Saved, s.phase)
    }

    @Test
    fun cancelWhileTheTagIsHeldWinsOverTheRelease() {
        val s = ship()
        s.toHold()
        s.drag(-42f, 12f, samples = 3)
        assertTrue(s.dragging)
        s.tapPill()
        s.pressUp()
        assertEquals(0f, s.goal)
        assertFalse(s.dragging)
        assertNull(s.pressId)
        s.run(6f) { s.t == 0f }
        assertEquals(0f, s.t)
    }

    @Test
    fun aLateResetLeavesATouchedSaveAlone() {
        val s = ship()
        s.tapPill()
        s.resetUnlessTouched()
        assertEquals(TW, s.goal)

        val scripted = ship()
        scripted.tapPill(scripted = true)
        scripted.resetUnlessTouched()
        assertEquals(0f, scripted.goal)
    }

    @Test
    fun savingAgainMidCancelScrollsOnFromWhereItIs() {
        val s = ship()
        var scroll = 300f
        s.readScroll = { scroll }
        fun go(seconds: Float, track: () -> Unit = {}, until: () -> Boolean) {
            var t = 0f
            while (t < seconds && !until()) {
                s.step(H)
                s.scrollTarget()?.let { scroll = it }
                track()
                t += H
            }
        }
        s.tapPill()
        go(1.5f) { s.t > .4f }
        s.tapPill()
        go(1.5f) { s.t < .3f }
        val before = scroll
        assertTrue(before in 1f..299f, "$before")
        s.tapPill()
        var rise = 0f
        go(2f, { rise = max(rise, scroll - before) }) { s.t > .9f }
        assertTrue(rise <= 1f, "$rise")
        assertTrue(scroll < 2f, "$scroll")
    }

    @Test
    fun cancellingAnUnfinishedSaveSaysSaveCancelled() {
        val s = ship()
        s.tapPill()
        s.run(1.6f)
        s.tapPill()
        s.run(3f) { s.t == 0f }
        assertEquals(ShipSay.Cancelled, s.said)
    }

    @Test
    fun cancellingASaveStartedMidRemovalSaysSaveCancelled() {
        val s = ship()
        s.toSaved()
        s.tapPill()
        s.run(4f) { s.t < 2f }
        s.tapPill()
        assertEquals(TW, s.goal)
        s.run(.3f)
        s.tapPill()
        s.run(4f) { s.t == 0f }
        assertEquals(0f, s.t)
        assertEquals(ShipSay.Cancelled, s.said)
    }

    @Test
    fun aTapOnTheTagOrTheBottlePulls() {
        val s = ship()
        s.toHold()
        assertTrue(s.pressDown(10f, 10f))
        s.pressUp()
        assertEquals(TE, s.goal)

        val b = ship()
        b.toHold()
        b.tapBottle()
        assertEquals(TE, b.goal)
        b.run(4f) { b.t == TE }
        events.clear()
        b.tapBottle()
        assertEquals(listOf(ShipEvent.Tink), events)
        assertTrue(b.moving)
    }

    @Test
    fun theTagTakesNoPressAwayFromTheHold() {
        val s = ship()
        assertFalse(s.pressDown(10f, 10f))
        s.tapPill()
        s.run(1f)
        assertFalse(s.pressDown(10f, 10f))
    }

    @Test
    fun soundsPlayAtThePrototypesMoments() {
        val s = ship()
        s.toHold()
        assertEquals(listOf(ShipEvent.Fold, ShipEvent.Tink), events)
        events.clear()
        s.pull()
        s.run(4f) { s.t == TE }
        assertEquals(
            listOf(ShipEvent.Creak, ShipEvent.Creak, ShipEvent.Creak, ShipEvent.Cork),
            events,
        )
        events.clear()
        s.tapPill()
        s.run(8f) { s.t == 0f }
        assertEquals(listOf(ShipEvent.Pop, ShipEvent.Tink), events)
    }

    @Test
    fun aStoppedScriptLetsGoOfTheThreadAndCannotEndARealPress() {
        val s = ship()
        s.toHold()
        assertTrue(s.pressDown(100f, 100f, scripted = true))
        s.pressMove(20f, 130f, scripted = true)
        s.run(.2f)
        s.stopScript()
        assertNull(s.pressId)
        assertFalse(s.dragging)
        assertEquals(TE, s.goal)

        val real = ship()
        real.toHold()
        assertTrue(real.pressDown(100f, 100f, id = 4L))
        real.pressUp(scripted = true)
        assertEquals(4L, real.pressId)
    }

    @Test
    fun reducedMotionSavesAndRemovesAtOnce() {
        val s = ship(reduced = true)
        s.tapPill()
        assertEquals(TE, s.t)
        assertEquals(ShipSay.Saved, s.said)
        s.tapPill()
        assertEquals(0f, s.t)
        assertEquals(ShipSay.Removed, s.said)
        assertTrue(events.isEmpty())
    }

    private companion object {
        const val H = 1f / 120f
    }
}
