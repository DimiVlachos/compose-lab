package dev.dimvlachos.lab.geodedemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.geodedemo.presentation.components.GeodeDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_geode
import dev.dimvlachos.lab.resources.demo_geode_description
import dev.dimvlachos.lab.resources.ic_demo_geode
import kotlin.time.Duration.Companion.milliseconds

internal object GeodeDemos {
    const val Open = "open"
    const val Light = "light"
    const val Photo = "photo"
    const val Shut = "shut"

    // The prototype's finger.
    const val StartMs = 1200L
    const val ToSeamMs = 800L
    const val SettleMs = 120L
    const val PressMs = 260L
    const val TraceMs = 950L
    const val OpenedMs = 2050L
    const val ToStoneMs = 500L
    const val GrabMs = 250L
    const val FirstSweepMs = 1100L
    const val SecondSweepMs = 1500L
    const val RestMs = 350L
    const val ToCrystalMs = 600L
    const val LookMs = 2560L
    const val ToPhotoMs = 400L
    const val BackMs = 1000L
    const val ToTopMs = 650L
    const val PushMs = 1000L
    const val EndMs = 1400L

    // Each step waits for the stone's move before it, so a slow device just runs later.
    private val unlock =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 4400.milliseconds) { tapControl(Open) }
            at(4500.milliseconds, lasts = 3600.milliseconds) { tapControl(Light) }
            at(8200.milliseconds, lasts = 4700.milliseconds) { tapControl(Photo) }
            at(13000.milliseconds, lasts = 2400.milliseconds) { tapControl(Shut) }
        }

    val all =
        listOf(
            Demo(
                "geode.album",
                Res.string.demo_geode,
                unlock,
                description = Res.string.demo_geode_description,
                icon = Res.drawable.ic_demo_geode,
                tags = setOf(DemoTag.Gesture, DemoTag.ThreeD, DemoTag.Motion),
                tall = true,
            ) {
                GeodeDemo(it)
            },
        )
}
