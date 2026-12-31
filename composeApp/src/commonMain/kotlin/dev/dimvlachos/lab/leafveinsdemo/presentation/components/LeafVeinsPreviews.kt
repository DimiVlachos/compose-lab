package dev.dimvlachos.lab.leafveinsdemo.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafPose
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafSections
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsArticle
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.leafveinsdemo.SeedSavingArticle

private fun sapped(section: Int, sap: Float) = FloatArray(LeafSections).also { it[section] = sap }

private val Rest = LeafPose(0f)
private val Early = LeafPose(.1f)
private val Title = LeafPose(.35f)
private val Green = LeafPose(.6f)
private val Washing = LeafPose(.78f)
private val Open = LeafPose(1f)
private val Slide = LeafPose(1f, sapped(3, .4f), pointed = 3)
private val Opening = LeafPose(.76f, sapped(3, .55f), chosen = 3)

@Composable
private fun LeafPreview(pose: LeafPose, dark: Boolean = false) {
    CompositionLocalProvider(LocalPixelShaders provides false) {
        LabTheme(darkTheme = dark) {
            LeafVeinsArticle(SeedSavingArticle, remember { LeafVeinsState() }, posed = pose)
        }
    }
}

@Preview(widthDp = 427, heightDp = 810) @Composable private fun RestPreview() = LeafPreview(Rest)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun RestDarkPreview() = LeafPreview(Rest, dark = true)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun EarlyPreview() = LeafPreview(Early)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun EarlyDarkPreview() = LeafPreview(Early, dark = true)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun TitlePreview() = LeafPreview(Title)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun TitleDarkPreview() = LeafPreview(Title, dark = true)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun GreenPreview() = LeafPreview(Green)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun GreenDarkPreview() = LeafPreview(Green, dark = true)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun WashingPreview() = LeafPreview(Washing)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun WashingDarkPreview() = LeafPreview(Washing, dark = true)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun OpenPreview() = LeafPreview(Open)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun OpenDarkPreview() = LeafPreview(Open, dark = true)

@Preview(widthDp = 427, heightDp = 810) @Composable private fun SlidePreview() = LeafPreview(Slide)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun SlideDarkPreview() = LeafPreview(Slide, dark = true)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun OpeningPreview() = LeafPreview(Opening)

@Preview(widthDp = 427, heightDp = 810)
@Composable
private fun OpeningDarkPreview() = LeafPreview(Opening, dark = true)

@Preview(widthDp = 320, heightDp = 640)
@Composable
private fun NarrowRestPreview() = LeafPreview(Rest)

@Preview(widthDp = 320, heightDp = 640)
@Composable
private fun NarrowOpenPreview() = LeafPreview(Open)

@Preview(widthDp = 360, heightDp = 720, fontScale = 2f)
@Composable
private fun LargeTextRestPreview() = LeafPreview(Rest)

@Preview(widthDp = 360, heightDp = 720, fontScale = 2f)
@Composable
private fun LargeTextSlidePreview() = LeafPreview(Slide)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun WideRestPreview() = LeafPreview(Rest)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun WideGreenPreview() = LeafPreview(Green)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun WideOpenPreview() = LeafPreview(Open)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun WideOpenDarkPreview() = LeafPreview(Open, dark = true)
