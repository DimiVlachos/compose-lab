package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureState.Companion.ScrubCommit
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureState.Companion.ScrubTravel
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureState.Companion.TauSplit
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.End
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.Hold
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.LampTo
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.Start
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShadowSculptureStateTest {
    private val screen = ShadowSculptureScene(360f, 744f)
    private val events = mutableListOf<ShadowEvent>()
    private val tick = 1f / 120f

    private fun state(): ShadowSculptureState =
        ShadowSculptureState().also {
            it.scene = screen
            it.onEvent = { e -> events += e }
        }

    private fun ShadowSculptureState.run(seconds: Float, each: () -> Unit = {}) {
        var t = 0f
        while (t < seconds) {
            step(tick)
            each()
            t += tick
        }
    }

    private fun ShadowSculptureState.runUntil(limit: Float = 20f, done: () -> Boolean) {
        var t = 0f
        while (!done() && t < limit) {
            step(tick)
            t += tick
        }
        assertTrue(done(), "not reached in $limit s, at τ $tau")
    }

    private fun ShadowSculptureState.tap(x: Float, y: Float) {
        down(x, y)
        up(x, y, 0f)
    }

    private fun ShadowSculptureState.tapIcon() = tap(screen.icon.center.x, screen.icon.center.y)

    private fun ShadowSculptureState.landed() {
        tapIcon()
        hurry()
        runUntil { tau >= End && direction == 0 }
    }

    // A finger pressed at [y0] takes over past the slop, then is dragged up by [by] dp in [steps]
    // moves over [seconds] and let go at [upSpeed] dp/s.
    private fun ShadowSculptureState.swipe(
        y0: Float,
        by: Float,
        seconds: Float,
        upSpeed: Float,
        steps: Int = 12,
    ) {
        val x = screen.width * .6f
        val from = y0 - slop
        down(x, y0)
        move(x, from)
        for (i in 1..steps) {
            run(seconds / steps)
            move(x, from - by * i / steps)
        }
        up(x, from - by, upSpeed)
    }

    private val slop = 8f

    private val barY
        get() = screen.height - 40f

    @Test
    fun theLaunchSpeedNeverJumpsThroughAStartAHurryAndATurnaround() {
        val s = state()
        val trace = mutableListOf<Float>()
        val record = { if (s.direction != 0) trace += s.velocity }
        s.tapIcon()
        while (s.tau < 2f) {
            s.step(tick)
            record()
        }
        s.tap(screen.width / 2f, screen.height * .2f)
        assertTrue(s.fast)
        while (s.tau < 6.2f) {
            s.step(tick)
            record()
        }
        s.tap(screen.width / 2f, screen.height - ShadowSculptureScene.BarY + 2f)
        assertEquals(-1, s.direction)
        while (s.tau > -1f) {
            s.step(tick)
            record()
        }
        var jump = 0f
        for (i in 1 until trace.size) jump = max(jump, abs(trace[i] - trace[i - 1]))
        assertTrue(trace.size > 100, "${trace.size}")
        assertTrue(jump < .4f, "$jump")
    }

    @Test
    fun aTapOnTheIconStartsTheLaunchFromTheStart() {
        val s = state()
        val trace = mutableListOf<Float>()
        s.tapIcon()
        assertEquals(1, s.direction)
        s.run(.5f) { trace += s.velocity }
        assertTrue(trace.first() < .1f, "${trace.first()}")
        for (i in 1 until trace.size) assertTrue(abs(trace[i] - trace[i - 1]) < .4f)
    }

    @Test
    fun theLaunchWaitsAtTheLogoWhileTheLampIsHeld() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > LampTo + .7f }
        val at = s.lampOnScreen()
        assertTrue(s.down(at.x, at.y) == Press.Lamp)
        s.move(at.x + 30f, at.y - 6f)
        val held = s.tau
        s.run(3f)
        assertTrue(s.tau <= Hold + 1e-6f, "${s.tau}")
        assertTrue(s.tau >= held)
        assertTrue(s.lampOffset.x > .1f)
    }

    @Test
    fun aLampLetGoWhileMovingKeepsItsSpeedThenSettlesHomeSquare() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > LampTo + .7f }
        val at = s.lampOnScreen()
        s.down(at.x, at.y)
        for (i in 1..5) {
            s.run(1f / 60f)
            s.move(at.x + i * 12f, at.y)
        }
        s.up(at.x + 60f, at.y, 0f)
        val ret = assertNotNull(s.lampReturn)
        assertTrue(ret.x > .3f, "${ret.x}")
        var firstStep = -1f
        var minX = s.lampOffset.x
        val before = s.lampOffset.x
        s.step(tick)
        firstStep = s.lampOffset.x - before
        assertTrue(firstStep > 0f, "carries on outwards: $firstStep")
        s.runUntil(4f) {
            minX = minOf(minX, s.lampOffset.x)
            s.lampReturn == null
        }
        assertEquals(Offset.Zero, s.lampOffset)
        assertTrue(minX >= -.002f, "overshot to $minX")
        assertTrue(ShadowEvent.Lock in events)
    }

    @Test
    fun aLampLetGoAfterRestingHandsOverNoSpeed() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > LampTo + .7f }
        val at = s.lampOnScreen()
        s.down(at.x, at.y)
        s.run(1f / 60f)
        s.move(at.x + 40f, at.y)
        s.run(.2f)
        s.up(at.x + 40f, at.y, 0f)
        assertEquals(Offset.Zero, assertNotNull(s.lampReturn))
    }

    @Test
    fun goingHomeWhileHoldingTheLampSpringsItHome() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > LampTo + .7f }
        val at = s.lampOnScreen()
        s.down(at.x, at.y)
        s.run(1f / 60f)
        s.move(at.x + 50f, at.y)
        s.run(.2f)
        val held = s.lampOffset
        s.goHome()
        assertEquals(held, s.lampOffset)
        var worst = 0f
        var last = s.lampOffset
        s.runUntil {
            worst = max(worst, (s.lampOffset - last).getDistance())
            last = s.lampOffset
            s.lampReturn == null
        }
        assertTrue(worst < .01f, "$worst")
        assertEquals(-1, s.direction)
    }

    @Test
    fun aLayoutChangeMidDragHandsTheLampToTheSpring() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > LampTo + .7f }
        val at = s.lampOnScreen()
        s.down(at.x, at.y)
        s.run(1f / 60f)
        s.move(at.x + 50f, at.y)
        val held = s.lampOffset
        s.scene = ShadowSculptureScene(744f, 360f)
        assertNotNull(s.lampReturn)
        assertEquals(held, s.lampOffset)
        assertFalse(s.dragging)
    }

    @Test
    fun theLampsGripKeepsClearOfTheSideEdges() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > LampTo + .7f }
        val at = s.lampOnScreen()
        s.down(at.x, at.y)
        s.run(1f / 60f)
        s.move(screen.width + 100f, at.y)
        assertTrue(s.lampOnScreen().x <= screen.width - 40f + .01f, "${s.lampOnScreen().x}")
        s.move(-100f, at.y)
        assertTrue(s.lampOnScreen().x >= 40f - .01f, "${s.lampOnScreen().x}")
    }

    @Test
    fun everyPoseIsContinuousAcrossTheTimeline() {
        var worst = 0f
        for (p in screen.pieces) {
            var a = ShadowSculptureTimeline.pose(p, -1f)
            var t = -1f
            while (t <= End) {
                val b = ShadowSculptureTimeline.pose(p, t)
                worst = max(worst, hypot(b.x - a.x, b.y - a.y))
                a = b
                t += .002f
            }
        }
        var lampWorst = 0f
        var la = ShadowSculptureTimeline.lamp(-1f)
        var t = -1f
        while (t <= End) {
            val b = ShadowSculptureTimeline.lamp(t)
            lampWorst = max(lampWorst, (b - la).getDistance())
            la = b
            t += .002f
        }
        assertTrue(worst < 3f, "$worst dp")
        assertTrue(lampWorst < .004f, "$lampWorst")
    }

    @Test
    fun theGoHomeBandTakesAStart40DpUpButNotInsideTheSystemZone() {
        val s = state()
        s.landed()
        val x = screen.width * .85f
        assertEquals(Press.Band, s.down(x, screen.height - 40f))
        s.up(x, screen.height - 40f, 0f)
        s.run(.5f)
        assertEquals(End, s.tau)
        assertEquals(Press.Tap, s.down(x, screen.height - 20f))
        s.move(x, screen.height - 200f)
        s.up(x, screen.height - 200f, 2000f)
        s.run(.5f)
        assertEquals(End, s.tau)
        assertEquals(0, s.direction)
    }

    // The OnePlus in landscape: a 270 dp stage, so the 744 dp scene is drawn at about 0.36.
    private val oneplus = 270f / 744f

    private fun scaled(): ShadowSculptureState =
        ShadowSculptureState().also {
            it.scene = ShadowSculptureScene(360f, 744f, nav = 24f / oneplus, scale = oneplus)
            it.onEvent = { e -> events += e }
        }

    @Test
    fun aScaledScenesBandIsAtLeast24RealDpTallAndStaysOutOfTheSystemZone() {
        val s = scaled()
        val scene = assertNotNull(s.scene)
        s.landed()
        val bottom = scene.height - scene.systemZone
        val x = scene.width * .85f
        assertEquals(Press.Band, s.down(x, bottom - 23.5f / oneplus))
        s.up(x, bottom - 23.5f / oneplus, 0f)
        assertEquals(Press.Band, s.down(x, bottom - .5f / oneplus))
        s.up(x, bottom - .5f / oneplus, 0f)
        assertEquals(Press.Tap, s.down(x, bottom + .5f / oneplus))
        s.up(x, bottom + .5f / oneplus, 0f)
        s.run(.5f)
        assertEquals(End, s.tau)
    }

    @Test
    fun aScaledScenesTabLabelTapStillKeepsTheAppOpen() {
        val s = scaled()
        val scene = assertNotNull(s.scene)
        s.landed()
        s.tap(scene.width * .375f, scene.height - scene.nav - ShadowSculptureScene.TabH + 39f)
        s.run(.5f)
        assertEquals(0, s.direction)
        assertEquals(End, s.tau)
    }

    // Drags [real] dp on the real screen, slowly, after taking over past the slop.
    private fun ShadowSculptureState.realSwipe(real: Float) {
        val scene = assertNotNull(scene)
        val x = scene.width * .6f
        val y0 = scene.height - scene.barY + 2f
        val from = y0 - 9f / oneplus
        down(x, y0)
        move(x, from)
        for (i in 1..13) {
            run(.65f / 13)
            move(x, from - real / oneplus * i / 13)
        }
        up(x, from - real / oneplus, 0f)
    }

    @Test
    fun aScaledScenesScrubTravelIs120RealDpPastAn8RealDpSlop() {
        val s = scaled()
        val scene = assertNotNull(s.scene)
        s.landed()
        val x = scene.width * .6f
        val y0 = scene.height - scene.barY + 2f
        s.down(x, y0)
        s.move(x, y0 - 7f / oneplus)
        assertEquals(End, s.tau, "inside the slop")
        val from = y0 - 9f / oneplus
        s.move(x, from)
        assertEquals(End, s.tau, "taking over moves nothing")
        s.move(x, from - 60f / oneplus)
        assertEquals(End - (End - TauSplit) / 2f, s.tau, 1e-3f)
        s.move(x, from - 120f / oneplus)
        assertEquals(TauSplit, s.tau, 1e-3f)
        s.up(x, from - 120f / oneplus, 0f)
    }

    @Test
    fun onAScaledSceneA30RealDpDragSpringsBackAndA160RealDpSwipeCommits() {
        val s = scaled()
        s.landed()
        s.realSwipe(30f)
        s.runUntil { s.settled }
        assertEquals(End, s.tau)
        s.realSwipe(160f)
        assertEquals(-1, s.direction)
        s.runUntil { s.phase == LaunchPhase.Home }
    }

    @Test
    fun onAScaledSceneAPillTapMayWiggleUpTo24RealDp() {
        val s = scaled()
        val scene = assertNotNull(s.scene)
        s.landed()
        val x = scene.width / 2f
        val y = scene.height - scene.barY + 2f
        s.down(x, y)
        s.move(x + 18f / oneplus, y)
        s.up(x, y, 0f)
        assertEquals(-1, s.direction)
    }

    @Test
    fun onAScaledSceneTheFlingSpeedIs600RealDpPerSecond() {
        val s = scaled()
        val scene = assertNotNull(s.scene)
        s.landed()
        val x = scene.width * .6f
        val y0 = scene.height - scene.barY + 2f
        fun flick(speed: Float) {
            s.down(x, y0)
            s.move(x, y0 - 9f / oneplus)
            s.move(x, y0 - 30f / oneplus)
            s.up(x, y0 - 30f / oneplus, speed / oneplus)
        }
        flick(400f)
        s.runUntil { s.settled }
        assertEquals(End, s.tau)
        flick(700f)
        assertEquals(-1, s.direction)
    }

    @Test
    fun aShortPortraitStageScalesThePhoneSceneAndTheLogoLocks() {
        val fit = stageFit(360f, 540f, 24f)
        assertEquals(360f, fit.width)
        assertEquals(744f, fit.height)
        assertEquals(540f / 744f, fit.scale)
        val s = ShadowSculptureState()
        s.scene = ShadowSculptureScene(fit.width, fit.height, 24f / fit.scale, fit.scale)
        s.onEvent = { e -> events += e }
        val icon = assertNotNull(s.scene).icon.center
        s.tap(icon.x, icon.y)
        s.runUntil { ShadowEvent.Lock in events }
        s.runUntil { s.phase == LaunchPhase.LogoLocked }
        val lamp = ShadowSculptureScene.LampHome
        for (p in assertNotNull(s.scene).pieces) {
            val wall = ShadowSculptureScene.shadowOf(p, lamp)
            val logo = ShadowSculptureScene.logoToWall(p.part.x, p.part.y)
            assertEquals(logo.x, wall.x, 1e-4f, p.id)
            assertEquals(logo.y, wall.y, 1e-4f, p.id)
        }
    }

    @Test
    fun aNineBySixteenPhoneAndTheNineBySixteenRecordFramesKeepTheirOwnSize() {
        for ((w, h) in listOf(412f to 915f, 360f to 640f, 412f to 732f)) {
            val fit = stageFit(w, h, 24f)
            assertEquals(1f, fit.scale, "$w×$h")
            assertEquals(w, fit.width, "$w×$h")
            assertEquals(h, fit.height, "$w×$h")
        }
        assertTrue(ShadowSculptureScene(360f, 640f).compact)
    }

    @Test
    fun onlyAWideStageOrOneTooShortForTheCompactLayoutIsScaled() {
        val landscape = stageFit(640f, 270f, 24f)
        assertEquals(270f / 744f, landscape.scale)
        assertEquals(360f, landscape.width)
        val edge = (500..800).first { ShadowSculptureScene.fitsCompact(360f, it.toFloat(), 24f) }
        assertEquals(1f, stageFit(360f, edge.toFloat(), 24f).scale)
        val short = stageFit(360f, edge - 1f, 24f)
        assertEquals((edge - 1f) / 744f, short.scale)
        assertEquals(744f, short.height)
        val raised = stageFit(360f, edge.toFloat(), 48f)
        assertTrue(raised.scale < 1f, "a taller nav inset leaves no room for the compact layout")
    }

    @Test
    fun aTapOnATabLabelKeepsTheAppOpen() {
        val s = state()
        s.landed()
        val label = screen.height - screen.nav - ShadowSculptureScene.TabH + 39f
        s.tap(screen.width * .375f, label)
        s.run(.5f)
        assertEquals(0, s.direction)
        assertEquals(End, s.tau)
    }

    @Test
    fun aTapOnTheIndicatorGoesHome() {
        val s = state()
        s.landed()
        s.tap(screen.width / 2f, screen.height - ShadowSculptureScene.BarY + 2f)
        assertEquals(-1, s.direction)
        s.runUntil { s.tau <= -1f && s.direction == 0 }
        assertTrue(ShadowEvent.Home in events)
    }

    @Test
    fun theScrubFollowsTheFingerBothWays() {
        val s = state()
        s.landed()
        val x = screen.width * .6f
        s.down(x, barY)
        assertEquals(End, s.tau)
        val y0 = barY - slop
        s.move(x, y0)
        assertEquals(End, s.tau, "taking over moves nothing")
        s.move(x, y0 - ScrubTravel / 2f)
        assertEquals(End - (End - TauSplit) / 2f, s.tau, 1e-4f)
        s.move(x, y0 - ScrubTravel)
        assertEquals(TauSplit, s.tau, 1e-4f)
        s.move(x, y0 - ScrubTravel * 2f)
        assertEquals(TauSplit, s.tau, 1e-4f)
        s.move(x, y0 - ScrubTravel / 4f)
        assertEquals(End - (End - TauSplit) / 4f, s.tau, 1e-4f)
        s.move(x, y0 + 10f)
        assertEquals(End, s.tau, 1e-4f)
    }

    @Test
    fun aReleasePastTheThresholdGoesHomeWithNoSpeedJump() {
        val s = state()
        s.landed()
        s.swipe(barY, ScrubTravel * ScrubCommit + 1f, .7f, upSpeed = 80f)
        assertEquals(-1, s.direction)
        val trace = mutableListOf<Float>()
        while (s.direction != 0) {
            s.step(tick)
            if (s.direction != 0) trace += s.velocity
        }
        assertEquals(-1f, s.tau)
        var jump = 0f
        for (i in 1 until trace.size) jump = max(jump, abs(trace[i] - trace[i - 1]))
        assertTrue(jump < .4f, "$jump")
    }

    @Test
    fun aQuickShortFlickGoesHome() {
        val s = state()
        s.landed()
        s.swipe(barY, 30f, .05f, upSpeed = 600f, steps = 3)
        assertEquals(-1, s.direction)
        s.runUntil { s.tau <= -1f && s.direction == 0 }
    }

    // Dragged up a fifth of the way past the slop and let go at 40 dp/s.
    private fun ShadowSculptureState.releaseEarly() {
        val x = screen.width * .6f
        val y0 = barY - slop
        down(x, barY)
        move(x, y0)
        for (i in 1..12) {
            run(.04f)
            move(x, y0 - ScrubTravel * .2f * i / 12)
        }
        up(x, y0 - ScrubTravel * .2f, 40f)
    }

    @Test
    fun anEarlySlowReleaseSpringsBackCarryingItsSpeed() {
        val s = state()
        s.landed()
        s.releaseEarly()
        val released = s.tau
        val speed = 40f
        val expected = -speed * (End - TauSplit) / ScrubTravel
        assertEquals(expected, s.velocity, abs(expected) * .05f)
        s.step(tick)
        val first = (s.tau - released) / tick
        assertEquals(expected, first, abs(expected) * .05f)
        var over = 0f
        var t = tick
        while (t < .6f) {
            s.step(tick)
            over = max(over, s.tau - End)
            t += tick
        }
        assertTrue(abs(s.tau - End) < .02f, "${s.tau}")
        s.run(1.5f) { over = max(over, s.tau - End) }
        assertTrue(over <= .01f, "$over")
        assertEquals(End, s.tau)
        assertEquals(0f, s.velocity)
        assertEquals(0, s.direction)
    }

    @Test
    fun aScrubMidLaunchStartsFromWhereTheLaunchIs() {
        val s = state()
        s.tapIcon()
        s.hurry()
        s.runUntil { s.tau >= 6.5f }
        val from = s.tau
        val x = screen.width * .6f
        s.down(x, barY)
        assertEquals(from, s.tau)
        s.move(x, barY - slop)
        assertEquals(from, s.tau)
        s.move(x, barY - slop - ScrubTravel / 2f)
        assertEquals(from - (from - TauSplit) / 2f, s.tau, 1e-4f)
        s.move(x, barY - 2f)
        s.up(x, barY - 2f, 0f)
        s.runUntil { s.tau >= End && s.direction == 0 }
    }

    @Test
    fun aFastFlingHandsOnNoMoreThanThePlaybackSpeedAndTheLogoHoldsItsBeat() {
        val s = state()
        s.landed()
        s.swipe(barY, 120f, .04f, upSpeed = 3000f, steps = 4)
        assertEquals(-1, s.direction)
        val trace = mutableListOf(s.velocity)
        var logo = 0f
        while (s.direction != 0) {
            s.step(tick)
            if (s.direction != 0) trace += s.velocity
            if (s.tau in LampTo..Hold) logo += tick
        }
        assertTrue(trace.all { it >= -ShadowSculptureTimeline.RateOut - 1e-4f }, "${trace.min()}")
        var jump = 0f
        for (i in 1 until trace.size) jump = max(jump, abs(trace[i] - trace[i - 1]))
        assertTrue(jump < .4f, "$jump")
        assertTrue(logo >= (Hold - LampTo) / ShadowSculptureTimeline.RateOut - 2 * tick, "$logo s")
    }

    @Test
    fun aDeepScrubPlaysTheGatherWhenItCommits() {
        val s = state()
        s.landed()
        events.clear()
        s.swipe(barY, ScrubTravel, .6f, upSpeed = 0f)
        assertTrue(s.tau < ShadowSculptureTimeline.SwingTo, "${s.tau}")
        assertEquals(-1, s.direction)
        s.runUntil { s.direction == 0 }
        assertEquals(1, events.count { it == ShadowEvent.Gather })
    }

    @Test
    fun aTapOnTheBandMidLaunchHurriesItWithoutStoppingIt() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > 1f }
        val x = screen.width * .6f
        assertEquals(Press.Band, s.down(x, barY))
        s.move(x, barY - 3f)
        val before = s.tau
        s.run(.1f)
        assertTrue(s.tau > before + .05f, "${s.tau}")
        s.up(x, barY - 3f, 0f)
        assertTrue(s.fast)
        assertEquals(1, s.direction)
    }

    @Test
    fun aReleaseMovingDownSpringsBackEvenPastTheThreshold() {
        val s = state()
        s.landed()
        events.clear()
        val x = screen.width * .6f
        val y0 = barY - slop
        s.down(x, barY)
        s.move(x, y0)
        for (i in 1..10) {
            s.run(.03f)
            s.move(x, y0 - 10f * i)
        }
        for (i in 1..3) {
            s.run(.03f)
            s.move(x, y0 - 100f + 10f * i)
        }
        s.up(x, y0 - 70f, -300f)
        assertTrue(s.direction >= 0, "${s.direction}")
        s.runUntil { s.phase == LaunchPhase.Ready }
        assertEquals(End, s.tau)
        assertTrue(ShadowEvent.Home !in events)
    }

    @Test
    fun aSpringBackStartsWithNoVelocityStep() {
        val s = state()
        s.landed()
        s.releaseEarly()
        val trace = mutableListOf(s.velocity)
        s.runUntil(3f) {
            trace += s.velocity
            s.phase == LaunchPhase.Ready
        }
        var jump = 0f
        for (i in 1 until trace.size) jump = max(jump, abs(trace[i] - trace[i - 1]))
        assertTrue(jump < .4f, "$jump")
    }

    @Test
    fun aTapDuringTheLaunchHurriesIt() {
        val s = state()
        s.tapIcon()
        s.runUntil { s.tau > 1f }
        s.tap(screen.width / 2f, screen.height * .2f)
        assertTrue(s.fast)
        var t = 0f
        while (s.tau < End) {
            s.step(tick)
            t += tick
        }
        assertTrue(t < 3.2f, "$t")
    }

    @Test
    fun theLaunchSaysReadyOnceAndPlaysItsSounds() {
        val s = state()
        s.landed()
        assertEquals(1, events.count { it == ShadowEvent.Ready })
        assertTrue(ShadowEvent.On in events)
        assertTrue(ShadowEvent.Lock in events)
        assertEquals(screen.pieces.size, events.count { it is ShadowEvent.Land })
        s.goHome()
        s.runUntil { s.direction == 0 }
        assertTrue(ShadowEvent.Gather in events)
        assertTrue(ShadowEvent.Home in events)
        assertNull(s.lampReturn)
    }

    @Test
    fun theLaunchPhaseFollowsTheTimeline() {
        val s = state()
        assertEquals(LaunchPhase.Home, s.phase)
        s.tapIcon()
        s.run(.5f)
        assertEquals(LaunchPhase.Opening, s.phase)
        s.runUntil { s.tau > LampTo + .1f }
        assertEquals(LaunchPhase.LogoLocked, s.phase)
        s.runUntil { s.tau >= 5.5f }
        assertEquals(LaunchPhase.Tumbling, s.phase)
        s.runUntil { s.tau >= End }
        assertEquals(LaunchPhase.Ready, s.phase)
        s.goHome()
        s.step(tick)
        assertEquals(LaunchPhase.Gathering, s.phase)
    }

    @Test
    fun withReducedMotionTheLogoIsAStillThenTheAppFadesInWithNoTumble() {
        val s = state()
        s.reducedMotion = true
        s.tapIcon()
        assertEquals(Hold, s.tau)
        assertEquals(LaunchPhase.LogoLocked, s.phase)
        s.run(1.1f)
        assertEquals(Hold, s.tau)
        assertEquals(0f, s.crossfade)
        assertFalse(s.canGrab())
        var stillFor = 1.1f
        while (s.crossfade == 0f) {
            s.step(tick)
            stillFor += tick
            assertEquals(Hold, s.tau)
        }
        assertEquals(1.2f, stillFor, .05f)
        assertEquals(End, s.crossfadeTo)
        var faded = 0f
        while (s.crossfade > 0f) {
            assertEquals(Hold, s.tau, "no tumble while it fades")
            s.step(tick)
            faded += tick
        }
        assertTrue(faded in .2f..1f, "$faded")
        assertEquals(End, s.tau)
        assertEquals(LaunchPhase.Ready, s.phase)
        assertEquals(1, events.count { it == ShadowEvent.Ready })
        assertTrue(events.none { it is ShadowEvent.Land })
    }

    @Test
    fun withReducedMotionGoingHomeFadesStraightToTheHomeScreen() {
        val s = state()
        s.reducedMotion = true
        s.tapIcon()
        s.runUntil { s.phase == LaunchPhase.Ready }
        s.tap(screen.width / 2f, screen.height - ShadowSculptureScene.BarY + 2f)
        assertEquals(Start, s.crossfadeTo)
        while (s.crossfade > 0f || s.tau > Start) {
            assertEquals(End, s.tau)
            s.step(tick)
        }
        assertEquals(Start, s.tau)
        assertEquals(LaunchPhase.Home, s.phase)
        assertTrue(ShadowEvent.Home in events)
        assertTrue(ShadowEvent.Gather !in events)
    }

    @Test
    fun withReducedMotionGoingHomeMidFadeFadesFromWhatIsOnScreen() {
        val s = state()
        s.reducedMotion = true
        s.tapIcon()
        s.runUntil { s.crossfade > .5f }
        val shown = s.crossfade
        s.tap(screen.width / 2f, screen.height - ShadowSculptureScene.BarY + 2f)
        assertEquals(Hold, s.tau)
        assertEquals(shown, s.heldFade, "the part-faded app stays on screen")
        assertEquals(End, s.heldFadeTo)
        assertEquals(Start, s.crossfadeTo)
        assertEquals(0f, s.crossfade)
        s.runUntil { s.phase == LaunchPhase.Home }
        assertEquals(0f, s.heldFade)
        assertEquals(0f, s.crossfade)
        assertEquals(Start, s.tau)
    }

    @Test
    fun withReducedMotionTheGoHomeSwipeIsAPlainSwipe() {
        val s = state()
        s.reducedMotion = true
        s.tapIcon()
        s.runUntil { s.phase == LaunchPhase.Ready }
        s.swipe(barY, ScrubTravel * .2f, .3f, upSpeed = 40f)
        assertEquals(End, s.tau)
        s.run(.5f)
        assertEquals(LaunchPhase.Ready, s.phase)
        val x = screen.width * .6f
        s.down(x, barY)
        s.move(x, barY - ScrubTravel / 2f)
        assertEquals(End, s.tau, "the finger doesn't scrub")
        s.up(x, barY - ScrubTravel / 2f, 0f)
        s.runUntil { s.phase == LaunchPhase.Home }
    }
}
