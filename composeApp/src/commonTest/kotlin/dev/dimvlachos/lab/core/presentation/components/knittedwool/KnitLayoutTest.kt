package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.test.Test
import kotlin.test.assertTrue

private val Stages =
    listOf(
        320f to 480f,
        360f to 588f,
        360f to 690f,
        411f to 891f,
        427f to 844f,
        480f to 480f,
        800f to 1100f,
        640f to 270f,
        891f to 270f,
    )
private val LabelHeights = listOf(24f, 28f, 32f, 38f, 44f)

// Each label's text at a 24 dp label, beside the 26 dp its woven ends take.
private val TextWidths = floatArrayOf(49f, 41f, 33f, 38f, 59f, 24f, 49f, 33f)

private class Area(val name: String, val rect: KnitRect) {
    fun overlaps(other: Area): Boolean =
        rect.left < other.rect.right - Slack &&
            other.rect.left < rect.right - Slack &&
            rect.top < other.rect.bottom - Slack &&
            other.rect.top < rect.bottom - Slack
}

private const val Slack = .01f

class KnitLayoutTest {
    private fun eachLayout(check: (KnitLayout, String) -> Unit) {
        for ((width, height) in Stages) {
            for (label in LabelHeights) {
                check(knitLayout(width, height, label), "$width x $height, labels $label")
            }
        }
    }

    @Test
    fun theCardsStayInsideTheStage() = eachLayout { layout, at ->
        for (card in layout.cards) {
            val left = card.column * layout.stitchWidth
            val top = card.row * layout.stitchHeight
            assertTrue(left >= 0f && top >= 0f, "$at: a card starts at $left, $top")
            val right = (card.column + card.width) * layout.stitchWidth
            val bottom = (card.row + card.height) * layout.stitchHeight
            assertTrue(right <= layout.width + Slack, "$at: a card ends at $right")
            assertTrue(bottom <= layout.height + Slack, "$at: a card ends at $bottom")
            assertTrue(card.column + card.width <= layout.columns, "$at: past the grid")
            assertTrue(card.row + card.height <= layout.rows, "$at: past the grid")
        }
    }

    @Test
    fun noTwoCardsShareAStitch() = eachLayout { layout, at ->
        val cards =
            layout.cards.map { Area("card", layout.rect(it.column, it.row, it.width, it.height)) }
        for (i in cards.indices) {
            for (j in i + 1 until cards.size) {
                assertTrue(!cards[i].overlaps(cards[j]), "$at: cards $i and $j overlap")
            }
        }
    }

    @Test
    fun noLabelLiesOverAnythingOrAnotherLabel() = eachLayout { layout, at ->
        val labels =
            KnitLabel.entries.map { label ->
                val place = layout.label(label)
                val width =
                    minOf(
                        TextWidths[label.ordinal] * layout.labelHeight / 24f + 26f,
                        place.maxWidth,
                    )
                Area(
                    label.name,
                    KnitRect(place.left(width), place.top, width, layout.labelHeight),
                )
            }
        val things = buildList {
            add(Area("digits", layout.rect(layout.digits.column, layout.digits.row, 25, 16)))
            layout.switches.forEach {
                add(Area("icon", layout.rect(it.iconColumn, it.track.row - 1, 7, 9)))
            }
            val slider = layout.slider
            add(Area("thumb", layout.rect(slider.column, slider.row, slider.width, slider.height)))
            layout.cards.forEach {
                add(Area("rib", layout.rect(it.column, it.row, it.width, it.rib)))
                add(
                    Area(
                        "rib",
                        layout.rect(it.column, it.row + it.height - it.rib, it.width, it.rib),
                    ),
                )
            }
        }
        for ((i, label) in labels.withIndex()) {
            for (thing in things) {
                assertTrue(!label.overlaps(thing), "$at: ${label.name} lies over ${thing.name}")
            }
            for (other in labels.drop(i + 1)) {
                assertTrue(!label.overlaps(other), "$at: ${label.name} lies over ${other.name}")
            }
        }
    }

    // Where the stitches are small a scene's slot is narrower than its name, which then shrinks.
    @Test
    fun labelsKeepTheirWidthAtTheUsualSize() {
        val scenes = setOf(KnitLabel.Day, KnitLabel.Evening, KnitLabel.Night)
        for ((width, height) in Stages) {
            val layout = knitLayout(width, height, 24f)
            for (label in KnitLabel.entries) {
                if (label in scenes && layout.stitchWidth < 7.5f) continue
                assertTrue(
                    layout.label(label).maxWidth >= TextWidths[label.ordinal] + 26f,
                    "$width x $height: no room for ${label.name}",
                )
            }
        }
    }

    @Test
    fun targetsAreLargeEnoughAndOnTheStage() = eachLayout { layout, at ->
        val least = if (!layout.wide && layout.width >= 340f) 48f else 44f
        for (target in KnitTarget.entries - KnitTarget.Wool) {
            val rect = layout.target(target)
            assertTrue(rect.width >= least - Slack, "$at: $target is ${rect.width} wide")
            assertTrue(rect.height >= least - Slack, "$at: $target is ${rect.height} tall")
            assertTrue(rect.left >= 0f && rect.top >= 0f, "$at: $target is off the stage")
            assertTrue(rect.right <= layout.width + Slack, "$at: $target is off the stage")
            assertTrue(rect.bottom <= layout.height + Slack, "$at: $target is off the stage")
        }
    }

    @Test
    fun theSliderThumbStaysClearOfTheSides() = eachLayout { layout, at ->
        val leftmost = (layout.thumbColumn(0f) - 2f) * layout.stitchWidth
        val rightmost = (layout.thumbColumn(1f) + 3f) * layout.stitchWidth
        assertTrue(leftmost >= 40f - Slack, "$at: the thumb starts at $leftmost")
        assertTrue(rightmost <= layout.width - 40f + Slack, "$at: the thumb ends at $rightmost")
    }

    @Test
    fun aPaneTooShortForTheRoomDoesNotShrinkItsStitchesAway() {
        for (label in listOf(24f, 44f)) {
            val layout = knitLayout(411f, 130f, label)

            assertTrue(layout.stitchWidth >= 4f, "labels $label: ${layout.stitchWidth}")
            val stitches = layout.columns * layout.rows
            assertTrue(stitches < 20_000, "labels $label: $stitches stitches")
        }
    }

    @Test
    fun onlyAStageWiderThanTallHasTwoColumns() = eachLayout { layout, at ->
        val columns = layout.cards.map { it.column }.distinct().size
        if (layout.wide) {
            assertTrue(layout.cards[1].column > layout.cards[0].column, "$at: $columns columns")
            val used =
                layout.cards.maxOf { it.column + it.width } - layout.cards.minOf { it.column }
            assertTrue(used <= 96, "$at: $used stitches wide")
        } else {
            assertTrue(layout.cards[1].column == layout.cards[0].column, "$at: $columns columns")
        }
    }
}
