package dev.dimvlachos.lab.shipinbottledemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_shipinbottle
import dev.dimvlachos.lab.resources.demo_shipinbottle_description
import dev.dimvlachos.lab.resources.ic_demo_shipinbottle
import dev.dimvlachos.lab.shipinbottledemo.presentation.components.ShipBottleDemo
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object ShipBottleDemos {
    const val Save = "save"
    const val Pull = "pull"
    const val Remove = "remove"
    const val Resave = "resave"
    const val Turn = "turn"

    // The prototype's finger: shown in 200 ms, to the pill in 800 (900 on the way back), pressed
    // 140 and aside in 700; at the hold it waits 1.1 s, goes to the tag in 800, grips 160 and pulls
    // for 1300; saved, it waits 2.4 s; back at the article, 0.4 s. The turn aims to tap as the save
    // passes 1.6 s, as the prototype's own check does, but it can only set off once the resave's
    // finger has moved aside, so in the clip it taps near 2 s.
    const val HoldStartMs = 1000L
    const val ShowMs = 200L
    const val ToPillMs = 800L
    const val ToPillBackMs = 900L
    const val PressMs = 140L
    const val AsideMs = 700L
    const val SeeHoldMs = 1100L
    const val ToTagMs = 800L
    const val GripMs = 160L
    const val PullMs = 1300L
    const val SeeSavedMs = 2400L
    const val SeeArticleMs = 400L
    const val TurnAt = 1.6f

    val ResetAt = 27.seconds

    private val offline =
        demoScript(holdStart = HoldStartMs.milliseconds) {
            at(0.seconds, lasts = (2 * ShowMs + ToPillMs + PressMs + AsideMs).milliseconds) {
                tapControl(Save)
            }
            at(3.seconds, lasts = 7.seconds) { tapControl(Pull) }
            at(10.seconds, lasts = 8.seconds) { tapControl(Remove) }
            at(19.seconds, lasts = 3.seconds) { tapControl(Resave) }
            at(21.seconds, lasts = 3.seconds) { tapControl(Turn) }
            at(ResetAt, lasts = 200.milliseconds) { resetFeed() }
        }

    val all =
        listOf(
            Demo(
                "shipinbottle.offline",
                Res.string.demo_shipinbottle,
                offline,
                description = Res.string.demo_shipinbottle_description,
                icon = Res.drawable.ic_demo_shipinbottle,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Physics),
                tall = true,
            ) {
                ShipBottleDemo(it)
            },
        )
}
