package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Stages = listOf(320f to 480f, 411f to 891f, 640f to 270f)

class KnitPatternsTest {
    private fun painted(
        layout: KnitLayout,
        scene: KnitScene = KnitScene.Day,
        settings: RoomSettings = RoomSettings(68, .35f, music = true, fireplace = false),
    ): IntArray {
        val out = IntArray(layout.columns * layout.rows)
        paintRoom(layout, scene, settings, if (settings.music) 1f else 0f, 0f, out)
        return out
    }

    private fun IntArray.yarnAt(layout: KnitLayout, column: Int, row: Int): Yarn? {
        val value = this[row * layout.columns + column]
        return if (value == NoStitch) null else Yarn.entries[value % Yarn.entries.size]
    }

    @Test
    fun everyTemperaturePaintsItsDigits() {
        for ((width, height) in Stages) {
            val layout = knitLayout(width, height)
            for (degrees in LowestDegrees..HighestDegrees) {
                val out = painted(layout, settings = RoomSettings(degrees, .35f, true, false))
                degrees.toString().forEachIndexed { place, digit ->
                    Digits[digit - '0'].forEachIndexed { y, line ->
                        line.forEachIndexed { x, cell ->
                            val yarn =
                                out.yarnAt(
                                    layout,
                                    layout.digits.column + place * 11 + x,
                                    layout.digits.row + y,
                                )
                            assertEquals(cell == '#', yarn == Yarn.Ink, "$degrees at $x, $y")
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theTenDigitsAreNineBySixteenAndDiffer() {
        assertEquals(10, Digits.size)
        assertEquals(10, Digits.distinct().size)
        for (digit in Digits) {
            assertEquals(16, digit.size)
            assertTrue(digit.all { it.length == 9 })
        }
    }

    @Test
    fun aButtonAtItsLimitHasADimGlyph() {
        val layout = knitLayout(411f, 891f)
        fun glyph(degrees: Int, box: KnitBox): Yarn? =
            painted(layout, settings = RoomSettings(degrees, .35f, true, false))
                .yarnAt(layout, box.column + 4, box.row + 4)
        assertEquals(Yarn.Glyph, glyph(68, layout.plus))
        assertEquals(Yarn.Glyph, glyph(68, layout.minus))
        assertEquals(Yarn.Off, glyph(HighestDegrees, layout.plus))
        assertEquals(Yarn.Glyph, glyph(HighestDegrees, layout.minus))
        assertEquals(Yarn.Off, glyph(LowestDegrees, layout.minus))
        assertEquals(Yarn.Glyph, glyph(LowestDegrees, layout.plus))
    }

    @Test
    fun aSwitchOnColoursItsTrackAndIcon() {
        val layout = knitLayout(411f, 891f)
        val out = painted(layout)
        val (music, fireplace) = layout.switches
        assertEquals(Yarn.On, out.yarnAt(layout, music.track.column + 1, music.track.row + 3))
        assertEquals(
            Yarn.Track,
            out.yarnAt(layout, fireplace.track.column + 7, fireplace.track.row + 3),
        )
        assertEquals(Yarn.On, out.yarnAt(layout, music.iconColumn + 2, music.track.row - 1))
        assertEquals(
            Yarn.Off,
            out.yarnAt(layout, fireplace.iconColumn + 3, fireplace.track.row - 1),
        )
    }

    @Test
    fun theSliderIsFilledUpToItsThumb() {
        val layout = knitLayout(411f, 891f)
        val slider = layout.slider
        for (lamps in listOf(0f, .35f, 1f)) {
            val out = painted(layout, settings = RoomSettings(68, lamps, true, false))
            val thumb = (slider.column + 2 + lamps * (slider.width - 5) + .5f).toInt()
            assertEquals(Yarn.Knob, out.yarnAt(layout, thumb, slider.row + 3))
            if (lamps > 0f) {
                assertEquals(Yarn.On, out.yarnAt(layout, thumb - 3, slider.row + 3))
            }
            if (lamps < 1f) {
                assertEquals(Yarn.Track, out.yarnAt(layout, thumb + 3, slider.row + 3))
            }
        }
    }

    @Test
    fun repaintingTheSliderAloneLeavesTheRoomAsAWholeRepaintWould() {
        for ((width, height) in Stages) {
            val layout = knitLayout(width, height)
            for (scene in KnitScene.entries) {
                val out = painted(layout, scene)
                for (lamps in listOf(1f, 0f, .6f, .61f, .2f)) {
                    paintSlider(layout, scene, lamps, out)

                    val whole = painted(layout, scene, RoomSettings(68, lamps, true, false))
                    assertContentEquals(whole, out, "$width x $height, $scene at $lamps")
                }
            }
        }
    }

    @Test
    fun onlyTheChosenSceneHasAPatchAndEveryStitchTakesItsColours() {
        val layout = knitLayout(411f, 891f)
        for (scene in KnitScene.entries) {
            val out = painted(layout, scene)
            layout.scenes.forEachIndexed { i, box ->
                val yarn = out.yarnAt(layout, box.column + 1, box.row + 3)
                assertEquals(
                    if (i == scene.ordinal) Yarn.Selected else Yarn.Base,
                    yarn,
                    "$scene, patch $i",
                )
            }
            assertTrue(out.all { it == NoStitch || it / Yarn.entries.size == scene.ordinal })
        }
    }

    @Test
    fun ribbedStitchesLieAtTheHemsOfTheCards() {
        val layout = knitLayout(411f, 891f)
        val ribbed = ribbedStitches(layout)
        val card = layout.cards[0]
        fun at(column: Int, row: Int) = ribbed[row * layout.columns + column]
        assertTrue(at(card.column + 2, card.row))
        assertTrue(at(card.column + 2, card.row + card.height - 1))
        assertTrue(!at(card.column, card.row))
        assertTrue(!at(card.column + 2, card.row + card.rib))
    }
}
