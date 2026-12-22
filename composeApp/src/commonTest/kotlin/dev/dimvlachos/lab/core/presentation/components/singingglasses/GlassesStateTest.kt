package dev.dimvlachos.lab.core.presentation.components.singingglasses

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Finger = 7L

internal fun glasses(
    width: Float = 427f,
    height: Float = 759f,
    envelopes: (Double, FloatArray) -> Unit = { _, out -> out.fill(0f) },
): GlassesState = GlassesState(envelopes).apply { layout(width, height) }

private fun GlassesState.run(seconds: Float, each: () -> Unit = {}) {
    repeat((seconds * 60).roundToInt()) {
        step(1f / 60f)
        each()
    }
}

private fun GlassesState.until(limit: Float = 6f, condition: () -> Boolean) {
    var left = (limit * 120).roundToInt()
    while (!condition()) {
        assertTrue(left-- > 0, "never happened")
        step(1f / 120f)
    }
}

private fun GlassesState.levels(): List<Float> = glasses.map { it.level }

private fun db(preset: GlassPreset): List<Float> = assertNotNull(preset.db).map { it.toFloat() }

private val GlassesState.lay: GlassesLayout
    get() = assertNotNull(layout)

private fun GlassesState.rimAt(band: Int, below: Float = 0f) =
    down(lay.centre(band), lay.rimY + below, Finger)

private fun GlassesState.catch(band: Int): Glass {
    assertTrue(down(lay.centre(band), lay.rimY + lay.bowlHeight * .6f, Finger))
    return glasses[band]
}

// From Flat, stopped where the Bass pour is [p] of the way through.
private fun pouringBass(p: Float): GlassesState {
    val s = glasses()
    s.choose(GlassPreset.Flat)
    s.until { s.still }
    s.choose(GlassPreset.Bass)
    s.until { assertNotNull(s.pour).p >= p }
    return s
}

private fun GlassesState.partnersOf(glass: Glass): List<Glass> =
    assertNotNull(pour).flows.mapNotNull {
        when (glass) {
            it.from -> it.to
            it.to -> it.from
            else -> null
        }
    }

private fun GlassesState.edgeStreamsOf(partners: List<Glass>): List<WaterStream> =
    streams.filter { s ->
        !s.closing && (s.from == null || s.to == null) && (s.from in partners || s.to in partners)
    }

class GlassesStateTest {
    @Test
    fun opensPlayingAndSettledOnWarm() {
        val s = glasses()
        assertTrue(s.playing)
        assertTrue(s.awake)
        assertEquals(GlassPreset.Warm, s.preset)
        assertEquals(db(GlassPreset.Warm), s.levels())
        assertNull(s.custom)
        assertTrue(s.still)
    }

    @Test
    fun customIsNotThereUntilSet() {
        val s = glasses()
        s.choose(GlassPreset.Custom)
        assertEquals(GlassPreset.Warm, s.preset)
        assertNull(s.pour)
        s.setBand(1, 7f)
        s.choose(GlassPreset.Flat)
        s.until { s.still }
        s.choose(GlassPreset.Custom)
        s.until { s.still }
        assertEquals(listOf(4f, 7f, -1f, -4f, -2f), s.levels())
    }

