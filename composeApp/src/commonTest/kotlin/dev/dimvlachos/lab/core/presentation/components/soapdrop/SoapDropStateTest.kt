package dev.dimvlachos.lab.core.presentation.components.soapdrop

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SoapDropStateTest {

    private val sizes = listOf(360f to 602f, 411f to 803f, 780f to 270f)

    private val SoapDropState.present
        get() = pieces.filter { it.present }

    private fun FloatingPiece.isHome() =
        !parked && abs(x - homeX) < .5f && abs(y - homeY) < .5f && abs(angle) < .01f

    private fun FloatingPiece.isOffStage(width: Float, height: Float): Boolean {
        val reach = hypot(this.width, this.height) / 2f
        return x < -reach || x > width + reach || y < -reach || y > height + reach
    }

    @Test
    fun `there are nine chips and twenty two words`() {
        val state = testState()

        assertEquals(31, state.present.size)
        assertEquals(9, state.present.count { it.chip })
    }

    @Test
    fun `the hole reaches past the farthest corner in the prototype's time`() {
        val state = testState()

        state.toggle(205f, 350f)
        val hole = state.holes.single()
        val reach = hypot(411f - 205f, 803f - 350f) + 70f
        assertEquals(reach, hole.reach, .01f)
        val time = .30f + reach * .00016f

        state.run(time * .8f, rate = 120)
        assertTrue(hole.radius < hole.reach)
        state.run(time * .2f + .02f, rate = 120)
        assertTrue(hole.radius >= hole.reach)
    }

    @Test
    fun `every piece is off the stage within 1200 ms of a touch anywhere`() {
        for ((width, height) in sizes) {
            val word = testHomes(width, height)[SoapPieces.TitleFirst]!!.center
            for (point in listOf(width / 2f to height * .42f, 2f to 2f, word.x to word.y)) {
                val state = testState(width, height)

                state.toggle(point.first, point.second)
                state.run(1.2f)

                val left =
                    state.present
                        .filterNot { it.parked && it.isOffStage(width, height) }
                        .map { it.index }
                assertTrue(left.isEmpty(), "$width x $height from $point left $left")
                assertTrue(state.still)
            }
        }
    }

    @Test
    fun `every piece is home again within 2500 ms`() {
        for ((width, height) in sizes) {
            val state = testState(width, height)
            state.toggle(width / 2f, height * .42f)
            state.run(2f)

            state.toggle(width * .7f, height * .6f)
            state.run(2.5f)

            val away = state.present.filterNot { it.isHome() }.map { it.index }
            assertTrue(away.isEmpty(), "$width x $height left $away")
            assertTrue(state.holes.isEmpty())
        }
    }

    @Test
    fun `turned round midway the pieces go on from where they are`() {
        val state = testState()
        val last = state.pieces.map { Triple(it.x, it.y, it.parked) }.toMutableList()
        var farthest = 0f
        val follow = {
            state.present.forEach { piece ->
                val (x, y, parked) = last[piece.index]
                if (!parked && !piece.parked)
                    farthest = max(farthest, hypot(piece.x - x, piece.y - y))
                last[piece.index] = Triple(piece.x, piece.y, piece.parked)
            }
        }

        state.toggle(205f, 350f)
        state.run(.2f, each = follow)
        assertTrue(state.flying > 0)
        val before = state.present.filterNot { it.parked }.map { Triple(it.index, it.x, it.y) }
        state.toggle(205f, 350f)
        before.forEach { (index, x, y) ->
            assertEquals(x, state.pieces[index].x)
            assertEquals(y, state.pieces[index].y)
        }
        state.run(3f, each = follow)

        assertTrue(farthest < 40f, "a piece moved $farthest dp in one frame")
        assertTrue(state.present.all { it.isHome() })
    }

    @Test
    fun `a cancelled touch undoes itself at its own point`() {
        val state = testState()

        state.touch(8f, 600f)
        state.run(.1f)
        state.cancel()

        assertFalse(state.hidden)
        assertTrue(state.holes.all { !it.opening && it.x == 8f && it.y == 600f })
        state.run(3f)
        assertTrue(state.present.all { it.isHome() })

        state.toggle(205f, 350f)
        state.run(2f)
        state.touch(8f, 600f)
        state.run(.1f)
        state.cancel()

        assertTrue(state.hidden)
        val hole = state.holes.last()
        assertTrue(hole.opening)
        assertEquals(8f, hole.x)
        assertEquals(600f, hole.y)
    }

    @Test
    fun `a lifted touch can no longer be cancelled`() {
        val state = testState()

        state.touch(205f, 350f)
        state.lift(205f, 350f)
        state.cancel()

        assertTrue(state.hidden)
    }

    @Test
    fun `ten taps in a second keep at most three holes and sound numbers`() {
        val state = testState()
        val random = Random(7)

        repeat(10) {
            state.toggle(random.nextFloat() * 411f, random.nextFloat() * 803f)
            state.run(.1f) { assertTrue(state.holes.size <= 3) }
        }
        state.run(3f)

        assertTrue(state.present.all { it.x.isFinite() && it.y.isFinite() && it.angle.isFinite() })
        assertTrue(state.water!!.heights.all { it.isFinite() })
        assertTrue(state.present.all { it.isHome() })
    }

    @Test
    fun `with motion reduced the film and the pieces fade in place`() {
        val state = testState(reduced = true)
        val sounds = mutableListOf<SoapSound>()
        state.onSound = { sounds += it }

        state.toggle(205f, 350f)
        state.run(.1f)
        assertTrue(state.film > .3f && state.film < .7f)
        state.run(.15f)

        assertEquals(0f, state.film)
        assertEquals(0f, state.pieceAlpha)
        assertTrue(state.holes.isEmpty())
        assertTrue(state.present.all { it.isHome() && it.bobX == 0f && it.bobY == 0f })
        assertFalse(state.water!!.moving)
        assertTrue(state.settled)

        state.press(SoapButton.Like)
        state.run(.1f)
        assertTrue(state.present.all { it.dip == 0f })
        state.release()

        state.toggle(205f, 350f)
        state.run(.25f)
        assertEquals(1f, state.film)
        assertEquals(1f, state.pieceAlpha)
        assertTrue(sounds.isEmpty())
    }

    @Test
    fun `the film comes back when motion is no longer reduced`() {
        val state = testState(reduced = true)
        state.toggle(205f, 350f)
        state.run(.3f)

        state.reducedMotion = false
        assertEquals(1f, state.film)
        state.toggle(205f, 350f)
        state.run(3f)

        assertEquals(1f, state.film)
        assertTrue(state.holes.isEmpty())
    }

    @Test
    fun `the motion is the same at 60 90 and 120 hertz`() {
        val runs =
            listOf(60, 90, 120).map { rate ->
                val state = testState()
                state.toggle(205f, 350f)
                state.run(.2f, rate)
                val leaving = state.present.map { it.x to it.y }
                state.run(.3f, rate)
                state.toggle(300f, 500f)
                state.run(.9f, rate)
                leaving + state.present.map { it.x to it.y }
            }

        runs.drop(1).forEach { other ->
            runs.first().zip(other).forEach { (a, b) ->
                assertTrue(hypot(a.first - b.first, a.second - b.second) < 3f, "$a against $b")
            }
        }
    }

    @Test
    fun `the controls bob for a while and then lie still`() {
        val state = testState()

        state.run(2f)
        assertFalse(state.settled)
        assertTrue(state.present.any { it.bobY != 0f })
        state.run(8f)

        assertTrue(state.settled)
        assertTrue(state.present.all { it.bobX == 0f && it.bobY == 0f })
    }

    @Test
    fun `a pressed button dips with waves round it and comes back up`() {
        val state = testState()

        state.press(SoapButton.Comments)
        assertTrue(state.water!!.moving)
        state.run(.4f)
        assertEquals(1f, state.pieces[SoapPieces.Comments].dip, .02f)
        state.release()
        state.run(.6f)

        assertNull(state.pressed)
        assertEquals(0f, state.pieces[SoapPieces.Comments].dip)
        assertFalse(state.hidden)
        assertTrue(state.holes.isEmpty())
    }

    @Test
    fun `like and save spring in as the count rolls over and both go back`() {
        val state = testState()

        state.toggleLike()
        state.toggleSave()
        state.run(1f)

        assertTrue(state.liked && state.saved)
        assertEquals(1f, state.likeAmount)
        assertEquals(1f, state.saveAmount)
        assertEquals(1f, state.roll)

        state.toggleLike()
        state.toggleSave()
        state.run(1f)

        assertFalse(state.liked || state.saved)
        assertEquals(0f, state.likeAmount)
        assertEquals(0f, state.saveAmount)
        assertEquals(0f, state.roll)
    }

    @Test
    fun `the drop and the wash sound at the touch and the plip once the last hole closes`() {
        val state = testState()
        val sounds = mutableListOf<SoapSound>()
        state.onSound = { sounds += it }

        state.toggle(205f, 350f)
        state.run(1f)
        state.toggle(205f, 350f)
        assertEquals(listOf(SoapSound.Drop, SoapSound.Wash), sounds)
        state.run(3f)

        assertEquals(listOf(SoapSound.Drop, SoapSound.Wash, SoapSound.Plip), sounds)
    }

    @Test
    fun `a new size keeps flying pieces' offset and parks hidden ones outside the new edges`() {
        val state = testState()
        state.toggle(205f, 350f)
        state.run(.2f)
        val flying = state.present.first { !it.parked && !it.isHome() }
        val offset = flying.x - flying.homeX

        state.layout(780f, 270f, testHomes(780f, 270f))

        assertEquals(offset, flying.x - flying.homeX, .01f)
        assertFalse(state.water!!.moving)
        state.run(2f)
        assertTrue(state.present.all { it.parked && it.isOffStage(780f, 270f) })

        state.layout(411f, 803f, testHomes(411f, 803f))

        assertTrue(state.present.all { it.parked && it.isOffStage(411f, 803f) })
        val hole = state.holes.last()
        assertEquals(
            hypot(max(hole.x, 411f - hole.x), max(hole.y, 803f - hole.y)) + 70f,
            hole.reach,
            .01f,
        )
        assertTrue(hole.radius >= hole.reach)
    }
}
