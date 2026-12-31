package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest

class VanishingGlassStateTest {
    @Test
    fun itStartsStillWithEverythingInThePhoto() = edit {
        assertTrue(state.settled)
        assertEquals(OilOff, state.level)
        assertEquals(GlassHint.Circle, state.hint)
        assertFalse(state.canUndo)
        assertFalse(state.canSave)
        assertFalse(state.takesBack)
        Thing.forEach { assertEquals(GlassStage.InPhoto, state.stage(it.ordinal)) }
    }

    @Test
    fun aCircleAroundTheSkyPicksNothingAndSaysSo() = edit {
        circle(.1f, .09f, .35f, .2f)

        assertFalse(Thing.any { state.isGlass(it.ordinal) })
        assertEquals(GlassHint.Miss, state.hint)
        assertTrue(assertNotNull(state.morph).miss)
        assertEquals(listOf<GlassEvent>(GlassEvent.Missed), events)

        run(2.7f)

        assertEquals(GlassHint.Circle, state.hint)
        assertNull(state.morph)
        assertTrue(state.settled)
    }

    @Test
    fun aCircleAroundASmallPartOfAnObjectPicksNothing() = edit {
        val box = shapes[PasserBy].box

        circle((box.left + box.right) / 2 + .02f, box.top, box.right + .02f, box.top + .1f, 0f)

        assertFalse(state.isGlass(PasserBy))
    }

    @Test
    fun aLooseFivePointCirclePicksEachObject() {
        for (thing in Thing) {
            edit {
                circle(thing.ordinal)

                assertEquals(
                    Thing.map { it == thing },
                    Thing.map { state.isGlass(it.ordinal) },
                    "$thing",
                )
                assertFalse(assertNotNull(state.morph).miss)
                assertEquals(GlassStage.Glass, state.stage(thing.ordinal))
                assertEquals(listOf<GlassEvent>(GlassEvent.Drained(thing)), events)

                settle()

                assertEquals(OilRest, state.level)
                assertEquals(1f, state.colour(thing.ordinal))
                assertEquals(GlassHint.Pour, state.hint)
                assertEquals(1f, state.gripShown)
            }
        }
    }

    @Test
    fun aCircleTooSmallToSeePicksNothing() = edit {
        val box = shapes[TrashCan].box
        val u = (box.left + box.right) / 2
        val v = (box.top + box.bottom) / 2

        circle(u - .02f, v - .02f, u + .02f, v + .02f, 0f)

        assertFalse(state.isGlass(TrashCan))
        assertEquals(GlassHint.Miss, state.hint)
    }

    @Test
    fun undoHalfWayTurnsTheColourRoundAndATapTurnsItBack() = edit {
        circle(PasserBy)
        runUntil { state.rawColour(PasserBy) > .4f }
        val middle = state.rawColour(PasserBy)

        state.undo()
        runUntil { !state.isGlass(PasserBy) && state.rawColour(PasserBy) < middle }
        val low = state.rawColour(PasserBy)
        tapOn(PasserBy)

        assertTrue(state.isGlass(PasserBy))
        assertEquals(low, state.rawColour(PasserBy), .1f)
    }

    @Test
    fun theOilFollowsTheFingerAndGoesOnByItselfPastTheMiddle() = edit {
        glass(PasserBy)
        val middle = middleOf(PasserBy)

        drag(.9f, .9f - (middle - OilRest))
        run(.4f)

        assertTrue(state.dragging)
        assertEquals(middle, state.level, .02f)
        assertEquals(GlassHint.Under, state.hint)

        drop(.9f - (middle - OilRest) - .03f)
        assertEquals(1f, state.target)
        settle()

        assertEquals(1f, state.level)
        assertTrue(state.canSave)
        assertEquals(GlassStage.Gone, state.stage(PasserBy))
        assertEquals(GlassHint.PullDown, state.hint)
        assertEquals(
            listOf(
                GlassEvent.Drained(GlassObject.PasserBy),
                GlassEvent.Landed(listOf(GlassObject.PasserBy)),
            ),
            events,
        )
        assertFalse(state.takesBack)
    }

    @Test
    fun letGoEarlyAndTheOilFallsBack() = edit {
        glass(PasserBy)

        drag(.9f, .75f)
        run(.3f)
        drop(.75f)

        assertEquals(OilRest, state.target)
        settle()
        assertEquals(OilRest, state.level)
    }

    @Test
    fun theOilComesDownFromTheTopEdge() = edit {
        glass(PasserBy)
        state.pour(true)
        settle()

        drag(.04f, .3f)
        run(.2f)
        assertTrue(state.dragging && state.level < .8f, "at ${state.level}")
        drop(.3f)
        assertEquals(1f, state.target, "let go early, it fills up again")
        runUntil { state.level > .85f }

        drag(.04f, .75f)
        run(.2f)
        drop(.75f)
        assertEquals(OilRest, state.target, "pulled past the middle, it drains")
    }

