package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal class KnitCard(
    val column: Int,
    val row: Int,
    val width: Int,
    val height: Int,
    val rib: Int,
)

internal class KnitBox(val column: Int, val row: Int, val width: Int, val height: Int)

internal class KnitCell(val column: Int, val row: Int)

internal class KnitSwitch(val track: KnitBox, val iconColumn: Int)

// In dp from the stage's top left, as every length here that isn't a count of stitches.
internal class KnitRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float
        get() = left + width

    val bottom: Float
        get() = top + height

    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom
}

internal enum class KnitTarget {
    Raise,
    Lower,
    Lamps,
    Music,
    Fireplace,
    Day,
    Evening,
    Night,
    Wool,
}

internal enum class KnitLabel {
    Heating,
    Lamps,
    Percent,
    Music,
    Fireplace,
    Day,
    Evening,
    Night,
}

internal enum class KnitAnchor {
    Start,
    Center,
    End,
}

// Where a label's tape goes: x is the edge or centre that anchor names, and a tape wider than
// maxWidth would lie over its neighbour.
internal class KnitLabelPlace(
    val x: Float,
    val top: Float,
    val maxWidth: Float,
    val anchor: KnitAnchor,
) {
    fun left(width: Float): Float =
        when (anchor) {
            KnitAnchor.Start -> x
            KnitAnchor.Center -> x - width / 2f
            KnitAnchor.End -> x - width
        }
}

internal class KnitLayout(
    val width: Float,
    val height: Float,
    val labelHeight: Float,
    val wide: Boolean,
    val stitchWidth: Float,
    val stitchHeight: Float,
    val columns: Int,
    val rows: Int,
    // Heating, lamps, music, fireplace, scenes.
    val cards: List<KnitCard>,
    val digits: KnitCell,
    val plus: KnitBox,
    val minus: KnitBox,
    val slider: KnitBox,
    val switches: List<KnitSwitch>,
    val scenes: List<KnitBox>,
    private val labels: List<KnitLabelPlace>,
    private val targets: List<KnitRect>,
    val headerTop: Float,
    val headerInset: Float,
) {
    fun label(label: KnitLabel): KnitLabelPlace = labels[label.ordinal]

    fun target(target: KnitTarget): KnitRect = targets[target.ordinal]

    // The first target wins where two of them overlap.
    fun targetAt(x: Float, y: Float): KnitTarget {
        val found = targets.indexOfFirst { it.contains(x, y) }
        return if (found < 0) KnitTarget.Wool else KnitTarget.entries[found]
    }

    fun thumbColumn(lamps: Float): Float = slider.column + 2 + lamps * (slider.width - 5)

    fun rect(column: Int, row: Int, width: Int, height: Int): KnitRect =
        KnitRect(
            column * stitchWidth,
            row * stitchHeight,
            width * stitchWidth,
            height * stitchHeight,
        )
}

private const val Across = 48
private const val AcrossWide = 96

// Float division can leave a whole number a hair off it.
private const val Near = 1e-6

// A finer stitch than this can't be read, and where the labels are as tall as the stage the fit
// would shrink it, and grow the grid, without end.
private const val LeastStitch = 4.0

private const val LabelGap = 4f
private const val SceneSpacing = 13

