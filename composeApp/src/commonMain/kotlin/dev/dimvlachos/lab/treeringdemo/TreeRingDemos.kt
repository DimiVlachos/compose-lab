package dev.dimvlachos.lab.treeringdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_treering
import dev.dimvlachos.lab.resources.demo_treering_description
import dev.dimvlachos.lab.resources.ic_demo_treering
import dev.dimvlachos.lab.treeringdemo.presentation.components.TreeRingDemo
import kotlin.time.Duration.Companion.milliseconds

internal object TreeRingDemos {
    const val Calendar = "calendar"
    const val Scrub = "scrub"
    const val Ring = "ring"
    const val Reopen = "reopen"
    const val Back = "back"

    // The prototype's finger, 1.3 times slower: 0.9 s to a button, pressed 130 ms, gone 260 ms
    // later; 0.9 s seeing the slice, 0.7 s to the rings, three legs of 0.9 s with 260 ms rests,
    // held 0.7 s, then 0.9 s before the tap; 1.2 s seeing the chat. Its fade is 0.2 s.
    const val ShowMs = 260L
    const val ToButtonMs = 1170L
    const val PressMs = 170L
    const val AfterPressMs = 338L
    const val SeeSliceMs = 1170L
    const val ToRingsMs = 910L
    const val LegMs = 1170L
    const val RestMs = 338L
    const val HoldMs = 910L
    const val SeeScrubMs = 1170L
    const val AsideMs = 910L
    const val SeeChatMs = 1560L

    // The calendar, a slow scrub inward across the rings, a tap on June 2025, the calendar again
    // where that left the chat, and ‹ to close it back there. Each step waits for the slice before
    // it, so a slow device just runs later.
    private val jump =
        demoScript(holdStart = 1300.milliseconds, holdEnd = SeeChatMs.milliseconds) {
            at(0.milliseconds, lasts = 4100.milliseconds) { tapControl(Calendar) }
            at(4200.milliseconds, lasts = 7800.milliseconds) { tapControl(Scrub) }
            at(12100.milliseconds, lasts = 3400.milliseconds) { tapControl(Ring) }
            at(15600.milliseconds, lasts = 5700.milliseconds) { tapControl(Reopen) }
            at(21400.milliseconds, lasts = 4900.milliseconds) { tapControl(Back) }
        }

    val all =
        listOf(
            Demo(
                "treering.jump",
                Res.string.demo_treering,
                jump,
                description = Res.string.demo_treering_description,
                icon = Res.drawable.ic_demo_treering,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text, DemoTag.Navigation),
                tall = true,
            ) {
                TreeRingDemo(it)
            },
        )
}
