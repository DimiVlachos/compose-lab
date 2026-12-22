package dev.dimvlachos.lab.pinholeroomdemo

import dev.dimvlachos.lab.core.camera.CameraFacing
import dev.dimvlachos.lab.core.camera.rememberCameraAccess
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.pinholeroomdemo.presentation.components.PinholeRoomDemo
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_pinholeroom
import dev.dimvlachos.lab.resources.demo_pinholeroom_description
import dev.dimvlachos.lab.resources.ic_demo_pinholeroom
import kotlin.time.Duration.Companion.milliseconds

internal object PinholeRoomDemos {
    const val SlideOpen = "slide"
    const val CoverUp = "cover"
    const val TurnOff = "off"

    // The prototype's finger, 1.3 times slower.
    const val ShowMs = 260L
    const val StartMs = 1430L
    const val ToHoleMs = 1040L
    const val DownMs = 234L
    const val SlideMs = 1950L
    const val HeldMs = 156L
    const val AwayMs = 910L
    const val SeeOpenMs = 2210L
    const val CoveredMs = 910L
    const val AsideMs = 780L
    const val SeeAgainMs = 1430L
    const val ToTapMs = 780L
    const val TapMs = 182L
    const val EndMs = 390L

    // Each step waits for the room before it, so a slow device just runs later.
    private val tour =
        demoScript(holdStart = StartMs.milliseconds, holdEnd = EndMs.milliseconds) {
            at(0.milliseconds, lasts = 8300.milliseconds) { tapControl(SlideOpen) }
            at(8300.milliseconds, lasts = 8200.milliseconds) { tapControl(CoverUp) }
            at(16500.milliseconds, lasts = 8200.milliseconds) { tapControl(TurnOff) }
        }

    val all =
        listOf(
            Demo(
                "pinholeroom.camera",
                Res.string.demo_pinholeroom,
                tour,
                description = Res.string.demo_pinholeroom_description,
                icon = Res.drawable.ic_demo_pinholeroom,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Camera, DemoTag.Motion),
                tall = true,
            ) {
                PinholeRoomDemo(
                    it,
                    cameraAccess = { enabled -> rememberCameraAccess(enabled, CameraFacing.Back) },
                )
            },
        )
}
