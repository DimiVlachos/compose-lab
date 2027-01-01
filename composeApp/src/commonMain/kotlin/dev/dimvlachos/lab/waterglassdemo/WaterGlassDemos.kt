package dev.dimvlachos.lab.waterglassdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_waterglass
import dev.dimvlachos.lab.resources.demo_waterglass_description
import dev.dimvlachos.lab.resources.ic_demo_waterglass
import dev.dimvlachos.lab.waterglassdemo.presentation.components.WaterGlassDemo
import kotlin.time.Duration.Companion.milliseconds

internal object WaterGlassDemos {
    const val Slide = "slide"
    const val Back = "back"

    const val StartMs = 1100L
    const val ToGlassMs = 650
    const val PressMs = 160L
    const val SlideMs = 2300
    const val SetDownMs = 120L
    const val AwayMs = 450
    const val RestMs = 1300L
    const val ToTapMs = 550
    const val TapMs = 110L
    const val LiftMs = 160L
    const val EndMs = 1500L

    // Each step waits for the glass to stand still, so a slow device just runs later.
    private val tour =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 5000.milliseconds) { tapControl(Slide) }
            at(5100.milliseconds, lasts = 1300.milliseconds) { tapControl(Back) }
        }

    val all =
        listOf(
            Demo(
                "waterglass.swap",
                Res.string.demo_waterglass,
                tour,
                description = Res.string.demo_waterglass_description,
                icon = Res.drawable.ic_demo_waterglass,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Text),
                tall = true,
            ) {
                WaterGlassDemo(it)
            },
        )
}
