package dev.dimvlachos.lab.coldbreathdemo

import dev.dimvlachos.lab.coldbreathdemo.presentation.components.ColdBreathDemo
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_coldbreath
import dev.dimvlachos.lab.resources.demo_coldbreath_description
import dev.dimvlachos.lab.resources.ic_demo_coldbreath
import kotlin.time.Duration.Companion.milliseconds

internal object ColdBreathDemos {
    const val Play = "play"
    const val Pull = "pull"
    const val Push = "push"
    const val Rewind = "rewind"

    // The finger's own times, the prototype's.
    const val ShowMs = 260L
    const val ToButtonMs = 900L
    const val PressMs = 170L
    const val ReachMs = 700L
    const val GripMs = 180L
    const val PullMs = 1500L
    const val LookMs = 250L
    const val BackMs = 800L
    const val DownMs = 1400L
    const val TakeMs = 400L
    const val TakeGripMs = 150L
    const val PushMs = 2400L
    const val ToScrubberMs = 600L
    const val ScrubMs = 900L

    // Each step waits for the one before it, and for what the film shows, not for a time.
    private val captions =
        demoScript(holdStart = 600.milliseconds, holdEnd = 1200.milliseconds) {
            at(0.milliseconds, lasts = 100.milliseconds) { resetFeed() }
            at(100.milliseconds, lasts = 2900.milliseconds) { tapControl(Play) }
            at(3000.milliseconds, lasts = 8400.milliseconds) { tapControl(Pull) }
            at(11400.milliseconds, lasts = 4600.milliseconds) { tapControl(Push) }
            at(16000.milliseconds, lasts = 2000.milliseconds) { tapControl(Rewind) }
        }

    val all =
        listOf(
            Demo(
                "coldbreath.captions",
                Res.string.demo_coldbreath,
                captions,
                description = Res.string.demo_coldbreath_description,
                icon = Res.drawable.ic_demo_coldbreath,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text, DemoTag.Motion),
                tall = true,
            ) {
                ColdBreathDemo(it)
            },
        )
}
