package dev.dimvlachos.lab.singingglassesdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_singingglasses
import dev.dimvlachos.lab.resources.demo_singingglasses_description
import dev.dimvlachos.lab.resources.ic_demo_singingglasses
import dev.dimvlachos.lab.singingglassesdemo.presentation.components.SingingGlassesDemo
import kotlin.time.Duration.Companion.milliseconds

internal object SingingGlassesDemos {
    const val Id = "singingglasses.equalizer"

    const val Lift = "lift"
    const val Rims = "rims"
    const val Flat = "flat"
    const val Bass = "bass"
    const val Warm = "warm"

    // The prototype's finger, 1.3 times slower: 0.85 s to a glass, pressed 150 ms, a 1.1 s lift
    // held 220 ms; 0.9 s to the rims and 2.6 s along them; 0.8 s to a preset, pressed 130 ms; then
    // 2.1 s on Flat, 2.7 s on Bass and 0.6 s leaving Warm. Its fade is 0.2 s.
    const val ShowMs = 260L
    const val ToGlassMs = 1105L
    const val GrabMs = 195L
    const val LiftMs = 1430L
    const val RestMs = 286L
    const val AfterLiftMs = 650L
    const val ToRimMs = 1170L
    const val SlideMs = 3380L
    const val AfterSlideMs = 650L
    const val ToPresetMs = 1040L
    const val PressMs = 169L
    const val AsideMs = 650L
    const val SeeFlatMs = 2730L
    const val SeeBassMs = 3510L
    const val LeaveMs = 780L

    // The 3.6 kHz glass lifted to +7, a slide along the rims, then Flat, Bass and back to Warm.
    // Each step waits for the water to settle, so a slow device just runs later.
    private val equalize =
        demoScript(holdStart = 1430.milliseconds, holdEnd = 2210.milliseconds) {
            at(0.milliseconds, lasts = 4000.milliseconds) { tapControl(Lift) }
            at(4100.milliseconds, lasts = 5200.milliseconds) { tapControl(Rims) }
            at(9400.milliseconds, lasts = 4600.milliseconds) { tapControl(Flat) }
            at(14100.milliseconds, lasts = 4800.milliseconds) { tapControl(Bass) }
            at(19000.milliseconds, lasts = 2300.milliseconds) { tapControl(Warm) }
        }

    val all =
        listOf(
            Demo(
                Id,
                Res.string.demo_singingglasses,
                equalize,
                description = Res.string.demo_singingglasses_description,
                icon = Res.drawable.ic_demo_singingglasses,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                SingingGlassesDemo(it)
            },
        )
}
