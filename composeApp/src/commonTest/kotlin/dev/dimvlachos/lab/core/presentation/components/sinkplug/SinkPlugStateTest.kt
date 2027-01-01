package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.text.TextRange
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Out = .86f

class SinkPlugStateTest {
    @Test
    fun aTapEmptiesTheValueAtOnceAndTheBasinWithinASecond() {
        for (text in listOf("sea glass", "a longer search for a color")) {
            val rig = SinkPlugRig(text)

            rig.tap()

            assertEquals("", rig.field.text)
            assertTrue(rig.state.pulled && rig.state.canBringBack)
            assertTrue(rig.runUntil { rig.drained })
            assertTrue(rig.seconds < 1f, "empty after ${rig.seconds} s")
            assertTrue(rig.drawn().all { it.alpha == 0f }, "a letter is left")
            assertEquals(text, rig.state.rememberedText)
        }
    }

    @Test
    fun noLetterJumpsOrLeavesTheBasinAllTheWayDownAndBack() {
        // The fields of 360, 411 and 427 dp screens, and the widest one there is.
        for (width in listOf(328f, 379f, 395f, WidestField.toFloat())) {
            val rig = SinkPlugRig(width = width)
            var jump = 0f
            var outside = 0
            var before = rig.drawn()
            val watch = {
                jump = max(jump, rig.farthestFrom(before))
                before = rig.drawn()
                outside += before.count {
                    it.x <= 8f || it.x >= width - 8f || it.y <= 6f || it.y >= 54f
                }
            }

            rig.tap()
            rig.run(1.2f, watch)
            rig.tap()
            rig.run(2f, watch)

            assertTrue(jump > 0f && jump < 16f, "$jump dp in one step at $width")
            assertEquals(0, outside, "letters outside the basin at $width")
            assertTrue(rig.full)
            assertEquals("sea glass", rig.field.text)
        }
    }

    @Test
    fun turningRoundAtAnyMomentHasNoJump() {
        for (turn in 1..19) {
            val rig = SinkPlugRig()
            rig.tap()
            rig.run(turn * .05f)

            var before = rig.drawn()
            rig.tap()
            assertTrue(rig.farthestFrom(before) < 1f, "a jump on the way back at $turn")
            rig.step()
            assertTrue(rig.farthestFrom(before) < 16f, "a jump on the way back at $turn")
            assertEquals("sea glass", rig.field.text)

            rig.run(turn * .02f)
            before = rig.drawn()
            rig.tap()
            assertTrue(rig.farthestFrom(before) < 1f, "a jump on the way down again at $turn")
            rig.step()
            assertTrue(rig.farthestFrom(before) < 16f, "a jump on the way down again at $turn")
            assertTrue(rig.runUntil { rig.drained })
        }
    }

    @Test
    fun typingWhileDrainingLeavesTheNewLetterAtHomeAndTheOldOnesGoOnDown() {
        val rig = SinkPlugRig()
        rig.tap()
        rig.run(.45f)
        val level = rig.state.level
        val old = rig.state.batches.single()
        val q = old.q

        rig.type("b")

        val typed = rig.state.letters.single()
        assertFalse(rig.state.pulled)
        assertFalse(rig.state.canBringBack)
        assertEquals("b", rig.field.text)
        var seatedEarly = false
        var levelRose = false
        var least = level
        rig.run(.3f) {
            if (rig.state.place == PlugPlace.Seated && rig.state.batches.isNotEmpty()) {
                seatedEarly = true
            }
            if (rig.state.level < least - .001f) levelRose = true
            least = kotlin.math.min(least, rig.state.level)
        }
        assertTrue(levelRose, "the water did not turn round: ${rig.state.level} from $level")
        assertTrue(old.q > q, "the old letters stopped")
        val drawn = rig.drawn().single { it.letter === typed }
        assertEquals(rig.geometry.textStart + 5.5f, drawn.x, 1f)
        assertEquals(rig.geometry.drainY, drawn.y, 2f)

        assertTrue(
            rig.runUntil {
                if (rig.state.place == PlugPlace.Seated) {
                    assertTrue(rig.state.batches.isEmpty() && rig.state.level == 0f)
                }
                rig.full
            },
        )
        assertFalse(seatedEarly, "the plug went in with letters still in the drain")
        assertEquals(listOf(typed), rig.drawn().map { it.letter })
    }

