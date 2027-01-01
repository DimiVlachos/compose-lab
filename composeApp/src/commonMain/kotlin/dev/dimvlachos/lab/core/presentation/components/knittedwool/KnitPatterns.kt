package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val KnitAspect = .76f

internal const val LowestDegrees = 60
internal const val HighestDegrees = 80

internal const val NoStitch = -1

internal enum class KnitScene {
    Day,
    Evening,
    Night,
}

internal enum class Yarn {
    Base,
    Rib,
    Ink,
    On,
    Track,
    Knob,
    Button,
    Glyph,
    Off,
    Selected,
    Core,
}

internal class RoomSettings(
    var degrees: Int,
    var lamps: Float,
    var music: Boolean,
    var fireplace: Boolean,
)

internal val Digits: List<List<String>> =
    listOf(
            "..#####..|.#######.|###...###|##.....##|##.....##|##.....##|##.....##|##.....##|" +
                "##.....##|##.....##|##.....##|##.....##|##.....##|###...###|.#######.|..#####..",
            "....##...|...###...|..####...|.#####...|.##.##...|....##...|....##...|....##...|" +
                "....##...|....##...|....##...|....##...|....##...|....##...|.#######.|.#######.",
            "..#####..|.#######.|###...###|##.....##|.......##|.......##|......###|.....###.|" +
                "....###..|...###...|..###....|.###.....|###......|##.......|#########|#########",
            "..#####..|.#######.|###...###|##.....##|.......##|.......##|......###|...#####.|" +
                "...#####.|......###|.......##|.......##|##.....##|###...###|.#######.|..#####..",
            "......##.|.....###.|.....###.|....####.|...##.##.|...##.##.|..##..##.|.##...##.|" +
                ".##...##.|##....##.|#########|#########|......##.|......##.|......##.|......##.",
            "########.|########.|##.......|##.......|##.......|##.####..|########.|###...###|" +
                ".......##|.......##|.......##|.......##|##.....##|###...###|.#######.|..#####..",
            "...####..|..######.|.###...##|###......|##.......|##.......|##.####..|########.|" +
                "###...###|##.....##|##.....##|##.....##|##.....##|###...###|.#######.|..#####..",
            "#########|#########|.......##|......###|......##.|......##.|.....###.|.....##..|" +
                ".....##..|....###..|....##...|....##...|...###...|...##....|...##....|...##....",
            "..#####..|.#######.|###...###|##.....##|##.....##|##.....##|###...###|.#######.|" +
                ".#######.|###...###|##.....##|##.....##|##.....##|###...###|.#######.|..#####..",
            "..#####..|.#######.|###...###|##.....##|##.....##|##.....##|##.....##|###...###|" +
                ".########|..####.##|.......##|.......##|......###|##...###.|.######..|..####...",
        )
        .map { it.split('|') }

private val DegreeSign = ".##.|#..#|#..#|#..#|.##.".split('|')
private val NoteIcon =
    "..#####|..#####|..#...#|..#...#|..#...#|..#...#|###.###|###.###|###.###".split('|')
private val FlameIcon =
    "...#...|...##..|..###..|..####.|.###.##|##oo.##|##ooo##|##ooo##|.##o##.".split('|')

internal fun inPill(x: Int, y: Int, width: Int, height: Int, radius: Float): Boolean {
    val centreX = x + .5f
    val centreY = (y + .5f) * KnitAspect
    val tall = height * KnitAspect
    val r = min(radius, min(width / 2f, tall / 2f))
    val dx = max(max(r - centreX, centreX - (width - r)), 0f)
    val dy = max(max(r - centreY, centreY - (tall - r)), 0f)
    return hypot(dx, dy) <= r + .02f
}

private class Grid(private val layout: KnitLayout, private val out: IntArray, scene: KnitScene) {
    private val first = scene.ordinal * Yarn.entries.size

    fun put(column: Int, row: Int, yarn: Yarn) {
        if (column >= 0 && column < layout.columns && row >= 0 && row < layout.rows) {
            out[row * layout.columns + column] = first + yarn.ordinal
        }
    }

    fun pill(column: Int, row: Int, width: Int, height: Int, radius: Float, yarn: Yarn) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (inPill(x, y, width, height, radius)) put(column + x, row + y, yarn)
            }
        }
    }

    fun picture(picture: List<String>, column: Int, row: Int, yarn: Yarn, core: Yarn = yarn) {
        picture.forEachIndexed { y, line ->
            line.forEachIndexed { x, cell ->
                if (cell != '.') put(column + x, row + y, if (cell == 'o') core else yarn)
            }
        }
    }
}

