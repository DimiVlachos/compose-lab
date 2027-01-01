package dev.dimvlachos.lab.puffernylondemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.puffernylondemo.presentation.components.PufferNylonDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_puffernylon
import dev.dimvlachos.lab.resources.demo_puffernylon_description
import dev.dimvlachos.lab.resources.ic_demo_puffernylon
import kotlin.time.Duration.Companion.milliseconds

internal object PufferNylonDemos {
    const val Tour = "tour"

    // The finger's pace, from the prototype's.
    const val ShowMs = 260L
    const val ToPlayMs = 700L
    const val PlayHeldMs = 620L
    const val ListenMs = 1100L
    const val ToVolumeMs = 700L
    const val GripMs = 160L
    const val SweepMs = 1300L
    const val TopMs = 250L
    const val BackMs = 1100L
    const val LetGoMs = 350L
    const val ToCoverMs = 800L
    const val PinchMs = 180L
    const val SwipeMs = 1500L
    const val SeeCreasesMs = 900L
    const val ToPauseMs = 800L
    const val PauseHeldMs = 180L
    const val GlideMs = 300L
    const val AwayMs = 600L

    // Each step waits for what the player does, so this is only what the script leaves room for.
    private val tour =
        demoScript(holdStart = 1000.milliseconds, holdEnd = 900.milliseconds) {
            at(0.milliseconds, lasts = 13000.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "puffernylon.player",
                Res.string.demo_puffernylon,
                tour,
                description = Res.string.demo_puffernylon_description,
                icon = Res.drawable.ic_demo_puffernylon,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
                tall = true,
            ) {
                PufferNylonDemo(it)
            },
        )
}
