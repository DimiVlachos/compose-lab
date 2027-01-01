package dev.dimvlachos.lab.ribbedglassdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_ribbedglass
import dev.dimvlachos.lab.resources.demo_ribbedglass_description
import dev.dimvlachos.lab.resources.ic_demo_ribbedglass
import dev.dimvlachos.lab.ribbedglassdemo.presentation.components.RibbedGlassDemo
import kotlin.time.Duration.Companion.milliseconds

internal object RibbedGlassDemos {
    const val Scroll = "scroll"
    const val Lens = "lens"
    const val Door = "door"
    const val Window = "window"
    const val Push = "push"

    const val StartMs = 900L
    const val ShownMs = 300L
    const val SwipeMs = 1100L
    const val TurnMs = 80L
    const val SettleMs = 120L
    const val ToBarMs = 500L
    const val ToSavedMs = 1300L
    const val OnSavedMs = 250L
    const val BackMs = 1100L
    const val SetDownMs = 100L
    const val RestMs = 300L
    const val ToDotsMs = 600L
    const val TapMs = 90L
    const val OpenedMs = 800L
    const val ToGlassMs = 450L
    const val HoldMs = 700L
    const val PeekMs = 900L
    const val LookMs = 400L
    const val ToGripMs = 450L
    const val PushMs = 480L
    const val EndMs = 900L

    // Each step waits for the glass before it, so a slow device just runs later.
    private val tour =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 3000.milliseconds) { tapControl(Scroll) }
            at(3100.milliseconds, lasts = 3800.milliseconds) { tapControl(Lens) }
            at(7000.milliseconds, lasts = 1600.milliseconds) { tapControl(Door) }
            at(8700.milliseconds, lasts = 3000.milliseconds) { tapControl(Window) }
            at(11800.milliseconds, lasts = 1500.milliseconds) { tapControl(Push) }
        }

    val all =
        listOf(
            Demo(
                "ribbedglass.bars",
                Res.string.demo_ribbedglass,
                tour,
                description = Res.string.demo_ribbedglass_description,
                icon = Res.drawable.ic_demo_ribbedglass,
                tags = setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.Navigation),
                tall = true,
            ) {
                RibbedGlassDemo(it)
            },
        )
}