    @Test
    fun aDragFollowsSparseSamplesAndSettlesOnAWholeDb() {
        val s = glasses()
        s.run(.5f)
        val g = s.glasses[2]
        val x = s.lay.centre(2)
        val y0 = s.lay.rimY + s.lay.levelY(g.level) + 8f
        val start = g.level
        var last = g.level
        var worst = 0f
        val watch = {
            worst = max(worst, abs(g.level - last))
            last = g.level
        }
        assertTrue(s.down(x, y0, Finger))
        assertTrue(g.held)
        assertTrue(abs(g.target - start) < .3f)
        for (k in 1..5) {
            s.move(x + 2f, y0 - k * 12f, Finger)
            s.run(.033f, watch)
        }
        s.run(.35f, watch)
        val want = start + 60f / (s.lay.bowlHeight * .72f) * 24f
        assertEquals(want, g.level, 1.2f)
        assertEquals(GlassPreset.Custom, s.preset)
        for (k in 4 downTo 1) {
            s.move(x, y0 - k * 12f, Finger)
            s.run(.033f, watch)
        }
        s.run(.35f, watch)
        assertTrue(g.level < want - 3f)
        s.release(Finger)
        s.run(3f, watch)
        assertTrue(s.still)
        assertEquals(g.level, g.level.roundToInt().toFloat())
        assertEquals(g.level.roundToInt(), assertNotNull(s.custom)[2])
        assertTrue(worst <= 1.4f, "stepped $worst dB")
    }

    @Test
    fun aTapFillsToItsHeight() {
        val s = glasses()
        val y = s.lay.rimY + s.lay.levelY(8f)
        assertTrue(s.down(s.lay.centre(1), y, Finger))
        s.release(Finger)
        s.until { s.still }
        assertEquals(8f, s.glasses[1].level)
        assertEquals(GlassPreset.Custom, s.preset)
    }

    @Test
    fun aTapOnTheTopMarkFillsAShortBowlToIt() {
        val s = glasses(800f, 270f)
        assertTrue(s.down(s.lay.centre(1), s.lay.rimY + s.lay.levelY(12f), Finger))
        s.release(Finger)
        s.until { s.still }
        assertEquals(12f, s.glasses[1].level)
    }

    @Test
    fun landingOnThePresetsOwnValueKeepsThePreset() {
        val s = glasses()
        assertTrue(s.down(s.lay.centre(1), s.lay.rimY + s.lay.levelY(3f), Finger))
        s.release(Finger)
        assertEquals(GlassPreset.Warm, s.preset)
        s.setBand(3, -4f)
        assertEquals(GlassPreset.Warm, s.preset)
        assertNull(s.custom)
        s.setBand(3, -3f)
        assertEquals(GlassPreset.Custom, s.preset)
        s.setBand(3, -3f)
        assertEquals(GlassPreset.Custom, s.preset)
    }

    @Test
    fun aCancelledTouchIsNeverATap() {
        val s = glasses()
        assertTrue(s.down(s.lay.centre(1), s.lay.rimY + s.lay.levelY(8f), Finger))
        s.release(Finger, cancel = true)
        s.until { s.still }
        assertEquals(3f, s.glasses[1].level)
        assertEquals(GlassPreset.Warm, s.preset)
    }

    @Test
    fun aDragJustPastZeroSnapsToIt() {
        val s = glasses()
        val g = s.glasses[2]
        val x = s.lay.centre(2)
        val y0 = s.lay.rimY + s.lay.levelY(g.level) + 8f
        val perDb = s.lay.bowlHeight * .72f / 24f
        s.down(x, y0, Finger)
        s.move(x, y0 - 1.6f * perDb, Finger)
        s.release(Finger)
        s.until { s.still }
        assertEquals(0f, g.level)
    }

    @Test
    fun aSidewaysWobbleKeepsThePresetAndTheEarlierCustom() {
        val s = glasses()
        s.setBand(2, 6f)
        val earlier = assertNotNull(s.custom)
        s.choose(GlassPreset.Warm)
        s.until { s.still }
        val y = s.lay.rimY + s.lay.bowlHeight * .6f
        s.catch(0)
        s.move(s.lay.centre(0) + 12f, y, Finger)
        s.move(s.lay.centre(0) - 12f, y, Finger)
        assertEquals(GlassPreset.Warm, s.preset)
        s.release(Finger)
        assertEquals(GlassPreset.Warm, s.preset)
        assertEquals(earlier, s.custom)
    }

