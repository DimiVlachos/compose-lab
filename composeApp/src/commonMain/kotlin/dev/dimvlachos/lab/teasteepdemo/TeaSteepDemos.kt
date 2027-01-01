package dev.dimvlachos.lab.teasteepdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_teasteep
import dev.dimvlachos.lab.resources.demo_teasteep_description
import dev.dimvlachos.lab.resources.ic_demo_teasteep
import dev.dimvlachos.lab.teasteepdemo.presentation.components.TeaSteepDemo
import kotlin.time.Duration.Companion.milliseconds

internal object TeaSteepDemos {
    const val Pull = "pull"
    const val Lemon = "lemon"

    // The finger takes the bag by its middle and pulls this share of the whole pull.
    const val Grip = 52f
    const val Depth = .76f

    const val FadeMs = 200L
    const val ReachMs = 750L
    const val PressMs = 160L
    const val PullMs = 1900L
    const val LookMs = 900L
    const val AwayMs = 500L
    const val ToLemonMs = 700L
    const val SqueezeMs = 150L
    const val AfterSqueezeMs = 200L
    const val OffLemonMs = 600L
    private const val StartMs = 1100L
    private const val EndMs = 300L

    // Each step waits for the tea before it, so a slow device just runs later.
    private val steep =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 13000.milliseconds) { tapControl(Pull) }
            at(13100.milliseconds, lasts = 9500.milliseconds) { tapControl(Lemon) }
        }

    val all =
        listOf(
            Demo(
                "teasteep.warmth",
                Res.string.demo_teasteep,
                steep,
                description = Res.string.demo_teasteep_description,
                icon = Res.drawable.ic_demo_teasteep,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
                tall = true,
            ) {
                TeaSteepDemo(it)
            },
        )
}