internal fun paintRoom(
    layout: KnitLayout,
    scene: KnitScene,
    settings: RoomSettings,
    musicKnob: Float,
    fireplaceKnob: Float,
    out: IntArray,
) {
    out.fill(NoStitch)
    val grid = Grid(layout, out, scene)
    grid.cards(layout)
    grid.heating(layout, settings.degrees)
    grid.slider(layout, settings.lamps)
    grid.switch(layout.switches[0], settings.music, musicKnob, NoteIcon)
    grid.switch(layout.switches[1], settings.fireplace, fireplaceKnob, FlameIcon)
    val patch = layout.scenes[scene.ordinal]
    grid.pill(patch.column, patch.row, patch.width, patch.height, 2.2f, Yarn.Selected)
}

// The slider's own stitches in a room already painted for this scene, for a drag to knit without
// painting the whole room again.
internal fun paintSlider(layout: KnitLayout, scene: KnitScene, lamps: Float, out: IntArray) {
    val grid = Grid(layout, out, scene)
    val slider = layout.slider
    val card = layout.cards[1]
    for (y in 0 until slider.height) {
        for (x in 0 until slider.width) {
            grid.wool(card, slider.column + x - card.column, slider.row + y - card.row)
        }
    }
    grid.slider(layout, lamps)
}

private fun Grid.cards(layout: KnitLayout) {
    for (card in layout.cards) {
        for (y in 0 until card.height) {
            for (x in 0 until card.width) wool(card, x, y)
        }
    }
}

private fun Grid.wool(card: KnitCard, x: Int, y: Int) {
    if (!inPill(x, y, card.width, card.height, 1.5f)) return
    val hem = y < card.rib || y >= card.height - card.rib
    val side = x < 1 || x >= card.width - 1
    put(card.column + x, card.row + y, if (hem || side) Yarn.Rib else Yarn.Base)
}

private fun Grid.heating(layout: KnitLayout, degrees: Int) {
    val digits = layout.digits
    picture(Digits[degrees / 10], digits.column, digits.row, Yarn.Ink)
    picture(Digits[degrees % 10], digits.column + 11, digits.row, Yarn.Ink)
    picture(DegreeSign, digits.column + 21, digits.row, Yarn.On)
    button(layout.plus, plus = true, usable = degrees < HighestDegrees)
    button(layout.minus, plus = false, usable = degrees > LowestDegrees)
}

private fun Grid.button(box: KnitBox, plus: Boolean, usable: Boolean) {
    pill(box.column, box.row, box.width, box.height, 3.2f, Yarn.Button)
    val glyph = if (usable) Yarn.Glyph else Yarn.Off
    for (i in -2..2) {
        put(box.column + 4 + i, box.row + 4, glyph)
        if (plus) put(box.column + 4, box.row + 4 + i, glyph)
    }
}

private fun Grid.slider(layout: KnitLayout, lamps: Float) {
    val slider = layout.slider
    val thumb = layout.thumbColumn(lamps).roundToInt()
    for (y in 1 until slider.height - 1) {
        for (x in 0 until slider.width) {
            if (inPill(x, y - 1, slider.width, slider.height - 2, 2f)) {
                val yarn = if (slider.column + x < thumb) Yarn.On else Yarn.Track
                put(slider.column + x, slider.row + y, yarn)
            }
        }
    }
    pill(thumb - 2, slider.row, 5, slider.height, 2.5f, Yarn.Knob)
}

private fun Grid.switch(at: KnitSwitch, on: Boolean, knob: Float, icon: List<String>) {
    val track = at.track
    val yarn = if (on) Yarn.On else Yarn.Track
    pill(track.column, track.row, track.width, track.height, 2.6f, yarn)
    val knobColumn = track.column + (1 + knob * (track.width - 6)).roundToInt()
    pill(knobColumn, track.row + 1, 4, 5, 2f, Yarn.Knob)
    picture(
        icon,
        at.iconColumn,
        track.row - 1,
        if (on) Yarn.On else Yarn.Off,
        if (on) Yarn.Core else Yarn.Base,
    )
}

internal fun ribbedStitches(layout: KnitLayout): BooleanArray {
    val ribbed = BooleanArray(layout.columns * layout.rows)
    for (card in layout.cards) {
        for (y in 0 until card.height) {
            if (y >= card.rib && y < card.height - card.rib) continue
            for (x in 0 until card.width - 2) {
                if (x % 4 > 1) {
                    ribbed[(card.row + y) * layout.columns + card.column + x] = true
                }
            }
        }
    }
    return ribbed
}
