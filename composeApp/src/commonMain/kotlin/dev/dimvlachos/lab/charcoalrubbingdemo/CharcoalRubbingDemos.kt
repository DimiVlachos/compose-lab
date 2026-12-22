package dev.dimvlachos.lab.charcoalrubbingdemo

import dev.dimvlachos.lab.charcoalrubbingdemo.presentation.components.CharcoalRubbingDemo
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_charcoalrubbing
import dev.dimvlachos.lab.resources.demo_charcoalrubbing_description
import dev.dimvlachos.lab.resources.ic_demo_charcoalrubbing
import kotlin.time.Duration.Companion.milliseconds

internal object CharcoalRubbingDemos {
    const val Id = "charcoalrubbing.copy"

    const val Drape = "drape"
    const val Rub = "rub"
    const val Lift = "lift"
    const val Undo = "undo"
    const val Away = "away"

    // The prototype's runDemo() finger and its waits.
    const val ShowMs = 200L
    const val ToPressMs = 750L
    const val PressMs = 140L
    const val DrapeMs = 1500L
    const val FirstLegMs = 850L
    const val SecondLegMs = 800L
    const val LastLegMs = 750L
    const val RestMs = 250L
    const val BeforeLiftMs = 500L
    const val LiftMs = 1500L
    const val AsideAfterLiftMs = 800L
    const val SeeCopiedMs = 2200L
    const val UndoMs = 1500L
    const val AsideAfterUndoMs = 700L
    const val SeeBackMs = 900L

    // About what the sheet takes to come to rest once let go.
    private const val SettleMs = 700L

    private const val Press = ToPressMs + PressMs
    val DrapeTakes = (Press + DrapeMs + SettleMs).milliseconds
    val RubTakes =
        (2 * (Press + FirstLegMs + SecondLegMs + LastLegMs + RestMs) + BeforeLiftMs).milliseconds
    val LiftTakes =
        (Press + LiftMs + AsideAfterLiftMs + ShowMs + SettleMs + SeeCopiedMs).milliseconds
    val UndoTakes = (Press + UndoMs + AsideAfterUndoMs + ShowMs + SettleMs + SeeBackMs).milliseconds
    val AwayTakes = SettleMs.milliseconds

    private val copy =
        demoScript(holdStart = 1000.milliseconds) {
            var t = 0.milliseconds
            at(t, lasts = DrapeTakes) { tapControl(Drape) }
            t += DrapeTakes
            at(t, lasts = RubTakes) { tapControl(Rub) }
            t += RubTakes
            at(t, lasts = LiftTakes) { tapControl(Lift) }
            t += LiftTakes
            at(t, lasts = UndoTakes) { tapControl(Undo) }
            t += UndoTakes
            at(t, lasts = AwayTakes) { tapControl(Away) }
        }

    val all =
        listOf(
            Demo(
                Id,
                Res.string.demo_charcoalrubbing,
                copy,
                description = Res.string.demo_charcoalrubbing_description,
                icon = Res.drawable.ic_demo_charcoalrubbing,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text),
                tall = true,
            ) {
                CharcoalRubbingDemo(it)
            },
        )
}
