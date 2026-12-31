package dev.dimvlachos.lab.punchedcalendardemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarCell
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarStage
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.DotPlace
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.FoldSet
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.January2027
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PageScene
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PageText
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PaperDot
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PlainPainter
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedHole
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.bakePlainArt
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.punchedCalendarFonts
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.smooth
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors

private const val Tuesday = 2

private enum class Pose {
    Rest,
    Punched,
    Opening,
    Skipped,
    Stacked,
}

private fun posed(pose: Pose, stage: CalendarStage): PageScene {
    val scene = PageScene()
    scene.f =
        when (pose) {
            Pose.Opening -> .5f
            Pose.Stacked -> 1f
            Pose.Rest -> 0f
            // A page that has been folded doesn't lie quite flat again.
            else -> .035f * .8f
        }
    scene.foldSet = FoldSet.Weekly
    scene.lamp = 1 - smooth(.05f, .95f, scene.f)
    scene.ironed = if (pose == Pose.Rest) 0f else .8f
    scene.ringDrawn = if (pose == Pose.Rest) 1f else 0f
    if (pose != Pose.Rest) {
        for (week in 0 until January2027.Weeks) {
            val cell = CalendarCell(week, Tuesday)
            val hole = PunchedHole(cell, .5f, PaperDot(cell.index), FoldSet.Weekly)
            hole.open = 1f
            hole.dot.place = DotPlace.Tray
            hole.dot.front = true
            hole.dot.x = stage.colX(Tuesday) - 45 + week * 19
            hole.dot.y = stage.ledge - 4 - stage.dotRadius
            if (pose == Pose.Skipped && week == 3) {
                hole.skipped = true
                hole.fill = 1f
                hole.dot.place = DotPlace.In
            }
            scene.holes[cell.index] = hole
            scene.dots += hole.dot
        }
    }
    scene.refold(stage)
    return scene
}

@Composable
private fun PagePreview(pose: Pose, colors: PunchedCalendarColors) {
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val fonts = punchedCalendarFonts()
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val stage = CalendarStage(maxWidth.value, maxHeight.value)
        val art =
            remember(stage.width, stage.height, density, colors) {
                val text =
                    PageText(
                        "January",
                        "2027",
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"),
                    )
                bakePlainArt(stage, density, measurer, fonts, text, colors)
            }
        val painter = remember { PlainPainter() }
        val scene = posed(pose, stage)
        Canvas(Modifier.fillMaxSize()) {
            scale(density, Offset.Zero) {
                with(painter) { draw(stage, scene, art, colors, 1 / density) }
            }
        }
    }
}

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainRestPreview() = PagePreview(Pose.Rest, PunchedCalendarColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainPunchedPreview() = PagePreview(Pose.Punched, PunchedCalendarColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainOpeningPreview() = PagePreview(Pose.Opening, PunchedCalendarColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainSkippedPreview() = PagePreview(Pose.Skipped, PunchedCalendarColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainStackedPreview() = PagePreview(Pose.Stacked, PunchedCalendarColors.Light)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainRestDarkPreview() = PagePreview(Pose.Rest, PunchedCalendarColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainPunchedDarkPreview() = PagePreview(Pose.Punched, PunchedCalendarColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainOpeningDarkPreview() = PagePreview(Pose.Opening, PunchedCalendarColors.Dark)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PlainSkippedDarkPreview() = PagePreview(Pose.Skipped, PunchedCalendarColors.Dark)
