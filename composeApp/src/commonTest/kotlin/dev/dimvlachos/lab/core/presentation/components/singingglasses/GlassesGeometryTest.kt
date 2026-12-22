package dev.dimvlachos.lab.core.presentation.components.singingglasses

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Stage(val width: Float, val height: Float, val laneGap: Float, val topLimit: Float)

private val Portraits =
    listOf(
        Stage(427f, 780f, laneGap = 12f, topLimit = 148f),
        Stage(427f, 759f, laneGap = 12f, topLimit = 148f),
        Stage(360f, 640f, laneGap = 12f, topLimit = 148f),
    )
private val Wide = Stage(800f, 270f, laneGap = 4f, topLimit = 8f)

private val FixedPresets = GlassPreset.entries.filter { it != GlassPreset.Custom }

class GlassesGeometryTest {
    @Test
    fun waterHeightAndGainAreInverse() {
        var db = -12f
        while (db <= 12f) {
            assertEquals(db, dbOf(tOf(db)), 1e-4f)
            db += .5f
        }
        assertEquals(.88f, tOf(-12f), 1e-5f)
        assertEquals(.16f, tOf(12f), 1e-5f)
    }

    @Test
    fun moreWaterAlwaysMeansALowerNote() {
        for (band in 0 until BandCount) {
            var db = -12f
            while (db < 12f) {
                assertTrue(glassPitch(band, db + .5f) < glassPitch(band, db), "band $band at $db")
                db += .5f
            }
            val atZero = glassPitch(band, 0f)
            assertEquals(1.08f, glassPitch(band, -12f) / atZero, .005f)
            assertEquals(.68f, glassPitch(band, 12f) / atZero, .005f)
        }
        assertEquals(587.33f, glassPitch(0, 0f), .01f)
        assertEquals(1479.98f, glassPitch(4, 0f), .01f)
    }

    @Test
    fun everyPresetMovesWaterAndMakesNone() {
        for (preset in FixedPresets) assertEquals(0, assertNotNull(preset.db).sum(), preset.name)
        assertNull(GlassPreset.Custom.db)
    }

    @Test
    fun everythingFits() {
        for (stage in Portraits + Wide) {
            val l = assertNotNull(GlassesLayout.of(stage.width, stage.height))
            val name = "${stage.width} x ${stage.height}"
            assertTrue(2 * l.radius >= 44f, "$name bowls ${2 * l.radius}")
            val left = if (l.wide) l.columnWidth else 0f
            assertTrue(l.centre(0) - l.radius >= left + 12f, "$name left ${l.centre(0)}")
            assertTrue(l.centre(4) + l.radius <= stage.width - 12f, "$name right ${l.centre(4)}")
            assertTrue(l.rimY > l.cardBottom + 20f, "$name rim ${l.rimY}")
            assertTrue(l.footY < l.labelY, "$name foot ${l.footY}")
            val underLabels = if (l.wide) stage.height else stage.height - 84f
            assertTrue(l.labelY + 34.5f <= underLabels, "$name labels ${l.labelY}")
            assertTrue(l.bowlHeight > 100f, "$name bowl ${l.bowlHeight}")
        }
    }

    @Test
    fun thePortraitGlassesLeaveRoomForTheArcs() {
        val l = assertNotNull(GlassesLayout.of(427f, 759f))
        assertEquals(387f, l.footY - l.rimY, .01f)
        assertEquals(216f, l.rimY, .01f)
        assertEquals(140f, l.cardBottom, .01f)
    }

    @Test
    fun aWideStagePutsTheGlassesBesideTheCard() {
        val l = assertNotNull(GlassesLayout.of(800f, 270f))
        assertTrue(l.wide)
        assertEquals(320f, l.columnWidth, .01f)
        assertEquals(232f, l.labelY, .01f)
        assertEquals(206f, l.footY, .01f)
        assertEquals(160f, l.footY - l.rimY, .01f)
        assertEquals(560f, l.centre(2), .01f)
        assertEquals(0f, l.cardBottom, .01f)
    }

