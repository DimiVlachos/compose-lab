package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.geometry.Offset
import kotlin.math.E
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Width = 411f
private const val Height = 803f
private const val Frame = 1f / 60f
private const val Finger = 1L
private const val Other = 2L

private val Authors =
    listOf("Rosa", "Hannah", "Priya", "Marcus", "Theo", "Sam", "Dana", "June", "June")

// The prototype's checks, driven through the state on a stage of the reference's size.
private class Rig(width: Float = Width, height: Float = Height, textHeight: Float = 20f) {
    val events = ArrayList<GlassEvent>()
    val state = RibbedGlassState(Authors) { events += it }
    private var millis = 0L
    private var owed = 0f
    private var at = Offset.Zero

    val stage =
        ribbedGlassLayout(width, height, GlassInsets(), state.saved) { _, _, _ -> textHeight }
            .also { state.layout = it }

    val lensY = stage.bar.top + 28f
    val grip = stage.grip

    val still: Boolean
        get() = !state.moving

    val window: GlassWindow
        get() = state.windows[0]

    val sounds: List<GlassSound>
        get() = events.filterIsInstance<GlassEvent.Sound>().map { it.sound }

    fun run(millis: Int, each: () -> Unit = {}) {
        owed += millis
        while (owed >= 1000 * Frame) {
            owed -= 1000 * Frame
            this.millis += 16
            state.step(Frame)
            each()
        }
    }

    fun until(limit: Int = 6000, done: () -> Boolean): Boolean {
        var left = limit
        while (!done() && left > 0) {
            run(17)
            left -= 17
        }
        return done()
    }

    fun rest() = assertTrue(until { still }, "the state comes to rest")

    fun down(x: Float, y: Float, id: Long = Finger) {
        at = Offset(x, y)
        state.down(id, at, millis)
    }

    fun move(x: Float, y: Float) {
        at = Offset(x, y)
        state.move(Finger, at, millis)
    }

    fun up() = state.up(Finger, at, millis)

    fun tap(x: Float, y: Float) {
        down(x, y)
        up()
    }

    fun tap(target: Offset) = tap(target.x, target.y)

    // Down, then [steps] even moves, a frame apart, the finger still down at the end.
    fun drag(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 5, over: Int = 5 * 16) {
        down(x0, y0)
        travel(x1, y1, steps, over)
    }

    fun travel(x1: Float, y1: Float, steps: Int, over: Int) {
        val from = at
        for (i in 1..steps) {
            run(over / steps)
            move(from.x + (x1 - from.x) * i / steps, from.y + (y1 - from.y) * i / steps)
        }
    }

    fun tabAt(i: Int) = Offset(state.lensX(i.toFloat()), lensY)

    fun more(photo: GlassShot): Offset {
        val page = stage.pages[state.tab.ordinal]
        val mark = page.marks.first { it.mark == GlassMark.More && it.photo == photo.ordinal }
        return mark.rect.center - Offset(0f, state.scroll(state.tab))
    }

    fun row(row: GlassRow): Offset =
        stage.rows[row.ordinal].center + Offset(stage.door.left, stage.door.top)

    fun openDoor() {
        tap(more(GlassShot.Citrus))
        rest()
    }
}

class RibbedGlassStateTest {
    @Test
    fun theFeedFollowsTheFinger() {
        val rig = Rig()

        rig.drag(Width / 2, Height * .7f, Width / 2, Height * .4f)

        assertEquals(Height * .3f * .8f, rig.state.scroll(GlassTab.Home), 12f)
    }

    @Test
    fun aLiftedFingerLetsTheFeedFlyOnAndStop() {
        val rig = Rig()
        rig.drag(Width / 2, Height * .7f, Width / 2, Height * .4f)
        val lifted = rig.state.scroll(GlassTab.Home)

        rig.up()
        rig.rest()

        assertTrue(rig.state.scroll(GlassTab.Home) > lifted + 100f)
    }