    @Test
    fun movingOilCanBeCaughtAndADraggedOneCancelled() = edit {
        glass(PasserBy)
        state.pour(true)
        run(.3f)
        val caught = state.level

        state.down(Width / 2, Height / 2, 7, millis)
        run(.02f)
        state.move(Width / 2, Height / 2 - 20, 7, millis)

        assertTrue(state.dragging)
        assertEquals(caught, state.level, .1f)

        state.cancel(7)

        assertFalse(state.dragging)
        assertTrue(state.target == 1f || state.target == OilRest)
        settle()
    }

    @Test
    fun aFlickUpPoursItAllAndAFlickDownDrainsIt() = edit {
        glass(PasserBy)

        drag(.9f, .7f, pause = .008f)
        drop(.7f)
        assertEquals(1f, state.target)
        settle()

        drag(.05f, .28f, pause = .008f)
        drop(.28f)
        assertEquals(OilRest, state.target)
    }

    @Test
    fun aTapOnTheGlassBringsTheColourBackAndTheOilLeaves() = edit {
        glass(PasserBy)

        tapOn(PasserBy)
        assertFalse(state.isGlass(PasserBy))
        settle()

        assertEquals(OilOff, state.level)
        assertEquals(0f, state.colour(PasserBy))
        assertEquals(GlassEvent.Coloured(GlassObject.PasserBy), events.last())
        assertFalse(state.canUndo)
    }

    @Test
    fun aSecondCircleAfterAFullPourKeepsTheFirstRemovalAndUndoGoesBackInOrder() = edit {
        glass(TrashCan)
        state.pour(true)
        settle()

        circle(Umbrella)

        assertTrue(state.isGone(TrashCan))
        assertEquals(GlassStage.Gone, state.stage(TrashCan))
        assertEquals(GlassStage.Glass, state.stage(Umbrella))
        assertTrue(state.level < OilRest, "the oil starts again from below")
        settle()
        state.pour(true)
        settle()
        assertEquals(GlassStage.Gone, state.stage(Umbrella))
        assertTrue(state.canSave)
        state.save()
        assertTrue(state.isSaved)
        assertFalse(state.canSave)
        assertEquals(GlassHint.Saved, state.hint)

        state.undo()
        settle()
        assertFalse(state.isGlass(Umbrella), "only the last one comes back")
        assertEquals(GlassStage.Gone, state.stage(TrashCan))
        assertEquals(GlassHint.CircleMore, state.hint)
        assertFalse(state.isSaved)

        state.undo()
        settle()
        assertFalse(Thing.any { state.isGlass(it.ordinal) })
        assertEquals(OilOff, state.level)
    }

    @Test
    fun aButtonGoesFromColourToGlassToGoneAndBack() = edit {
        state.toggle(Umbrella)
        settle()
        assertEquals(GlassStage.Glass, state.stage(Umbrella))

        state.toggle(Umbrella)
        settle()
        assertEquals(1f, state.level)

        state.toggle(Umbrella)
        settle()
        assertEquals(OilRest, state.level)
        assertEquals(GlassStage.Glass, state.stage(Umbrella))
    }

    @Test
    fun bringingBackSaysWhatComesBackWithIt() = edit {
        glass(PasserBy)
        state.turnToGlass(Umbrella)
        state.pour(true)
        settle()
        val both = GlassEvent.Restored(listOf(GlassObject.PasserBy, GlassObject.Umbrella))
        events.clear()

        state.toggle(Umbrella)

        assertEquals(listOf<GlassEvent>(both), events)

        settle()
        state.pour(true)
        settle()
        state.turnToGlass(TrashCan)
        settle()
        events.clear()

        state.toggle(PasserBy)

        assertEquals(listOf<GlassEvent>(both), events)
    }

    @Test
    fun aGrowingCircleRedrawsTheLineAlone() = edit {
        assertTrue(state.down(100f, 100f, 7, millis))
        state.move(130f, 100f, 7, millis)
        val frame = state.frame
        val ink = state.ink
        val wake = state.wake

        state.move(160f, 130f, 7, millis)

        assertTrue(state.ink > ink)
        assertEquals(frame, state.frame)
        assertEquals(wake, state.wake)
    }

    @Test
    fun theSliderMovesTheOilBetweenRestAndFull() = edit {
        state.setGoal(.5f)
        assertEquals(OilOff, state.target, "nothing to pour on")
        glass(PasserBy)

        state.setGoal(state.target + .06f)
        settle()
        assertEquals(OilRest + .06f, state.level, .001f)
        state.setGoal(0f)
        assertEquals(OilRest, state.target)
        state.setGoal(.99f)
        assertEquals(1f, state.target)
    }

