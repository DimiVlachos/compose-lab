package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val Finger = 1L
private const val Other = 2L

@OptIn(ExperimentalCoroutinesApi::class)
class GeodeStateTest {
    init {
        registerComposeGraphics()
    }

    private class Fixture(
        private val test: TestScope,
        answer: suspend () -> Boolean = { true },
        private val wait: CompletableDeferred<Unit>? = null,
    ) {
        val events = ArrayList<GeodeEvent>()
        var asked = 0
        var cancelled = 0
        var decodes = 0
        val pixel: ImageBitmap = imageBitmapOf(IntArray(1), 1, 1)
        private var millis = 0L

        val state =
            GeodeState(
                    test.backgroundScope,
                    unlock = {
                        asked++
                        try {
                            answer()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            cancelled++
                            throw e
                        }
                    },
                    loadPhotos = {
                        decodes++
                        wait?.await()
                        GeodePhotos(pixel, pixel)
                    },
                    loadPhoto = {
                        decodes++
                        pixel
                    },
                    emit = { events.add(it) },
                )
                .also { it.layout = ReferenceLayout }

        val sounds
            get() = events.filterIsInstance<GeodeEvent.Sound>().map { it.sound }

        val lines
            get() = events.filterIsInstance<GeodeEvent.Spoken>().map { it.line }

        fun pose() = geodePose(state.open, ReferenceLayout, state.rock)

        // A point along the closed stone's seam, in units from its middle.
        fun seam(x: Float): Offset {
            val pose = pose()
            return pose.center + Offset(cos(pose.tilt), sin(pose.tilt)) * (x * pose.unit)
        }

        fun run(seconds: Float) {
            var left = seconds
            while (left > 0f) {
                state.step(1f / 60f)
                test.runCurrent()
                millis += 16
                left -= 1f / 60f
            }
        }

        fun settle() {
            test.runCurrent()
            var frames = 0
            do {
                run(1f / 60f)
            } while (state.moving && ++frames < 1500)
            assertFalse(state.moving, "still moving after ${frames / 60} s")
        }

        fun down(at: Offset, id: Long = Finger) = state.down(id, at, millis)

        fun move(at: Offset, id: Long = Finger, after: Long = 16) {
            millis += after
            state.move(id, at, millis)
        }

        fun up(at: Offset, id: Long = Finger, after: Long = 0) {
            millis += after
            state.up(id, at, millis)
            test.runCurrent()
        }

        fun trace(from: Float = -.75f, to: Float = .7f) {
            down(seam(from))
            for (i in 1..5) {
                move(seam(from + (to - from) * i / 5f))
                run(.05f)
            }
            up(seam(to))
        }

        fun openUp() {
            state.openByClick()
            settle()
            assertEquals(1f, state.open)
        }

        // Down on the upper half, to where letting go slowly would leave the stone at [level].
        fun pushTo(level: Float) {
            val from = pose().toScreen(Offset(0f, -1.2f))
            val travel = ReferenceLayout.area.height * .4f
            val start = state.open
            down(from)
            // The first move past a finger's wobble decides what the finger is doing.
            val grabbed = state.gesture == GeodeGesture.Grab
            val decide = if (grabbed) Offset.Zero else Offset(0f, 12f)
            if (!grabbed) move(from + decide)
            move(from + decide + Offset(0f, (start - level) * travel), after = 200)
            up(from + decide + Offset(0f, (start - level) * travel), after = 200)
        }
    }

    @Test
    fun aTraceAlongTheSeamOpensTheStone() = runTest {
        val it = Fixture(this)

        it.down(it.seam(-.75f))
        assertEquals(GeodePhase.Tracing, it.state.phase)
        it.move(it.seam(0f))
        it.run(.2f)
        assertTrue(it.state.trace.glow > .5f)
        assertEquals(0, it.asked)
        it.move(it.seam(.7f))
        runCurrent()
        it.up(it.seam(.7f))
        it.settle()

        assertEquals(1, it.asked)
        assertEquals(GeodePhase.Open, it.state.phase)
        assertEquals(1f, it.state.open)
        assertTrue(GeodeSound.Tick in it.sounds)
        assertTrue(GeodeSound.Crack in it.sounds)
        assertTrue(GeodeEvent.Haptic in it.events)
        assertTrue(GeodeLine.Opened in it.lines)
        assertNotNull(it.state.photos)
        assertEquals(1f, it.state.photoShare)
        assertEquals(0f, it.state.trace.glow)
    }

