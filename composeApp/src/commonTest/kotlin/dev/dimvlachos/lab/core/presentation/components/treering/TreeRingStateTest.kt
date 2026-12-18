package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TreeRingStateTest {
    private val counts =
        intArrayOf(
            24,
            18,
            46,
            63,
            120,
            186,
            142,
            88,
            52,
            97,
            70,
            131,
            40,
            22,
            75,
            58,
            104,
            205,
            160,
            66,
            49,
            112,
            83,
            31,
        )
    private val events = mutableListOf<TreeRingEvent>()

    // A 360 × 744 dp stage with the chat between a 62 dp bar and a 55 dp composer, reading
    // September 2026, with four bubbles on screen.
    private fun rings(reduced: Boolean = false): TreeRingState {
        val months = counts.mapIndexed { i, c ->
            MonthRing(2025 + i / 12, i % 12 + 1, c, 1, Color.Gray)
        }
        val s = TreeRingState(months)
        s.reducedMotion = reduced
        s.onEvent = { events += it }
        s.layout(360f, 744f, chatTop = 62f, chatH = 627f)
        s.topMonth = { 20 }
        s.bubbles = {
            listOf(
                BubbleBox(1, 20, 12f, 120f, 220f, 54f),
                BubbleBox(2, 20, 140f, 180f, 208f, 36f),
                BubbleBox(3, 21, 12f, 400f, 180f, 36f),
                BubbleBox(4, 21, 176f, 600f, 172f, 140f),
            )
        }
        return s
    }

    private fun TreeRingState.run(seconds: Float, each: (TreeRingState) -> Unit = {}) {
        var t = 0f
        while (t < seconds) {
            step(1f / 60f)
            each(this)
            t += 1f / 60f
        }
    }

    private fun TreeRingState.open() {
        calendar()
        run(4f)
        assertEquals(TreeRingPhase.Slice, phase)
    }

    private fun TreeRingState.tap(x: Float, y: Float) {
        pointerDown(x, y)
        step(.05f)
        pointerUp(x, y)
    }

    private fun TreeRingState.drag(from: Int, to: Int) {
        val a = slice!!.ringPoint(from, .4f)
        pointerDown(a.x, a.y)
        for (i in 1..6) {
            val m = from + (to - from) * i / 6
            val p = slice!!.ringPoint(m, .4f + i * .01f)
            step(1f / 60f)
            pointerMove(p.x, p.y)
        }
        val b = slice!!.ringPoint(to, .46f)
        pointerUp(b.x, b.y)
    }

    @Test
    fun theCalendarGrowsTheSliceOverTime() {
        val s = rings()
        s.calendar()
        assertEquals(TreeRingPhase.Growing, s.phase)
        assertEquals(20, s.entry)
        assertEquals(20, s.sel)
        assertEquals(listOf(1, 2, 3, 4), s.flock.map { it.id })
        s.run(1f)
        assertTrue(s.p > .2f && s.p < .8f, "${s.p}")
        s.run(3f)
        assertEquals(TreeRingPhase.Slice, s.phase)
        assertEquals(1f, s.p)
        assertTrue(s.flock.isEmpty())
        assertTrue(TreeRingEvent.Opened(20) in events)
    }

    @Test
    fun tappingARingUngrowsBackToTheChatAtThatMonth() {
        val s = rings()
        s.open()
        val at = s.slice!!.ringPoint(9, 1.1f)
        s.tap(at.x, at.y)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        assertEquals(9, s.scroll?.month)
        s.recapture()
        assertTrue(s.flock.isNotEmpty())
        s.run(4f)
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertEquals(0f, s.p)
        assertTrue(s.flock.isEmpty())
        assertTrue(TreeRingEvent.Jumped(9) in events)
        assertTrue(s.glow(9) > 0f)
    }

    @Test
    fun backTapOutsideAndTheCalendarGoBackToWhereYouWereReading() {
        val ways: List<(TreeRingState) -> Unit> =
            listOf(
                { it.backButton() },
                { it.tap(24f, 62f + 627f - 16f) },
                { it.calendar() },
                { it.escape() },
            )
        for ((i, way) in ways.withIndex()) {
            val s = rings()
            s.open()
            s.drag(14, 17)
            assertEquals(17, s.sel, "way $i")
            assertEquals(TreeRingPhase.Slice, s.phase, "way $i")
            way(s)
            assertEquals(TreeRingPhase.Ungrowing, s.phase, "way $i")
            assertEquals(20, s.scroll?.month, "way $i")
            s.run(4f)
            assertEquals(TreeRingPhase.Chat, s.phase, "way $i")
        }
    }

    @Test
    fun aDragThatStartsOutsideStillScrubs() {
        val s = rings()
        s.open()
        s.pointerDown(24f, 62f + 627f - 16f)
        val to = s.slice!!.ringPoint(6, 2.2f)
        for (i in 1..8) {
            s.step(1f / 60f)
            s.pointerMove(24f + (to.x - 24f) * i / 8, 673f + (to.y - 673f) * i / 8)
        }
        s.pointerUp(to.x, to.y)
        assertEquals(TreeRingPhase.Slice, s.phase)
        assertEquals(6, s.sel)
    }

    @Test
    fun aPinchOnTheChatDoesNothing() {
        val s = rings()
        s.pinchStart()
        for (i in 1..5) {
            s.step(1f / 60f)
            s.pinch(1f - i * .1f)
        }
        s.pinchEnd()
        s.run(1f)
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertEquals(0f, s.p)
        assertTrue(s.flock.isEmpty())
    }

    @Test
    fun aPinchOutOnTheSliceClosesAtThePickedMonth() {
        val s = rings()
        s.open()
        s.drag(14, 17)
        s.pinchStart()
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        assertEquals(17, s.scroll?.month)
        for (i in 1..5) {
            s.step(1f / 60f)
            s.pinch(1f + i * .08f)
        }
        val released = s.p
        assertTrue(released < .7f, "$released")
        s.pinchEnd()
        s.step(1f / 60f)
        assertTrue(s.p < released, "carries on at the fingers' speed")
        s.run(3f)
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertTrue(TreeRingEvent.Jumped(17) in events)
    }

    @Test
    fun aSmallPinchOutSpringsBackOpen() {
        val s = rings()
        s.open()
        s.pinchStart()
        for (i in 1..3) {
            s.run(.1f)
            s.pinch(1f + i * .02f)
        }
        s.pinchEnd()
        s.run(2f)
        assertEquals(TreeRingPhase.Slice, s.phase)
        assertEquals(1f, s.p)
    }

    private fun steps(ps: List<Float>) = ps.zipWithNext { a, b -> abs(b - a) }

    @Test
    fun turningAroundMidGrowthKeepsTheProgressContinuous() {
        val s = rings()
        val ps = mutableListOf<Float>()
        s.calendar()
        s.run(1f) { ps += it.p }
        val turn = ps.size
        s.calendar()
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        s.run(4f) { ps += it.p }
        assertEquals(TreeRingPhase.Chat, s.phase)
        val d = steps(ps)
        val peak = d.take(turn - 1).max()
        for (i in turn - 2 until turn + 10) assertTrue(d[i] <= peak + 1e-4f, "frame $i: ${d[i]}")
        assertTrue(ps.drop(turn).max() <= ps[turn - 1] + .05f, "it turns, not restarts")
    }

    @Test
    fun aTapMidGrowthTurnsItAroundAndATapMidUngrowthReopens() {
        val s = rings()
        s.calendar()
        s.run(.8f)
        s.tap(180f, 400f)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        s.run(.3f)
        val p = s.p
        s.calendar()
        assertEquals(TreeRingPhase.Growing, s.phase)
        s.step(1f / 60f)
        assertTrue(abs(s.p - p) < .02f)
        s.run(4f)
        assertEquals(TreeRingPhase.Slice, s.phase)
    }

    @Test
    fun aCancelledBackSwipeFollowsItsProgressThenSpringsBackOpen() {
        val s = rings()
        s.open()
        s.backProgress(.3f)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        assertEquals(20, s.scroll?.month)
        assertEquals(.7f, s.p, 1e-4f)
        val ps = mutableListOf(s.p)
        for (f in listOf(.4f, .5f, .6f)) {
            s.step(1f / 60f)
            s.backProgress(f)
            ps += s.p
        }
        assertEquals(.4f, s.p, 1e-4f)
        s.backCancelled()
        s.run(2f) { ps += it.p }
        assertEquals(TreeRingPhase.Slice, s.phase)
        assertEquals(1f, s.p)
        val d = steps(ps)
        val peak = d.take(3).max()
        assertTrue(d.drop(3).all { it <= peak + 1e-4f }, "no jump at the cancel: $d")
    }

    @Test
    fun aCompletedBackSwipeFinishesTheUngrowFromWhereItIs() {
        val s = rings()
        s.open()
        s.backProgress(.2f)
        s.step(1f / 60f)
        s.backProgress(.4f)
        assertEquals(.6f, s.p, 1e-4f)
        s.backCompleted()
        var highest = 0f
        s.run(3f) { highest = maxOf(highest, it.p) }
        assertTrue(highest <= .6f + .02f, "no restart from 1: $highest")
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertTrue(TreeRingEvent.Jumped(20) in events)
    }

    @Test
    fun theSliceShrinksAndNeverFadesAsItUngrows() {
        val s = rings()
        s.open()
        s.backButton()
        var last = s.growth()
        var frames = 0
        s.run(3f) {
            if (it.phase == TreeRingPhase.Ungrowing) {
                val g = it.growth()
                assertTrue(g <= last + 1e-5f, "it shrinks")
                if (g > .04f) assertEquals(1f, it.sliceAlpha(), "opaque at growth $g")
                last = g
                frames++
            }
        }
        assertTrue(frames > 60)
        assertEquals(TreeRingPhase.Chat, s.phase)
    }

    @Test
    fun theArrowsStepTheMonthsEnterJumpsAndEscapeCloses() {
        val s = rings()
        s.open()
        s.key(-1)
        s.key(-1)
        assertEquals(18, s.sel)
        assertTrue(events.any { it is TreeRingEvent.Picked && it.month == 18 })
        s.key(1)
        assertEquals(19, s.sel)
        s.enterKey()
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        assertEquals(19, s.scroll?.month)
        s.run(4f)
        s.topMonth = { 19 }
        s.open()
        repeat(30) { s.key(1) }
        assertEquals(23, s.sel)
        s.escape()
        assertEquals(19, s.scroll?.month, "the month you were reading")
    }

    @Test
    fun withReducedMotionTheChatAndSliceCrossFade() {
        val s = rings(reduced = true)
        s.calendar()
        assertTrue(s.flock.isEmpty())
        s.step(.15f)
        assertEquals(1f, s.growth())
        assertTrue(s.sliceAlpha() > 0f && s.sliceAlpha() < 1f, "${s.sliceAlpha()}")
        s.run(.5f)
        assertEquals(TreeRingPhase.Slice, s.phase)
        s.backButton()
        assertTrue(s.flock.isEmpty())
        s.step(.15f)
        assertTrue(s.sliceAlpha() < 1f)
        s.run(.5f)
        assertEquals(TreeRingPhase.Chat, s.phase)
    }

    @Test
    fun theLabelGlidesToTheFingerInsteadOfJumping() {
        val s = rings()
        s.open()
        val target = s.slice!!.ringPoint(5, 2.4f)
        s.pointerDown(target.x, target.y)
        assertEquals(5, s.sel)
        s.step(1f / 60f)
        val r = s.slice!!.ringMid(5)
        assertTrue(abs(s.labelR - r) > 2f, "still on its way: ${s.labelR} to $r")
        s.run(1.5f)
        assertEquals(r, s.labelR, .1f)
        val at = s.labelPoint()
        assertNotNull(at)
        assertEquals(s.slice!!.cx + cos(2.4f) * r * warp(2.4f), at.x, 1f)
        assertEquals(s.slice!!.cy + sin(2.4f) * r * warp(2.4f), at.y, 1f)
    }

    private fun bare(): TreeRingState =
        TreeRingState(
            counts.mapIndexed { i, c -> MonthRing(2025 + i / 12, i % 12 + 1, c, 1, Color.Gray) },
        )

    @Test
    fun aShortStageStillGetsASliceOfAtLeast64Dp() {
        val s = bare()
        s.layout(300f, 320f, chatTop = 62f, chatH = 203f)
        assertEquals(64f, s.slice!!.r)
        s.layout(200f, 200f, chatTop = 62f, chatH = 83f)
        assertEquals(41.5f, s.slice!!.r)
    }

    @Test
    fun aVeryShortBandKeepsTheSliceInsideIt() {
        val s = bare()
        s.layout(200f, 200f, chatTop = 62f, chatH = 83f)
        val sl = s.slice!!
        assertTrue(sl.cy - sl.r >= 62f - 1e-3f, "top ${sl.cy - sl.r}")
        assertTrue(sl.cy + sl.r <= 62f + 83f + 1e-3f, "bottom ${sl.cy + sl.r}")
    }

    @Test
    fun aStageWithNoRoomForTheChatBuildsNoSlice() {
        val s = bare()
        s.layout(200f, 100f, chatTop = 62f, chatH = -17f)
        assertEquals(null, s.slice)
    }

    // The chat's frame loop sleeps while the state is settled, so no time passes then.
    private fun TreeRingState.frame() {
        if (!settled) step(1f / 60f)
    }

    private fun TreeRingState.rest() {
        run(6f)
        assertTrue(settled)
    }

    @Test
    fun aBackSwipeFromRestLetsGoAtItsOwnSpeed() {
        val s = rings()
        s.open()
        s.rest()
        var f = 0f
        repeat(10) {
            f += .03f
            s.frame()
            s.backProgress(f)
        }
        val released = s.p
        s.backCompleted()
        s.frame()
        assertTrue(released - s.p > .01f, "carries on: ${released - s.p}")
    }

    @Test
    fun aPinchFromRestLetsGoAtItsOwnSpeed() {
        val s = rings()
        s.open()
        s.rest()
        s.pinchStart()
        for (i in 1..10) {
            s.frame()
            s.pinch(1f + i * .03f)
        }
        val released = s.p
        s.pinchEnd()
        s.frame()
        assertTrue(released - s.p > .01f, "carries on: ${released - s.p}")
    }

    @Test
    fun aTurnaroundAfterAPinchSpringsBackLandsWhereTheChatWasScrolled() {
        val s = rings()
        s.open()
        s.drag(14, 17)
        s.pinchStart()
        for (i in 1..3) {
            s.step(1f / 60f)
            s.pinch(1f + i * .02f)
        }
        s.pinchEnd()
        s.step(.1f)
        assertEquals(TreeRingPhase.Growing, s.phase)
        s.tap(180f, 400f)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        s.run(4f)
        assertEquals(TreeRingPhase.Chat, s.phase)
        val jumped = events.filterIsInstance<TreeRingEvent.Jumped>().last()
        assertEquals(s.scroll?.month, jumped.month)
    }

    @Test
    fun theSliceAnnouncesItselfOnlyWhenItOpensFromTheChat() {
        val s = rings()
        s.open()
        s.pinchStart()
        s.step(1f / 60f)
        s.pinch(1.02f)
        s.pinchEnd()
        s.run(2f)
        assertEquals(TreeRingPhase.Slice, s.phase)
        s.backProgress(.2f)
        s.backCancelled()
        s.run(2f)
        assertEquals(TreeRingPhase.Slice, s.phase)
        s.backButton()
        s.run(.3f)
        s.calendar()
        s.run(4f)
        assertEquals(TreeRingPhase.Slice, s.phase)
        assertEquals(1, events.count { it is TreeRingEvent.Opened }, "$events")
    }

    @Test
    fun aResizeMidCurlLeavesTheRecaptureToTheChat() {
        val s = rings()
        s.calendar()
        s.run(.5f)
        val before = s.flock
        s.bubbles = { error("the chat has not laid out its new rows yet") }
        s.layout(400f, 744f, chatTop = 62f, chatH = 627f)
        assertSame(before, s.flock)
    }

    @Test
    fun onAWideStageTheSliceSitsBesideTheChatColumn() {
        val s = bare()
        s.layout(900f, 400f, chatTop = 62f, chatH = 283f)
        assertEquals(420f, s.chatW)
        assertEquals(420f + 240f, s.slice!!.cx)
        assertEquals(400f * .42f, s.slice!!.r, 1e-3f)
        assertEquals(200f, s.slice!!.cy)
        s.layout(600f, 400f, chatTop = 62f, chatH = 283f)
        assertEquals(300f, s.chatW)
        assertEquals(450f, s.slice!!.cx)
        assertEquals(300f * .42f, s.slice!!.r, 1e-3f)
        s.layout(360f, 744f, chatTop = 62f, chatH = 627f)
        assertEquals(360f, s.chatW)
        assertEquals(180f, s.slice!!.cx)
    }

    @Test
    fun onAWideStageTheChatStaysAndOnlyTheCurledBubblesLeaveIt() {
        val s = rings()
        s.layout(900f, 400f, chatTop = 62f, chatH = 283f)
        s.open()
        assertEquals(1f, s.chatAlpha())
        assertEquals(listOf(1, 2), s.flock.map { it.id })
        s.backButton()
        s.run(4f)
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertTrue(s.flock.isEmpty())
    }

    private fun TreeRingState.assertCentredRightOfTheChat(w: Float, h: Float) {
        val sl = slice!!
        val area = w - chatW
        assertEquals(.42f * min(area, h), sl.r, 1e-3f)
        assertEquals(chatW + area / 2, sl.cx, 1e-3f)
        assertEquals(h / 2, sl.cy, 1e-3f)
        assertTrue(sl.cx - sl.r >= chatW && sl.cx + sl.r <= w, "x ${sl.cx}, ${sl.r}")
        assertTrue(sl.cy - sl.r >= 0f && sl.cy + sl.r <= h, "y ${sl.cy}, ${sl.r}")
    }

    @Test
    fun onAWideStageTheSliceIsCentredRightOfTheChatOverTheBars() {
        val s = bare()
        s.layout(800f, 400f, chatTop = 63f, chatH = 282f)
        s.assertCentredRightOfTheChat(800f, 400f)
        assertTrue(s.slice!!.cy - s.slice!!.r < 63f, "over the top bar")
        s.layout(640f, 270f, chatTop = 63f, chatH = 152f)
        s.assertCentredRightOfTheChat(640f, 270f)
        assertEquals(113.4f, s.slice!!.r, 1e-3f)
        s.layout(1000f, 700f, chatTop = 63f, chatH = 582f)
        s.assertCentredRightOfTheChat(1000f, 700f)
        assertEquals(580f * .42f, s.slice!!.r, 1e-3f)
    }

    private fun TreeRingState.assertBesideTheSlice(w: Float, h: Float) {
        val sl = slice!!
        val hint = hintStrip()!!
        val preview = previewStrip()!!
        assertEquals(chatW, hint.left)
        assertEquals(sl.cx - sl.r, hint.right, 1e-3f)
        assertEquals(sl.cx + sl.r, preview.left, 1e-3f)
        assertEquals(w, preview.right)
        assertTrue(hint.right - hint.left > 90f && preview.right - preview.left > 90f)
        assertEquals(h / 2 - 60f, besideTop(120f), 1e-3f)
        assertEquals(0f, besideTop(h + 40f))
    }

    @Test
    fun onAWideStageThePreviewAndHintSitBesideTheSlice() {
        val s = bare()
        s.layout(914f, 317f, chatTop = 63f, chatH = 194f)
        s.assertBesideTheSlice(914f, 317f)
        s.layout(891f, 270f, chatTop = 63f, chatH = 147f)
        s.assertBesideTheSlice(891f, 270f)
        s.layout(360f, 744f, chatTop = 62f, chatH = 627f)
        assertEquals(null, s.hintStrip())
        assertEquals(null, s.previewStrip())
    }

    private fun TreeRingState.assertBarsDimWithTheSlice(maxStep: Float) {
        assertEquals(0f, barDim())
        calendar()
        val dims = mutableListOf(barDim())
        run(4f) { dims += it.barDim() }
        assertEquals(TreeRingPhase.Slice, phase)
        assertEquals(1f, barDim(), 1e-3f)
        backButton()
        run(4f) { dims += it.barDim() }
        assertEquals(TreeRingPhase.Chat, phase)
        assertEquals(0f, barDim())
        assertTrue(steps(dims).max() < maxStep, "fades, no flash: ${steps(dims).max()}")
        assertTrue(dims.all { it in 0f..1f })
    }

    @Test
    fun onAWideStageTheBarsDimAsTheSliceGrowsAndUngrows() {
        val s = rings()
        s.layout(914f, 317f, chatTop = 63f, chatH = 194f)
        s.assertBarsDimWithTheSlice(maxStep = .05f)
        val r = rings(reduced = true)
        r.layout(914f, 317f, chatTop = 63f, chatH = 194f)
        r.assertBarsDimWithTheSlice(maxStep = .25f)
        val portrait = rings()
        portrait.open()
        assertEquals(0f, portrait.barDim())
    }

    @Test
    fun turningTheStageWhileTheSliceIsOpenUngrowsItFirst() {
        val s = rings()
        s.open()
        s.drag(14, 17)
        val ps = mutableListOf(s.p)
        s.layout(800f, 400f, chatTop = 63f, chatH = 282f)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        assertEquals(20, s.scroll?.month)
        s.run(4f) { ps += it.p }
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertTrue(steps(ps).max() < .02f, "no jump: ${steps(ps).max()}")
        s.open()
        s.layout(360f, 744f, chatTop = 62f, chatH = 627f)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
    }

    @Test
    fun turningTheStageMidGrowthOrMidPinchUngrowsFromWhereItIs() {
        val s = rings()
        s.calendar()
        s.run(.5f)
        val grown = s.p
        s.layout(800f, 400f, chatTop = 63f, chatH = 282f)
        assertEquals(TreeRingPhase.Ungrowing, s.phase)
        val ps = mutableListOf(grown)
        s.run(4f) { ps += it.p }
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertTrue(ps.max() <= grown + .05f, "it turns, not restarts: ${ps.max()}")

        val t = rings()
        t.open()
        t.pinchStart()
        t.step(1f / 60f)
        t.pinch(1.2f)
        t.layout(800f, 400f, chatTop = 63f, chatH = 282f)
        t.pinch(1f)
        t.pinchEnd()
        t.run(4f)
        assertEquals(TreeRingPhase.Chat, t.phase)
    }

    @Test
    fun aResizeThatKeepsTheStageShapeKeepsTheSliceOpen() {
        val s = rings()
        s.open()
        s.layout(400f, 744f, chatTop = 62f, chatH = 627f)
        assertEquals(TreeRingPhase.Slice, s.phase)
    }

    @Test
    fun onAWideStageTheExitGlidesAndKeepsItsBubblesOutOfTheChatUntilTheRecapture() {
        val s = rings()
        s.layout(800f, 400f, chatTop = 63f, chatH = 282f)
        s.landing = { m ->
            listOf(BubbleBox(7, m, 12f, 80f, 200f, 36f), BubbleBox(8, m, 12f, 130f, 160f, 36f))
        }
        s.open()
        assertEquals(listOf(1, 2), s.flock.map { it.id })
        s.jumpTo(3)
        val req = s.scroll!!
        assertTrue(req.glide)
        assertEquals(3, req.month)
        assertEquals(listOf(7, 8), s.flock.map { it.id }, "curling to where the chat will land")
        for (id in listOf(1, 2, 7, 8)) assertTrue(!s.inChat(id), "bubble $id")
        assertTrue(s.inChat(3))
        s.run(.3f)
        s.bubbles = {
            listOf(BubbleBox(7, 3, 12f, 80f, 200f, 36f), BubbleBox(8, 3, 12f, 130f, 160f, 36f))
        }
        s.scrolled(req)
        assertEquals(listOf(7, 8), s.flock.map { it.id })
        assertTrue(s.inChat(1) && s.inChat(2))
        assertTrue(!s.inChat(7) && !s.inChat(8))
        s.run(4f)
        assertEquals(TreeRingPhase.Chat, s.phase)
        assertTrue(s.inChat(7))
    }

    @Test
    fun inPortraitTheExitScrollIsHiddenAndDoesNotGlide() {
        val s = rings()
        s.open()
        s.jumpTo(3)
        assertTrue(!s.scroll!!.glide)
        assertTrue(s.flock.isEmpty())
    }
}
