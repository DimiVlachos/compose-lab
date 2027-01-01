package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePreviewFiles
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.RibbedGlassColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.ribbedglass_place_citrus
import dev.dimvlachos.lab.resources.ribbedglass_title_citrus
import kotlinx.coroutines.runBlocking

private const val PreviewWidth = 411
private const val PreviewHeight = 803

private val PreviewPhotos =
    GlassShot.entries.map {
        GlassPhoto(
            Res.string.ribbedglass_title_citrus,
            "Rosa Delgado",
            Res.string.ribbedglass_place_citrus,
        )
    }

private enum class Pose {
    Home,
    Explore,
    ExploreHeld,
    Door,
    Peek,
    You,
}

private fun posed(pose: Pose): RibbedGlassState {
    val state = RibbedGlassState(PreviewPhotos.map { it.author })
    val layout =
        ribbedGlassLayout(
            PreviewWidth.toFloat(),
            PreviewHeight.toFloat(),
            GlassInsets(),
            state.saved,
        ) { _, _, _ ->
            20f
        }
    state.layout = layout
    fun run() = repeat(200) { state.step(.016f) }
    when (pose) {
        Pose.Home -> Unit
        Pose.Explore -> state.choose(GlassTab.Explore)
        Pose.ExploreHeld -> {
            state.down(1L, Offset(state.lensX(0f), layout.bar.center.y), 0L)
            run()
            state.move(1L, Offset(state.lensX(1f), layout.bar.center.y), 16L)
        }
        Pose.Door -> state.openDoor(GlassShot.Citrus.ordinal)
        Pose.Peek -> {
            state.openDoor(GlassShot.Citrus.ordinal)
            run()
            state.down(1L, Offset(230f, 330f), 0L)
        }
        Pose.You -> state.choose(GlassTab.You)
    }
    run()
    return state
}

@Composable
private fun SimpleGlass(pose: Pose, dark: Boolean) {
    if (LocalInspectionMode.current) GeodePreviewFiles()
    // A preview is a single frame, which can't wait for another thread.
    val photos = remember { runBlocking { loadRibbedGlassPhotos() } }
    val state = remember(pose) { posed(pose) }
    val colors = if (dark) RibbedGlassColors.Dark else RibbedGlassColors.Light
    CompositionLocalProvider(LocalPixelShaders provides false) {
        val painter = rememberRibbedGlassPainter()
        Canvas(Modifier.fillMaxSize()) {
            with(painter) { drawStage(state, state.layout!!, photos, colors) }
        }
    }
}

@Composable
private fun App(pose: Pose, dark: Boolean) {
    val state = remember(pose) { posed(pose) }
    LabTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalPixelShaders provides false) {
            RibbedGlassApp(PreviewPhotos, state = state)
        }
    }
}

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun HomeLightPreview() = App(Pose.Home, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun HomeDarkPreview() = App(Pose.Home, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun ExploreLightPreview() = App(Pose.Explore, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun ExploreDarkPreview() = App(Pose.Explore, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun DoorLightPreview() = App(Pose.Door, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun DoorDarkPreview() = App(Pose.Door, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun PeekLightPreview() = App(Pose.Peek, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun PeekDarkPreview() = App(Pose.Peek, dark = true)

@Preview(widthDp = 720, heightDp = 320)
@Composable
private fun WideDoorPreview() = App(Pose.Door, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = 190)
@Composable
private fun ShortDoorPreview() = App(Pose.Door, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleHomeLightPreview() = SimpleGlass(Pose.Home, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleHomeDarkPreview() = SimpleGlass(Pose.Home, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleExploreHeldLightPreview() = SimpleGlass(Pose.ExploreHeld, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleExploreHeldDarkPreview() = SimpleGlass(Pose.ExploreHeld, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleDoorLightPreview() = SimpleGlass(Pose.Door, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleDoorDarkPreview() = SimpleGlass(Pose.Door, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimplePeekLightPreview() = SimpleGlass(Pose.Peek, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimplePeekDarkPreview() = SimpleGlass(Pose.Peek, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleYouLightPreview() = SimpleGlass(Pose.You, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun SimpleYouDarkPreview() = SimpleGlass(Pose.You, dark = true)
