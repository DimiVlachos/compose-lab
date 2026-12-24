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
    const val Walk = "walk"
    const val Sweep = "sweep"
    const val Brush = "brush"
    const val Stop = "stop"
    const val Share = "share"

    // The prototype's finger, 1.3 times slower.
    const val WalkMs = 2100L
    const val ShowMs = 260L
    const val ToBrushMs = 1040L
    const val PressMs = 208L
    const val ToTrailMs = 1170L
    const val BackMs = 2990L
    const val HoldMs = 286L
    const val SeeSweptMs = 1950L
    const val AsideMs = 650L
    const val SeeBrushedMs = 4300L
    const val SeeBuriedMs = 4000L
    const val SeeSharedMs = 5200L
    private const val SweepMs = ShowMs + ToBrushMs + PressMs + ToTrailMs + BackMs + HoldMs + ShowMs
    private const val TapMs = ToBrushMs + PressMs + AsideMs
    private val steps =
        listOf(
            Walk to WalkMs,
            Sweep to SweepMs + SeeSweptMs,
            Brush to ShowMs + TapMs + SeeBrushedMs,
            Stop to TapMs + SeeBuriedMs,
            Share to TapMs + ShowMs + SeeSharedMs,
        )

    // Part of the trail by hand, all of it with a tap on the brush, then Stop and Share again. The
    // brush goes first: Share again fills the hour, and leaves it no time to add.
    private val share =
        demoScript(holdStart = 1300.milliseconds, holdEnd = 1300.milliseconds) {
            var t = 0L
            for ((control, ms) in steps) {
                at(t.milliseconds, lasts = ms.milliseconds) { tapControl(control) }
                t += ms
            }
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