    @Test
    fun aPagePulledPastItsTopGivesLessAndSpringsBack() {
        val rig = Rig()

        rig.drag(200f, 300f, 200f, 500f)
        assertTrue(rig.state.scroll(GlassTab.Home) in -190f..-40f)
        rig.run(200)
        rig.up()
        rig.rest()

        assertEquals(0f, rig.state.scroll(GlassTab.Home))
    }

    @Test
    fun aSwipeTurnsThePage() {
        val rig = Rig()

        rig.drag(350f, 400f, 120f, 404f)
        rig.up()
        rig.rest()

        assertEquals(GlassTab.Explore, rig.state.tab)
        assertEquals(1f, rig.state.page)
        assertEquals(listOf(GlassSound.Tick), rig.sounds)
    }

    @Test
    fun theSpotFollowsAlongTheBarTurnsBackAndSettles() {
        val rig = Rig()

        rig.drag(rig.state.lensX(0f), rig.lensY, rig.state.lensX(2f), rig.lensY)
        assertTrue(rig.until { abs(rig.state.page - 2f) < .05f }, "${rig.state.page}")
        rig.move(rig.state.lensX(1f), rig.lensY)
        assertTrue(rig.until { abs(rig.state.page - 1f) < .05f }, "${rig.state.page}")
        rig.run(200)
        rig.up()
        rig.rest()

        assertEquals(GlassTab.Explore, rig.state.tab)
        assertEquals(1f, rig.state.page)
        assertTrue(GlassSound.Tick in rig.sounds)
    }

    @Test
    fun theSpotStretchesAsItMoves() {
        val rig = Rig()

        rig.tap(rig.tabAt(3))
        rig.run(150)

        assertTrue(rig.state.page - rig.state.trail > .2f)
        rig.rest()
        assertEquals(rig.state.page, rig.state.trail)
    }

    @Test
    fun aTabTappedMidTravelTurnsThePageRoundWithoutAJump() {
        val rig = Rig()
        // A critically damped spring over three pages is never faster than this.
        val step = (1.5f * 13f * 3f / E.toFloat()) * Frame
        var last = 0f
        val watch = {
            assertTrue(abs(rig.state.page - last) <= step, "jumped from $last to ${rig.state.page}")
            last = rig.state.page
        }

        rig.tap(rig.tabAt(3))
        while (rig.state.page <= 1.6f) rig.run(17, watch)
        val turned = rig.state.page
        rig.tap(rig.tabAt(0))
        rig.run(1500, watch)

        assertTrue(turned > 1.6f)
        rig.rest()
        assertEquals(0f, rig.state.page)
        assertEquals(GlassTab.Home, rig.state.tab)
    }

    @Test
    fun theTabYouAreOnTakesItsPageToTheTop() {
        val rig = Rig()
        rig.drag(200f, 600f, 200f, 300f)
        rig.run(200)
        rig.up()
        rig.rest()

        rig.tap(rig.tabAt(0))
        rig.rest()

        assertEquals(0f, rig.state.scroll(GlassTab.Home))
    }

    @Test
    fun theThreeDotsOpenTheDoorAndItsCrossClosesIt() {
        val rig = Rig()

        rig.openDoor()

        assertTrue(rig.state.doorOpen)
        assertEquals(1f, rig.state.door)
        assertEquals(GlassShot.Citrus.ordinal, rig.state.doorPhoto)

        val stage = rig.stage
        rig.tap(stage.close.center + Offset(stage.door.left, stage.door.top))
        rig.rest()

        assertEquals(0f, rig.state.door)
        assertEquals(listOf(GlassSound.Slide, GlassSound.Slide), rig.sounds)
    }

    @Test
    fun aTapBesideTheDoorClosesIt() {
        val rig = Rig()
        rig.openDoor()

        rig.tap(10f, 400f)

        assertFalse(rig.state.doorOpen)
    }

