@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.cloudsteamdemo

import dev.dimvlachos.lab.core.demo.FakeController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

class CloudSteamDemosTest {
    private val demo = CloudSteamDemos.all.single()

    @Test
    fun itIsATallDemo() {
        assertEquals("cloudsteam.backup", demo.id)
        assertTrue(demo.tall)
    }

    @Test
    fun theClipBacksUpFreesUpRestoresAndStartsOver() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf(
                "tapControl(pull)",
                "tapControl(freeup)",
                "tapControl(restore)",
                "tapControl(startover)",
                "resetFeed()",
            ),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theLibraryIsBackAtTheStartBeforeTheReset() {
        // The simulation's own times: the backup's last photo starts 3.68 s in and is safe 1.7 s
        // later, cooled 0.7 s after; freeing takes 1.35 s; the last drops land about 4.9 s into
        // the restore, fill in 0.75 s, and the band draws back in 1.1 s.
        val d = CloudSteamDemos
        val pulled = .9 + (d.ShowMs + d.ToCloudMs + d.PullMs + d.HoldMs) / 1000.0
        val backed = pulled + 3.68 + 1.73 + .7
        val freed = backed + (d.SeeMs + d.ShowMs + d.ToButtonMs + d.PressMs) / 1000.0 + 1.35
        val rained = freed + (d.SeeMs + d.ShowMs + d.ToButtonMs + d.PressMs) / 1000.0
        val restored = rained + 4.9 + .75 + 1.1
        val over =
            restored + (d.SeeRestoredMs + d.ShowMs + d.ToButtonMs + d.PressMs + d.AsideMs) / 1000.0
        val idle = over + 1.8
        assertTrue(idle < .9 + d.ResetAt, "$idle")
    }

    @Test
    fun theClipFitsInFortySeconds() {
        assertTrue(demo.script.nominalDuration <= 40.seconds, "${demo.script.nominalDuration}")
    }
}
