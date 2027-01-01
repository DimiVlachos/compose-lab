package dev.dimvlachos.lab.knittedwooldemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnitTarget
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoomPainter
import dev.dimvlachos.lab.core.presentation.components.knittedwool.KnittedRoomState
import dev.dimvlachos.lab.core.presentation.components.knittedwool.bakeFeltNap
import dev.dimvlachos.lab.core.presentation.components.knittedwool.bakeKnitAtlasNow
import dev.dimvlachos.lab.core.presentation.components.knittedwool.bakeKnitFeltNow
import dev.dimvlachos.lab.core.presentation.components.knittedwool.knitLayout
import dev.dimvlachos.lab.core.presentation.ui.KnittedWoolColors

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

// The room at a moment, baked and posed on the caller's thread, for a preview's one frame.
private fun knittedStill(
    moment: KnitMoment,
    width: Float,
    height: Float,
    density: Float,
    colors: KnittedWoolColors,
): KnittedRoomPainter {
    val layout = knitLayout(width, height)
    val state = KnittedRoomState().apply { arrange(layout) }
    val atlas = bakeKnitAtlasNow(layout, density)
    val felt = bakeKnitFeltNow(layout, colors.felt, bakeFeltNap())
    state.pose(moment)
    return KnittedRoomPainter(state, atlas, felt, colors).also { it.update() }
}

@Composable
private fun Still(moment: KnitMoment, colors: KnittedWoolColors) {
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value
        val height = maxHeight.value
        val painter =
            remember(moment, colors, width, height, density) {
                knittedStill(moment, width, height, density, colors)
            }
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { canvas ->
                painter.drawFelt(canvas)
                painter.cards.indices.forEach { painter.drawCard(canvas, it) }
            }
        }
    }
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedDayPreview() {
    Still(KnitMoment.Day, KnittedWoolColors.Light)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedDayDarkPreview() {
    Still(KnitMoment.Day, KnittedWoolColors.Dark)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedEveningPreview() {
    Still(KnitMoment.Evening, KnittedWoolColors.Light)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedEveningDarkPreview() {
    Still(KnitMoment.Evening, KnittedWoolColors.Dark)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightPreview() {
    Still(KnitMoment.Night, KnittedWoolColors.Light)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightDarkPreview() {
    Still(KnitMoment.Night, KnittedWoolColors.Dark)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedStretchPreview() {
    Still(KnitMoment.Stretch, KnittedWoolColors.Light)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedStretchDarkPreview() {
    Still(KnitMoment.Stretch, KnittedWoolColors.Dark)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightHalfPreview() {
    Still(KnitMoment.NightHalf, KnittedWoolColors.Light)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun KnittedNightHalfDarkPreview() {
    Still(KnitMoment.NightHalf, KnittedWoolColors.Dark)
}