    @Test
    fun aHeldFingerMeltsAWindowAndTheRibsFormAgain() {
        val rig = Rig()
        rig.openDoor()

        rig.down(Width / 2, rig.stage.door.top + 150f)
        rig.run(200)
        assertTrue(rig.window.r < 30f, "only the small spot yet: ${rig.window.r}")
        assertFalse(GlassSound.Melt in rig.sounds)
        assertTrue(rig.until { rig.window.r > 80f }, "${rig.window.r}")
        assertEquals(GlassPart.Door, rig.window.part)
        assertEquals(rig.stage.door.top + 150f - 12f, rig.window.y)
        rig.up()
        rig.rest()

        assertEquals(0f, rig.window.r)
        assertEquals(1f, rig.state.door)
        assertTrue(GlassSound.Melt in rig.sounds)
    }

    @Test
    fun theWindowFollowsTheFingerWhereverItGoes() {
        val rig = Rig()
        rig.openDoor()
        rig.down(200f, 300f)
        rig.run(400)

        rig.travel(320f, 420f, 8, 160)

        assertEquals(320f, rig.window.x)
        assertEquals(408f, rig.window.y)
        assertEquals(1f, rig.state.door)
    }

    @Test
    fun aFingerGoingUpOrDownOpensTheWindowAtOnce() {
        val rig = Rig()
        rig.openDoor()

        rig.drag(200f, 300f, 201f, 320f)

        assertTrue(GlassSound.Melt in rig.sounds)
    }

    @Test
    fun aSlowPushFromAnywhereSlidesTheDoorAndOpensNoWindow() {
        val probe = Rig()
        val starts =
            listOf(
                Offset(46f, probe.grip),
                Offset(200f, 300f),
                Offset(120f, probe.row(GlassRow.Save).y),
                Offset(200f, probe.stage.door.top + 30f),
            )
        for (start in starts) {
            val rig = Rig()
            rig.openDoor()

            rig.down(start.x, start.y)
            rig.travel(start.x + 3f, start.y, 6, 240)
            rig.travel(start.x + 133f, start.y, 30, 900)

            assertTrue(rig.state.door < .75f, "from $start the door is at ${rig.state.door}")
            assertFalse(GlassSound.Melt in rig.sounds, "from $start")
        }
    }

    @Test
    fun aPressAtTheGripNeverOpensAWindowByWaiting() {
        val rig = Rig()
        rig.openDoor()

        rig.down(46f, rig.grip)
        rig.run(600)

        assertFalse(GlassSound.Melt in rig.sounds)
    }

    @Test
    fun theDoorFollowsTheFingerAndStaysIfLetGoEarly() {
        val rig = Rig()
        rig.openDoor()

        rig.drag(Width * .3f, rig.grip, Width * .5f, rig.grip)
        assertTrue(rig.state.door < 1f && rig.state.door > .7f, "${rig.state.door}")
        rig.run(120)
        rig.up()
        rig.rest()

        assertEquals(1f, rig.state.door)
        assertTrue(rig.state.doorOpen)
    }

    @Test
    fun aDoorPushedAwayCloses() {
        val rig = Rig()
        rig.openDoor()

        rig.drag(Width * .3f, rig.grip, Width * .9f, rig.grip)
        rig.up()
        rig.rest()

        assertEquals(0f, rig.state.door)
        assertFalse(rig.state.doorOpen)
    }

    @Test
    fun aDoorCaughtWhileItMovesGoesOnFromWhereItIs() {
        val rig = Rig()
        rig.openDoor()
        val step = (1.5f * 12f / E.toFloat()) * Frame
        rig.tap(10f, 400f)
        rig.run(100)
        val caught = rig.state.door
        assertTrue(caught > .3f && caught < .9f, "$caught")

        rig.down(Width - 60f, 300f)
        rig.move(Width - 70f, 300f)
        assertEquals(caught, rig.state.door)
        var last = caught
        rig.run(0)
        rig.travel(Width - 150f, 300f, 20, 400)
        assertTrue(rig.state.door > caught)
        rig.up()
        last = rig.state.door
        rig.run(1200) {
            assertTrue(abs(rig.state.door - last) <= step * 2f, "$last to ${rig.state.door}")
            last = rig.state.door
        }
        assertEquals(1f, rig.state.door)
    }

