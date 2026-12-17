package dev.dimvlachos.lab.shadowsculpturedemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_shadowsculpture
import dev.dimvlachos.lab.resources.demo_shadowsculpture_description
import dev.dimvlachos.lab.resources.ic_demo_shadowsculpture
import dev.dimvlachos.lab.shadowsculpturedemo.presentation.components.ShadowSculptureDemo
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object ShadowSculptureDemos {
    const val Open = "open"
    const val Lamp = "lamp"
    const val Land = "land"
    const val Home = "home"

    // The prototype's finger, 1.3 times slower: to the icon in 1040 ms, pressed 180, aside in
    // 910; to the lamp in 845, gripped 156, aside over 1690, a rest of 650 and back over 1690; the
    // landed screen seen for 2.34 s; to the home bar in 975, pressed 130. The prototype has no
    // peek: it lifts 50 dp (a 60 dp lift would pass the 56 dp commit) over a leg as long as the
    // full drag's, held 400 ms; then 160 dp up in 650 goes home.
    const val ShowMs = 200L
    const val ToIconMs = 1040L
    const val PressMs = 180L
    const val AsideMs = 910L
    const val ToLampMs = 845L
    const val GripMs = 156L
    const val DragMs = 1690L
    const val RestMs = 650L
    const val BackMs = 1690L
    const val SeeLandedMs = 2340L
    const val ToBarMs = 975L
    const val BarPressMs = 130L
    const val PeekUp = 50f
    const val PeekMs = 650L
    const val PeekHoldMs = 400L
    const val SwipeUp = 160f
    const val SwipeMs = 650L
    const val HomeAsideMs = 780L

    val ResetAt = 30.seconds

    // Each move waits for the launch before it, so a slow device just runs later.
    private val launch =
        demoScript(holdStart = 900.milliseconds) {
            at(0.seconds, lasts = 2.5.seconds) { tapControl(Open) }
            at(3.seconds, lasts = 7.seconds) { tapControl(Lamp) }
            at(10.seconds, lasts = 6.seconds) { tapControl(Land) }
            at(16.seconds, lasts = 13.seconds) { tapControl(Home) }
            at(ResetAt, lasts = 200.milliseconds) { resetFeed() }
        }

    val all =
        listOf(
            Demo(
                "shadowsculpture.launch",
                Res.string.demo_shadowsculpture,
                launch,
                description = Res.string.demo_shadowsculpture_description,
                icon = Res.drawable.ic_demo_shadowsculpture,
                tags = setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas),
                tall = true,
            ) {
                ShadowSculptureDemo(it)
            },
        )
}
