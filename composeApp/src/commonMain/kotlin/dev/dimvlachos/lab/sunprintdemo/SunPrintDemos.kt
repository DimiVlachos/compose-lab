package dev.dimvlachos.lab.sunprintdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_sunprint
import dev.dimvlachos.lab.resources.demo_sunprint_description
import dev.dimvlachos.lab.resources.ic_demo_sunprint
import dev.dimvlachos.lab.sunprintdemo.presentation.components.SunPrintDemo
import kotlin.time.Duration.Companion.milliseconds

internal object SunPrintDemos {
    const val Tour = "tour"

    // One step: the hand waits for the demo between its moves, so no fixed times would hold.
    private val share =
        demoScript(holdStart = 600.milliseconds, holdEnd = 600.milliseconds) {
            at(0.milliseconds, lasts = 27_000.milliseconds) { tapControl(Tour) }
        }

    val all =
        listOf(
            Demo(
                "sunprint.share",
                Res.string.demo_sunprint,
                share,
                description = Res.string.demo_sunprint_description,
                icon = Res.drawable.ic_demo_sunprint,
                tags = setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.Text),
                tall = true,
            ) {
                SunPrintDemo(it)
            },
        )
}
