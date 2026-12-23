package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PinholeRoomGeometryTest {
    private class Stage(
        val name: String,
        val width: Float,
        val height: Float,
        val headerBottom: Float,
        val wide: Boolean = false,
        val bottomInset: Float = 0f,
    ) {
        val layout = PinholeLayout(width, height, bottomInset, headerBottom, wide)
    }

    private val stages =
        listOf(
            Stage("427x759", 427f, 759f, 108f),
            Stage("411x800", 411f, 800f, 108f),
            Stage("360x640", 360f, 640f, 126f),
            Stage("360x640, font scale 2", 360f, 640f, 330f),
            Stage("411x800 with a 48 dp bar", 411f, 800f, 108f, bottomInset = 48f),
            Stage("427x816", 427f, 816f, 108f),
            Stage("780x270 wide", 780f, 270f, 126f, wide = true),
        )

    @Test
    fun thePictureHangsUpsideDownUntilItTurnsUpright() {
        val layout = stages.first().layout
        assertEquals(PI.toFloat(), layout.room(2.5f).turn, 1e-4f)
        assertEquals(0f, layout.room(PinholeTimeline.End).turn, 1e-4f)
    }

    @Test
    fun theTurnAndTheGrowthNeverJump() {
        for (stage in stages) {
            var previous = stage.layout.room(0f)
            var turn = 0f
            var move = 0f
            var tau = 0f
            while (tau <= PinholeTimeline.End) {
                val room = stage.layout.room(tau)
                turn = max(turn, abs(room.turn - previous.turn))
                move =
                    maxOf(
                        move,
                        abs(room.wall.width - previous.wall.width),
                        abs(room.wall.height - previous.wall.height),
                    )
                move = max(move, abs(room.clip.top - previous.clip.top))
                previous = room
                tau += .005f
            }
            assertTrue(turn < .02f, "${stage.name}: $turn rad per 5 ms")
            assertTrue(move < 4f, "${stage.name}: $move dp per 5 ms")
        }
    }

    @Test
    fun theRoomGrowsOverTheWholeStage() {
        for (stage in stages) {
            val room = stage.layout.room(PinholeTimeline.End)
            assertEquals(Rect(0f, 0f, stage.width, stage.height), room.clip, stage.name)
            assertEquals(0f, room.radius, stage.name)
            assertEquals(1f, room.scale, 1e-5f, stage.name)
            assertTrue(room.plank >= stage.height, stage.name)
        }
    }

    @Test
    fun theHolesGripStaysClearOfTheSides() {
        for (stage in stages) {
            val hole = stage.layout.hole
            val left = hole.x - PinholeSizes.Grip
            val right = hole.x + PinholeSizes.Slide + PinholeSizes.Cover
            assertTrue(left >= 40f, "${stage.name}: $left")
            assertTrue(right <= stage.width - 40f, "${stage.name}: $right")
            assertTrue(hole.y + PinholeSizes.Grip < stage.height, stage.name)
        }
    }

    @Test
    fun theButtonsAreTallEnoughToPress() {
        for (stage in stages) {
            val layout = stage.layout
            assertTrue(layout.notNow.height >= 44f, stage.name)
            assertTrue(layout.action.height >= 44f, stage.name)
            assertTrue(layout.action.width >= 44f, stage.name)
        }
    }

    @Test
    fun nothingOverlaps() {
        for (stage in stages) {
            val layout = stage.layout
            val name = stage.name
            val words = Rect(16f, 0f, 16f + layout.wordsWidth, stage.headerBottom)
            val hole = layout.hole
            val ring =
                Rect(
                    hole.x - PinholeSizes.Ring,
                    hole.y - PinholeSizes.Ring,
                    hole.x + PinholeSizes.Ring,
                    hole.y + PinholeSizes.Ring,
                )
            val screen = Rect(0f, 0f, stage.width, stage.height - stage.bottomInset)
            for ((part, rect) in
                listOf(
                    "room" to layout.card,
                    "Not now" to layout.notNow,
                    "action" to layout.action,
                )) {
                assertFalse(words.overlaps(rect), "$name: the words and $part")
                assertTrue(screen.holds(rect), "$name: $part is off the stage: $rect")
            }
            assertFalse(layout.card.overlaps(layout.notNow), "$name: room and Not now")
            assertFalse(layout.card.overlaps(layout.action), "$name: room and action")
            assertFalse(layout.notNow.overlaps(layout.action), "$name: the two buttons")
            assertTrue(layout.card.holds(layout.wall), "$name: ${layout.wall} in ${layout.card}")
            assertTrue(layout.wall.height > 40f, "$name: a wall ${layout.wall.height} tall")
            assertTrue(layout.wall.bottom <= hole.y - PinholeSizes.PlankAbove, "$name: the board")
            assertTrue(layout.card.holds(ring), "$name: the hole")
            assertFalse(ring.overlaps(layout.action), "$name: the hole and the button")
            assertFalse(ring.overlaps(layout.result), "$name: the hole and the result")
        }
    }

    @Test
    fun theRecentFindsNeedATallStageAndARoomThatStaysTall() {
        assertFalse(PinholeLayout(427f, 760f, 0f, 108f, false).finds)
        val tall = PinholeLayout(427f, 816f, 0f, 108f, false)
        assertTrue(tall.finds)
        assertEquals(224f, tall.card.top)
        assertEquals(486f, tall.card.height)
        assertFalse(PinholeLayout(427f, 816f, 0f, 260f, false).finds)
    }

    @Test
    fun aNavigationBarBeyondTheFootLiftsTheControls() {
        val without = PinholeLayout(427f, 816f, 24f, 108f, false)
        val with = PinholeLayout(427f, 816f, 60f, 108f, false)
        assertEquals(without.hole.y - 16f, with.hole.y)
        assertEquals(without.action.top - 16f, with.action.top)
        assertEquals(without.card.bottom - 16f, with.card.bottom)
    }

    @Test
    fun atTheUsualTextSizeTheCardsLinesStayWhereTheyAre() {
        val lines = pinholeCardLines(18f, 15f, 15f, 12f)
        assertEquals(29f, lines.title)
        assertEquals(48f, lines.detail)
        assertEquals(PinholeSizes.Result, lines.height)
    }

    @Test
    fun largerTextKeepsBothLinesInsideTheCard() {
        val lines = pinholeCardLines(36f, 30f, 30f, 24f)
        assertTrue(lines.title - 30f >= 0f)
        assertTrue(lines.detail - 24f >= lines.title + 6f, "the lines overlap")
        assertTrue(lines.height >= lines.detail + 6f, "the detail runs out of the card")
    }

    @Test
    fun aTallerCardPushesTheHoleAndTheRoomUpWithIt() {
        val usual = PinholeLayout(360f, 640f, 0f, 126f, false)
        val tall =
            PinholeLayout(360f, 640f, 0f, 126f, false, lines = PinholeCardLines(height = 96f))
        assertEquals(usual.result.bottom, tall.result.bottom)
        assertEquals(usual.hole.y - 30f, tall.hole.y)
        assertEquals(usual.card.bottom - 30f, tall.card.bottom)
        assertTrue(tall.result.top >= tall.hole.y + PinholeSizes.Ring)
    }

    @Test
    fun theRoomKeepsItsHeightUnderAnyWords() {
        for (stage in stages) {
            val limit =
                PinholeLayout.headerRoom(
                    stage.height,
                    stage.bottomInset,
                    stage.wide,
                    PinholeCardLines(),
                )
            val layout =
                PinholeLayout(stage.width, stage.height, stage.bottomInset, 2000f, stage.wide)
            if (stage.wide) {
                assertTrue(limit <= layout.notNow.top, stage.name)
            } else {
                assertEquals(PinholeSizes.MinRoom, layout.card.height, stage.name)
                assertTrue(limit <= layout.card.top, stage.name)
            }
        }
    }

    @Test
    fun theSecondLineBesideTheHoleOnlyMovesDownForTallText() {
        assertEquals(15f, pinholeLabelGap(15f, 12f, 11f))
        assertEquals(30f, pinholeLabelGap(30f, 24f, 24f))
    }

    private fun Rect.holds(other: Rect) =
        other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom
}