    @Test
    fun aShortTraceDrainsAndSettlesShut() = runTest {
        val it = Fixture(this)

        it.trace(-.7f, .2f)
        it.settle()

        assertEquals(0, it.asked)
        assertEquals(GeodePhase.Closed, it.state.phase)
        assertEquals(0f, it.state.open)
        assertEquals(GeodeTrace(), it.state.trace)
        assertEquals(0f, it.state.rock)
        assertFalse(GeodeSound.Knock in it.sounds)
    }

    @Test
    fun aTapRocksItAndSaysItsLabel() = runTest {
        val it = Fixture(this)

        it.down(it.seam(0f))
        it.up(it.seam(0f))
        it.run(.1f)

        assertTrue(it.state.rock != 0f)
        assertEquals(listOf(GeodeSound.Knock), it.sounds)
        assertEquals(listOf<GeodeLine>(GeodeLine.Pebble), it.lines)
        assertEquals(0, it.asked)
        it.settle()
        assertEquals(0f, it.state.rock)
    }

    @Test
    fun anOpenStoneStaysOpenPastPointSevenTwo() = runTest {
        for ((level, stays) in listOf(.74f to true, .70f to false)) {
            val it = Fixture(this)
            it.openUp()

            it.pushTo(level)
            it.settle()

            assertEquals(stays, it.state.opened, "let go at $level")
            assertEquals(if (stays) 1f else 0f, it.state.open, "let go at $level")
        }
    }

    @Test
    fun aClosingStoneCaughtOpensAgainPastPointTwoEight() = runTest {
        for ((level, opens) in listOf(.30f to true, .26f to false)) {
            val it = Fixture(this)
            it.openUp()
            it.state.close()
            it.run(.2f)
            assertTrue(it.state.open in .1f..(.9f), "${it.state.open}")

            it.pushTo(level)
            it.settle()

            assertEquals(opens, it.state.opened, "let go at $level")
        }
    }

    @Test
    fun aFlickDecidesWhereverTheStoneIs() = runTest {
        val shut = Fixture(this)
        shut.openUp()
        val from = shut.pose().toScreen(Offset(0f, -1.2f))
        shut.down(from)
        shut.move(from + Offset(0f, 12f))
        // A tenth of the travel in 50 ms: two full travels a second.
        val pull = ReferenceLayout.area.height * .4f
        shut.move(from + Offset(0f, 12f + pull * .1f), after = 50)
        shut.up(from + Offset(0f, 12f + pull * .1f))
        assertFalse(shut.state.opened)

        val reopened = Fixture(this)
        reopened.openUp()
        reopened.state.close()
        reopened.run(.5f)
        val level = reopened.state.open
        assertTrue(level < .28f, "$level")
        val at = reopened.pose().toScreen(Offset(0f, -.4f))
        reopened.down(at)
        reopened.move(at - Offset(0f, pull * .1f), after = 50)
        reopened.up(at - Offset(0f, pull * .1f))
        assertTrue(reopened.state.opened)
    }

    @Test
    fun aFingerHoldsTheStoneWhereItCaughtIt() = runTest {
        val it = Fixture(this)
        it.openUp()
        it.state.close()
        it.run(.2f)
        val caught = it.state.open
        val at = it.pose().center

        it.down(at)
        it.run(1f)

        assertEquals(caught, it.state.open, .01f)
        it.up(at, after = 1000)
        it.settle()
        assertEquals(0f, it.state.open)
    }

    @Test
    fun spreadingOpensAndPinchingCloses() = runTest {
        val it = Fixture(this)
        val middle = it.pose().center
        val half = Offset(20f, 0f)
        val wide = Offset(20f + 165f, 0f)

        it.down(middle - half)
        it.down(middle + half, Other)
        it.move(middle - half - Offset(82.5f, 0f), after = 200)
        it.move(middle + half + Offset(82.5f, 0f), Other, after = 200)
        it.run(1f)
        assertEquals(1f, it.state.open, .02f)
        assertEquals(0, it.decodes, "decoded before the unlock")
        it.up(middle - half - Offset(82.5f, 0f), after = 200)
        it.up(middle + wide, Other)
        it.settle()
        assertEquals(1, it.asked)
        assertTrue(it.state.opened)

        val centre = it.pose().center
        it.down(centre - Offset(100f, 0f))
        it.down(centre + Offset(100f, 0f), Other)
        it.move(centre - Offset(10f, 0f), after = 200)
        it.move(centre + Offset(10f, 0f), Other, after = 200)
        it.up(centre - Offset(10f, 0f), after = 200)
        it.up(centre + Offset(10f, 0f), Other)
        it.settle()

        assertFalse(it.state.opened)
        assertEquals(0f, it.state.open)
    }