// The card rows follow the label's height, so a label never lies over what is below it. Where the
// stage is short, or the labels tall, the stitches get smaller, down to where the foot is cut off.
internal fun knitLayout(width: Float, height: Float, labelHeight: Float = 24f): KnitLayout {
    val wide = isWideStage(width.dp, height.dp)
    val head = if (wide) 44 else 50
    val foot = if (wide) 10 else 15
    val across = if (wide) AcrossWide else Across
    var px = width.toDouble() / across
    val least = min(px, LeastStitch)
    var heat = 0
    var lamp = 0
    var toggle = 0
    var scene = 14
    var need = 0
    for (attempt in 0 until 16) {
        val labelRows = labelHeight / (px * KnitAspect)
        heat = ceil(25.4 + labelRows).toInt()
        lamp = ceil(15.4 + labelRows).toInt()
        toggle = ceil(13.6 + labelRows).toInt()
        scene = max(14, ceil(labelRows + 9).toInt())
        need = if (wide) max(heat + scene, lamp + toggle) + 2 else heat + lamp + toggle + scene + 6
        val fit = (height - head - foot) / ((need + 1) * KnitAspect.toDouble())
        val next = max(fit, least)
        if (px <= next) break
        px = next
    }
    val py = px * KnitAspect
    val labelRows = labelHeight / py
    val columns = ceil(width / px - Near).toInt()
    val first = floor((width / px - across) / 2 + Near).toInt() + 2
    val top = ceil(head / py).toInt()
    val end = floor((height - foot) / py).toInt()
    val extra = max(0, end - top - need)

    val cards: List<KnitCard>
    var tallerHeat = 0
    var tallerLamp = 0
    var tallerToggle = 0
    if (wide) {
        tallerHeat = min(extra, 8)
        val all = need + tallerHeat
        val right = all - 2 - toggle
        tallerLamp = right - lamp
        cards =
            listOf(
                KnitCard(first, top, 44, heat + tallerHeat, 3),
                KnitCard(first + 48, top, 44, right, 3),
                KnitCard(first + 48, top + right + 2, 21, toggle, 2),
                KnitCard(first + 71, top + right + 2, 21, toggle, 2),
                KnitCard(first, top + heat + tallerHeat + 2, 44, all - heat - tallerHeat - 2, 2),
            )
    } else {
        val gap = 2 + min(2, floor(extra * .15 / 3).toInt())
        val spare = extra - (gap - 2) * 3
        tallerHeat = min(13, floor(spare * .5).toInt())
        tallerLamp = min(6, floor(spare * .2).toInt())
        tallerToggle = min(6, floor(spare * .2).toInt())
        val tallerScene = min(3, floor(spare * .1).toInt())
        var row = top
        val heating = KnitCard(first, row, 44, heat + tallerHeat, 3)
        row += heating.height + gap
        val lamps = KnitCard(first, row, 44, lamp + tallerLamp, 3)
        row += lamps.height + gap
        val music = KnitCard(first, row, 21, toggle + tallerToggle, 2)
        val fireplace = KnitCard(first + 23, row, 21, toggle + tallerToggle, 2)
        row += music.height + gap
        cards =
            listOf(
                heating,
                lamps,
                music,
                fireplace,
                KnitCard(first, row, 44, scene + tallerScene, 2),
            )
    }

    val rows = max(ceil(height / py - Near).toInt() + 1, cards.maxOf { it.row + it.height })

    val heating = cards[0]
    val lamps = cards[1]
    val scenesCard = cards[4]
    val digits =
        KnitCell(
            first + 4,
            heating.row + heating.height - 20 - (tallerHeat shr 1) + if (tallerHeat > 5) 1 else 0,
        )
    val buttonRow = heating.row + (heating.height - 19) / 2
    val plus = KnitBox(first + 31, buttonRow, 9, 9)
    val minus = KnitBox(first + 31, buttonRow + 10, 9, 9)
    val slider =
        KnitBox(lamps.column + 4, lamps.row + lamps.height - 11 - (tallerLamp shr 1), 36, 7)
    val switches =
        listOf(cards[2], cards[3]).map {
            KnitSwitch(
                KnitBox(it.column + 10, it.row + 3 + (tallerToggle shr 2), 9, 7),
                it.column + 2,
            )
        }
    val scenes =
        List(3) {
            KnitBox(
                scenesCard.column + 3 + it * SceneSpacing,
                scenesCard.row + ((scenesCard.height - 8) shr 1),
                12,
                8,
            )
        }

    val stitch = px.toFloat()
    val line = py.toFloat()
    fun across(columns: Number): Float = columns.toFloat() * stitch
    fun down(rows: Number): Float = rows.toFloat() * line

    val heatingTop = down(digits.row - 1.3 - (tallerHeat shr 2)) - labelHeight
    val lampsTop = down(lamps.row + 3.7 + (tallerLamp shr 2))
    val sliderEach = (across(slider.width) - LabelGap) / 2
    fun switchTop(card: KnitCard): Float =
        down(card.row + card.height - 2.3 - (tallerToggle shr 2)) - labelHeight
    val music = switches[0]
    val fireplace = switches[1]
    val labels =
        listOf(
            KnitLabelPlace(
                across(digits.column),
                heatingTop,
                across(plus.column - digits.column) - LabelGap,
                KnitAnchor.Start,
            ),
            KnitLabelPlace(across(slider.column), lampsTop, sliderEach, KnitAnchor.Start),
            KnitLabelPlace(
                across(slider.column + slider.width),
                lampsTop,
                sliderEach,
                KnitAnchor.End,
            ),
            KnitLabelPlace(
                across(music.iconColumn),
                switchTop(cards[2]),
                across(fireplace.iconColumn - music.iconColumn) - LabelGap,
                KnitAnchor.Start,
            ),
            KnitLabelPlace(
                across(fireplace.iconColumn),
                switchTop(cards[3]),
                width - across(fireplace.iconColumn) - LabelGap,
                KnitAnchor.Start,
            ),
        ) +
            scenes.map {
                KnitLabelPlace(
                    across(it.column + it.width / 2f),
                    down(it.row + it.height / 2f) - labelHeight / 2,
                    // A stitch of the patch shows on each side, or it would hide the choice.
                    across(it.width - 2),
                    KnitAnchor.Center,
                )
            }

    val smallest = if (!wide && width >= 340f) 48f else 44f
    fun target(column: Int, row: Int, columns: Int, rows: Int, pad: Float): KnitRect {
        val w = max(smallest, across(columns) + pad * 2)
        val h = max(smallest, down(rows) + pad * 2)
        return KnitRect(
            across(column + columns / 2f) - w / 2,
            down(row + rows / 2f) - h / 2,
            w,
            h,
        )
    }
    fun target(box: KnitBox, pad: Float) = target(box.column, box.row, box.width, box.height, pad)
    fun target(card: KnitCard) = target(card.column, card.row, card.width, card.height, 0f)
    val targets =
        listOf(target(plus, 1f), target(minus, 1f), target(slider, 4f)) +
            listOf(target(cards[2]), target(cards[3])) +
            scenes.map { target(it, 2f) }

    return KnitLayout(
        width = width,
        height = height,
        labelHeight = labelHeight,
        wide = wide,
        stitchWidth = stitch,
        stitchHeight = line,
        columns = columns,
        rows = rows,
        cards = cards,
        digits = digits,
        plus = plus,
        minus = minus,
        slider = slider,
        switches = switches,
        scenes = scenes,
        labels = labels,
        targets = targets,
        headerTop = if (wide) 2f else 8f,
        headerInset = max(20f, across(first) + 3f),
    )
}