    @Test
    fun aTabChosenWithTheDoorOpenClosesIt() {
        val rig = Rig()
        rig.openDoor()

        rig.tap(rig.tabAt(2))
        rig.rest()

        assertEquals(GlassTab.Saved, rig.state.tab)
        assertEquals(0f, rig.state.door)
    }

    @Test
    fun saveAddsThePhotoAndTakesItOutAgain() {
        val rig = Rig()
        rig.openDoor()
        val before = rig.state.saved

        rig.tap(rig.row(GlassRow.Save))
        assertEquals(listOf(GlassShot.Citrus.ordinal) + before, rig.state.saved)
        assertTrue(GlassEvent.Chose(GlassRow.Save) in rig.events)
        rig.tap(rig.row(GlassRow.Save))

        assertEquals(before, rig.state.saved)
    }

    @Test
    fun theOtherRowsRemember() {
        val rig = Rig()
        rig.openDoor()
        val citrus = GlassShot.Citrus.ordinal

        rig.tap(rig.row(GlassRow.Copy))
        rig.tap(rig.row(GlassRow.Mute))
        rig.tap(rig.row(GlassRow.Report))

        assertEquals(citrus, rig.state.copied)
        assertTrue(rig.state.isMuted(citrus))
        assertTrue(citrus in rig.state.reported)
        rig.tap(rig.row(GlassRow.Mute))
        assertFalse(rig.state.isMuted(citrus))
    }

    @Test
    fun theHeartTogglesAndTicks() {
        val rig = Rig()
        val like =
            rig.stage.pages[0]
                .marks
                .first { it.mark == GlassMark.Like && it.photo == GlassShot.Citrus.ordinal }
                .rect
                .center

        rig.tap(like)
        assertTrue(GlassShot.Citrus.ordinal in rig.state.liked)
        rig.tap(like)

        assertFalse(GlassShot.Citrus.ordinal in rig.state.liked)
        assertEquals(listOf(GlassSound.Tick, GlassSound.Tick), rig.sounds)
    }

    @Test
    fun aHomePhotoOpensTheDoorOnlyWhenHeld() {
        val rig = Rig()

        rig.tap(200f, 300f)
        assertFalse(rig.state.doorOpen)
        rig.down(200f, 300f)
        rig.run(300)
        assertFalse(rig.state.doorOpen)
        rig.run(200)

        assertTrue(rig.state.doorOpen)
        assertEquals(GlassShot.Citrus.ordinal, rig.state.doorPhoto)
        rig.up()
        assertTrue(rig.state.doorOpen)
    }

    @Test
    fun aTapOpensAPhotoOnTheOtherPages() {
        val rig = Rig()
        rig.tap(rig.tabAt(1))
        rig.rest()

        rig.tap(100f, 200f)

        assertTrue(rig.state.doorOpen)
        assertEquals(GlassShot.Balloons.ordinal, rig.state.doorPhoto)
    }

    @Test
    fun aTapThatStopsAFlyingPageOpensNothing() {
        val rig = Rig()
        rig.tap(rig.tabAt(1))
        rig.rest()
        rig.drag(200f, 600f, 200f, 300f)
        rig.up()
        rig.run(50)
        val flying = rig.state.scroll(GlassTab.Explore)

        rig.tap(100f, 200f)
        rig.run(200)

        assertFalse(rig.state.doorOpen)
        assertEquals(flying, rig.state.scroll(GlassTab.Explore), 1f)
    }

