package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Width = 411f
private const val Height = 790f
private const val Y = 440f
private const val Tick = 1f / 120f
private const val Finger = 7L

class FridgeDoorStateTest {
    private val layout = FridgeDoorLayout(Width, Height)
    private val events = mutableListOf<FridgeDoorEvent>()
    private val door =
        FridgeDoorState().apply {
            size(Width, Height)
            onEvent = { events += it }
        }
    private var ticks = 0

    private val now: Long
        get() = (ticks * 1000L) / 120

    @Test
    fun theSealHoldsUnderTwentyFourDp() {
        drag(58f, 72f)
        run(.3f)

        assertTrue(door.stuck)
        assertTrue(door.pull > .3f, "pull ${door.pull}")
        assertTrue(door.angle < 3f, "angle ${door.angle}")

        release()
        run(1.5f)

        assertTrue(door.stuck)
        assertFalse(door.open)
        assertEquals(0f, door.pull, .01f)
        assertEquals(emptyList(), events)
    }

    @Test
    fun theGrabbedPointStaysUnderTheFinger() {
        drag(58f, 170f)
        run(.8f)

        val shown = layout.screenX(Width - 58f, door.angle)

        assertEquals(170f, shown, 2f)
        assertEquals(listOf(FridgeDoorEvent.Gave), events)
    }

    @Test
    fun aDoorStoppedMidwayFollowsBackAndOpens() {
        drag(58f, 170f)
        run(.8f)
        val middle = door.angle

        move(125f)
        run(.4f)

        assertFalse(door.stuck)
        assertTrue(door.angle < middle - 6f, "${door.angle} from $middle")

        move(210f)
        run(.2f)
        release()
        run(3f)

        assertTrue(door.open)
        assertEquals(MaxAngle, door.angle, .3f)
        assertTrue(door.light > .98f, "light ${door.light}")
    }

    @Test
    fun aFlickOfTwoSamplesOpensIt() {
        down(70f)
        run(.016f)
        move(130f)
        run(.016f)
        move(190f)
        release()

        assertTrue(door.open)
        run(3f)
        assertEquals(MaxAngle, door.angle, .3f)
    }

    @Test
    fun aCancelledDragSettlesByWhereItIs() {
        down(70f)
        run(.016f)
        move(92f)
        run(.016f)
        move(100f)
        release(lost = true)
        run(2f)

        assertFalse(door.open, "a flick, but cancelled under 24 degrees")
        assertTrue(door.stuck)

        drag(58f, 240f)
        run(.5f)
        release(lost = true)
        run(3f)

        assertTrue(door.open)
    }

    @Test
    fun aTouchCatchesTheClosingDoorAndAFlickOpensItAgain() {
        opened()
        door.setOpen(false)
        runUntil { door.angle < 42f }

        down(300f)
        run(.2f)
        val held = door.angle
        run(.15f)

        assertFalse(door.stuck)
        assertTrue(abs(door.angle - held) < 4f, "${door.angle} from $held")

        move(320f)
        run(.02f)
        move(345f)
        run(.02f)
        move(352f)
        release()

        assertTrue(door.open)
        run(3f)
        assertEquals(MaxAngle, door.angle, .3f)
    }

    @Test
    fun theSealPullsItShutUnderTheFinger() {
        opened()
        events.clear()
        val radius = layout.doorWidth * .8f

        drag(layout.screenX(radius, MaxAngle), layout.screenX(radius, 2f))
        run(.7f)

        assertTrue(door.stuck)
        assertEquals(listOf(FridgeDoorEvent.Shut), events)

        release()
        run(1.5f)

        assertTrue(door.stuck)
        assertFalse(door.open)
        assertEquals(listOf(FridgeDoorEvent.Shut), events)
    }

    @Test
    fun theSameFingerOpensTheShutSealAgain() {
        opened()
        events.clear()
        val radius = layout.doorWidth * .8f
        val from = layout.screenX(radius, MaxAngle)
        val to = layout.screenX(radius, 2f)
        drag(from, to)
        run(.7f)

        move(to + 20f)
        run(.2f)
        assertTrue(door.stuck)

        move(to + 120f)
        run(.4f)

        assertFalse(door.stuck)
        assertEquals(listOf(FridgeDoorEvent.Shut, FridgeDoorEvent.Gave), events)
    }

    @Test
    fun aVerticalDragLeavesTheDoor() {
        down(100f)
        run(.05f)

        val dragging = door.move(110f, Y - 60f, Finger, now)

        assertFalse(dragging)
        run(.3f)
        assertTrue(door.stuck)
        assertEquals(0f, door.pull, .01f)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        drag(58f, 170f)
        run(.5f)
        val held = door.angle

        door.down(300f, Y, 8L, now)
        assertFalse(door.move(100f, Y, 8L, now))
        door.release(8L, now)
        run(.3f)

        assertFalse(door.stuck)
        assertEquals(held, door.angle, .5f)
    }

    @Test
    fun theButtonOpensAndClosesWithoutTheHold() {
        door.setOpen(true)

        assertTrue(door.open)
        run(.25f)
        assertFalse(door.stuck)
        run(3f)
        assertEquals(MaxAngle, door.angle, .3f)

        door.setOpen(false)
        run(3f)

        assertTrue(door.stuck)
        assertEquals(0f, door.angle)
        assertEquals(listOf(FridgeDoorEvent.Gave, FridgeDoorEvent.Shut), events)
    }

