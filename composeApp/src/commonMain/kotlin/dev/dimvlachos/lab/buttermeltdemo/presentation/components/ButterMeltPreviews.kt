package dev.dimvlachos.lab.buttermeltdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.buttermeltdemo.ButterMeltRecipes
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterKit
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterLayout
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltList
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterMeltState
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterPainter
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterPhase
import dev.dimvlachos.lab.core.presentation.components.buttermelt.ButterWords
import dev.dimvlachos.lab.core.presentation.components.buttermelt.bakeButterArt
import dev.dimvlachos.lab.core.presentation.components.buttermelt.butterFinishRow
import dev.dimvlachos.lab.core.presentation.components.buttermelt.butterListTop
import dev.dimvlachos.lab.core.presentation.components.buttermelt.butterRowHeight
import dev.dimvlachos.lab.core.presentation.components.buttermelt.butterShootRow
import dev.dimvlachos.lab.core.presentation.components.buttermelt.butterTexts
import dev.dimvlachos.lab.core.presentation.components.buttermelt.loadButterPan
import dev.dimvlachos.lab.core.presentation.components.buttermelt.rememberButterFonts
import dev.dimvlachos.lab.core.presentation.components.buttermelt.rememberButterMeltText
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePreviewFiles
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.buttermelt_paused
import dev.dimvlachos.lab.resources.buttermelt_saved
import dev.dimvlachos.lab.resources.buttermelt_status_deleted
import dev.dimvlachos.lab.resources.buttermelt_title
import dev.dimvlachos.lab.resources.buttermelt_undo
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.stringResource

private const val PreviewWidth = 411
private const val PreviewHeight = 861
private const val WideWidth = 764
private const val WideHeight = 270
private const val Frame = 1f / 60f

private enum class Pose {
    Rest,
    HalfTurned,
    InkSwitch,
    Falling,
    Butter,
    Landed,
    Melting,
    Half,
    Last,
    Film,
    Paused,
}

private fun ButterMeltState.run(until: () -> Boolean) {
    var frames = 0
    while (!until() && frames++ < 1200) step(Frame)
}

private fun ButterMeltState.pose(pose: Pose) {
    val layout = checkNotNull(layout)
    val row = rows[1]
    val y = rowTop(row) + layout.rowHeight / 2
    fun drag(by: Float) {
        down(300f, y, 0)
        move(300f - by, y, 16)
        repeat(60) { step(Frame) }
    }
    fun delete(done: () -> Boolean) {
        delete(row)
        run(done)
    }
    fun body() = bodies.single()
    fun melted(m: Float) = delete { body().m >= m }
    when (pose) {
        Pose.Rest -> Unit
        Pose.HalfTurned -> drag(62f)
        Pose.InkSwitch -> drag(70f)
        Pose.Falling -> {
            drag(110f)
            up(190f, y, 2000)
            run { body().f >= .52f }
        }
        Pose.Butter -> drag(120f)
        Pose.Landed -> {
            delete { body().phase == ButterPhase.Melting }
            repeat(40) { step(Frame) }
        }
        Pose.Melting -> melted(.3f)
        Pose.Half -> melted(.55f)
        Pose.Last -> melted(.85f)
        Pose.Film -> delete { body().thin >= .55f }
        Pose.Paused -> {
            melted(.3f)
            down(layout.panLeft + 60, panY, 0)
            repeat(90) { step(Frame) }
        }
    }
}

