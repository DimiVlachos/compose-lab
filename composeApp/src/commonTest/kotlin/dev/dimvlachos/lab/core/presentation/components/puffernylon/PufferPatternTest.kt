package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val Sizes =
    listOf(
        320f to 480f,
        360f to 588f,
        360f to 690f,
        411f to 891f,
        800f to 1100f,
        480f to 480f,
        640f to 270f,
        891f to 340f,
    )
private val TextScales = listOf(1f, 1.3f, 2f)

private const val Near = .01f

class PufferPatternTest {
    private val patterns by lazy {
        Sizes.flatMap { (width, height) ->
            TextScales.map { pufferPattern(width, height, it) to "$width x $height at $it" }
        }
    }

    @Test
    fun noRowOverlapsAnother() {
        for ((pattern, at) in patterns) {
            val rows =
                listOf(
                    0f,
                    pattern.topRowBottom,
                    pattern.labelTop,
                    pattern.seekTop,
                    pattern.transportTop,
                    pattern.volumeTop,
                    pattern.hemTop,
                    pattern.height,
                )
            assertTrue(rows.zipWithNext().all { (a, b) -> a <= b + Near }, "$at: $rows")
            val controls = PufferControl.entries.filter { it != PufferControl.Play }
            for (a in controls) for (b in controls) {
                if (a >= b) continue
                val one = pattern.bounds(a)
                val other = pattern.bounds(b)
                val across = min(one.right, other.right) - max(one.left, other.left)
                val down = min(one.bottom, other.bottom) - max(one.top, other.top)
                assertTrue(across <= Near || down <= Near, "$at: $a over $b")
            }
        }
    }

    @Test
    fun everyControlIsBigEnoughAndOnTheStage() {
        for ((pattern, at) in patterns) {
            for (control in PufferControl.entries) {
                val rect = pattern.bounds(control)
                assertTrue(rect.height >= 48f - Near, "$at: $control is ${rect.height} high")
                assertTrue(rect.width >= 44f - Near, "$at: $control is ${rect.width} wide")
                assertTrue(
                    rect.left >= -Near &&
                        rect.right <= pattern.width + Near &&
                        rect.top >= -Near &&
                        rect.bottom <= pattern.height + Near,
                    "$at: $control at $rect",
                )
            }
        }
    }

    private fun rows(pattern: PufferPattern) =
        listOf(
                0f,
                pattern.labelTop,
                pattern.seekTop,
                pattern.transportTop,
                pattern.volumeTop,
                pattern.hemTop,
                pattern.height,
            )
            .zipWithNext { a, b -> b - a }

    private fun assertRows(expected: List<Float>, height: Float, textScale: Float = 1f) {
        val rows = rows(pufferPattern(640f, height, textScale))
        for (i in expected.indices) assertEquals(expected[i], rows[i], Near, "$height: $rows")
    }

    @Test
    fun aShortWideStageTakesTheHemThenTheTransportThenTheLabelThenEveryRow() {
        assertRows(listOf(48f, 58f, 48f, 62f, 48f, 6f), 270f)
        assertRows(listOf(48f, 58f, 48f, 48f, 48f, 0f), 250f)
        assertRows(listOf(48f, 58f, 48f, 48f, 48f, 0f), 250f, textScale = 2f)
        assertRows(listOf(48f, 44f, 48f, 48f, 48f, 0f), 236f)
        assertRows(listOf(48f, 44f, 48f, 48f, 48f, 0f), 236f, textScale = 2f)
        val part = 180f / 236f
        assertRows(listOf(48f, 44f, 48f, 48f, 48f, 0f).map { it * part }, 180f)
    }

