package dev.dimvlachos.lab.pianorolldemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.pianorolldemo.presentation.components.PianoRollDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_pianoroll
import dev.dimvlachos.lab.resources.demo_pianoroll_description
import dev.dimvlachos.lab.resources.ic_demo_pianoroll
import kotlin.time.Duration.Companion.milliseconds

internal object PianoRollDemos {
    const val Listen = "listen"
    const val Rewind = "rewind"
    const val Pause = "pause"
    const val Done = "done"

    // The prototype's finger, 1.3 times slower.
    const val ShowMs = 260L
    const val ToButtonMs = 1040L
    const val PressMs = 170L
    const val AsideMs = 910L
    const val GripMs = 208L
    const val PullMs = 2990L
    const val TurnMs = 585L
    const val PushMs = 1300L
    const val SeePunchMs = 3380L
    const val SeePausedMs = 1690L
    const val SeePlayingMs = 1690L

    // Longer than the longest way to the pull: the wait for the voice and the first words.
    const val RewindWaitMs = 20_000L

    // Each step waits for the one before it, so a slow voice just runs later.
    private val listen =
        demoScript(holdStart = 1430.milliseconds, holdEnd = 1560.milliseconds) {
            at(0.milliseconds, lasts = 100.milliseconds) { resetFeed() }
            at(100.milliseconds, lasts = 2900.milliseconds) { tapControl(Listen) }
            at(3100.milliseconds, lasts = 19000.milliseconds) { tapControl(Rewind) }
            at(22200.milliseconds, lasts = 5200.milliseconds) { tapControl(Pause) }
            at(27400.milliseconds, lasts = 2800.milliseconds) { tapControl(Done) }
        }

    val all =
        listOf(
            Demo(
                "pianoroll.listen",
                Res.string.demo_pianoroll,
                listen,
                description = Res.string.demo_pianoroll_description,
                icon = Res.drawable.ic_demo_pianoroll,
                tags = setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.Text),
                tall = true,
            ) {
                PianoRollDemo(it)
            },
        )
}
