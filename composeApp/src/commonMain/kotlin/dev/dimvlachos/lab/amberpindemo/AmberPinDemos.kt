package dev.dimvlachos.lab.amberpindemo

import dev.dimvlachos.lab.amberpindemo.presentation.components.AmberPinDemo
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_amberpin
import dev.dimvlachos.lab.resources.demo_amberpin_description
import dev.dimvlachos.lab.resources.ic_demo_amberpin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object AmberPinDemos {
    const val Pin = "pin"
    const val Tap = "tap"
    const val Unpin = "unpin"

    // The prototype's finger, 1.3 times slower: to the message in 910 ms, held until the pour
    // (at most 2.86 s), aside in 845; the pinned bar seen for 1.43 s, to it in 910 and tapped for
    // 169; the glow seen for 2.47 s, then held until the amber lets go (at most 1.95 s) and aside
    // in 780.
    const val ShowMs = 200L
    const val ToMessageMs = 910L
    const val PourWaitMs = 2860L
    const val AsideMs = 845L
    const val SeePinnedMs = 1430L
    const val ToBarMs = 910L
    const val TapMs = 169L
    const val SeeGlowMs = 2470L
    const val HoldWaitMs = 1950L
    const val BarAsideMs = 780L

    val PinTakes = (ShowMs + ToMessageMs + 1560L + AsideMs + ShowMs).milliseconds
    val TapTakes = (SeePinnedMs + ShowMs + ToBarMs + TapMs).milliseconds
    val UnpinTakes = (SeeGlowMs + 1105L + BarAsideMs + ShowMs).milliseconds
    val ResetAt = 22.seconds

    // Each move waits for the amber before it, so a slow device just runs later. It ends unpinned,
    // so the clip loops.
    private val pin =
        demoScript(holdStart = 900.milliseconds, holdEnd = 1.2.seconds) {
            at(0.seconds, lasts = PinTakes) { tapControl(Pin) }
            at(9.5.seconds, lasts = TapTakes) { tapControl(Tap) }
            at(12.5.seconds, lasts = UnpinTakes + 4.seconds) { tapControl(Unpin) }
            at(ResetAt, lasts = 200.milliseconds) { resetFeed() }
        }

    val all =
        listOf(
            Demo(
                "amberpin.pin",
                Res.string.demo_amberpin,
                pin,
                description = Res.string.demo_amberpin_description,
                icon = Res.drawable.ic_demo_amberpin,
                tags = setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Canvas),
                tall = true,
            ) {
                AmberPinDemo(it)
            },
        )
}
