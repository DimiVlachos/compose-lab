package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SunPrintStateTest {
    private val stage = TestStage

    private fun SunPrintState.at(id: String) = pose(item(id))

    private fun SunPrintState.paper(vararg ids: String = arrayOf("fern", "quote", "wall")) {
        pick(*ids)
        main()
        run(3f)
    }

    @Test
    fun aTapInTheChatPicksNothingAndAHoldDoes() {
        val state = testState()
        val q = state.at("quote")

        state.down(q.x, q.y, 0L)
        state.run(.2f)
        state.up(q.x, q.y, 200L)
        assertEquals(SunPrintPhase.Chat, state.phase)

        state.down(q.x, q.y, 1_000L)
        state.run(.3f)
        assertFalse(state.item("quote").selected, "not before 420 ms")
        state.run(.2f)
        state.up(q.x, q.y, 1_500L)
        assertTrue(state.item("quote").selected)
        assertEquals(SunPrintPhase.Select, state.phase)
    }

    @Test
    fun inSelectTapsAddAndRemoveAndTheLastOneEndsIt() {
        val state = testState()
        state.pick("quote")
        state.run(1f)
        fun tap(id: String) {
            val q = state.at(id)
            state.down(q.x, q.y, 0L)
            state.up(q.x, q.y, 50L)
            state.run(.3f)
        }

        tap("wall")
        assertEquals(listOf("quote", "wall"), state.chosen.map { it.message.id })
        tap("wall")
        tap("quote")
        assertEquals(SunPrintPhase.Chat, state.phase)
    }

    @Test
    fun theSunIsDraggedAndReadyFromItsMark() {
        val state = testState()
        state.paper()
        val from = stage.sunAt(0f)
        val along = stage.trackRight - stage.trackLeft

        state.drag(from.x, from.y, from.x + along * .5f, from.y)
        state.run(1f)
        assertEquals(.5f, state.sun.x, .01f)
        assertFalse(state.ready)

        val half = stage.sunAt(state.sun.x)
        state.drag(half.x, half.y, half.x + along * .2f, half.y)
        state.run(1f)
        assertTrue(state.ready)

        val on = stage.sunAt(state.sun.x)
        state.drag(on.x, on.y, stage.trackLeft - 20f, on.y)
        state.run(1f)
        assertEquals(0f, state.sun.x, "dragged back, it goes back")
    }

    @Test
    fun aSwipeDownBeforeTheSunIsReadyOnlyNudgesTheSun() {
        val state = testState()
        state.paper()

        state.drag(213f, 200f, 213f, 420f)

        assertEquals(0f, state.rinse.to)
        assertEquals(SunPrintPhase.Paper, state.phase)
        assertEquals(SunPrintSaid.SunFirst, state.said)
    }

    @Test
    fun aShortRinseDrainsBackAndALongOneFinishesThePrint() {
        val state = testState()
        state.paper()
        state.main()
        state.run(4f)

        state.drag(213f, 130f, 213f, 220f, ms = 900L)
        assertEquals(0f, state.rinse.to)
        state.run(3f)
        assertEquals(SunPrintPhase.Paper, state.phase)

        state.drag(213f, 130f, 213f, 450f, ms = 900L)
        assertEquals(1f, state.rinse.to)
        state.run(6f)
        assertEquals(SunPrintPhase.Print, state.phase)
        assertEquals(1f, state.drying.x)
        assertEquals(1f, state.card.x)
        assertFalse(state.busy, "nothing runs on the finished print")
    }

    @Test
    fun aFlickDownRinsesHoweverShort() {
        val state = testState()
        state.paper()
        state.main()
        state.run(4f)

        state.down(213f, 130f, 0L)
        state.move(213f, 160f, 16L)
        state.move(213f, 190f, 32L)
        state.up(213f, 190f, 40L)

        assertEquals(1f, state.rinse.to)
    }

    @Test
    fun aCatchGoesOnFromWhereItIs() {
        val state = testState()
        state.paper()
        state.main()
        state.run(4f)
        state.main()
        state.run(.6f)
        val at = state.rinse.x
        assertTrue(at > 0f && at < 1f)

        state.down(213f, 300f, 0L)
        assertEquals(at, state.rinse.x)
        state.run(.5f)
        assertEquals(at, state.rinse.x, .005f, "a finger holds the water")
        state.up(213f, 300f, 500L)
        state.run(5f)
        assertEquals(1f, state.rinse.x)
    }

    @Test
    fun aMessageSlidAsideLeavesAndComesBack() {
        val state = testState()
        state.paper()
        val wall = state.item("wall")
        val q = state.at("wall")

        state.drag(q.x, q.y, q.x - 40f, q.y + 3f)
        state.run(2f)
        assertFalse(wall.out)
        assertEquals(0f, wall.dx)
        assertEquals(1f, wall.cover)

        state.drag(q.x, q.y, q.x - 130f, q.y + 6f)
        state.run(3f)
        assertTrue(wall.out)
        assertEquals(0f, wall.cover)
        assertTrue(state.anyOut)

        state.left()
        state.run(3f)
        assertFalse(wall.out)
        assertEquals(1f, wall.cover)
    }

    @Test
    fun theLastOneSlidAsideTakesThePaperAway() {
        val state = testState()
        state.paper("wall")
        val q = state.at("wall")

        state.drag(q.x, q.y, q.x - 130f, q.y)
        state.run(6f)

        assertEquals(SunPrintPhase.Chat, state.phase)
        assertFalse(state.item("wall").selected)
    }

    @Test
    fun aShortPullSpringsBackAndALongOneGoesHome() {
        val state = testState()
        state.printed()

        state.drag(213f, 300f, 213f, 350f, ms = 900L)
        state.run(3f)
        assertEquals(SunPrintPhase.Print, state.phase)
        assertEquals(0f, state.pulled.x)

        state.drag(213f, 300f, 213f, 480f, ms = 900L)
        state.run(5f)
        assertEquals(SunPrintPhase.Chat, state.phase)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        val state = testState()
        state.paper()
        val from = stage.sunAt(0f)

        state.down(from.x, from.y, 0L)
        state.down(213f, 400f, 10L)
        state.move(from.x + 100f, from.y, 100L)
        state.run(.5f)

        assertTrue(state.sun.x > .2f)
    }

    @Test
    fun noMessageEverJumpsAndTheChatEndsAsItBegan() {
        val state = testState()
        state.run(1f)
        val rest = state.items.map { state.pose(it) }
        var last = rest
        var worst = 0f
        val watch = {
            val now = state.items.map { state.pose(it) }
            for ((a, b) in last.zip(now)) {
                val onScreen = minOf(a.x, b.x) > -120f && maxOf(a.x, b.x) < stage.width + 120f
                if (a.visible && b.visible && onScreen) {
                    worst = maxOf(worst, hypot(b.x - a.x, b.y - a.y))
                }
            }
            last = now
        }

        state.pick("fern", "quote", "wall")
        state.run(1f, watch)
        state.main()
        state.run(3f, watch)
        state.main()
        state.run(4f, watch)
        val q = state.at("wall")
        state.drag(q.x, q.y, q.x - 130f, q.y, eachStep = watch)
        state.run(2f, watch)
        state.left()
        state.run(2f, watch)
        state.main()
        state.run(7f, watch)
        state.drag(213f, 300f, 213f, 520f, ms = 900L, eachStep = watch)
        state.run(5f, watch)

        assertTrue(worst <= 3200f / 120f + 24f, "a message jumped $worst dp in one step")
        assertEquals(SunPrintPhase.Chat, state.phase)
        state.items.zip(rest).forEach { (m, was) ->
            val now = state.pose(m)
            assertTrue(abs(now.x - was.x) < 1f && abs(now.y - was.y) < 1f, m.message.id)
            assertEquals(was.scale, now.scale, .001f)
            assertEquals(was.rotation, now.rotation, .001f)
        }
    }

    @Test
    fun reducedMotionLandsAtOnce() {
        val state = testState()
        state.reducedMotion = true
        state.pick("wall")
        state.run(1f / 120f)
        assertEquals(1f, state.picking.x)
        assertEquals(1f, state.item("wall").check)

        state.main()
        state.run(1f / 120f)
        assertEquals(1f, state.laying.x)
        state.main()
        state.run(1f / 120f)
        assertEquals(1f, state.sun.x)
        state.main()
        state.run(3f / 120f)
        assertEquals(1f, state.card.x)
        state.goBack()
        state.run(2f / 120f)
        assertEquals(SunPrintPhase.Chat, state.phase)
    }

    @Test
    fun nothingRunsAtRest() {
        val state = testState()
        state.run(.5f)
        assertFalse(state.busy)

        state.paper()
        state.run(2f)
        assertFalse(state.busy)
        val time = state.time
        state.run(1f)
        assertEquals(time, state.time, "time stands while the paper is dry")
    }

    @Test
    fun backOnThePaperDrainsTheWaterAndReturnsToTheChat() {
        val state = testState()
        state.paper()
        state.main()
        state.run(4f)
        state.main()
        state.run(.8f)

        state.goBack()
        state.run(6f)

        assertEquals(SunPrintPhase.Chat, state.phase)
    }

    @Test
    fun aBackGestureMovesTheSheetPartWayAndCancelsBack() {
        val state = testState()
        state.paper()

        state.backProgress(1f)
        assertTrue(state.laying.x < .8f)
        state.run(.3f)
        assertTrue(state.laying.x < .8f, "held while the gesture lasts")
        state.backCancelled()
        state.run(3f)

        assertEquals(1f, state.laying.x)
        assertEquals(SunPrintPhase.Paper, state.phase)
    }

    @Test
    fun aFullSheetSaysSoForAWhile() {
        val state = testState(SunPrintStage(320f, 420f))
        val events = mutableListOf<SunPrintEvent>()
        state.onEvent = { events += it }
        state.pick("o1", "o2", "m3", "quote", "wall", "m6")

        assertEquals(SunPrintEvent.SheetFull, events.last())
        assertTrue(state.chosen.size < 6)
        assertEquals(SunPrintNotice.SheetFull, state.notice)
        state.run(2.5f)
        assertEquals(null, state.notice)
    }

    @Test
    fun aNewSizeLaysTheMessagesOutAgainAndKeepsThem() {
        val state = testState()
        state.paper()
        val sun = state.sun.x

        state.layout(SunPrintStage(760f, 270f), TestLabel, TestSizes)

        assertEquals(listOf("fern", "quote", "wall"), state.chosen.map { it.message.id })
        assertEquals(sun, state.sun.x)
        assertTrue(state.chosen.all { it.placed != null })
    }

    @Test
    fun noWaterOrHumSoundsAsThePaperIsPutAway() {
        val pulled = testState().apply { printed() }
        val left = testState().apply { paper() }
        left.main()
        left.run(4f)

        for (state in listOf(pulled, left)) {
            var loudest = 0f
            state.goBack()
            state.run(5f) { loudest = maxOf(loudest, state.flow, state.sweep) }
            assertEquals(SunPrintPhase.Chat, state.phase)
            assertEquals(0f, loudest)
        }
    }

    @Test
    fun aBackGestureStartsFromWhereTheSheetIs() {
        val flying = testState()
        flying.pick("wall")
        flying.main()
        flying.run(.6f)
        val laid = flying.laying.x
        assertTrue(laid > 0f && laid < .9f, "laid $laid")
        flying.backProgress(0f)
        assertEquals(laid, flying.laying.x)
        flying.backProgress(1f)
        assertTrue(flying.laying.x < laid)

        val springing = testState().apply { printed() }
        springing.drag(213f, 300f, 213f, 360f, ms = 900L)
        springing.run(.1f)
        val pulled = springing.pulled.x
        assertTrue(pulled > 0f)
        springing.backProgress(0f)
        assertEquals(pulled, springing.pulled.x)
        springing.backProgress(1f)
        assertTrue(springing.pulled.x > pulled)
    }

    @Test
    fun aSheetWhoseLastMessageIsLeavingTakesNoWater() {
        val state = testState()
        state.paper("wall")
        state.main()
        state.run(4f)

        state.leaveOut(state.item("wall"), 1)
        state.run(.1f)
        state.main()
        assertEquals(0f, state.rinse.to)
        state.drag(213f, 130f, 213f, 450f, ms = 300L)
        assertEquals(0f, state.rinse.to)
        assertEquals(0f, state.rinse.x)
        state.run(6f)

        assertEquals(SunPrintPhase.Chat, state.phase)
    }

    @Test
    fun aSheetTakesAtMostSevenMessages() {
        val eight = TestMessages + PrintMessage("m7", "June", false, "One more")

        val refused = assertFailsWith<IllegalArgumentException> { SunPrintState(eight) }

        assertTrue("7" in refused.message.orEmpty(), refused.message.orEmpty())
    }
}
