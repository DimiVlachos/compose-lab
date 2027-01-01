package dev.dimvlachos.lab.bedsheetdemo

import dev.dimvlachos.lab.bedsheetdemo.presentation.components.BedsheetDemo
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_bedsheet
import dev.dimvlachos.lab.resources.demo_bedsheet_description
import dev.dimvlachos.lab.resources.ic_demo_bedsheet
import kotlin.time.Duration.Companion.milliseconds

internal object BedsheetDemos {
    const val Throw = "throw"
    const val PullDown = "pull-down"

    const val FadeMs = 200L
    const val ToHemMs = 500L
    const val PressMs = 140L
    const val ThrowMs = 260L
    const val FollowMs = 300L
    const val ShownMs = 1000L
    const val ToOpenHemMs = 400L
    const val HoldMs = 120L
    const val PullMs = 620L
    private const val StartMs = 700L
    private const val EndMs = 500L

    // Each step waits for the cloth to lie still, so a slow device just runs later.
    private val reserve =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 4600.milliseconds) { tapControl(Throw) }
            at(4700.milliseconds, lasts = 3000.milliseconds) { tapControl(PullDown) }
        }

    val all =
        listOf(
            Demo(
                "bedsheet.reserve",
                Res.string.demo_bedsheet,
                reserve,
                description = Res.string.demo_bedsheet_description,
                icon = Res.drawable.ic_demo_bedsheet,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
                tall = true,
            ) {
                BedsheetDemo(it)
            },
        )
}