// A preview is a single frame, so everything is made on the spot.
@Composable
private fun Stage(pose: Pose, dark: Boolean) {
    if (LocalInspectionMode.current) GeodePreviewFiles()
    val colors = if (dark) ButterMeltColors.Dark else ButterMeltColors.Light
    val fonts = rememberButterFonts()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val art = remember { bakeButterArt() }
    val pan = remember(dark) { runBlocking { loadButterPan(dark) } }
    val words =
        ButterWords(
            stringResource(Res.string.buttermelt_title),
            List(ButterMeltRecipes.size + 1) { stringResource(Res.string.buttermelt_saved, it) },
            stringResource(Res.string.buttermelt_undo),
            stringResource(Res.string.buttermelt_status_deleted),
            stringResource(Res.string.buttermelt_paused),
        )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value
        val height = maxHeight.value
        val wide = isWideStage(maxWidth, maxHeight)
        val layout =
            ButterLayout(
                width,
                height,
                density.density,
                wide,
                butterRowHeight(density),
                butterListTop(density, wide),
            )
        val state =
            remember(pose) {
                ButterMeltState(ButterMeltRecipes).also {
                    it.arrange(layout)
                    it.pose(pose)
                }
            }
        val texts = butterTexts(measurer, density, layout, ButterMeltRecipes, words, colors, fonts)
        val kit =
            ButterKit(colors, texts, art, pan) { row ->
                butterFinishRow(butterShootRow(texts.rows[row.index], layout, colors))
            }
        val painter = remember { ButterPainter() }
        Canvas(Modifier.fillMaxSize()) { with(painter) { draw(state, kit) } }
    }
}

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun RestLightPreview() = Stage(Pose.Rest, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun RestDarkPreview() = Stage(Pose.Rest, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun HalfTurnedLightPreview() = Stage(Pose.HalfTurned, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun HalfTurnedDarkPreview() = Stage(Pose.HalfTurned, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun InkSwitchDarkPreview() = Stage(Pose.InkSwitch, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun FallingLightPreview() = Stage(Pose.Falling, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun FallingDarkPreview() = Stage(Pose.Falling, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun ButterLightPreview() = Stage(Pose.Butter, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun ButterDarkPreview() = Stage(Pose.Butter, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun LandedLightPreview() = Stage(Pose.Landed, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun LandedDarkPreview() = Stage(Pose.Landed, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun MeltingLightPreview() = Stage(Pose.Melting, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun MeltingDarkPreview() = Stage(Pose.Melting, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun HalfLightPreview() = Stage(Pose.Half, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun HalfDarkPreview() = Stage(Pose.Half, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun LastLightPreview() = Stage(Pose.Last, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun LastDarkPreview() = Stage(Pose.Last, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun FilmLightPreview() = Stage(Pose.Film, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun FilmDarkPreview() = Stage(Pose.Film, dark = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun PausedLightPreview() = Stage(Pose.Paused, dark = false)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun PausedDarkPreview() = Stage(Pose.Paused, dark = true)

@Preview(widthDp = WideWidth, heightDp = WideHeight)
@Composable
private fun WideRestLightPreview() = Stage(Pose.Rest, dark = false)

@Preview(widthDp = WideWidth, heightDp = WideHeight)
@Composable
private fun WideFallingDarkPreview() = Stage(Pose.Falling, dark = true)

@Preview(widthDp = WideWidth, heightDp = WideHeight)
@Composable
private fun WideHalfLightPreview() = Stage(Pose.Half, dark = false)

// The list's own two states that no posed stage shows.
@Composable
private fun WholeList(dark: Boolean, emptied: Boolean) {
    val state = remember {
        ButterMeltState(ButterMeltRecipes).apply {
            if (emptied) rows.forEach { it.gone = true }
        }
    }
    ButterMeltList(
        state,
        rememberButterMeltText(ButterMeltRecipes.size),
        if (dark) ButterMeltColors.Dark else ButterMeltColors.Light,
        Modifier.fillMaxSize(),
        reducedMotion = false,
    )
}

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun EmptyLightPreview() = WholeList(dark = false, emptied = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight)
@Composable
private fun EmptyDarkPreview() = WholeList(dark = true, emptied = true)

@Preview(widthDp = PreviewWidth, heightDp = PreviewHeight, fontScale = 2f)
@Composable
private fun LargeTextPreview() = WholeList(dark = false, emptied = false)

@Preview(widthDp = WideWidth, heightDp = WideHeight, fontScale = 2f)
@Composable
private fun WideLargeTextPreview() = WholeList(dark = true, emptied = false)
