package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SunPrintLayoutTest {
    private val stages =
        listOf(SunPrintStage(427f, 760f), SunPrintStage(320f, 600f), SunPrintStage(760f, 270f))

    private fun block(index: Int): SheetBlock {
        val m = TestMessages[index - 1]
        val fern = m.picture != null
        val size = if (fern) BlockSize(264f, 200f) else TestSizes[index - 1]
        return SheetBlock(index, size.width, size.height, fern, m.mine)
    }

    private fun bounds(b: SheetBlock, p: Placed): FloatArray {
        val w = b.width * p.scale
        val h = b.height * p.scale
        val c = abs(cos(p.rotation))
        val s = abs(sin(p.rotation))
        val across = (w * c + h * s) / 2f
        val down = (w * s + h * c) / 2f
        return floatArrayOf(p.x - across, p.y - down, p.x + across, p.y + down)
    }

    @Test
    fun placedMessagesNeverOverlapAndStayInsideTheCoat() {
        val sets =
            listOf(
                listOf(5),
                listOf(3),
                listOf(5, 6),
                listOf(3, 5, 6),
                listOf(1, 2, 4, 5),
                listOf(1, 2, 3, 4, 5),
                listOf(1, 2, 4, 5, 6, 7),
                listOf(1, 2, 3, 4, 5, 6, 7),
            )
        for (stage in stages) {
            for (set in sets) {
                val blocks = set.map { block(it) }
                val placed = compose(stage, blocks)
                assertEquals(set.size, placed.size)
                val boxes = blocks.map { bounds(it, placed.getValue(it.index)) }
                for ((i, a) in boxes.withIndex()) {
                    val where = "$set on $stage: $i at ${a.toList()}"
                    assertTrue(a[0] >= 18f && a[2] <= stage.paperWidth - 18f, where)
                    assertTrue(a[1] >= 20f && a[3] <= stage.paperHeight - 20f, where)
                    for (b in boxes.drop(i + 1)) {
                        assertFalse(
                            a[0] + 1f < b[2] &&
                                b[0] + 1f < a[2] &&
                                a[1] + 1f < b[3] &&
                                b[1] + 1f < a[3],
                            "$where overlaps ${b.toList()}",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun aSheetTakesNoMoreOnceTheWordsWouldPrintUnderTheFloor() {
        val stage = SunPrintStage(427f, 760f)
        // 76 dp of the paper is margin, and 9 dp lies between five messages or more.
        val down = stage.paperHeight - 76f - 9f * 4
        fun five(total: Float) = List(5) { SheetBlock(it + 1, 100f, total / 5f, false, false) }
        val most = down * 15.5f / 10.8f

        assertTrue(fits(stage, five(most - 1f)))
        assertFalse(fits(stage, five(most + 1f)))
        assertTrue(fits(stage, listOf(block(3))), "the fern alone always fits")
    }

    @Test
    fun theWideStageLaysTheWordsBesideTheFern() {
        val stage = SunPrintStage(760f, 270f)
        val placed = compose(stage, listOf(block(3), block(5), block(6)))

        assertTrue(placed.getValue(3).x < placed.getValue(5).x)
        assertTrue(placed.getValue(3).x < placed.getValue(6).x)
        assertTrue(placed.getValue(5).y < placed.getValue(6).y)
        assertTrue(stage.paperWidth <= stage.width - 132f, "the buttons have their own column")
    }

    @Test
    fun theTallStageKeepsThePrototypesHeightsWithRoomUnderTheBar() {
        val stage = SunPrintStage(427f, 800f)

        assertEquals(58f, stage.head)
        assertEquals(114f, stage.sky)
        assertEquals(64f, stage.printHead)
        assertEquals(602f, stage.paperHeight)
        assertEquals(89f, stage.sunAt(0f).y)
        assertEquals(71f, stage.sunAt(.5f).y, .01f)
        assertEquals(56f, stage.sunAt(0f).x)
        assertEquals(26f, sunPose(stage, sun = 0f, laid = 0f, card = 0f, nudge = 0f).y)
    }

    @Test
    fun theChatStandsOnTheBarWithTheFernAsBigAsThereIsRoomFor() {
        val tall = placeChat(SunPrintStage(427f, 800f), TestLabel, TestSizes, 2)
        val short = placeChat(SunPrintStage(320f, 600f), TestLabel, TestSizes, 2)

        assertEquals(800f - 84f - 12f - TestSizes.last().height / 2f, tall.rows.last())
        assertTrue(tall.fern.height > short.fern.height)
        assertEquals(600f * .255f, short.fern.height, .01f)
        assertTrue(short.overflow > 0f)
    }
}