    @Test
    fun clearingTwiceInASecondBringsBackTheNewestText() {
        val rig = SinkPlugRig()
        rig.tap()
        rig.run(.3f)
        rig.type("teal")
        rig.run(.3f)

        rig.tap()

        assertEquals("", rig.field.text)
        assertEquals("teal", rig.state.rememberedText)
        assertEquals(2, rig.state.batches.size)
        rig.run(1.2f)
        assertTrue(rig.drained)
        rig.tap()
        assertEquals("teal", rig.field.text)
        assertTrue(rig.runUntil { rig.full })
        assertEquals("teal", rig.drawn().joinToString("") { it.letter.piece.text })
    }

    @Test
    fun clearingWhileLettersComeBackWithOneTypedAmongThemHasNoJump() {
        for (back in listOf(.1f, .3f, .6f)) {
            val rig = SinkPlugRig()
            rig.tap()
            rig.run(1.2f)
            rig.tap()
            rig.run(back)
            rig.type("s")
            rig.run(.05f)
            val before = rig.drawn()

            rig.tap()

            assertTrue(rig.farthestFrom(before) < 1f, "a jump at $back")
            rig.step()
            assertTrue(rig.farthestFrom(before) < 16f, "a jump a step later at $back")
            assertEquals("sea glasss", rig.state.rememberedText)
            rig.run(1.2f)
            assertTrue(rig.drawn().all { it.alpha == 0f }, "a letter is left at $back")
            rig.tap()
            assertTrue(rig.runUntil { rig.full })
            assertEquals("sea glasss", rig.field.text)
            for (drawn in rig.drawn()) {
                assertEquals(
                    rig.geometry.textStart + drawn.letter.home.x,
                    drawn.x,
                    .6f,
                    "'${drawn.letter.piece.text}' is not home",
                )
            }
        }
    }

    @Test
    fun aDeletedLetterFadesWhereItWas() {
        val rig = SinkPlugRig()
        rig.field.text = "sea glas"

        rig.step()

        val gone = rig.state.dying.single()
        assertEquals("s", gone.piece.text)
        rig.run(.4f)
        assertTrue(rig.state.dying.isEmpty())
    }

    @Test
    fun fiveSparseMovesPullThePlugOut() {
        val rig = SinkPlugRig()
        val x = rig.geometry.drainX
        val y = rig.geometry.drainY

        rig.down(x, y)
        for (i in 1..5) {
            rig.move(x - i * 1.2f, y - i * 6f)
        }
        rig.up(x - 6f, y - 30f)

        assertTrue(rig.state.pulled)
        assertEquals("", rig.field.text)
        assertTrue(rig.runUntil { rig.drained })
        assertEquals(PlugPlace.Parked, rig.state.place)
    }

    @Test
    fun outAndBackInOneDragKeepsTheText() {
        val rig = SinkPlugRig()
        val x = rig.geometry.drainX
        val y = rig.geometry.drainY

        rig.down(x, y)
        rig.move(x + 1f, y - 26f)
        rig.run(.1f)
        assertTrue(rig.state.pulled)
        assertEquals("", rig.field.text)
        rig.move(x, y)
        rig.run(.2f)
        rig.up(x, y)

        assertFalse(rig.state.pulled)
        assertEquals("sea glass", rig.field.text)
        assertTrue(rig.runUntil { rig.full })
    }

    @Test
    fun draggingTheParkedPlugHomeBringsTheTextBack() {
        val rig = SinkPlugRig()
        rig.tap()
        rig.run(1.2f)

        rig.down(rig.geometry.parkX, rig.geometry.parkY)
        rig.move(rig.geometry.drainX, rig.geometry.drainY)
        rig.run(.25f)
        rig.up(rig.geometry.drainX, rig.geometry.drainY)

        assertEquals("sea glass", rig.field.text)
        assertTrue(rig.state.place != PlugPlace.Seated)
        assertTrue(rig.state.lift > .5f, "it does not float over the drain")
        assertTrue(rig.runUntil { rig.full })
    }