    @Test
    fun aSecondFingerIsIgnored() {
        val s = glasses()
        s.catch(0)
        assertFalse(s.down(s.lay.centre(3), s.lay.rimY + s.lay.bowlHeight * .6f, Finger + 1))
        s.move(s.lay.centre(3), s.lay.rimY, Finger + 1)
        s.release(Finger + 1)
        assertTrue(s.glasses[0].held)
        assertFalse(s.glasses[3].held)
    }

    @Test
    fun aNewStageReleasesTheFinger() {
        val s = glasses()
        val g = s.catch(0)
        s.layout(427f, 759f)
        assertTrue(g.held)
        s.layout(800f, 270f)
        assertFalse(g.held)
        assertEquals(4f, g.target)
        assertEquals(GlassPreset.Warm, s.preset)
    }

    @Test
    fun straightDownFromARimTakesTheWater() {
        val s = glasses()
        val x = s.lay.centre(4)
        assertTrue(s.rimAt(4, below = 8f))
        assertFalse(s.glasses[4].held)
        s.move(x, s.lay.rimY + 30f, Finger)
        s.move(x, s.lay.rimY + 50f, Finger)
        assertTrue(s.glasses[4].held)
        s.release(Finger, cancel = true)
        s.until { s.still }
        assertFalse(s.glasses[4].held)
    }

    @Test
    fun fiveSparseMovesAlongTheRimsRingEveryGlass() {
        val s = glasses()
        val from = s.lay.centre(0) - 10f
        val to = s.lay.centre(4) + 10f
        val sang = mutableSetOf<Glass>()
        val listen = { sang += s.glasses.filter { it.sing > .15f } }
        assertTrue(s.down(from, s.lay.rimY, Finger))
        for (k in 1..5) {
            s.move(from + (to - from) * k / 5f, s.lay.rimY + 3f, Finger)
            s.run(.066f) { listen() }
        }
        s.release(Finger)
        s.run(.4f) { listen() }
        assertEquals(5, sang.size)
        assertEquals(db(GlassPreset.Warm), s.glasses.map { it.goal })
        assertEquals(GlassPreset.Warm, s.preset)
        s.until(9f) { s.glasses.all { it.sing == 0f } }
    }

    @Test
    fun aGlassCaughtMidPourStopsAndTheOthersPourPastTheEdge() {
        val s = pouringBass(.5f)
        val g = s.glasses[0]
        val partners = s.partnersOf(g)
        assertEquals(3, partners.size)
        var last = g.level
        var worst = 0f
        val heads = mutableMapOf<WaterStream, Float>()
        val watch = {
            worst = max(worst, abs(g.level - last))
            last = g.level
            for (stream in heads.keys.toList()) {
                heads[stream] = max(heads.getValue(stream), stream.head)
            }
        }
        s.catch(0)
        assertTrue(g.held)
        assertFalse(g in assertNotNull(s.pour).glasses)
        val replacements = s.edgeStreamsOf(partners)
        assertEquals(3, replacements.size)
        for (stream in replacements) heads[stream] = 0f
        s.run(.06f, watch)
        assertEquals(replacements, s.edgeStreamsOf(partners))
        s.run(.64f, watch)
        for (head in heads.values) assertTrue(head > .9f, "head reached $head")
        s.release(Finger)
        assertEquals(GlassPreset.Custom, s.preset)
        s.run(4f, watch)
        assertTrue(s.still)
        assertEquals(g.level, g.level.roundToInt().toFloat())
        assertEquals(db(GlassPreset.Bass).drop(1), s.levels().drop(1))
        assertEquals(g.level.roundToInt(), assertNotNull(s.custom)[0])
        assertTrue(s.streams.isEmpty())
        assertTrue(worst <= 1f, "stepped $worst dB")
    }

