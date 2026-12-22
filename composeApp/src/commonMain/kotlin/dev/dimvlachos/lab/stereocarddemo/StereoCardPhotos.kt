package dev.dimvlachos.lab.stereocarddemo

import androidx.compose.runtime.Composable
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoPhoto
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoPhotoText
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoScene
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.stereocard_barn_caption
import dev.dimvlachos.lab.resources.stereocard_barn_date
import dev.dimvlachos.lab.resources.stereocard_barn_name
import dev.dimvlachos.lab.resources.stereocard_dock_caption
import dev.dimvlachos.lab.resources.stereocard_dock_date
import dev.dimvlachos.lab.resources.stereocard_dock_name
import dev.dimvlachos.lab.resources.stereocard_lighthouse_caption
import dev.dimvlachos.lab.resources.stereocard_lighthouse_date
import dev.dimvlachos.lab.resources.stereocard_lighthouse_name
import dev.dimvlachos.lab.resources.stereocard_saguaros_caption
import dev.dimvlachos.lab.resources.stereocard_saguaros_date
import dev.dimvlachos.lab.resources.stereocard_saguaros_name
import org.jetbrains.compose.resources.stringResource

internal object StereoCardPhotos {
    val all =
        listOf(
            StereoPhoto("dock", StereoScene.Dock, 46),
            StereoPhoto("barn", StereoScene.Barn, 39),
            StereoPhoto("lighthouse", StereoScene.Lighthouse, 52),
            StereoPhoto("saguaros", StereoScene.Saguaros, 41),
        )

    // In the order of [all].
    @Composable
    fun texts(): List<StereoPhotoText> =
        listOf(
            StereoPhotoText(
                stringResource(Res.string.stereocard_dock_name),
                stringResource(Res.string.stereocard_dock_date),
                stringResource(Res.string.stereocard_dock_caption),
            ),
            StereoPhotoText(
                stringResource(Res.string.stereocard_barn_name),
                stringResource(Res.string.stereocard_barn_date),
                stringResource(Res.string.stereocard_barn_caption),
            ),
            StereoPhotoText(
                stringResource(Res.string.stereocard_lighthouse_name),
                stringResource(Res.string.stereocard_lighthouse_date),
                stringResource(Res.string.stereocard_lighthouse_caption),
            ),
            StereoPhotoText(
                stringResource(Res.string.stereocard_saguaros_name),
                stringResource(Res.string.stereocard_saguaros_date),
                stringResource(Res.string.stereocard_saguaros_caption),
            ),
        )
}
