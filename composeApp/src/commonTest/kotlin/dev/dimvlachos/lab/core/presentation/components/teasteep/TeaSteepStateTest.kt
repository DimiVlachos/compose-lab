package dev.dimvlachos.lab.core.presentation.components.teasteep

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Finger = 7L
private const val Other = 9L

// 390 dp of pull for 43 steps, after the 10 that do nothing.
private const val PerStep = 390f / 43f

private class Rig(width: Float = 411f, height: Float = 800f, private val hertz: Int = 120) {
    val sounds = mutableListOf<TeaSound>()
    val state =
        TeaSteepState().apply {
            size(width, height)
            onSound = { sounds += it }
        }
    val input = TeaInput()
    private var x = 0f
    private var y = 0f

    val place: TeaPlace
        get() = checkNotNull(state.place)

    val bagX: Float
        get() = place.anchor + state.sway

    val bagY: Float
        get() = place.rest + state.depth + 44f

    fun frame() {
        state.step(1f / hertz)
        state.take(input)
    }

    fun run(seconds: Float, watch: () -> Unit = {}) {
        repeat((seconds * hertz).roundToInt()) {
            frame()
            watch()
        }
    }

    fun runUntil(reached: () -> Boolean): Boolean {
        var left = 30 * hertz
        while (!reached() && left-- > 0) frame()
        return reached()
    }

    fun secondsToRest(): Float {
        var frames = 0
        while (!state.settled && frames < 30 * hertz) {
            frame()
            frames++
        }
        return frames.toFloat() / hertz
    }

    fun grab(pointer: Long = Finger): Boolean {
        x = bagX
        y = bagY
        return state.down(x, y, pointer)
    }

    fun drag(distance: Float, across: Float = 0f) = state.move(x + across, y + distance, Finger)

    fun draw(distance: Float, seconds: Float, across: Float = 0f) {
        val frames = (seconds * hertz).roundToInt()
        for (i in 1..frames) {
            drag(distance * i / frames, across * i / frames)
            frame()
        }
    }

    fun release(cancelled: Boolean = false) = state.release(Finger, cancelled)

    fun pull(distance: Float, across: Float = 0f) {
        assertTrue(grab(), "the bag was not grabbed")
        draw(distance, .5f, across)
        release()
    }

    fun tap() {
        assertTrue(grab(), "the bag was not grabbed")
        release()
    }

    fun pressLemon(pointer: Long = Finger): Boolean =
        state.down(place.lemonX, TeaRim + 25f, pointer)

    fun tapLemon() {
        assertTrue(pressLemon(), "the lemon was not pressed")
        release()
    }

    fun warm(steps: Int) {
        state.changeWarmth(steps)
        secondsToRest()
    }
}

class TeaSteepStateTest {
    @Test
    fun theStageGivesThePlaceOfTheBagAndTheLemon() {
        val tall = Rig().place
        val wide = Rig(640f, 270f).place

        assertFalse(tall.wide)
        assertEquals(337f, tall.anchor)
        assertEquals(245f, tall.lemonX)
        assertEquals(76f, tall.rest)
        assertEquals(390f, tall.range)
        assertTrue(wide.wide)
        assertEquals(98f, wide.range)
    }

    @Test
    fun itOpensStillAndAtOff() {
        val rig = Rig()

        assertEquals(0, rig.state.warmth)
        assertTrue(rig.state.settled)
        assertFalse(rig.state.awake)
        assertFalse(rig.state.lemonOffered)
        assertNull(rig.state.announced)
        assertFalse(rig.state.take(rig.input))
    }

    @Test
    fun pullDistancesGiveTheSteps() {
        val rig = Rig()
        assertTrue(rig.grab())

        for (distance in listOf(7f, 10f, 10f + PerStep * .49f)) {
            rig.drag(distance)
            assertEquals(0, rig.state.warmth, "at $distance")
        }
        for (step in 1..43) {
            rig.drag(10f + PerStep * step)
            assertEquals(step, rig.state.warmth)
        }
        rig.drag(900f)
        assertEquals(43, rig.state.warmth)
    }

    @Test
    fun theBagFollowsTheFingerAndDragsPastTheEnds() {
        val rig = Rig()
        assertTrue(rig.grab())

        rig.drag(200f)
        rig.run(.5f)
        assertEquals(200f, rig.state.depth, .01f)
        assertEquals((190f / PerStep).roundToInt(), rig.state.tagWarmth)

        rig.drag(500f)
        rig.run(.5f)
        assertEquals(400f + sqrt(100f) * 2.2f, rig.state.depth, .01f)

        rig.drag(-100f)
        rig.run(.5f)
        assertEquals(-11f, rig.state.depth, .01f)
        assertEquals(0, rig.state.warmth)
    }

