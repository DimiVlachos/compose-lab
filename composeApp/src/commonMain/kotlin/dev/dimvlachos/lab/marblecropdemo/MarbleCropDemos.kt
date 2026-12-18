package dev.dimvlachos.lab.marblecropdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.core.presentation.components.marblecrop.MarbleCropState
import dev.dimvlachos.lab.marblecropdemo.presentation.components.MarbleCropDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_marblecrop
import dev.dimvlachos.lab.resources.demo_marblecrop_description
import dev.dimvlachos.lab.resources.ic_demo_marblecrop
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object MarbleCropDemos {
    const val Drive = "drive"
    const val Corner = "corner"
    const val Done = "done"
    const val Square = "square"
    const val Undo = "undo"
    const val Reset = "reset"

    // The prototype's finger, 1.3 times slower.
    const val ShowMs = 260L
    const val ToChiselMs = 975L
    const val DriveMs = 2210L
    const val HoldMs = 455L
    const val RestMs = 650L
    const val ToCornerMs = 1040L
    const val CornerMs = 1820L
    const val CornerHoldMs = 390L
    const val SeeMs = 910L
    const val ToButtonMs = 1040L
    const val PressMs = 170L
    const val SeePolishMs = 2990L
    const val ToResetMs = 1170L
    const val AsideMs = 910L

    val SquareWalkMs = (MarbleCropState.AspectSeconds * 1000).roundToLong()
    val UndoWalkMs = (MarbleCropState.UndoSeconds * 1000).roundToLong()
    val ResetWalkMs = (MarbleCropState.ResetSeconds * 1000).roundToLong()

    val DriveTakes = (ShowMs + ToChiselMs + DriveMs + HoldMs + RestMs).milliseconds
    val CornerTakes = (ToCornerMs + CornerMs + CornerHoldMs + SeeMs).milliseconds
    val DoneTakes = (ToButtonMs + PressMs + SeePolishMs).milliseconds
    val SquareTakes = (ToButtonMs + PressMs + SquareWalkMs + SeeMs).milliseconds
    val UndoTakes = (ToButtonMs + PressMs + UndoWalkMs + SeeMs).milliseconds
    val ResetTakes = (ToResetMs + PressMs + maxOf(AsideMs + ShowMs, ResetWalkMs)).milliseconds

    // Ends at the whole photo, so the clip loops. Each move waits for the stone before it, so a
    // slow device just runs later.
    private val crop =
        demoScript(holdStart = 900.milliseconds) {
            at(0.seconds, lasts = 4.6.seconds) { tapControl(Drive) }
            at(4.6.seconds, lasts = 4.2.seconds) { tapControl(Corner) }
            at(8.8.seconds, lasts = 4.2.seconds) { tapControl(Done) }
            at(13.seconds, lasts = 4.seconds) { tapControl(Square) }
            at(17.seconds, lasts = 3.5.seconds) { tapControl(Undo) }
            at(20.5.seconds, lasts = 3.2.seconds) { tapControl(Reset) }
            at(23.7.seconds, lasts = 200.milliseconds) { resetFeed() }
        }

    val all =
        listOf(
            Demo(
                "marblecrop.crop",
                Res.string.demo_marblecrop,
                crop,
                description = Res.string.demo_marblecrop_description,
                icon = Res.drawable.ic_demo_marblecrop,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                MarbleCropDemo(it)
            },
        )
}
