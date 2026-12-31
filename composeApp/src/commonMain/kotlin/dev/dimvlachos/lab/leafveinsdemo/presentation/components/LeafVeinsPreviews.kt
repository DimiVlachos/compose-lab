package dev.dimvlachos.lab.leafveinsdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafAtlas
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafFrame
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafSections
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafStage
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsPainter
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsShape
import dev.dimvlachos.lab.core.presentation.components.leafveins.bakeLeaf
import dev.dimvlachos.lab.core.presentation.components.leafveins.layLeafPage
import dev.dimvlachos.lab.core.presentation.components.leafveins.leafFonts
import dev.dimvlachos.lab.core.presentation.components.leafveins.paintLeafTextMask
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import dev.dimvlachos.lab.leafveinsdemo.LeafVeinsArticle

private class Pose(
    val p: Float,
    val chosen: Int = -1,
    val sapped: Int = -1,
    val sap: Float = 0f,
)

private val Early = Pose(.1f)
private val Title = Pose(.35f)
private val Green = Pose(.6f)
private val Washing = Pose(.78f)
private val Open = Pose(1f)
private val Slide = Pose(1f, sapped = 3, sap = .4f)
private val Opening = Pose(.76f, chosen = 3, sapped = 3, sap = .55f)

@Composable
private fun LeafPreview(pose: Pose, colors: LeafVeinsColors = LeafVeinsColors.Light) {
    CompositionLocalProvider(LocalPixelShaders provides false) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val fonts = leafFonts()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val width = if (wide) minOf(460f, maxWidth.value * .59f) else maxWidth.value
            val painter =
                remember(width, maxHeight, density, fonts) {
                    val page = layLeafPage(LeafVeinsArticle, measurer, fonts, density, width, wide)
                    val shape =
                        LeafVeinsShape(
                            LeafStage(width, maxHeight.value, wide = wide),
                            page,
                            density.fontScale,
                        )
                    val bake = bakeLeaf(shape, shaders = false)
                    val atlas = LeafAtlas(page, density.density).also { it.raster() }
                    LeafVeinsPainter(
                        shape,
                        bake,
                        atlas,
                        paintLeafTextMask(shape, bake.box, atlas),
                        shader = null,
                        density = density.density,
                    )
                }
            Canvas(Modifier.fillMaxSize()) {
                val sap = FloatArray(LeafSections)
                if (pose.sapped >= 0) sap[pose.sapped] = pose.sap
                val read = floatArrayOf(1f, 1f, .3f, 0f, 0f, 0f)
                painter.pose(
                    LeafFrame(pose.p, sap, pose.chosen, read, scroll = 0f),
                    colors,
                    dark = colors === LeafVeinsColors.Dark,
                )
                drawIntoCanvas { painter.draw(it, size.width, size.height) }
            }
        }
    }
}

@Preview(widthDp = 427, heightDp = 810) @Composable private fun EarlyPreview() = LeafPreview(Early)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun EarlyDarkPreview() = LeafPreview(Early, LeafVeinsColors.Dark)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun TitlePreview() = LeafPreview(Title)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun TitleDarkPreview() = LeafPreview(Title, LeafVeinsColors.Dark)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun GreenPreview() = LeafPreview(Green)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun GreenDarkPreview() = LeafPreview(Green, LeafVeinsColors.Dark)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun WashingPreview() = LeafPreview(Washing)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun WashingDarkPreview() = LeafPreview(Washing, LeafVeinsColors.Dark)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun OpenPreview() = LeafPreview(Open)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun OpenDarkPreview() = LeafPreview(Open, LeafVeinsColors.Dark)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun SlidePreview() = LeafPreview(Slide)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun SlideDarkPreview() = LeafPreview(Slide, LeafVeinsColors.Dark)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun OpeningPreview() = LeafPreview(Opening)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun OpeningDarkPreview() = LeafPreview(Opening, LeafVeinsColors.Dark)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun WideGreenPreview() = LeafPreview(Green)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun WideOpenDarkPreview() = LeafPreview(Open, LeafVeinsColors.Dark)