    @Test
    fun aSecondPullOnlyAdds() {
        val rig = Rig()
        rig.pull(10f + PerStep * 12)
        rig.secondsToRest()

        rig.pull(10f + PerStep * 9)

        assertEquals(21, rig.state.warmth)
    }

    @Test
    fun movingBackBeforeLettingGoLowersIt() {
        val rig = Rig()
        rig.warm(5)
        assertTrue(rig.grab())
        rig.draw(10f + PerStep * 30, .5f)
        assertEquals(35, rig.state.warmth)

        rig.drag(10f + PerStep * 20)
        assertEquals(25, rig.state.warmth)
        rig.drag(-40f)
        assertEquals(5, rig.state.warmth)
        rig.drag(10f + PerStep * 10)
        rig.release()

        assertEquals(15, rig.state.warmth)
        assertEquals(15, rig.state.announced)
    }

    @Test
    fun aTapWarmsByFiveHundredKelvinAndStopsAtTheEnd() {
        val rig = Rig()

        rig.tap()
        assertEquals(5, rig.state.warmth)
        assertEquals(6000, teaKelvin(rig.state.warmth))
        assertEquals(5, rig.state.announced)
        assertEquals(listOf(TeaSound.Dip), rig.sounds)
        var deepest = 0f
        rig.run(1.05f) { deepest = max(deepest, rig.state.depth) }
        assertEquals(74f, deepest, 1f)

        repeat(8) {
            rig.secondsToRest()
            rig.tap()
        }
        assertEquals(43, rig.state.warmth)
        assertEquals(2200, teaKelvin(rig.state.warmth))

        rig.secondsToRest()
        rig.tap()
        deepest = 0f
        rig.run(1f) { deepest = max(deepest, rig.state.depth) }

        assertEquals(43, rig.state.warmth)
        assertFalse(rig.state.awake)
        assertTrue(deepest > 60f, "the bag dipped $deepest")
    }

    @Test
    fun theBagDripsOnceAfterItIsLetGo() {
        val rig = Rig()
        rig.pull(200f)

        rig.run(.55f)
        assertTrue(rig.state.drops.isEmpty())
        rig.run(.1f)

        assertTrue(rig.state.drops.single().amber)
        assertTrue(rig.runUntil { rig.state.drops.isEmpty() })
        assertEquals(TeaSound.Drip, rig.sounds.last())
    }

    @Test
    fun aCancelledPullKeepsTheValueAndACancelledTapDoesNotDip() {
        val rig = Rig()
        assertTrue(rig.grab())
        rig.draw(10f + PerStep * 20, .5f)

        rig.state.cancel()

        assertEquals(20, rig.state.warmth)
        assertEquals(20, rig.state.announced)
        rig.secondsToRest()
        assertEquals(0f, rig.state.depth)

        rig.sounds.clear()
        assertTrue(rig.grab())
        rig.release(cancelled = true)
        rig.run(1f)

        assertEquals(20, rig.state.warmth)
        assertEquals(0f, rig.state.depth)
        assertEquals(emptyList(), rig.sounds)
    }

    @Test
    fun aBagCaughtOnItsWayUpIsPulledFromWhereItIs() {
        val rig = Rig()
        rig.pull(10f + PerStep * 25)
        assertTrue(rig.runUntil { rig.state.depth < 120f })
        val caught = rig.state.depth

        assertTrue(rig.grab())
        rig.frame()
        assertEquals(caught, rig.state.depth, 12f)
        rig.draw(10f + PerStep * 6, .5f)
        rig.run(.2f)

        assertEquals(31, rig.state.warmth)
        assertEquals(caught + 10f + PerStep * 6, rig.state.depth, .05f)
    }

    @Test
    fun aSecondFingerAndASqueezeDuringAPullAreIgnored() {
        val rig = Rig()
        rig.warm(10)
        assertTrue(rig.grab())
        rig.draw(100f, .3f)
        val warmth = rig.state.warmth

        assertFalse(rig.pressLemon(Other))
        assertFalse(rig.grab(Other))
        rig.state.move(0f, 0f, Other)
        rig.state.release(Other)

        assertEquals(warmth, rig.state.warmth)
        assertTrue(rig.state.held)
    }