    @Test
    fun aSecondFingerEndsTheFirstOnesDrag() {
        val rig = Rig()
        rig.openDoor()
        rig.drag(Width * .3f, rig.grip, Width * .4f, rig.grip)

        rig.down(200f, 200f, Other)
        rig.move(Width * .9f, rig.grip)
        rig.rest()

        assertEquals(1f, rig.state.door)
    }

    @Test
    fun cancellingAHeldWindowClosesIt() {
        val rig = Rig()
        rig.openDoor()
        rig.down(200f, 300f)
        rig.run(500)

        rig.state.cancel()
        rig.rest()

        assertEquals(0f, rig.window.r)
        assertEquals(1f, rig.state.door)
    }

    @Test
    fun cancellingAScrollLeavesThePageWhereItIs() {
        val rig = Rig()
        rig.drag(200f, 600f, 200f, 300f)
        val at = rig.state.scroll(GlassTab.Home)

        rig.state.cancel()
        rig.rest()

        assertEquals(at, rig.state.scroll(GlassTab.Home))
    }

    @Test
    fun cancellingASwipeSettlesOnTheNearerPage() {
        for ((x, tab) in listOf(280f to GlassTab.Home, 60f to GlassTab.Explore)) {
            val rig = Rig()
            rig.drag(350f, 400f, x, 400f)

            rig.state.cancel()
            rig.rest()

            assertEquals(tab, rig.state.tab, "swiped to $x")
            assertEquals(tab.ordinal.toFloat(), rig.state.page)
        }
    }

    @Test
    fun cancellingTheSpotSettlesOnTheNearestTab() {
        val rig = Rig()
        rig.drag(rig.state.lensX(0f), rig.lensY, rig.state.lensX(2.2f), rig.lensY)
        rig.run(600)

        rig.state.cancel()
        rig.rest()

        assertEquals(GlassTab.Saved, rig.state.tab)
    }

    @Test
    fun cancellingTheDoorSettlesByWhereItIs() {
        for ((x, open) in listOf(.5f to true, .85f to false)) {
            val rig = Rig()
            rig.openDoor()
            rig.drag(Width * .3f, rig.grip, Width * x, rig.grip)

            rig.state.cancel()
            rig.rest()

            assertEquals(open, rig.state.doorOpen, "pushed to $x")
        }
    }

    @Test
    fun aBackGesturePushesTheDoorAndCanBeTakenBack() {
        val rig = Rig()
        rig.openDoor()

        rig.state.backProgress(.4f)
        rig.run(200)
        assertEquals(.6f, rig.state.door, .001f)
        rig.state.backCancelled()
        rig.rest()
        assertEquals(1f, rig.state.door)

        rig.state.backProgress(.5f)
        rig.state.backCompleted()
        rig.rest()

        assertEquals(0f, rig.state.door)
        assertFalse(rig.state.doorOpen)
    }

    @Test
    fun withReducedMotionPageSpotAndDoorChangeInOneStep() {
        val rig = Rig()
        rig.state.reducedMotion = true

        rig.tap(rig.tabAt(2))
        rig.run(17)
        assertEquals(2f, rig.state.page)
        assertEquals(2f, rig.state.trail)

        rig.tap(rig.tabAt(0))
        rig.run(17)
        rig.tap(rig.more(GlassShot.Citrus))
        rig.run(17)
        assertEquals(1f, rig.state.door)

        rig.down(200f, 300f)
        rig.run(270)
        assertEquals(84f, rig.window.r)
        rig.up()
        rig.run(17)
        assertTrue(rig.still)
    }

    @Test
    fun withReducedMotionAFingerStillDragsTheDoor() {
        val rig = Rig()
        rig.state.reducedMotion = true
        rig.openDoor()

        rig.drag(Width * .3f, rig.grip, Width * .5f, rig.grip)

        assertTrue(rig.state.door < 1f && rig.state.door > .7f)
    }

