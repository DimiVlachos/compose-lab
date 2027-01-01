package dev.dimvlachos.lab.knittedwooldemo.presentation.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitTarget
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoom
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoomState
import dev.dimvlachos.lab.core.presentation.components.knittedwool.knitLabelHeight
import dev.dimvlachos.lab.core.presentation.components.knittedwool.knitLayout
import dev.dimvlachos.lab.core.presentation.ui.LabTheme

// The moments the room's references were taken at.
private enum class KnitMoment {
    Day,
    Evening,
    Night,
    Stretch,
    NightHalf,
}

private const val Frame = 1f / 60f

private fun KnittedRoomState.run(seconds: Float) {
    var left = seconds
    while (left > 1e-4f) {
        step(minOf(left, Frame))
        left -= Frame
    }
}

private fun KnittedRoomState.tap(target: KnitTarget) {
    val rect = checkNotNull(layout).target(target)
    val x = rect.left + rect.width / 2
    val y = rect.top + rect.height / 2
    press(x, y)
    release(x, y)
}

private fun KnittedRoomState.pose(moment: KnitMoment) {
    when (moment) {
        KnitMoment.Day -> Unit
        KnitMoment.Evening -> {
            tap(KnitTarget.Evening)
            run(8f)
        }
        KnitMoment.Night -> {
            tap(KnitTarget.Night)
            run(8f)
        }
        KnitMoment.NightHalf -> {
            tap(KnitTarget.Night)
            run(.65f)
        }
        // A press on the first digit, pulled right and up, and held.
        KnitMoment.Stretch -> {
            tap(KnitTarget.Night)
            run(8f)
            press(100f, 245f)
            for (move in 1..24) {
                run(Frame)
                move(100f + 115f * move / 24, 245f - 30f * move / 24)
            }
            run(.6f)
        }
    }
}

// The room at a moment, posed before it is drawn, for a preview's one frame.
@Composable
private fun Still(moment: KnitMoment, dark: Boolean) {
    LabTheme(darkTheme = dark) {
        val density = LocalDensity.current
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = constraints.maxWidth / density.density
            val height = constraints.maxHeight / density.density
            val state =
                remember(moment, width, height) {
                    KnittedRoomState().apply {
                        arrange(knitLayout(width, height, knitLabelHeight(density)))
                        pose(moment)
                    }
                }
            KnittedRoom(state, Modifier.fillMaxSize(), reducedMotion = false)
        }
    }
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedDayPreview() {
    Still(KnitMoment.Day, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedDayDarkPreview() {
    Still(KnitMoment.Day, dark = true)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedEveningPreview() {
    Still(KnitMoment.Evening, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedEveningDarkPreview() {
    Still(KnitMoment.Evening, dark = true)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightPreview() {
    Still(KnitMoment.Night, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightDarkPreview() {
    Still(KnitMoment.Night, dark = true)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedStretchPreview() {
    Still(KnitMoment.Stretch, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedStretchDarkPreview() {
    Still(KnitMoment.Stretch, dark = true)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightHalfPreview() {
    Still(KnitMoment.NightHalf, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightHalfDarkPreview() {
    Still(KnitMoment.NightHalf, dark = true)
}

@Preview(widthDp = 411, heightDp = 891, fontScale = 2f)
@Composable
private fun KnittedLargeTextPreview() {
    Still(KnitMoment.Day, dark = false)
}

@Preview(widthDp = 411, heightDp = 891, fontScale = 2f)
@Composable
private fun KnittedLargeTextDarkPreview() {
    Still(KnitMoment.Day, dark = true)
}

@Preview(widthDp = 891, heightDp = 270)
@Composable
private fun KnittedWidePreview() {
    Still(KnitMoment.Day, dark = false)
}

@Preview(widthDp = 891, heightDp = 270)
@Composable
private fun KnittedWideDarkPreview() {
    Still(KnitMoment.Day, dark = true)
}