    @Test
    fun choosingClosesTheDoorOnThatPage() {
        opened()

        door.choose(3)

        assertFalse(door.open)
        assertEquals(3, door.page)
        assertEquals(0, door.previousPage)
        assertTrue(door.slide < .1f, "slide ${door.slide}")
        run(5f)
        assertTrue(door.stuck)
        assertEquals(1f, door.slide)
        assertEquals(0f, door.light)
    }

    @Test
    fun choosingThePreviousPageDuringTheSlideTurnsBack() {
        opened()
        door.choose(3)
        run(.1f)
        val shown = door.slide

        door.choose(0)

        assertEquals(0, door.page)
        assertEquals(3, door.previousPage)
        assertEquals(1f - shown, door.slide, .001f)
    }

    @Test
    fun withReducedMotionTheDoorIsSimplyOpenOrShut() {
        door.reducedMotion = true

        door.setOpen(true)

        assertEquals(MaxAngle, door.angle)
        assertFalse(door.stuck)
        run(.05f)
        assertTrue(door.light in .05f..(.9f), "light ${door.light}")
        run(2f)
        assertEquals(0f, door.mist)
        assertTrue(door.settled)

        door.choose(2)

        assertEquals(0f, door.angle)
        assertTrue(door.stuck)
        assertEquals(1f, door.slide)
        run(2f)
        assertTrue(door.settled)
        assertEquals(listOf(FridgeDoorEvent.Gave, FridgeDoorEvent.Shut), events)
    }

    @Test
    fun withReducedMotionADragStillFollowsTheFinger() {
        door.reducedMotion = true

        drag(58f, 170f)
        run(.8f)

        assertEquals(170f, layout.screenX(Width - 58f, door.angle), 2f)
    }

    @Test
    fun backPartShutsTheDoorAndCancellingReopensIt() {
        opened()

        door.backProgressed(.5f)
        run(.3f)

        assertEquals(MaxAngle / 2f, door.angle, .5f)
        assertTrue(door.open)

        door.backCancelled()
        run(3f)

        assertEquals(MaxAngle, door.angle, .3f)
    }

    @Test
    fun completingBackShutsTheDoor() {
        opened()
        events.clear()

        door.backProgressed(1f)
        run(.3f)

        assertFalse(door.stuck)
        assertEquals(emptyList(), events)

        door.backCompleted()
        run(3f)

        assertFalse(door.open)
        assertTrue(door.stuck)
        assertEquals(listOf(FridgeDoorEvent.Shut), events)
    }

    @Test
    fun backWithoutProgressShutsTheDoor() {
        opened()

        door.backCompleted()
        run(3f)

        assertTrue(door.stuck)
        assertFalse(door.open)
    }

    @Test
    fun backDoesNothingToAShutDoor() {
        door.backProgressed(.5f)
        run(.2f)

        assertTrue(door.stuck)
        assertEquals(0f, door.angle)
    }

    @Test
    fun theDoorNeverJumps() {
        door.setOpen(true)
        assertTrue(largestStep(3f) <= 3f)
        door.setOpen(false)
        assertTrue(largestStep(3f) <= 3f)

        // The catch-up as the seal gives is the seal's own, so it is left out.
        drag(58f, 130f)
        run(.4f)
        var worst = 0f
        var x = 130f
        while (x < 330f) {
            x += 3f
            move(x)
            worst = max(worst, largestStep(2 * Tick))
        }
        release()
        worst = max(worst, largestStep(3f))

        assertTrue(worst <= 3f, "$worst")
    }

    @Test
    fun theShutDoorSettlesAndSleeps() {
        assertTrue(door.settled)
        door.setOpen(true)
        assertFalse(door.settled)
        run(8f)

        assertFalse(door.settled, "the mist drifts while the door is open")
        assertTrue(door.mist > 0f)

        door.setOpen(false)
        run(8f)

        assertTrue(door.settled)
        assertEquals(0f, door.mist)
        assertEquals(0f, door.light)
        assertEquals(1f, door.seal)
    }

    private fun opened() {
        door.setOpen(true)
        run(3f)
    }

    private fun run(seconds: Float) {
        repeat((seconds * 120f).toInt().coerceAtLeast(1)) {
            door.step(Tick)
            ticks++
        }
    }

    private fun largestStep(seconds: Float): Float {
        var worst = 0f
        repeat((seconds * 120f).toInt()) {
            val before = door.angle
            run(Tick)
            worst = max(worst, abs(door.angle - before))
        }
        return worst
    }

    private fun runUntil(reached: () -> Boolean) {
        var left = 600
        while (!reached() && left-- > 0) run(Tick)
        assertTrue(reached())
    }

    private fun down(x: Float) = door.down(x, Y, Finger, now)

    private fun move(x: Float) {
        door.move(x, Y, Finger, now)
    }

    private fun release(lost: Boolean = false) = door.release(Finger, now, lost)

    private fun drag(from: Float, to: Float) {
        down(from)
        for (i in 1..5) {
            run(.024f)
            move(from + (to - from) * i / 5f)
        }
    }
}
