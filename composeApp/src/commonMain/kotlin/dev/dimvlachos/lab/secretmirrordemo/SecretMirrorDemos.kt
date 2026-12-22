package dev.dimvlachos.lab.secretmirrordemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_secretmirror
import dev.dimvlachos.lab.resources.demo_secretmirror_description
import dev.dimvlachos.lab.resources.ic_demo_secretmirror
import dev.dimvlachos.lab.secretmirrordemo.presentation.components.SecretMirrorDemo
import kotlin.time.Duration.Companion.milliseconds

internal object SecretMirrorDemos {
    const val Hide = "hide"
    const val Read = "read"
    const val Show = "show"

    // The prototype's finger, 1.3 times slower, with its 0.2 s fade.
    const val ShowMs = 260L
    const val StartMs = 1430L
    const val ToEyeMs = 1040L
    const val PressMs = 182L
    const val AwayMs = 910L
    const val SettleMs = 1430L
    const val ToMirrorMs = 910L
    const val GrabMs = 195L
    const val FirstLegMs = 2210L
    const val HoldMs = 1950L
    const val SecondLegMs = 2860L
    const val PutAwayMs = 1690L
    const val RestMs = 1430L
    const val BackToEyeMs = 780L
    const val EndMs = 390L

    // Each step waits for the ink before it, so a slow device just runs later.
    private val reveal =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 4000.milliseconds) { tapControl(Hide) }
            at(4100.milliseconds, lasts = 13300.milliseconds) { tapControl(Read) }
            at(17500.milliseconds, lasts = 5200.milliseconds) { tapControl(Show) }
        }

    val all =
        listOf(
            Demo(
                "secretmirror.reveal",
                Res.string.demo_secretmirror,
                reveal,
                description = Res.string.demo_secretmirror_description,
                icon = Res.drawable.ic_demo_secretmirror,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text),
                tall = true,
            ) {
                SecretMirrorDemo(it)
            },
        )
}