    private fun assertAHeldBagIgnores(call: TeaSteepState.() -> Unit) {
        val untouched = Rig()
        val called = Rig()
        for (rig in listOf(untouched, called)) {
            assertTrue(rig.grab())
            rig.draw(10f + PerStep * 20, .5f)
            rig.sounds.clear()
        }

        called.state.call()

        assertEquals(20, called.state.warmth)
        assertNull(called.state.announced)
        assertEquals(emptyList(), called.sounds)
        assertTrue(called.state.drops.isEmpty())
        for (rig in listOf(untouched, called)) {
            rig.run(1.5f)
            rig.drag(10f + PerStep * 21)
        }
        assertEquals(21, called.state.warmth)
        for (rig in listOf(untouched, called)) rig.release()
        repeat(240) {
            untouched.frame()
            called.frame()
            assertEquals(untouched.state.depth, called.state.depth, "at frame $it")
        }
        called.secondsToRest()
        assertEquals(0f, called.state.depth)
        assertEquals(21, called.state.warmth)
    }

    @Test fun aHeldBagIgnoresADip() = assertAHeldBagIgnores { dunk() }

    @Test fun aHeldBagIgnoresASqueeze() = assertAHeldBagIgnores { squeezeLemon() }

    @Test fun aHeldBagIgnoresAKeysStep() = assertAHeldBagIgnores { changeWarmth(-1) }

    private fun assertAHeldLemonIgnores(call: TeaSteepState.() -> Unit) {
        val rig = Rig()
        rig.warm(30)
        assertTrue(rig.pressLemon())
        rig.sounds.clear()

        rig.state.call()

        assertEquals(30, rig.state.warmth)
        assertEquals(30, rig.state.announced)
        assertEquals(emptyList(), rig.sounds)
        assertTrue(rig.state.drops.isEmpty())
        assertEquals(0f, rig.state.depth)
    }

    @Test fun aHeldLemonIgnoresADip() = assertAHeldLemonIgnores { dunk() }

    @Test fun aHeldLemonIgnoresASqueeze() = assertAHeldLemonIgnores { squeezeLemon() }

    @Test fun aHeldLemonIgnoresAKeysStep() = assertAHeldLemonIgnores { changeWarmth(-1) }

    @Test
    fun thereIsNoLemonAtOff() {
        val rig = Rig()

        assertFalse(rig.pressLemon())
        assertEquals(0f, rig.state.lemonArrival)

        rig.tap()
        assertTrue(rig.runUntil { rig.state.lemonOffered })
    }

    @Test
    fun aTapOnTheLemonClearsWhereTheFirstDropLands() {
        val rig = Rig()
        rig.warm(30)
        rig.sounds.clear()

        rig.tapLemon()

        assertEquals(30, rig.state.warmth)
        assertEquals(3, rig.state.drops.size)
        assertTrue(rig.state.drops.none { it.amber })
        assertTrue(rig.runUntil { rig.state.drops.size == 2 })
        assertEquals(0, rig.state.warmth)
        assertEquals(0, rig.state.announced)
        assertEquals(listOf(TeaSound.Squeeze, TeaSound.Drop), rig.sounds)
        rig.secondsToRest()
        assertEquals(0f, rig.state.lemonArrival)
        assertFalse(rig.state.lemonOffered)
    }

    @Test
    fun aHeldLemonLightensOnlyOnceADropLandsAndStopsOnRelease() {
        val rig = Rig()
        rig.warm(30)

        assertTrue(rig.pressLemon())
        rig.run(.75f)
        assertEquals(30, rig.state.warmth)
        assertEquals(1f, rig.state.pinch, .05f)
        rig.run(1.1f)
        val reached = rig.state.warmth
        assertTrue(reached in 17..21, "at $reached after 1.85 s")
        rig.release()

        assertEquals(reached, rig.state.announced)
        rig.secondsToRest()
        assertEquals(reached, rig.state.warmth)
        assertEquals(0f, rig.state.pinch)
    }

    @Test
    fun theNewerOfALemonAndAPullWins() {
        val pulledAgain = Rig()
        pulledAgain.warm(10)
        pulledAgain.tapLemon()
        pulledAgain.run(.2f)
        pulledAgain.pull(10f + PerStep * 5)
        pulledAgain.secondsToRest()

        assertEquals(15, pulledAgain.state.warmth)

        val squeezed = Rig()
        squeezed.pull(10f + PerStep * 20)
        squeezed.run(.4f)
        squeezed.sounds.clear()
        squeezed.tapLemon()
        squeezed.secondsToRest()

        assertEquals(0, squeezed.state.warmth)
        assertFalse(TeaSound.Drip in squeezed.sounds, "the bag's drop outlived the squeeze")
    }