    @Test
    fun itIsMovingOnlyWhileSomethingIs() {
        val rig = Rig()
        assertTrue(rig.still)

        rig.tap(rig.tabAt(1))
        assertFalse(rig.still)
        rig.rest()

        val page = rig.state.page
        rig.run(500)
        assertTrue(rig.still)
        assertEquals(page, rig.state.page)
    }

    @Test
    fun aDoorTooShortForItsWordsScrollsThemAndStillPeeks() {
        val rig = Rig(640f, 270f, textHeight = 60f)
        rig.tap(rig.tabAt(1))
        rig.rest()
        rig.tap(100f, 100f)
        rig.rest()
        val overflow = rig.stage.doorContent - rig.stage.door.height
        assertTrue(overflow > 0f)

        rig.drag(450f, 200f, 450f, 100f)
        rig.up()
        assertEquals(minOf(overflow, 100f), rig.state.doorScroll, 1f)
        assertFalse(GlassSound.Melt in rig.sounds)

        rig.down(450f, 150f)
        rig.run(500)
        assertTrue(GlassSound.Melt in rig.sounds)
    }

    @Test
    fun aShorterSavedPageKeepsItsScrollOnThePage() {
        val rig = Rig()
        rig.tap(rig.tabAt(2))
        rig.rest()
        rig.drag(200f, 600f, 200f, 100f)
        rig.run(200)
        rig.up()
        rig.rest()

        rig.state.layout =
            ribbedGlassLayout(Width, Height, GlassInsets(), emptyList()) { _, _, _ -> 20f }

        assertEquals(0f, rig.state.scroll(GlassTab.Saved))
    }

    @Test
    fun aPagePulledPastItsFootComesToRestThereAtAnyFrameRate() {
        for (rate in listOf(60, 90, 120)) {
            for (past in listOf(40f, 90f, 163f, 300f)) {
                val rig = Rig()
                val page = rig.stage.pages[GlassTab.Home.ordinal]
                assertTrue(page.height > 2500f, "${page.height}")
                val end = page.height - Height
                rig.state.scrollBy(end - 20f)
                rig.run(3000)
                rig.drag(200f, 600f, 200f, 600f - past)
                rig.run(200)
                rig.up()

                var steps = 0
                while (rig.state.moving && steps < 5 * rate) {
                    rig.state.step(1f / rate)
                    steps++
                }

                val where = "$past past at $rate Hz"
                assertTrue(rig.still, "$where: still moving at ${rig.state.scroll(GlassTab.Home)}")
                assertEquals(end, rig.state.scroll(GlassTab.Home), where)
            }
        }
    }

    @Test
    fun goingBackWhileTheDoorIsDraggedClosesItWhateverTheFingerDoesNext() {
        val rig = Rig()
        rig.openDoor()
        rig.drag(Width * .3f, rig.grip, Width * .4f, rig.grip)

        rig.state.backCompleted()
        rig.move(Width * .35f, rig.grip)
        rig.up()
        rig.rest()

        assertFalse(rig.state.doorOpen)
        assertEquals(0f, rig.state.door)
    }

    @Test
    fun aBackGestureTakesTheDoorFromTheFingerThatDragsIt() {
        val rig = Rig()
        rig.openDoor()
        rig.drag(Width * .3f, rig.grip, Width * .5f, rig.grip)
        val dragged = rig.state.door

        rig.state.backProgress(0f)
        rig.move(Width * .9f, rig.grip)
        rig.run(100)
        assertEquals(dragged, rig.state.door, .001f)
        rig.up()
        rig.state.backCancelled()
        rig.rest()

        assertTrue(rig.state.doorOpen)
        assertEquals(1f, rig.state.door)
    }

    @Test
    fun goingBackWhileAFingerRestsOnARowChoosesNothing() {
        val rig = Rig()
        rig.openDoor()
        val saved = rig.state.saved
        val row = rig.row(GlassRow.Save)
        rig.down(row.x, row.y)

        rig.state.backCompleted()
        rig.up()
        rig.rest()

        assertEquals(saved, rig.state.saved)
        assertEquals(0f, rig.state.door)
        assertEquals(0f, rig.window.r)
    }

