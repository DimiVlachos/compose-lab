package dev.dimvlachos.lab.leafveinsdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.leafveinsdemo.presentation.components.LeafVeinsDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_leafveins
import dev.dimvlachos.lab.resources.demo_leafveins_description
import dev.dimvlachos.lab.resources.ic_demo_leafveins
import kotlin.time.Duration.Companion.milliseconds

internal object LeafVeinsDemos {
    const val Pinch = "pinch"
    const val Slide = "slide"
    const val Button = "button"
    const val Top = "top"

    // The prototype's waits and moves.
    const val ShowMs = 260L
    const val LandMs = 350L
    const val PressMs = 200L
    const val PinchHalfMs = 1700L
    const val SeeRowsMs = 350L
    const val PinchCloseMs = 1500L
    const val LiftMs = 250L
    const val SeeOutlineMs = 900L
    const val SettleMs = 300L
    const val HoldFirstMs = 450L
    const val SlideMs = 480L
    const val SeeVeinMs = 330L
    const val SeeFourthMs = 700L
    const val SeeArticleMs = 1000L
    const val GripMs = 150L
    const val UpMs = 1500L
    const val SeeUpMs = 400L
    const val DownMs = 1400L
    const val ReachMs = 500L
    const val SwipeMs = 420L
    const val ToTopMs = 900L

    // Each step waits for the one before it, so a slow bake just runs the rest later.
    private val outline =
        demoScript(holdStart = 1100.milliseconds, holdEnd = 1000.milliseconds) {
            at(0.milliseconds, lasts = 100.milliseconds) { resetFeed() }
            at(100.milliseconds, lasts = 5900.milliseconds) { tapControl(Pinch) }
            at(6000.milliseconds, lasts = 7300.milliseconds) { tapControl(Slide) }
            at(13300.milliseconds, lasts = 4700.milliseconds) { tapControl(Button) }
            at(18000.milliseconds, lasts = 2400.milliseconds) { tapControl(Top) }
        }

    val all =
        listOf(
            Demo(
                "leafveins.outline",
                Res.string.demo_leafveins,
                outline,
                description = Res.string.demo_leafveins_description,
                icon = Res.drawable.ic_demo_leafveins,
                tags =
                    setOf(
                        DemoTag.Gesture,
                        DemoTag.Motion,
                        DemoTag.Canvas,
                        DemoTag.Text,
                        DemoTag.Navigation,
                    ),
                tall = true,
            ) {
                LeafVeinsDemo(it)
            },
        )
}
