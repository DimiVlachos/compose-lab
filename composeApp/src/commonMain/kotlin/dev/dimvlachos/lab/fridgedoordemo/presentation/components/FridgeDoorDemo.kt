package dev.dimvlachos.lab.fridgedoordemo.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorMenu
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorState
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.MaxAngle
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.fridgedoordemo.FridgeDoorContent

private const val HalfWay = 44f

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorShutLightPreview() = FridgeDoorPreview(dark = false, angle = 0f)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorShutDarkPreview() = FridgeDoorPreview(dark = true, angle = 0f)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorShoppingPreview() = FridgeDoorPreview(dark = false, angle = 0f, page = 2)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorHalfLightPreview() = FridgeDoorPreview(dark = false, angle = HalfWay)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorHalfDarkPreview() = FridgeDoorPreview(dark = true, angle = HalfWay)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorOpenLightPreview() = FridgeDoorPreview(dark = false, angle = MaxAngle)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorOpenDarkPreview() = FridgeDoorPreview(dark = true, angle = MaxAngle)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun FridgeDoorWideOpenPreview() = FridgeDoorPreview(dark = false, angle = MaxAngle)

@Composable
private fun FridgeDoorPreview(dark: Boolean, angle: Float, page: Int = 0) {
    val door = remember {
        FridgeDoorState().apply {
            if (page != 0) {
                reducedMotion = true
                choose(page)
            }
            pose(angle)
        }
    }
    LabTheme(darkTheme = dark) {
        FridgeDoorMenu(
            state = door,
            household = FridgeDoorContent.household,
            pages = FridgeDoorContent.pages,
            notes = FridgeDoorContent.notes { FridgeDoorContent.pages[it].rows.size },
            ticked = { _, _ -> false },
            onTick = { _, _ -> },
        )
    }
}
