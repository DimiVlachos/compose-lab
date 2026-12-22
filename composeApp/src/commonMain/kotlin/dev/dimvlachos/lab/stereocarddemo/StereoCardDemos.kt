package dev.dimvlachos.lab.stereocarddemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_stereocard
import dev.dimvlachos.lab.resources.demo_stereocard_description
import dev.dimvlachos.lab.resources.ic_demo_stereocard
import dev.dimvlachos.lab.stereocarddemo.presentation.components.StereoCardDemo
import kotlin.time.Duration.Companion.milliseconds

internal object StereoCardDemos {
    const val Merge = "merge"
    const val Keep = "keep"
    const val Undo = "undo"

    // The prototype's finger and its own times.
    const val FadeMs = 200L
    const val ToPrintMs = 800L
    const val PressMs = 140L
    const val HalfwayMs = 1500L
    const val SeeDoubleMs = 650L
    const val ToFuseMs = 1100L
    const val SeeFuseMs = 350L
    const val ToLockMs = 1000L
    const val SeeLockMs = 500L
    const val LookRightMs = 1000L
    const val LookLeftMs = 1500L
    const val LookBackMs = 900L
    const val LiftMs = 60L
    const val SeeDepthMs = 1100L
    const val ToButtonMs = 800L
    const val ToRowMs = 1000L
    const val SeeRowMs = 1100L

    // One slide to the lock and a look around in the same press, Keep one, then Pull apart on the
    // row, which leaves the screen as it began.
    private val merge =
        demoScript(holdStart = 900.milliseconds, holdEnd = 1900.milliseconds) {
            at(0.milliseconds, lasts = 10800.milliseconds) { tapControl(Merge) }
            at(10800.milliseconds, lasts = 1200.milliseconds) { tapControl(Keep) }
            at(12000.milliseconds, lasts = 2600.milliseconds) { tapControl(Undo) }
        }

    val all =
        listOf(
            Demo(
                "stereocard.merge",
                Res.string.demo_stereocard,
                merge,
                description = Res.string.demo_stereocard_description,
                icon = Res.drawable.ic_demo_stereocard,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Motion),
                tall = true,
            ) {
                StereoCardDemo(it)
            },
        )
}
