package dev.dimvlachos.lab.punchedcalendardemo.presentation.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarCell
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarStage
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.MaxFontScale
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedCalendarRepeat
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedCalendarState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.min

private const val Tuesday = 2
private val Jan5 = CalendarCell(1, Tuesday)
private val Jan19 = CalendarCell(3, Tuesday)

private enum class Pose {
    Rest,
    Stacked,
    Punched,
    Skipped,
    Opening,
}

private fun PunchedCalendarState.pose(pose: Pose) {
    if (pose == Pose.Rest) return
    toggleFold()
    if (pose == Pose.Stacked) return
    punchDay(Tuesday)
    step(.1f)
    if (pose == Pose.Opening) {
        backTo(1f)
        return
    }
    toggleFold()
    if (pose == Pose.Skipped) toggleSkip(Jan19)
}

@Composable
private fun CalendarPreview(pose: Pose, dark: Boolean, shaders: Boolean = false) {
    val owner = rememberNavigationEventDispatcherOwner(parent = null)
    CompositionLocalProvider(
        LocalNavigationEventDispatcherOwner provides owner,
        LocalPixelShaders provides shaders,
    ) {
        LabTheme(darkTheme = dark) {
            val fontScale = min(LocalDensity.current.fontScale, MaxFontScale)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = maxWidth.value
                val height = maxHeight.value
                val state =
                    remember(width, height, fontScale) {
                        PunchedCalendarState(Jan5).apply {
                            reducedMotion = true
                            resize(CalendarStage(width, height, fontScale = fontScale))
                            pose(pose)
                        }
                    }
                PunchedCalendarRepeat(state, "Pottery class", "6 PM", Modifier.fillMaxSize())
            }
        }
    }
}

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun RestPreview() = CalendarPreview(Pose.Rest, dark = false)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun RestDarkPreview() = CalendarPreview(Pose.Rest, dark = true)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun StackedPreview() = CalendarPreview(Pose.Stacked, dark = false)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun StackedDarkPreview() = CalendarPreview(Pose.Stacked, dark = true)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun PunchedPreview() = CalendarPreview(Pose.Punched, dark = false)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun SkippedDarkPreview() = CalendarPreview(Pose.Skipped, dark = true)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun OpeningPreview() = CalendarPreview(Pose.Opening, dark = false)

@Preview(widthDp = 850, heightDp = 360)
@Composable
private fun WidePreview() = CalendarPreview(Pose.Skipped, dark = false)

@Preview(widthDp = 850, heightDp = 270)
@Composable
private fun ShortWideDarkPreview() = CalendarPreview(Pose.Punched, dark = true)

@Preview(widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun LargeTextPreview() = CalendarPreview(Pose.Punched, dark = false)

@Preview(widthDp = 427, heightDp = 816)
@Composable
private fun ShaderPreview() = CalendarPreview(Pose.Skipped, dark = false, shaders = true)