    @Test
    fun aCancelledDragChangesNoValue() {
        val rig = SinkPlugRig()
        val x = rig.geometry.drainX
        val y = rig.geometry.drainY
        rig.down(x, y)
        rig.move(x - 10f, y - 20f)
        rig.run(.02f)
        val pulled = rig.state.pulled
        val text = rig.field.text

        rig.state.cancel()

        assertEquals(pulled, rig.state.pulled)
        assertEquals(text, rig.field.text)
        assertTrue(rig.runUntil { rig.full || rig.drained })
        assertEquals(text, rig.field.text)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        val rig = SinkPlugRig()

        assertTrue(rig.state.down(rig.geometry.drainX, rig.geometry.drainY, 1))
        assertFalse(rig.state.down(rig.geometry.parkX, rig.geometry.parkY, 2))
        rig.state.up(rig.geometry.parkX, rig.geometry.parkY, 2)

        assertEquals("sea glass", rig.field.text)
    }

    @Test
    fun onTheWayBackThePlugWaitsBesideTheDrainAndDropsInLast() {
        val rig = SinkPlugRig()
        rig.tap()
        rig.run(1.2f)

        rig.tap()

        var waited = 0f
        while (rig.state.place != PlugPlace.Seated && waited < 4f) {
            val plug = rig.state.plug
            assertEquals(PlugPlace.Hovering, rig.state.place)
            assertTrue(hypot(plug.x - rig.geometry.parkX, plug.y - rig.geometry.parkY) < 1f)
            rig.step()
            waited += Step
        }
        assertEquals(0f, rig.state.level)
        assertTrue(
            rig.drawn().all { abs(it.x - rig.geometry.textStart - it.letter.home.x) < .6f },
            "a letter was still on its way",
        )
        assertTrue(rig.runUntil { rig.full && rig.state.plug.x == rig.geometry.drainX })
        assertEquals(
            listOf(SinkPlugSound.Pop, SinkPlugSound.Gurgle, SinkPlugSound.Seat),
            rig.sounds,
        )
    }

    @Test
    fun anEmptyBasinEmptiesWithNothingToBringBackAndRefills() {
        val rig = SinkPlugRig("")

        rig.tap()

        assertTrue(rig.state.pulled)
        assertFalse(rig.state.canBringBack)
        assertNull(rig.state.rememberedText)
        assertTrue(rig.runUntil { rig.drained })
        rig.tap()
        assertFalse(rig.state.pulled)
        assertTrue(rig.runUntil { rig.full })
    }

    @Test
    fun itSettlesAndSleeps() {
        val rig = SinkPlugRig()
        assertFalse(rig.state.settled)
        assertTrue(rig.runUntil(14f) { rig.state.settled })
        assertTrue(rig.seconds > 6f, "the light stopped after ${rig.seconds} s")

        rig.tap()
        assertFalse(rig.state.settled)
        assertTrue(rig.runUntil(8f) { rig.state.settled })
        rig.tap()
        assertTrue(rig.runUntil(25f) { rig.state.settled })
        val picture = rig.state.picture
        rig.state.wake()
        assertTrue(rig.state.picture > picture && !rig.state.settled)
    }

    @Test
    fun reducedMotionChangesEverythingInOneStep() {
        val rig = SinkPlugRig(reducedMotion = true)

        rig.tap()

        assertEquals(1f, rig.state.level)
        assertTrue(rig.drawn().all { it.alpha == 0f })
        assertEquals(rig.geometry.parkX, rig.state.plug.x)
        assertEquals(0f, rig.state.whirl)
        rig.step()
        assertTrue(rig.state.settled)

        rig.tap()

        assertEquals(0f, rig.state.level)
        assertEquals("sea glass", rig.field.text)
        assertEquals(rig.geometry.drainX, rig.state.plug.x)
        assertEquals(PlugPlace.Seated, rig.state.place)
        rig.step()
        assertTrue(rig.state.settled)
    }

    @Test
    fun theSelectionComesBackWithTheText() {
        val rig = SinkPlugRig()
        rig.field.selection = TextRange(1, 3)

        rig.tap()
        rig.run(1.2f)
        rig.tap()

        assertEquals(TextRange(1, 3), rig.field.selection)
    }

    @Test
    fun aPartlyOpenDrainRunsSlower() {
        val rig = SinkPlugRig()
        val x = rig.geometry.drainX
        val y = rig.geometry.drainY
        rig.down(x, y)
        rig.move(x, y - 8f)

        rig.run(Out)

        assertTrue(rig.state.pulled)
        assertTrue(rig.state.level < .7f, "${rig.state.level} through a barely open drain")
    }
}
