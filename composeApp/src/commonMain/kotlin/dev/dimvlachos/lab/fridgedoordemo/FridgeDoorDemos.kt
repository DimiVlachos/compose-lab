package dev.dimvlachos.lab.fridgedoordemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.fridgedoordemo.presentation.components.FridgeDoorDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_fridgedoor
import dev.dimvlachos.lab.resources.demo_fridgedoor_description
import dev.dimvlachos.lab.resources.ic_demo_fridgedoor
import kotlin.time.Duration.Companion.milliseconds

internal object FridgeDoorDemos {
    const val Open = "open"
    const val Shut = "shut"

    const val FadeMs = 250L
    const val ToPageMs = 450L
    const val PressMs = 160L
    const val SealMs = 480L
    const val FeelMs = 140L
    const val OpenMs = 1500L
    const val HoldMs = 100L
    const val AwayMs = 300L
    const val LightMs = 1900L
    const val GrabMs = 250L
    const val TakeMs = 140L
    const val PushMs = 1250L
    const val AfterShutMs = 300L
    private const val StartMs = 1100L
    private const val EndMs = 300L

    // Each step waits for the door before it, so a slow device just runs later.
    private val peek =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 4400.milliseconds) { tapControl(Open) }
            at(4500.milliseconds, lasts = 5200.milliseconds) { tapControl(Shut) }
        }

    val all =
        listOf(
            Demo(
                "fridgedoor.menu",
                Res.string.demo_fridgedoor,
                peek,
                description = Res.string.demo_fridgedoor_description,
                icon = Res.drawable.ic_demo_fridgedoor,
                tags = setOf(DemoTag.Gesture, DemoTag.ThreeD, DemoTag.Navigation),
                tall = true,
            ) {
                FridgeDoorDemo(it)
            },
        )
}
