package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Frame = 1f / 60f

private fun room(reduced: Boolean = false): KnittedRoomState =
    KnittedRoomState().apply {
        reducedMotion = reduced
        arrange(knitLayout(411f, 891f))
    }

private fun KnittedRoomState.run(seconds: Float) {
    var left = seconds
    while (left > 1e-4f) {
        step(minOf(left, Frame))
        left -= Frame
    }
}

private fun KnittedRoomState.settle() = run(8f)

private val KnittedRoomState.knitted: KnitStitches
    get() = checkNotNull(stitches)

private fun KnitStitches.assertFinished() {
    assertContentEquals(target, shown)
    assertContentEquals(target, old)
    assertTrue(progress.all { it == 1f })
    assertTrue(!moving)
}

// How much of each yarn a stitch shows, which is all that its colour is made of.
private fun KnitStitches.shows(): FloatArray {
    val yarns = KnitScene.entries.size * Yarn.entries.size
    val out = FloatArray(shown.size * yarns)
    for (i in shown.indices) {
        if (shown[i] == NoStitch) continue
        out[i * yarns + old[i]] += 1f - progress[i]
        out[i * yarns + shown[i]] += progress[i]
    }
    return out
}

class KnitStitchesTest {
    @Test
    fun aChangeTurnedBackHalfWayLeavesTheGridAsItWas() {
        val state = room()
        val before = state.knitted.target.copyOf()

        state.raise()
        assertEquals(69, state.reading.degrees)
        assertTrue(state.knitted.moving)
        state.run(.16f)
        state.lower()
        state.settle()

        assertEquals(68, state.reading.degrees)
        state.knitted.assertFinished()
        assertContentEquals(before, state.knitted.shown)
    }

    @Test
    fun nightSpreadsFromItsButtonAndDayTurnsItRound() {
        val state = room()
        val before = state.knitted.target.copyOf()

        state.choose(KnitScene.Night)
        state.run(.35f)
        val stitches = state.knitted
        val stillToGo =
            stitches.shown.indices.count {
                stitches.shown[it] != stitches.target[it] || stitches.progress[it] < 1f
            }
        assertTrue(stillToGo > 50, "$stillToGo to go")
        val layout = checkNotNull(state.layout)
        val night = layout.scenes[KnitScene.Night.ordinal]
        val near = night.row * layout.columns + night.column - 1
        val far = layout.digits.row * layout.columns + layout.digits.column
        assertEquals(KnitScene.Night.ordinal, stitches.shown[near] / Yarn.entries.size)
        assertEquals(KnitScene.Day.ordinal, stitches.shown[far] / Yarn.entries.size)

        state.choose(KnitScene.Day)
        state.settle()

        state.knitted.assertFinished()
        assertContentEquals(before, state.knitted.shown)
    }

    @Test
    fun noStitchChangesColourAtOnce() {
        val state = room()
        var last = state.knitted.shows()
        fun watch(frames: Int) {
            repeat(frames) {
                state.step(Frame)
                val now = state.knitted.shows()
                for (i in now.indices) {
                    assertTrue(abs(now[i] - last[i]) <= .25f, "a jump of ${abs(now[i] - last[i])}")
                }
                last = now
            }
        }

        state.choose(KnitScene.Night)
        watch(20)
        state.choose(KnitScene.Day)
        watch(6)
        state.choose(KnitScene.Evening)
        watch(9)
        state.choose(KnitScene.Night)
        watch(200)
        state.raise()
        watch(5)
        state.lower()
        watch(4)
        state.raise()
        watch(60)
        state.knitted.assertFinished()
    }

    @Test
    fun aDigitIsKnittedFromItsFootUp() {
        val state = room()
        state.raise()
        state.run(.1f)
        val stitches = state.knitted
        val layout = checkNotNull(state.layout)
        val begun =
            stitches.target.indices
                .filter { stitches.target[it] != stitches.old[it] && stitches.progress[it] < 1f }
                .map { it / layout.columns }
        val waiting =
            stitches.target.indices
                .filter { stitches.target[it] != stitches.shown[it] }
                .map { it / layout.columns }
        assertTrue(begun.isNotEmpty() && waiting.isNotEmpty())
        assertTrue(begun.average() > waiting.average())
    }

    @Test
    fun withReducedMotionEveryStitchChangesInPlaceAtOnce() {
        val state = room(reduced = true)

        state.choose(KnitScene.Night)
        state.run(.1f)
        val stitches = state.knitted
        val layout = checkNotNull(state.layout)
        val card = layout.cards[0]
        val far = (card.row + 4) * layout.columns + card.column + 4
        assertTrue(stitches.progress[far] > 0f && stitches.progress[far] < 1f)
        state.run(.15f)

        state.knitted.assertFinished()
    }
}
