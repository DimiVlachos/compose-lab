@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.core.presentation.components.crystalball

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class CrystalBallStateTest {
    private val events =
        listOf(
                "Haunted hayride",
                "Haunted house on Route 9",
                "Haunted history walk",
                "Harvest moon concert",
                "Hot cider tasting",
                "Pumpkin carving night",
                "Pumpkin patch & hay maze",
                "Pie contest",
                "Costume parade",
                "Candy crawl",
                "Corn maze by flashlight",
                "Ghost tour by lantern",
                "Graveyard stories",
                "Spooky story hour",
                "Scarecrow festival",
                "Trick-or-treat trail",
                "Witch's brew bake sale",
                "Moonlight movie night",
                "Bonfire & s'mores",
                "Cider donuts",
            )
            .map { EventItem(it, "") }

    // A monospaced stand-in for the field's text layout: 8 dp a letter from x 76.
    private val mono = GlyphPlaces { _, i -> Offset(76f + i * 8f + 4f, 120f) }

    private class FrameClock(private val scheduler: TestCoroutineScheduler) : MonotonicFrameClock {
        var gap = 16L

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            delay(gap)
            return onFrame(scheduler.currentTime * 1_000_000L)
        }
    }

    private fun TestScope.ball(
        items: List<EventItem> = events,
        clock: FrameClock = FrameClock(testScheduler),
    ): CrystalBallState {
        val scope = CoroutineScope(backgroundScope.coroutineContext + clock)
        return CrystalBallState(items, TextFieldState(), scope).apply {
            glyphs = mono
            ballAt(Offset(28f, 120f), 15f)
            for (k in 0 until 4) anchorAt(k, Offset(80f, 172f + k * CrystalBallState.RowH))
            scope.launch { animate() }
        }
    }

    private fun CrystalBallState.type(text: String) {
        for (ch in text) {
            field.edit { append(ch) }
            onText(field.text.toString())
        }
    }

    private fun CrystalBallState.titles() =
        slots
            .filter { it.phase == SlotPhase.Shown }
            .map { (it.item as Suggestion.Event).item.title }

    private fun title(slot: Slot) = (slot.item as? Suggestion.Event)?.item?.title

    // Each title starts with the one before it, so a longer query hands a row up a slot.
    private val ks = listOf("Ka", "Kab", "Kabc").map { EventItem(it, "") }

    private fun TestScope.run(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun theMatcherTakesWordPrefixesUpToMaxRowsAndOtherwiseOffersTheHints() {
        val haunt = CrystalBallState.match(events, "haunt", 4)
        assertEquals(
            listOf("Haunted hayride", "Haunted house on Route 9", "Haunted history walk"),
            haunt.map { (it as Suggestion.Event).item.title },
        )
        assertEquals(
            listOf("Hot cider tasting", "Cider donuts"),
            CrystalBallState.match(events, " Cider ", 4).map {
                (it as Suggestion.Event).item.title
            },
        )
        assertEquals(
            "Pumpkin patch & hay maze",
            (CrystalBallState.match(events, "hay", 4)[1] as Suggestion.Event).item.title,
        )
        assertEquals(2, CrystalBallState.match(events, "h", 2).size)
        assertEquals(4, CrystalBallState.match(events, "h", 4).size)
        assertEquals(emptyList(), CrystalBallState.match(events, "  ", 4))
        assertEquals(listOf(Suggestion.Hints), CrystalBallState.match(events, "zz", 4))
        assertEquals(listOf(Suggestion.Hints), CrystalBallState.match(events, "ide", 4))
        assertEquals(listOf("pumpkin", "ghost", "cider"), CrystalBallState.HintWords)
    }

    @Test
    fun theBallReadsOnceAfterAPauseOf560Ms() = runTest {
        val s = ball()
        s.type("haunt")
        assertNotNull(s.reading)
        run(CrystalBallState.ReadMs - 1)
        assertTrue(s.slots.all { it.phase == SlotPhase.Empty })
        assertNotNull(s.reading)
        run(2)
        assertNull(s.reading)
        assertTrue(
            s.slots.take(3).all { it.phase != SlotPhase.Empty },
            "${s.slots.map { it.phase }}",
        )
        assertEquals(SlotPhase.Empty, s.slots[3].phase)
        run(3_000)
        assertEquals(
            listOf("Haunted hayride", "Haunted house on Route 9", "Haunted history walk"),
            s.titles(),
        )
        assertEquals(Announcement.Count(3), s.announcement)
    }

    @Test
    fun noMatchShowsTheHintsAndPickingOneFillsTheQueryAndReadsIt() = runTest {
        val s = ball()
        s.type("zz")
        run(3_000)
        assertEquals(Suggestion.Hints, s.slots[0].item)
        assertEquals(SlotPhase.Shown, s.slots[0].phase)
        assertEquals(Announcement.NoSuggestions, s.announcement)
        s.pickHint("cider")
        assertEquals("cider", s.field.text.toString())
        assertEquals("cider", s.query)
        assertNotNull(s.reading)
        run(CrystalBallState.ReadMs - 1)
        assertEquals(Suggestion.Hints, s.slots[0].item)
        run(3_000)
        assertNull(s.reading)
        assertEquals(listOf("Hot cider tasting", "Cider donuts"), s.titles())
    }

    @Test
    fun pickingCancelsThePendingRead() = runTest {
        val s = ball()
        s.type("cid")
        run(3_000)
        s.type("e")
        assertNotNull(s.reading)
        assertTrue(s.pick(0))
        assertNull(s.reading)
        assertEquals("Hot cider tasting", s.query)
        assertEquals("Hot cider tasting", s.field.text.toString())
        run(3_000)
        assertTrue(s.slots[0].picked)
        assertEquals(SlotPhase.Shown, s.slots[0].phase)
        assertTrue(s.slots.drop(1).all { it.phase == SlotPhase.Empty })
        assertEquals(Announcement.Picked("Hot cider tasting"), s.announcement)
    }

    @Test
    fun aRowStillCondensingCanBePicked() = runTest {
        val s = ball()
        s.type("ho")
        // The row starts condensing 764 ms into its wisp's flight, over 810 ms.
        run(CrystalBallState.ReadMs + 920)
        val slot = s.slots[0]
        assertEquals(SlotPhase.Entering, slot.phase)
        assertTrue(slot.condense.value in .02f..0.5f, "${slot.condense.value}")
        assertTrue(s.pick(0))
        run(2_000)
        assertEquals(SlotPhase.Shown, slot.phase)
        assertEquals(1f, slot.condense.value)
    }

    @Test
    fun typingDuringAClearCancelsIt() = runTest {
        val s = ball()
        s.type("pie")
        run(3_000)
        s.clear()
        run(200)
        assertTrue(s.clearing)
        assertEquals("", s.query)
        assertEquals("", s.field.text.toString())
        s.type("g")
        assertFalse(s.clearing)
        assertEquals("g", s.query)
        run(4_000)
        assertTrue(s.fog < .1f, "${s.fog}")
        assertNotEquals(Announcement.Cleared, s.announcement)
    }

    @Test
    fun aClearTakesEverythingBackAndAnnouncesIt() = runTest {
        val s = ball()
        s.type("haunt")
        run(3_000)
        s.clear()
        runCurrent()
        assertEquals(5, s.flights.size)
        assertTrue(s.hush)
        run(6_000)
        assertFalse(s.clearing)
        assertFalse(s.hush)
        assertTrue(s.slots.all { it.phase == SlotPhase.Empty })
        assertTrue(s.flights.isEmpty() && s.wisps.isEmpty())
        assertEquals(Announcement.Cleared, s.announcement)
    }

    @Test
    fun aDroppedRowsWispFadesWhereItIsAndDoesNotLand() = runTest {
        val s = ball()
        s.type("h")
        run(CrystalBallState.ReadMs + 100)
        val flying = s.wisps.filter { it.dir > 0 }
        assertTrue(flying.isNotEmpty())
        s.field.edit { delete(0, length) }
        s.onText("")
        run(120)
        assertTrue(flying.all { it.dying != null || it !in s.wisps })
        // A wisp takes 1.27 s to land; a dying one is gone in 390 ms.
        run(400)
        assertTrue(s.wisps.none { it.dir > 0 })
    }

    @Test
    fun aKeptMatchIsHandedToItsNewSlotAtOnceAndGlidesThere() = runTest {
        val s = ball()
        s.type("h")
        run(4_000)
        assertEquals(4, s.titles().size)
        val house = s.slots[1].item
        s.type("ou")
        run(CrystalBallState.ReadMs + 1)
        assertEquals(house, s.slots[0].item)
        assertEquals(SlotPhase.Shown, s.slots[0].phase)
        assertTrue(s.wisps.none { it.slot === s.slots[0] && it.dir > 0 })
        var last = s.slots[0].y.value
        var saw = false
        repeat(60) {
            run(16)
            val y = s.slots[0].y.value
            if (y > 1f) saw = true
            assertTrue(y <= last + 1e-3f, "went back from $last to $y")
            assertTrue(last - y < 8f, "jumped from $last to $y")
            last = y
        }
        assertTrue(saw)
        assertTrue(abs(last) < .5f, "$last")
    }

    @Test
    fun aSweepOfFortyDpOrThirtyTwoSidewaysClearsAndAWobbleOnlyStirs() = runTest {
        val s = ball()
        val b = s.ball
        assertTrue(s.sweepDown(b.x, b.y))
        for (i in 1..5) s.sweepMove(b.x + i * 12f, b.y + if (i % 2 == 1) -3f else 3f)
        assertEquals(SweepResult.Clear, s.sweepUp())

        assertTrue(s.sweepDown(b.x, b.y))
        s.sweepMove(b.x + 17f, b.y)
        s.sweepMove(b.x + 34f, b.y)
        assertEquals(SweepResult.Clear, s.sweepUp())

        assertTrue(s.sweepDown(b.x, b.y))
        for (i in 1..4) s.sweepMove(b.x, b.y + if (i % 2 == 1) 11f else 0f)
        assertEquals(SweepResult.Clear, s.sweepUp())

        assertTrue(s.sweepDown(b.x, b.y))
        s.sweepMove(b.x + 6f, b.y + 4f)
        s.sweepMove(b.x + 10f, b.y - 4f)
        s.sweepMove(b.x + 4f, b.y)
        assertEquals(SweepResult.Stir, s.sweepUp())

        assertTrue(s.sweepDown(b.x, b.y))
        s.sweepMove(b.x + 3f, b.y + 2f)
        assertEquals(SweepResult.None, s.sweepUp())

        assertFalse(s.sweepDown(b.x + 80f, b.y))
        assertEquals(SweepResult.None, s.sweepUp())
    }

    // The strip left of the ball, out to the screen's edge, is the sweep's path: the system's
    // back gesture is kept off it, so the ball must take a sweep that starts there.
    @Test
    fun aSweepFromTheScreensEdgeLeftOfTheBallIsTheBalls() = runTest {
        val s = ball()
        s.ballAt(Offset(60f, 120f), 15f)
        val b = s.ball
        assertTrue(s.sweepDown(4f, b.y))
        for (i in 1..5) s.sweepMove(4f + i * 14f, b.y)
        assertEquals(SweepResult.Clear, s.sweepUp())
        assertFalse(s.sweepDown(4f, b.y + s.ballR + 30f))
    }

    @Test
    fun aRealTouchOnTheBallIsNotTakenOverByTheScriptsSweep() = runTest {
        val s = ball()
        val b = s.ball
        assertTrue(s.sweepDown(b.x, b.y, scripted = true))
        s.sweepMove(b.x + 20f, b.y, scripted = true)
        assertTrue(s.sweepDown(b.x, b.y))
        s.sweepMove(b.x + 30f, b.y, scripted = true)
        s.sweepMove(b.x + 50f, b.y, scripted = true)
        s.sweepCancel(scripted = true)
        s.sweepMove(b.x + 2f, b.y)
        assertEquals(SweepResult.None, s.sweepUp())
    }

    @Test
    fun theGlowAndTheFogNeverJump() = runTest {
        val s = ball()
        var maxGlow = 0f
        var lastGlow = s.glow
        fun sample(ms: Int) {
            repeat(ms / 16) {
                run(16)
                maxGlow = maxOf(maxGlow, abs(s.glow - lastGlow))
                lastGlow = s.glow
            }
        }
        for (ch in "haunt") {
            s.type("$ch")
            sample(96)
        }
        sample(3_000)
        assertTrue(maxGlow > 0f)
        assertTrue(maxGlow < .06f, "glow moved $maxGlow in a frame")

        val b = s.ball
        s.sweepDown(b.x, b.y)
        for (i in 1..5) s.sweepMove(b.x + i * 12f, b.y)
        var maxFog = 0f
        var lastFog = s.fog
        assertEquals(SweepResult.Clear, s.sweepUp())
        repeat(400) {
            run(16)
            maxFog = maxOf(maxFog, abs(s.fog - lastFog))
            lastFog = s.fog
        }
        assertTrue(maxFog < .1f, "fog moved $maxFog in a frame")
        assertTrue(s.fog < .01f)

        // A wobble stirs the fog, which eases back down without rising again.
        s.sweepDown(b.x, b.y)
        s.sweepMove(b.x + 8f, b.y + 6f)
        s.sweepMove(b.x + 2f, b.y)
        s.sweepMove(b.x + 9f, b.y - 5f)
        assertEquals(SweepResult.Stir, s.sweepUp())
        val stirred = s.fog
        assertTrue(stirred > .05f, "$stirred")
        lastFog = stirred
        repeat(120) {
            run(16)
            assertTrue(s.fog <= lastFog + 1e-4f, "rose from $lastFog to ${s.fog}")
            assertTrue(lastFog - s.fog < .1f)
            lastFog = s.fog
        }
        assertTrue(s.fog < .02f, "${s.fog}")
    }

    // A row that stops matching sinks all the way before its slot takes the next one: it neither
    // freezes nor vanishes.
    @Test
    fun aSlotTakingANewRowLetsTheOldOneSinkFirst() = runTest {
        val s = ball()
        s.type("pie")
        run(3_000)
        val slot = s.slots[0]
        assertEquals("Pie contest", title(slot))
        s.field.setTextAndPlaceCursorAtEnd("cos")
        s.onText("cos")
        run(CrystalBallState.ReadMs + 1)
        var last = slot.condense.value
        var lastPie = last
        repeat(120) {
            run(16)
            val c = slot.condense.value
            if (title(slot) == "Pie contest") {
                assertTrue(c <= last + 1e-4f, "rose from $last to $c")
                lastPie = c
            }
            last = c
        }
        assertTrue(lastPie < .02f, "the old row was cut at $lastPie")
        assertEquals("Costume parade", title(slot))
    }

    @Test
    fun aRowHandedOnWhileStillCondensingGoesOnFromWhereItWas() = runTest {
        val s = ball(ks)
        s.type("k")
        run(CrystalBallState.ReadMs + 1)
        run(980)
        s.type("ab")
        run(CrystalBallState.ReadMs - 1)
        val was = s.slots[1].condense.value
        assertTrue(was in .5f..0.98f, "$was")
        run(2)
        assertEquals("Kab", title(s.slots[0]))
        var last = s.slots[0].condense.value
        assertTrue(abs(last - was) < .05f, "snapped from $was to $last")
        repeat(80) {
            run(16)
            val c = s.slots[0].condense.value
            assertTrue(c >= last - 1e-4f, "fell from $last to $c")
            assertTrue(c - last < .1f, "jumped from $last to $c")
            last = c
        }
        assertEquals(1f, last)
    }

    @Test
    fun aRowHandedOnMidGlideStartsFromWhereItIs() = runTest {
        val s = ball(ks)
        s.type("k")
        run(4_000)
        s.type("ab")
        run(CrystalBallState.ReadMs + 1)
        assertEquals("Kabc", title(s.slots[1]))
        s.type("c")
        run(CrystalBallState.ReadMs - 1)
        val y = s.slots[1].y.value
        assertTrue(y > 1f, "$y")
        val at = CrystalBallState.RowH + y
        run(2)
        assertEquals("Kabc", title(s.slots[0]))
        assertTrue(abs(s.slots[0].y.value - at) < 1.5f, "jumped from $at to ${s.slots[0].y.value}")
    }

    @Test
    fun theRowAHandedOnRowLandsOnSinksIntoTheBall() = runTest {
        val s = ball(ks)
        s.type("k")
        run(4_000)
        s.type("ab")
        run(4_000)
        assertEquals(listOf("Kab", "Kabc"), s.titles())
        s.type("c")
        run(CrystalBallState.ReadMs + 1)
        assertEquals("Kabc", title(s.slots[0]))
        assertEquals("Kab", s.slots[0].ghost?.title)
        run(300)
        assertTrue(s.wisps.any { it.slot === s.slots[0] && it.dir < 0 })
        run(1_000)
        assertNull(s.slots[0].ghost)
        assertEquals(0f, s.slots[0].ghostCondense.value)
    }

    @Test
    fun theBallsClockKeepsTimeThroughALongFrame() = runTest {
        val clock = FrameClock(testScheduler)
        val s = ball(clock = clock)
        s.type("haunt")
        run(100)
        val t0 = testScheduler.currentTime
        val n0 = s.now
        clock.gap = 500
        run(500)
        clock.gap = 16
        run(100)
        val real = testScheduler.currentTime - t0
        assertTrue(abs(s.now - n0 - real) < 40f, "the clock ran ${s.now - n0} ms in $real")
    }

    @Test
    fun atRestTheClockSleepsUntilSomethingHappens() = runTest {
        val s = ball()
        s.type("pie")
        run(3_000)
        s.clear()
        run(12_000)
        val f = s.frame
        run(1_000)
        assertEquals(f, s.frame, "the clock still ticks at rest")
        s.type("g")
        run(100)
        assertTrue(s.frame > f)
    }

    // Focused, the mist goes on turning; let go of, empty and still, it eases to a stop.
    @Test
    fun theMistTurnsWhileTheFieldHasFocusAndEasesToAStopWithout() = runTest {
        val s = ball()
        run(500)
        val asleep = s.frame
        run(500)
        assertEquals(asleep, s.frame)
        s.focused = true
        run(20_000)
        val m = s.mist
        run(1_000)
        assertTrue(s.mist - m > .9f, "${s.mist - m}")
        s.focused = false
        var last = Float.MAX_VALUE
        var m0 = s.mist
        repeat(80) {
            run(16)
            val d = s.mist - m0
            assertTrue(d <= last + 1e-5f, "sped up from $last to $d")
            last = d
            m0 = s.mist
        }
        assertEquals(0f, last)
        val f = s.frame
        run(1_000)
        assertEquals(f, s.frame)
    }

    @Test
    fun realTypingPlaysNoKeyTick() = runTest {
        val s = ball()
        val heard = mutableListOf<BallSound>()
        s.onSound = { sound, _ -> heard += sound }
        s.type("haunt")
        assertEquals(emptyList(), heard)
    }

    @Test
    fun theMarkIsTheMatchedWordPrefix() {
        assertEquals(0 until 5, CrystalBallState.markOf("Haunted hayride", "haunt"))
        assertEquals(4 until 9, CrystalBallState.markOf("Hot cider tasting", "cider"))
        assertEquals(16 until 19, CrystalBallState.markOf("Pumpkin patch & hay maze", "hay"))
        assertNull(CrystalBallState.markOf("Pie contest", "zz"))
    }

    // The keyboard coming up or going down takes rows away or gives them back: they fade, and the
    // panel eases to its new height.
    @Test
    fun rowsTheKeyboardTakesAwayOrGivesBackFade() = runTest {
        val s = ball()
        s.type("haunt")
        run(3_000)
        val third = s.slots[2]
        assertEquals(1f, third.room.value)
        val h3 = s.panelH

        fun follow(rising: Boolean): Float {
            var last = third.room.value
            var lastH = s.panelH
            var between = false
            var maxStep = 0f
            repeat(100) {
                run(16)
                val r = third.room.value
                if (rising) assertTrue(r >= last - 1e-4f, "fell from $last to $r")
                else assertTrue(r <= last + 1e-4f, "rose from $last to $r")
                if (r > .05f && r < .95f) between = true
                maxStep = maxOf(maxStep, abs(s.panelH - lastH))
                last = r
                lastH = s.panelH
            }
            assertTrue(between, "the row was cut")
            assertEquals(1f, s.slots[0].room.value)
            assertEquals(1f, s.slots[1].room.value)
            return maxStep
        }

        s.maxRows = 2
        assertTrue(follow(rising = false) < 8f, "the panel jumped")
        assertEquals(0f, third.room.value)
        assertEquals(SlotPhase.Shown, third.phase)
        assertTrue(s.panelH < h3 - CrystalBallState.RowH + 1f, "${s.panelH}")

        s.maxRows = 4
        assertTrue(follow(rising = true) < 8f, "the panel jumped")
        assertEquals(1f, third.room.value)
        assertEquals(h3, s.panelH)
    }

    @Test
    fun thePanelSettlesOnTheRowsShowingWhateverTheRoom() = runTest {
        val s = ball()
        s.type("hou")
        run(4_000)
        assertEquals(listOf("Haunted house on Route 9", "Spooky story hour"), s.titles())
        val fit =
            CrystalBallState.PanelPadTop + 2 * CrystalBallState.RowH + CrystalBallState.FooterH
        assertEquals(fit, s.panelH)
        s.maxRows = 3
        run(4_000)
        assertEquals(fit, s.panelH)
        s.maxRows = 2
        run(4_000)
        assertEquals(fit, s.panelH)
        s.maxRows = 4
        run(4_000)
        assertEquals(fit, s.panelH)
    }

    @Test
    fun maxRowsFollowTheRoomAboveTheKeyboard() {
        assertEquals(2, CrystalBallState.rowsFor(40f))
        assertEquals(3, CrystalBallState.rowsFor(3 * CrystalBallState.RowH + 10f))
        assertEquals(4, CrystalBallState.rowsFor(900f))
    }
}
