package dev.dimvlachos.lab.cloudsteamdemo

import dev.dimvlachos.lab.cloudsteamdemo.presentation.components.CloudSteamDemo
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_cloudsteam
import dev.dimvlachos.lab.resources.demo_cloudsteam_description
import dev.dimvlachos.lab.resources.ic_demo_cloudsteam
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object CloudSteamDemos {
    const val Pull = "pull"
    const val FreeUp = "freeup"
    const val Restore = "restore"
    const val StartOver = "startover"

    // The prototype's finger, 1.3 times slower: shown and hidden in 260 ms; to the cloud in 1040,
    // a pull of 70 dp in 845 held 195; to a button in 910, pressed 169; aside in 910 after the
    // pull and the cloud's tap and 780 after a button; each next move waits 1.17 s on what the
    // last one did, 2.08 s on the restored library, and the hand rests 1.04 s at the end.
    const val ShowMs = 260L
    const val ToCloudMs = 1040L
    const val PullMs = 845L
    const val HoldMs = 195L
    const val ToButtonMs = 910L
    const val PressMs = 169L
    const val AsideMs = 780L
    const val LongAsideMs = 910L
    const val SeeMs = 1170L
    const val SeeRestoredMs = 2080L
    const val RestMs = 1040L
    const val PullDp = 70f

    const val ResetAt = 30L

    // Each move waits for the library before it, so a slow device just runs later.
    private val backup =
        demoScript(holdStart = 900.milliseconds) {
            at(0.seconds, lasts = 6.seconds) { tapControl(Pull) }
            at(6.seconds, lasts = 5.seconds) { tapControl(FreeUp) }
            at(11.seconds, lasts = 6.seconds) { tapControl(Restore) }
            at(17.seconds, lasts = 6.seconds) { tapControl(StartOver) }
            at(ResetAt.seconds, lasts = 200.milliseconds) { resetFeed() }
        }

    val all =
        listOf(
            Demo(
                "cloudsteam.backup",
                Res.string.demo_cloudsteam,
                backup,
                description = Res.string.demo_cloudsteam_description,
                icon = Res.drawable.ic_demo_cloudsteam,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                CloudSteamDemo(it)
            },
        )
}