    @Test
    fun aGivingGlassCaughtMidPourSettlesWithAnHonestPill() {
        for (p in listOf(.5f, .75f, .79f, .85f)) {
            val s = pouringBass(p)
            val g = s.glasses[4]
            val partners = s.partnersOf(g)
            assertEquals(2, partners.size)
            s.catch(4)
            val replacements = s.edgeStreamsOf(partners)
            assertEquals(if (p < .8f) 2 else 0, replacements.size, "at $p")
            val heads = replacements.associateWith { 0f }.toMutableMap()
            s.run(.7f) {
                for (stream in replacements) {
                    heads[stream] = max(heads.getValue(stream), stream.head)
                }
            }
            for (head in heads.values) assertTrue(head > .9f, "head reached $head at $p")
            s.release(Finger)
            s.run(4f)
            assertTrue(s.still, "at $p")
            assertEquals(g.level, g.level.roundToInt().toFloat(), "at $p")
            val onBass = g.level == -5f
            assertEquals(if (onBass) GlassPreset.Bass else GlassPreset.Custom, s.preset, "at $p")
            if (p == .5f) assertFalse(onBass)
            assertEquals(db(GlassPreset.Bass).dropLast(1), s.levels().dropLast(1))
            assertTrue(s.streams.isEmpty())
        }
    }

    @Test
    fun aPresetPickedWhileAGlassIsHeldReleasesItFirst() {
        val s = glasses()
        s.setBand(2, 6f)
        val earlier = assertNotNull(s.custom)
        s.choose(GlassPreset.Flat)
        s.until { s.still }
        s.choose(GlassPreset.Bass)
        s.until { assertNotNull(s.pour).p >= .5f }
        val g = s.catch(4)
        s.choose(GlassPreset.Vocal)
        assertFalse(g.held)
        assertEquals(earlier, s.custom)
        assertEquals(GlassPreset.Vocal, s.preset)
        s.move(s.lay.centre(4), s.lay.rimY + s.lay.bowlHeight * .9f, Finger)
        assertEquals(GlassPreset.Vocal, s.preset)
        s.until { s.still }
        assertEquals(db(GlassPreset.Vocal), s.levels())
        assertEquals(earlier, s.custom)
    }

    @Test
    fun aPresetPickedOverADraggedGlassKeepsWhatWasDraggedAsCustom() {
        val s = glasses()
        val g = s.catch(0)
        s.move(s.lay.centre(0), s.lay.rimY + s.lay.bowlHeight * .6f - 40f, Finger)
        s.run(.3f)
        val dragged = g.goal.roundToInt()
        assertTrue(dragged > 4, "dragged to $dragged")
        s.choose(GlassPreset.Vocal)
        s.until { s.still }
        assertEquals(GlassPreset.Vocal, s.preset)
        assertEquals(dragged, assertNotNull(s.custom)[0])
        s.choose(GlassPreset.Custom)
        s.until { s.still }
        assertEquals(dragged.toFloat(), g.level)
    }

    @Test
    fun anotherPresetMidPourStartsFromWhereTheWaterIs() {
        val s = glasses()
        s.choose(GlassPreset.Bass)
        s.until { assertNotNull(s.pour).p >= .4f }
        val mid = s.levels()
        s.choose(GlassPreset.Vocal)
        s.run(1f / 60f)
        mid.zip(s.levels()).forEach { (before, after) -> assertEquals(before, after, .6f) }
        s.until { s.still }
        assertEquals(db(GlassPreset.Vocal), s.levels())
    }

    @Test
    fun reducedMotionSetsLevelsAtOnce() {
        val s = glasses()
        s.reducedMotion = true
        s.choose(GlassPreset.Bass)
        assertEquals(db(GlassPreset.Bass), s.levels())
        assertNull(s.pour)
        assertTrue(s.streams.isEmpty())
        assertTrue(s.still)
    }

    @Test
    fun reducedMotionRestsADraggedGlassAtOnce() {
        val s = glasses()
        s.reducedMotion = true
        val g = s.catch(0)
        s.move(s.lay.centre(0), s.lay.rimY + s.lay.bowlHeight * .6f - 40f, Finger)
        s.run(.05f)
        assertTrue(g.level != g.goal, "already there at ${g.level}")
        s.release(Finger)
        assertEquals(g.goal, g.level)
        assertEquals(0f, g.v)
    }