    @Test
    fun nothingJumpsWhileASpringOrAFingerMovesIt() = edit {
        var oil = state.level
        val colours = FloatArray(3) { state.colour(it) }
        var worstOil = 0f
        var worstColour = 0f
        watch = {
            worstOil = maxOf(worstOil, abs(state.level - oil))
            oil = state.level
            for (i in 0 until 3) {
                worstColour = maxOf(worstColour, abs(state.colour(i) - colours[i]))
                colours[i] = state.colour(i)
            }
        }

        circle(PasserBy)
        settle()
        drag(.9f, .5f)
        drop(.5f)
        settle()
        drag(.04f, .9f)
        drop(.9f)
        run(.2f)
        state.pour(true)
        run(.2f)
        state.undo()
        settle()

        assertTrue(worstOil in .001f..(.08f), "oil $worstOil")
        assertTrue(worstColour in .001f..(.04f), "colour $worstColour")
    }

    @Test
    fun withLessMotionEverythingLandsInOneStep() = edit {
        state.reducedMotion = true

        circle(PasserBy)

        assertEquals(1f, state.colour(PasserBy))
        assertEquals(OilRest, state.level)
        assertNull(state.morph)
        assertEquals(1f, state.gripShown)

        state.pour(true)
        assertEquals(1f, state.level)

        state.undo()
        run(.01f)
        assertEquals(0f, state.colour(PasserBy))
        assertEquals(OilOff, state.level)
        assertTrue(state.settled)
    }

    @Test
    fun aBackGestureLowersTheOilAndBringsTheColourWithIt() = edit {
        glass(PasserBy)
        assertTrue(state.takesBack)

        state.backProgressed(.5f)
        run(.1f)

        assertEquals((OilRest + OilOff) / 2, state.level, .001f)
        assertEquals(.5f, state.rawColour(PasserBy), .001f)

        state.backCancelled()
        settle()
        assertEquals(OilRest, state.level)
        assertEquals(1f, state.rawColour(PasserBy))
        assertEquals(GlassStage.Glass, state.stage(PasserBy))

        state.backProgressed(.8f)
        state.backCompleted()
        settle()
        assertEquals(OilOff, state.level)
        assertEquals(0f, state.rawColour(PasserBy))
        assertFalse(state.takesBack)
    }

    private class Editor(val shapes: List<ObjectShape>) {
        val events = mutableListOf<GlassEvent>()
        var millis = 0L
        var watch: () -> Unit = {}
        val state =
            VanishingGlassState().also {
                it.onEvent = events::add
                it.load(shapes)
                it.size(Width, Height)
            }

        // In steps of a screen's frame.
        fun run(seconds: Float) {
            var left = seconds
            while (left > 1e-6f) {
                state.step(minOf(left, 1f / 120))
                millis += 8
                left -= 1f / 120
                watch()
            }
        }

        fun runUntil(done: () -> Boolean) {
            var steps = 0
            while (!done()) {
                assertTrue(steps++ < 1200, "never happened")
                run(1f / 120)
            }
        }

        fun settle() = runUntil { state.settled }

        // Five points round a box, open at the end, as a finger leaves it.
        fun circle(left: Float, top: Float, right: Float, bottom: Float, margin: Float = .03f) {
            val u = (left + right) / 2
            val v = (top + bottom) / 2
            val across = (right - left) / 2 + margin
            val down = (bottom - top) / 2 + margin
            val points =
                (0..5).map {
                    val a = -1.6f + 5.6f * it / 5
                    (u + across * 1.28f * cos(a)) * Width to (v + down * 1.22f * sin(a)) * Height
                }
            assertTrue(state.down(points[0].first, points[0].second, 7, millis))
            for ((x, y) in points.drop(1)) {
                run(.016f)
                state.move(x, y, 7, millis)
            }
            state.up(points.last().first, points.last().second, 7, millis)
        }

        fun circle(thing: Int) {
            val box = shapes[thing].box
            circle(box.left, box.top, box.right, box.bottom)
        }

        fun glass(thing: Int) {
            circle(thing)
            settle()
        }

        fun drag(from: Float, to: Float, pause: Float = .022f) {
            assertTrue(state.down(Width / 2, from * Height, 7, millis))
            for (i in 1..5) {
                run(pause)
                state.move(Width / 2, (from + (to - from) * i / 5) * Height, 7, millis)
            }
        }

        fun drop(at: Float) = state.up(Width / 2, at * Height, 7, millis)

        fun tapOn(thing: Int) {
            val points = shapes[thing].points
            val middle = points.size / 4
            val x = points[2 * middle] * Width
            val y = points[2 * middle + 1] * Height
            assertTrue(state.down(x, y, 7, millis))
            state.up(x, y, 7, millis)
        }

        fun middleOf(thing: Int) = 1f - (shapes[thing].box.top + shapes[thing].box.bottom) / 2
    }

    private fun edit(check: Editor.() -> Unit): TestResult = runTest {
        Editor(loadVanishingGlassImages().shapes).check()
    }

    private companion object {
        const val Width = 360f
        const val Height = 480f
        val Thing = GlassObject.entries
        val PasserBy = GlassObject.PasserBy.ordinal
        val Umbrella = GlassObject.Umbrella.ordinal
        val TrashCan = GlassObject.TrashCan.ordinal
    }
}