    @Test
    fun theKeysChangeItStepByStep() {
        val rig = Rig()

        rig.state.changeWarmth(1)
        rig.frame()

        assertEquals(1, rig.state.warmth)
        assertEquals(1, rig.state.announced)
        assertEquals(0f, rig.input.emit)
        assertTrue(rig.input.quiet > 0f, "a key's step spreads evenly")

        rig.state.changeWarmth(99)
        assertEquals(43, rig.state.warmth)
        rig.state.changeWarmth(-99)
        assertEquals(0, rig.state.warmth)
        assertEquals(0, rig.state.announced)
    }

    @Test
    fun theHintFollowsTheGesture() {
        val rig = Rig()
        assertEquals(TeaHint.Pull, rig.state.hint)
        assertEquals(1f, rig.state.hintRoll)

        assertTrue(rig.grab())
        rig.drag(100f)
        rig.frame()

        assertEquals(TeaHint.LetGo, rig.state.hint)
        assertEquals(TeaHint.Pull, rig.state.hintBefore)
        assertTrue(rig.state.hintRoll < 1f)
        rig.run(.5f)
        rig.release()
        rig.frame()

        assertEquals(TeaHint.Clear, rig.state.hint)
    }

    @Test
    fun theLiquidStartsFromWhatIsOnTheScreen() {
        val rig = Rig()

        rig.tap()
        assertEquals(0f, rig.state.evenStrength)
        rig.state.step(.1f)
        assertTrue(rig.state.take(rig.input))

        assertTrue(rig.input.wipe)
        assertEquals(0f, rig.input.strength)
        assertEquals(1f / 24f, rig.input.dt, 1e-6f)
        assertEquals(TeaMode.Steep, rig.input.mode)
        assertEquals(rig.bagX, rig.input.bagX, .01f)
        assertEquals(rig.bagY, rig.input.bagY, .01f)
        assertFalse(rig.state.take(rig.input), "the same time was taken twice")

        rig.frame()

        assertFalse(rig.input.wipe)
        assertEquals(5f / 43f, rig.input.strength, 1e-6f)
        assertEquals(1f / 120f, rig.input.dt, 1e-6f)
        var emitted = 0f
        var stirred = 0f
        rig.run(.6f) {
            emitted = max(emitted, rig.input.emit)
            stirred = max(stirred, rig.input.stir)
        }
        assertTrue(emitted > .3f, "emit $emitted")
        assertEquals(1f, stirred)
    }

    @Test
    fun aLandingDropHitsTheTeaAndRingsIt() {
        val rig = Rig()
        rig.warm(30)
        rig.tapLemon()
        assertTrue(rig.runUntil { rig.state.drops.size == 2 })

        assertTrue(rig.state.awake)
        assertEquals(1, rig.input.hitCount)
        assertTrue(rig.input.hitLemon[0])
        assertEquals(.40f * 411f, rig.input.hitX[0], .01f)
        assertEquals(.46f * 800f, rig.input.hitY[0], .01f)
        assertEquals(1, rig.input.ringCount)
        assertEquals(190f, rig.input.ringReach[0])
        assertEquals(TeaMode.Lemon, rig.input.mode)
        assertTrue(rig.input.wipe)
        assertEquals(30f / 43f, rig.input.strength, 1e-6f)
        rig.frame()
        assertEquals(0f, rig.input.strength)
        rig.run(.7f)
        assertTrue(rig.input.hitCount < 3)
        assertEquals(3, rig.input.ringCount)
    }

    @Test
    fun aTapAsksForNoMoreFramesWithinNineSeconds() {
        for (warmth in listOf(0, 20)) {
            val rig = Rig()
            if (warmth > 0) rig.warm(warmth)

            rig.tap()
            val seconds = rig.secondsToRest()

            assertTrue(seconds in 6.5f..9f, "still moving after $seconds s")
            assertFalse(rig.state.awake)
            assertEquals(warmth + 5, rig.state.warmth)
        }
    }