    @Test
    fun reducedMotionSetsOneBandAtOnceWithoutASlosh() {
        val s = glasses()
        s.reducedMotion = true
        s.setBand(0, 10f)
        assertEquals(10f, s.glasses[0].level)
        assertTrue(s.still)
        s.run(.5f)
        assertEquals(0f, s.glasses[0].th)
        assertEquals(0f, s.glasses[0].b)
    }

    @Test
    fun theTremblingNeverFlickersTheTableLight() {
        val s = glasses(envelopes = { t, out -> out.fill(if (t % .7 < .2) 10f else 0f) })
        val last = FloatArray(BandCount)
        var worst = 0f
        var most = 0f
        s.run(3f) {
            for (g in s.glasses) {
                val own =
                    tableLightAlpha(true, g.level, g.env, 0f) -
                        tableLightAlpha(true, g.level, 0f, 0f)
                worst = max(worst, abs(own - last[g.index]))
                most = max(most, own)
                last[g.index] = own
            }
        }
        assertTrue(most > .2f, "never trembled: $most")
        assertTrue(worst <= .066f, "changed by $worst in a frame")
    }

    @Test
    fun theRingsPulseAtHalfThePrototypesRate() {
        val s = glasses()
        val seen = mutableListOf<Float>()
        s.run(2f) { seen += s.ringPulse(0) }
        val peaks =
            (1 until seen.lastIndex).count { seen[it] > seen[it - 1] && seen[it] >= seen[it + 1] }
        assertTrue(peaks in 4..5, "$peaks peaks in 2 s")
    }

    @Test
    fun aPausedSettledStageCanSleep() {
        val s = glasses()
        assertFalse(s.settled)
        s.togglePlay()
        s.run(5f)
        assertTrue(s.settled)
        assertFalse(s.awake)
        s.ring(2)
        assertFalse(s.settled)
        s.run(.2f)
        assertTrue(s.awake)
        s.run(9f)
        assertTrue(s.settled)
        assertFalse(s.awake)
    }

    @Test
    fun aFingerOnARimKeepsTheSoundAwake() {
        val s = glasses()
        s.togglePlay()
        s.run(5f)
        assertTrue(s.down(s.lay.centre(0) - s.lay.radius - 20f, s.lay.rimY, Finger))
        assertTrue(s.awake)
        s.release(Finger)
        assertFalse(s.awake)
    }

    @Test
    fun onAWideStageTheRimsStartAtTheGlasses() {
        val s = glasses(800f, 270f)
        val edge = s.lay.centre(0) - s.lay.radius
        assertFalse(s.down(22f, s.lay.rimY, Finger))
        assertFalse(s.down(edge - 1f, s.lay.rimY, Finger))
        assertTrue(s.down(edge + 1f, s.lay.rimY, Finger))
    }

    @Test
    fun theSongAndTheTremblingStopWhenPaused() {
        val s = glasses(envelopes = { _, out -> out.fill(1f) })
        s.run(1f)
        assertTrue(s.glasses[0].env > .2f)
        val at = s.song
        assertEquals(1.0, at, .02)
        s.togglePlay()
        s.run(2f)
        assertEquals(at, s.song)
        assertEquals(0f, s.glasses[0].env)
    }

    @Test
    fun changesAreAnnounced() {
        val s = glasses()
        val heard = mutableListOf<GlassesEvent>()
        s.onEvent = { heard += it }
        s.setBand(1, -20f)
        s.choose(GlassPreset.Flat)
        s.togglePlay()
        assertEquals(
            listOf(
                GlassesEvent.BandSet(1, -12),
                GlassesEvent.Chosen(GlassPreset.Flat),
                GlassesEvent.Playing(false),
            ),
            heard,
        )
    }
}
