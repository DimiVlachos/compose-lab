package dev.dimvlachos.lab.movingstripesdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.movingstripesdemo.presentation.components.MovingStripesDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_movingstripes
import dev.dimvlachos.lab.resources.demo_movingstripes_description
import dev.dimvlachos.lab.resources.ic_demo_movingstripes
import kotlin.time.Duration.Companion.milliseconds

internal object MovingStripesDemos {
    const val Pull = "pull"
    const val Flick = "flick"
    const val Off = "off"

    // The prototype's finger.
    const val ToTapeMs = 800L
    const val GripBeforePullMs = 180L
    const val AcrossMs = 2300L
    const val AcrossRestMs = 500L
    const val BackMs = 1200L
    const val BackRestMs = 350L
    const val AsideMs = 550L
    const val GripBeforeFlickMs = 120L
    const val FlickMs = 520L
    const val SeenMs = 500L
    const val ToButtonMs = 700L
    const val PressMs = 130L
    const val LeaveMs = 500L

    // The flick and the slide home wait for the sheet to stop, so their times are the physics'.
    private val ride =
        demoScript(holdStart = 1100.milliseconds, holdEnd = 600.milliseconds) {
            at(0.milliseconds, lasts = 5500.milliseconds) { tapControl(Pull) }
            at(5500.milliseconds, lasts = 6400.milliseconds) { tapControl(Flick) }
            at(11900.milliseconds, lasts = 6500.milliseconds) { tapControl(Off) }
        }

    val all =
        listOf(
            Demo(
                "movingstripes.preview",
                Res.string.demo_movingstripes,
                ride,
                description = Res.string.demo_movingstripes_description,
                icon = Res.drawable.ic_demo_movingstripes,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Motion),
                tall = true,
            ) {
                MovingStripesDemo(it)
            },
        )
}
