package dev.dimvlachos.lab.underdrawingdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_underdrawing
import dev.dimvlachos.lab.resources.demo_underdrawing_description
import dev.dimvlachos.lab.resources.ic_demo_underdrawing
import dev.dimvlachos.lab.underdrawingdemo.presentation.components.UnderDrawingDemo
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal object UnderDrawingDemos {
    const val Scroll = "scroll"
    const val Pull = "pull"
    const val Button = "button"

    // The prototype's finger, 1.3 times slower: it watches the load for 1.4 s, glides in over
    // 800 ms, grips for 140, drags for 1200, holds 200 before it lets go and goes aside in 700.
    // The pull runs half as long again as a drag, as it first scrolls back to the top.
    const val SeeMs = 1820L
    const val ToFeedMs = 1040L
    const val GripMs = 182L
    const val DragMs = 1560L
    const val PullMs = 2340L
    const val HoldMs = 260L
    const val AsideMs = 910L
    const val PressMs = 182L
    const val ShowMs = 260L

    val PullAt = 13.5.seconds
    val ButtonAt = 25.seconds
    val ResetAt = 37.5.seconds

    // Each step waits for the feed before it, so a slow device just runs later.
    private val feed = demoScript {
        at(0.seconds, lasts = 13.seconds) { tapControl(Scroll) }
        at(PullAt, lasts = 11.seconds) { tapControl(Pull) }
        at(ButtonAt, lasts = 11.seconds) { tapControl(Button) }
        at(ResetAt, lasts = 1000.milliseconds) { resetFeed() }
    }

    val all =
        listOf(
            Demo(
                "underdrawing.feed",
                Res.string.demo_underdrawing,
                feed,
                description = Res.string.demo_underdrawing_description,
                icon = Res.drawable.ic_demo_underdrawing,
                tags = setOf(DemoTag.Canvas, DemoTag.Gesture),
                tall = true,
            ) {
                UnderDrawingDemo(it)
            },
        )
}
