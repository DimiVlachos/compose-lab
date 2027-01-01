package dev.dimvlachos.lab.knittedwooldemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.knittedwooldemo.presentation.components.KnittedWoolDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_knittedwool
import dev.dimvlachos.lab.resources.demo_knittedwool_description
import dev.dimvlachos.lab.resources.ic_demo_knittedwool
import kotlin.time.Duration.Companion.milliseconds

internal object KnittedWoolDemos {
    const val Tour = "tour"

    // The finger's pace, from the prototype's.
    const val ShowMs = 260L
    const val ReachMs = 620L
    const val TapMs = 150L
    const val SeeRaiseMs = 950L
    const val ThumbMs = 650L
    const val GripMs = 120L
    const val SweepMs = 1000L
    const val TopMs = 250L
    const val BackMs = 900L
    const val LetGoMs = 150L
    const val SeeNightMs = 1900L
    const val WoolMs = 650L
    const val PinchMs = 150L
    const val PullMs = 900L
    const val HeldMs = 200L
    const val SprungMs = 500L
    const val SeeDayMs = 1500L
    const val SeeLowerMs = 300L
    const val AwayMs = 450L

    // Each step waits for what the room does, so this is only what the script leaves room for.
    private val tour =
        demoScript(holdStart = 1000.milliseconds, holdEnd = 900.milliseconds) {
            at(0.milliseconds, lasts = 16000.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "knittedwool.controls",
                Res.string.demo_knittedwool,
                tour,
                description = Res.string.demo_knittedwool_description,
                icon = Res.drawable.ic_demo_knittedwool,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
                tall = true,
            ) {
                KnittedWoolDemo(it)
            },
        )
}
