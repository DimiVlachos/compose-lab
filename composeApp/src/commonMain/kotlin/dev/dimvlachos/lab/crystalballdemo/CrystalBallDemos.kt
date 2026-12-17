package dev.dimvlachos.lab.crystalballdemo

import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.crystalballdemo.presentation.components.CrystalBallDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_crystalball
import dev.dimvlachos.lab.resources.demo_crystalball_description
import dev.dimvlachos.lab.resources.ic_demo_crystalball
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

internal object CrystalBallDemos {
    const val Id = "crystalball.search"

    const val Field = "field"
    const val Type = "type"
    const val Read = "read"
    const val Sweep = "sweep"
    const val Settle = "settle"

    const val Typed = "haunt"

    // The prototype's runDemo() finger, 1.3 times slower where the prototype hadn't softened it
    // already: it shows after 600 ms and goes to the field in 700, pressed 100; typing starts
    // 720 × 1.3 later, a letter every 190 + 70 + 50; aside in 700 and the rising rows seen for
    // 2400; to the ball in 760 and across it in 560; aside in 900 and the cleared ball seen for
    // 2600.
    const val ShowMs = 200L
    const val ToFieldMs = 910L
    const val PressMs = 130L
    const val BeforeTypingMs = 936L
    const val KeyMs = 403L
    const val AsideMs = 910L
    const val SeeReadMs = 3120L
    const val ToBallMs = 988L
    const val SweepMs = 728L
    const val SweepAsideMs = 1170L
    const val SeeClearMs = 3380L

    const val SweepDp = 64f

    // Past Android's back-gesture strip at the screen's left edge.
    private const val EdgeDp = 40f

    fun sweepFrom(ballX: Float) = max(ballX, EdgeDp)

    val FieldTakes = (ShowMs + ToFieldMs + PressMs).milliseconds
    val TypeTakes = (Typed.length * KeyMs).milliseconds
    val ReadTakes = (AsideMs + SeeReadMs).milliseconds
    val SweepTakes = (ToBallMs + SweepMs).milliseconds
    val SettleTakes = (SweepAsideMs + SeeClearMs + ShowMs).milliseconds

    private val search =
        demoScript(holdStart = 780.milliseconds) {
            var t = 0.milliseconds
            at(t, lasts = FieldTakes) { tapControl(Field) }
            t += FieldTakes + BeforeTypingMs.milliseconds
            at(t, lasts = TypeTakes) { tapControl(Type) }
            t += TypeTakes
            at(t, lasts = ReadTakes) { tapControl(Read) }
            t += ReadTakes
            at(t, lasts = SweepTakes) { tapControl(Sweep) }
            t += SweepTakes
            at(t, lasts = SettleTakes) { tapControl(Settle) }
        }

    val all =
        listOf(
            Demo(
                Id,
                Res.string.demo_crystalball,
                search,
                description = Res.string.demo_crystalball_description,
                icon = Res.drawable.ic_demo_crystalball,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text),
                tall = true,
            ) {
                CrystalBallDemo(it)
            },
        )
}
