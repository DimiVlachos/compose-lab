package dev.dimvlachos.lab.vanishingglassdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_vanishingglass
import dev.dimvlachos.lab.resources.demo_vanishingglass_description
import dev.dimvlachos.lab.resources.ic_demo_vanishingglass
import dev.dimvlachos.lab.vanishingglassdemo.presentation.components.VanishingGlassDemo
import kotlin.time.Duration.Companion.milliseconds

internal object VanishingGlassDemos {
    const val Circle = "circle"
    const val Pour = "pour"
    const val Bring = "bring"

    // The prototype's finger, at its own pace.
    const val FadeMs = 250L
    const val ToFigureMs = 800L
    const val PressMs = 120L
    const val CircleMs = 1700L
    const val AfterCircleMs = 250L
    const val ToRestMs = 1000L
    const val OnGlassMs = 700L
    const val GrabMs = 140L
    const val ToWaistMs = 2300L
    const val HoldMs = 900L
    const val PastHeadMs = 1500L
    const val AwayMs = 500L
    const val GoneMs = 1500L
    const val ToTopMs = 650L
    const val PullDownMs = 2600L
    const val RestMs = 500L
    const val ToGlassMs = 750L
    const val TapMs = 130L
    const val AfterTapMs = 250L
    const val PutAwayMs = 700L
    const val EndMs = 300L
    private const val StartMs = 1200L

    // Each step waits for the oil and the glass before it, so a slow device just runs later.
    private val erase =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 5200.milliseconds) { tapControl(Circle) }
            at(5300.milliseconds, lasts = 8000.milliseconds) { tapControl(Pour) }
            at(13400.milliseconds, lasts = 7200.milliseconds) { tapControl(Bring) }
        }

    val all =
        listOf(
            Demo(
                "vanishingglass.erase",
                Res.string.demo_vanishingglass,
                erase,
                description = Res.string.demo_vanishingglass_description,
                icon = Res.drawable.ic_demo_vanishingglass,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                VanishingGlassDemo(it)
            },
        )
}
