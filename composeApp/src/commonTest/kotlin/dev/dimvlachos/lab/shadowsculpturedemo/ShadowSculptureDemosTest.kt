@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.shadowsculpturedemo

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class ShadowSculptureDemosTest {
    private val demo = ShadowSculptureDemos.all.single()

    @Test
    fun itIsATallGestureMotionCanvasDemo() {
        assertEquals("shadowsculpture.launch", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas), demo.tags)
    }

    @Test
    fun theClipOpensPullsTheLampLandsAndGoesHomeThenResets() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(open)",
                "tapControl(lamp)",
                "tapControl(land)",
                "tapControl(home)",
                "resetFeed()",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theTimingIsThePrototypesSlowedByAThird() {
        val d = ShadowSculptureDemos
        assertEquals(1040L, d.ToIconMs)
        assertEquals(180L, d.PressMs)
        assertEquals(910L, d.AsideMs)
        assertEquals(1690L, d.DragMs)
        assertEquals(1690L, d.BackMs)
        assertEquals(2340L, d.SeeLandedMs)
        assertEquals(400L, d.PeekHoldMs)
        assertEquals(160f, d.SwipeUp)
        assertEquals(650L, d.SwipeMs)
        assertTrue(d.PeekUp < 160f * .35f, "the peek must spring back")
    }

    @Test
    fun theLaunchIsBackOnTheHomeScreenBeforeTheReset() {
        // Each move waits for the launch: the icon is tapped, the lamp gripped once τ is past the
        // logo's lock, let go to spring home (about 0.6 s) and hold 0.9 s, then the launch runs on
        // to its end; the peek springs back in about 0.9 s and the full drag sends it home at 1.8
        // times its speed. A quarter second covers each speed's easing. The finger fades in as it
        // moves.
        val d = ShadowSculptureDemos
        val t = ShadowSculptureTimeline
        val ease = .25
        val tapped = .9 + (d.ToIconMs + d.PressMs) / 1000.0
        val lockable = tapped + (t.LampTo + .7 - t.Start) + ease
        val gripped = lockable + (d.ToLampMs + d.GripMs) / 1000.0
        assertTrue(
            gripped - tapped + t.Start < t.Hold,
            "gripped at τ ${gripped - tapped + t.Start}",
        )
        val released = gripped + (d.DragMs + d.RestMs + d.BackMs) / 1000.0
        val landed = released + .6 + .9 + (t.End - t.Hold) + ease
        val peeked = landed + (d.SeeLandedMs + d.ToBarMs + d.BarPressMs) / 1000.0
        val back = peeked + (d.PeekMs + d.PeekHoldMs) / 1000.0 + .9
        val sent = back + (d.PeekMs + d.BarPressMs + d.SwipeMs) / 1000.0
        val home = sent + (t.End - t.Start) / t.RateOut + ease
        assertTrue(home < .9 + d.ResetAt.inWholeMilliseconds / 1000.0, "$home")
    }

    @Test
    fun theClipFitsInFortySeconds() {
        assertTrue(demo.script.nominalDuration <= 40.seconds, "${demo.script.nominalDuration}")
    }
}
