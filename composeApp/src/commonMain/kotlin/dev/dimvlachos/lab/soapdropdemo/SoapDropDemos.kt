package dev.dimvlachos.lab.soapdropdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_soapdrop
import dev.dimvlachos.lab.resources.demo_soapdrop_description
import dev.dimvlachos.lab.resources.ic_demo_soapdrop
import dev.dimvlachos.lab.soapdropdemo.presentation.components.SoapDropDemo
import kotlin.time.Duration.Companion.milliseconds

internal object SoapDropDemos {
    const val Tour = "tour"

    const val ShowMs = 200L
    const val ReachMs = 620L
    const val PressMs = 130L
    const val BeatMs = 260L
    const val GoneMs = 1700L
    const val SeeMs = 1500L
    const val LowerMs = 700L
    const val LiftMs = 240L

    private val tour =
        demoScript(holdStart = 1100.milliseconds, holdEnd = 1300.milliseconds) {
            at(0.milliseconds, lasts = 9700.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "soapdrop.controls",
                Res.string.demo_soapdrop,
                tour,
                description = Res.string.demo_soapdrop_description,
                icon = Res.drawable.ic_demo_soapdrop,
                tags =
                    setOf(
                        DemoTag.Gesture,
                        DemoTag.Physics,
                        DemoTag.Motion,
                        DemoTag.Canvas,
                        DemoTag.Text,
                    ),
                tall = true,
            ) {
                SoapDropDemo(it)
            },
        )
}