    @Test
    fun aSecondFingerPutsAPhotoBack() = runTest {
        val it = Fixture(this)
        it.openUp()
        it.state.show(3)
        it.settle()

        val middle = it.pose().center
        it.down(middle)
        it.down(middle + Offset(60f, 0f), Other)

        assertFalse(it.state.lifted)
        assertTrue(it.state.opened)
    }

    @Test
    fun theLightStaysInItsRange() = runTest {
        val it = Fixture(this)
        it.openUp()
        val from = it.pose().center

        it.down(from)
        it.move(from + Offset(12f, 0f))
        it.move(from + Offset(900f, -900f))
        it.settleWhileHeld()
        assertEquals(1.15f, it.state.light.x, .001f)
        assertEquals(1f, it.state.light.y, .001f)
        it.move(from + Offset(-900f, 900f))
        it.settleWhileHeld()
        assertEquals(-1.15f, it.state.light.x, .001f)
        assertEquals(-1f, it.state.light.y, .001f)
        assertEquals(1f, it.state.open)
    }

    private fun Fixture.settleWhileHeld() = run(3f)

    @Test
    fun aTapOnACrystalLiftsItAndATapPutsItBack() = runTest {
        val it = Fixture(this)
        it.openUp()
        val at = it.pose().toScreen(GeodeShape.crystals[8].center)

        it.down(at)
        it.up(at)
        it.settle()

        assertEquals(GeodePhase.Lifted, it.state.phase)
        assertEquals(8, it.state.selected)
        assertEquals(1f, it.state.lift)
        assertNotNull(it.state.full)
        assertTrue(GeodeLine.Photo(8) in it.lines)

        it.down(at)
        it.up(at)
        it.settle()

        assertEquals(GeodePhase.Open, it.state.phase)
        assertEquals(-1, it.state.selected)
        assertNull(it.state.full)
        assertEquals(GeodeLine.PutBack, it.lines.last())
    }

    @Test
    fun reducedMotionMovesInOneStep() = runTest {
        val it = Fixture(this)
        it.state.reducedMotion = true

        it.down(it.seam(0f))
        it.up(it.seam(0f))
        it.state.step(1f / 60f)
        assertEquals(0f, it.state.rock)

        it.state.openByClick()
        runCurrent()
        it.state.step(1f / 60f)
        runCurrent()
        assertEquals(1f, it.state.open)
        it.state.step(1f / 60f)
        assertEquals(1f, it.state.photoShare)
        assertEquals(GeodeLight.Rest, it.state.light)
        it.state.show(2)
        it.state.step(1f / 60f)
        assertEquals(1f, it.state.lift)
        it.state.close()
        it.state.step(1f / 60f)
        assertEquals(0f, it.state.open)
        assertEquals(0f, it.state.lift)
        assertEquals(0f, it.state.rock)
    }

    @Test
    fun itGoesIdleOnceTheLightRests() = runTest {
        val it = Fixture(this)
        assertFalse(it.state.moving)

        it.state.openByClick()
        assertTrue(it.state.moving)
        runCurrent()
        it.run(5f)
        assertTrue(it.state.moving, "the light still wanders")
        it.run(6f)
        assertFalse(it.state.moving)
        assertEquals(GeodeLight.Rest, it.state.light)
    }

    @Test
    fun theLoopRestsWhileTheUnlockIsBeingAsked() = runTest {
        val answer = CompletableDeferred<Boolean>()
        val it = Fixture(this, answer = { answer.await() })

        it.trace()
        it.run(3f)

        assertEquals(GeodePhase.Checking, it.state.phase)
        assertFalse(it.state.moving)
        assertEquals(1f, it.state.trace.glow)

        answer.complete(true)
        runCurrent()
        assertTrue(it.state.moving)
        it.settle()
        assertEquals(GeodePhase.Open, it.state.phase)
    }