    @Test
    fun onAShortWideStageNothingLiesOnAnother() {
        for (height in listOf(250f, 236f, 180f)) {
            for (textScale in TextScales) {
                val pattern = pufferPattern(640f, height, textScale)
                val at = "$height at $textScale"
                assertTrue(rows(pattern).all { it >= 0f }, "$at: ${rows(pattern)}")
                for (control in PufferControl.entries) {
                    val rect = pattern.bounds(control)
                    assertEquals(control, pattern.controlAt(rect.center.x, rect.center.y), at)
                    assertTrue(rect.width > 0f && rect.height > 0f, "$at: $control at $rect")
                }
                checkLabel(pattern, at)
                val label = pattern.label
                assertTrue(pattern.seekY > label.bottom && pattern.seekY < pattern.transportTop)
                // The triangle is 38 dp tall before it is scaled.
                val room = pattern.volumeTop - pattern.transportTop
                assertTrue(38 * pattern.iconScale <= room, "$at: ${pattern.iconScale} in $room")
            }
        }
    }

    @Test
    fun aShortUprightStageShrinksEveryRowButKeepsTheCover() {
        for ((width, height) in listOf(270f to 280f, 300f to 200f, 100f to 100f)) {
            for (textScale in listOf(1f, 2f)) {
                val pattern = pufferPattern(width, height, textScale)
                val at = "$width x $height at $textScale"
                val rows =
                    listOf(
                        0f,
                        pattern.topRowBottom,
                        pattern.labelTop,
                        pattern.seekTop,
                        pattern.transportTop,
                        pattern.volumeTop,
                        pattern.hemTop,
                        pattern.height,
                    )
                assertTrue(rows.zipWithNext().all { (a, b) -> a <= b + Near }, "$at: $rows")
                if (!pattern.wide) {
                    assertEquals(48f, pattern.labelTop - pattern.coverTop, Near, at)
                }
                val controls = PufferControl.entries.filter { it != PufferControl.Play }
                for (a in controls) {
                    val one = pattern.bounds(a)
                    assertTrue(one.width > 0f && one.height > 0f, "$at: $a at $one")
                    assertEquals(a, pattern.controlAt(one.center.x, one.center.y), at)
                    for (b in controls) {
                        if (a >= b) continue
                        val other = pattern.bounds(b)
                        val across = min(one.right, other.right) - max(one.left, other.left)
                        val down = min(one.bottom, other.bottom) - max(one.top, other.top)
                        assertTrue(across <= Near || down <= Near, "$at: $a over $b")
                    }
                }
                assertTrue(pattern.label.width >= 1f && pattern.label.height >= 1f, at)
            }
        }
    }

    @Test
    fun anUprightStageTallEnoughKeepsItsRows() {
        val pattern = pufferPattern(320f, 480f, 2f)
        assertEquals(56f, pattern.coverTop, Near)
        assertEquals(450f, pattern.hemTop, Near)
        val justEnough = pufferPattern(300f, 346f)
        assertEquals(56f, justEnough.coverTop, Near)
        assertEquals(104f, justEnough.labelTop, Near)
        assertEquals(316f, justEnough.hemTop, Near)
    }

    @Test
    fun theLabelLiesInItsChamber() {
        for ((pattern, at) in patterns) checkLabel(pattern, at)
    }

    private fun checkLabel(pattern: PufferPattern, at: String) {
        val label = pattern.label
        for (step in 0..20) {
            val x = label.left + label.width * step / 20
            val y = label.top + label.height * step / 20
            for (point in
                listOf(
                    Offset(x, label.top),
                    Offset(x, label.bottom),
                    Offset(label.left, y),
                    Offset(label.right, y),
                )) {
                assertEquals(
                    PufferChamberId.Label,
                    pattern.chamberAt(point.x, point.y),
                    "$at: $point",
                )
            }
        }
    }

    @Test
    fun theCoverKeepsItsRoom() {
        for ((pattern, at) in patterns) {
            val cover =
                if (pattern.wide) pattern.coverWidth else pattern.labelTop - pattern.coverTop
            assertTrue(cover >= 90f - Near, "$at: $cover")
        }
    }

