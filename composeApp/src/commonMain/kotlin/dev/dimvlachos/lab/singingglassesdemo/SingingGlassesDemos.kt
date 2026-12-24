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

    const val Play = "play"
    const val Lift = "lift"
    const val Tap = "tap"
    const val Rims = "rims"
    const val Flat = "flat"
    const val Vocal = "vocal"
    const val Custom = "custom"
    const val Catch = "catch"
    const val Warm = "warm"

    // The prototype's finger, 1.3 times slower: 0.85 s to a glass, pressed 150 ms, a 1.1 s lift
    // held 220 ms; 0.9 s to the rims and 2.6 s along them; 0.8 s to a preset, pressed 130 ms; then
    // 1.8 s on each preset and 0.6 s leaving Warm. Its fade is 0.2 s.
    const val ShowMs = 260L
    const val ToPlayMs = 780L
    const val AfterPlayMs = 390L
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
    const val SeePouredMs = 2340L
    const val ToTapMs = 845L
    const val TapMs = 130L
    const val SeeTappedMs = 910L
    const val ToCatchMs = 650L
    const val CatchMs = 1040L
    const val SeeCaughtMs = 1430L
    const val LeaveMs = 780L

    // Play, the 3.6 kHz glass lifted to +7, a tap low in the 230 Hz one and a slide along the rims.
    // Then
    // Flat, Vocal and Custom, which brings those two back; Bass, with a glass caught as it pours,
    // and back to Warm. Custom comes before the catch, which is kept as Custom in its turn.
    // Each step waits for the water to settle, so a slow device just runs later.
    private val equalize =
        demoScript(holdStart = 1430.milliseconds, holdEnd = 2210.milliseconds) {
            at(0.milliseconds, lasts = 1700.milliseconds) { tapControl(Play) }
            at(1700.milliseconds, lasts = 4000.milliseconds) { tapControl(Lift) }
            at(5700.milliseconds, lasts = 1900.milliseconds) { tapControl(Tap) }
            at(7600.milliseconds, lasts = 5200.milliseconds) { tapControl(Rims) }
            at(12800.milliseconds, lasts = 4200.milliseconds) { tapControl(Flat) }
            at(17000.milliseconds, lasts = 4200.milliseconds) { tapControl(Vocal) }
            at(21200.milliseconds, lasts = 4200.milliseconds) { tapControl(Custom) }
            at(25400.milliseconds, lasts = 4400.milliseconds) { tapControl(Catch) }
            at(29800.milliseconds, lasts = 2300.milliseconds) { tapControl(Warm) }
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