    @Test
    fun aRefusedUnlockRocksAndDecodesNothing() = runTest {
        val it = Fixture(this, answer = { false })

        it.trace()
        it.run(.1f)
        assertTrue(it.state.rock != 0f)
        it.settle()

        assertEquals(1, it.asked)
        assertFalse(it.state.opened)
        assertEquals(0f, it.state.open)
        assertEquals(0, it.decodes)
        assertNull(it.state.photos)
        assertTrue(GeodeSound.Knock in it.sounds)
        assertFalse(GeodeSound.Crack in it.sounds)
        assertEquals(listOf<GeodeLine>(GeodeLine.Pebble), it.lines)
    }

    @Test
    fun noPhotoIsDecodedBeforeTheUnlockSaysYes() = runTest {
        val answer = CompletableDeferred<Boolean>()
        val it = Fixture(this, answer = { answer.await() })

        it.trace()
        it.run(1f)
        assertEquals(GeodePhase.Checking, it.state.phase)
        assertEquals(0, it.decodes)
        assertTrue(it.state.trace.glow > .9f, "the ring holds while it waits")
        it.state.show(0)
        assertEquals(0, it.decodes)

        answer.complete(true)
        it.settle()

        assertEquals(1, it.decodes)
        assertEquals(GeodePhase.Open, it.state.phase)
    }

    @Test
    fun aLatePictureIsDroppedAfterClosing() = runTest {
        val wait = CompletableDeferred<Unit>()
        val it = Fixture(this, wait = wait)
        it.state.openByClick()
        it.run(.5f)
        assertNull(it.state.photos)

        it.state.close()
        wait.complete(Unit)
        it.settle()

        assertNull(it.state.photos)
    }

    @Test
    fun aPauseShutsItAtOnceInEveryPhase() = runTest {
        val answer = CompletableDeferred<Boolean>()
        val reached =
            listOf<Pair<GeodePhase, Fixture.() -> Unit>>(
                GeodePhase.Closed to
                    {
                        state.openByClick()
                        run(.02f)
                        state.close()
                        run(.1f)
                    },
                GeodePhase.Tracing to
                    {
                        down(seam(-.7f))
                        move(seam(0f))
                        run(.1f)
                    },
                GeodePhase.Checking to { trace() },
                GeodePhase.Open to { openUp() },
                GeodePhase.Lifted to
                    {
                        openUp()
                        state.show(4)
                        run(.1f)
                    },
            )
        for ((phase, reach) in reached) {
            val it =
                Fixture(
                    this,
                    answer = { if (phase == GeodePhase.Checking) answer.await() else true },
                )
            it.reach()
            assertEquals(phase, it.state.phase)
            val events = it.events.size

            it.state.pause()
            runCurrent()

            assertEquals(GeodePhase.Closed, it.state.phase, "$phase")
            assertEquals(0f, it.state.open, "$phase")
            assertEquals(0f, it.state.lift, "$phase")
            assertEquals(-1, it.state.selected, "$phase")
            assertNull(it.state.photos, "$phase")
            assertNull(it.state.full, "$phase")
            assertEquals(GeodeTrace(), it.state.trace, "$phase")
            assertFalse(it.state.moving, "$phase")
            assertEquals(events, it.events.size, "$phase: a sound or a line")
            assertEquals(if (phase == GeodePhase.Checking) 1 else 0, it.cancelled, "$phase")
        }
    }

    @Test
    fun backShutsItAsFarAsItComesAndCancelReopensIt() = runTest {
        val it = Fixture(this)
        it.openUp()

        it.state.backProgress(.5f)
        it.run(1f)
        assertEquals(.5f, it.state.open, .02f)
        it.state.backCancelled()
        it.state.step(1f / 60f)
        assertTrue(it.state.open < .6f, "reopens without a jump: ${it.state.open}")
        it.settle()
        assertEquals(1f, it.state.open)

        it.state.show(1)
        it.settle()
        it.state.backCompleted()
        assertFalse(it.state.lifted)
        assertTrue(it.state.opened)
        it.settle()
        it.state.backCompleted()
        assertFalse(it.state.opened)
    }
}
