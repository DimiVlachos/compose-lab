package dev.dimvlachos.lab.snowfootprintsdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_snowfootprints
import dev.dimvlachos.lab.resources.demo_snowfootprints_description
import dev.dimvlachos.lab.resources.ic_demo_snowfootprints
import dev.dimvlachos.lab.snowfootprintsdemo.presentation.components.SnowFootprintsDemo
import kotlin.time.Duration.Companion.milliseconds

internal object SnowFootprintsDemos {
    const val Sweep = "sweep"

    // The prototype's finger, 1.3 times slower.
    const val ShowMs = 260L
    const val ToBrushMs = 1040L
    const val PressMs = 208L
    const val ToTrailMs = 1170L
    const val BackMs = 2990L
    const val HoldMs = 286L
    const val SeeSweptMs = 1950L
    private const val SweepMs = ShowMs + ToBrushMs + PressMs + ToTrailMs + BackMs + HoldMs + ShowMs

    private val share =
        demoScript(holdStart = 3400.milliseconds, holdEnd = 1950.milliseconds) {
            at(0.milliseconds, lasts = SweepMs.milliseconds) { tapControl(Sweep) }
        }

    val all =
        listOf(
            Demo(
                "snowfootprints.share",
                Res.string.demo_snowfootprints,
                share,
                description = Res.string.demo_snowfootprints_description,
                icon = Res.drawable.ic_demo_snowfootprints,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                SnowFootprintsDemo(it)
            },
        )
}