    @Test
    fun aStageWithNoRoomHasNoLayout() {
        assertNull(GlassesLayout.of(0f, 0f))
        assertNull(GlassesLayout.of(200f, 250f))
        assertNull(GlassesLayout.of(500f, 100f))
        assertNull(GlassesLayout.of(30f, 700f))
    }

    @Test
    fun theGlassesAreHitNearThemAndRimsAroundTheirTops() {
        val l = assertNotNull(GlassesLayout.of(427f, 759f))
        assertEquals(2, l.glassAt(l.centre(2) + l.radius + 5f))
        assertEquals(0, l.glassAt(l.centre(0) - l.radius - 5f))
        assertEquals(-1, l.glassAt(l.centre(0) - l.radius - 7f))
        assertTrue(l.onRim(l.rimY - 31f) && l.onRim(l.rimY + 19f))
        assertTrue(!l.onRim(l.rimY - 33f) && !l.onRim(l.rimY + 21f))
    }

    @Test
    fun theArcsCrestInTheirOwnLanesUnderTheCard() {
        forEveryPresetChange { stage, change, state ->
            val l = assertNotNull(state.layout)
            val curve = StreamCurve()
            val crests =
                state.streams
                    .map { stream ->
                        streamGeometry(l, stream, curve)
                        (0..400).minOf { curve.y(it / 400f) }
                    }
                    .sorted()
            assertTrue(crests.isNotEmpty(), "$change has no streams")
            assertTrue(crests.first() >= stage.topLimit - .1f, "$change crests at $crests")
            crests.zipWithNext { higher, lower ->
                assertTrue(lower - higher >= stage.laneGap - .05f, "$change crests at $crests")
            }
        }
    }

    @Test
    fun theStreamsOfOneGlassHaveMouthsApart() {
        forEveryPresetChange { _, change, state ->
            for (glass in state.glasses) {
                val mouths =
                    state.streams
                        .mapNotNull {
                            when (glass) {
                                it.from -> it.fromMouth
                                it.to -> it.toMouth
                                else -> null
                            }
                        }
                        .sorted()
                mouths.zipWithNext { a, b -> assertTrue(b - a >= 6f, "$change mouths $mouths") }
                if (mouths.isNotEmpty()) assertTrue(abs(mouths.sum()) < .01f, "$change $mouths")
            }
        }
    }

    @Test
    fun aStreamsEndLeansWithItsGlass() {
        val state = glasses()
        state.choose(GlassPreset.Bass)
        val l = assertNotNull(state.layout)
        val stream = state.streams.first { it.from != null && it.to != null }
        val from = assertNotNull(stream.from)
        val to = assertNotNull(stream.to)
        from.lean = .1f
        to.lean = -.05f
        val curve = StreamCurve()
        streamGeometry(l, stream, curve)
        val y0 = l.rimY + l.levelY(from.level)
        val y1 = l.rimY + l.levelY(to.level)
        assertEquals(y0, curve.y(0f), .01f)
        assertEquals(y1, curve.y(1f), .01f)
        assertEquals(
            l.centre(from.index) + stream.fromMouth + .1f * (l.footY - y0),
            curve.x(0f),
            .01f,
        )
        assertEquals(
            l.centre(to.index) + stream.toMouth - .05f * (l.footY - y1),
            curve.x(1f),
            .01f,
        )
    }

    private fun forEveryPresetChange(check: (Stage, String, GlassesState) -> Unit) {
        for (stage in Portraits + Wide) {
            for (from in FixedPresets) {
                for (to in FixedPresets - from) {
                    val state = glasses(stage.width, stage.height)
                    state.reducedMotion = true
                    state.choose(from)
                    state.reducedMotion = false
                    state.choose(to)
                    check(stage, "${stage.width} x ${stage.height} $from to $to", state)
                }
            }
        }
    }
}
