package dev.dimvlachos.lab.buttermeltdemo

import dev.dimvlachos.lab.buttermeltdemo.presentation.components.ButterMeltDemo
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_buttermelt
import dev.dimvlachos.lab.resources.demo_buttermelt_description
import dev.dimvlachos.lab.resources.ic_demo_buttermelt
import kotlin.time.Duration.Companion.milliseconds

internal object ButterMeltDemos {
    const val Tour = "tour"

    // The finger's pace, from the prototype's.
    const val ShowMs = 200L
    const val ReachMs = 520L
    const val GripMs = 120L
    const val SwipeMs = 760L
    const val SeeDropMs = 260L
    const val ToUndoMs = 620L
    const val TapMs = 130L
    const val SeeBackMs = 350L

    // Each step waits for what the butter does, so this is only what the script leaves room for.
    private val tour =
        demoScript(holdStart = 1000.milliseconds, holdEnd = 900.milliseconds) {
            at(0.milliseconds, lasts = 11000.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "buttermelt.undo",
                Res.string.demo_buttermelt,
                tour,
                description = Res.string.demo_buttermelt_description,
                icon = Res.drawable.ic_demo_buttermelt,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                ButterMeltDemo(it)
            },
        )
}
