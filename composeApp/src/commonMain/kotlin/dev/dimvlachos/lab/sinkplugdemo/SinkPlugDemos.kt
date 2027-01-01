package dev.dimvlachos.lab.sinkplugdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_sinkplug
import dev.dimvlachos.lab.resources.demo_sinkplug_description
import dev.dimvlachos.lab.resources.ic_demo_sinkplug
import dev.dimvlachos.lab.sinkplugdemo.presentation.components.SinkPlugDemo
import kotlin.time.Duration.Companion.milliseconds

internal object SinkPlugDemos {
    const val Tour = "tour"

    // The finger's pace, from the prototype's.
    const val ShowMs = 260L
    const val ReachMs = 750L
    const val AimMs = 120L
    const val TapMs = 110L
    const val LiftMs = 90L
    const val PullMs = 420L
    const val AwayMs = 520L
    const val SeeMs = 1500L
    const val BackMs = 650L
    const val LeaveMs = 600L

    // The prototype's closing tap and drag the other way round: the plug waits beside the drain
    // while the letters come back, which only a tap lets be seen.
    private val tour =
        demoScript(holdStart = 1300.milliseconds, holdEnd = 900.milliseconds) {
            at(0.milliseconds, lasts = 7000.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "sinkplug.clear",
                Res.string.demo_sinkplug,
                tour,
                description = Res.string.demo_sinkplug_description,
                icon = Res.drawable.ic_demo_sinkplug,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Text),
                tall = true,
            ) {
                SinkPlugDemo(it)
            },
        )
}
