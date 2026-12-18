package dev.dimvlachos.lab.watermarkdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_watermark
import dev.dimvlachos.lab.resources.demo_watermark_description
import dev.dimvlachos.lab.resources.ic_demo_watermark
import dev.dimvlachos.lab.watermarkdemo.presentation.components.WatermarkDemo
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object WatermarkDemos {
    const val Lift = "lift"
    const val Lower = "lower"

    // The prototype's runDemo, 1.3 times slower, as the rest of the motion is.
    const val StartMs = 1300L
    const val ToBubbleMs = 1170L
    const val HoldMs = 845L
    const val LiftUpMs = 2080L
    const val LiftDp = 175f
    const val LetGoMs = 325L
    const val AsideMs = 1040L
    const val InLightMs = 4160L
    const val ToSheetMs = 1040L
    const val GripMs = 182L
    const val DragDownMs = 1170L
    const val LowerDp = 120f
    const val AwayMs = 910L
    const val RestMs = 650L

    val LiftTakes = (ToBubbleMs + HoldMs + LiftUpMs + LetGoMs + AsideMs + 200).milliseconds
    val LowerTakes =
        (InLightMs + ToSheetMs + GripMs + DragDownMs + AwayMs + 200 + 1300 + RestMs).milliseconds
    val LowerAt = 6.seconds
    val ResetAt = 16.5.seconds

    // Each move waits for the sheet before it, so a slow device just runs later; the reset hands
    // the message back down if a stopped run left it up, so the clip loops.
    private val info =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = 1.2.seconds) {
            at(0.seconds, lasts = LiftTakes) { tapControl(Lift) }
            at(LowerAt, lasts = LowerTakes) { tapControl(Lower) }
            at(ResetAt, lasts = 200.milliseconds) { resetFeed() }
        }

    val all =
        listOf(
            Demo(
                "watermark.info",
                Res.string.demo_watermark,
                info,
                description = Res.string.demo_watermark_description,
                icon = Res.drawable.ic_demo_watermark,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Physics),
                tall = true,
            ) {
                WatermarkDemo(it)
            },
        )
}