    @Test
    fun aBackGestureOnAMovingDoorGoesOnFromWhereItIs() {
        val rig = Rig()
        rig.tap(rig.more(GlassShot.Citrus))
        rig.run(100)
        val met = rig.state.door
        assertTrue(met in .2f..(.8f), "$met")

        rig.state.backProgress(0f)
        assertEquals(met, rig.state.door)
        rig.run(50)
        rig.state.backProgress(.25f)
        assertEquals(met * .75f, rig.state.door, .001f)
        rig.state.backProgress(1f)
        assertEquals(0f, rig.state.door)
    }

    @Test
    fun aPageCaughtPastItsEndDoesNotJump() {
        for (foot in listOf(false, true)) {
            val rig = Rig()
            val way = if (foot) -1f else 1f
            if (foot) {
                rig.state.scrollBy(10_000f)
                rig.run(3000)
            }
            rig.drag(200f, 400f, 200f, 400f + way * 300f)
            rig.run(200)
            rig.up()
            rig.run(50)

            rig.down(200f, 400f)
            rig.run(50)
            var last = rig.state.scroll(GlassTab.Home)
            for (i in 1..20) {
                rig.move(200f, 400f + way * 4f * i)
                val at = rig.state.scroll(GlassTab.Home)
                assertTrue(abs(at - last) <= 4f, "foot $foot: $last to $at")
                last = at
            }
        }
    }

    @Test
    fun aPageCaughtPastTheLastOneDoesNotJumpSideways() {
        for (last in listOf(false, true)) {
            val rig = Rig()
            val way = if (last) -1f else 1f
            if (last) {
                rig.tap(rig.tabAt(3))
                rig.rest()
            }
            rig.drag(200f, 400f, 200f + way * 200f, 400f)
            rig.run(200)
            rig.up()
            rig.run(50)

            rig.down(200f, 400f)
            var before = rig.state.page
            for (i in 1..20) {
                rig.move(200f + way * 4f * i, 400f)
                val page = rig.state.page
                assertTrue(abs(page - before) * Width <= 4f, "last $last: $before to $page")
                before = page
            }
        }
    }

    @Test
    fun aPageSentPastANewLayoutsEndStopsAtIt() {
        val rig = Rig()
        rig.tap(rig.tabAt(2))
        rig.rest()
        rig.state.scrollBy(10_000f)
        rig.run(50)

        rig.state.layout =
            ribbedGlassLayout(Width, Height, GlassInsets(), rig.state.saved.take(3)) { _, _, _ ->
                0f
            }
        rig.rest()

        val page = rig.state.layout!!.pages[GlassTab.Saved.ordinal]
        assertEquals(page.height - Height, rig.state.scroll(GlassTab.Saved))
    }

    @Test
    fun theTabYouAreOnClosesTheDoorToo() {
        val rig = Rig()
        rig.drag(200f, 600f, 200f, 560f)
        rig.run(200)
        rig.up()
        rig.rest()
        rig.openDoor()
        assertTrue(rig.state.scroll(GlassTab.Home) > 20f)

        rig.tap(rig.tabAt(0))
        rig.rest()

        assertFalse(rig.state.doorOpen)
        assertEquals(0f, rig.state.door)
        assertEquals(0f, rig.state.scroll(GlassTab.Home))
    }

    @Test
    fun aDoorOverTheTabBarIsWhatAFingerThereTouches() {
        val rig = Rig(Width, 230f)
        rig.state.openDoor(GlassShot.Citrus.ordinal)
        rig.rest()
        assertTrue(rig.stage.doorOverBars && rig.stage.door.overlaps(rig.stage.bar))

        rig.tap(rig.tabAt(2))
        rig.rest()

        assertEquals(GlassTab.Home, rig.state.tab)
        assertTrue(rig.state.doorOpen)
    }
}
