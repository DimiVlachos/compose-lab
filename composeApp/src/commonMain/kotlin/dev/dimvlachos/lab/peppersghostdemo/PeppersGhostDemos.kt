package dev.dimvlachos.lab.peppersghostdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.peppersghostdemo.presentation.components.PeppersGhostDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_peppersghost
import dev.dimvlachos.lab.resources.demo_peppersghost_description
import dev.dimvlachos.lab.resources.ic_demo_peppersghost
import kotlin.time.Duration.Companion.milliseconds

internal object PeppersGhostDemos {
    const val Lift = "lift"
    const val Move = "move"
    const val Velvets = "velvets"
    const val Lower = "lower"

    // The prototype's finger, and two velvets tapped while the chair is lit.
    const val ShowMs = 200L
    const val StartMs = 1200L
    const val ToPillMs = 800L
    const val PressMs = 160L
    const val ToGhostMs = 2300L
    const val SeeGhostMs = 1100L
    const val ToLightMs = 2100L
    const val HeldMs = 250L
    const val SeeLitMs = 700L
    const val ToChairMs = 700L
    const val CarryMs = 1500L
    const val SeeMovedMs = 600L
    const val ToSwatchMs = 700L
    const val SeeVelvetMs = 1500L
    const val BackToPillMs = 750L
    const val DownToGhostMs = 1900L
    const val SeeAgainMs = 500L
    const val DownMs = 2200L
    const val LiftMs = 200L
    const val EndMs = 600L

    // Each step waits for the page before it, so a slow device just runs later.
    private val tour =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 8000.milliseconds) { tapControl(Lift) }
            at(8000.milliseconds, lasts = 5200.milliseconds) { tapControl(Move) }
            at(13200.milliseconds, lasts = 5200.milliseconds) { tapControl(Velvets) }
            at(18400.milliseconds, lasts = 7600.milliseconds) { tapControl(Lower) }
        }

    val all =
        listOf(
            Demo(
                "peppersghost.room",
                Res.string.demo_peppersghost,
                tour,
                description = Res.string.demo_peppersghost_description,
                icon = Res.drawable.ic_demo_peppersghost,
                tags = setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.ThreeD),
                tall = true,
            ) {
                PeppersGhostDemo(it)
            },
        )
}
