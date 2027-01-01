package dev.dimvlachos.lab.punchedcalendardemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarCell
import dev.dimvlachos.lab.punchedcalendardemo.presentation.components.PunchedCalendarDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_punchedcalendar
import dev.dimvlachos.lab.resources.demo_punchedcalendar_description
import dev.dimvlachos.lab.resources.ic_demo_punchedcalendar
import kotlin.time.Duration.Companion.milliseconds

internal object PunchedCalendarEvent {
    // Tuesday, Jan 5.
    val Date = CalendarCell(1, 2)
    const val Title = "Pottery class"
    const val Time = "6 PM"
}

internal object PunchedCalendarDemos {
    const val Tour = "tour"

    // The finger's pace, from the prototype's.
    const val ShowMs = 260L
    const val ReachMs = 600L
    const val MoveMs = 450L
    const val TapMs = 110L
    const val PressMs = 120L
    const val AimMs = 150L
    const val FoldMs = 1700L
    const val RefoldMs = 1200L
    const val OpenMs = 2100L
    const val DropMs = 800L
    const val RubMs = 1100L
    const val SeeMs = 650L
    const val SeeRuleMs = 900L
    const val SeeSkipMs = 1400L
    const val GoMs = 400L

    // Each step waits for what the page does, so this is only what the script leaves room for.
    private val tour =
        demoScript(holdStart = 900.milliseconds, holdEnd = 600.milliseconds) {
            at(0.milliseconds, lasts = 34000.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "punchedcalendar.repeat",
                Res.string.demo_punchedcalendar,
                tour,
                description = Res.string.demo_punchedcalendar_description,
                icon = Res.drawable.ic_demo_punchedcalendar,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.ThreeD, DemoTag.Motion),
                tall = true,
            ) {
                PunchedCalendarDemo(it)
            },
        )
}