    @Test
    fun onlyAStageWiderThanTallPutsTheCoverBesideTheControls() {
        for ((pattern, at) in patterns) {
            assertEquals(pattern.width > pattern.height, pattern.wide, at)
        }
    }

    @Test
    fun theCutQuadsCoverTheStageOnce() {
        for ((pattern, at) in patterns) {
            val quads = pattern.quads
            var area = 0f
            for (o in quads.indices step QuadStride) {
                area +=
                    (quads[o + 1] - quads[o]) *
                        (quads[o + 4] - quads[o + 2] + quads[o + 5] - quads[o + 3]) / 2
            }
            assertEquals(pattern.width * pattern.height, area, 1f, at)
            var points = 0
            var agreeing = 0
            var y = .137f
            while (y < pattern.height) {
                var x = .191f
                while (x < pattern.width) {
                    var found = 0
                    var chamber = -1
                    for (o in quads.indices step QuadStride) {
                        if (x < quads[o] || x >= quads[o + 1]) continue
                        val t = (x - quads[o]) / (quads[o + 1] - quads[o])
                        val top = quads[o + 2] + (quads[o + 3] - quads[o + 2]) * t
                        val bottom = quads[o + 4] + (quads[o + 5] - quads[o + 4]) * t
                        if (y >= top && y < bottom) {
                            found++
                            chamber = quads[o + 6].toInt()
                        }
                    }
                    assertEquals(1, found, "$at: ($x, $y)")
                    points++
                    if (chamber == pattern.chamberAt(x, y)) agreeing++
                    x += 7.3f
                }
                y += 6.1f
            }
            assertTrue(agreeing >= points * .99f, "$at: $agreeing of $points in their chamber")
        }
    }

    @Test
    fun everyChamberIsCut() {
        for ((pattern, at) in patterns) {
            assertEquals(
                List(PufferChamberId.Count) { it },
                pattern.chambers.map { it.id },
                at,
            )
            val cut = (6 until pattern.quads.size step QuadStride).map { pattern.quads[it].toInt() }
            assertEquals((0 until PufferChamberId.Count).toSet(), cut.toSet(), at)
        }
    }

    @Test
    fun bothIconsHaveEighteenStitches() {
        assertEquals(18 * IconStride, PufferIcons.triangle.size)
        assertEquals(18 * IconStride, PufferIcons.bars.size)
        assertEquals(13 * IconStride, PufferIcons.next.size)
        assertEquals(2 * IconStride, PufferIcons.minus.size)
        assertEquals(4 * IconStride, PufferIcons.plus.size)
    }

    @Test
    fun theIconsAreSewnWhereTheMockSewsThem() {
        assertClose(floatArrayOf(-9.3146f, -17.4055f, .5358f), PufferIcons.triangle, 0)
        assertClose(floatArrayOf(-8.5f, -2.1111f, 1.5708f), PufferIcons.bars, 0)
        assertClose(floatArrayOf(13.2778f, -17f, 0f), PufferIcons.bars, 3)
        assertClose(floatArrayOf(-8.5f, -11.6667f, 1.5708f), PufferIcons.bars, 17)
    }

    // The counts and places the mock's own pattern() gives at 411 x 891 with the lab's rows.
    @Test
    fun thePatternIsTheMocksAtItsOwnSize() {
        val pattern = pufferPattern(411f, 891f)
        assertEquals(268, pattern.segments.size / 4)
        assertEquals(856, pattern.stitches.size / StitchStride)
        assertEquals(38, pattern.seekStitches.size / StitchStride)
        assertEquals(1923, pattern.quads.size / QuadStride)
        assertEquals(56f, pattern.coverTop, Near)
        assertEquals(525f, pattern.labelTop, Near)
        assertEquals(593f, pattern.seekTop, Near)
        assertEquals(641f, pattern.transportTop, Near)
        assertEquals(769f, pattern.volumeTop, Near)
        assertEquals(861f, pattern.hemTop, Near)
        assertEquals(Rect(55.5f, 536f, 355.5f, 582f), pattern.label)
        assertEquals(616.5f, pattern.seekY, Near)
        assertEquals(62f, pattern.seekStart, Near)
        assertEquals(349f, pattern.seekEnd, Near)
        assertEquals(205.5f, pattern.playX, Near)
        assertEquals(705f, pattern.playY, Near)
        assertEquals(71f, pattern.playRadius, Near)
        assertEquals(55.485f, pattern.sideWidth, Near)
        assertEquals(37.5038f, pattern.volumeStep, Near)
        assertEquals(1.25f, pattern.iconScale, Near)
    }