    @Test
    fun aPullAndTheLemonAskForNoMoreFramesWithinEightAndAHalfSeconds() {
        for ((width, height) in listOf(411f to 800f, 640f to 270f)) {
            val pulled = Rig(width, height)
            pulled.pull(90f, across = -120f)
            var seconds = pulled.secondsToRest()
            assertTrue(seconds <= 8.5f, "after a pull at $height: $seconds s")

            val tapped = Rig(width, height)
            tapped.warm(43)
            tapped.tapLemon()
            seconds = tapped.secondsToRest()
            assertTrue(seconds <= 8.5f, "after a lemon tap at $height: $seconds s")

            for (held in listOf(1f, 5f)) {
                val squeezed = Rig(width, height)
                squeezed.warm(43)
                assertTrue(squeezed.pressLemon())
                squeezed.run(held)
                squeezed.release()
                seconds = squeezed.secondsToRest()
                assertTrue(seconds <= 8.5f, "after a $held s hold at $height: $seconds s")
            }
        }
    }

    @Test
    fun withReducedMotionTheValueAndTheTextsAreTheSame() {
        val rig = Rig()
        rig.state.reducedMotion = true

        rig.tap()
        rig.run(1f) {
            assertEquals(0f, rig.state.depth)
            assertTrue(rig.state.drops.isEmpty())
        }
        assertEquals(5, rig.state.warmth)
        assertEquals(TeaHint.Clear, rig.state.hint)
        assertEquals(1f, rig.state.hintRoll)
        assertEquals(0f, rig.input.emit)
        assertEquals(0f, rig.input.stir)
        assertEquals(1f, rig.input.quiet)

        rig.pull(10f + PerStep * 20, across = 80f)
        rig.run(1f) {
            assertEquals(0f, rig.state.sway)
            assertTrue(rig.state.drops.isEmpty())
        }
        assertEquals(25, rig.state.warmth)

        assertTrue(rig.pressLemon())
        rig.run(1.2f) { assertTrue(rig.state.drops.isEmpty()) }
        rig.release()
        assertTrue(rig.state.warmth in 12..16, "at ${rig.state.warmth}")

        rig.tapLemon()
        assertEquals(0, rig.state.warmth)
        assertEquals(0, rig.state.announced)
        assertTrue(rig.secondsToRest() <= 8.5f)
        assertEquals(0, rig.input.hitCount)
        assertEquals(0, rig.input.ringCount)
    }

    @Test
    fun theSameGesturesGiveTheSameValueAtAnyFrameRate() {
        val results =
            listOf(60, 90, 120).map { hertz ->
                val rig = Rig(hertz = hertz)
                val seen = mutableListOf<Int>()
                rig.pull(10f + PerStep * 30, across = 40f)
                rig.run(1f)
                seen += rig.state.warmth
                rig.tap()
                rig.run(3f)
                seen += rig.state.warmth
                assertTrue(rig.pressLemon())
                rig.run(1.9f)
                rig.release()
                rig.run(2f)
                seen += rig.state.warmth
                seen to rig.state.sway
            }

        assertEquals(1, results.map { it.first }.distinct().size, "${results.map { it.first }}")
        assertTrue(results.all { abs(it.second - results[0].second) < 1f }, "$results")
    }

    @Test
    fun onAShortStageTheBagStaysAboveTheBottomEdge() {
        val rig = Rig(640f, 270f)
        assertTrue(rig.grab())

        rig.drag(10f + 98f)
        rig.run(.5f)
        assertEquals(43, rig.state.warmth)
        assertEquals(270f - 10f, rig.place.rest + rig.state.depth + 76f, .05f)

        rig.drag(600f)
        rig.run(.5f)
        assertEquals(270f, rig.place.rest + rig.state.depth + 76f, .05f)
    }

    @Test
    fun aNewSizeLetsGoAndStartsTheLiquidAgain() {
        val rig = Rig()
        assertTrue(rig.grab())
        rig.draw(10f + PerStep * 20, .5f)

        rig.state.size(800f, 360f)

        assertFalse(rig.state.held)
        assertEquals(20, rig.state.warmth)
        assertEquals(20f / 43f, rig.state.evenStrength, 1e-6f)
        rig.frame()
        assertTrue(rig.input.wipe)
        assertEquals(20f / 43f, rig.input.strength, 1e-6f)
    }

    @Test
    fun aResetStartsFromOff() {
        val rig = Rig()
        rig.warm(30)
        rig.tapLemon()
        rig.run(.2f)

        rig.state.reset()

        assertEquals(0, rig.state.warmth)
        assertEquals(0, rig.state.tagWarmth)
        assertTrue(rig.state.drops.isEmpty())
        assertFalse(rig.state.awake)
        assertNull(rig.state.announced)
        assertEquals(0f, rig.state.evenStrength)
        assertTrue(rig.state.settled)
    }
}