    @Test
    fun aShortStageTakesTheRowsInsteadOfTheCover() {
        val pattern = pufferPattern(320f, 480f, 2f)
        assertEquals(90f, pattern.labelTop - pattern.coverTop, Near)
        assertTrue(pattern.bounds(PufferControl.Volume).height >= 48f - Near)
        assertTrue(pattern.bounds(PufferControl.Previous).height >= 48f - Near)
    }

    @Test
    fun textGrowsTheLabelOnlySoFar() {
        assertEquals(46f, pufferPattern(411f, 891f, 1f).label.height, Near)
        assertEquals(68.2f, pufferPattern(411f, 891f, 1.6f).label.height, Near)
        assertEquals(68.2f, pufferPattern(411f, 891f, 2f).label.height, Near)
        assertEquals(51.55f, pufferPattern(891f, 340f, 2f).label.height, Near)
    }

    @Test
    fun aTouchFindsTheControlItIsOn() {
        for ((pattern, at) in patterns) {
            for (control in PufferControl.entries) {
                val centre = pattern.bounds(control).center
                assertEquals(control, pattern.controlAt(centre.x, centre.y), at)
            }
            val cover =
                if (pattern.wide) Offset(pattern.coverWidth / 2, pattern.height / 2)
                else Offset(pattern.width / 2, (pattern.coverTop + pattern.labelTop) / 2)
            assertNull(pattern.controlAt(cover.x, cover.y), at)
            val label = pattern.label.center
            assertNull(pattern.controlAt(label.x, label.y), at)
            assertNull(pattern.controlAt(-1f, pattern.height / 2), at)
        }
    }

    @Test
    fun theRoundPlayButtonTakesItsCornerOfTheRowsRoundIt() {
        val pattern = pufferPattern(411f, 891f)
        assertEquals(
            PufferControl.Play,
            pattern.controlAt(pattern.playX, pattern.transportTop - 4f),
        )
        assertEquals(
            PufferControl.Previous,
            pattern.controlAt(pattern.playX - pattern.playRadius - 1f, pattern.playY),
        )
        assertEquals(
            PufferControl.Next,
            pattern.controlAt(pattern.playX + pattern.playRadius + 1f, pattern.playY),
        )
    }

    @Test
    fun theVolumeAndSeekRowsReadFromEndToEnd() {
        val pattern = pufferPattern(411f, 891f)
        assertEquals(0f, pattern.volumeAt(pattern.sideWidth), Near)
        assertEquals(.5f, pattern.volumeAt(205.5f), Near)
        assertEquals(1f, pattern.volumeAt(400f), Near)
        assertEquals(0f, pattern.seekAt(0f), Near)
        assertEquals(.5f, pattern.seekAt(205.5f), Near)
        assertEquals(1f, pattern.seekAt(411f), Near)
    }

    private fun assertClose(expected: FloatArray, stitches: FloatArray, index: Int) {
        val at = index * IconStride
        val got = FloatArray(IconStride) { stitches[at + it] }
        assertTrue(
            expected.indices.all { abs(expected[it] - got[it]) < .001f },
            "stitch $index: ${got.toList()}",
        )
    }
}
